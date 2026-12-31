package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.icu.text.MeasureFormat;
import android.icu.util.Measure;
import android.icu.util.MeasureUnit;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Everything that floats over the picture. Below, one body made of connected pieces: the buttons, the player on
 * top of them for a video, and a drawer that rises from the same place for details and for less used actions.
 */
@SuppressLint("ViewConstructor")
final class StagePanel extends ViewGroup implements StageWave.Reel {
    enum Drawer { NONE, DETAILS, MORE }

    private static final float[] SPEEDS = {.5f, 1, 1.25f, 1.5f, 2};
    private static final float ROUND = 28, TIGHT = 4, SEAM = 4;

    private final Stage s;
    private final MainActivity a;
    private final Ui u;
    private final StageTone t;
    /** Player and buttons side by side, where height is precious. */
    private final boolean flat;
    private final Rect safe = new Rect();

    private final LinearLayout head;
    private final TextView name, source, count;
    private final StageCells tools;
    private final StageCells.Cell heart, info, more, bin;
    private final LinearLayout reel;
    private final Play play;
    private final StageWave wave;
    private final TextView elapsed, total, silent, bubble;
    private final ImageView sound;
    private final Speaker speaker;
    private final Tray tray;
    private final Swell presence, film;
    Drawer open = Drawer.NONE;
    private float rise, veil;
    private boolean hidden;
    /** The counter stands below the title, because the two do not fit in one line. */
    private boolean under;

    StagePanel(Stage s) {
        super(s.a);
        this.s = s;
        a = s.a;
        u = a.ui;
        t = s.tone;
        flat = u.landscape() || u.widthDp() >= 840;
        presence = new Swell(a.ui.fx, 0, .86, 460, .002f, v -> paint());
        film = new Swell(a.ui.fx, 0, .86, 460, .002f, v -> { place(); paint(); });

        head = u.row();
        ImageView close = u.icon("close", t.ink, 24);
        close.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        close.setContentDescription(a.getText(R.string.viewer_close));
        close.setTooltipText(a.getText(R.string.viewer_close));
        close.setBackground(piece(ROUND, TIGHT, TIGHT, ROUND, true));
        t.press(close, 28, () -> s.close(0));
        head.addView(close, new LinearLayout.LayoutParams(u.dp(56), Ui.M));
        u.gap(head, 4);
        LinearLayout words = u.col();
        words.setGravity(Gravity.CENTER_VERTICAL);
        words.setMinimumHeight(u.dp(56));
        words.setBackground(piece(TIGHT, ROUND, ROUND, TIGHT, true));
        u.pad(words, 16, 7, 20, 7);
        name = u.one("", 16, true, t.ink);
        source = u.one("", 12, false, t.muted);
        words.addView(name, Ui.W, Ui.W);
        u.gap(words, 2);
        words.addView(source, Ui.W, Ui.W);
        t.press(words, 28, () -> s.drawer(Drawer.DETAILS));
        head.addView(words, new LinearLayout.LayoutParams(0, Ui.W, 1));
        addView(head);

        count = u.one("", 14, true, t.ink);
        count.setBackground(u.shape(t.panel, 20));
        count.setMinHeight(u.dp(40));
        u.pad(count, 16, 4, 16, 4);
        addView(count);

        reel = u.row();
        u.pad(reel, flat ? 8 : 12, flat ? 6 : 8, 8, flat ? 6 : 8);
        play = new Play();
        t.press(play, 28, s::toggle);
        // Its own shape moves: only the ring stays, the shape itself answers the finger.
        play.setForeground(t.hit(28, false));
        play.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        u.add(reel, play, flat ? 48 : 54, flat ? 48 : 54);
        wave = new StageWave(a, t, this);
        elapsed = u.one("0:00", 12, true, t.muted);
        elapsed.setEllipsize(null);
        total = u.one("0:00", 12, true, t.muted);
        total.setEllipsize(null);
        silent = u.one("", 12, false, t.muted);
        silent.setGravity(Gravity.CENTER);
        u.pad(silent, 6, 0, 6, 0);
        speaker = new Speaker();
        sound = new ImageView(a);
        sound.setImageDrawable(speaker);
        sound.setScaleType(ImageView.ScaleType.CENTER);
        t.press(sound, 28, () -> s.mute());
        LinearLayout line = flat ? u.row() : u.col();
        // Time runs from left to right in every language: the two ends stay under the ends of the wave.
        line.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        if (flat) {
            u.gap(reel, 14);
            line.addView(elapsed, Ui.W, Ui.W);
            u.gap(line, 6);
            u.flex(line, wave);
            u.gap(line, 6);
            line.addView(total, Ui.W, Ui.W);
            u.flex(reel, line);
            u.gap(reel, 10);
            reel.addView(silent, Ui.W, Ui.W);
        } else {
            u.gap(reel, 8);
            u.add(line, wave);
            LinearLayout times = u.row();
            u.pad(times, 5, 0, 5, 3);
            times.addView(elapsed, Ui.W, Ui.W);
            u.flex(times, silent);
            times.addView(total, Ui.W, Ui.W);
            u.add(line, times);
            // The wave needs a tall target, not a tall space.
            ((LinearLayout.LayoutParams) times.getLayoutParams()).topMargin = -u.dp(10);
            u.flex(reel, line);
            u.gap(reel, 2);
        }
        u.add(reel, sound, 48, 48);
        reel.setVisibility(GONE);
        addView(reel);

        tray = new Tray();
        tray.setVisibility(GONE);
        addView(tray);

        tools = new StageCells(a, t.panel, t.raised, t.tint, 60);
        tool("share", R.string.viewer_share, R.string.viewer_share, t.ink, s::share);
        heart = tool("heart", R.string.viewer_like, R.string.archive_like, t.ink, s::like);
        info = tool("info", R.string.viewer_details, R.string.viewer_details, t.ink, () -> s.drawer(Drawer.DETAILS));
        more = tool("more", R.string.viewer_more, R.string.viewer_more, t.ink, () -> s.drawer(Drawer.MORE));
        // What takes the file away is last and by itself, out of the way of the thumb that shares and goes on.
        bin = tool("trash", R.string.viewer_delete, R.string.viewer_delete, t.bin, s::delete);
        tools.apart();
        addView(tools);

        bubble = u.one("", 16, true, t.onAccent);
        bubble.setBackground(u.shape(t.accent, 20));
        bubble.setGravity(Gravity.CENTER);
        u.pad(bubble, 14, 7, 14, 8);
        bubble.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        bubble.setAlpha(0);
        addView(bubble);
        paint();
    }

