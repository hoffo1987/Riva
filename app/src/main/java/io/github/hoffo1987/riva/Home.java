package io.github.hoffo1987.riva;

import android.Manifest;
import android.annotation.SuppressLint;
import android.animation.ValueAnimator;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The bay on top, the page that rises over it below: link, what is arriving, what has arrived. */
final class Home extends Screen {
    private static final int ROWS = 3, RECENT = 12;
    /** The widest column of words and rows that is still easy to read, and two of them side by side. */
    private static final int COLUMN = 640, PAIR = 1120;
    /** How long a finished request stays among the ones that move. */
    private static final long FRESH = 90_000;

    private FrameLayout stage;
    private Bay bay;
    private Bay.Shore shore;
    private LinearLayout head, page, body, main, field, arrivals, rows, recents, start;
    private TextView line;
    private View sea;
    private ScrollView scroll;
    private EditText link;
    /** A link that was not used comes back to its field. */
    void put(String url) { link.setText(url); }
    private Key key;
    private LinearLayout problem;
    private TextView more, reason;
    private View notice;
    private final Rect safe = new Rect();
    /** Keeps the clock clear of what passes under it. */
    private View veil;
    /** Around the page while the keyboard is on the page itself and not on something in it. */
    private View rim;
    private List<Download> latest = new ArrayList<>();
    private boolean loaded;
    private HorizontalScrollView shelf;
    /** The pictures of the shelf, all of them Tile. */
    private LinearLayout tiles;
    /** Files whose picture is already in a row above the shelf. They go on the shelf when the row leaves. */
    private final Set<Uri> held = new HashSet<>();
    private final Runnable later = () -> downloads(latest);
    /** Nothing saved yet: the scene is lower and leaves room for the three steps. Never changes while the page is there. */
    private boolean first;

    Home(MainActivity a) { super(a); }

    /** A wide window that is also tall: what arrives on one side, the sites on the other. */
    private boolean pair() { return !u.landscape() && u.widthDp() >= 840; }
    /** Where everything on this page begins and ends, in dp from the edge: the name over the bay, the link, the rows. */
    private int edge() { return u.landscape() ? u.margin() : Math.max(u.margin(), (u.widthDp() - (pair() ? PAIR : COLUMN)) / 2); }
    /** Width in dp of a column. */
    private float room(boolean sites) {
        if (u.landscape()) return u.widthDp() * .54f - 2 * u.margin();
        float all = u.widthDp() - 2 * edge();
        return pair() ? (all - 32) * (sites ? 5 : 7) / 12 : all;
    }

