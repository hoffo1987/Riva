package io.github.hoffo1987.riva;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

/** One brush and the few strokes every part of the bay is made of. Not to be shared between threads. */
class BayInk {
    static final Shader.TileMode CLAMP = Shader.TileMode.CLAMP;
    static final float PI = (float) Math.PI;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final Path path = new Path();

    BayInk() {
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
    }

    static float sin(float r) { return (float) Math.sin(r); }
    static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
    static float mix(float a, float b, float t) { return a + (b - a) * t; }
    /** 0 before from, 1 after to, no corners in between. */
    static float ease(float from, float to, float v) {
        float t = clamp((v - from) / (to - from));
        return t * t * (3 - 2 * t);
    }
    /** The same number every time, evenly spread in 0..1. */
    static float seed(int i) {
        int h = i * 0x27d4eb2d;
        h = (h ^ h >>> 15) * 0x85ebca6b;
        return ((h ^ h >>> 13) & 0xffff) / 65536f;
    }

    void fill(int tint) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(tint);
    }
    void fill(int tint, float alpha) { fill(Ui.alpha(tint, alpha)); }
    void shader(Shader gradient) {
        fill(Color.WHITE);
        p.setShader(gradient);
    }
    void begin(float x, float y) {
        path.rewind();
        path.moveTo(x, y);
    }
    void finish(Canvas c) {
        path.close();
        c.drawPath(path, p);
    }
    void stroke(Canvas c, float width, int tint) {
        fill(tint);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }
    void line(Canvas c, float x, float y, float endX, float endY, float width, int tint) {
        fill(tint);
        p.setStrokeWidth(width);
        c.drawLine(x, y, endX, endY, p);
    }
    /** A lens of light or shadow lying on the water. HWUI smooths ellipses analytically, thin paths it does not. */
    void dash(Canvas c, float x, float y, float length, float height) {
        c.drawOval(x, y - height * .48f, x + length, y + height * .48f, p);
    }
    void glint(Canvas c, float x, float y, float r) {
        begin(x, y - r);
        path.quadTo(x, y, x + r * .78f, y);
        path.quadTo(x, y, x, y + r);
        path.quadTo(x, y, x - r * .78f, y);
        path.quadTo(x, y, x, y - r);
        finish(c);
    }
    /** Varargs only for static artwork, never in a moving layer. */
    void polygon(Canvas c, float... xy) {
        begin(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
        finish(c);
    }
    /** The same points joined by a curve that stays close to them. */
    void curve(float... xy) {
        begin(xy[0], xy[1]);
        for (int i = 2; i < xy.length - 2; i += 2)
            path.quadTo(xy[i], xy[i + 1], (xy[i] + xy[i + 2]) / 2, (xy[i + 1] + xy[i + 3]) / 2);
        path.lineTo(xy[xy.length - 2], xy[xy.length - 1]);
    }
}
