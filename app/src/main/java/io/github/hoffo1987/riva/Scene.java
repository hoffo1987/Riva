package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;

/**
 * A small illustration of a state: nothing here yet, no network, a post that is gone. It moves for a few seconds
 * when it comes into view, answers a touch, and then rests. The words next to it say everything it means.
 */
@SuppressLint("ViewConstructor")
class Scene extends View {
    enum Kind {
        /** Nothing saved yet. */
        EMPTY,
        /** A search, or a filter, without results. */
        SEARCH,
        FAVORITES,
        OFFLINE,
        /** Expired or removed. */
        GONE,
        /** Private, or a sign-in is needed. */
        CLOSED,
        /** The site asks for time. */
        WAIT,
        /** No space left on the phone. */
        FULL,
        /** Belongs to someone who has not allowed a copy. */
        RIGHTS,
        /** Looked for and not found. */
        LOST,
        /** Safe on the phone. */
        HARBOR
    }

    /** Seconds of movement after it appears, and after a touch. */
    private static final float AWAKE = 9, AGAIN = 5, CALM = 2;
    /** Where the clock starts, and where it stays without animations. */
    private static final float FIRST = 1.3f;
    private static final float TOUCH = 1500;

    final Ui u;
    private final Vista vista;
    /** Diameter in dp of the round size, or 0. */
    private final int round;
    /** Seconds of a story that runs once and stops on its last picture. 0 for a scene that only breathes. */
    private final float story;
    private boolean told;
    /** Shared by the stories of one page: they run one at a time. */
    private Scene[] turn = {null};
    private float seconds = FIRST, left = AWAKE + CALM, tap = 1, radius;
    /** Center of the view on the picture, and how much of it is seen from top to bottom. */
    private float[] look = {0, 100, Vista.HIGH};
    /** Corners when they are not all the same. */
    private float[] corners;
    private final Path edge = new Path();
    private final Rect area = new Rect();
    private boolean shown, scheduled;
    private long previous;
    private final Runnable frame = this::step;
    private final ViewTreeObserver.OnPreDrawListener watch = () -> {
        if (!scheduled && wants() && canMove()) {
            turn[0] = this;
            previous = SystemClock.uptimeMillis();
            schedule(0);
        }
        return true;
    };

    /** As wide as its place. */
    static Scene of(Ui u, Kind kind) { return new Scene(u, Coast.of(u, kind), 0); }
    /** A porthole on the same scene, for a row or a panel. */
    static Scene small(Ui u, Kind kind, int dp) { return new Scene(u, Coast.of(u, kind), dp); }

    Scene(Ui u, Vista vista, int round) {
        super(u.a);
        this.u = u;
        this.vista = vista;
        this.round = round;
        radius = u.dp(round > 0 ? round / 2f : 28);
        story = vista.story();
        if (story > 0) seconds = u.fx.enabled() ? 0 : story;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        setClipToOutline(true);
        if (round > 0) return;
        setOnClickListener(v -> play());
        // A thing to touch, not a control: the keyboard and screen readers go past it.
        setFocusable(false);
    }

    /** What a request that did not work looks like. The need of a story says more than the problem. */
    static Kind of(Download d) {
        switch (d.need) {
            case SIGN_IN: case OFF: case ENDED: case PRIVATE: return Kind.CLOSED;
            case CHECK: case WAIT: return Kind.WAIT;
            case EXPIRED: case HIDDEN: return Kind.GONE;
            case UNREAD: return Kind.LOST;
        }
        switch (d.problem) {
            case OFFLINE: case INTERRUPTED: return Kind.OFFLINE;
            case TIMEOUT: case WAIT: return Kind.WAIT;
            case LOGIN: case PRIVATE: return Kind.CLOSED;
            case GONE: return Kind.GONE;
            case RIGHTS: return Kind.RIGHTS;
            case STORAGE: return Kind.FULL;
            default: return Kind.LOST;
        }
    }

    /** What happened in a few words, for a row with a line of its own, or 0 when Say is already short. */
    static int brief(Download d) {
        switch (d.need) {
            case SIGN_IN: return R.string.brief_sign_in;
            case OFF: return R.string.brief_off;
            case ENDED: return R.string.brief_ended;
            case CHECK: return R.string.brief_check;
            case WAIT: return R.string.brief_wait;
            case PRIVATE: case UNREAD: return R.string.brief_browser;
            case EXPIRED: return R.string.brief_expired;
            case HIDDEN: return 0;
        }
        switch (d.problem) {
            case OFFLINE: case TIMEOUT: case GONE: case CHANGED: return 0;
            case WAIT: return R.string.brief_wait;
            case LOGIN: return R.string.brief_login;
            case PRIVATE: return R.string.brief_private;
            case RIGHTS: return R.string.brief_rights;
            case UNSUPPORTED: return d.key != null ? R.string.brief_empty : R.string.brief_unsupported;
            case STORAGE: return R.string.brief_storage;
            case FILE: return d.local() ? R.string.brief_local : R.string.brief_file;
            case INTERRUPTED: return R.string.brief_interrupted;
            default: return R.string.brief_site;
        }
    }

