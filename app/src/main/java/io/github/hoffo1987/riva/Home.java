package io.github.hoffo1987.riva;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** The bay on top, the page that rises over it below: link, what is arriving, what has arrived. */
final class Home extends Screen {
    private static final int ROWS = 3, RECENT = 12;

    private FrameLayout stage;
    private Bay bay;
    private Bay.Shore shore;
    private LinearLayout head, page, body, arrivals, rows, recents, start;
    private View sea;
    private ScrollView scroll;
    private EditText link;
    /** A link that was not used comes back to its field. */
    void put(String url) { link.setText(url); }
    private ImageView send;
    private TextView more, problem;
    private View notice;
    private final Rect safe = new Rect();
    /** Keeps the clock clear of what passes under it. */
    private View veil;
    private List<Download> latest = new ArrayList<>();
    private boolean loaded;
    private HorizontalScrollView shelf;
    /** What the shelf shows, in order. */
    private final List<Library.Item> shelved = new ArrayList<>();

    Home(MainActivity a) { super(a); }

    @Override View build() {
        stage = new FrameLayout(a);
        shore = new Bay.Shore(u, u.bg);
        bay = new Bay(u, shore);
        stage.addView(bay);
        head = u.col();
        // Text over the sky, not over the page.
        int ink = u.dark ? 0xfffbf9ff : 0xff131f4a;
        TextView name = u.title(R.string.app_name, u.landscape() ? 30 : 38);
        name.setTextColor(ink);
        u.add(head, name);
        u.gap(head, 4);
        String who = a.prefs().getString("name", "").trim();
        TextView line = u.text(who.isEmpty() ? a.getText(R.string.home_line) : a.getString(R.string.hello, who), 15.5f, false, Ui.alpha(ink, u.dark ? .86f : .82f));
        u.add(head, line);
        head.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> bay.title(b));
        stage.addView(head);

        scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        page = u.col();
        scroll.addView(page, Ui.M, Ui.W);
        stage.addView(scroll);
        veil = new View(a);
        veil.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{u.bg, u.bg, Ui.alpha(u.bg, .9f), Ui.alpha(u.bg, 0)}));
        veil.setAlpha(0);
        stage.addView(veil, u.frame(Ui.M, 0, Gravity.TOP));
        sea = new Bay.Water(bay);
        sea.setOnClickListener(v -> u.buzz(v, HapticFeedbackConstants.CLOCK_TICK));
        if (!u.landscape()) {
            u.add(page, sea);
            u.add(page, shore);
        }
        body = u.col();
        body.setBackgroundColor(u.bg);
        u.pad(body, u.margin(), u.landscape() ? 20 : 4, u.margin(), 24);
        u.add(page, body);
        if (u.wide() && !u.landscape()) body.setGravity(Gravity.CENTER_HORIZONTAL);

        body();
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            // Rows pass under the clock without touching it: beside the bay at once, below it when they get there.
            float under = u.landscape() ? y : y + safe.top - body.getTop();
            veil.setAlpha(Math.max(0, Math.min(1, under / u.dp(24))));
            if (u.landscape()) { bay.wake(); return; }
            // The bay sinks at half speed while the page comes up over it.
            bay.lift(y);
            head.setTranslationY(-y * .62f);
            head.setAlpha(Math.max(0, 1 - y / (float) u.dp(130)));
        });
        library();
        return view = stage;
    }

    private void block(View v, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(u.wide() && !u.landscape() ? u.dp(640) : Ui.M, Ui.W);
        p.topMargin = u.dp(top);
        body.addView(v, p);
    }

    private void body() {
        LinearLayout field = u.row();
        field.setBackground(u.shape(u.surface, 32));
        field.setMinimumHeight(u.dp(64));
        u.pad(field, 8, 6, 6, 6);
        u.add(field, u.icon("link", u.accent, 24), 48, 48);
        link = new EditText(a);
        link.setBackground(null);
        link.setTypeface(u.regular);
        link.setTextSize(16);
        link.setTextColor(u.ink);
        link.setHintTextColor(u.muted);
        link.setHint(R.string.link_hint);
        link.setSingleLine();
        link.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        link.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        link.setPadding(0, 0, u.dp(6), 0);
        link.setMinHeight(u.dp(52));
        u.flex(field, link);
        send = u.action("arrow", a.getText(R.string.save_link), u.onAccent, u.accent, 52, this::send);
        u.add(field, send, 52, 52);
        send.setVisibility(View.GONE);
        block(field, 0);
        problem = u.text("", 13.5f, false, u.error);
        u.pad(problem, 20, 8, 20, 0);
        problem.setVisibility(View.GONE);
        problem.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        block(problem, 0);
        link.setOnEditorActionListener((v, id, e) -> { send(); return true; });
        link.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int b, int c, int d) {}
            @Override public void onTextChanged(CharSequence s, int b, int c, int d) {}
            @Override public void afterTextChanged(Editable s) {
                problem.setVisibility(View.GONE);
                boolean show = s.toString().trim().length() > 0;
                if (show == (send.getVisibility() == View.VISIBLE)) return;
                send.setVisibility(show ? View.VISIBLE : View.GONE);
                if (show) u.fx.land(send);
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
        block(arrivals, 20);

        recents = u.col();
        block(recents, 26);
        start = u.col();
        block(start, 26);
        block(sites(), 28);
    }

    // Link

    private void send() {
        String text = link.getText().toString();
        if (!a.save(text, false)) {
            problem.setText(R.string.link_unknown);
            problem.setVisibility(View.VISIBLE);
            u.buzz(link, Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.LONG_PRESS);
            return;
        }
        link.setText("");
        keyboard(false);
        link.clearFocus();
    }
    /** Nothing useful in the clipboard: let the person type or paste by hand. */
    void type(int message) {
        scroll.smoothScrollTo(0, 0);
        link.requestFocus();
        keyboard(true);
        problem.setText(message);
        problem.setVisibility(View.VISIBLE);
    }
    /** What was wrong with the last paste is over. */
    void calm() { if (problem != null) problem.setVisibility(View.GONE); }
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
        long fresh = System.currentTimeMillis() - 90_000;
        for (Download d : all)
            if (d.state.active() || d.state.asks() || d.state == Download.State.FAILED || d.state == Download.State.PARTIAL ||
                    d.state == Download.State.DONE && d.updated > fresh) now.add(d);
        int extra = Math.max(0, now.size() - ROWS);
        if (extra > 0) now = now.subList(0, ROWS);
        Wake.ease(u, body);
        DownloadRow.sync(u, rows, now, a.library, a::open, true);
        more.setVisibility(extra > 0 ? View.VISIBLE : View.GONE);
        if (extra > 0) more.setText(a.getResources().getQuantityString(R.plurals.more_downloads, extra, extra));
        arrivals.setVisibility(now.isEmpty() ? View.GONE : View.VISIBLE);
        boolean moving = false;
        for (Download d : all) moving |= d.state.active();
        notice.setVisibility(moving && mayAsk() ? View.VISIBLE : View.GONE);
        steps();
    }

    private boolean mayAsk() {
        return Build.VERSION.SDK_INT >= 33 && !a.prefs().getBoolean("asked_notice", false) &&
                a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED;
    }
    private View ask() {
        LinearLayout card = u.col();
        card.setBackground(u.shape(u.tint, 28));
        u.pad(card, 20, 18, 12, 10);
        TextView t = u.text(R.string.notice_ask, 14.5f, false, u.ink);
        u.pad(t, 0, 0, 8, 0);
        u.add(card, t);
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
        if (wait && a.prefs().getInt("recent", 0) == 0) return;
        List<Library.Item> items = wait ? java.util.Collections.nCopies(a.prefs().getInt("recent", 0), null) : a.items;
        if (!wait) {
            loaded = true;
            int known = Math.min(RECENT, items.size());
            if (known != a.prefs().getInt("recent", 0)) a.prefs().edit().putInt("recent", known).apply();
        }
        recents.removeAllViews();
        shelved.clear();
        shelf = null;
        recents.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        steps();
        if (items.isEmpty()) return;
        LinearLayout top = u.row();
        u.flex(top, u.title(R.string.recent, 22));
        u.add(top, u.plain(R.string.all, () -> a.go(1)), Ui.W, Ui.W);
        u.add(recents, top);
        u.gap(recents, 8);
        HorizontalScrollView strip = new HorizontalScrollView(a);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setClipToPadding(false);
        int side = u.dp(u.margin());
        // The strip bleeds to both edges of the screen.
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.M, Ui.W);
        if (!u.wide() || u.landscape()) {
            p.leftMargin = p.rightMargin = -side;
            strip.setPadding(side, 0, side, 0);
        }
        recents.setClipChildren(false);
        recents.setClipToPadding(false);
        body.setClipToPadding(false);
        body.setClipChildren(false);
        LinearLayout line = u.row();
        strip.addView(line);
        recents.addView(strip, p);
        int count = Math.min(RECENT, items.size());
        if (!wait) {
            shelf = strip;
            shelved.addAll(items.subList(0, count));
        }
        for (int i = 0; i < count; i++) {
            if (i > 0) u.gap(line, 6);
            Library.Item item = items.get(i);
            int index = i, width = i == 0 ? 172 : 116;
            FrameLayout tile = new FrameLayout(a);
            // Outer corners are round, the ones between neighbors are tight.
            float big = u.dp(28), small = u.dp(10), l = i == 0 ? big : small, r = i == count - 1 ? big : small;
            android.graphics.drawable.GradientDrawable d = u.shape(u.high, 10);
            d.setCornerRadii(new float[]{l, l, r, r, r, r, l, l});
            tile.setBackground(d);
            if (i == 0 || i == count - 1) tile.setOutlineProvider(new Corner(l, r));
            tile.setClipToOutline(true);
            if (wait) {
                u.add(line, tile, width, 208);
                continue;
            }
            ImageView photo = new ImageView(a);
            photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            tile.addView(photo, Ui.M, Ui.M);
            a.library.load(photo, item, u.dp(i == 0 ? 208 : 160));
            if (item.video) tile.addView(clip(item), u.frame(Ui.W, Ui.W, Gravity.BOTTOM | Gravity.START));
            tile.setTag(i);
            tile.setContentDescription(a.describe(item));
            u.press(tile, () -> a.view(items, index, tile));
            u.add(line, tile, width, 208);
        }
    }
    /** What is written moves aside, the bay and its shore stay where they are. */
    void drift(float x) {
        head.setTranslationX(x);
        for (int i = 0; i < body.getChildCount(); i++) body.getChildAt(i).setTranslationX(x);
    }
    /** The tile in this place of the shelf, where it stands now. */
    View shelved(int i) { return shelf == null ? null : shelf.findViewWithTag(i); }
    /** The tile of this file on the shelf, brought into view. Null when it is not there. */
    static View tile(MainActivity a, Library.Item item) {
        Home h = a.home();
        if (h.shelf == null || item == null) return null;
        for (int i = 0; i < h.shelved.size(); i++) if (h.shelved.get(i).uri.equals(item.uri)) {
            View tile = h.shelf.findViewWithTag(i);
            if (tile == null || tile.getWidth() == 0) return null;
            int x = h.shelf.getScrollX(), left = tile.getLeft(), room = h.shelf.getWidth() - h.shelf.getPaddingLeft() - h.shelf.getPaddingRight();
            if (left < x || left + tile.getWidth() > x + room) h.shelf.scrollTo(Math.max(0, left + tile.getWidth() / 2 - room / 2), 0);
            return tile;
        }
        return null;
    }
    private View clip(Library.Item item) {
        LinearLayout b = u.row();
        b.setBackground(u.shape(0xa8101326, 12));
        u.pad(b, 6, 3, 8, 3);
        u.add(b, u.icon("play", 0xffffffff, 13), 13, 13);
        if (item.duration > 0) {
            u.gap(b, 5);
            u.add(b, u.one(android.text.format.DateUtils.formatElapsedTime(Math.max(1, item.duration / 1000)), 12, true, 0xffffffff), Ui.W, Ui.W);
        }
        FrameLayout.LayoutParams p = u.frame(Ui.W, Ui.W, Gravity.BOTTOM | Gravity.START);
        p.setMargins(u.dp(8), 0, 0, u.dp(8));
        b.setLayoutParams(p);
        FrameLayout pad = new FrameLayout(a);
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
        u.add(start, u.title(R.string.first_title, 22));
        u.gap(start, 14);
        u.add(start, new Voyage(u, new int[][]{{R.string.first_1, R.string.first_1_more},
                {R.string.first_2, R.string.first_2_more}, {R.string.first_3, R.string.first_3_more}}));
    }

    // Sites

    private View sites() {
        LinearLayout box = u.col();
        u.add(box, u.title(R.string.works_with, 22));
        u.gap(box, 14);
        List<String> names = new ArrayList<>();
        names.add("Instagram");
        names.add("TikTok");
        for (Sites.Site s : Sites.ALL) names.add(s.name);
        u.add(box, wall(names));
        u.gap(box, 12);
        u.add(box, u.text(R.string.works_note, 13.5f, false, u.muted));
        return box;
    }
    /** One panel of marks: the two sites people come from first, larger, then the others in rows that always end flush. */
    private View wall(List<String> names) {
        LinearLayout wall = u.col();
        float room = u.widthDp() * (u.landscape() ? .54f : 1) / u.fontScale;
        int most = room < 300 ? 2 : room < 350 ? 3 : room >= 600 ? 6 : 4;
        int rest = names.size() - 2, lines = (rest + most - 1) / most, next = 2;
        for (int y = 0; y <= lines; y++) {
            int count = y == 0 ? 2 : (rest - (next - 2) + lines - y) / (lines - y + 1);
            LinearLayout line = u.row();
            line.setGravity(Gravity.FILL_VERTICAL);
            for (int x = 0; x < count; x++) {
                String name = names.get(y == 0 ? x : next++);
                boolean top = y == 0, end = y == lines, first = x == 0, last = x == count - 1;
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.M, 1);
                if (x > 0) p.setMarginStart(u.dp(3));
                line.addView(site(name, top, top && first ? 28 : 6, top && last ? 28 : 6, end && last ? 28 : 6, end && first ? 28 : 6), p);
            }
            if (y > 0) u.gap(wall, 3);
            u.add(wall, line);
        }
        return wall;
    }
    /** Corners from the top at the start, clockwise. */
    private View site(String name, boolean large, float... corners) {
        LinearLayout tile = u.col();
        tile.setGravity(Gravity.CENTER);
        GradientDrawable back = u.shape(u.surface, 6);
        float[] radii = new float[8];
        boolean rtl = a.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < 4; i++) radii[i * 2] = radii[i * 2 + 1] = u.dp(corners[rtl ? i ^ 1 : i]);
        back.setCornerRadii(radii);
        tile.setBackground(back);
        u.pad(tile, 4, large ? 18 : 14, 4, large ? 15 : 12);
        int size = large ? 60 : 44;
        u.add(tile, u.site(name, size), size, size);
        u.gap(tile, large ? 10 : 8);
        TextView label = u.one(name, large ? 15.5f : 12.5f, true, u.ink);
        label.setGravity(Gravity.CENTER);
        u.add(tile, label);
        tile.setContentDescription(a.getString(R.string.open_site, name));
        tile.setAccessibilityDelegate(Ui.BUTTON);
        u.press(tile, () -> a.site(name));
        return tile;
    }

    // Shell

    @Override void insets(Rect r) {
        safe.set(r);
        int side = u.dp(u.margin());
        if (u.landscape()) {
            // Not the width of the root: while the phone turns it is still the old one.
            int half = u.dp(u.widthDp() * .46f);
            bay.setLayoutParams(new FrameLayout.LayoutParams(half, Ui.M, Gravity.START));
            bay.inset(r.top + u.dp(8));
            bay.left(r.left);
            FrameLayout.LayoutParams h = new FrameLayout.LayoutParams(half - r.left - side * 2, Ui.W, Gravity.START);
            h.setMargins(r.left + side, r.top + u.dp(16), 0, 0);
            head.setLayoutParams(h);
            if (r.top > 0) bay.expect(head);
            FrameLayout.LayoutParams s = new FrameLayout.LayoutParams(Ui.M, Ui.M);
            s.leftMargin = half;
            scroll.setLayoutParams(s);
            scroll.setBackgroundColor(u.bg);
            FrameLayout.LayoutParams v = new FrameLayout.LayoutParams(Ui.M, r.top + u.dp(14), Gravity.TOP);
            v.leftMargin = half;
            veil.setLayoutParams(v);
            body.setPadding(side, r.top + u.dp(20), side + r.right, r.bottom + u.dp(24));
            return;
        }
        veil.setLayoutParams(new FrameLayout.LayoutParams(Ui.M, r.top + u.dp(14), Gravity.TOP));
        // The scene keeps its proportions and never pushes the link below the fold. Larger words over the sky make it taller, not flatter.
        int screen = u.dp(u.heightDp());
        int scene = Math.min(u.dp(u.wide() ? 460 : 372), Math.round(screen * .44f)) + r.top / 2 + Math.round(u.dp(58) * Math.max(0, u.fontScale - 1));
        bay.setLayoutParams(new FrameLayout.LayoutParams(Ui.M, scene, Gravity.TOP));
        bay.inset(r.top + u.dp(44));
        FrameLayout.LayoutParams h = new FrameLayout.LayoutParams(Ui.M, Ui.W, Gravity.TOP);
        h.setMargins(side + r.left, r.top + u.dp(18), side + r.right, 0);
        head.setLayoutParams(h);
        if (r.top > 0) bay.expect(head);
        scroll.setLayoutParams(new FrameLayout.LayoutParams(Ui.M, Ui.M));
        sea.getLayoutParams().height = scene - u.dp(34);
        sea.requestLayout();
        body.setPadding(side + r.left, u.dp(4), side + r.right, r.bottom + u.dp(16));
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
