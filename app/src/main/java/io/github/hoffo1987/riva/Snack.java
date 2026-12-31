package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A line that says what just happened, with one way to act on it. One at a time. */
@SuppressLint("ViewConstructor")
final class Snack extends LinearLayout {
    private static final String TAG = "snack";
    private final Ui u;
    private Runnable expired;
    private final Runnable timeout = () -> leave(true);
    /** Where it is, away from its place. */
    private final Swell across, down;
    private int patience;
    private boolean gone;
    /** When it goes away, and what was left when a finger stopped the clock. */
    private long until, left;
    private boolean held, level;
    private final Paint water = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Snack(Ui u) {
        super(u.a);
        this.u = u;
        setTag(TAG);
        across = new Swell(u.fx, 0, .82, 420, .5f, v -> place());
        down = new Swell(u.fx, 0, .76, 460, .5f, v -> place());
    }
    private void place() {
        float far = Math.max(1, u.dp(76)), y = down.value / far, side = Math.abs(across.value) / Math.max(1, getWidth());
        setTranslationX(across.value);
        setTranslationY(down.value);
        setAlpha(Math.max(0, Math.min(1, 1.25f - Math.max(y, side * 1.6f))));
        setScaleX(1 - .16f * Math.max(0, Math.min(1, y)));
        setScaleY(getScaleX());
    }

    /** expired runs when the line goes away without its action being used. bottom is in pixels. */
    static void show(Ui u, ViewGroup host, CharSequence text, CharSequence action, Runnable act, Runnable expired, int bottom) {
        dismiss(host);
        Snack s = new Snack(u);
        s.expired = expired;
        int fill = u.dark ? 0xffe6eaf4 : 0xff15295a, ink = u.dark ? 0xff131c2c : 0xffffffff, accent = u.dark ? 0xff254683 : 0xffffc79a;
        s.setGravity(Gravity.CENTER_VERTICAL);
        s.setBackground(u.shape(fill, 28));
        s.setClipToOutline(true);
        u.raise(s);
        s.setMinimumHeight(u.dp(52));
        u.pad(s, 20, 4, action == null ? 20 : 6, 4);
        TextView t = u.text(text, 14, false, ink);
        u.pad(t, 0, 8, 0, 8);
        t.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        s.addView(t, new LayoutParams(Ui.W, Ui.W, 1));
        if (action != null) {
            u.gap(s, 8);
            TextView b = u.plain(action, () -> {
                s.leave(false);
                act.run();
            });
            b.setTextColor(accent);
            u.fx.feedback(b, b.getBackground(), null, Ui.alpha(ink, .14f), accent);
            s.addView(b, Ui.W, Ui.W);
        }
        FrameLayout.LayoutParams p = u.frame(Ui.W, Ui.W, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.leftMargin = p.rightMargin = u.dp(16);
        p.bottomMargin = bottom;
        host.addView(s, p);
        if (u.fx.enabled()) s.down.jump(u.dp(76));
        s.down.to(0);
        AccessibilityManager am = u.a.getSystemService(AccessibilityManager.class);
        int flags = AccessibilityManager.FLAG_CONTENT_TEXT | (action == null ? 0 : AccessibilityManager.FLAG_CONTENT_CONTROLS);
        int base = action == null ? 3200 : 5500;
        s.patience = am == null ? base : am.getRecommendedTimeoutMillis(base, flags);
        s.level = expired != null && action != null && u.fx.enabled();
        s.water.setColor(accent);
        s.count(s.patience);
    }

    // The clock. Nobody reads and holds it at the same time against it, so it stops under a finger

    private void count(long millis) {
        held = false;
        until = SystemClock.uptimeMillis() + millis;
        removeCallbacks(timeout);
        postDelayed(timeout, millis);
        invalidate();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN && !gone) {
            held = true;
            left = Math.max(0, until - SystemClock.uptimeMillis());
            removeCallbacks(timeout);
        }
        boolean used = super.dispatchTouchEvent(e);
        // It goes on from where it was, with time enough to lift the finger and read again.
        if (held && !gone && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) count(Math.max(left, Math.min(patience, 1500)));
        return used;
    }
    /** While something can still be undone, the water left says for how long. */
    @Override protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        if (!level) return;
        float share = Math.max(0, Math.min(1, (held ? left : until - SystemClock.uptimeMillis()) / (float) patience)), in = u.dp(18), wide = (getWidth() - 2 * in) * share;
        float from = getLayoutDirection() == LAYOUT_DIRECTION_RTL ? getWidth() - in - wide : in;
        if (wide > 0) c.drawRect(from, getHeight() - u.dp(2), from + wide, getHeight(), water);
        if (share > 0 && !held && !gone) postInvalidateOnAnimation();
    }

    /** Ends the current line now and runs what it was holding back. */
    static void dismiss(ViewGroup host) {
        View old = host.findViewWithTag(TAG);
        if (old instanceof Snack) ((Snack) old).leave(true);
    }

    private void leave(boolean expire) {
        if (gone) return;
        over(expire);
        down.tune(1, 700).away(u.dp(76), down.velocity, this::remove);
    }
    private void remove() { if (getParent() != null) ((ViewGroup) getParent()).removeView(this); }
    private void over(boolean expire) {
        gone = true;
        removeCallbacks(timeout);
        Runnable last = expired;
        expired = null;
        setTag(null);
        if (expire && last != null) last.run();
    }

    // Thrown away with a finger, sideways or down

    private float x0, y0;
    private boolean dragging, sideways;
    private VelocityTracker speed;

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (gone) return true;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = e.getRawX();
                y0 = e.getRawY();
                dragging = false;
                if (speed != null) speed.recycle();
                speed = VelocityTracker.obtain();
                return false;
            case MotionEvent.ACTION_MOVE: return begin(e);
        }
        return false;
    }
    private boolean begin(MotionEvent e) {
        float dx = Math.abs(e.getRawX() - x0), dy = e.getRawY() - y0;
        if (dragging || gone || Math.max(dx, dy) < ViewConfiguration.get(u.a).getScaledTouchSlop()) return dragging;
        dragging = true;
        sideways = dx > dy;
        x0 = e.getRawX() - across.value;
        y0 = e.getRawY() - down.value;
        return true;
    }
    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (gone || speed == null) return true;
        MotionEvent raw = MotionEvent.obtain(e);
        raw.setLocation(e.getRawX(), e.getRawY());
        speed.addMovement(raw);
        raw.recycle();
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_MOVE && begin(e)) {
            if (sideways) across.jump(e.getRawX() - x0); else down.jump(Math.max(0, e.getRawY() - y0));
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            speed.computeCurrentVelocity(1000);
            float v = sideways ? speed.getXVelocity() : speed.getYVelocity(), at = sideways ? across.value : down.value;
            speed.recycle();
            speed = null;
            if (!dragging) return true;
            boolean out = action == MotionEvent.ACTION_UP && (Math.abs(v) > u.dp(500) ? v * at > 0 : Math.abs(at) > (sideways ? getWidth() * .3f : u.dp(26)));
            if (!out) (sideways ? across : down).to(0, v, null);
            else {
                over(true);
                if (sideways) across.tune(1, 420).away(Math.signum(at) * (getWidth() + getLeft()), v, this::remove);
                else down.tune(1, 700).away(u.dp(76), v, this::remove);
            }
        }
        return true;
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(timeout);
        Runnable last = expired;
        expired = null;
        if (last != null) last.run();
        super.onDetachedFromWindow();
    }
}
