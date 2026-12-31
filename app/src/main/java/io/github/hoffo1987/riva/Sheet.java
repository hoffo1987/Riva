package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.LinkedHashMap;
import java.util.Map;

/** Panel from the bottom edge. It can be dragged, dismissed with back, and changed in place. */
@SuppressLint("ViewConstructor")
final class Sheet extends FrameLayout implements Back.Step {
    private final Ui u;
    private final Back back;
    private final View scrim;
    private final Panel panel;
    private final LinearLayout frame;
    /** Everything under the handle. Put long content in it: it scrolls when it does not fit. */
    private final ScrollView scroll;
    private final FrameLayout slot, foot;
    private final Rect safe = new Rect();
    private final Grip grip;
    private final Paint below = new Paint();
    /** How far down the panel is, in pixels. Everything else follows it. */
    private final Swell rise;
    private Runnable closed;
    /** steady: the panel changes height in place and the page behind stays as dark as it is. */
    private boolean closing, locked, steady;
    private float squeeze;
    /** What was underneath, with how screen readers and the keyboard could reach it. */
    private final Map<View, int[]> covered = new LinkedHashMap<>();
    /** Runs when what was underneath is within reach again: something else there may have come or gone meanwhile. */
    Runnable revealed;

    Sheet(Ui u, Back back) {
        super(u.a);
        this.u = u;
        this.back = back;
        scrim = new View(u.a);
        scrim.setBackgroundColor(u.dark ? 0x99000000 : 0x73131c2c);
        scrim.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        scrim.setOnClickListener(v -> { if (!locked) close(); });
        // Only for the finger. A keyboard has the back key.
        scrim.setFocusable(false);
        addView(scrim, Ui.M, Ui.M);
        panel = new Panel();
        addView(panel, u.frame(u.wide() || u.landscape() ? 560 : Ui.M, Ui.W, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        frame = u.col();
        panel.addView(frame, Ui.M, Ui.W);
        grip = new Grip();
        frame.addView(grip, new LinearLayout.LayoutParams(Ui.M, u.dp(25)));
        scroll = new ScrollView(u.a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        slot = new FrameLayout(u.a);
        scroll.addView(slot, Ui.M, Ui.W);
        frame.addView(scroll, new LinearLayout.LayoutParams(Ui.M, Ui.W, 1));
        foot = new FrameLayout(u.a);
        foot.setBackgroundColor(u.low);
        panel.setClipChildren(false);
        setClipChildren(false);
        frame.addView(foot, Ui.M, Ui.W);
        below.setColor(u.low);
        rise = new Swell(u.fx, 0, .84, 400, .5f, this::place);
        setVisibility(INVISIBLE);
    }

    /** title is spoken by screen readers when the panel opens. footer stays visible under long content. */
    Sheet show(ViewGroup host, CharSequence title, View content, View footer, Runnable onClosed) {
        closed = onClosed;
        // On this view: the panel itself is not important for screen readers, and would be silent.
        setAccessibilityPaneTitle(title);
        fill(content, footer);
        // Screen readers and the keyboard must not reach what is underneath.
        for (int i = 0; i < host.getChildCount(); i++) {
            View v = host.getChildAt(i);
            covered.put(v, new int[]{v.getImportantForAccessibility(), v instanceof ViewGroup ? ((ViewGroup) v).getDescendantFocusability() : 0});
            v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            if (v instanceof ViewGroup) ((ViewGroup) v).setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        }
        // After blocking, or the focus would fall on another view of the page.
        View had = host.findFocus();
        if (had != null) had.clearFocus();
        host.addView(this, Ui.M, Ui.M);
        requestApplyInsets();
        back.push(this);
        scrim.setAlpha(0);
        post(() -> {
            if (closing) return;
            setVisibility(VISIBLE);
            if (u.fx.enabled()) rise.jump(panel.getHeight());
            rise.to(0);
        });
        return this;
    }

    private void fill(View content, View footer) {
        foot.removeAllViews();
        int side = u.dp(u.margin());
        slot.setPadding(side, u.dp(6), side, u.dp(footer == null ? 18 : 12));
        // What stays is not taken out and put back: it may be in the middle of something.
        if (content.getParent() != slot) {
            slot.removeAllViews();
            slot.addView(content, Ui.M, Ui.W);
        }
        if (footer != null) foot.addView(footer, Ui.M, Ui.W);
        ground();
    }
    /** It covers what slides behind the buttons, down to the edge of the screen. */
    private void ground() {
        int side = u.dp(u.margin()), more = foot.getChildCount() == 0 ? 0 : 1;
        foot.setPadding(side, u.dp(8) * more, side, u.dp(14) * more + safe.bottom);
    }

    /** The same with another name, which screen readers speak. */
    void swap(CharSequence title, View content, View footer) {
        if (title != null) setAccessibilityPaneTitle(title);
        swap(content, footer);
    }
    /** New content in the same panel. The edge glides to the new height. */
    void swap(View content, View footer) {
        int before = panel.getHeight();
        boolean same = content.getParent() == slot;
        fill(content, footer);
        scroll.scrollTo(0, 0);
        if (!u.fx.enabled() || !isLaidOut() || closing) return;
        if (!same) u.fx.fadeIn(content);
        panel.addOnLayoutChangeListener(new OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                v.removeOnLayoutChangeListener(this);
                if (closing) return;
                float was = rise.velocity;
                steady = true;
                rise.jump(rise.value + v.getHeight() - before);
                rise.to(0, was, () -> {
                    steady = false;
                    place(0);
                });
            }
        });
    }

    /** While locked only close() works. */
    void lock(boolean value) { locked = value; }
    boolean open() { return getParent() != null && !closing; }

    private void place(float y) {
        float down = Math.max(0, y), all = Math.max(1, panel.getHeight());
        panel.setTranslationY(y);
        // What is inside is a little behind the panel that carries it.
        slot.setTranslationY(steady ? 0 : down * .08f);
        // Only the upper edge moves when the height changes: the buttons under the thumb stay.
        foot.setTranslationY(steady ? -y : 0);
        if (!steady) scrim.setAlpha(Math.max(0, 1 - down / all) * (1 - .3f * squeeze));
        grip.bend(Math.min(1, down / u.dp(110)));
        invalidate();
    }
    private void squeeze(float amount) {
        squeeze = amount;
        panel.setPivotY(panel.getHeight());
        panel.setPivotX(panel.getWidth() / 2f);
        panel.setScaleX(1 - .09f * amount);
        panel.setScaleY(1 - .05f * amount);
    }
    /** Pulled further up than it goes, the panel has no gap under it. */
    @Override protected boolean drawChild(Canvas c, View child, long time) {
        if (child == panel && rise.value < 0) c.drawRect(panel.getLeft(), panel.getBottom() + rise.value - 1, panel.getRight(), getHeight(), below);
        return super.drawChild(c, child, time);
    }

    private void settle(float speed) {
        rise.to(0, speed, null);
        if (squeeze == 0) return;
        float from = squeeze;
        // The back gesture was taken back.
        new Swell(u.fx, from, .8, 420, .002f, this::squeeze).to(0);
    }

    void close() { close(0); }
    /** speed is that of the finger that threw it, in pixels a second. */
    private void close(float speed) {
        if (closing) return;
        closing = true;
        back.remove(this);
        // Now, not after the movement: something else may already be opening over the page.
        reveal();
        if (getParent() == null) return;
        if (!u.fx.enabled() || getVisibility() != VISIBLE) { finish(); return; }
        steady = false;
        rise.tune(1, 620).away(panel.getHeight() + u.dp(24), Math.max(speed, rise.velocity), this::finish);
    }
    /** At once: what was underneath is about to be built again. */
    void drop() {
        if (getParent() == null) return;
        closing = true;
        back.remove(this);
        rise.stop();
        finish();
    }
    private void finish() {
        ViewGroup host = (ViewGroup) getParent();
        if (host != null) host.removeView(this);
        reveal();
        Runnable c = closed;
        closed = null;
        if (c != null) c.run();
    }
    private void reveal() {
        covered.forEach((v, was) -> {
            v.setImportantForAccessibility(was[0]);
            if (v instanceof ViewGroup) ((ViewGroup) v).setDescendantFocusability(was[1]);
        });
        covered.clear();
        if (revealed != null) revealed.run();
    }

    @Override public void back() { if (!locked) close(); }
    @Override public void progress(float amount, boolean left) {
        if (locked || closing || !u.fx.enabled()) return;
        steady = false;
        squeeze(amount);
        rise.jump(amount * u.dp(56));
    }
    @Override public void cancel() { if (!closing) settle(0); }

    void insets(Rect r) {
        safe.set(r);
        ground();
        LayoutParams p = (LayoutParams) panel.getLayoutParams();
        p.topMargin = r.top + u.dp(20);
        p.leftMargin = r.left;
        p.rightMargin = r.right;
        panel.setLayoutParams(p);
    }

    private final class Panel extends FrameLayout {
        private final int slop = ViewConfiguration.get(u.a).getScaledTouchSlop();
        private float downX, downY, last;
        /** Where the finger has taken the panel, before it resists. */
        private float pulled;
        private boolean dragging, past;
        private VelocityTracker speed;

        Panel() {
            super(u.a);
            GradientDrawable d = u.shape(u.low, 28, 0);
            setBackground(d);
            setClickable(true);
            // Opened from the keyboard, it holds the focus unseen: a second Enter must not answer the question that has just come up.
            setFocusable(!u.a.getWindow().getDecorView().isInTouchMode());
            setDefaultFocusHighlightEnabled(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onMeasure(int w, int h) {
            int max = Math.max(u.dp(180), Sheet.this.getMeasuredHeight() - safe.top - u.dp(20));
            if (max <= u.dp(180)) max = MeasureSpec.getSize(h);
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(Math.min(MeasureSpec.getSize(h), max), MeasureSpec.AT_MOST));
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = last = e.getRawY();
                    dragging = false;
                    if (speed != null) speed.recycle();
                    speed = VelocityTracker.obtain();
                    // Caught on its way up.
                    if (!closing && !locked && rise.running() && Math.abs(rise.value) > u.dp(24)) { grab(e); return true; }
                    break;
                case MotionEvent.ACTION_MOVE:
                    float dy = e.getRawY() - downY;
                    boolean way = dy > slop && scroll.getScrollY() <= 0 || dy < -slop && !scroll.canScrollVertically(1) && !scroll.canScrollVertically(-1);
                    if (!locked && !closing && way && Math.abs(dy) > Math.abs(e.getRawX() - downX) * 1.4f) {
                        grab(e);
                        return true;
                    }
            }
            return false;
        }
        private void grab(MotionEvent e) {
            rise.stop();
            steady = false;
            pulled = rise.value;
            dragging = true;
            past = false;
            last = e.getRawY();
        }
        /** The panel gives way downwards and holds back upwards. */
        private float held(float y) {
            float give = u.dp(46);
            return y >= 0 ? y : -give * (float) (1 - Math.exp(y / (give * 2.4f)));
        }
        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (speed != null) {
                // Raw coordinates: the panel moves under the finger.
                MotionEvent raw = MotionEvent.obtain(e);
                raw.setLocation(e.getRawX(), e.getRawY());
                speed.addMovement(raw);
                raw.recycle();
            }
            // Closed from elsewhere while the finger still holds it: it goes on leaving.
            if (closing) { dragging = false; return true; }
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: return true;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging) {
                        if (locked || Math.abs(e.getRawY() - downY) <= slop) return true;
                        grab(e);
                    }
                    pulled += e.getRawY() - last;
                    last = e.getRawY();
                    rise.jump(held(pulled));
                    boolean far = pulled > getHeight() * .32f;
                    if (far != past) u.buzz(this, HapticFeedbackConstants.CLOCK_TICK);
                    past = far;
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (!dragging) return true;
                    dragging = false;
                    float v = 0;
                    if (speed != null) {
                        speed.computeCurrentVelocity(1000);
                        v = speed.getYVelocity();
                        speed.recycle();
                        speed = null;
                    }
                    boolean out = e.getActionMasked() == MotionEvent.ACTION_UP &&
                            (v > u.dp(900) || past && v > -u.dp(200));
                    if (out) close(v); else settle(rise.value < 0 ? 0 : v);
                    return true;
            }
            return true;
        }
    }

    /** The bar to hold. Pulled down it bends to show the way out. */
    private final class Grip extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private float bend;

        Grip() {
            super(u.a);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(u.dp(5));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        void bend(float to) {
            if (Math.abs(to - bend) < .01f && to != 0 || to == bend) return;
            bend = to;
            invalidate();
        }
        @Override protected void onDraw(Canvas c) {
            float x = getWidth() / 2f, y = getHeight() / 2f + u.density, half = u.density * (15.5f + 2.5f * bend), dip = u.density * 4 * bend;
            p.setColor(Ui.mix(u.low, u.ink, .22f + .16f * bend));
            path.rewind();
            path.moveTo(x - half, y - dip);
            path.quadTo(x - half * .2f, y + dip, x, y + dip);
            path.quadTo(x + half * .2f, y + dip, x + half, y - dip);
            c.drawPath(path, p);
        }
    }
}
