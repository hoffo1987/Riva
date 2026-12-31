package io.github.hoffo1987.riva;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/** Everything saved: search, filters, selection. The grid itself is in ArchiveGrid. */
final class Archive extends Screen {
    private static final int NEWEST = 0, OLDEST = 1, LARGEST = 2, LONGEST = 3;
    /** Files in one share, and authors offered as filters. */
    private static final int SHARE = 300, AUTHORS = 6;
    private static final String TRASH = "archive_trash";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    /** Deleted by the person, still on disk while undo is offered. Main thread. It outlives a change of theme or rotation. */
    private static final Set<Long> GONE = new HashSet<>();
    /** The page in the window, for whoever outlives a rebuild: an undo, a deletion, the viewer. */
    private static Archive here;
    /** Undo is on offer. */
    private static boolean undoable;
    private static boolean swept;

    /** Files selected, by MediaStore id. Changed only through pick(). */
    Set<Long> picks = new HashSet<>();

    private FrameLayout stage;
    private ArchiveGrid grid;
    private Crown crown;
    private ScrollView hollow;
    private Loader loader;
    private LinearLayout tools;
    private final Rect safe = new Rect();
    private final Ask ask = new Ask();
    private Set<String> likes;
    private Set<Long> known;
    private int asked;
    private boolean restart, placed;
    private final Runnable waiting = () -> { if (grid.model == null) loader.setVisibility(View.VISIBLE); };

    private final Back.Step unselect = new Back.Step() {
        @Override public void back() { leave(); }
        @Override public void progress(float amount, boolean left) { grid.relax(amount); }
        @Override public void cancel() { grid.relax(0); }
    };
    private final Back.Step unsearch = () -> crown.search.setText("");
    private final SharedPreferences.OnSharedPreferenceChangeListener changes = (p, key) -> {
        if ("likes".equals(key)) {
            likes = Library.marks(a).getStringSet("likes", Collections.emptySet());
            for (int i = 0; i < grid.getChildCount(); i++)
                if (grid.getChildAt(i) instanceof ArchiveGrid.Tile) ((ArchiveGrid.Tile) grid.getChildAt(i)).hearts();
            if (ask.liked) ask(false);
            if (selecting()) tools();
        } else if ("grid".equals(key) || "sort".equals(key)) ask(true);
    };

    Archive(MainActivity a) {
        super(a);
        // A visit from the preferences may have ended together with the app.
        usual();
    }

