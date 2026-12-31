package io.github.hoffo1987.riva;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * Progress as a channel of sea. What has arrived is deep water, a small boat sails where it ends, and a buoy
 * waits on the far side. Speed raises the waves and draws the wake. Rows use the same water without the boat.
 */
@SuppressLint("ViewConstructor")
final class Tide extends View {
    private static final float SCALE = .43f;
    private final Ui u;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), deep = new Paint(Paint.ANTI_ALIAS_FLAG), veil = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path(), basin = new Path();
    private final RectF box = new RectF();
    private final Matrix shift = new Matrix();
    private Shader drift;
    private final boolean boat;
    private final RivaSail sail;
    private final Surf surf, back;
    private float shown = -1, target = -1, calm = 1, pace, gust;
    private int color, track, foam;
    private long last;
    private float t, landed = -1;
    private boolean berthed, flat;
    /** The boat has reached the buoy. Runs once for every voyage. */
    Runnable moored = () -> {};

    /** boat false gives the slim line used in rows and in the dock. */
    Tide(Ui u, boolean boat) {
        super(u.a);
        this.u = u;
        this.boat = boat;
        sail = boat ? new RivaSail(u) : null;
        surf = boat ? new Surf(u.dp(46), u.dp(52)) : new Surf(u.dp(27), u.dp(38));
        back = boat ? new Surf(u.dp(64), u.dp(34)) : null;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        colors(u.accent, u.high);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void colors(int ink, int rail) {
        color = ink;
        track = rail;
        foam = u.dark ? Ui.mix(ink, 0xffffffff, .72f) : Ui.mix(ink, 0xffffffff, .8f);
        dye();
        invalidate();
    }

    /** 0..1, or -1 while nothing can be measured. */
    void set(float progress) {
        if (progress == target) return;
        // Never slide backwards from an unknown state or a new file.
        if (progress < 0 || !u.fx.enabled() || shown > progress) { shown = progress; pace = 0; }
        else if (shown < 0) shown = 0;
        if (progress < 1) { berthed = false; landed = -1; }
        target = progress;
        invalidate();
    }

    /** The water goes flat when the work is over or stuck. */
    void still(boolean value) {
        if (value == flat) return;
        flat = value;
        float next = value ? 0 : 1;
        if (!u.fx.enabled()) { calm = next; invalidate(); return; }
        ValueAnimator a = ValueAnimator.ofFloat(calm, next);
        a.setInterpolator(Motion.EFFECT);
        a.setDuration(Motion.SOFT.millis);
        a.addUpdateListener(v -> { calm = (float) v.getAnimatedValue(); invalidate(); });
        a.start();
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), u.dp(boat ? 70 : 16));
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float d = u.density, y = level(), lip = (boat ? 6 : 2.4f) * d, r = (boat ? 9 : 4) * d;
        box.set(0, y - lip, w, y + depth());
        basin.rewind();
        basin.addRoundRect(box, r, r, Path.Direction.CW);
        dye();
    }
    private void dye() {
        drift = new LinearGradient(0, 0, 1, 0, new int[]{color & 0xffffff, color, color & 0xffffff}, new float[]{0, .62f, 1}, Shader.TileMode.CLAMP);
        veil.setShader(drift);
        if (getHeight() == 0) return;
        deep.setShader(boat ? new LinearGradient(0, level() - u.dp(3), 0, level() + depth(), color,
                Ui.mix(color, u.dark ? 0xff2c4a80 : 0xff0f1f45, .42f), Shader.TileMode.CLAMP) : null);
        deep.setColor(color);
    }
    private float level() { return boat ? getHeight() - 21 * u.density : getHeight() / 2f - 2.2f * u.density; }
    private float depth() { return (boat ? 18 : 5.4f) * u.density; }

    /** Height of the boat over the bottom edge, where a picture can leave it. */
    float deck() { return 30 * u.density; }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        boolean run = u.fx.enabled() && isShown();
        float dt = last == 0 || now - last > 100 ? .016f : (now - last) * .001f, d = u.density;
        last = now;
        if (run) t += dt; else t = 1.3f;
        sail(run ? dt : 0, run);

        float w = getWidth(), y = level(), bottom = y + depth() + d;
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) { c.translate(w, 0); c.scale(-1, 1); }
        float amp = (boat ? 2.7f + 2.1f * gust : 1.5f + .8f * gust) * d * calm, pin = (boat ? 16 : 9) * d, step = (boat ? 3 : 2) * d;
        float half = 24 * d, room = boat ? w - 2 * half - 15 * d : w, hull = boat ? half + room * Math.max(0, shown) : 0;
        float sway = landed < 0 ? 0 : (float) (Math.exp(-landed * 4.6) * Math.sin(landed * 13)) * 4.5f * d;
        float x = hull + sway, front = boat ? shown < 0 ? 0 : x + 3 * d : w * Math.max(0, shown);

        int count = c.save();
        c.clipPath(basin);
        p.setStyle(Paint.Style.FILL);
        if (boat) {
            p.setColor(Ui.mix(track, color, .2f));
            fill(c, back, 0, w, y - 1.6f * d, bottom, amp * .8f, pin, step, p, false);
        }
        p.setColor(track);
        fill(c, surf, 0, w, y, bottom, amp, pin, step, p, false);
        if (!boat) {
            if (shown < 0) swell(c, w, y, bottom, amp, pin, step, run);
            else if (front > 0) {
                fill(c, surf, 0, w, y, bottom, amp, pin, step, deep, true, front);
                p.setColor(foam);
                glint(c, 0, front, y, amp, pin, step, w, .9f);
            }
            c.restoreToCount(count);
            if (run && calm > 0 && (shown < 1 || shown != target)) postInvalidateOnAnimation();
            return;
        }
        c.restoreToCount(count);
        buoy(c, w - 9 * d, y, amp, pin, w);
        float rise = lift(x, amp, pin, w), slope = (lift(x + 7 * d, amp, pin, w) - lift(x - 7 * d, amp, pin, w)) / (14 * d);
        float roll = (float) -Math.toDegrees(Math.atan(slope)) * .8f - gust * 3.2f + (landed < 0 ? 0 : (float) (Math.exp(-landed * 3.6) * Math.sin(landed * 11)) * -5);
        // The boat measures itself in dp: in pixels it would paint far more detail than anyone can see.
        c.save();
        c.scale(d, d);
        sail.draw(c, x / d, (y - rise) / d + 2.6f, SCALE, roll, landed >= 0 ? .4f * (float) Math.exp(-landed * 3) : .35f * (float) Math.sin(t * 2.6f) + .55f * gust);
        c.restore();

        c.save();
        c.clipPath(basin);
        // The near water is glass in front of the hull and full color under it.
        deep.setAlpha(255);
        if (front > 0) {
            fill(c, surf, 0, w, y + 1.4f * d, bottom, amp, pin, step, deep, true, front);
            p.setColor(foam);
            glint(c, 0, front, y + 1.4f * d, amp, pin, step, w, 1.5f);
        } else if (shown < 0) {
            swell(c, w, y + 1.4f * d, bottom, amp, pin, step, run);
        }
        wake(c, x, y + 1.4f * d, amp, pin, w);
        c.restoreToCount(count);
        if (run && (calm > 0 && (shown < 1 || shown != target) || landed >= 0 && landed < 1.1f)) postInvalidateOnAnimation();
    }

    /** Moves the boat. A critically damped pull: it picks up speed, and never runs past what has arrived. */
    private void sail(float dt, boolean run) {
        if (!run || target < 0) {
            shown = target;
            pace = gust = 0;
        } else {
            float before = shown;
            for (float left = dt; left > 0; left -= .008f) {
                float h = Math.min(.008f, left), pull = target >= 1 ? 19 : 9;
                pace += (pull * pull * (target - shown) - 2 * pull * pace) * h;
                shown += pace * h;
            }
            if (Math.abs(target - shown) < .0012f && Math.abs(pace) < .02f) { shown = target; pace = 0; }
            float wind = Math.min(1, Math.max(0, shown - before) / Math.max(.004f, dt) * 2.4f);
            gust += (wind - gust) * Math.min(1, dt * (wind > gust ? 9 : 2.6f));
        }
        if (target >= 1 && !berthed && shown > .975f) {
            berthed = true;
            landed = run ? 0 : 9;
            post(moored);
        } else if (landed >= 0) landed += dt;
    }

    private void fill(Canvas c, Surf s, float from, float to, float y, float bottom, float amp, float pin, float step, Paint ink, boolean nose) {
        fill(c, s, from, to, y, bottom, amp, pin, step, ink, nose, to);
    }
    /** The surface belongs to the whole channel. Water with a nose stops at end and curls over there. */
    private void fill(Canvas c, Surf s, float from, float to, float y, float bottom, float amp, float pin, float step, Paint ink, boolean nose, float end) {
        shape.rewind();
        if (nose) {
            for (float x = from; ; x += step) {
                float at = Math.min(x, end), up = lift(at, amp, pin, to);
                if (at == from) shape.moveTo(at, y - up); else shape.lineTo(at, y - up);
                if (x >= end) {
                    float r = Math.min(bottom - y, end);
                    shape.cubicTo(end + r * .5f, y - up, end + r * .34f, bottom, end - r * .5f, bottom);
                    break;
                }
            }
        } else {
            s.trace(shape, from, to, y, t, amp, step, pin);
            shape.lineTo(to, bottom);
        }
        shape.lineTo(from, bottom);
        shape.close();
        c.drawPath(shape, ink);
    }

    private float lift(float x, float amp, float pin, float w) {
        float edge = Math.max(.12f, Math.min(1, Math.min(x, w - x) / pin));
        return surf.height(x, t, amp * edge);
    }

    /** Light along the surface, thicker where a crest is about to break. */
    private void glint(Canvas c, float from, float end, float y, float amp, float pin, float step, float w, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width * u.density);
        shape.rewind();
        boolean open = false;
        for (float x = from + step; x < end - step; x += step) {
            float up = lift(x, amp, pin, w);
            if (up > amp * .12f) {
                if (open) shape.lineTo(x, y - up + width * u.density * .6f); else shape.moveTo(x, y - up + width * u.density * .6f);
                open = true;
            } else open = false;
        }
        p.setAlpha(Math.round(255 * (.42f + .4f * gust) * Math.max(.35f, calm)));
        c.drawPath(shape, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** Nothing can be measured yet: a patch of color drifts through the channel, under the same waves. */
    private void swell(Canvas c, float w, float y, float bottom, float amp, float pin, float step, boolean run) {
        float reach = w * .5f, at = run ? t * .5f % 1f * (w + reach) - reach : w * .25f;
        shift.setScale(reach, 1);
        shift.postTranslate(at, 0);
        drift.setLocalMatrix(shift);
        fill(c, surf, 0, w, y, bottom, amp, pin, step, veil, false);
    }

    /** Foam from the stern falls behind and thins out, and the bow throws a few drops. */
    private void wake(Canvas c, float x, float y, float amp, float pin, float w) {
        float force = gust * calm, d = u.density;
        if (force < .04f || shown < 0) return;
        p.setStyle(Paint.Style.STROKE);
        float gap = 11 * d, drift = t * 46 * d % gap, stern = x - 18 * d;
        for (int i = 0; i < 8; i++) {
            float at = stern - i * gap - drift, far = (i * gap + drift) / (8 * gap), size = 6.5f * d * (1 - far * .55f);
            if (at - size < 3 * d) break;
            float rise = lift(at - size / 2, amp, pin, w);
            p.setColor(foam);
            p.setAlpha(Math.round(235 * force * (1 - far)));
            p.setStrokeWidth(2.3f * d * (1 - far * .5f));
            c.drawLine(at - size, y - rise + (2 + 3.5f * far) * d, at, y - rise + (1.4f + 3.5f * far) * d, p);
            if (i % 2 == 0) c.drawLine(at - size * .8f, y - rise + (7 + 2 * far) * d, at - size * .2f, y - rise + (7 + 2 * far) * d, p);
        }
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 3; i++) {
            float age = (t * 2.1f + i / 3f) % 1f, bow = x + 21 * d + age * (5 + 3 * i) * d;
            float high = (9 + 3 * i) * d * force * 4 * age * (1 - age);
            p.setColor(foam);
            p.setAlpha(Math.round(230 * force * (1 - age)));
            c.drawCircle(bow, y - lift(x + 20 * d, amp, pin, w) - high, (1.5f - .8f * age) * d, p);
        }
    }

    /** The end of the voyage. Its lamp lights when the boat arrives. */
    private void buoy(Canvas c, float x, float y, float amp, float pin, float w) {
        float d = u.density, up = lift(x, amp, pin, w), tilt = (lift(x + 4 * d, amp, pin, w) - lift(x - 4 * d, amp, pin, w)) / (8 * d);
        c.save();
        c.translate(x, y - up);
        c.rotate((float) -Math.toDegrees(Math.atan(tilt)) + (landed < 0 ? 0 : (float) (Math.exp(-landed * 4) * Math.sin(landed * 15)) * 11));
        float lamp = landed < 0 ? 0 : Math.min(1, landed / .16f);
        if (landed >= 0 && landed < .7f) {
            float f = landed / .7f, grow = 1 - (1 - f) * (1 - f);
            p.setColor(Ui.alpha(u.sail, .5f * (1 - f)));
            c.drawCircle(0, -14.5f * d, (3 + 9 * grow) * d, p);
        }
        int body = u.dark ? Ui.mix(u.sail, 0xff2a1408, .18f) : u.sail;
        p.setColor(body);
        shape.rewind();
        shape.moveTo(-5.6f * d, 4 * d);
        shape.quadTo(-5.4f * d, -1 * d, -2.2f * d, -8.6f * d);
        shape.quadTo(0, -10.2f * d, 2.2f * d, -8.6f * d);
        shape.quadTo(5.4f * d, -1 * d, 5.6f * d, 4 * d);
        shape.close();
        c.drawPath(shape, p);
        p.setColor(u.dark ? 0xfffff0dc : 0xffffffff);
        shape.rewind();
        shape.moveTo(-4.2f * d, -2.6f * d);
        shape.lineTo(-3.3f * d, -5.4f * d);
        shape.lineTo(3.3f * d, -5.4f * d);
        shape.lineTo(4.2f * d, -2.6f * d);
        shape.close();
        c.drawPath(shape, p);
        // The side away from the light, over the body and its white band alike.
        p.setColor(0x3d2a1a5c);
        shape.rewind();
        shape.moveTo(-5.6f * d, 4 * d);
        shape.quadTo(-5.4f * d, -1 * d, -2.2f * d, -8.6f * d);
        shape.quadTo(-1.4f * d, -9.2f * d, -.4f * d, -9.3f * d);
        shape.quadTo(-1.8f * d, -3 * d, -1.4f * d, 4 * d);
        shape.close();
        c.drawPath(shape, p);
        p.setColor(Ui.mix(Ui.mix(track, u.ink, .3f), u.sail, lamp));
        c.drawCircle(0, -14.5f * d, (1.9f + .9f * lamp) * d, p);
        p.setColor(body);
        c.drawRect(-.7f * d, -13 * d, .7f * d, -9 * d, p);
        c.restore();
    }

    @Override protected void onDetachedFromWindow() {
        if (sail != null) sail.release();
        super.onDetachedFromWindow();
    }
}
