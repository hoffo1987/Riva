package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/** Position in a video. What has been played is water: it rolls while the video runs and lies flat when it stops. */
@SuppressLint("ViewConstructor")
final class StageWave extends View {
    interface Reel {
        long position();
        long duration();
        boolean moving();
        /** x is the center of the handle inside this view. */
        void aim(long ms, float x);
        void release(long ms);
        /** The clock beside the wave has to change. */
        void second(long ms);
    }

    private final Ui u;
    private final StageTone tone;
    private final Reel reel;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wave = new Path();
    private final Swell grip;
    private float swell, phase, downX, lastX, at;
    private long last, said = -1, tick = -1;
    private boolean held;

    StageWave(MainActivity a, StageTone tone, Reel reel) {
        super(a);
        u = a.ui;
        this.tone = tone;
        this.reel = reel;
        grip = new Swell(a.ui.fx, 0, .82, 900, .002f, v -> invalidate());
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        setFocusable(true);
        setForeground(tone.hit(12, false));
        setDefaultFocusHighlightEnabled(false);
        setContentDescription(a.getText(R.string.viewer_position));
    }

    /** Something changed outside: play, pause, a jump. */
    void wake() { invalidate(); }
    boolean held() { return held; }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(MeasureSpec.getSize(w), u.dp(48)); }

    private float side() { return u.dp(7); }
    private float span() { return getWidth() - 2 * side(); }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis(), all = Math.max(1, reel.duration());
        float dt = last == 0 ? .016f : Math.min(.1f, (now - last) * .001f), d = u.density;
        last = now;
        boolean alive = u.fx.enabled(), run = reel.moving() && !held;
        swell = alive ? swell + ((run ? 1 : 0) - swell) * Math.min(1, dt * 7) : 0;
        if (swell < .004f && !run) swell = 0;
        // Slow on purpose: it accompanies the picture and must not compete with it.
        phase += dt * 2.7f * swell;
        long ms = held ? Math.round(at * (double) all) : Math.min(all, reel.position());
        if (ms / 1000 != said) {
            said = ms / 1000;
            reel.second(ms);
        }
        float left = side(), right = getWidth() - side(), x = left + span() * Math.min(1, ms / (float) all), y = getHeight() / 2f;
        float hold = Math.max(0, Math.min(1.2f, grip.value)), stroke = 4 * d, gap = (7.5f - 1.5f * hold) * d;

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(stroke);
        p.setColor(tone.track);
        if (x + gap < right) c.drawLine(x + gap, y, right, y, p);
        p.setColor(tone.accent);
        float to = x - gap;
        if (to > left) {
            wave.rewind();
            float amp = 3 * d * swell, len = 28 * d;
            for (float q = left; ; q += 2.5f * d) {
                float qq = Math.min(q, to), edge = Math.min(1, Math.min(qq - left, to - qq) / (len * .5f));
                float yy = y + amp * edge * (float) Math.sin(qq / len * 2 * Math.PI - phase);
                if (q == left) wave.moveTo(qq, yy); else wave.lineTo(qq, yy);
                if (qq >= to) break;
            }
            c.drawPath(wave, p);
        }
        // A thin upright handle marks an instant better than a disc does.
        p.setStyle(Paint.Style.FILL);
        p.setColor(tone.ink);
        float half = (2.6f - .7f * hold) * d, tall = (10 + 6 * hold) * d;
        c.drawRoundRect(x - half, y - tall, x + half, y + tall, half, half, p);

        if (!isShown()) return;
        if (alive && (run || swell > 0)) postInvalidateOnAnimation();
        else if (run) postInvalidateDelayed(200);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        long all = reel.duration();
        if (all <= 0) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                downX = lastX = e.getX();
                at = Math.min(1, reel.position() / (float) all);
                // Taken by the handle it stays under the finger, touched elsewhere it comes to the finger.
                if (Math.abs(side() + span() * at - downX) > u.dp(24)) at = clamp((downX - side()) / span());
                held = true;
                tick = notch(all);
                grip.to(1);
                aim(all);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!held) return true;
                // Far above the wave the same movement counts for less, for the exact frame in a long video.
                float away = Math.max(0, -e.getY() - u.dp(44)) / u.dp(90);
                at = clamp(at + (e.getX() - lastX) / span() / (1 + 3 * away));
                lastX = e.getX();
                long n = notch(all);
                if (n != tick) {
                    tick = n;
                    if (Build.VERSION.SDK_INT >= 34) u.buzz(this, HapticFeedbackConstants.SEGMENT_FREQUENT_TICK);
                }
                aim(all);
                return true;
            case MotionEvent.ACTION_UP:
                performClick();
                // Falls through: a canceled touch also leaves the video where the finger was.
            case MotionEvent.ACTION_CANCEL:
                if (!held) return true;
                held = false;
                grip.to(0);
                reel.release(Math.round(at * (double) all));
                invalidate();
                return true;
        }
        return true;
    }
    @Override public boolean performClick() { super.performClick(); return true; }
    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
    private long notch(long all) { return Math.round(at * (double) all) / Math.max(1000, all / 40); }
    private void aim(long all) {
        reel.aim(Math.round(at * (double) all), side() + span() * at);
        invalidate();
    }

    @Override public boolean onKeyDown(int key, KeyEvent e) {
        if (key == KeyEvent.KEYCODE_DPAD_LEFT) { step(-1); return true; }
        if (key == KeyEvent.KEYCODE_DPAD_RIGHT) { step(1); return true; }
        return super.onKeyDown(key, e);
    }
    private void step(int way) {
        long all = reel.duration(), jump = Math.max(1000, Math.min(5000, all / 20));
        reel.release(Math.max(0, Math.min(all, reel.position() + way * jump)));
        invalidate();
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED);
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
        super.onInitializeAccessibilityNodeInfo(n);
        long all = reel.duration(), now = Math.min(all, reel.position());
        n.setClassName("android.widget.SeekBar");
        if (all <= 0) return;
        n.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0, all / 1000f, now / 1000f));
        n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
        CharSequence state = getContext().getString(R.string.viewer_time_of, StagePanel.spoken(getContext(), now), StagePanel.spoken(getContext(), all));
        if (Build.VERSION.SDK_INT >= 30) n.setStateDescription(state);
        else n.setText(state);
    }
    @Override public boolean performAccessibilityAction(int action, Bundle args) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) { step(1); return true; }
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) { step(-1); return true; }
        if (action == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId() && args != null) {
            reel.release((long) (args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE) * 1000));
            invalidate();
            return true;
        }
        return super.performAccessibilityAction(action, args);
    }
}