    @Override View build() {
        likes = Library.marks(a).getStringSet("likes", Collections.emptySet());
        grid = new ArchiveGrid(this);
        crown = new Crown();
        stage = new FrameLayout(a) {
            @Override protected void onMeasure(int w, int h) {
                crown.measure(w, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                grid.crown(crown.open, crown.folded);
                seat();
                super.onMeasure(w, h);
            }
            /** While it slides away the page does not take new touches, or the keyboard would open over the next tab. */
            @Override public boolean dispatchTouchEvent(MotionEvent e) {
                return (e.getActionMasked() != MotionEvent.ACTION_DOWN || a.tab == 1) && super.dispatchTouchEvent(e);
            }
            @Override protected void onAttachedToWindow() {
                super.onAttachedToWindow();
                here = Archive.this;
                a.prefs().registerOnSharedPreferenceChangeListener(changes);
                Library.marks(a).registerOnSharedPreferenceChangeListener(changes);
            }
            @Override protected void onDetachedFromWindow() {
                if (here == Archive.this) here = null;
                a.prefs().unregisterOnSharedPreferenceChangeListener(changes);
                Library.marks(a).unregisterOnSharedPreferenceChangeListener(changes);
                MAIN.removeCallbacks(waiting);
                a.back.remove(unselect);
                a.back.remove(unsearch);
                super.onDetachedFromWindow();
            }
            // Leaving the app ends the time for undo: nothing is left half done behind. A page replaced after a rotation
            // also ends up here, but its window is still visible.
            @Override protected void onWindowVisibilityChanged(int visibility) {
                super.onWindowVisibilityChanged(visibility);
                if (visibility != VISIBLE && getWindowVisibility() != VISIBLE) settle();
            }
        };
        stage.addView(grid, Ui.M, Ui.M);
        hollow = new ScrollView(a);
        hollow.setVerticalScrollBarEnabled(false);
        hollow.setVisibility(View.GONE);
        stage.addView(hollow, Ui.M, Ui.M);
        loader = new Loader(u, 52);
        loader.setVisibility(View.GONE);
        stage.addView(loader, u.frame(52, 52, Gravity.CENTER));
        stage.addView(grid.rail, Ui.M, Ui.M);
        stage.addView(crown, new FrameLayout.LayoutParams(Ui.M, Ui.W, Gravity.TOP));
        // The bar is drawn over the list, but it is read before it.
        crown.setId(View.generateViewId());
        for (View v : new View[]{crown, grid, hollow}) {
            v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            if (v != crown) v.setAccessibilityTraversalAfter(crown.getId());
        }
        stage.addOnUnhandledKeyEventListener((v, e) -> key(e));
        MAIN.postDelayed(waiting, 300);
        return view = stage;
    }

    // Questions and answers

    /** Search, filters and order. Copied before it leaves the main thread. */
    private static final class Ask implements Cloneable {
        String text = "", site = "", author = "";
        /** 1 photos, 2 videos. */
        int kind;
        boolean liked;
        int sort;
        boolean list;
        Set<String> likes;
        Set<Long> gone;

        boolean narrow() { return kind != 0 || liked || !site.isEmpty() || !author.isEmpty(); }
        Ask copy() {
            try { return (Ask) clone(); }
            catch (CloneNotSupportedException never) { throw new AssertionError(never); }
        }
    }

    /** Works out what to show and swaps it in. again: the question has changed, so the answer starts from the top. */
    private void ask(boolean again) {
        List<Library.Item> all = a.items;
        if (all == null) return;
        ask.sort = Math.max(NEWEST, Math.min(LONGEST, a.prefs().getInt("sort", NEWEST)));
        ask.list = !a.prefs().getBoolean("grid", true);
        Ask q = ask.copy();
        q.likes = new HashSet<>(likes);
        q.gone = new HashSet<>(GONE);
        restart |= again;
        int number = ++asked;
        Context c = a;
        WORK.execute(() -> {
            ArchiveGrid.Model m = answer(c, all, q);
            MAIN.post(() -> {
                // While someone types, only the last question deserves an answer.
                if (number < asked || a.isDestroyed()) return;
                arrive(m, q);
            });
        });
    }

    private void arrive(ArchiveGrid.Model m, Ask q) {
        MAIN.removeCallbacks(waiting);
        loader.setVisibility(View.GONE);
        boolean first = grid.model == null, turned = grid.show(m, restart && !first, q.list, q.sort);
        restart = false;
        if (turned || first) {
            crown.chips(m);
            hollow(m, q);
        }
        crown.words();
        grid.post(grid.fresh::clear);
    }

    /** Worker thread. */
    private static ArchiveGrid.Model answer(Context c, List<Library.Item> all, Ask q) {
        Map<String, Integer> sites = new LinkedHashMap<>(), authors = new HashMap<>();
        String[] words = plain(q.text).trim().split("\\s+");
        Map<String, List<Library.Item>> groups = new LinkedHashMap<>();
        int total = 0;
        for (Library.Item i : all) {
            if (q.gone.contains(i.id)) continue;
            total++;
            sites.merge(i.origin, 1, Integer::sum);
            if (!i.author.isEmpty()) authors.merge(i.author, 1, Integer::sum);
            if (q.kind == 1 && i.video || q.kind == 2 && !i.video) continue;
            if (!q.site.isEmpty() && !q.site.equals(i.origin) || !q.author.isEmpty() && !q.author.equals(i.author)) continue;
            if (q.liked && !q.likes.contains(i.uri.toString())) continue;
            if (!q.text.isEmpty() && !matches(c, i, words)) continue;
            String key = i.sequence == null ? "#" + i.id : i.sequence.group;
            groups.computeIfAbsent(key, k -> new ArrayList<>(1)).add(i);
        }
        List<ArchiveGrid.Entry> entries = new ArrayList<>(groups.size());
        for (Map.Entry<String, List<Library.Item>> g : groups.entrySet()) {
            List<Library.Item> files = g.getValue();
            if (files.size() > 1) files.sort((x, y) -> Integer.compare(x.sequence.index, y.sequence.index));
            long id = files.size() == 1 ? files.get(0).id : 1L << 59 | g.getKey().hashCode() & 0xffffffffL;
            entries.add(new ArchiveGrid.Entry(id, files));
        }
        if (q.sort == OLDEST) Collections.reverse(entries);
        else if (q.sort == LARGEST) entries.sort((x, y) -> Long.compare(y.bytes, x.bytes));
        else if (q.sort == LONGEST) entries.sort((x, y) -> Long.compare(y.duration, x.duration));

        List<ArchiveGrid.Part> parts = new ArrayList<>();
        Calendar when = new Calendar(c);
        for (ArchiveGrid.Entry e : entries) {
            String title = q.sort == LARGEST ? size(c, e.bytes) : q.sort == LONGEST ? length(c, e.duration) : when.part(e.date);
            if (parts.isEmpty() || !parts.get(parts.size() - 1).title.equals(title)) parts.add(new ArchiveGrid.Part(title));
            parts.get(parts.size() - 1).cells++;
        }
        ArchiveGrid.Model m = new ArchiveGrid.Model(parts, entries);
        m.all = total;
        m.sites = top(sites, Integer.MAX_VALUE, q.site);
        m.authors = authors.size() < 2 && q.author.isEmpty() ? Collections.emptyList() : top(authors, AUTHORS, q.author);
        return m;
    }
    private static List<String> top(Map<String, Integer> counted, int most, String chosen) {
        List<String> names = new ArrayList<>(counted.keySet());
        names.sort((x, y) -> counted.get(x).equals(counted.get(y)) ? x.compareToIgnoreCase(y) : counted.get(y) - counted.get(x));
        if (names.size() > most) names = new ArrayList<>(names.subList(0, most));
        if (!chosen.isEmpty() && !names.contains(chosen)) names.add(chosen);
        return names;
    }
    private static String size(Context c, long bytes) {
        return c.getString(bytes >= 100_000_000 ? R.string.archive_size_big : bytes >= 10_000_000 ? R.string.archive_size_middle : R.string.archive_size_small);
    }
    private static String length(Context c, long millis) {
        return c.getString(millis >= 600_000 ? R.string.archive_time_long : millis >= 60_000 ? R.string.archive_time_middle :
                millis > 0 ? R.string.archive_time_short : R.string.archive_photos);
    }

    /** Today, yesterday, then months. Titles are made once per month. */
    private static final class Calendar {
        private final Context c;
        private final ZoneId zone = ZoneId.systemDefault();
        private final LocalDate today = LocalDate.now(zone);
        private final Map<LocalDate, String> months = new HashMap<>();
        private final SimpleDateFormat format;
        private final Locale locale;
        /** Bounds of the last answer: files in order of date ask the same thing many times. */
        private long from = 1, to;
        private String last;
        Calendar(Context c) {
            this.c = c;
            locale = c.getResources().getConfiguration().getLocales().get(0);
            format = new SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "LLLLyyyy"), locale);
        }
        String part(long millis) {
            if (millis >= from && millis < to) return last;
            LocalDate day = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate(), next;
            if (!day.isBefore(today)) {
                day = today;
                next = LocalDate.of(9999, 1, 1);
                last = c.getString(R.string.archive_today);
            } else if (day.equals(today.minusDays(1))) {
                next = today;
                last = c.getString(R.string.archive_yesterday);
            } else {
                day = day.withDayOfMonth(1);
                next = day.plusMonths(1);
                if (next.isAfter(today.minusDays(1))) next = today.minusDays(1);
                last = months.get(day);
                if (last == null) {
                    last = format.format(new java.util.Date(millis));
                    int first = last.offsetByCodePoints(0, 1);
                    months.put(day, last = last.substring(0, first).toUpperCase(locale) + last.substring(first));
                }
            }
            from = day.atStartOfDay(zone).toInstant().toEpochMilli();
            to = next.atStartOfDay(zone).toInstant().toEpochMilli();
            return last;
        }
    }

    /** Searchable text of each file, kept between two keystrokes. Worker thread only. */
    private static final Map<Library.Item, String> TEXTS = new java.util.WeakHashMap<>();
    private static String text(Context c, Library.Item i) {
        String text = TEXTS.get(i);
        if (text == null) TEXTS.put(i, text = plain(i.name + "\n" + site(c, i.origin) + "\n" + i.author + "\n" + i.caption));
        return text;
    }
    private static boolean matches(Context c, Library.Item i, String[] words) {
        String text = text(c, i);
        for (String w : words) if (!text.contains(w)) return false;
        return true;
    }
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    /** Lower case without accents: "perche" finds "Perché". */
    private static String plain(String s) {
        if (!Normalizer.isNormalized(s, Normalizer.Form.NFD)) s = Normalizer.normalize(s, Normalizer.Form.NFD);
        return ACCENTS.matcher(s).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private static String site(Context c, String origin) { return "Import".equals(origin) ? c.getString(R.string.archive_phone) : origin; }
    String site(String origin) { return site(a, origin); }
    String when(long date) {
        long now = System.currentTimeMillis();
        if (DateUtils.isToday(date)) return DateUtils.formatDateTime(a, date, DateUtils.FORMAT_SHOW_TIME);
        return DateUtils.formatDateTime(a, date, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_MONTH |
                (now - date < 300 * DateUtils.DAY_IN_MILLIS ? DateUtils.FORMAT_NO_YEAR : DateUtils.FORMAT_SHOW_YEAR));
    }

    @Override void library() {
        if (a.items == null || grid == null) return;
        sweep();
        Set<Long> now = new HashSet<>();
        for (Library.Item i : a.items) now.add(i.id);
        if (known != null) for (Long id : now) if (!known.contains(id)) grid.fresh.add(id);
        known = now;
        if (selecting() && !now.containsAll(picks)) {
            Set<Long> left = new HashSet<>(picks);
            left.retainAll(now);
            pick(left);
        }
        ask(false);
    }

    /** From the preferences: the files of one site, or all of them, the heaviest first. After the visit the usual order returns. */
    void heaviest(String site) {
        int now = a.prefs().getInt("sort", NEWEST);
        SharedPreferences.Editor visit = a.prefs().edit().putInt("sort", LARGEST);
        if (now != LARGEST) visit.putInt("sortBefore", now);
        visit.apply();
        reset();
        ask.site = site;
        crown.mark();
        ask(true);
    }
    /** Puts back the order from before the visit, which is kept on disk only while the visit lasts. False when there was none. */
    private boolean usual() {
        int before = a.prefs().getInt("sortBefore", -1);
        if (a.tab == 1 || before < 0) return false;
        a.prefs().edit().remove("sortBefore").putInt("sort", before).apply();
        return true;
    }

    // Nothing to show

    private void hollow(ArchiveGrid.Model m, Ask q) {
        boolean empty = m.cells.length == 0;
        if (!empty) {
            hollow.setVisibility(View.GONE);
            hollow.removeAllViews();
            return;
        }
        boolean came = hollow.getVisibility() != View.VISIBLE;
        LinearLayout words = u.col();
        Scene.Kind look = Scene.Kind.EMPTY;
        if (m.all == 0) {
            u.add(words, u.section(R.string.archive_empty));
            u.gap(words, 8);
            u.add(words, u.body(R.string.archive_empty_more));
            u.gap(words, 24);
            // The link goes in from the dock, which is always there. Here is only what the dock does not do.
            u.add(words, u.button(R.string.archive_import, false, a::pickFiles), Ui.W, Ui.W);
        } else {
            boolean typed = !q.text.isEmpty(), hearts = q.liked && !typed && q.kind == 0 && q.site.isEmpty() && q.author.isEmpty();
            look = hearts ? Scene.Kind.FAVORITES : Scene.Kind.SEARCH;
            // The title names what was looked for, but a pasted page would push the remedy off the screen.
            String asked = q.text.length() > 40 ? q.text.substring(0, q.text.offsetByCodePoints(0, q.text.codePointCount(0, 39))).trim() + "\u2026" : q.text;
            TextView line = u.section(typed ? a.getString(R.string.archive_none_query, asked) : a.getText(hearts ? R.string.archive_none_liked : R.string.archive_none));
            line.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            u.add(words, line);
            u.gap(words, 8);
            u.add(words, u.body(hearts ? R.string.archive_none_liked_more : typed ? R.string.archive_none_query_more : R.string.archive_none_filter));
            u.gap(words, 24);
            // The button says exactly what it takes away.
            int remedy = hearts || typed && q.narrow() ? R.string.archive_reset : typed ? R.string.archive_clear : R.string.archive_unfilter;
            u.add(words, u.button(remedy, true, this::reset), Ui.W, Ui.W);
        }
        LinearLayout box = (LinearLayout) hollow.getChildAt(0);
        if (box != null && box.getTag() == look) {
            // While someone types only the words change: the scene goes on.
            int last = box.getChildCount() - 1;
            ViewGroup.LayoutParams p = box.getChildAt(last).getLayoutParams();
            box.removeViewAt(last);
            box.addView(words, p);
        } else {
            hollow.removeAllViews();
            box = Scene.with(u, look, words);
            box.setTag(look);
            hollow.addView(box, Ui.M, Ui.W);
        }
        seat();
        hollow.setVisibility(View.VISIBLE);
        if (came) u.fx.enter(box, 14);
    }
    /** Words shown in place of the files start under the bar, whatever its height is now. */
    private void seat() {
        View box = hollow.getChildAt(0);
        int side = u.dp(u.margin());
        if (box == null) return;
        // While the keyboard is open the room is for the words and their button.
        boolean typing = a.keyboard > 0;
        ViewGroup page = (ViewGroup) box;
        for (int i = 0; i < 2; i++) page.getChildAt(i).setVisibility(typing ? View.GONE : View.VISIBLE);
        box.setPadding(safe.left + side, crown.open + u.dp(u.heightDp() < 640 && !typing ? 0 : 20), safe.right + side, safe.bottom + u.dp(24));
    }
    private void reset() {
        ask.kind = 0;
        ask.liked = false;
        ask.site = ask.author = "";
        crown.mark();
        if (ask.text.isEmpty()) ask(true);
        else crown.search.setText("");
    }

    // Selection

    boolean selecting() { return !picks.isEmpty(); }
    boolean picked(List<Library.Item> files) {
        if (picks.isEmpty()) return false;
        for (Library.Item f : files) if (!picks.contains(f.id)) return false;
        return true;
    }
    void toggle(List<Library.Item> files, boolean on) {
        Set<Long> next = new HashSet<>(picks);
        for (Library.Item f : files) if (on) next.add(f.id); else next.remove(f.id);
        pick(next);
    }
    void pick(Set<Long> next) {
        boolean was = selecting();
        picks = next;
        if (was != selecting()) {
            grid.select(selecting());
            dock();
            steps();
            quiet();
        } else grid.marks(true);
        crown.words();
        if (selecting()) tools();
    }
    private void leave() { if (selecting()) pick(new HashSet<>()); }
    private void all() {
        Set<Long> next = new HashSet<>(picks);
        boolean on = !whole();
        for (Library.Item f : grid.model.files) if (on) next.add(f.id); else next.remove(f.id);
        pick(next);
    }
    /** Everything the filters let through is selected. */
    private boolean whole() { return grid.model != null && picked(grid.model.files); }
    /** Selected files in the order of the archive, also those a filter hides now. */
    private List<Library.Item> chosen() {
        List<Library.Item> out = new ArrayList<>();
        Set<Long> left = new HashSet<>(picks);
        if (grid.model != null) for (Library.Item f : grid.model.files) if (left.remove(f.id)) out.add(f);
        if (!left.isEmpty()) for (Library.Item f : a.items) if (left.remove(f.id)) out.add(f);
        return out;
    }

    private void dock() {
        if (a.dock == null) return;
        if (!selecting()) { a.dock.context(null); return; }
        if (a.tab != 1) return;
        tools = a.dock.upright() ? u.col() : u.row();
        u.pad(tools, 6, 6, 6, 6);
        tools.setGravity(Gravity.CENTER);
        tool("share", R.string.archive_share, u.ink, this::share);
        tool("heart", R.string.archive_like, u.ink, this::like);
        tool("trash", R.string.archive_delete, u.error, this::delete);
        // What cannot be repeated stands a little apart.
        LinearLayout.LayoutParams apart = (LinearLayout.LayoutParams) tools.getChildAt(2).getLayoutParams();
        if (a.dock.upright()) apart.topMargin = u.dp(12); else apart.setMarginStart(u.dp(12));
        tools();
        a.dock.context(tools);
    }
    private void tool(String icon, int label, int color, Runnable act) {
        LinearLayout b = u.col();
        b.setGravity(Gravity.CENTER);
        b.setBackground(u.shape(0, 26));
        int wide = Math.min(u.dp(Math.round(104 * Math.max(1, u.fontScale))), u.dp(u.widthDp() - 48 - 12) / 3);
        u.add(b, u.icon(icon, color, 24), 24, 24);
        if (!a.dock.upright()) {
            u.gap(b, 4);
            TextView t = u.one(a.getText(label), 12, true, color);
            // The longest of the three names stays whole at any size of text.
            float longest = 0, room = wide - u.dp(12);
            for (int s : new int[]{R.string.archive_share, R.string.archive_like, R.string.archive_delete}) longest = Math.max(longest, t.getPaint().measureText(a.getString(s)));
            if (longest > room) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, t.getTextSize() * room / longest);
            t.setGravity(Gravity.CENTER);
            u.add(b, t, Ui.W, Ui.W);
        }
        b.setContentDescription(a.getText(label));
        b.setTooltipText(a.getText(label));
        b.setAccessibilityDelegate(Ui.BUTTON);
        u.press(b, act);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(a.dock.upright() ? u.dp(54) : wide, Ui.W);
        b.setMinimumHeight(u.dp(56));
        tools.addView(b, p);
    }
    boolean liked(List<Library.Item> files) {
        for (Library.Item f : files) if (!likes.contains(f.uri.toString())) return false;
        return !files.isEmpty();
    }
    /** The heart is full for a favorite, and its spoken name says what a tap will do. The word under it stays, as in the viewer. */
    private void tools() {
        if (tools == null) return;
        LinearLayout b = (LinearLayout) tools.getChildAt(1);
        boolean on = liked(chosen());
        if (Boolean.valueOf(on).equals(b.getTag())) return;
        boolean moved = b.getTag() != null;
        b.setTag(on);
        ImageView glyph = (ImageView) b.getChildAt(0);
        u.swap(glyph, on ? "liked" : "heart", on ? u.sail : u.ink, 24);
        b.setSelected(on);
        CharSequence full = a.getText(on ? R.string.viewer_unlike : R.string.viewer_like);
        b.setContentDescription(full);
        b.setTooltipText(full);
        if (moved) u.fx.icon(glyph, on);
    }

    // What can be done with a selection

    private void share() {
        List<Library.Item> files = chosen();
        if (files.isEmpty()) return;
        if (files.size() > SHARE) {
            a.snack(a.getString(R.string.archive_too_many, SHARE), null, null, null);
            return;
        }
        String mime = null;
        ArrayList<Uri> uris = new ArrayList<>();
        ClipData clip = null;
        for (Library.Item f : files) {
            uris.add(f.uri);
            if (clip == null) clip = ClipData.newRawUri(null, f.uri);
            else clip.addItem(new ClipData.Item(f.uri));
            if (mime == null || mime.equals(f.mime)) mime = f.mime;
            else mime = mime.startsWith(f.video ? "video/" : "image/") ? f.video ? "video/*" : "image/*" : "*/*";
        }
        Intent send = new Intent(files.size() > 1 ? Intent.ACTION_SEND_MULTIPLE : Intent.ACTION_SEND).setType(mime);
        if (files.size() > 1) send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        else send.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        // The clip carries the permission to read, for every file.
        send.setClipData(clip);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { a.startActivity(Intent.createChooser(send, null)); }
        catch (RuntimeException none) { a.snack(R.string.archive_no_app); }
    }

    private void like() {
        List<Library.Item> files = chosen();
        boolean on = !liked(files);
        Set<String> next = new HashSet<>(likes);
        for (Library.Item f : files) if (on) next.add(f.uri.toString()); else next.remove(f.uri.toString());
        Library.marks(a).edit().putStringSet("likes", next).apply();
    }

    private void delete() {
        List<Library.Item> out = chosen();
        if (out.isEmpty()) return;
        // Ends the wait of a previous deletion first: each one is carried out once.
        settle();
        for (Library.Item f : out) GONE.add(f.id);
        trash(a, out, true);
        leave();
        ask(false);
        undoable = true;
        MainActivity host = a;
        a.snack(a.getResources().getQuantityString(R.plurals.archive_deleted, out.size(), out.size()), a.getText(R.string.archive_undo), () -> {
            undoable = false;
            for (Library.Item f : out) GONE.remove(f.id);
            trash(host, out, false);
            if (here != null) here.ask(false);
        }, () -> {
            undoable = false;
            erase(host, out);
        });
    }
    /** No more time for undo. */
    private void settle() { if (undoable) Snack.dismiss(a.root); }

    /** Written down before the wait, so a deletion survives the end of the process. */
    private static void trash(Context c, Collection<Library.Item> files, boolean add) {
        SharedPreferences p = c.getSharedPreferences("riva", 0);
        Set<String> now = new HashSet<>(p.getStringSet(TRASH, Collections.emptySet()));
        for (Library.Item f : files) if (add) now.add(f.id + " " + f.name); else now.remove(f.id + " " + f.name);
        // A null set removes the key.
        p.edit().putStringSet(TRASH, now.isEmpty() ? null : now).apply();
    }
    /** Once per process: deletions that were asked for and never carried out. */
    private void sweep() {
        if (swept) return;
        swept = true;
        Set<String> left = a.prefs().getStringSet(TRASH, Collections.emptySet());
        if (left.isEmpty()) return;
        List<Library.Item> out = new ArrayList<>();
        for (Library.Item f : a.items) if (left.contains(f.id + " " + f.name)) { out.add(f); GONE.add(f.id); }
        if (out.isEmpty()) a.prefs().edit().remove(TRASH).apply();
        else erase(a, out);
    }
    private static void erase(MainActivity a, List<Library.Item> out) {
        Context c = a.getApplicationContext();
        new Thread(() -> {
            List<Library.Item> kept = new ArrayList<>();
            if (Library.delete(c, out) < out.size()) for (Library.Item f : out)
                try (Cursor row = c.getContentResolver().query(f.uri, new String[]{"_id"}, null, null, null)) {
                    if (row != null && row.moveToFirst()) kept.add(f);
                } catch (RuntimeException unknown) { /* Nothing to bring back. */ }
            List<String> lost = new ArrayList<>();
            for (Library.Item f : out) if (!kept.contains(f)) lost.add(f.uri.toString());
            Engine.get(c).deleted(lost);
            MAIN.post(() -> {
                trash(c, out, false);
                // Ids are never used twice, so the deleted ones can stay hidden while MediaStore catches up.
                for (Library.Item f : kept) GONE.remove(f.id);
                SharedPreferences p = Library.marks(c);
                Set<String> likes = new HashSet<>(p.getStringSet("likes", Collections.emptySet()));
                boolean changed = false;
                for (Library.Item f : out) if (!kept.contains(f)) changed |= likes.remove(f.uri.toString());
                if (changed) p.edit().putStringSet("likes", likes).apply();
                if (a.isDestroyed()) return;
                a.refresh();
                if (kept.isEmpty()) return;
                if (here != null) here.ask(false);
                a.snack(a.getResources().getQuantityString(R.plurals.archive_kept, kept.size(), kept.size()), null, null, null);
            });
        }, "riva-delete").start();
    }

    // View and order

    private void order() {
        LinearLayout box = u.col();
        u.add(box, u.section(R.string.archive_order));
        u.gap(box, 16);
        Sheet[] sheet = new Sheet[1];
        LinearLayout views = u.row();
        boolean list = !a.prefs().getBoolean("grid", true);
        for (int i = 0; i < 2; i++) {
            boolean asList = i == 1, on = asList == list;
            LinearLayout card = u.tight() ? u.col() : u.row();
            GradientDrawable d = u.shape(u.surface, 28);
            float big = u.dp(28), small = u.dp(4), l = i == 0 ? big : small, r = i == 0 ? small : big;
            if (stage.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) { float t = l; l = r; r = t; }
            d.setCornerRadii(new float[]{l, l, r, r, r, r, l, l});
            card.setBackground(d);
            card.setGravity(Gravity.CENTER);
            card.setMinimumHeight(u.dp(72));
            u.pad(card, 12, 12, 12, 12);
            ImageView glyph = u.icon(asList ? "list" : "grid", on ? u.onTint : u.ink, 24);
            if (on) ((RivaIcon) glyph.getDrawable()).full();
            u.add(card, glyph, 24, 24);
            u.gap(card, u.tight() ? 4 : 12);
            u.add(card, u.text(asList ? R.string.archive_list : R.string.archive_mosaic, 16, on, u.ink), Ui.W, Ui.W);
            u.chosen(card, on);
            radio(card, on);
            u.press(card, () -> { sheet[0].close(); a.prefs().edit().putBoolean("grid", !asList).apply(); });
            LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, Ui.M, 1);
            half.setMarginStart(i == 0 ? 0 : u.dp(4));
            views.addView(card, half);
        }
        u.add(box, views);
        u.gap(box, 16);
        int[] names = {R.string.archive_newest, R.string.archive_oldest, R.string.archive_largest, R.string.archive_longest};
        View[] rows = new View[names.length];
        for (int i = 0; i < rows.length; i++) {
            int which = i;
            boolean on = ask.sort == i;
            LinearLayout r = u.row();
            r.setBackground(u.shape(u.surface, 28));
            r.setMinimumHeight(u.dp(56));
            u.pad(r, 20, 12, 16, 12);
            u.flex(r, u.text(names[i], 16, on, u.ink));
            u.gap(r, 12);
            u.add(r, on ? u.icon("tick", u.onTint, 24) : new View(a), 24, 24);
            u.chosen(r, on);
            radio(r, on);
            u.press(r, () -> { sheet[0].close(); a.prefs().edit().remove("sortBefore").putInt("sort", which).apply(); });
            rows[i] = r;
        }
        u.add(box, u.group(rows));
        sheet[0] = a.sheet(a.getText(R.string.archive_order), box, null, null);
    }
    private void radio(View v, boolean on) {
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo n) {
                super.onInitializeAccessibilityNodeInfo(host, n);
                n.setClassName(RadioButton.class.getName());
                n.setCheckable(true);
                n.setChecked(on);
            }
        });
    }

    // Shell

    /** The keyboard goes away and the words that were typed stay. */
    void quiet() {
        if (!crown.search.isFocused()) return;
        a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(crown.search.getWindowToken(), 0);
        // clearFocus alone would give it straight back.
        crown.search.setFocusable(false);
        crown.search.setFocusableInTouchMode(true);
    }
    void scrolled() { crown.fold(grid.fold()); }
    private boolean key(KeyEvent e) {
        if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() > 0 || a.tab != 1 || a.covered() || grid.model == null || crown.bare) return false;
        if (e.isCtrlPressed() && e.getKeyCode() == KeyEvent.KEYCODE_F) crown.type();
        else if (e.isCtrlPressed() && e.getKeyCode() == KeyEvent.KEYCODE_A && !whole()) all();
        else if (e.getKeyCode() == KeyEvent.KEYCODE_FORWARD_DEL && selecting()) delete();
        else return false;
        return true;
    }

    /** Back leaves the selection first, then the search. */
    private void steps() {
        a.back.remove(unsearch);
        a.back.remove(unselect);
        if (a.tab != 1 || !stage.isAttachedToWindow()) return;
        if (!ask.text.isEmpty()) a.back.push(unsearch);
        if (selecting()) a.back.push(unselect);
    }

    @Override void insets(Rect r) {
        safe.set(r);
        int side = u.dp(u.margin());
        boolean rtl = stage.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        grid.sides(side + (rtl ? r.right : r.left), side + (rtl ? r.left : r.right), r.bottom + u.dp(12));
        crown.fit();
        crown.requestLayout();
        seat();
        if (placed) return;
        placed = true;
        library();
    }
    void wave() { grid.swell(); }
    @Override void shown() {
        dock();
        // The tab itself is a step too, pushed right after this call.
        stage.post(this::steps);
        if (grid.model != null) ask(false);
    }
    @Override void hidden() {
        settle();
        quiet();
        leave();
        a.back.remove(unsearch);
        a.back.remove(unselect);
        if (a.prefs().contains("sortBefore")) MAIN.postDelayed(() -> { if (usual()) reset(); }, 500);
    }
    @Override void top() { grid.top(); }

    /** The tile that shows this file, scrolled into view if needed. null when the archive is not on screen or hides the file. */
    View tileFor(Library.Item item) { return a.tab == 1 && item != null ? grid.tile(item) : null; }

    /** The tile of this file if it is on screen now. Nothing scrolls. */
    View seen(Library.Item item) { return grid == null ? null : grid.seen(item); }

    /** The same, from outside. */
    static View tile(Library.Item item) { return here == null ? null : here.tileFor(item); }

    @Override void save(Bundle to) {
        grid.save(to);
        to.putString("archive_text", ask.text);
        to.putInt("archive_kind", ask.kind);
        to.putBoolean("archive_liked", ask.liked);
        to.putString("archive_site", ask.site);
        to.putString("archive_author", ask.author);
        // A saved state has little room. Nobody keeps a larger selection by hand.
        long[] ids = new long[Math.min(2000, picks.size())];
        int i = 0;
        for (Long id : picks) if (i < ids.length) ids[i++] = id;
        to.putLongArray("archive_picks", ids);
    }
    @Override void restore(Bundle from) {
        grid.restore(from);
        ask.kind = from.getInt("archive_kind");
        ask.liked = from.getBoolean("archive_liked");
        ask.site = from.getString("archive_site", "");
        ask.author = from.getString("archive_author", "");
        ask.text = from.getString("archive_text", "").trim();
        crown.search.setText(from.getString("archive_text", ""));
        long[] ids = from.getLongArray("archive_picks");
        if (ids != null) for (long id : ids) picks.add(id);
        if (selecting()) grid.select(true);
        crown.words();
    }

    /**
     * Title with the count beside it, search and filters over the list. While the list moves the title shrinks and the search field slides up
     * beside it, so what stays on screen is one bar and one line of filters.
     */
    @SuppressLint("ViewConstructor")
    private final class Crown extends ViewGroup {
        final EditText search;
        /** Heights with the bar open and folded. */
        int open, folded;
        private final TextView title, count;
        private final LinearLayout field, usual, special, line;
        private final HorizontalScrollView strip;
        private final ImageView clear, every;
        private final GradientDrawable edge = u.shape(u.surface, 28);
        private final Paint back = new Paint();
        /** On its side there is no room for two states, and on a large screen no need: one bar as wide as the grid, with the count under the title. */
        private final boolean large = u.wide() && !u.landscape(), flat = large || u.landscape();
        private float fold = flat ? 1 : 0, wide, was = -1, morph = 1;
        /** The count goes under the title when there is little room, and that does not change while files are selected. */
        private boolean stack, beside;
        /** Size of the title with the bar open, 1 when it fits. */
        private float big = 1;
        private String whole = "", brief = "";
        private ValueAnimator reveal, slide, entry;
        /** What has just taken the place of something else, 0..1: the icons and, when it has no figures to roll, the title. */
        private float come = 1;
        private boolean rolls = true;
        private final List<Chip> chips = new ArrayList<>();
        private final int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        private float downX, downY, last;
        private VelocityTracker speed;
        private boolean bare;

        Crown() {
            super(a);
            setWillNotDraw(false);
            back.setColor(u.bg);
            title = u.page(R.string.tab_archive);
            title.setSingleLine();
            title.setPivotY(0);
            addView(title);
            count = u.one("", 14, false, u.muted);
            addView(count);

            field = u.row();
            field.setBackground(edge);
            u.gap(field, 4);
            u.add(field, u.icon("search", u.muted, 24), 48, 48);
            search = new EditText(a);
            u.caret(search);
            search.setBackground(null);
            search.setTypeface(u.regular);
            search.setTextSize(16);
            search.setTextColor(u.ink);
            search.setHintTextColor(u.muted);
            search.setHint(R.string.archive_search);
            search.setContentDescription(null);
            search.setSingleLine();
            search.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
            search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            search.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            search.setPadding(0, 0, u.dp(4), 0);
            field.addView(search, new LinearLayout.LayoutParams(0, Ui.M, 1));
            clear = u.action("close", a.getText(R.string.archive_clear), u.muted, 0, 48, () -> {
                search.setText("");
                if (!search.isFocused()) type();
            });
            clear.setImageDrawable(u.pict("close", u.muted, 20));
            clear.setVisibility(GONE);
            u.add(field, clear, 48, 48);
            u.gap(field, 4);
            field.setOnClickListener(v -> type());
            field.setTooltipText(a.getText(R.string.archive_search_more));
            field.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(field);
            search.setOnFocusChangeListener((v, on) -> reveal(on));
            search.setOnEditorActionListener((v, id, e) -> { quiet(); return true; });
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int b, int c, int d) {}
                @Override public void onTextChanged(CharSequence s, int b, int c, int d) {}
                @Override public void afterTextChanged(Editable s) {
                    clear.setVisibility(s.length() > 0 ? VISIBLE : GONE);
                    String next = s.toString().trim();
                    if (next.equals(ask.text)) return;
                    boolean step = next.isEmpty() != ask.text.isEmpty();
                    ask.text = next;
                    if (step) steps();
                    ask(true);
                }
            });

            usual = u.row();
            u.add(usual, u.action("plus", R.string.archive_import, a::pickFiles), 48, 48);
            u.add(usual, u.action("sort", R.string.archive_order, Archive.this::order), 48, 48);
            addView(usual);
            special = u.row();
            every = u.action("select", R.string.archive_pick_all, Archive.this::all);
            u.add(special, every, 48, 48);
            u.add(special, u.action("close", R.string.archive_leave, Archive.this::leave), 48, 48);
            special.setVisibility(GONE);
            addView(special);

            strip = new HorizontalScrollView(a);
            strip.setHorizontalScrollBarEnabled(false);
            strip.setOverScrollMode(OVER_SCROLL_NEVER);
            strip.setClipToPadding(false);
            line = u.row();
            // A filter that gets narrower is still drawn wide for a moment.
            line.setClipChildren(false);
            strip.addView(line);
            addView(strip);
        }

        /** The texts are read before the first letter arrives. */
        private void prepare() {
            List<Library.Item> all = a.items;
            Context c = a;
            if (all != null) WORK.execute(() -> { for (Library.Item i : all) text(c, i); });
        }
        private void type() {
            search.requestFocus();
            search.setSelection(search.length());
            search.post(() -> a.getSystemService(InputMethodManager.class).showSoftInput(search, 0));
        }

        // Words

        void words() {
            ArchiveGrid.Model m = grid.model;
            CharSequence head;
            whole = brief = "";
            if (selecting()) {
                List<Library.Item> files = chosenIn(m);
                head = getResources().getQuantityString(R.plurals.archive_picked, picks.size(), picks.size());
                long bytes = 0;
                for (Library.Item f : files) bytes += f.bytes;
                whole = brief = Say.size(a, bytes);
                boolean on = Archive.this.whole();
                if (!Boolean.valueOf(on).equals(every.getTag())) {
                    every.setTag(on);
                    CharSequence label = a.getText(on ? R.string.archive_pick_none : R.string.archive_pick_all);
                    every.setContentDescription(label);
                    every.setTooltipText(label);
                    RivaIcon glyph = u.pict("select", u.ink, 24);
                    every.setImageDrawable(on ? glyph.full() : glyph);
                }
            } else {
                head = a.getText(R.string.tab_archive);
                if (m != null && m.all > 0) {
                    String files = getResources().getQuantityString(R.plurals.archive_files, m.all, m.all);
                    if (m.files.size() != m.all) files = a.getString(R.string.archive_some, m.files.size(), files);
                    brief = files;
                    whole = m.files.isEmpty() ? files : a.getString(R.string.archive_sum, files, Say.size(a, m.bytes));
                }
            }
            boolean kind = selecting() != (special.getVisibility() == VISIBLE);
            if (!head.toString().contentEquals(title.getText())) {
                title.setText(head);
                if (selecting() && !kind && title instanceof Digits) ((Digits) title).roll();
                if (isLaidOut()) glide();
            }
            boolean empty = m != null && m.all == 0;
            if (empty != bare) {
                bare = empty;
                // Nothing to put in order, and the page itself offers to bring files in.
                usual.setVisibility(empty || selecting() ? GONE : VISIBLE);
                requestLayout();
            }
            boolean under = stack;
            fit();
            // The field is lower with the count over it.
            if (under != stack) requestLayout();
            title.setAccessibilityLiveRegion(selecting() ? ACCESSIBILITY_LIVE_REGION_POLITE : ACCESSIBILITY_LIVE_REGION_NONE);
            if (!kind) return;
            special.setVisibility(selecting() ? VISIBLE : GONE);
            usual.setVisibility(selecting() || bare ? GONE : VISIBLE);
            rolls = title instanceof Digits && ((Digits) title).roll();
            if (entry != null) entry.cancel();
            come = 1;
            if (!u.fx.enabled() || !isLaidOut()) { move(); return; }
            // Kept as a value, because place() decides how much is seen of each part at every pass.
            come = 0;
            entry = ValueAnimator.ofFloat(0, 1);
            entry.setInterpolator(Motion.EFFECT);
            entry.setDuration(Motion.EFFECT.millis);
            entry.addUpdateListener(v -> { come = (float) v.getAnimatedValue(); move(); });
            entry.start();
            move();
        }
        /** What the count says and how large the title is. Worked out when the words or the width change, never while scrolling. */
        void fit() {
            Paint small = count.getPaint(), tall = title.getPaint();
            float room = (across > 0 ? across : u.dp(u.widthDp())) - safe.left - safe.right - 2 * side() - u.dp(96 - 12 + 4), air = u.dp(10);
            float tw = tall.measureText(title.getText().toString());
            stack = !flat && !bare && crowded(room - air, small, tall);
            big = Math.min(1, room / Math.max(1, tw));
            beside = false;
            String says = whole;
            if (!flat && !stack) for (String s : new String[]{whole, brief}) {
                float left = (room - air - small.measureText(s)) / Math.max(1, tw);
                // The name of the page keeps its size as long as the count can be shorter. A selection has less to lose.
                if (left < (selecting() ? .58f : s.equals(brief) ? .8f : 1)) continue;
                big = Math.min(1, left);
                beside = true;
                says = s;
                break;
            }
            count.setContentDescription(whole);
            if (says.contentEquals(count.getText())) { move(); return; }
            count.setText(says);
            if (count instanceof Digits) ((Digits) count).roll();
        }
        /** Whether the longest count of this archive, filtered or selected, has no room beside the smallest title. */
        private boolean crowded(float room, Paint small, Paint tall) {
            int most = 8;
            for (int n = grid.model != null ? grid.model.all : a.items != null ? a.items.size() : 888; n > 9; n /= 10) most = most * 10 + 8;
            String files = getResources().getQuantityString(R.plurals.archive_files, most, most);
            return tall.measureText(a.getString(R.string.tab_archive)) * .8f + small.measureText(a.getString(R.string.archive_some, most, files)) > room
                    || tall.measureText(getResources().getQuantityString(R.plurals.archive_picked, most, most)) * .58f + small.measureText(Say.size(a, 888_000_000)) > room;
        }
        private List<Library.Item> chosenIn(ArchiveGrid.Model m) { return a.items == null ? Collections.emptyList() : chosen(); }
        /** The field glides to the room that a longer or shorter title leaves. */
        private void glide() {
            was = wide > 0 ? wide : -1;
            if (slide != null) slide.cancel();
            requestLayout();
            if (!u.fx.enabled() || was < 0 || fold == 0) { morph = 1; return; }
            slide = ValueAnimator.ofFloat(0, 1);
            slide.setInterpolator(Motion.EFFECT);
            slide.setDuration(Motion.EFFECT.millis);
            slide.addUpdateListener(v -> { morph = (float) v.getAnimatedValue(); move(); });
            slide.start();
        }
        private void reveal(boolean on) {
            if (on) prepare();
            float from = shown, to = on ? 1 : 0;
            if (reveal != null) reveal.cancel();
            if (!u.fx.enabled() || !isLaidOut()) { shown = to; rim(); move(); return; }
            reveal = ValueAnimator.ofFloat(0, 1);
            reveal.setInterpolator(Motion.EFFECT);
            reveal.setDuration(Motion.EFFECT.millis);
            reveal.addUpdateListener(v -> { shown = from + (to - from) * (float) v.getAnimatedValue(); rim(); move(); });
            reveal.start();
        }
        /** The field that is being written in has an edge. */
        private void rim() { edge.setStroke(shown > 0 ? u.dp(2) : 0, Ui.alpha(u.accent, clamp(shown))); }
        /** 1 while the search field covers the folded title. */
        private float shown;

        // Filters

        /** Chips keep their view, so focus and scroll stay where they are. */
        void chips(ArchiveGrid.Model m) {
            List<String> wanted = new ArrayList<>(Arrays.asList("all", "photo", "video", "liked"));
            if (m.sites.size() > 1 || !ask.site.isEmpty()) for (String s : m.sites) wanted.add("s" + s);
            for (String s : m.authors) wanted.add("a" + s);
            List<String> now = new ArrayList<>();
            for (Chip c : chips) now.add(c.key);
            if (!wanted.equals(now)) {
                Map<String, Chip> old = new HashMap<>();
                for (Chip c : chips) old.put(c.key, c);
                chips.clear();
                line.removeAllViews();
                String before = "";
                for (String key : wanted) {
                    Chip c = old.get(key);
                    if (c == null) c = new Chip(key);
                    chips.add(c);
                    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.W, Ui.W);
                    // A little more room where the subject changes.
                    boolean turn = !before.isEmpty() && (before.equals("liked") || before.charAt(0) != key.charAt(0) && key.charAt(0) == 'a' && before.charAt(0) == 's');
                    p.setMarginStart(before.isEmpty() ? 0 : u.dp(turn ? 16 : 8));
                    line.addView(c, p);
                    before = key;
                }
            }
            mark();
        }
        /** The line is measured once for the new state, then everything goes from where it was to its place. */
        void mark() {
            boolean turns = false, run = u.fx.enabled() && isLaidOut() && !line.isLayoutRequested();
            for (Chip c : chips) {
                turns |= !Boolean.valueOf(on(c.key)).equals(c.on);
                run &= c.on != null;
            }
            if (!turns) return;
            if (turn != null) turn.cancel();
            for (Chip c : chips) {
                if (run) c.hold();
                c.set(on(c.key));
                if (!run) c.go(1);
            }
            if (!run) return;
            ValueAnimator go = turn = ValueAnimator.ofFloat(0, 1);
            go.setInterpolator(Motion.QUICK);
            go.setDuration(Motion.QUICK.millis);
            go.addUpdateListener(v -> { for (Chip c : chips) c.go((float) v.getAnimatedValue()); });
            line.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    line.getViewTreeObserver().removeOnPreDrawListener(this);
                    if (turn != go) return true;
                    for (Chip c : chips) c.go(0);
                    go.start();
                    return true;
                }
            });
        }
        private ValueAnimator turn;
        private boolean on(String key) {
            switch (key) {
                case "all": return !ask.narrow();
                case "photo": return ask.kind == 1;
                case "video": return ask.kind == 2;
                case "liked": return ask.liked;
                default: return key.substring(1).equals(key.charAt(0) == 's' ? ask.site : ask.author);
            }
        }
        private void choose(String key) {
            boolean was = on(key);
            switch (key) {
                case "all":
                    if (was) { grid.top(); return; }
                    ask.kind = 0;
                    ask.liked = false;
                    ask.site = ask.author = "";
                    break;
                case "photo": ask.kind = was ? 0 : 1; break;
                case "video": ask.kind = was ? 0 : 2; break;
                case "liked": ask.liked = !was; break;
                default:
                    if (key.charAt(0) == 's') ask.site = was ? "" : key.substring(1);
                    else ask.author = was ? "" : key.substring(1);
            }
            mark();
            ask(true);
            // A filter that was half out of sight comes in whole, with a little of the next one.
            strip.post(() -> {
                for (Chip c : chips) if (c.key.equals(key)) {
                    int spare = u.dp(48), from = c.getLeft() + strip.getPaddingLeft() - spare, to = c.getRight() + strip.getPaddingLeft() + spare - strip.getWidth(), now = strip.getScrollX();
                    int next = now > from ? from : now < to ? to : now;
                    if (u.fx.enabled()) strip.smoothScrollTo(next, 0); else strip.scrollTo(next, 0);
                }
            });
        }

        /** A filter: tint, a heavier word and a tick when it is on, 40 dp to see and 48 to touch. The mark of a site gives its place to the tick. */
        private final class Chip extends LinearLayout {
            final String key;
            Boolean on;
            private final TextView label;
            private final View mark, slot;
            private final RivaIcon tick = u.pict("tick", u.onTint, 16);
            private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            /** How chosen it looks, 0..1, and how wide it is drawn. */
            private float amount, wide = -1;
            /** What was on screen before the last change: place in the line, width, place of the word, amount. */
            private float left, width, word, much;

            Chip(String key) {
                super(a);
                this.key = key;
                setGravity(Gravity.CENTER_VERTICAL);
                setMinimumHeight(u.dp(48));
                // The word travels over the padding while the width moves.
                setClipChildren(false);
                setClipToPadding(false);
                char kind = key.charAt(0);
                boolean site = kind == 's', author = kind == 'a' && !key.equals("all");
                u.pad(this, site ? 6 : 16, 8, 16, 8);
                mark = !site ? null : key.equals("sImport") ? u.badge("phone", Forms.Kind.PEBBLE, u.tint, u.onTint, 28) : u.site(key.substring(1), 28);
                slot = site ? mark : new View(a);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(u.dp(site ? 28 : 16), u.dp(site ? 28 : 16));
                p.setMarginEnd(u.dp(site ? 8 : 6));
                addView(slot, p);
                label = u.one(key.equals("all") ? a.getText(R.string.archive_everything) : key.equals("photo") ? a.getText(R.string.archive_photos) :
                        key.equals("video") ? a.getText(R.string.archive_videos) : key.equals("liked") ? a.getText(R.string.archive_favorites) :
                        author ? Say.who(key.substring(1)) : site(key.substring(1)), 14, false, u.ink);
                label.setMaxWidth(u.dp(190));
                addView(label, Ui.W, Ui.W);
                // The shape is for the finger and the keyboard. The fill is drawn here, because its width moves.
                setBackground(new Ui.Inset(u.shape(u.surface, 20), 0, u.dp(4)));
                u.press(this, () -> choose(key));
                setBackground(null);
                setWillNotDraw(false);
                setAccessibilityDelegate(new AccessibilityDelegate() {
                    @Override public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo n) {
                        super.onInitializeAccessibilityNodeInfo(v, n);
                        n.setClassName(android.widget.ToggleButton.class.getName());
                        n.setContentDescription(label.getText());
                        n.setCheckable(true);
                        n.setChecked(on != null && on);
                    }
                });
            }
            void set(boolean value) {
                if (on != null && on == value) return;
                on = value;
                setSelected(value);
                label.setTypeface(value ? u.heavy : u.regular);
                if (mark == null) slot.setVisibility(value ? INVISIBLE : GONE);
            }
            private boolean rtl() { return line.getLayoutDirection() == LAYOUT_DIRECTION_RTL; }
            /** Distance from the start of the line, and of the word from the start of the chip. */
            private float left() { return rtl() ? line.getWidth() - getRight() : getLeft(); }
            private float word() { return rtl() ? getWidth() - label.getRight() : label.getLeft(); }
            void hold() {
                int way = rtl() ? -1 : 1;
                left = left() + way * getTranslationX();
                width = wide < 0 ? getWidth() : wide;
                word = word() + way * label.getTranslationX();
                much = amount;
            }
            /** From what was held, at 0, to how things are, at 1. */
            void go(float t) {
                int way = rtl() ? -1 : 1;
                amount = clamp(t >= 1 ? on ? 1 : 0 : much + ((on ? 1 : 0) - much) * t);
                setTranslationX(t >= 1 ? 0 : way * (left - left()) * (1 - t));
                label.setTranslationX(t >= 1 ? 0 : way * (word - word()) * (1 - t));
                wide = t >= 1 ? -1 : width + (getWidth() - width) * t;
                label.setTextColor(Ui.mix(u.ink, u.onTint, amount));
                if (mark != null) mark.setAlpha(1 - amount);
                tick.reveal(amount);
                invalidate();
            }
            @Override protected void onDraw(Canvas c) {
                float w = wide < 0 ? getWidth() : wide, from = rtl() ? getWidth() - w : 0, up = u.dp(4), round = getHeight() / 2f - up;
                fill.setColor(Ui.mix(u.surface, u.tint, amount));
                c.drawRoundRect(from, up, from + w, getHeight() - up, round, round, fill);
                if (amount <= 0) return;
                // Always 6 dp before the word.
                float at = u.dp(mark == null ? 16 : 6 + 28 + 8 - 6 - 16);
                int save = c.save();
                c.translate(rtl() ? getWidth() - at - tick.getIntrinsicWidth() : at, (getHeight() - tick.getIntrinsicHeight()) / 2f);
                tick.setAlpha(Math.round(255 * amount));
                tick.draw(c);
                c.restoreToCount(save);
            }
        }
        private float clamp(float v) { return Math.max(0, Math.min(1, v)); }

        // Places

        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws), free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            if (w != across) { across = w; fit(); }
            title.measure(free, free);
            count.measure(MeasureSpec.makeMeasureSpec(Math.max(0, w - safe.left - safe.right - 2 * side()), MeasureSpec.AT_MOST), free);
            usual.measure(free, free);
            special.measure(free, free);
            strip.setPadding(safe.left + side(), 0, safe.right + side(), 0);
            strip.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), free);
            int row = bare ? 0 : strip.getMeasuredHeight() + u.dp(4);
            folded = bar() + tall(true) + (bare ? u.dp(8) : gap()) + row;
            open = flat ? folded : fieldTop() + (bare ? 0 : tall(false) + u.dp(8)) + row;
            if (bare) folded = open;
            setMeasuredDimension(w, open);
        }
        private int side() { return u.dp(u.margin()); }
        private int bar() { return safe.top + u.dp(large ? 18 : flat ? 16 : 6); }
        private int gap() { return u.dp(large ? 8 : 4); }
        private int across;
        /** Height of the field, more only for very large text. */
        private int tall(boolean small) { return Math.max(u.dp(large || !small ? 56 : 48), Math.round(search.getPaint().getFontSpacing()) + u.dp(16)); }
        private int top() { return safe.top + u.dp(18); }
        private int fieldTop() { return top() + title.getMeasuredHeight() + (stack ? u.dp(4) + count.getMeasuredHeight() : 0) + u.dp(16); }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { place(); }

        void fold(float value) {
            if (flat || value == fold) return;
            fold = value;
            move();
        }
        /** layout() would make a child forget that it still has to be measured. The pass on its way ends up here anyway. */
        private void move() { if (isLaidOut() && !isLayoutRequested()) place(); }

        /** Every position comes from the fold and from the search, so nothing is measured by the parent while scrolling. */
        private void place() {
            if (getWidth() == 0) return;
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            float c = bare && !flat ? 0 : fold;
            int tall = Math.round(flat ? tall(true) : mix(tall(false), tall(true), c)), from = side() + (rtl ? safe.right : safe.left), to = getWidth() - side() - (rtl ? safe.left : safe.right);
            int bar = bar(), tw = title.getMeasuredWidth(), th = title.getMeasuredHeight(), acts = usual.getMeasuredWidth();
            // Icons sit in 48 dp boxes: their drawing, not the box, lines up with the margin.
            int actsX = to - acts + u.dp(12);
            float small = Math.min(big, TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, large ? 30 : flat ? 22 : 20, getResources().getDisplayMetrics()) / title.getTextSize());
            small = Math.min(small, (actsX - from - tall - u.dp(14)) / (float) Math.max(1, tw));
            float size = mix(big, small, c), high = th * size, words = flat ? count.getMeasuredHeight() + u.dp(2) : 0;
            // A shorter title stands on the same line.
            float titleY = mix(top() + title.getBaseline() * (1 - big), bar + (tall - high - words) / 2f, c);
            title.setPivotX(rtl ? tw : 0);
            title.setScaleX(size);
            title.setScaleY(size);
            put(title, from, Math.round(titleY), tw, th, rtl);
            if (flat || !beside) put(count, from, Math.round(titleY + high + u.dp(flat ? 2 : 4)), count.getMeasuredWidth(), count.getMeasuredHeight(), rtl);
            else put(count, from + Math.round(tw * size) + u.dp(10), Math.round(titleY + title.getBaseline() * size) - count.getBaseline(), count.getMeasuredWidth(), count.getMeasuredHeight(), rtl);
            int most = u.dp(large ? 720 : 560), full = Math.min(most, to - from);
            float titled = Math.max(tw * small, flat ? count.getMeasuredWidth() : 0), room = actsX - from - titled - u.dp(large ? 28 : 14);
            // With this much room beside the title, search has no reason to cover it.
            float over = flat && room >= u.dp(320) ? 0 : shown, hide = over * c;
            title.setAlpha((1 - hide) * (rolls ? 1 : mix(.3f, 1, come)));
            count.setAlpha(flat ? 1 - hide : beside || stack ? Math.max(0, 1 - c * 2.6f) : 0);
            int actsY = Math.round(mix(top() + (th - usual.getMeasuredHeight()) / 2f, bar + (tall - usual.getMeasuredHeight()) / 2f, c));
            for (View v : new View[]{usual, special}) {
                put(v, actsX, actsY, v.getMeasuredWidth(), v.getMeasuredHeight(), rtl);
                if (v.getVisibility() == GONE) continue;
                v.setAlpha((1 - hide) * come);
                v.setVisibility(hide > .98f ? INVISIBLE : VISIBLE);
            }

            // Folded, the field takes the room beside the title, or waits there as a round button when there is little.
            float aim = room < u.dp(128) ? tall : Math.min(most, room);
            wide = was < 0 ? aim : mix(was, aim, morph);
            float w1 = mix(wide, full, over), x1 = mix(actsX - wide, from, over);
            float w = mix(full, w1, c), x = mix(from, x1, c), y = mix(fieldTop(), bar, c);
            field.setVisibility(bare ? GONE : VISIBLE);
            strip.setVisibility(bare ? GONE : VISIBLE);
            if (bare) { invalidate(); return; }
            field.measure(MeasureSpec.makeMeasureSpec(Math.round(w), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(tall, MeasureSpec.EXACTLY));
            put(field, Math.round(x), Math.round(y), Math.round(w), tall, rtl);
            int stripY = Math.round(y) + tall + Math.round(mix(u.dp(8), gap(), c));
            strip.layout(0, stripY, getWidth(), stripY + strip.getMeasuredHeight());
            invalidate();
        }
        private float mix(float a, float b, float t) { return a + (b - a) * t; }
        private void put(View v, int x, int y, int w, int h, boolean rtl) {
            int l = rtl ? getWidth() - x - w : x;
            v.layout(l, y, l + w, y + h);
        }
        private int low() { return Math.round(open + (folded - open) * (bare ? 0 : fold)); }
        @Override protected void onDraw(Canvas c) { c.drawRect(0, 0, getWidth(), low(), back); }

        // The list follows a finger that starts on the bar.

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                downY = last = e.getY();
                if (speed != null) speed.recycle();
                speed = VelocityTracker.obtain();
                speed.addMovement(e);
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && grid.model != null) {
                float dy = Math.abs(e.getY() - downY);
                if (dy > slop && dy > Math.abs(e.getX() - downX) * 1.4f) { last = e.getY(); return true; }
            }
            return false;
        }
        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (speed != null) speed.addMovement(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (e.getY() > low()) return false;
                    grid.stopScroll();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (Math.abs(e.getY() - downY) < slop && last == downY) return true;
                    quiet();
                    grid.scrollBy(0, Math.round(last - e.getY()));
                    last = e.getY();
                    return true;
                default:
                    if (speed == null) return true;
                    speed.computeCurrentVelocity(1000);
                    int v = Math.round(-speed.getYVelocity());
                    speed.recycle();
                    speed = null;
                    if (last == downY || !grid.fling(0, v)) grid.rest();
                    return true;
            }
        }
    }
}