    @Override View build() {
        first = a.prefs().getInt("recent", 0) == 0;
        stage = new FrameLayout(a);
        stage.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            // Another theme has made another page: this one has nothing left to do.
            @Override public void onViewDetachedFromWindow(View v) { stage.removeCallbacks(later); }
        });
        shore = new Bay.Shore(u, u.bg);
        bay = new Bay(u, shore);
        stage.addView(bay);
        head = u.col();
        // Text over the sky, not over the page.
        int ink = u.dark ? 0xfffbf9ff : 0xff131f4a;
        TextView name = start(u.name(a.getText(R.string.app_name)));
        name.setTextColor(ink);
        u.add(head, name);
        u.gap(head, 4);
        String who = a.prefs().getString("name", "").trim();
        line = start(u.text(who.isEmpty() ? a.getText(R.string.home_line) : a.getString(R.string.hello, who), u.tight() ? 14 : 16, false, ink));
        line.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
        u.add(head, line);
        head.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> bay.title(b));
        head.setId(R.id.home_head);
        // Without this a screen reader does not know the head, and "after the head" would be after nothing.
        head.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        stage.addView(head);

        scroll = new ScrollView(a) {
            /** What the keyboard reaches comes out from under the clock and the dock. */
            @Override protected int computeScrollDeltaToGetChildRectOnScreen(Rect r) {
                return super.computeScrollDeltaToGetChildRectOnScreen(new Rect(r.left, r.top - safe.top - u.dp(8), r.right, r.bottom + safe.bottom));
            }
        };
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        // The page lies over the name, and is read after it.
        scroll.setAccessibilityTraversalAfter(R.id.home_head);
        page = u.col();
        scroll.addView(page, Ui.M, Ui.W);
        stage.addView(scroll);
        veil = new View(a);
        veil.setBackground(new Dock.Haze(u.bg, u.dp(8)));
        stage.addView(veil);
        // When the arrow keys scroll the page, a line around it says so: the grey sheet of the system would cover it all.
        scroll.setDefaultFocusHighlightEnabled(false);
        GradientDrawable ring = u.shape(0, 0);
        ring.setStroke(u.dp(3), u.accent);
        rim = new View(a);
        rim.setBackground(ring);
        rim.setVisibility(View.GONE);
        stage.addView(rim);
        // Not for the focus that a window gives away by itself when it opens.
        scroll.setOnFocusChangeListener((v, on) -> rim.setVisibility(on && v.hasWindowFocus() ? View.VISIBLE : View.GONE));
        sea = new Bay.Water(bay);
        sea.setOnClickListener(v -> u.buzz(v, HapticFeedbackConstants.CLOCK_TICK));
        if (!u.landscape()) {
            u.add(page, sea);
            u.add(page, shore);
        }
        body = u.col();
        body.setBackgroundColor(u.bg);
        body.addOnLayoutChangeListener((v, l, t, right, b, ol, ot, or, ob) -> veil());
        u.add(page, body);

        body();
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            veil();
            if (u.landscape()) { bay.wake(); return; }
            // The bay sinks at half speed while the page comes up over it.
            bay.lift(y);
            head.setTranslationY(-y * .62f);
            head.setAlpha(Math.max(0, 1 - y / (float) u.dp(130)));
        });
        library();
        return view = stage;
    }

    /** Rows pass under the clock without touching it. Above the page the sky stays as it is. */
    private void veil() { veil.setClipBounds(new Rect(0, Math.max(0, body.getTop() - scroll.getScrollY()), Integer.MAX_VALUE, Integer.MAX_VALUE)); }
    /** From the side where reading starts, also when the words are of a language that goes the other way. */
    private static TextView start(TextView t) {
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return t;
    }

    private void block(LinearLayout in, View v, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.M, Ui.W);
        p.topMargin = u.dp(top);
        in.addView(v, p);
    }

    private void body() {
        LinearLayout side = main = body;
        if (pair()) {
            LinearLayout both = u.row();
            both.setGravity(Gravity.TOP);
            both.addView(main = u.col(), new LinearLayout.LayoutParams(0, Ui.W, 7));
            u.gap(both, 32);
            both.addView(side = u.col(), new LinearLayout.LayoutParams(0, Ui.W, 5));
            block(body, both, 0);
        }
        field = u.row();
        field.setBackground(u.shape(u.surface, 32));
        field.setMinimumHeight(u.dp(64));
        u.pad(field, 8, 6, 6, 6);
        ImageView chain = u.icon("link", u.muted, 24);
        u.add(field, chain, 48, 48);
        link = new EditText(a);
        u.caret(link);
        link.setBackground(null);
        link.setTypeface(u.regular);
        link.setTextSize(16);
        link.setTextColor(u.ink);
        link.setHintTextColor(u.muted);
        link.setHint(R.string.link_hint);
        link.setSingleLine();
        link.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        link.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        link.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        link.setPaddingRelative(0, 0, u.dp(8), 0);
        link.setMinHeight(u.dp(52));
        u.flex(field, link);
        link.setOnFocusChangeListener((v, on) -> { u.swap(chain, "link", on ? u.accent : u.muted, 24); edgeOfField(); });
        block(main, field, 0);
        u.add(field, key = new Key(), Key.SIDE, Key.SIDE);
        // With very large words the drawing of a chain leaves its place to them.
        if (56 + 8 + Key.SIDE + 6 + link.getPaint().measureText(a.getString(R.string.link_hint)) / u.density > room(false)) {
            chain.setVisibility(View.GONE);
            u.pad(field, 20, 6, 6, 6);
        }
        problem = u.row();
        problem.setGravity(Gravity.TOP);
        u.pad(problem, 20, 12, 20, 0);
        u.add(problem, u.icon("info", u.error, 20), 20, 20);
        u.gap(problem, 8);
        reason = start(u.text("", 14, false, u.error));
        reason.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        u.flex(problem, reason);
        problem.setVisibility(View.GONE);
        block(main, problem, 0);
        edgeOfField();
        link.setOnEditorActionListener((v, id, e) -> { send(); return true; });
        link.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int b, int c, int d) {}
            @Override public void onTextChanged(CharSequence s, int b, int c, int d) {}
            @Override public void afterTextChanged(Editable s) {
                calm();
                key.turn(s.toString().trim().length() > 0);
            }
        });

        arrivals = u.col();
        rows = u.col();
        u.add(arrivals, rows);
        more = u.plain("", a::arrivals);
        u.add(arrivals, more, Ui.W, Ui.W);
        ((LinearLayout.LayoutParams) more.getLayoutParams()).gravity = Gravity.CENTER_HORIZONTAL;
        notice = ask();
        u.add(arrivals, notice);
        ((LinearLayout.LayoutParams) notice.getLayoutParams()).topMargin = u.dp(12);
        arrivals.setVisibility(View.GONE);
        block(main, arrivals, 12);

        recents = u.col();
        block(main, recents, 32);
        start = u.col();
        block(main, start, 32);
        block(side, sites(), side == main ? 32 : 0);
    }

    /** One line around the field: hardly there, the accent while it is written in, the color of an error. */
    private void edgeOfField() {
        boolean bad = problem != null && problem.getVisibility() == View.VISIBLE, on = link.hasFocus();
        ((GradientDrawable) field.getBackground()).setStroke(u.dp(bad || on ? 2 : 1), bad ? u.error : on ? u.accent : u.hairline);
    }

    /** At the end of the field: it pastes while the field is empty, and turns into the arrow that saves when there is something
     * in it. Nothing reads the clipboard before a touch. */
    @SuppressLint("ViewConstructor")
    private final class Key extends FrameLayout {
        static final int SIDE = 52;
        private final ImageView paste, send;
        private final Swell melt = new Swell(u.fx, 0, .9, 700, .004f, this::melt);

        Key() {
            super(a);
            paste = u.action("paste", a.getText(R.string.paste_and_save), u.accent, 0, 48, a::paste);
            addView(paste, u.frame(48, 48, Gravity.CENTER));
            send = u.action("arrow", a.getText(R.string.save_link), u.onAccent, u.accent, SIDE, Home.this::send);
            send.setVisibility(GONE);
            addView(send, Ui.M, Ui.M);
        }
        void turn(boolean on) {
            if (melt.target == (on ? 1 : 0)) return;
            if (isLaidOut()) melt.to(on ? 1 : 0); else melt.jump(on ? 1 : 0);
        }
        private void melt(float t) {
            float on = Math.max(0, Math.min(1, t));
            // Whoever reads the page by ear finds one button at a time.
            paste.setVisibility(on < 1 ? VISIBLE : GONE);
            paste.setAlpha(Math.max(0, 1 - 2 * on));
            send.setVisibility(on > 0 ? VISIBLE : GONE);
            send.setAlpha(on);
            send.setScaleX(.7f + .3f * t);
            send.setScaleY(.7f + .3f * t);
        }
    }

    // Link

    private void send() {
        String text = link.getText().toString();
        if (!a.save(text, false)) {
            wrong(R.string.link_unknown);
            u.buzz(link, Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.LONG_PRESS);
            return;
        }
        link.setText("");
        keyboard(false);
        link.clearFocus();
    }
    /** Nothing useful in the clipboard: let the person type or paste by hand. */
    void type(int message) {
        link.requestFocus();
        keyboard(true);
        wrong(message);
    }
    private void wrong(int message) {
        reason.setText(message);
        problem.setVisibility(View.VISIBLE);
        edgeOfField();
        clear();
        if (!u.fx.enabled()) return;
        // Once to each side, and it settles.
        ValueAnimator no = ValueAnimator.ofFloat(0, 1);
        no.setDuration(320);
        no.setInterpolator(null);
        no.addUpdateListener(v -> {
            float t = (float) v.getAnimatedValue();
            field.setTranslationX(u.dp(6) * (1 - t) * (float) Math.sin(t * 4 * Math.PI));
        });
        no.start();
    }
    /** The field, and what is said under it, stay between the clock and the keyboard. */
    private void clear() {
        scroll.post(() -> {
            View last = problem.getVisibility() == View.VISIBLE ? problem : field;
            Rect top = new Rect(), end = new Rect(0, 0, 0, last.getHeight());
            page.offsetDescendantRectToMyCoords(field, top);
            page.offsetDescendantRectToMyCoords(last, end);
            int y = scroll.getScrollY(), least = end.bottom + u.dp(12) + safe.bottom - scroll.getHeight(), most = top.top - u.dp(8) - safe.top;
            int to = Math.max(0, Math.min(most, Math.max(least, y)));
            if (to == y) return;
            if (u.fx.enabled()) scroll.smoothScrollTo(0, to); else scroll.scrollTo(0, to);
        });
    }
    /** What was wrong with the last paste is over. */
    void calm() {
        if (problem == null || problem.getVisibility() == View.GONE) return;
        problem.setVisibility(View.GONE);
        edgeOfField();
    }
    private void keyboard(boolean show) {
        InputMethodManager m = a.getSystemService(InputMethodManager.class);
        if (show) link.post(() -> m.showSoftInput(link, 0));
        else m.hideSoftInputFromWindow(link.getWindowToken(), 0);
    }

    // Arrivals

    @Override void downloads(List<Download> all) {
        latest = all;
        bay.fleet(all);
        List<Download> now = new ArrayList<>();
        long clock = System.currentTimeMillis(), next = Long.MAX_VALUE;
        for (Download d : all) {
            boolean fresh = d.state == Download.State.DONE && d.updated > clock - FRESH;
            if (fresh) next = Math.min(next, d.updated + FRESH - clock);
            if (fresh || d.state.active() || d.state.asks() || d.state == Download.State.FAILED || d.state == Download.State.PARTIAL) now.add(d);
        }
        // What waits for the person comes first, what is over comes last.
        now.sort((x, y) -> rank(x) - rank(y));
        int extra = Math.max(0, now.size() - ROWS);
        if (extra > 0) {
            // What is on its way and what has just arrived always have a place: old failures must not take it.
            Download going = null, home = null;
            for (Download d : now) {
                if (going == null && d.state.active()) going = d;
                if (d.state == Download.State.DONE && (home == null || d.updated > home.updated)) home = d;
            }
            now = new ArrayList<>(now.subList(0, ROWS));
            int last = ROWS;
            if (home != null && !now.contains(home)) now.set(--last, home);
            if (going != null && !now.contains(going)) now.set(--last, going);
        }
        stage.removeCallbacks(later);
        if (next < Long.MAX_VALUE) stage.postDelayed(later, next + 50);
        // The same picture never stands twice on this page.
        held.clear();
        for (Download d : now) if (d.state == Download.State.DONE && d.files.size() == 1) held.add(d.files.get(0).uri);
        Wake.ease(u, main);
        DownloadRow.sync(u, rows, now, a.library, a::open, true);
        more.setVisibility(extra > 0 ? View.VISIBLE : View.GONE);
        if (extra > 0) more.setText(a.getResources().getQuantityString(R.plurals.more_downloads, extra, extra));
        arrivals.setVisibility(now.isEmpty() ? View.GONE : View.VISIBLE);
        boolean moving = false;
        for (Download d : all) moving |= d.state.active();
        notice.setVisibility(moving && mayAsk() ? View.VISIBLE : View.GONE);
        if (loaded) library(); else steps();
    }
    private static int rank(Download d) {
        return d.state.asks() ? 0 : d.state == Download.State.FAILED || d.state == Download.State.PARTIAL ? 1 : d.state.active() ? 2 : 3;
    }

    private boolean mayAsk() {
        return Build.VERSION.SDK_INT >= 33 && !a.prefs().getBoolean("asked_notice", false) &&
                a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED;
    }
    private View ask() {
        LinearLayout card = u.col();
        card.setBackground(u.shape(u.surface, 28));
        u.pad(card, 16, 16, 8, 8);
        LinearLayout words = u.row();
        if (!u.tight()) {
            u.add(words, u.icon("bell", u.muted, 24), 48, 48);
            u.gap(words, 16);
        }
        TextView t = u.text(R.string.notice_ask, 14, false, u.ink);
        u.pad(t, 0, 0, 8, 0);
        u.flex(words, t);
        u.add(card, words);
        LinearLayout choices = u.row();
        choices.setGravity(Gravity.END);
        u.add(choices, u.plain(R.string.no_thanks, () -> answer(false)), Ui.W, Ui.W);
        u.add(choices, u.plain(R.string.notice_yes, () -> answer(true)), Ui.W, Ui.W);
        u.add(card, choices);
        return card;
    }
    private void answer(boolean yes) {
        a.prefs().edit().putBoolean("asked_notice", true).apply();
        notice.setVisibility(View.GONE);
        if (yes && Build.VERSION.SDK_INT >= 33) a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
    }

    // Recents

    @Override void library() {
        if (recents == null) return;
        // Until the files are read, their place is kept: nothing below may jump.
        boolean wait = a.items == null;
        int kept = a.prefs().getInt("recent", 0);
        if (wait && kept == 0) return;
        List<Library.Item> items = wait ? Collections.nCopies(kept, null) : a.items;
        List<Integer> places = new ArrayList<>();
        for (int i = 0; i < items.size() && places.size() < RECENT; i++) if (wait || !coming(items.get(i))) places.add(i);
        if (!wait) {
            loaded = true;
            int known = Math.min(RECENT, items.size());
            if (known != kept) a.prefs().edit().putInt("recent", known).apply();
        }
        recents.setVisibility(places.isEmpty() ? View.GONE : View.VISIBLE);
        steps();
        if (shelf == null) {
            if (places.isEmpty()) return;
            strip();
        }
        // A picture that stays on the shelf is the same view: it does not blink, and the shelf stays where it was scrolled.
        boolean filled = shelf.isLaidOut() && tiles.getChildCount() > 0 && tile(0).item != null, changed = false;
        Runnable back = shelf.isLaidOut() ? hold() : null;
        for (int i = tiles.getChildCount() - 1; i >= 0; i--) {
            boolean stays = false;
            for (int k = 0; k < places.size() && !stays; k++) stays = tile(i).shows(items.get(places.get(k)));
            if (stays) continue;
            tiles.removeViewAt(i);
            changed = true;
        }
        for (int i = 0; i < places.size(); i++) {
            Library.Item item = items.get(places.get(i));
            Tile t = null;
            for (int k = i; k < tiles.getChildCount() && t == null; k++) if (tile(k).shows(item)) t = tile(k);
            if (t == null) {
                t = new Tile();
                if (filled) u.fx.fadeIn(t);
            }
            if (tiles.indexOfChild(t) != i) {
                tiles.removeView(t);
                tiles.addView(t, i);
                changed = true;
            }
            t.bind(item, places.get(i), i == 0, i == places.size() - 1);
        }
        if (!changed || back == null) return;
        shelf.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                v.removeOnLayoutChangeListener(this);
                back.run();
            }
        });
    }
    /** Its picture is in a row above the shelf, or will be in a moment: a file is in the archive a little before its row knows. */
    private boolean coming(Library.Item item) {
        if (held.contains(item.uri)) return true;
        // A picture of before stays on the shelf while its post is saved again.
        for (int i = 0; shelf != null && i < tiles.getChildCount(); i++) if (tile(i).shows(item)) return false;
        for (Download d : latest) if (d.state.active()) {
            for (Download.Saved f : d.files) if (f.uri.equals(item.uri)) return true;
            if (item.date <= d.created - 1000) continue;
            if (d.key != null && d.key.equals(item.key)) return true;
            // Not even its notes are written yet.
            if (d.state == Download.State.SAVING && item.key == null && item.page == null && d.origin.equals(item.origin)) return true;
        }
        return false;
    }
    /** Notes which picture is in front of the shelf now. What it returns puts it there again, once the shelf is laid out. */
    private Runnable hold() {
        boolean rtl = a.rtl();
        int x = shelf.getScrollX();
        if (!shelf.canScrollHorizontally(rtl ? 1 : -1)) return () -> shelf.scrollTo(rtl ? tiles.getWidth() : 0, 0);
        List<Tile> seen = new ArrayList<>();
        List<Integer> at = new ArrayList<>();
        for (int i = 0; i < tiles.getChildCount(); i++) if (tile(i).getRight() > x) {
            seen.add(tile(i));
            at.add(tile(i).getLeft() - x);
        }
        return () -> {
            for (int i = 0; i < seen.size(); i++) if (seen.get(i).getParent() == tiles) {
                shelf.scrollTo(seen.get(i).getLeft() - at.get(i), 0);
                return;
            }
        };
    }
    /** The title and the empty strip under it. */
    private void strip() {
        LinearLayout top = u.row();
        u.flex(top, start(u.section(R.string.recent)));
        TextView all = u.plain(R.string.all, () -> a.go(1));
        u.add(top, all, Ui.W, Ui.W);
        // The words end where the pictures end, the place to touch goes on: 48 high, which comes out of the space around the title.
        ((LinearLayout.LayoutParams) all.getLayoutParams()).setMarginEnd(-all.getPaddingEnd());
        int spare = Math.max(0, Math.round((48 - 28 * u.fontScale) / 2));
        top.setMinimumHeight(u.dp(48));
        top.setClipChildren(false);
        u.add(recents, top);
        ((LinearLayout.LayoutParams) recents.getLayoutParams()).topMargin = u.dp(32 - spare);
        u.gap(recents, 12 - spare);
        shelf = new HorizontalScrollView(a);
        shelf.setHorizontalScrollBarEnabled(false);
        // The keyboard goes from one picture to the next, the strip follows.
        shelf.setFocusable(false);
        shelf.setClipToPadding(false);
        int side = u.dp(edge());
        // The strip bleeds to both edges of the screen.
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.M, Ui.W);
        if (!pair()) {
            p.leftMargin = p.rightMargin = -side;
            shelf.setPadding(side, 0, side, 0);
        }
        recents.setClipChildren(false);
        recents.setClipToPadding(false);
        body.setClipToPadding(false);
        body.setClipChildren(false);
        shelf.addView(tiles = u.row());
        recents.addView(shelf, p);
    }
    private Tile tile(int i) { return (Tile) tiles.getChildAt(i); }

    /** One picture of the shelf, or its place while the files are read. */
    @SuppressLint("ViewConstructor")
    private final class Tile extends FrameLayout {
        /** Null until the files are read. */
        Library.Item item;
        /** Its place in the archive. */
        int index;
        private boolean first, last, large;

        Tile() {
            super(a);
            setClipToOutline(true);
        }
        /** Another size or another length is another file. */
        boolean shows(Library.Item i) {
            return i == null || item == null ? i == item : item.uri.equals(i.uri) && item.bytes == i.bytes && item.duration == i.duration;
        }
        void bind(Library.Item i, int place, boolean first, boolean last) {
            boolean fresh = getBackground() == null, empty = item == null;
            item = i;
            index = place;
            if (fresh || first != this.first || last != this.last) {
                this.first = first;
                this.last = last;
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(u.dp(first ? 172 : 116), u.dp(208));
                p.setMarginStart(first ? 0 : u.dp(4));
                setLayoutParams(p);
                // Outer corners are round, the ones between neighbors are tight.
                boolean rtl = a.rtl();
                float l = u.dp((rtl ? last : first) ? 28 : 4), r = u.dp((rtl ? first : last) ? 28 : 4);
                GradientDrawable d = u.shape(u.high, 4);
                d.setCornerRadii(new float[]{l, l, r, r, r, r, l, l});
                setBackground(d);
                setOutlineProvider(new Corner(l, r));
            }
            if (item == null) return;
            if (empty) {
                picture(0);
                if (item.video) addView(clip(item), u.frame(Ui.W, Ui.W, Gravity.BOTTOM | Gravity.START));
                u.press(this, () -> a.view(a.items, index, this));
            } else if (first && !large) picture(1);
        }
        /** A picture that comes to the front is asked for again, larger, and until then the small one stays under it. */
        private void picture(int at) {
            large = first;
            ImageView photo = new ImageView(a);
            photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(photo, at, new LayoutParams(Ui.M, Ui.M));
            a.library.load(photo, item, u.dp(first ? 208 : 160));
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
            super.onInitializeAccessibilityNodeInfo(n);
            if (item == null) return;
            StringBuilder s = new StringBuilder(a.describe(item));
            if (item.video && item.duration > 0) s.append(", ").append(length(item));
            if (Library.marks(a).getStringSet("likes", Collections.emptySet()).contains(item.uri.toString())) s.append(", ").append(a.getString(R.string.archive_say_liked));
            n.setContentDescription(s);
            n.setClassName(Button.class.getName());
        }
    }
    private static String length(Library.Item video) { return StagePanel.clock(Math.max(1000, video.duration)); }
    /** What is written moves aside, the bay and its shore stay where they are. */
    void drift(float x) {
        head.setTranslationX(x);
        for (int i = 0; i < body.getChildCount(); i++) body.getChildAt(i).setTranslationX(x);
    }
    /** The tile of the file in this place of the archive, where it stands now. */
    View shelved(int place) {
        for (int i = 0; shelf != null && i < tiles.getChildCount(); i++) if (tile(i).item != null && tile(i).index == place) return tile(i);
        return null;
    }
    /** The tile of this file on the shelf, brought into view. Null when it is not there. */
    static View tile(MainActivity a, Library.Item item) {
        Home h = a.home();
        for (int i = 0; h.shelf != null && item != null && i < h.tiles.getChildCount(); i++) {
            Tile tile = h.tile(i);
            if (tile.item == null || !tile.item.uri.equals(item.uri)) continue;
            if (tile.getWidth() == 0) return null;
            int x = h.shelf.getScrollX(), left = tile.getLeft(), room = h.shelf.getWidth() - h.shelf.getPaddingLeft() - h.shelf.getPaddingRight();
            if (left < x || left + tile.getWidth() > x + room) h.shelf.scrollTo(Math.max(0, left + tile.getWidth() / 2 - room / 2), 0);
            return tile;
        }
        return null;
    }
    private View clip(Library.Item item) {
        LinearLayout b = u.row();
        b.setBackground(u.shape(0xb80e1a32, 12));
        u.pad(b, 8, 4, 8, 4);
        u.add(b, u.icon("play", 0xffffffff, 12), 12, 12);
        if (item.duration > 0) {
            u.gap(b, 4);
            u.add(b, u.one(length(item), 12, true, 0xffffffff), Ui.W, Ui.W);
        }
        FrameLayout.LayoutParams p = u.frame(Ui.W, Ui.W, Gravity.BOTTOM | Gravity.START);
        p.setMarginStart(u.dp(8));
        p.bottomMargin = u.dp(8);
        b.setLayoutParams(p);
        FrameLayout pad = new FrameLayout(a);
        // The picture says it.
        pad.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        pad.addView(b);
        return pad;
    }
    private static final class Corner extends android.view.ViewOutlineProvider {
        private final float l, r;
        Corner(float l, float r) { this.l = l; this.r = r; }
        @Override public void getOutline(View v, android.graphics.Outline o) {
            // A clipping outline needs one radius: extend the shape past the square side.
            float max = Math.max(l, r);
            int w = v.getWidth(), h = v.getHeight();
            if (l == r) o.setRoundRect(0, 0, w, h, l);
            else if (l > r) o.setRoundRect(0, 0, w + Math.round(max), h, max);
            else o.setRoundRect(-Math.round(max), 0, w, h, max);
        }
    }

    // First steps

    private void steps() {
        boolean empty = loaded && a.items.isEmpty() && latest.isEmpty();
        start.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (!empty || start.getChildCount() > 0) return;
        u.add(start, start(u.section(R.string.first_title)));
        u.gap(start, 12);
        u.add(start, new Voyage(u, new int[][]{{R.string.first_1, R.string.first_1_more},
                {R.string.first_2, R.string.first_2_more}, {R.string.first_3, R.string.first_3_more}}));
    }

    // Sites

    private View sites() {
        LinearLayout box = u.col();
        u.add(box, start(u.section(R.string.works_with)));
        u.gap(box, 12);
        List<String> names = new ArrayList<>();
        names.add("Instagram");
        names.add("TikTok");
        for (Sites.Site s : Sites.ALL) names.add(s.name);
        u.add(box, wall(names));
        u.gap(box, 12);
        u.add(box, start(u.body(R.string.works_note)));
        return box;
    }
    /** One panel of marks: the two sites that open inside Riva first, larger, then the others in rows that always end flush. */
    private View wall(List<String> names) {
        LinearLayout wall = u.col();
        float room = room(true) / u.fontScale;
        // With very large words every site has a line of its own.
        int most = Math.min(6, (int) (room / 84)), tops = room / 2 < 100 ? 1 : 2;
        if (most < 2) most = 1;
        int rest = names.size() - 2, lines = (rest + most - 1) / most, next = 2, above = 2 / tops, all = above + lines;
        for (int y = 0; y < all; y++) {
            boolean own = y < above;
            int left = lines - (y - above), count = own ? tops : (rest - (next - 2) + left - 1) / left;
            LinearLayout line = u.row();
            line.setGravity(Gravity.FILL_VERTICAL);
            for (int x = 0; x < count; x++) {
                String name = names.get(own ? y * tops + x : next++);
                boolean top = y == 0, end = y == all - 1, start = x == 0, last = x == count - 1;
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.M, 1);
                if (x > 0) p.setMarginStart(u.dp(4));
                line.addView(site(name, own, count == 1 || own && room / 2 >= 172, top && start ? 28 : 4, top && last ? 28 : 4, end && last ? 28 : 4, end && start ? 28 : 4), p);
            }
            if (y > 0) u.gap(wall, 4);
            u.add(wall, line);
        }
        return wall;
    }
    /** inside: this one opens in the browser of Riva, the others leave the app. Corners from the top at the start, clockwise. */
    private View site(String name, boolean inside, boolean beside, float... corners) {
        LinearLayout tile = beside ? u.row() : u.col();
        tile.setGravity(beside ? Gravity.CENTER_VERTICAL : Gravity.CENTER);
        GradientDrawable back = u.shape(u.surface, 4);
        float[] radii = new float[8];
        boolean rtl = a.rtl();
        for (int i = 0; i < 4; i++) radii[i * 2] = radii[i * 2 + 1] = u.dp(corners[rtl ? i ^ 1 : i]);
        back.setCornerRadii(radii);
        tile.setBackground(back);
        if (beside) u.pad(tile, 16, inside ? 16 : 8, 8, inside ? 16 : 8); else u.pad(tile, 4, 16, 4, 12);
        int size = inside ? 52 : 44;
        u.add(tile, u.site(name, size), size, size);
        u.gap(tile, beside ? 12 : 8);
        LinearLayout words = u.col();
        TextView label = u.one(name, inside || beside ? 16 : 12, true, u.ink);
        u.add(words, label);
        TextView where = inside ? u.label(R.string.site_inside) : null;
        if (inside) {
            u.gap(words, 4);
            u.add(words, where);
        }
        if (beside) start(label); else label.setGravity(Gravity.CENTER);
        if (inside) if (beside) start(where); else where.setGravity(Gravity.CENTER);
        if (beside) u.flex(tile, words); else u.add(tile, words);
        tile.setContentDescription(a.getString(inside ? R.string.open_site : R.string.open_site_outside, name) + (inside ? ". " + a.getString(R.string.site_inside) : ""));
        tile.setAccessibilityDelegate(Ui.BUTTON);
        u.press(tile, () -> a.site(name));
        return tile;
    }

    // Shell

    @Override void insets(Rect r) {
        safe.set(r);
        int side = u.dp(edge());
        // Behind the clock there is only the page, and what goes under it fades in a short stretch below.
        int clock = r.top + u.dp(8);
        if (a.keyboard > 0 && link.hasFocus()) clear();
        if (u.landscape()) {
            // Not the width of the root: while the phone turns it is still the old one.
            int half = u.dp(u.widthDp() * .46f);
            boolean rtl = a.rtl();
            // The bay is on the side where reading starts, under the dock.
            int near = rtl ? r.right : r.left, far = rtl ? r.left : r.right;
            bay.setLayoutParams(new FrameLayout.LayoutParams(half, Ui.M, Gravity.START));
            bay.inset(r.top + u.dp(8));
            bay.left(rtl ? 0 : r.left);
            FrameLayout.LayoutParams h = new FrameLayout.LayoutParams(half - near - side * 2, Ui.W, Gravity.START);
            h.topMargin = r.top + u.dp(16);
            h.setMarginStart(near + side);
            head.setLayoutParams(h);
            if (r.top > 0) bay.expect(head);
            for (View v : new View[]{scroll, veil, rim}) {
                FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Ui.M, v == veil ? clock : Ui.M);
                p.setMarginStart(half);
                v.setLayoutParams(p);
            }
            scroll.setBackgroundColor(u.bg);
            body.setPaddingRelative(side, r.top + u.dp(16), side + far, r.bottom + u.dp(24));
            return;
        }
        veil.setLayoutParams(new FrameLayout.LayoutParams(Ui.M, clock, Gravity.TOP));
        // The scene keeps its proportions and never pushes the link below the fold. Larger words over the sky make it taller, not flatter.
        int screen = u.dp(u.heightDp());
        int scene = Math.min(u.dp(u.wide() ? 460 : 372), Math.round(screen * (first && !pair() ? .32f : .44f))) + r.top / 2;
        // Words lie on the sky and nowhere else: they push the water down, and when that is too much the line goes and the name stays.
        line.setVisibility(View.VISIBLE);
        int need = sky(r, side);
        if (need > Math.max(scene, screen * .58f)) { line.setVisibility(View.GONE); need = sky(r, side); }
        scene = Math.max(scene, need);
        bay.setLayoutParams(new FrameLayout.LayoutParams(Ui.M, scene, Gravity.TOP));
        bay.inset(r.top + u.dp(44));
        FrameLayout.LayoutParams h = new FrameLayout.LayoutParams(Ui.M, Ui.W, Gravity.TOP);
        h.setMargins(side + r.left, r.top + u.dp(18), side + r.right, 0);
        head.setLayoutParams(h);
        if (r.top > 0) bay.expect(head);
        scroll.setLayoutParams(new FrameLayout.LayoutParams(Ui.M, Ui.M));
        sea.getLayoutParams().height = scene - u.dp(Bay.SHORE);
        sea.requestLayout();
        body.setPadding(side + r.left, u.dp(4), side + r.right, r.bottom + u.dp(16));
    }
    /** How tall the scene must be for the words to stay above the mast and the trees. */
    private int sky(Rect r, int side) {
        head.measure(View.MeasureSpec.makeMeasureSpec(u.dp(u.widthDp()) - side * 2 - r.left - r.right, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        float wide = Math.min(1.28f, u.widthDp() / 365f);
        return r.top + u.dp(18) + head.getMeasuredHeight() + u.dp(96 * wide + 118);
    }
    @Override void shown() { calm(); bay.wake(); }
    @Override void top() { scroll.smoothScrollTo(0, 0); bay.wake(); }
    @Override void save(Bundle to) {
        to.putInt("home_y", scroll.getScrollY());
        to.putString("home_link", link.getText().toString());
    }
    @Override void restore(Bundle from) {
        link.setText(from.getString("home_link", ""));
        int y = from.getInt("home_y");
        if (y > 0) scroll.post(() -> scroll.scrollTo(0, y));
    }
}