    /** Puts the scene of a failure on top of the panel that explains it, and takes it away when the request moves again. */
    static void explain(Ui u, LinearLayout panel, Download d) {
        View top = panel.getChildAt(0);
        Scene old = top instanceof Scene ? (Scene) top : null;
        Kind kind = d.state == Download.State.FAILED && !u.landscape() ? of(d) : null;
        if (old != null && old.getTag() == kind) return;
        if (old != null) panel.removeView(old);
        if (kind == null) return;
        Scene scene = of(u, kind);
        scene.setTag(kind);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.M, Ui.W);
        p.bottomMargin = u.dp(16);
        panel.addView(scene, 0, p);
        if (panel.isLaidOut()) u.fx.enter(scene, 18);
    }

    /** Above the words, or beside them when the screen is low. */
    static LinearLayout with(Ui u, Kind kind, LinearLayout words) {
        LinearLayout box = u.landscape() ? u.row() : u.col();
        Scene scene = of(u, kind);
        if (u.landscape()) {
            box.setGravity(Gravity.CENTER_VERTICAL);
            u.flex(box, scene);
            u.gap(box, 24);
            u.flex(box, words);
        } else {
            u.add(box, scene, u.wide() ? 560 : Ui.M, Ui.W);
            u.gap(box, 24);
            u.add(box, words);
        }
        return box;
    }

    /** In a list it has the outline of the pictures it stands among. */
    Scene corner(int dp) {
        radius = u.dp(dp);
        invalidateOutline();
        return this;
    }

    /** Different corners at the top and at the bottom, for a scene that is part of a group. */
    Scene corners(int top, int bottom) {
        float t = u.dp(top), b = u.dp(bottom);
        corners = new float[]{t, t, t, t, b, b, b, b};
        setClipToOutline(false);
        // The group has given it a color, which would show along the edge.
        setBackground(null);
        return this;
    }

    Scene turns(Scene[] shared) { turn = shared; return this; }

    void play() {
        left = Math.max(left, AGAIN + CALM);
        if (!canMove()) return;
        u.buzz(this, HapticFeedbackConstants.CLOCK_TICK);
        if (story > 0) {
            // From the beginning. Another story in progress stops where it is and waits.
            if (turn[0] != null && turn[0] != this) turn[0].stop();
            turn[0] = this;
            told = false;
            seconds = 0;
            setAlpha(.5f);
            u.fx.move(this, Motion.EFFECT).alpha(1).start();
        } else tap = 0;
        previous = SystemClock.uptimeMillis();
        removeCallbacks(frame);
        schedule(0);
    }

    @Override protected void onMeasure(int w, int h) {
        if (round > 0) { setMeasuredDimension(u.dp(round), u.dp(round)); return; }
        int wide = MeasureSpec.getSize(w);
        if (MeasureSpec.getMode(h) == MeasureSpec.EXACTLY) { setMeasuredDimension(wide, MeasureSpec.getSize(h)); return; }
        float most = story > 0 ? Math.max(200, Math.min(320, u.heightDp() * (u.landscape() ? .8f : .5f)))
                : Math.max(132, Math.min(300, u.heightDp() * (u.landscape() ? .5f : u.heightDp() < 640 ? .26f : .34f)));
        setMeasuredDimension(wide, Math.min(u.dp(most), Math.round(wide * (story > 0 ? .86f : .6f))));
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (w == 0 || h == 0) return;
        look = round > 0 ? vista.close() : vista.whole(w, h);
        float scale = h / look[2];
        vista.size(w / 2f / scale + Math.abs(look[0]), scale);
        if (corners == null) return;
        edge.rewind();
        edge.addRoundRect(0, 0, w, h, corners, Path.Direction.CW);
    }
    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), scale = h / look[2];
        if (corners != null) c.clipPath(edge);
        c.translate(w / 2 - look[0] * scale, h / 2 - look[1] * scale);
        c.scale(scale, scale);
        vista.play(c, seconds, tap);
    }

    // Clock

    /** There is something left to show, and no other story is being told. */
    private boolean wants() { return story > 0 ? !told && (turn[0] == null || turn[0] == this) : left > 0; }
    private boolean canMove() {
        return shown && isHardwareAccelerated() && isAttachedToWindow() && hasWindowFocus() && u.fx.enabled() &&
                getLocalVisibleRect(area) && area.height() * 2 > getHeight();
    }
    private void schedule(long delay) {
        scheduled = true;
        if (delay <= 0) postOnAnimation(frame); else postOnAnimationDelayed(frame, delay);
    }
    private void step() {
        scheduled = false;
        if (!canMove()) { stop(); return; }
        long now = SystemClock.uptimeMillis();
        float ms = Math.max(1, Math.min(64, now - previous));
        previous = now;
        if (story > 0) {
            seconds = Math.min(story, seconds + ms * .001f);
            invalidate();
            if (seconds < story) { schedule(0); return; }
            told = true;
            turn[0] = null;
            return;
        }
        left -= ms * .001f;
        // It slows down instead of freezing.
        seconds += ms * .001f * Math.max(0, Math.min(1, left / CALM));
        tap = Math.min(1, tap + ms / TOUCH);
        invalidate();
        if (left > 0) schedule(tap < 1 ? 0 : 28);
    }
    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        shown = visible;
        if (visible) left = Math.max(left, AWAKE + CALM);
        else stop();
    }
    private void stop() {
        removeCallbacks(frame);
        scheduled = false;
        tap = 1;
        if (turn[0] == this) turn[0] = null;
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        // A frame, for the clock to notice.
        if (focused && wants()) invalidate();
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(watch);
    }
    @Override protected void onDetachedFromWindow() {
        stop();
        if (getViewTreeObserver().isAlive()) getViewTreeObserver().removeOnPreDrawListener(watch);
        vista.release();
        super.onDetachedFromWindow();
    }
}
