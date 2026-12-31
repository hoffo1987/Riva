package io.github.hoffo1987.riva;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;

/** The boat of Riva: cover, progress line and fleet. The origin is at the waterline, one unit of scale gives 116 by 105. */
final class RivaSail extends BayInk {
    static final int WIDE = 116, TALL = 105;
    private final Shader main, belly, jib, sheen, topside, bow, cabin, spar;
    private final int navy, band, bandDark, shade, cotton, seam, teak, port, light;
    private final float amount;
    private final boolean night;
    private static final int COLUMNS = 16, ROWS = 12;
    private final float[] mesh = new float[(COLUMNS + 1) * (ROWS + 1) * 2];
    private final int[] tints = new int[mesh.length];
    private final RectF place = new RectF();
    private final float density;
    /** Everything but the sails, the sails, and the pixels both have for each unit. */
    private Bitmap hull, cloth;
    private float grain;

    RivaSail(Ui u) { this(u, u.dark, night(u.dark) ? 0xffffa165 : 0xfffa7945, 0xffffffff, 0); }
    private static boolean night(boolean dark) { return dark; }

    /** band is the color sewn along the sails, light and amount are the hour that falls on everything. */
    RivaSail(Ui u, boolean night, int band, int light, float amount) {
        density = u.density;
        this.night = night;
        this.light = light;
        this.amount = amount;
        this.band = tone(band);
        bandDark = Ui.mix(this.band, night ? 0xff5a2a5e : 0xffa8304a, .5f);
        navy = night ? 0xff101936 : 0xff152953;
        shade = tone(night ? 0xffa7a0cb : 0xfff0b48a);
        cotton = tone(night ? 0xffffeed8 : 0xfffffbee);
        seam = night ? 0x50403c70 : 0x46b0603c;
        teak = tone(night ? 0xffb9775c : 0xffe09a62);
        port = night ? 0xffffcf72 : tone(0xffffedc5);
        int bright = tone(night ? 0xfff6f1ff : 0xffffffff), warm = tone(night ? 0xffffe9cd : 0xfffff0cc), low = tone(night ? 0xffcdc4e4 : 0xffffd3a0);
        main = new LinearGradient(-5, -54, -47, -38, new int[]{shade, warm, bright, warm, low}, new float[]{0, .20f, .44f, .76f, 1}, CLAMP);
        belly = new LinearGradient(-6, 0, -26, 0, Ui.alpha(shade, .95f), Ui.alpha(shade, 0), CLAMP);
        jib = new LinearGradient(4, -34, 35, -48, new int[]{shade, low, warm, bright, warm}, new float[]{0, .16f, .42f, .74f, 1}, CLAMP);
        sheen = new RadialGradient(20, -40, 30, 0x99ffffff, 0x00ffffff, CLAMP);
        topside = new LinearGradient(0, -14, 0, 1, night ? new int[]{0xff3b4b86, 0xff24316a, 0xff151e47, 0xff1d2a5c} : new int[]{0xff3f68a8, 0xff254683, 0xff15295a, 0xff1f3d74},
                new float[]{0, .32f, .74f, 1}, CLAMP);
        bow = new LinearGradient(-54, 0, 58, 0, new int[]{Ui.alpha(navy, .7f), Ui.alpha(navy, 0), Ui.alpha(tone(0xffffd9a8), .05f), Ui.alpha(tone(night ? 0xffaebcff : 0xffffd9a8), .42f)},
                new float[]{0, .4f, .7f, 1}, CLAMP);
        cabin = new LinearGradient(0, -16, 0, -9, cotton, Ui.mix(cotton, shade, .7f), CLAMP);
        spar = new LinearGradient(-4.2f, 0, -1.8f, 0, new int[]{0xff5d3a45, teak, tone(0xffffd9a0)}, null, CLAMP);
    }
    private int tone(int color) { return amount == 0 ? color : Ui.mix(color, light, amount); }

