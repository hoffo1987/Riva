package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;

/** Short waits. A small sea shut in a glass float: every time the shape rolls over, the water sloshes and settles. */
@SuppressLint("ViewConstructor")
final class Loader extends View {
    private static final Forms.Kind[] ORDER = {Forms.Kind.SHELL, Forms.Kind.STARFISH, Forms.Kind.PEBBLE,
            Forms.Kind.SUN, Forms.Kind.HELM, Forms.Kind.BUOY};
    private static final int BEAT = 860;
    private final Ui u;
    private final int size;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path glass = new Path(), water = new Path();
    private final Surf surf;
    private final int far, foam;
    private long start;

    Loader(Ui u, int sizeDp) {
        super(u.a);
        this.u = u;
        size = u.dp(sizeDp);
        surf = new Surf(size * .72f, size * .9f);
        far = Ui.mix(u.tint, u.accent, .45f);
        foam = Ui.mix(u.accent, 0xffffffff, .78f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(resolveSize(size, w), resolveSize(size, h));
    }
    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        if (start == 0) start = now;
        boolean run = u.fx.enabled();
        long elapsed = run ? now - start : 0;
        int index = (int) (elapsed / BEAT);
        float beat = run ? elapsed % BEAT * .001f : 1, t = run ? elapsed * .001f : .4f;
        float f = run ? Motion.LIVELY.getInterpolation(Math.min(1, elapsed % BEAT / (float) Motion.LIVELY.millis)) : 0;
        float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(getWidth(), getHeight()) * .5f * .94f;
        Forms.trace(glass, ORDER[index % ORDER.length], ORDER[(index + 1) % ORDER.length], f, cx, cy, r, run ? (index + f) * 40 : 0);
        p.setColor(u.tint);
        c.drawPath(glass, p);
        int count = c.save();
        c.clipPath(glass);
        // Shut in, the water swings as one. The roll sets it going and friction stops it.
        float swing = (index % 2 == 0 ? 1 : -1) * (float) (Math.exp(-beat * 3.1) * Math.sin(beat * 10.5)) * r * .34f;
        float amp = r * (.065f + .05f * (float) Math.exp(-beat * 3));
        body(c, cx, cy - r * .02f, r, -swing * .7f, t * .7f + 9, amp, far);
        body(c, cx, cy + r * .1f, r, swing, t, amp, u.accent);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.2f * u.density, r * .055f));
        p.setColor(foam);
        water.rewind();
        surface(cx, cy + r * .1f + p.getStrokeWidth() * .6f, r * .82f, swing * .82f, t, amp);
        c.drawPath(water, p);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 3 && run; i++) {
            float age = (t * .55f + i * .37f) % 1f, x = cx + r * (.42f * i - .4f) + r * .06f * (float) Math.sin(t * 4 + i);
            p.setColor(Ui.alpha(foam, .55f * (1 - age)));
            c.drawCircle(x, cy + r * (.92f - .66f * age), r * (.035f + .03f * age), p);
        }
        c.restoreToCount(count);
        if (run && isShown()) postInvalidateOnAnimation();
    }

    private void body(Canvas c, float cx, float y, float r, float swing, float t, float amp, int color) {
        water.rewind();
        surface(cx, y, r, swing, t, amp);
        water.lineTo(cx + r, y + r * 1.4f);
        water.lineTo(cx - r, y + r * 1.4f);
        water.close();
        p.setColor(color);
        c.drawPath(water, p);
    }
    private void surface(float cx, float y, float r, float swing, float t, float amp) {
        for (int i = 0; i <= 20; i++) {
            float side = i / 10f - 1, x = cx + r * side, up = surf.height(x, t, amp) + swing * (float) Math.sin(side * Math.PI / 2);
            if (i == 0) water.moveTo(x, y - up); else water.lineTo(x, y - up);
        }
    }
}
