package io.github.hoffo1987.riva;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RuntimeShader;
import android.os.Build;
import android.os.SystemClock;

/**
 * The water. From Android 13 a shader moves one swell and everything on it, below the same picture is made of lenses
 * and slices of the reflection. In dp, with the origin where the horizon meets the left edge.
 */
final class BaySea extends BayInk {
    static final int BOATS = 4;
    /** Pixels of the reflected coast for each dp. The water breaks it anyway. */
    private static final float GRAIN = 1.5f;
    private static final float SIDE = 40;
    private static final int ROWS = 64;

    /** x, waterline, scale (negative when it sails to the left) and opacity of every hull that is reflected. */
    final float[] boats = new float[BOATS * 4];
    /** x, y, radius and strength of the circle left by a finger. */
    final float[] ring = new float[4];
    /** Direction of the beam seen from above, and its strength. */
    float beamX = 1, beamY, beam;
    /** Extra light on the water, for fireworks and flashes. */
    float flash;
    /** Reflections come after the first frame: how much of them is there. */
    float seen;
    private long since;

    private final BayCoast coast;
    private final BayLight sun;
    private final float w, depth, density;
    private final float[] mesh = new float[(ROWS + 1) * 4];
    private final int[] tint = new int[(ROWS + 1) * 2];
    private Bitmap land, rig;
    private String source;
    private Object glass;
    private LinearGradient body, veil;
    private RadialGradient pool;

    BaySea(BayCoast coast, BayLight sun, float density) {
        this.coast = coast;
        this.sun = sun;
        this.density = density;
        w = coast.w;
        depth = Math.max(40, coast.h - coast.line);
        int[] water = {sun.far, sun.mid, sun.deep, Ui.mix(sun.deep, sun.shoal, .55f), sun.shoal};
        body = new LinearGradient(0, 0, 0, depth, water, new float[]{0, .16f, .52f, 1 - 52 / Math.max(120, depth), 1 - 22 / Math.max(120, depth)}, CLAMP);
        veil = new LinearGradient(0, 0, 0, depth, new int[]{Ui.alpha(sun.far, .10f), Ui.alpha(sun.mid, .50f), Ui.alpha(sun.deep, .90f), Ui.alpha(sun.shoal, .92f)},
                new float[]{0, .22f, .60f, 1}, CLAMP);
        pool = new RadialGradient(0, 0, 1, new int[]{Ui.alpha(sun.glow, .85f), Ui.alpha(sun.glow, .30f), sun.glow & 0xffffff}, new float[]{0, .5f, 1}, CLAMP);
    }

