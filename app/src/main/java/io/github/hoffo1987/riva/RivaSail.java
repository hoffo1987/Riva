package io.github.hoffo1987.riva;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;

/** The boat of Riva: cover, progress line and fleet. The origin is at the waterline, one unit of scale gives 116 by 105. */
final class RivaSail extends BayInk {
    static final int WIDE = 116, TALL = 105;
    private final Shader main, jib, topside, bow, cabin, spar;
    private final int navy, steel, band, bandDark, shade, cotton, seam, teak, port, light;
    private final float amount;
    private final boolean night;
    /** 1 when the sun has just gone and the water behind the boat shines, 0 in the dark and by day. */
    private final float dusk;
    private static final int COLUMNS = 16, ROWS = 12;
    /** One column of the mesh lies empty between the sails, so that each can move without pulling the other. */
    private static final float APART = WIDE / (float) COLUMNS;
    private final float[] mesh = new float[(COLUMNS + 1) * (ROWS + 1) * 2];
    private final int[] tints = new int[mesh.length];
    private final RectF place = new RectF();
    private final float density;
    /** Everything but the sails, the sails, and the pixels both have for each unit. */
    private Bitmap hull, cloth;
    private float grain;

    RivaSail(Ui u) { this(u, u.dark, night(u.dark) ? 0xffffa165 : 0xfffa7945, 0xffffffff, 0, 0); }
    private static boolean night(boolean dark) { return dark; }

    /** band is the color sewn along the sails, light and amount are the hour that falls on everything. */
    RivaSail(Ui u, boolean night, int band, int light, float amount, float dusk) {
        density = u.density;
        this.night = night;
        this.light = light;
        this.amount = amount;
        this.dusk = dusk;
        this.band = tone(band);
        bandDark = Ui.mix(this.band, night ? 0xff5a2a5e : 0xffa8304a, .5f);
        navy = night ? 0xff101936 : 0xff152953;
        steel = tone(night ? 0xff8e98cf : 0xff3a4d7a);
        // Shade on white cloth is the color of the sky, light is the color of the sun.
        shade = tone(night ? 0xff8c88c0 : 0xffb9b4da);
        cotton = tone(night ? 0xffffeed8 : 0xfffffbee);
        seam = Ui.alpha(night ? 0xff40406f : 0xff6f6a9e, .30f);
        teak = tone(night ? 0xffb9775c : 0xffe09a62);
        port = night ? 0xffffcf72 : tone(0xffffedc5);
        int bright = tone(night ? 0xfff1ecfb : 0xffffffff), warm = tone(night ? 0xfff6e6d6 : 0xfffff6e0), low = tone(night ? 0xffd9cfe6 : 0xffffe6bd);
        main = new LinearGradient(-3, -50, -40, -36, new int[]{Ui.mix(bright, shade, .34f), Ui.mix(bright, shade, .12f), bright, warm, low}, new float[]{0, .30f, .58f, .84f, 1}, CLAMP);
        jib = new LinearGradient(3, -36, 37, -50, new int[]{Ui.mix(bright, shade, .30f), bright, bright, warm, low}, new float[]{0, .30f, .60f, .86f, 1}, CLAMP);
        topside = new LinearGradient(0, -14, 0, 1, night ? new int[]{0xff3b4b86, 0xff24316a, 0xff151e47, 0xff1d2a5c} : new int[]{0xff3f68a8, 0xff254683, 0xff15295a, 0xff1f3d74},
                new float[]{0, .32f, .74f, 1}, CLAMP);
        // The stern turns away from the sun, the bow turns to it.
        int lee = Ui.alpha(night ? 0xff0b1130 : 0xff0f1c44, .72f), sunny = tone(night ? 0xff8b9ff0 : 0xff7fb0ea);
        bow = new LinearGradient(-54, 0, 57, 0, new int[]{lee, lee & 0xffffff, sunny & 0xffffff, Ui.alpha(sunny, .50f)}, new float[]{0, .4f, .58f, 1}, CLAMP);
        cabin = new LinearGradient(0, -16, 0, -9, cotton, Ui.mix(cotton, shade, .55f), CLAMP);
        spar = new LinearGradient(-4.2f, 0, -1.9f, 0, new int[]{Ui.mix(teak, 0xff3c2450, .6f), teak, tone(0xffffe2b4)}, null, CLAMP);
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
        backstay(c);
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
        hull = paint(false, 0);
        cloth = paint(true, APART);
    }
    private float grain(float scale) { return Math.max(1.5f, Math.min(8, scale * density * 1.35f)); }
    /** A small boat keeps to its shapes: seams, battens and reef points would only be dirt on the cloth. */
    private boolean fine() { return grain > 2.2f; }
    void release() { hull = cloth = null; }