    /** x and y in canvas pixels, roll in degrees, wind a signed displacement around 0. */
    void draw(Canvas c, float x, float y, float scale, float roll, float wind) {
        draw(c, x, y, scale, roll, wind, SystemClock.uptimeMillis() % 1_000_000 * .001f, 1);
    }
    /** t moves the pennant and the cloth, hoist is 1 with the sails up and 0 when they are down on the boom. */
    void draw(Canvas c, float x, float y, float scale, float roll, float wind, float t, float hoist) {
        c.save();
        c.translate(x, y);
        c.scale(scale, scale);
        c.rotate(roll);
        float a = Math.max(-1.6f, Math.min(1.6f, wind));
        if (hull == null || grain < grain(scale) * .72f) prepare(scale);
        bend(a, t, hoist);
        line(c, -50, -11, -3, -95, .5f, 0x90604358);
        fill(0xffffffff);
        c.drawBitmapMesh(cloth, COLUMNS, ROWS, mesh, 0, tints, 0, p);
        place.set(-58, -103, 58, 2);
        fill(0xffffffff);
        c.drawBitmap(hull, null, place, p);
        pennant(c, a, t);
        c.restore();
    }

    /** Two pictures painted once: paths this rich would take longer than the sea at every frame. On any thread, before the first draw. */
    void prepare(float scale) {
        grain = grain(scale);
        hull = paint(false);
        cloth = paint(true);
    }
    private float grain(float scale) { return Math.max(1.5f, Math.min(8, scale * density * 1.35f)); }
    void release() { hull = cloth = null; }

    /** The boat at rest, for its reflection. */
    Bitmap picture() {
        grain = 3;
        Bitmap b = paint(true);
        Canvas c = new Canvas(b);
        c.scale(b.getWidth() / (float) WIDE, b.getHeight() / (float) TALL);
        c.translate(58, 103);
        rig(c);
        pennant(c, .2f, 1.3f);
        return b;
    }