    /** The coast and the boat as the water sees them. Slow: may run on another thread with a coast of its own. */
    static Reflection reflect(BayCoast coast, RivaSail rig) {
        int wide = Math.round((coast.w + SIDE * 2) * GRAIN), tall = Math.round(118 * coast.scale * GRAIN);
        Bitmap land = Bitmap.createBitmap(wide, tall, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(land);
        c.scale(GRAIN, GRAIN);
        c.translate(SIDE, 0);
        coast.mirrored(c);
        return new Reflection(land, rig.picture());
    }
    static final class Reflection {
        final Bitmap land, rig;
        Reflection(Bitmap land, Bitmap rig) { this.land = land; this.rig = rig; }
    }
    /** water is the source of the shader, null where it cannot run. */
    void reflect(Reflection made, String water) {
        land = made.land;
        rig = made.rig;
        source = water;
        glass = null;
        since = SystemClock.uptimeMillis();
    }
    void release() { glass = null; }

    /** soft lets the reflections surface instead of switching them on. */
    void draw(Canvas c, float t, float pan, float gust, boolean soft) {
        seen = land == null ? 0 : soft ? Math.min(1, (SystemClock.uptimeMillis() - since) / 700f) : 1;
        if (Build.VERSION.SDK_INT < 33 || source == null || !c.isHardwareAccelerated()) { lenses(c, t, pan, gust, seen); return; }
        if (seen < 1) lenses(c, t, pan, gust, 0);
        glass(c, t, pan, gust);
    }

    // Android 13 and later

    @TargetApi(33) private void glass(Canvas c, float t, float pan, float gust) {
        RuntimeShader s = (RuntimeShader) glass;
        if (s == null) {
            try { s = new RuntimeShader(source); }
            catch (IllegalArgumentException refused) {
                source = null;
                lenses(c, t, pan, gust, seen);
                return;
            }
            s.setFloatUniform("area", w, depth);
            s.setFloatUniform("unit", density);
            s.setFloatUniform("sun", coast.sx, coast.radius, sun.night ? .62f + .38f * bright() : 1, sun.y);
            s.setFloatUniform("tower", coast.tower);
            s.setFloatUniform("rigSize", rig.getWidth(), rig.getHeight());
            s.setColorUniform("far", sun.far);
            s.setColorUniform("mid", sun.mid);
            s.setColorUniform("deep", sun.deep);
            s.setColorUniform("shoal", sun.shoal);
            s.setColorUniform("spark", sun.spark);
            s.setColorUniform("glow", sun.glow);
            s.setInputShader("land", smooth(land));
            s.setInputShader("rig", smooth(rig));
            glass = s;
        }
        s.setFloatUniform("t", t);
        s.setFloatUniform("gust", gust);
        s.setFloatUniform("landAt", SIDE - pan * .8f, GRAIN);
        s.setFloatUniform("boats", boats);
        s.setFloatUniform("ring", ring);
        s.setFloatUniform("beam", beamX, beamY, beam, flash);
        shader(s);
        p.setAlpha(Math.round(255 * seen));
        c.drawRect(0, 0, w, depth, p);
        p.setShader(null);
    }
    private static BitmapShader smooth(Bitmap b) {
        BitmapShader s = new BitmapShader(b, CLAMP, CLAMP);
        if (Build.VERSION.SDK_INT >= 33) s.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
        return s;
    }
    /** How much of the moon is lit. */
    private float bright() { return .5f - .5f * (float) Math.cos(sun.moon * 2 * PI); }

    // Before Android 13, and pictures drawn by the processor

    private void lenses(Canvas c, float t, float pan, float gust, float mirror) {
        shader(body);
        c.drawRect(0, 0, w, depth, p);
        if (land != null && mirror > 0) {
            // The coast on a sheet that the swell bends, row after row.
            float tall = land.getHeight() / GRAIN;
            for (int i = 0; i <= ROWS; i++) {
                float f = i / (float) ROWS, y = tall * f, s = (y + 6) / (depth + 6), z = -(float) Math.log(s) * 9;
                float lean = (2 + 26 * s) * (.7f * sin(z * 2.1f + t * 1.5f) + .4f * sin(z * .9f - t * 1.1f)) * (.3f + .5f * s) * (1 + .6f * gust);
                row(i, -SIDE + pan * .8f + lean, y, w + SIDE * 2, (1 - .8f * f) * mirror);
            }
            sheet(c, land);
        }
        shader(veil);
        c.drawRect(0, 0, w, depth, p);
        swell(c, t, gust);
        if (mirror > 0) hulls(c, t, mirror);
        glitter(c, t);
        if (beam > 0) spot(c);
        if (ring[3] > 0) {
            fill(sun.spark, .5f * ring[3]);
            p.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < 2; i++) {
                float r = Math.max(1, ring[2] - i * 11);
                p.setStrokeWidth(2.2f - i * .8f);
                c.drawOval(ring[0] - r, ring[1] - r / 2.6f, ring[0] + r, ring[1] + r / 2.6f, p);
            }
            p.setStyle(Paint.Style.FILL);
        }
    }
    /** Rows of the same lenses, small at the horizon and wide at the shore, rolling toward us. */
    private void swell(Canvas c, float t, float gust) {
        for (int i = 0; i < 92; i++) {
            float roll = (seed(i) + t * .016f) % 1, y = depth * roll * roll, s = (y + 6) / (depth + 6);
            float breath = .75f + .25f * sin(t * (.8f + seed(i + 200)) + i), len = (16 + 92 * seed(i + 100)) * (.16f + s) * breath * (1 + .3f * gust);
            float x = w * (seed(i + 300) * 1.1f - .05f) + 6 * s * sin(t * .5f + i), fade = sin(PI * Math.min(1, roll * 1.04f));
            if (i % 3 == 0) fill(sun.deep, .34f * fade * (1 - .5f * s));
            else if (i % 3 == 1) fill(Ui.mix(sun.far, sun.mid, .25f), .40f * fade * (1 - .55f * s));
            else fill(s > .55f ? Ui.mix(sun.shoal, sun.spark, .35f) : sun.mid, .38f * fade);
            dash(c, x - len / 2, y, len, .7f + 4.6f * s);
        }
    }
    private void row(int i, float x, float y, float wide, float alpha) {
        mesh[i * 4] = x;
        mesh[i * 4 + 1] = mesh[i * 4 + 3] = y;
        mesh[i * 4 + 2] = x + wide;
        tint[i * 2] = tint[i * 2 + 1] = Ui.alpha(0xffffffff, alpha);
    }
    private void sheet(Canvas c, Bitmap b) {
        fill(0xffffffff);
        c.drawBitmapMesh(b, 1, ROWS, mesh, 0, tint, 0, p);
    }
    private void hulls(Canvas c, float t, float mirror) {
        if (rig == null) return;
        for (int b = 0; b < BOATS; b++) {
            float size = Math.abs(boats[b * 4 + 2]), x = boats[b * 4], y = boats[b * 4 + 1], here = boats[b * 4 + 3] * mirror;
            if (here <= 0) continue;
            c.save();
            c.translate(x, y);
            if (boats[b * 4 + 2] < 0) c.scale(-1, 1);
            for (int i = 0; i <= ROWS; i++) {
                // The picture of the boat has its waterline near the bottom: from there it goes down, upside down.
                float f = i / (float) ROWS, down = Math.max(0, 103 - 105 * f) / 103;
                float lean = size * (.6f + 9 * down) * (.7f * sin(down * 40 + t * 2.1f) + .3f * sin(down * 15 - t * 1.3f)), gap = .5f + .5f * sin(down * 47 + t * 1.7f);
                row(i, -58 * size + lean, 88 * size * down, 116 * size, .82f * here * (1 - down) * (1 - .8f * Math.min(1, down * 2) * gap));
            }
            sheet(c, rig);
            c.restore();
        }
    }
    private void glitter(Canvas c, float t) {
        float power = sun.night ? .62f + .38f * bright() : 1, r = coast.radius;
        c.save();
        c.translate(coast.sx, 0);
        c.scale(r * 2.2f, depth * .34f);
        shader(pool);
        p.setAlpha(Math.round(200 * power));
        c.drawRect(-1, 0, 1, 1, p);
        c.restore();
        fill(sun.spark);
        for (int i = 0; i < 116; i++) {
            float f = i / 116f, y = .6f + depth * .94f * f * f, s = (y + 6) / (depth + 6), wide = r * (.55f + 3.4f * y / depth);
            float pulse = .5f + .5f * sin(t * (1.6f + 2 * seed(i + 20)) + i * 2.1f), side = (seed(i + 50) + seed(i + 90) + seed(i + 130)) / 1.5f - 1;
            float len = (5 + 50 * s) * (.35f + .8f * pulse) * (1 - .7f * Math.abs(side));
            p.setAlpha(Math.round(255 * power * (.96f - .3f * f) * (.55f + .45f * pulse) * ease(10, 70, depth - y)));
            dash(c, coast.sx + side * wide - len / 2, y, len, .8f + 2.6f * s);
        }
        dash(c, coast.sx - r * 1.7f, .5f, r * 3.4f, 1.6f);
        for (int i = 0; i < 9; i++) {
            float a = sin(t * (1.3f + .8f * seed(i)) + i * 4.7f);
            if (a > .2f) glint(c, w * seed(i + 5), 14 + depth * .4f * seed(i + 15), a * 2.6f);
        }
    }
    /** Where the beam lands. */
    private void spot(Canvas c) {
        if (beamY > .2f) return;
        float reach = 26 + 90 * -beamY, y = 8 + depth * .52f * -beamY, x = coast.tower + beamX * w * .8f;
        c.save();
        c.translate(x, y);
        c.scale(reach * 1.5f, 6 + 24 * -beamY);
        shader(pool);
        p.setAlpha(Math.round(150 * beam));
        c.drawCircle(0, 0, 1, p);
        c.restore();
    }
}