    /** The boat at rest, for its reflection. */
    Bitmap picture() {
        grain = 3;
        Bitmap b = paint(true, 0);
        Canvas c = new Canvas(b);
        c.scale(b.getWidth() / (float) WIDE, b.getHeight() / (float) TALL);
        c.translate(58, 103);
        rig(c);
        pennant(c, .2f, 1.3f);
        return b;
    }

    private Bitmap paint(boolean sails, float apart) {
        Bitmap b = Bitmap.createBitmap(Math.round(WIDE * grain), Math.round(TALL * grain), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(b.getWidth() / (float) WIDE, b.getHeight() / (float) TALL);
        c.translate(58, 103);
        if (sails) {
            mainsail(c);
            c.translate(apart, 0);
            foresail(c);
        } else rig(c);
        b.setHasMipMap(true);
        return b;
    }

    /** Where the forestay is at a height: the front sail hangs from it. */
    private static float stay(float y) { return (y + 90) / 1.3f - 2.6f; }

    /** Pushes the cloth where the wind takes it: full in the middle, still along mast and stay, with ripples when it is too much. */
    private void bend(float a, float t, float hoist) {
        float shake = Math.max(0, Math.abs(a) - .30f), up = .06f + .94f * hoist;
        for (int j = 0, n = 0; j <= ROWS; j++) for (int i = 0; i <= COLUMNS; i++, n++) {
            float x = -58 + APART * i, y = -103 + TALL * j / (float) ROWS, v = clamp((-20 - y) / 73), full = sin(PI * v), low, dark;
            if (x < 1) {
                float u = clamp((-5 - x) / 38), wave = t * 7.6f + u * 5 - v * 7;
                y += .8f * a * sin(PI * u) * (1 - v) * (1 - v);
                low = y > -21 ? y : -21 + (y + 21) * up;
                x -= (3.2f * a * full + 1.5f * shake * sin(wave) * (1 - .6f * v)) * u;
                dark = u * shake * (.5f + .5f * sin(wave + 1.4f)) + .35f * u * Math.max(0, -a) * full;
            } else {
                // Free at the leech, held by its hanks along the stay, and that is where it slides down.
                x -= APART;
                float free = clamp((stay(y) - x - 6) / 22), wave = t * 8.6f - v * 8;
                low = y > -19 ? y : -19 + (y + 19) * up;
                x += (2.6f * a + 1.1f * shake * sin(wave)) * full * free + stay(low) - stay(y);
                dark = free * shake * (.5f + .5f * sin(wave + 1.4f)) + .3f * Math.max(0, -a) * full * free;
            }
            mesh[n * 2] = x;
            mesh[n * 2 + 1] = low;
            tints[n] = Ui.mix(0xffffffff, shade, Math.min(.5f, dark * .55f));
        }
    }

    private void backstay(Canvas c) { line(c, -55, -12.6f, -3, -99, .42f, Ui.alpha(steel, .8f)); }

    private void rig(Canvas c) {
        int wire = Ui.alpha(steel, .8f);
        line(c, -2.6f, -90, 55, -15.1f, .5f, wire);
        // Two shrouds, held off the mast by the spreaders.
        line(c, -3, -59, -9.6f, -10, .34f, wire);
        line(c, -3, -59, 3.4f, -10, .34f, wire);
        begin(-3, -92); path.lineTo(-7.2f, -57.6f); path.lineTo(-7.8f, -10);
        stroke(c, .34f, wire);
        shader(spar);
        polygon(c, -3.8f, -99.4f, -2.2f, -99.4f, -1.8f, -10, -4.2f, -10);
        line(c, -7.4f, -57.7f, 1, -59.2f, .8f, teak);
        fill(cotton);
        c.drawCircle(-3, -99.8f, 1.3f, p);
        // The boom, and the sheet that holds it.
        line(c, -44, -22, -4, -20, 1.9f, Ui.mix(teak, navy, .42f));
        line(c, -44, -22.5f, -4.4f, -20.5f, .7f, teak);
        begin(-41, -21.4f); path.lineTo(-43.4f, -12); path.lineTo(-42.2f, -21.4f);
        stroke(c, .4f, steel);
        deck(c);
        hull(c);
    }

    private void mainsail(Canvas c) {
        begin(-3, -93.4f);
        path.lineTo(-5.4f, -93);
        path.cubicTo(-17.6f, -72, -31, -48.5f, -42.6f, -23.7f);
        path.quadTo(-24, -19.6f, -3, -21.2f);
        path.close();
        shader(main);
        c.drawPath(path, p);
        int count = c.save();
        c.clipPath(path);
        // Panels sewn together, square to the free edge.
        for (int i = 0; fine() && i < 7; i++) {
            float y = -84 + i * 10.2f;
            begin(-60, y - 8);
            path.quadTo(-24, y + 6, -2, y + 6);
            stroke(c, .36f, seam);
        }
        // The hollow behind the mast, and the curl of the leech.
        fill(shade, .34f);
        begin(-2, -94);
        path.cubicTo(-10, -72, -19, -46, -13, -19);
        path.lineTo(-2, -19);
        finish(c);
        fill(shade, .30f);
        begin(-2, -80);
        path.cubicTo(-7, -62, -10.6f, -42, -7, -19);
        path.lineTo(-2, -19);
        finish(c);
        // Creases pulled by the clew.
        for (int i = 0; i < 3; i++) {
            float up = 10 + i * 8, out = 19 - i * 5;
            begin(-42.8f, -23.6f);
            path.quadTo(-39, -26 - up * .5f, -42 + out, -24 - up);
            path.quadTo(-37.6f, -25 - up * .36f, -42.8f, -23.6f);
            fill(shade, .34f - .07f * i);
            finish(c);
        }
        // The colored foot follows the curve.
        begin(-60, -30.6f);
        path.quadTo(-24, -24.6f, -2, -26.6f);
        path.lineTo(-2, -14); path.lineTo(-60, -14);
        fill(band);
        finish(c);
        fill(bandDark, .45f);
        begin(-9.4f, -26.1f); path.quadTo(-8.6f, -23, -10, -19); path.lineTo(-2, -19); path.lineTo(-2, -26.5f);
        finish(c);
        // A row of reef points, for a day of strong wind.
        for (int i = 0; fine() && i < 6; i++) {
            float x = -9.6f - 4.6f * i, y = -34.6f + .24f * i;
            line(c, x, y, x - .3f, y + 2.2f, .5f, Ui.mix(shade, navy, .16f));
        }
        c.restoreToCount(count);
        // Battens keep the edge open.
        for (int i = 0; fine() && i < 4; i++) {
            float f = .20f + .20f * i, g = 1 - f, x = -5.4f * g * g * g - 3 * 17.6f * g * g * f - 3 * 31 * g * f * f - 42.6f * f * f * f;
            float y = -93 * g * g * g - 216 * g * g * f - 145.5f * g * f * f - 23.7f * f * f * f;
            line(c, x + .4f, y, x + 5 + 1.5f * i, y + 1.4f + .4f * i, .8f, Ui.mix(shade, cotton, .25f));
        }
        // Two gulls embroidered on the cloth.
        begin(-20.4f, -55);
        path.quadTo(-16.8f, -56.6f, -15.6f, -53.4f);
        path.quadTo(-14, -57, -10.2f, -56.4f);
        stroke(c, 1.25f, band);
        begin(-23.2f, -48);
        path.quadTo(-21, -49, -20.2f, -47);
        path.quadTo(-19.1f, -49.2f, -16.8f, -48.8f);
        stroke(c, .9f, band);
    }

    private void foresail(Canvas c) {
        begin(4, -81.4f);
        path.lineTo(48.4f, -23.7f);
        path.quadTo(25, -20.6f, .8f, -18.3f);
        path.quadTo(11.4f, -48, 4, -81.4f);
        path.close();
        shader(jib);
        c.drawPath(path, p);
        int count = c.save();
        c.clipPath(path);
        for (int i = 0; fine() && i < 6; i++) {
            float y = -69 + i * 10;
            begin(0, y);
            path.quadTo(18, y + 5, 56, y + 6);
            stroke(c, .36f, seam);
        }
        // Light through the cloth behind, shade where it curls away.
        fill(shade, .32f);
        begin(2, -84);
        path.cubicTo(14, -62, 20, -42, 14.6f, -16);
        path.lineTo(-2, -14); path.lineTo(-2, -84);
        finish(c);
        for (int i = 0; i < 3; i++) {
            begin(.8f, -18.5f);
            path.quadTo(6.4f + i * 2, -26 - i * 5, 18 - i * 3, -28 - i * 9);
            path.quadTo(5 + i * 2, -23 - i * 4, .8f, -18.5f);
            fill(shade, .40f - .08f * i);
            finish(c);
        }
        // The colored edge along the stay.
        begin(3, -84);
        path.lineTo(49, -23); path.lineTo(42.4f, -21); path.quadTo(24, -51, 3, -84);
        fill(band, night ? .88f : .95f);
        finish(c);
        c.restoreToCount(count);
        // Hanks on the stay.
        fill(steel);
        for (int i = 0; i < 6; i++) c.drawCircle(8 + 7.4f * i, -76.2f + 9.62f * i, .5f, p);
    }

    /** A swallowtail that travels: the wave runs along it and grows toward the end. */
    private void pennant(Canvas c, float a, float t) {
        float reach = 28 + 2 * Math.abs(a), pace = 5.4f + 2.2f * Math.abs(a);
        path.rewind();
        ribbon(0, FOLDS, reach, t, pace);
        fill(band);
        c.drawPath(path, p);
        // Where it turns away from the light, from one fold to the next.
        path.rewind();
        for (int i = 0, from = -1; i <= FOLDS; i++) {
            boolean away = i < FOLDS && flap((i + 1f) / FOLDS, t, pace) > flap(i / (float) FOLDS, t, pace) + .06f;
            if (away && from < 0) from = i;
            if (!away && from >= 0) {
                ribbon(from, i, reach, t, pace);
                from = -1;
            }
        }
        fill(bandDark, .62f);
        c.drawPath(path, p);
    }
    private static final int FOLDS = 14;
    private static float flap(float f, float t, float pace) { return (.5f + 3.1f * f) * f * sin(f * 6.4f - t * pace) + 1.4f * f; }
    private void ribbon(int from, int to, float reach, float t, float pace) {
        for (int i = from; i <= to; i++) edge(i, -1, i == from, reach, t, pace);
        if (to == FOLDS) path.lineTo(-3.4f - reach * .84f, -95 + flap(.84f, t, pace));
        // A fold hangs a little askew.
        for (int i = to; i >= from; i--) edge(i == 0 || i == FOLDS ? i : i + 1, 1, false, reach, t, pace);
        path.close();
    }
    private void edge(int i, int side, boolean first, float reach, float t, float pace) {
        float f = i / (float) FOLDS, x = -3.4f - reach * f, y = -95 + flap(f, t, pace) + side * (3.3f - 1.1f * f);
        if (first) path.moveTo(x, y); else path.lineTo(x, y);
    }

    private void deck(Canvas c) {
        // Rails and lifelines.
        for (int i = 0; i < 5; i++) {
            float x = -29 + 15.6f * i;
            line(c, x, -10, x, -14 - .024f * (x + 12) * (x + 12) / 12, .36f, steel);
        }
        begin(-51.6f, -11.6f); path.lineTo(-52.4f, -17); path.lineTo(-44, -16);
        path.quadTo(-6, -11.6f, 41, -19.4f); path.lineTo(54.6f, -21); path.lineTo(56, -15.4f);
        stroke(c, .42f, steel);
        line(c, 43, -13, 43.4f, -19.7f, .42f, steel);
        line(c, -44, -11, -44, -16, .42f, steel);
        // Coaming of the cockpit.
        fill(Ui.mix(teak, navy, .30f));
        polygon(c, -46, -10, -45, -13, -24, -12.4f, -24, -8);
        // Trunk cabin with its ports.
        shader(cabin);
        begin(-24, -8);
        path.lineTo(-23.4f, -15.4f);
        path.quadTo(-4, -17, 13, -15.4f);
        path.quadTo(18.6f, -14.6f, 24, -9.6f);
        path.lineTo(24, -7);
        finish(c);
        begin(-24.4f, -15.5f);
        path.quadTo(-4, -17.3f, 14, -15.5f);
        stroke(c, 1.1f, teak);
        line(c, -12, -17.5f, 7, -17.3f, .5f, Ui.mix(teak, navy, .5f));
        // The sheet of the front sail: down to a block, then along the edge of the roof to its winch.
        begin(.8f, -18.3f); path.lineTo(-5.4f, -16.9f); path.quadTo(-13, -16.7f, -20.6f, -16);
        stroke(c, .32f, Ui.mix(cotton, shade, .45f));
        fill(steel);
        c.drawCircle(-5.4f, -16.8f, .6f, p);
        c.drawRoundRect(-21.4f, -16.8f, -19.8f, -15.8f, .3f, .3f, p);
        c.drawRoundRect(-21.2f, -17.6f, -20, -16.6f, .5f, .5f, p);
        for (int i = 0; i < 3; i++) {
            float x = -19.4f + 10.4f * i - .4f * i * i, end = x + 7.4f - 1.1f * i;
            fill(navy);
            c.drawRoundRect(x, -13.8f, end, -10.6f, 1.6f, 1.6f, p);
            fill(night ? port : tone(0xff8fc0dd));
            c.drawRoundRect(x + .5f, -13.3f, end - .5f, -11.1f, 1.1f, 1.1f, p);
        }
        sailor(c);
        dog(c);
    }
    /** At the tiller, under the boom. */
    private void sailor(Canvas c) {
        int shirt = tone(night ? 0xff7f86b8 : 0xff3c79a8), skin = tone(0xffeeab84);
        line(c, -50, -12.8f, -39.6f, -15, .8f, teak);
        fill(shirt);
        begin(-36, -11); path.quadTo(-36.4f, -16, -33.8f, -16.9f); path.quadTo(-31, -17.2f, -30.4f, -14.6f); path.lineTo(-30, -11);
        finish(c);
        begin(-34.2f, -15.6f); path.quadTo(-35.6f, -13.6f, -39, -14.8f);
        stroke(c, 1.3f, Ui.mix(shirt, navy, .28f));
        fill(skin);
        c.drawCircle(-39.3f, -14.9f, .75f, p);
        c.drawRoundRect(-33.6f, -18, -31.8f, -16, .8f, .8f, p);
        c.drawCircle(-32.4f, -18.7f, 1.75f, p);
        fill(cotton);
        begin(-34.4f, -18.9f); path.quadTo(-34.4f, -21.3f, -32.2f, -21.2f); path.quadTo(-30.6f, -21, -30.4f, -19.6f); path.lineTo(-28.8f, -19.2f); path.lineTo(-28.8f, -18.9f);
        finish(c);
    }
    /** On the foredeck, with its nose in the wind. */
    private void dog(Canvas c) {
        // At dusk the water shines and the dog is dark against it, with the last light on its face.
        int coat = Ui.mix(tone(night ? 0xffa88a86 : 0xffb0714e), 0xff4f3143, dusk);
        c.save();
        c.translate(33.5f, -12);
        begin(-3.2f, -.7f); path.quadTo(-6.2f, -1, -5.8f, -3.4f);
        stroke(c, .75f, coat);
        fill(coat);
        begin(-3.8f, 0); path.quadTo(-3.8f, -3, -1.4f, -4.4f); path.lineTo(.4f, -6.8f); path.quadTo(1.6f, -8.2f, 3, -7.2f);
        path.lineTo(5, -6.3f); path.quadTo(5.2f, -5.4f, 4.2f, -5.3f); path.lineTo(2.4f, -5); path.quadTo(2.6f, -3, 2.2f, 0);
        finish(c);
        fill(cotton);
        begin(1.4f, -4.4f); path.quadTo(2.8f, -4, 2.3f, -.2f); path.lineTo(1.4f, -.2f); path.quadTo(1.8f, -2.4f, 1.4f, -4.4f);
        finish(c);
        fill(Ui.mix(coat, navy, .55f));
        begin(.6f, -7); path.quadTo(-1.6f, -6.8f, -2.2f, -5); path.quadTo(-.4f, -4.6f, 1.2f, -5.8f);
        finish(c);
        if (dusk > 0) {
            begin(.7f, -7); path.quadTo(1.7f, -8, 3, -7); path.lineTo(4.8f, -6.2f);
            stroke(c, .5f, Ui.alpha(tone(0xffffc9a0), dusk));
        }
        c.restore();
    }

    private void hull(Canvas c) {
        begin(-54.6f, -12.8f);
        path.quadTo(-8, -6.6f, 57, -15.2f);
        path.quadTo(53.4f, -4.6f, 43, 1.4f);
        path.quadTo(0, 2.6f, -40, 1.4f);
        path.quadTo(-49.6f, -2.4f, -54.6f, -12.8f);
        path.close();
        shader(topside);
        c.drawPath(path, p);
        int count = c.save();
        c.clipPath(path);
        shader(bow);
        c.drawRect(-56, -16, 58, 3, p);
        // Planks that close up toward stem and stern, and a long shine under the rail.
        for (int i = 0; i < 3; i++) {
            begin(-54, -9.2f + i * 1.7f);
            path.quadTo(-6, -3.6f + i * 1.7f, 56, -11.2f + i * 2.4f);
            stroke(c, .3f, 0x3c101c44);
        }
        fill(0x5cffffff);
        begin(-47, -9.6f);
        path.quadTo(0, -4.6f, 53, -11.8f);
        path.quadTo(2, -5.7f, -47, -9.6f);
        finish(c);
        // Light thrown up by the water.
        fill(night ? 0x2cb9c8ff : 0x44bfeaff);
        for (int i = 0; i < 5; i++) {
            float x = -37 + 15 * i + 5 * seed(i + 2), len = 7 + 7 * seed(i + 12), y = -3.7f + .9f * seed(i + 22);
            begin(x, y); path.quadTo(x + len * .4f, y - .9f, x + len, y - .1f); path.quadTo(x + len * .5f, y + .1f, x, y);
            finish(c);
        }
        // Waterline.
        begin(-55, -1.7f);
        path.quadTo(0, -.5f, 58, -2.4f);
        path.lineTo(58, 4); path.lineTo(-55, 4);
        fill(Ui.mix(band, bandDark, .25f));
        finish(c);
        begin(-55, -1.8f); path.quadTo(0, -.6f, 58, -2.5f);
        stroke(c, .55f, cotton);
        // The sun grazes the stem.
        begin(57.2f, -15.2f); path.quadTo(53.6f, -4.6f, 43, 1.4f);
        stroke(c, .9f, Ui.alpha(tone(night ? 0xffc3ccff : 0xffffe9c4), night ? .55f : .8f));
        c.restoreToCount(count);
        for (int i = 0; i < 3; i++) {
            float x = 13.4f + i * 8.8f, y = -5.4f - i * .55f;
            fill(teak);
            c.drawCircle(x, y, 1.45f, p);
            fill(night ? 0xfffff0bc : navy);
            c.drawCircle(x, y, .95f, p);
            if (!night) line(c, x - .4f, y - .35f, x + .1f, y - .5f, .35f, tone(0xffa9d2ea));
        }
        begin(-54.6f, -12.8f);
        path.quadTo(-8, -6.6f, 57, -15.2f);
        stroke(c, 1.9f, band);
        begin(-54.8f, -13.4f);
        path.quadTo(-8, -7.3f, 57, -15.8f);
        stroke(c, .95f, cotton);
    }
}