    private Bitmap paint(boolean sails) {
        Bitmap b = Bitmap.createBitmap(Math.round(WIDE * grain), Math.round(TALL * grain), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(b.getWidth() / (float) WIDE, b.getHeight() / (float) TALL);
        c.translate(58, 103);
        if (sails) {
            mainsail(c);
            foresail(c);
        } else rig(c);
        b.setHasMipMap(true);
        return b;
    }

    /** Pushes the cloth where the wind takes it: full in the middle, still along mast and stay, with ripples when it is too much. */
    private void bend(float a, float t, float hoist) {
        float shake = Math.max(0, Math.abs(a) - .30f), up = .06f + .94f * hoist;
        for (int j = 0, n = 0; j <= ROWS; j++) for (int i = 0; i <= COLUMNS; i++, n++) {
            float x = -58 + WIDE * i / (float) COLUMNS, y = -103 + TALL * j / (float) ROWS, v = clamp((-16 - y) / 75), full = sin(PI * v), dark;
            if (x < -2) {
                float u = clamp((-5 - x) / 44), wave = t * 7.6f + u * 5 - v * 7;
                y += .8f * a * sin(PI * u) * (1 - v) * (1 - v);
                x -= (3.5f * a * full + 1.5f * shake * sin(wave) * (1 - .6f * v)) * u;
                dark = u * shake * (.5f + .5f * sin(wave + 1.4f)) + .35f * u * Math.max(0, -a) * full;
            } else {
                float free = clamp(1 - x / 30), wave = t * 8.6f - v * 8;
                x += (2.6f * a + 1.1f * shake * sin(wave) * free) * full;
                dark = free * shake * (.5f + .5f * sin(wave + 1.4f)) + .3f * Math.max(0, -a) * full;
            }
            mesh[n * 2] = x;
            mesh[n * 2 + 1] = y > -16 ? y : -16 + (y + 16) * up;
            tints[n] = Ui.mix(0xffffffff, shade, Math.min(.5f, dark * .55f));
        }
    }

    private void rig(Canvas c) {
        line(c, -3, -86, 56, -14, .5f, 0xb0644852);
        line(c, -3, -60, -14, -10, .36f, 0x70604358);
        line(c, -3, -60, 8, -10, .36f, 0x70604358);
        shader(spar);
        c.drawRoundRect(-4.1f, -98.5f, -1.9f, -10, 1, 1, p);
        fill(cotton);
        c.drawCircle(-3, -99.4f, 1.5f, p);
        // The boom and its sheet.
        line(c, -49.5f, -19, -3, -15.6f, 1.9f, Ui.mix(teak, navy, .45f));
        line(c, -49, -19.6f, -4, -16.3f, .6f, teak);
        line(c, -44, -18.4f, -36, -9, .5f, navy);
        line(c, -40, -18, -36, -9, .5f, navy);
        deck(c);
        hull(c);
    }

    private void mainsail(Canvas c) {
        begin(-5, -91);
        path.cubicTo(-19, -72, -39, -45, -49, -21.5f);
        path.quadTo(-28, -15.5f, -5, -18.4f);
        path.close();
        shader(main);
        c.drawPath(path, p);
        int count = c.save();
        c.clipPath(path);
        // Panels sewn together: every other one takes the light a little differently.
        for (int i = 0; i < 7; i++) {
            float top = -84 + i * 10.2f, fall = 4.6f;
            if (i % 2 == 0) {
                begin(-60, top + 2);
                path.quadTo(-26, top + fall + 3, -4, top - 1);
                path.lineTo(-4, top + 9.2f);
                path.quadTo(-26, top + fall + 13.2f, -60, top + 12.2f);
                fill(0x12a85a48);
                finish(c);
            }
            begin(-60, top + 2);
            path.quadTo(-26, top + fall + 3, -4, top - 1);
            stroke(c, .42f, seam);
        }
        // The hollow behind the mast.
        shader(belly);
        begin(-4, -92);
        path.quadTo(-15, -44, -25, -14);
        path.lineTo(-4, -14);
        finish(c);
        // Where the cloth is fullest.
        fill(0x70ffffff);
        begin(-11, -80);
        path.quadTo(-25, -56, -36, -27);
        path.quadTo(-22, -46, -11, -80);
        finish(c);
        // Creases pulled by the two lower corners.
        for (int i = 0; i < 4; i++) {
            float up = 9 + i * 6.5f, out = 20 - i * 3.2f;
            begin(-48.4f, -21.8f);
            path.quadTo(-44 + i, -24 - up * .55f, -48 + out, -23 - up);
            path.quadTo(-43 + i, -23 - up * .42f, -48.4f, -21.8f);
            fill(Ui.alpha(shade, .42f - .07f * i));
            finish(c);
            begin(-5, -18.8f);
            path.quadTo(-9, -22 - up * .4f, -7 - out * .55f, -21 - up);
            path.quadTo(-8, -21 - up * .3f, -5, -18.8f);
            fill(Ui.alpha(shade, .30f - .05f * i));
            finish(c);
        }
        // The colored foot follows the curve.
        begin(-52, -26.6f);
        path.quadTo(-28, -20.5f, -4, -24);
        path.lineTo(-4, -14);
        path.lineTo(-52, -14);
        fill(band);
        finish(c);
        begin(-52, -26.8f);
        path.quadTo(-28, -20.7f, -4, -24.2f);
        stroke(c, .5f, 0x66ffffff);
        shader(belly);
        c.drawRect(-26, -26, -4, -14, p);
        c.restoreToCount(count);
        // Battens keep the edge open.
        for (int i = 0; i < 4; i++) {
            float f = .26f + .18f * i, g = 1 - f, x = -5 * g * g * g - 3 * 19 * g * g * f - 3 * 39 * g * f * f - 49 * f * f * f;
            float y = -91 * g * g * g - 216 * g * g * f - 135 * g * f * f - 21.5f * f * f * f;
            line(c, x + .3f, y, x + 8.5f, y + 1.9f, .6f, Ui.alpha(shade, .75f));
        }
        // Two gulls embroidered under the head.
        begin(-20, -55);
        path.quadTo(-16.2f, -56, -15.4f, -53.4f);
        path.quadTo(-14, -56.4f, -10.6f, -56.4f);
        stroke(c, 1.3f, band);
        begin(-24, -48.6f);
        path.quadTo(-21.6f, -49.2f, -21, -47.6f);
        path.quadTo(-20, -49.6f, -17.8f, -49.6f);
        stroke(c, .95f, band);
    }

    private void foresail(Canvas c) {
        begin(.4f, -83.5f);
        path.cubicTo(17, -66, 33, -42, 49, -17.6f);
        path.quadTo(26, -20, 2, -14.6f);
        path.quadTo(7.4f, -47, .4f, -83.5f);
        path.close();
        shader(jib);
        c.drawPath(path, p);
        int count = c.save();
        c.clipPath(path);
        shader(sheen);
        c.drawCircle(20, -40, 30, p);
        for (int i = 0; i < 6; i++) {
            float y = -72 + i * 11;
            begin(0, y + 4);
            path.quadTo(18, y - 1, 52, y + 9);
            stroke(c, .42f, seam);
        }
        // Light through the cloth and creases at the clew.
        fill(0x58ffffff);
        begin(4, -72);
        path.quadTo(22, -44, 18, -17);
        path.lineTo(11, -16);
        path.quadTo(14, -48, 4, -72);
        finish(c);
        for (int i = 0; i < 3; i++) {
            begin(2.4f, -15);
            path.quadTo(8 + i * 2, -22 - i * 5, 20 - i * 4, -25 - i * 8);
            path.quadTo(7 + i * 2, -20 - i * 4, 2.4f, -15);
            fill(Ui.alpha(shade, .4f - .08f * i));
            finish(c);
        }
        begin(.2f, -84);
        path.cubicTo(17, -66, 33, -42, 50, -17);
        path.lineTo(42.4f, -18.4f);
        path.cubicTo(28, -42, 14, -64, .2f, -84);
        fill(band, night ? .88f : .95f);
        finish(c);
        c.restoreToCount(count);
        begin(.6f, -83);
        path.cubicTo(17, -66, 33, -42, 49, -17.6f);
        stroke(c, .5f, 0x8cffffff);
    }

    /** A swallowtail that travels: the wave runs along it and grows toward the end. */
    private void pennant(Canvas c, float a, float t) {
        int parts = 7;
        float reach = 27 + 2 * Math.abs(a), pace = 5.4f + 2.2f * Math.abs(a);
        for (int i = 0; i < parts; i++) {
            float f = i / (float) parts, g = (i + 1f) / parts;
            float x = -3.6f - reach * f, end = -3.6f - reach * g, y = -95.2f + flap(f, t, pace), low = -95.2f + flap(g, t, pace);
            float half = 3.5f - 1.1f * f, tip = 3.5f - 1.1f * g, slope = clamp(.5f + (low - y) * .34f);
            begin(x + .15f, y - half);
            path.lineTo(end, low - tip);
            if (i == parts - 1) path.lineTo(end + 5, (y + low) / 2);
            path.lineTo(end, low + tip);
            path.lineTo(x + .15f, y + half);
            fill(Ui.mix(band, bandDark, slope));
            finish(c);
        }
    }
    private static float flap(float f, float t, float pace) { return (.5f + 3.1f * f) * f * sin(f * 6.4f - t * pace) + 1.4f * f; }

    private void deck(Canvas c) {
        // Trunk cabin with its ports.
        shader(cabin);
        begin(-26, -9.4f);
        path.lineTo(-20.5f, -15.4f);
        path.quadTo(-4, -17, 11, -15.6f);
        path.lineTo(23, -10);
        path.lineTo(23, -8);
        path.lineTo(-26, -8);
        finish(c);
        begin(-21.6f, -15.4f);
        path.quadTo(-4, -17.4f, 12, -15.8f);
        stroke(c, 1.2f, teak);
        for (int i = 0; i < 3; i++) {
            float x = -17 + 9.6f * i;
            fill(navy);
            c.drawRoundRect(x, -13.9f, x + 7, -10.7f, 1.2f, 1.2f, p);
            fill(night ? port : tone(0xff8fc0dd));
            c.drawRoundRect(x + .5f, -13.4f, x + 6.5f, -11.2f, .9f, .9f, p);
            fill(0x88ffffff);
            begin(x + 1.2f, -11.2f); path.lineTo(x + 2.6f, -13.4f); path.lineTo(x + 3.8f, -13.4f); path.lineTo(x + 2.4f, -11.2f); finish(c);
        }
        // Pulpit and stern rail.
        for (int i = 0; i < 4; i++) line(c, 26 + i * 9, -10 - i * .9f, 26 + i * 9, -13.6f - i * 1.1f, .5f, navy);
        begin(26, -13.6f); path.quadTo(42, -14.6f, 55, -18); path.lineTo(56.4f, -14);
        stroke(c, .5f, navy);
        begin(-51, -11.6f); path.lineTo(-51.4f, -16); path.lineTo(-38, -14.4f);
        stroke(c, .55f, navy);
        sailor(c);
    }
    /** At the tiller, under the boom. */
    private void sailor(Canvas c) {
        c.save();
        c.translate(-4.4f, 2.7f);
        fill(tone(night ? 0xff7f86b8 : 0xff3c79a8));
        begin(-36, -9.4f); path.quadTo(-36.8f, -16, -33.4f, -16.8f); path.quadTo(-29.8f, -16.4f, -29.4f, -9.4f); finish(c);
        line(c, -33.4f, -15, -41, -12.6f, 1.3f, tone(night ? 0xff6f76aa : 0xff2f648f));
        fill(tone(0xfff3b48c));
        c.drawCircle(-32.8f, -19, 1.9f, p);
        fill(cotton);
        c.drawRoundRect(-34.9f, -21.4f, -30.8f, -19.4f, 1.2f, 1.2f, p);
        c.drawRect(-32, -20.1f, -29.6f, -19.4f, p);
        line(c, -44.6f, -11.4f, -40, -12.8f, .8f, teak);
        c.restore();
    }

    private void hull(Canvas c) {
        begin(-55, -12.6f);
        path.quadTo(-8, -6.6f, 58, -15);
        path.quadTo(53, -5, 43, .4f);
        path.quadTo(0, 2.6f, -41, .6f);
        path.quadTo(-50, -2.6f, -55, -12.6f);
        path.close();
        shader(topside);
        c.drawPath(path, p);
        int count = c.save();
        c.clipPath(path);
        shader(bow);
        c.drawRect(-56, -16, 59, 3, p);
        // Planks, a long shine under the rail, light thrown up by the water.
        for (int i = 0; i < 2; i++) {
            begin(-55, -8.4f + i * 2.6f);
            path.quadTo(-6, -3.4f + i * 2.2f, 58, -10 + i * 3);
            stroke(c, .34f, 0x38101c44);
        }
        fill(0x66ffffff);
        begin(-46, -8.8f);
        path.quadTo(0, -4.2f, 52, -11);
        path.quadTo(2, -5.4f, -46, -8.8f);
        finish(c);
        fill(night ? 0x30b9c8ff : 0x4cbfeaff);
        for (int i = 0; i < 6; i++) dash(c, -40 + i * 14.4f, -3.2f + (i % 2) * .7f - Math.abs(i - 2.4f) * .16f, 9, .75f);
        // Waterline.
        begin(-55, -2.1f);
        path.quadTo(0, -.6f, 58, -2.5f);
        path.lineTo(58, 4); path.lineTo(-55, 4);
        fill(Ui.mix(band, bandDark, .25f));
        finish(c);
        begin(-55, -2.2f); path.quadTo(0, -.7f, 58, -2.6f);
        stroke(c, .5f, cotton);
        c.restoreToCount(count);
        fill(night ? port : tone(0xffffe2a2));
        for (int i = 0; i < 4; i++) c.drawCircle(12 + i * 7.6f, -4.9f - i * .34f, 1.25f, p);
        fill(night ? 0xfffff3cc : tone(0xff6f9fc4));
        for (int i = 0; i < 4; i++) c.drawCircle(12.2f + i * 7.6f, -5 - i * .34f, .72f, p);
        begin(-55, -12.6f);
        path.quadTo(-8, -6.6f, 58, -15);
        stroke(c, 1.9f, band);
        begin(-55, -13.2f);
        path.quadTo(-8, -7.3f, 58, -15.6f);
        stroke(c, .95f, cotton);
    }
}