    private StageCells.Cell tool(String icon, int spoken, int name, int color, Runnable click) {
        return tools.add(icon, color, a.getText(spoken), a.getText(name), t.muted, click);
    }

    /** Corners in dp from the top left, mirrored for right to left scripts when asked. */
    private GradientDrawable piece(float tl, float tr, float br, float bl, boolean mirror) {
        GradientDrawable d = u.shape(t.panel, 0);
        boolean flip = mirror && rtl();
        corners(d, flip ? tr : tl, flip ? tl : tr, flip ? bl : br, flip ? br : bl);
        return d;
    }
    private void corners(GradientDrawable d, float tl, float tr, float br, float bl) {
        float k = u.density;
        d.setCornerRadii(new float[]{tl * k, tl * k, tr * k, tr * k, br * k, br * k, bl * k, bl * k});
    }

    /** A finger between two buttons has missed one of them. It is not asking for the controls to go away. */
    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (hidden) return false;
        float x = e.getX(), y = e.getY();
        int top = open != Drawer.NONE ? tray.getTop() : film.target > 0 ? reel.getTop() : tools.getTop();
        return y > top && x > Math.min(tools.getLeft(), reel.getLeft()) && x < Math.max(tools.getRight(), reel.getRight())
                || y < head.getBottom() && y > head.getTop() && x > head.getLeft() && x < head.getRight();
    }

    // State

    void bind(Library.Item item, int position, int all, boolean move) {
        name.setText(title(a, item));
        String from = "Import".equals(item.origin) ? a.getString(R.string.viewer_imported) : item.origin;
        source.setText(item.date <= 0 ? from : from + ", " + DateUtils.getRelativeTimeSpanString(item.date,
                System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS));
        String place = a.getString(R.string.viewer_place, position + 1, all);
        count.setVisibility(all > 1 ? VISIBLE : GONE);
        if (!place.contentEquals(count.getText())) count.setText(place);
        like(s.liked(), false);
        float to = item.video && !s.page().failed ? 1 : 0;
        if (to == 1) {
            reel.setVisibility(VISIBLE);
            length(item.duration);
            elapsed.setText(clock(0));
        }
        if (move && isLaidOut()) film.to(to, 0, this::rested); else { film.jump(to); rested(); }
        requestLayout();
    }
    private void rested() { if (film.value == 0) reel.setVisibility(GONE); }

    static String title(Context c, Library.Item item) {
        return item.author.isEmpty() ? c.getString(item.video ? R.string.viewer_video : R.string.viewer_photo) : Say.who(item.author);
    }

    void like(boolean on, boolean move) {
        if (move) u.swap((ImageView) heart.face, on ? "liked" : "heart", on ? t.sail : t.ink, 24);
        else heart.icon(on ? "liked" : "heart", on ? t.sail : t.ink);
        heart.setContentDescription(a.getText(on ? R.string.viewer_unlike : R.string.viewer_like));
        // The full heart is enough: the round shape is left to the drawer that is open.
        heart.setSelected(on);
        if (!move) return;
        u.fx.icon(heart.face, on);
        if (on) heart.splash(t.sail);
    }

    /** The player has changed. */
    void video() {
        StageVideo v = s.video;
        play.set(v.playing());
        CharSequence verb = a.getText(v.playing() ? R.string.viewer_pause : R.string.viewer_play);
        if (!verb.equals(play.getContentDescription())) {
            play.setContentDescription(verb);
            play.setTooltipText(verb);
        }
        length(v.duration());
        boolean mute = v.known && !v.sound;
        // Between two very large times there is no room for it. The details say it too.
        silent.setText(mute && u.widthDp() / u.fontScale >= 200 ? a.getText(R.string.viewer_silent) : "");
        if (flat) silent.setVisibility(mute ? VISIBLE : GONE);
        sound.setVisibility(mute ? GONE : VISIBLE);
        speaker.mute(StageVideo.muted, isLaidOut());
        CharSequence label = a.getText(StageVideo.muted ? R.string.viewer_unmute : R.string.viewer_mute);
        sound.setContentDescription(label);
        sound.setTooltipText(label);
        wave.wake();
    }

    /** The time that runs has the room of the longest one from the start: the figures keep their own width, and nothing beside them moves. */
    private void length(long ms) {
        String all = clock(ms);
        if (all.contentEquals(total.getText())) return;
        total.setText(all);
        // The widest figure of DM Sans.
        String widest = all.replaceAll("\\p{Nd}", "0");
        elapsed.setMinWidth((int) Math.ceil(elapsed.getPaint().measureText(widest)));
        bubble.setMinWidth((int) Math.ceil(bubble.getPaint().measureText(widest)) + bubble.getPaddingLeft() + bubble.getPaddingRight());
    }

    void show(boolean value, boolean move) {
        hidden = !value;
        if (move) presence.to(value ? 1 : 0); else presence.jump(value ? 1 : 0);
    }
    boolean held() { return wave.held(); }

    /** Fades with the finger that is taking the picture away. */
    void veil(float amount) {
        if (veil == amount) return;
        veil = amount;
        paint();
    }

    /** Puts content in the drawer. The caller moves it with rise(). */
    void drawer(Drawer which) {
        open = which;
        info.choose(which == Drawer.DETAILS, true);
        more.choose(which == Drawer.MORE, true);
        if (which == Drawer.NONE) return;
        tray.scroll.setAccessibilityPaneTitle(a.getText(which == Drawer.DETAILS ? R.string.viewer_details : R.string.viewer_more));
        tray.fill(which == Drawer.DETAILS ? details() : actions());
        tray.setVisibility(VISIBLE);
        requestLayout();
    }
    void rise(float value) {
        rise = value;
        if (value <= 0 && open == Drawer.NONE) tray.setVisibility(GONE);
        place();
        paint();
    }

    private void paint() {
        float on = Math.max(0, Math.min(1, presence.value)), seen = on * (1 - veil), up = (1 - on) * u.dp(30);
        float roll = Math.max(0, Math.min(1, film.value)), lift = Math.max(0, Math.min(1, rise));
        for (View v : new View[]{head, count}) {
            v.setAlpha(seen);
            v.setTranslationY(-up);
        }
        // The picture above the drawer needs that line.
        if (under) count.setAlpha(seen * (1 - lift));
        tools.setAlpha(seen);
        tools.setTranslationY(up);
        tray.setAlpha(seen);
        tray.setTranslationY(up);
        reel.setAlpha(seen * roll * (flat ? 1 : 1 - lift));
        reel.setTranslationY(up + (flat ? 0 : (1 - roll) * u.dp(26)));
        reel.setTranslationX(flat ? (1 - roll) * u.dp(26) * (rtl() ? -1 : 1) : 0);
        int state = on < .02f && hidden ? INVISIBLE : VISIBLE;
        for (View v : new View[]{head, tools}) if (v.getVisibility() != state) v.setVisibility(state);
        if (count.getVisibility() != GONE && count.getVisibility() != state) count.setVisibility(state);
        if (reel.getVisibility() != GONE) {
            int r = state == INVISIBLE || !flat && lift > .98f ? INVISIBLE : VISIBLE;
            if (reel.getVisibility() != r) { reel.setVisibility(r); wave.wake(); }
        }

        // Pieces that touch share tight corners, a free edge is round.
        float above = ROUND + (TIGHT - ROUND) * Math.max(lift, flat ? 0 : roll), beside = flat ? ROUND + (TIGHT - ROUND) * roll : ROUND;
        float start = flat ? Math.min(above, beside) : above;
        boolean rtl = rtl();
        tools.corners(rtl ? above : start, rtl ? start : above, rtl ? beside : ROUND, rtl ? ROUND : beside, above);
        GradientDrawable d = (GradientDrawable) reel.getBackground();
        if (d == null) reel.setBackground(flat ? piece(ROUND, TIGHT, TIGHT, ROUND, true) : piece(ROUND, ROUND, TIGHT, TIGHT, false));
    }
    /** From the configuration: the view itself does not know before it is attached, and it is painted before. */
    private boolean rtl() { return a.getResources().getConfiguration().getLayoutDirection() == LAYOUT_DIRECTION_RTL; }

    // Layout

    void insets(Rect r) {
        if (safe.equals(r)) return;
        safe.set(r);
        requestLayout();
    }

    private int side() { return u.dp(u.wide() ? 20 : 12); }
    private int bodyWidth() {
        int room = getMeasuredWidth() - safe.left - safe.right - 2 * side();
        return Math.min(room, u.dp(flat ? 900 : 520));
    }
    private int toolsWidth() { return flat ? Math.min(bodyWidth(), Math.max(u.dp(320), bodyWidth() * 2 / 5)) : bodyWidth(); }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        setMeasuredDimension(w, h);
        int free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), room = w - safe.left - safe.right - 2 * side();
        count.measure(free, free);
        int used = count.getVisibility() == GONE ? 0 : count.getMeasuredWidth() + u.dp(10);
        // Beside a large counter only three letters of a name would be left.
        boolean below = used > 0 && room - used < u.dp(96 + 84 * u.fontScale);
        // With the drawer up its place decides if it can be seen.
        if (below != under) { under = below; paint(); }
        head.measure(MeasureSpec.makeMeasureSpec(Math.min(under ? room : room - used, u.dp(420)), MeasureSpec.AT_MOST), free);
        tools.measure(MeasureSpec.makeMeasureSpec(toolsWidth(), MeasureSpec.EXACTLY), free);
        int rw = flat ? bodyWidth() - toolsWidth() - u.dp(SEAM) : bodyWidth();
        reel.measure(MeasureSpec.makeMeasureSpec(rw, MeasureSpec.EXACTLY), free);
        tools.least = flat ? reel.getMeasuredHeight() : 0;
        if (flat && tools.least > tools.getMeasuredHeight()) tools.measure(MeasureSpec.makeMeasureSpec(toolsWidth(), MeasureSpec.EXACTLY), free);
        int above = h - safe.bottom - foot() - tools.getMeasuredHeight() - u.dp(SEAM) - safe.top - u.dp(8);
        tray.limit = flat ? above : Math.min(above, Math.round((h - safe.top - safe.bottom) * .56f));
        tray.measure(MeasureSpec.makeMeasureSpec(toolsWidth(), MeasureSpec.EXACTLY), free);
        bubble.measure(free, free);
    }
    private int foot() { return Math.max(u.dp(12), u.dp(20) - safe.bottom); }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int top = safe.top + u.dp(8), left = safe.left + side(), right = getWidth() - safe.right - side();
        boolean rtl = rtl();
        int hw = head.getMeasuredWidth(), hh = head.getMeasuredHeight(), cw = count.getMeasuredWidth(), ch = count.getMeasuredHeight();
        int hx = rtl ? right - hw : left, cx = rtl == under ? right - cw : left, cy = under ? top + hh + u.dp(6) : top + (hh - ch) / 2;
        head.layout(hx, top, hx + hw, top + hh);
        count.layout(cx, cy, cx + cw, cy + ch);
        place();
        s.moved();
    }

    /** The lower body. Called at every step of a movement, without measuring anything. */
    private void place() {
        if (getWidth() == 0) return;
        int wide = bodyWidth(), x = safe.left + (getWidth() - safe.left - safe.right - wide) / 2;
        int bottom = getHeight() - safe.bottom - foot(), th = tools.getMeasuredHeight(), tw = tools.getMeasuredWidth();
        boolean rtl = rtl();
        int tx = flat && !rtl ? x + wide - tw : x;
        tools.layout(tx, bottom - th, tx + tw, bottom);
        int rw = reel.getMeasuredWidth(), rh = reel.getMeasuredHeight();
        int rx = flat && rtl ? x + wide - rw : x;
        int floor = bottom - th - u.dp(SEAM), rb = flat ? bottom - (th - rh) / 2 : floor;
        if (flat) reel.layout(rx, bottom - Math.max(th, rh), rx + rw, bottom);
        else reel.layout(rx, rb - rh, rx + rw, rb);
        int full = tray.getMeasuredHeight(), seen = Math.round(full * Math.max(0, rise));
        tray.layout(tx, floor - seen, tx + tray.getMeasuredWidth(), floor);
        int by = reel.getTop() - bubble.getMeasuredHeight() - u.dp(10);
        bubble.layout(0, by, bubble.getMeasuredWidth(), by + bubble.getMeasuredHeight());
    }

    int trayHeight() { return Math.max(1, tray.getMeasuredHeight()); }
    /** Free space for the picture while the drawer is up. */
    void room(RectF out) {
        int gap = u.dp(14), top = head.getBottom() + gap, tw = tray.getMeasuredWidth();
        if (flat) {
            boolean rtl = rtl();
            float start = safe.left + side(), end = getWidth() - safe.right - side();
            float low = film.target > 0 ? reel.getTop() - gap : getHeight() - safe.bottom - side();
            out.set(rtl ? tools.getLeft() + tw + gap : start, top, rtl ? end : tools.getLeft() - gap, low);
        } else out.set(safe.left + side(), top, getWidth() - safe.right - side(),
                tools.getTop() - u.dp(SEAM) - tray.getMeasuredHeight() - gap);
        if (out.height() < u.dp(40)) out.bottom = out.top + u.dp(40);
    }
    /** Where a line of text can float without covering a control. */
    int floor() {
        int top = hidden ? getHeight() - safe.bottom : film.target > 0 && !flat ? reel.getTop() : tools.getTop();
        return getHeight() - top + u.dp(10);
    }
    /** Center of the delete button. */
    void bin(float[] out) {
        out[0] = tools.getLeft() + bin.getLeft() + bin.getWidth() / 2f;
        out[1] = tools.getTop() + tools.getHeight() / 2f;
    }

    // Player

    @Override public long position() { return s.video.position(); }
    @Override public long duration() { return s.video.duration(); }
    @Override public boolean moving() { return s.video.moving(); }
    @Override public void second(long ms) {
        String text = clock(ms);
        if (!text.contentEquals(elapsed.getText())) elapsed.setText(text);
    }
    @Override public void aim(long ms, float x) {
        s.awake();
        s.video.scrub(true);
        s.video.seek(ms);
        bubble.setText(clock(ms));
        bubble.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        float center = reel.getLeft() + ((View) wave.getParent()).getLeft() + wave.getLeft() + x, half = bubble.getMeasuredWidth() / 2f;
        bubble.layout(0, bubble.getTop(), bubble.getMeasuredWidth(), bubble.getBottom());
        bubble.setTranslationX(Math.max(safe.left + u.dp(6), Math.min(getWidth() - safe.right - u.dp(6) - 2 * half, center - half)));
        if (bubble.getTag() != null) return;
        bubble.setTag(this);
        if (!u.fx.enabled()) { bubble.setAlpha(1); return; }
        bubble.setPivotX(half);
        bubble.setPivotY(bubble.getHeight() + u.dp(18));
        bubble.setScaleX(.5f);
        bubble.setScaleY(.5f);
        u.fx.move(bubble, Motion.QUICK).alpha(1).scaleX(1).scaleY(1).start();
    }
    @Override public void release(long ms) {
        s.video.seek(ms);
        s.video.scrub(false);
        s.awake();
        if (bubble.getTag() == null) return;
        bubble.setTag(null);
        if (u.fx.enabled()) u.fx.move(bubble, Motion.EFFECT).alpha(0).scaleX(.8f).scaleY(.8f).start();
        else bubble.setAlpha(0);
    }

    static String clock(long ms) {
        long sec = Math.max(0, ms) / 1000;
        return sec >= 3600 ? String.format(Locale.getDefault(), "%d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60)
                : String.format(Locale.getDefault(), "%d:%02d", sec / 60, sec % 60);
    }
    static String spoken(Context c, long ms) {
        long sec = Math.max(0, ms) / 1000;
        MeasureFormat f = MeasureFormat.getInstance(c.getResources().getConfiguration().getLocales().get(0), MeasureFormat.FormatWidth.WIDE);
        Measure rest = new Measure(sec % 60, MeasureUnit.SECOND);
        if (sec < 60) return f.formatMeasures(rest);
        if (sec < 3600) return f.formatMeasures(new Measure(sec / 60, MeasureUnit.MINUTE), rest);
        return f.formatMeasures(new Measure(sec / 3600, MeasureUnit.HOUR), new Measure(sec / 60 % 60, MeasureUnit.MINUTE), rest);
    }

    // Drawer

    private View details() {
        Library.Item item = s.item();
        LinearLayout box = u.col();
        // The title above already says who made it. Here the first thing is what they wrote.
        if (!item.caption.isEmpty()) {
            u.gap(box, 4);
            TextView text = u.text(item.caption.trim(), 16, false, t.ink);
            text.setLineSpacing(0, Digits.AIRY);
            text.setTextIsSelectable(true);
            text.setHighlightColor(Ui.alpha(t.accent, .35f));
            u.add(box, text);
            u.gap(box, 12);
        }
        if (!item.author.isEmpty()) fact(box, R.string.viewer_author, Say.who(item.author)).setTextIsSelectable(true);
        fact(box, R.string.viewer_site, "Import".equals(item.origin) ? a.getText(R.string.viewer_imported_long) : item.origin);
        if (item.sequence != null) fact(box, R.string.viewer_in_post,
                a.getString(R.string.viewer_place, item.sequence.index, item.sequence.count));
        if (item.date > 0) fact(box, R.string.viewer_saved, DateUtils.formatDateTime(a, item.date,
                DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_YEAR | DateUtils.FORMAT_SHOW_TIME));
        if (item.video && s.video.duration() > 0) {
            String d = clock(s.video.duration());
            fact(box, R.string.viewer_length, s.video.known && !s.video.sound ? d + ", " + a.getString(R.string.viewer_silent_in) : d);
        }
        int w = item.width > 0 ? item.width : s.page().sourceWidth, h = item.height > 0 ? item.height : s.page().sourceHeight;
        if (w > 0 && h > 0) fact(box, R.string.viewer_pixels, a.getString(R.string.viewer_by, w, h)).setTextDirection(View.TEXT_DIRECTION_LTR);
        String mime = item.mime == null ? "" : item.mime, kind = mime.substring(mime.indexOf('/') + 1).toUpperCase(Locale.ROOT);
        String codec = item.video ? s.video.format() : "";
        if (!kind.isEmpty()) fact(box, R.string.viewer_format, codec.isEmpty() ? kind : kind + ", " + codec);
        if (item.bytes > 0) fact(box, R.string.viewer_size, Say.size(a, item.bytes));
        if (item.name != null && !item.name.isEmpty()) fact(box, R.string.viewer_file, item.name).setTextIsSelectable(true);
        fact(box, R.string.viewer_folder, item.folder);
        if (s.link() != null) {
            TextView link = fact(box, R.string.viewer_link, s.link().replaceFirst("^https://(www\\.)?", ""));
            link.setTextColor(t.accent);
            link.setMaxLines(2);
            link.setEllipsize(android.text.TextUtils.TruncateAt.END);
            View row = (View) link.getParent();
            row.setContentDescription(a.getText(R.string.viewer_post));
            t.press(row, 12, s::post);
        }
        return box;
    }
    private TextView fact(LinearLayout box, int label, CharSequence value) {
        boolean stack = u.tight();
        LinearLayout row = stack ? u.col() : u.row();
        row.setGravity(Gravity.TOP | Gravity.START);
        u.pad(row, 0, 8, 0, 8);
        TextView key = u.text(label, 14, false, t.muted), text = u.text(value, 14, false, t.ink);
        // A file name is written left to right everywhere, but it stands beside its label.
        key.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        text.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        if (stack) {
            u.add(row, key);
            u.gap(row, 2);
            u.add(row, text);
        } else {
            u.add(row, key, Math.round(104 * Math.min(1.35f, u.fontScale)), Ui.W);
            u.gap(row, 12);
            u.flex(row, text);
        }
        row.setScreenReaderFocusable(true);
        u.add(box, row);
        return text;
    }

    private View actions() {
        LinearLayout box = u.col();
        row(box, "open", R.string.viewer_elsewhere, s::elsewhere);
        if (s.link() != null) {
            row(box, "go", R.string.viewer_post, s::post);
            row(box, "link", R.string.viewer_copy, s::copy);
        }
        android.graphics.drawable.AnimatedImageDrawable gif = s.page().moving();
        if (gif != null) row(box, gif.isRunning() ? "pause" : "play", gif.isRunning() ? R.string.viewer_still : R.string.viewer_move, () -> {
            s.page().play(!gif.isRunning());
            s.drawer(Drawer.NONE);
        });
        if (!s.item().video || s.page().failed) return box;
        if (Sound.may(s.item()) && (!s.video.known || s.video.sound)) row(box, "wave", R.string.motore_sound, s::sound);
        boolean[] on = {s.video.loops()};
        ImageView mark = u.icon("tick", t.accent, 24);
        mark.setVisibility(on[0] ? VISIBLE : INVISIBLE);
        LinearLayout loop = row(box, "refresh", R.string.viewer_loop, null);
        u.add(loop, mark, 24, 24);
        t.press(loop, 20, () -> {
            on[0] = !on[0];
            s.video.loop(on[0]);
            mark.setVisibility(on[0] ? VISIBLE : INVISIBLE);
            if (on[0]) u.fx.land(mark);
        });
        loop.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo n) {
                super.onInitializeAccessibilityNodeInfo(host, n);
                n.setClassName("android.widget.CheckBox");
                n.setCheckable(true);
                n.setChecked(on[0]);
            }
        });
        u.gap(box, 10);
        TextView label = u.text(R.string.viewer_speed, 14, false, t.muted);
        label.setAccessibilityHeading(true);
        u.add(box, label);
        u.gap(box, 8);
        StageCells speeds = new StageCells(a, t.raised, t.line, t.accent, 48);
        speeds.radio();
        NumberFormat number = NumberFormat.getInstance(a.getResources().getConfiguration().getLocales().get(0));
        StageCells.Cell[] cells = new StageCells.Cell[SPEEDS.length];
        for (int i = 0; i < SPEEDS.length; i++) {
            int index = i;
            boolean now = SPEEDS[i] == s.video.speed;
            // Numbers this short stay readable, larger ones would not fit five in a row.
            TextView face = u.one(number.format(SPEEDS[i]) + "×", 14, true, now ? t.onAccent : t.ink);
            face.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, u.dp(14) * Math.min(1.25f, u.fontScale));
            cells[i] = speeds.add(face, a.getString(R.string.viewer_times, number.format(SPEEDS[i])), () -> {
                s.video.speed(SPEEDS[index]);
                for (int j = 0; j < cells.length; j++) {
                    cells[j].choose(j == index, true);
                    ((TextView) cells[j].face).setTextColor(j == index ? t.onAccent : t.ink);
                }
            });
            cells[i].choose(now, false);
        }
        u.add(box, speeds);
        return box;
    }
    private LinearLayout row(LinearLayout box, String icon, int label, Runnable click) {
        LinearLayout row = u.row();
        row.setMinimumHeight(u.dp(56));
        u.pad(row, 0, 6, 0, 6);
        u.add(row, u.icon(icon, t.muted, 24), 24, 24);
        u.gap(row, 16);
        u.flex(row, u.text(label, 16, false, t.ink));
        row.setContentDescription(a.getText(label));
        if (click != null) t.press(row, 20, click);
        u.add(box, row);
        return row;
    }

    /** Grows out of the buttons and goes back under the finger. */
    private final class Tray extends FrameLayout {
        private final int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        private final ScrollView scroll = new ScrollView(a);
        int limit;
        private float downX, downY, base;
        private boolean dragging;
        private VelocityTracker speed;

        Tray() {
            super(StagePanel.this.a);
            setBackground(piece(ROUND, ROUND, TIGHT, TIGHT, false));
            setClickable(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            View handle = new View(a);
            handle.setBackground(u.shape(Ui.mix(t.panel, t.ink, .3f), 3));
            LayoutParams p = u.frame(34, 4, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            p.topMargin = u.dp(10);
            addView(handle, p);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setClipToPadding(false);
            scroll.setPadding(u.dp(20), 0, u.dp(20), u.dp(14));
            LayoutParams q = new LayoutParams(Ui.M, Ui.W);
            q.topMargin = u.dp(24);
            addView(scroll, q);
        }
        void fill(View content) {
            scroll.removeAllViews();
            scroll.scrollTo(0, 0);
            scroll.addView(content, Ui.M, Ui.W);
        }
        @Override protected void onMeasure(int w, int h) {
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(Math.max(u.dp(120), limit), MeasureSpec.AT_MOST));
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) begin(e);
            else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float dy = e.getRawY() - downY;
                if (dy > slop && dy > 1.3f * Math.abs(e.getRawX() - downX) && scroll.getScrollY() <= 0) {
                    dragging = true;
                    downY = e.getRawY();
                    return true;
                }
            }
            return false;
        }
        private void begin(MotionEvent e) {
            downX = e.getRawX();
            downY = e.getRawY();
            base = rise;
            dragging = false;
            if (speed != null) speed.recycle();
            speed = VelocityTracker.obtain();
        }
        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (speed != null) {
                // Raw coordinates: the drawer moves under the finger.
                MotionEvent raw = MotionEvent.obtain(e);
                raw.setLocation(e.getRawX(), e.getRawY());
                speed.addMovement(raw);
                raw.recycle();
            }
            float dy = e.getRawY() - downY;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_MOVE:
                    if (!dragging && dy > slop) { dragging = true; downY = e.getRawY(); dy = 0; }
                    if (dragging) s.rise.jump(Math.max(0, Math.min(1, base - dy / trayHeight())));
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (!dragging || speed == null) return true;
                    dragging = false;
                    speed.computeCurrentVelocity(1000);
                    float v = speed.getYVelocity();
                    speed.recycle();
                    speed = null;
                    boolean out = e.getActionMasked() == MotionEvent.ACTION_UP && (v > u.dp(700) || rise < .62f && v > -u.dp(200));
                    s.settle(!out, -v / trayHeight());
                    return true;
            }
            return true;
        }
    }

    /** Circle while there is something to start, rounded square while it runs. The triangle splits into the two bars. */
    private final class Play extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Swell morph = new Swell(a.ui.fx, 0, .82, 700, .002f, v -> invalidate());
        private final Swell press = new Swell(a.ui.fx, 0, .82, 700, .002f, v -> invalidate());
        private boolean on, held;

        Play() {
            super(StagePanel.this.a);
            p.setStrokeJoin(Paint.Join.ROUND);
        }
        void set(boolean playing) {
            if (on == playing) return;
            on = playing;
            morph.to(playing ? 1 : 0);
        }
        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            if (press == null || held == isPressed()) return;
            held = isPressed();
            press.to(held ? 1 : 0);
        }
        @Override protected void onDraw(Canvas c) {
            float d = u.density, m = Math.max(-.1f, Math.min(1.1f, morph.value)), k = press.value;
            float cx = getWidth() / 2f, cy = getHeight() / 2f, half = getWidth() / 2f - 1 * d;
            // Pressed, the shape is squeezed towards the other one.
            float r = half - (half - 17 * d) * Math.max(0, Math.min(1, m)) - 5 * d * k * (1 - m) ;
            p.setStyle(Paint.Style.FILL);
            p.setColor(t.accent);
            c.drawRoundRect(cx - half * (1 + .02f * k), cy - half * (1 - .07f * k), cx + half * (1 + .02f * k), cy + half * (1 - .07f * k), r, r, p);
            p.setColor(t.onAccent);
            p.setStyle(Paint.Style.FILL_AND_STROKE);
            p.setStrokeWidth(2.6f * d);
            float q = Math.max(0, Math.min(1, m));
            quad(c, cx, cy, d, q, new float[]{-4.6f, -7.6f, 1.6f, -3.8f, 1.6f, 3.8f, -4.6f, 7.6f}, new float[]{-6, -7, -3.4f, -7, -3.4f, 7, -6, 7});
            quad(c, cx, cy, d, q, new float[]{1.6f, -3.8f, 7.8f, 0, 7.8f, 0, 1.6f, 3.8f}, new float[]{3.4f, -7, 6, -7, 6, 7, 3.4f, 7});
        }
        private void quad(Canvas c, float cx, float cy, float d, float q, float[] from, float[] to) {
            path.rewind();
            for (int i = 0; i < 8; i += 2) {
                float x = cx + d * (from[i] * (1 - q) + to[i] * q), y = cy + d * (from[i + 1] * (1 - q) + to[i + 1] * q);
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            c.drawPath(path, p);
        }
    }

    /** Speaker drawn in the weight of the other icons. Its waves draw back when it goes silent. */
    private final class Speaker extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path body = new Path();
        private final Swell hush = new Swell(a.ui.fx, StageVideo.muted ? 1 : 0, .8, 700, .002f, v -> invalidateSelf());

        Speaker() {
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(1.88f);
            p.setColor(t.ink);
            body.moveTo(3.2f, 10.4f);
            body.quadTo(3.2f, 9, 4.6f, 9);
            body.lineTo(6.6f, 9);
            body.lineTo(10.6f, 5.6f);
            body.quadTo(12.2f, 4.4f, 12.2f, 6.4f);
            body.lineTo(12.2f, 17.6f);
            body.quadTo(12.2f, 19.6f, 10.6f, 18.4f);
            body.lineTo(6.6f, 15);
            body.lineTo(4.6f, 15);
            body.quadTo(3.2f, 15, 3.2f, 13.6f);
            body.close();
        }
        void mute(boolean value, boolean move) {
            float to = value ? 1 : 0;
            if (hush.target == to) return;
            if (move) hush.to(to); else hush.jump(to);
        }
        @Override public void draw(Canvas c) {
            float q = Math.max(0, Math.min(1, hush.value)), k = getBounds().width() / 24f;
            int save = c.save();
            c.translate(getBounds().left, getBounds().top);
            c.scale(k, k);
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(30);
            c.drawPath(body, p);
            p.setAlpha(255);
            p.setStyle(Paint.Style.STROKE);
            c.drawPath(body, p);
            float far = Math.max(0, 1 - q * 2), near = Math.max(0, Math.min(1, 2 - q * 2));
            if (q < 1) {
                if (near > 0) c.drawArc(11.6f, 8.2f, 18.4f, 15.8f, -48 * near, 96 * near, false, p);
                if (far > 0) c.drawArc(9.2f, 4.4f, 22, 19.6f, -48 * far, 96 * far, false, p);
            }
            float cross = Math.max(0, q * 2 - 1) * 2.7f;
            if (cross > 0) {
                c.drawLine(18.4f - cross, 12 - cross, 18.4f + cross, 12 + cross, p);
                c.drawLine(18.4f + cross, 12 - cross, 18.4f - cross, 12 + cross, p);
            }
            c.restoreToCount(save);
        }
        @Override public int getIntrinsicWidth() { return u.dp(24); }
        @Override public int getIntrinsicHeight() { return u.dp(24); }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
