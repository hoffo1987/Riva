package io.github.hoffo1987.riva;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;

/** Everything in the bay that stands still: sky, clouds, hills, village and lighthouse. In dp, painted once per size and light. */
final class BayCoast extends BayInk {
    /** Windows that somebody switches on and off, in units of the village. */
    static final int LAMPS = 14;

    final float w, h, inset, title, line, size, scale, sx, sy, radius, tower, lamp;
    /** x, y and phase of every living window, filled while the village is painted. */
    final float[] lamps = new float[LAMPS * 3];
    private final BayLight sun;
    private final boolean night;
    private final int ridge, rock, fore, green, leaf;
    private int lit;

    BayCoast(Ui ui, BayLight sun, float w, float h, float inset, float title) {
        this.sun = sun;
        this.w = w;
        this.h = h;
        this.inset = inset;
        this.title = title;
        night = sun.night;
        float usable = Math.max(50, h - inset - 128);
        size = Math.min(1.38f, Math.min(w / 305, usable / 151));
        scale = Math.min(1.28f, Math.min(usable / 161, w / 365));
        // Larger letters push the water down, as long as the boats keep theirs.
        line = Math.max(inset + 54 + usable * .65f, Math.min(title + 92 * scale, h - 118));
        sx = w * sun.x;
        radius = Math.min(w * .101f, usable * .174f) * sun.radius;
        // Never behind the title, whatever its size.
        sy = Math.max(inset + 54 + usable * sun.y - (night ? 0 : usable * .04f), Math.min(title + 5 + radius, line - 1.6f * radius));
        tower = w - 43 * scale;
        lamp = line - 52 * scale;
        int accent = accent(ui);
        ridge = Ui.mix(Ui.mix(sun.haze, sun.deep, night ? .42f : .30f), accent, .13f);
        rock = Ui.mix(tone(0xff5b6494), accent, .10f);
        fore = night ? Ui.mix(0xff131c44, 0xff0a1130, sun.depth) : Ui.mix(0xff173a5e, sun.veil, sun.cover * .55f);
        green = tone(0xff2f6f6c);
        leaf = tone(0xff5da083);
    }

    static int accent(Ui ui) {
        return ui.palette == Ui.DYNAMIC ? ui.a.getColor(android.R.color.system_accent1_600) : Ui.DAY[ui.palette];
    }
    private int tone(int color) { return Ui.mix(color, sun.veil, sun.cover); }

    // Sky

    void sky(Canvas c, float bleed) {
        // These grounds are wide and quiet: without dithering their steps would show.
        p.setDither(true);
        shader(new LinearGradient(0, 0, 0, line, sun.sky, new float[]{0, .36f, .62f, .86f, 1}, CLAMP));
        c.drawRect(-bleed, -bleed, w + bleed, line + bleed, p);
        if (sun.stars > 0) stars(c);
        // The sun lights the air: a band along the horizon, a wide warm field, a heart around the disc. Nothing has an edge.
        air(c, sx, line, w * .95f, 74 * scale, Ui.mix(sun.sky[4], sun.glow, .5f), sun.belt, 2.6f, false);
        air(c, sx, sy, radius * 7 * sun.wide, radius * 7, sun.glow, sun.around, 7 / sun.reach, false);
        air(c, sx, sy, radius * 3.4f * sun.wide, radius * 3.4f, sun.y < .5f && !night ? sun.sun : sun.rim, sun.near, 4.8f, true);
        if (night) moon(c);
        else {
            air(c, sx, sy, radius * 1.9f, radius * 1.9f, sun.sun, .62f, 3.4f, true);
            shader(new LinearGradient(sx, sy - radius, sx, sy + radius, new int[]{0xffffffff, sun.sun, sun.rim}, new float[]{0, .35f, 1}, CLAMP));
            c.drawCircle(sx, sy, radius, p);
        }
        p.setDither(false);
    }
    /** Light in the air, gone without a border at rx and ry. fall is how fast it goes, round makes it full near the middle. */
    private void air(Canvas c, float x, float y, float rx, float ry, int color, float alpha, float fall, boolean round) {
        int[] tints = new int[17];
        float[] at = new float[17];
        float end = (float) Math.exp(-fall);
        for (int i = 0; i < 17; i++) {
            float f = at[i] = i / 16f, v = ((float) Math.exp(-fall * (round ? f * f : f)) - end) / (1 - end);
            tints[i] = Ui.alpha(color, alpha * v);
        }
        c.save();
        c.translate(x, y);
        c.scale(rx, ry);
        shader(new RadialGradient(0, 0, 1, tints, at, CLAMP));
        c.drawCircle(0, 0, 1, p);
        c.restore();
    }
    private void glow(Canvas c, float x, float y, float r, int color, float alpha) {
        shader(new RadialGradient(x, y, r, new int[]{Ui.alpha(color, alpha), Ui.alpha(color, alpha * .42f), Ui.alpha(color, alpha * .12f), color & 0xffffff},
                new float[]{0, .3f, .64f, 1}, CLAMP));
        c.drawCircle(x, y, r, p);
    }

    private void stars(Canvas c) {
        float top = inset * .3f, room = line - top - 30;
        // The Milky Way leans over the village.
        for (int i = 0; i < 26; i++) {
            float f = i / 25f, x = w * (-.08f + .74f * f), y = top + room * (.78f - .82f * f) + 9 * sin(i * 2.4f);
            glow(c, x, y, 34 + 26 * seed(i + 40), i % 3 == 0 ? 0xffd9b8ff : 0xff9fb6ff, .055f * sun.stars);
        }
        for (int i = 0; i < 190; i++) {
            float x = w * seed(i * 3 + 1), y = top + room * seed(i * 3 + 2) * (.35f + .65f * seed(i * 7));
            if (i > 96) {
                // Dust, only along the band.
                float f = seed(i * 5);
                x = w * (-.08f + .74f * f) + 24 * (seed(i) - .5f);
                y = top + room * (.78f - .82f * f) + 46 * (seed(i * 11) - .5f);
            }
            if ((x - sx) * (x - sx) + (y - sy) * (y - sy) < 2.4f * radius * radius) continue;
            float m = seed(i * 13);
            fill(i % 5 == 0 ? 0xffffe2b8 : i % 7 == 0 ? 0xffb9ccff : 0xfff2f4ff, (.28f + .66f * m) * sun.stars * (.5f + .5f * clamp((line - 26 - y) / 60)) * (text(x, y) ? .4f : 1));
            c.drawCircle(x, y, i > 96 ? .34f + .2f * m : .42f + .72f * m * m, p);
        }
    }

    /** Behind title and subtitle, where nothing may shine. */
    boolean text(float x, float y) { return x < 330 && y > title - 74 && y < title + 2; }

    /** Tonight's moon as it is seen from the Riviera: it grows from the right and fades to the left. */
    private void moon(Canvas c) {
        c.save();
        c.translate(sx, sy);
        c.rotate(-18);
        float r = radius, phase = sun.moon, bulge = (float) Math.cos(phase * 2 * PI);
        // The rest of the disc is only a breath lighter than the sky.
        fill(0xffd6dcff, .07f);
        c.drawCircle(0, 0, r, p);
        if (phase > .5f) c.scale(-1, 1);
        Path face = new Path();
        face.moveTo(0, -r);
        face.arcTo(-r, -r, r, r, -90, 180, false);
        // The edge of the shadow is half an ellipse.
        float k = r * bulge, q = .5523f;
        face.cubicTo(k * q, r, k, r * q, k, 0);
        face.cubicTo(k, -r * q, k * q, -r, 0, -r);
        face.close();
        shader(new LinearGradient(-r * .4f, -r, r * .5f, r, sun.sun, Ui.mix(sun.rim, 0xffffdf9e, .55f), CLAMP));
        c.drawPath(face, p);
        c.save();
        c.clipPath(face);
        float side = phase > .5f ? -1 : 1;
        // The seas are one stain, so where two meet it does not get darker.
        Path seas = new Path();
        for (float[] sea : new float[][]{{.24f, -.48f, .24f}, {.46f, -.24f, .20f}, {.26f, -.14f, .20f}, {.58f, .10f, .13f}, {.66f, -.36f, .09f}, {-.34f, -.34f, .25f}, {-.54f, -.06f, .20f}, {-.36f, .16f, .15f}, {-.16f, .50f, .10f}})
            seas.addCircle(sea[0] * r * side, sea[1] * r, sea[2] * r, Path.Direction.CW);
        fill(0xffa79bc0, .24f);
        c.drawPath(seas, p);
        fill(0xffffffff, .30f);
        c.drawCircle(.18f * r * side, .62f * r, .06f * r, p);
        c.drawCircle(-.06f * r * side, .02f * r, .04f * r, p);
        c.restore();
        c.restore();
    }

    void highClouds(Canvas c) {
        float air = line - inset;
        cirrus(c, w * .78f, line - air * .66f, 1.25f);
        cloud(c, 1, w * .335f, line - air * .485f, .46f, .8f, 0);
        cloud(c, 2, w * .575f, line - air * .40f, .34f, .6f, 0);
        cloud(c, 0, w * 1.01f, line - air * .56f, .74f, .75f, 0);
    }
    void lowClouds(Canvas c) {
        float air = line - inset;
        // Far away and as large as mountains, in the color of the air.
        cloud(c, 3, w * .985f, line - 20 * scale, 1.30f * scale, .86f, .44f);
        cloud(c, 4, w * .17f, line - 20 * scale, 1.22f * scale, .86f, .44f);
        // Thin layers in front of a low sun, none when the air is clear.
        float thin = (night ? .5f : 1) * ease(.16f, .5f, sun.mist);
        for (int i = 0; thin > 0 && i < (night ? 2 : 5); i++) {
            float f = i / 4f, y = line - (24 + 50 * f) * scale, x = sx + (seed(i + 310) - .5f) * w * (.45f + .5f * f), len = (50 + 60 * seed(i + 320)) * (.7f + .6f * f);
            streak(c, x, y, len, 1.4f + 1.6f * f, thin * (.55f - .3f * f));
        }
        cloud(c, 0, w * .945f, line - air * .385f, .86f, 1, 0);
        cloud(c, 2, w * .47f, line - air * .27f, .46f, .9f, .1f);
        cloud(c, 1, w * .09f, line - air * .365f, .80f, 1, 0);
    }

    /** A long thin cloud seen from its side, with the light under it. */
    private void streak(Canvas c, float x, float y, float len, float high, float alpha) {
        air(c, x, y, len, high * 2.2f, night ? sun.shade : sun.body, alpha * (night ? .6f : .8f), 2.4f, true);
        air(c, x + Math.signum(sx - x) * len * .1f, y + high * .5f, len * .8f, high, sun.lit, alpha * (night ? .3f : 1), 2.4f, true);
    }

    /** Feathers of ice, almost only light. */
    private void cirrus(Canvas c, float x, float y, float zoom) {
        for (int i = 0; i < 6; i++) {
            float at = x + (seed(i + 60) - .3f) * 120 * zoom, up = y + (i - 2.5f) * 6 * zoom, len = (30 + 34 * seed(i + 70)) * zoom;
            c.save();
            c.translate(at, up);
            c.rotate(-4 - 3 * seed(i + 80));
            air(c, 0, 0, len, 1.8f * zoom, sun.lit, night ? .10f : .34f, 2.2f, true);
            air(c, len * .35f, 1.4f * zoom, len * .6f, 3.4f * zoom, sun.lit, night ? .05f : .18f, 2.2f, true);
            c.restore();
        }
    }

    /** Puffs of every cloud: across, up, and how wide. */
    private static final float[][] HEAPS = {
            {-37, -1, 5, -27, -5, 8, -13, -11, 11.5f, 4, -16, 14, 20, -9, 11, 32, -3, 7, 41, -1, 4},
            {-41, 0, 4, -32, -3, 6, -21, -5, 8, -9, -7, 9, 5, -14, 12, 19, -9, 11, 31, -3, 7, 40, -1, 4.4f},
            {-40, 0, 4, -30, -3, 6, -18, -6, 8.4f, -5, -8, 9, 8, -6, 8, 20, -3, 6.4f, 32, -1, 5, 41, 0, 3},
            {-46, -6, 9, -34, -14, 12, -20, -20, 13, -9, -33, 15, 6, -41, 14, 13, -28, 16, 26, -20, 13, 38, -10, 12, 48, -3, 9},
            {-52, -20, 16, -36, -30, 17, -20, -39, 15, -8, -32, 14, 6, -22, 14, 18, -24, 12, 30, -14, 13, 42, -8, 10, 51, -3, 7}
    };
    /**
     * Heaped puffs over a flat base, cut in three tones: every one moves a little further toward the sun.
     * far mixes them with the air and dissolves their foot.
     */
    private void cloud(Canvas c, int shape, float x, float y, float zoom, float solid, float far) {
        float dx = Math.signum(sx - x) * Math.min(1, Math.abs(sx - x) / 60), high = clamp(1 - sun.y * 1.5f), squash = far > .2f ? 1 : night ? .72f : mix(.70f, .92f, high);
        int air = Ui.mix(sun.sky[3], sun.sky[4], .4f), dark = Ui.mix(sun.shade, air, far), body = Ui.mix(Ui.mix(sun.body, sun.lit, .2f), air, far), lit = Ui.mix(sun.lit, air, far * (night ? .9f : .3f));
        Path whole = heap(HEAPS[shape], 0, 0, 1);
        c.save();
        c.translate(x, y);
        c.scale(zoom, zoom * squash);
        c.clipRect(-76, -60, 76, 0);
        c.saveLayerAlpha(-76, -60, 76, 0, Math.round(255 * (night ? .72f : .97f) * solid));
        float foot = far > .2f ? 0 : 1, top = far > .2f ? -52 : -30;
        shader(new LinearGradient(0, top, 0, 0, dark, Ui.alpha(Ui.mix(dark, sun.sky[4], night ? .1f : .35f), foot), CLAMP));
        c.drawRect(-76, -60, 76, 0, p);
        shader(new LinearGradient(0, top, 0, 0, body, Ui.alpha(Ui.mix(body, dark, .45f), foot), CLAMP));
        c.drawPath(heap(HEAPS[shape], dx * .16f, -.20f, .97f), p);
        shader(new LinearGradient(0, top, 0, -3, new int[]{lit, lit, lit & 0xffffff}, new float[]{0, .35f, 1}, CLAMP));
        c.drawPath(heap(HEAPS[shape], dx * .30f, -.42f + .12f * (1 - high), .84f), p);
        // Cut out last, all tones at once: painted one by one inside an outline, the darkest would show as a thread along it.
        whole.setFillType(Path.FillType.INVERSE_WINDING);
        fill(0xff000000);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        c.drawPath(whole, p);
        p.setXfermode(null);
        c.restore();
        c.restore();
    }
    /** The puffs as one outline, each moved by a part of its own size. */
    private Path heap(float[] puffs, float dx, float dy, float grow) {
        Path all = new Path();
        float px = 0, py = 0;
        for (int i = 0; i < puffs.length; i += 3) {
            float x = puffs[i] + dx * puffs[i + 2], y = puffs[i + 1] + dy * puffs[i + 2];
            all.addCircle(x, y, puffs[i + 2] * grow, Path.Direction.CW);
            // Under two neighbors the cloud is full: no notch between them shows the tone below.
            if (i > 0) {
                all.moveTo(px, py);
                all.lineTo(x, y);
                all.lineTo(x, 4);
                all.lineTo(px, 4);
                all.close();
            }
            px = x;
            py = y;
        }
        all.addOval(-54, -3.4f + dy * 6, 54, 3.4f + dy * 6, Path.Direction.CW);
        return all;
    }

    // Hills

    /** From the ridge in the haze to the headlands, each one nearer, darker and more definite. */
    void hills(Canvas c) {
        c.save();
        c.translate(0, line);
        // On a wide screen the two sides keep the slope of their hills and the bay opens between them.
        float k = Math.min(w / 384, scale * 1.4f), open = Math.max(0, w / k - 384);
        c.scale(k, scale);
        int air = Ui.mix(sun.sky[4], sun.haze, .35f);
        range(c, k, 0, Ui.mix(ridge, air, .66f), Ui.mix(ridge, air, .90f), .34f, far(open));
        range(c, k, 0, Ui.mix(ridge, air, .40f), Ui.mix(ridge, air, .74f), .5f, -40, 0, -40, -66, -10, -70, 16, -58, 40, -61, 60, -48, 84, -50, 104, -38, 126, -30, 148, -35, 166, -25, 190, -22,
                212, -11, 240, -7, 266, -3, 292, 0);
        range(c, k, open, Ui.mix(ridge, rock, .22f), Ui.mix(ridge, air, .52f), .6f, 424, 0, 424, -78, 400, -70, 378, -72, 356, -56, 340, -55, 322, -39, 304, -33, 286, -18, 262, -12, 240, -5, 214, 0);
        haze(c, open, .5f);
        range(c, k, 0, Ui.mix(ridge, rock, .42f), Ui.mix(ridge, air, .34f), .7f, -40, 0, -40, -50, -6, -52, 27, -43, 52, -48, 78, -33, 104, -34, 126, -23, 146, -17, 164, -18, 188, -8, 210, -4, 238, 0);
        range(c, k, open, Ui.mix(ridge, rock, .72f), Ui.mix(rock, air, .28f), .8f, 424, 0, 424, -56, 398, -57, 372, -46, 354, -46, 334, -31, 314, -26, 292, -12, 268, -8, 246, 0);
        haze(c, open, .7f);
        range(c, k, 0, Ui.mix(rock, ridge, .12f), Ui.mix(rock, air, .16f), .9f, -40, 0, -40, -72, 4, -58, 24, -58, 44, -43, 72, -32, 98, -22, 122, -18, 142, -10, 166, -4, 192, 1);
        range(c, k, open, Ui.mix(rock, fore, .40f), Ui.mix(rock, fore, .1f), 1, 424, 0, 424, -53, 400, -46, 376, -36, 350, -31, 328, -15, 308, -10, 288, -4, 268, 1);
        c.restore();
    }
    private static final float[] FAR = {-40, 0, -40, -50, -20, -58, 6, -46, 30, -53, 58, -42, 84, -47, 110, -35, 134, -42, 152, -55, 166, -61, 182, -50, 197, -47, 216, -33, 236, -25,
            250, -28, 272, -16, 296, -21, 314, -29, 332, -31, 354, -45, 370, -46, 396, -60, 424, -50, 424, 0};
    /** How far across the open bay, and how high, its last hills are: they sink where the sun comes down. */
    private static final float[] GAP = {.07f, -19, .20f, -22, .38f, -10, .55f, -15, .68f, -7, .86f, -8, .96f, -17};
    /** The last ridge goes from side to side: the wider the bay, the lower it is in the middle. */
    private static float[] far(float open) {
        if (open <= 0) return FAR;
        int cut = 30, more = GAP.length;
        float[] all = new float[FAR.length + more];
        System.arraycopy(FAR, 0, all, 0, cut);
        for (int i = 0; i < more; i += 2) {
            all[cut + i] = 237 + GAP[i] * (open + 12);
            all[cut + i + 1] = mix(-26, GAP[i + 1], Math.min(1, open / 200));
        }
        for (int i = cut; i < FAR.length; i++) all[i + more] = FAR[i] + (i % 2 == 0 ? open : 0);
        return all;
    }
    /** One range: a soft outline with a sharper peak where the ground turns, and from every peak a spur that parts light from shade. */
    private void range(Canvas c, float k, float move, int top, int bottom, float near, float... xy) {
        float peak = 0;
        int last = xy.length - 2;
        c.save();
        c.translate(move, 0);
        begin(xy[0], xy[1]);
        path.lineTo(xy[2], xy[3]);
        for (int i = 4; i < last - 2; i += 2) {
            float y = xy[i + 1], cut = summit(xy, i) ? .20f : .5f;
            peak = Math.min(peak, y);
            path.lineTo(mix(xy[i], xy[i - 2], cut), mix(y, xy[i - 1], cut));
            path.quadTo(xy[i], y, mix(xy[i], xy[i + 2], cut), mix(y, xy[i + 3], cut));
        }
        path.lineTo(xy[last - 2], xy[last - 1]);
        path.lineTo(xy[last], xy[last + 1]);
        path.close();
        shader(new LinearGradient(0, peak, 0, 0, new int[]{top, Ui.mix(top, bottom, .3f), bottom}, new float[]{0, .4f, 1}, CLAMP));
        c.drawPath(path, p);
        c.save();
        c.clipPath(path);
        float at = sx / k - move, up = (sy - line) / scale, crest = near * (night ? .30f : .8f);
        shader(new RadialGradient(at, up, 230, new int[]{Ui.alpha(sun.edge, crest), Ui.alpha(sun.edge, crest * .4f), sun.edge & 0xffffff}, new float[]{0, .4f, 1}, CLAMP));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        c.drawPath(path, p);
        int cool = Ui.mix(sun.shade, fore, .55f);
        for (int i = 4; i < last - 2; i += 2) {
            if (!summit(xy, i)) continue;
            float x = xy[i], y = xy[i + 1], high = -y, lee = x < at ? -1 : 1, warm = 1 - Math.min(1, Math.abs(x - at) / 300);
            // The same spine, once for the slope in the shade and once for the one in the sun.
            for (int side = -1; side < 2; side += 2) {
                float reach = side * lee * high * (side < 0 ? .7f : 1.1f), way = -lee * high;
                begin(x, y - 3);
                path.quadTo(x - way * .05f, y + high * .16f, x + way * .10f, y + high * .34f);
                path.quadTo(x + way * .24f, y + high * .50f, x + way * .20f, y + high * .66f);
                path.quadTo(x + way * .18f, y + high * .84f, x + way * .36f, 1);
                path.lineTo(x + reach, 1);
                path.lineTo(x + reach, y - 3);
                path.close();
                int ink = side > 0 ? cool : sun.edge;
                float much = side > 0 ? near * (night ? .32f : .26f) : near * warm * (night ? .10f : .32f);
                shader(new LinearGradient(x, 0, x + reach, 0, Ui.alpha(ink, much), ink & 0xffffff, CLAMP));
                c.drawPath(path, p);
            }
        }
        c.restore();
        c.restore();
    }
    private static boolean summit(float[] xy, int i) { return xy[i + 1] < xy[i - 1] && xy[i + 1] <= xy[i + 3]; }
    /** Air that settles between one hill and the next. */
    private void haze(Canvas c, float open, float much) {
        int air = Ui.mix(sun.sky[4], sun.lit, .3f);
        shader(new LinearGradient(0, -30, 0, 1, air & 0xffffff, Ui.alpha(air, much * (.22f + .5f * sun.mist)), CLAMP));
        c.drawRect(-40, -30, 424 + open, 1, p);
    }

    // Village

    void village(Canvas c) {
        lit = 0;
        c.save();
        c.translate(0, line);
        c.scale(scale, scale);
        shader(new LinearGradient(0, -55, 40, 16, Ui.mix(green, leaf, .35f), Ui.mix(green, fore, .55f), CLAMP));
        curve(-32, 16, -32, -53, 0, -53, 20, -48, 40, -37, 64, -33, 84, -22, 104, -14, 122, -4, 142, 2, 170, 5);
        path.lineTo(150, 9); path.lineTo(65, 11);
        finish(c);
        for (int i = 0; i < 9; i++) cypress(c, 57 + 6.3f * i + 2 * seed(i + 3), -33 + i * 3.5f, 7 + 9 * seed(i + 5));
        home(c, -7, -34, 19, 23, 1, 2); home(c, 13, -29, 22, 18, 0, 1); home(c, 30, -25, 18, 15, 2, 0);
        home(c, 61, -27, 12, 11, 3, 1);
        cypress(c, 58, -24, 21);
        nave(c);
        tower(c);
        home(c, -8, -16, 25, 24, 2, 1); home(c, 14, -13, 15, 20, 3, 2); home(c, 26, -14, 14, 20, 4, 1);
        home(c, 79, -12, 14, 12, 1, 1); home(c, 94, -7, 11, 9, 2, 0);
        cypress(c, 23, -9, 24); cypress(c, 77, -9, 19); cypress(c, 107, -3, 13);
        bush(c, 10, -10, 6); bush(c, 91, -5, 5); bush(c, 103, -2, 5.4f); bush(c, 111, 0, 4);
        shader(new LinearGradient(0, -25, 0, 10, Ui.mix(green, fore, .35f), fore, CLAMP));
        curve(-33, 17, -33, -25, 0, -22, 27, -14, 50, -9, 76, -6, 100, -2, 118, 2, 132, 4, 160, 6);
        path.lineTo(124, 10); path.lineTo(64, 9);
        finish(c);
        home(c, 5, -1, 20, 15, 3, 1);
        // The painted houses on the water stand wall to wall, with one alley between them.
        alley(c, 49, 1);
        front(c, 25, -.6f, 13, 19, 0, 2, 1); front(c, 38, 0, 11.6f, 25, 1, 2, 0); front(c, 55.4f, .8f, 13, 21, 2, 2, 2);
        front(c, 68.4f, 1.6f, 9.6f, 26, 3, 1, 0); front(c, 78, 2.4f, 12, 16.4f, 4, 2, 1); front(c, 90, 3.6f, 9, 11.6f, 0, 1, 0);
        quay(c);
        pine(c);
        c.restore();
    }

    /** Limestone bell tower with a tiled dome and a clock. */
    private void tower(Canvas c) {
        int stone = tone(0xffffe0b0), dark = Ui.mix(stone, tone(0xff8a5a86), .55f), trim = Ui.mix(stone, sun.edge, .4f);
        shader(new LinearGradient(40, 0, 51, 0, new int[]{dark, dark, stone, Ui.mix(stone, sun.edge, .4f)}, new float[]{0, .30f, .31f, 1}, CLAMP));
        c.drawRect(40, -54, 51, -10, p);
        fill(dark, .45f);
        c.drawRect(43.4f, -52, 51, -51, p);
        c.drawRect(43.4f, -40.4f, 51, -39.2f, p);
        // Cornices, with the light on their right half.
        for (int i = 0; i < 3; i++) {
            float y = i == 0 ? -54.4f : i == 1 ? -41.6f : -29.4f, out = i == 2 ? .5f : 1;
            fill(dark);
            c.drawRect(40 - out, y, 43.4f, y + 1.5f, p);
            fill(trim);
            c.drawRect(43.4f, y, 51 + out, y + 1.5f, p);
        }
        // The belfry is open: the sky shows behind the bell.
        fill(night ? 0xffffc26b : Ui.mix(sun.sky[2], fore, .35f));
        c.drawRoundRect(45, -50.6f, 49.4f, -42.6f, 2.2f, 2.2f, p);
        c.drawRect(45, -46, 49.4f, -41.6f, p);
        fill(night ? 0xff6d3f36 : tone(0xff8a5f35));
        begin(45.9f, -43.6f);
        path.quadTo(46.2f, -47.4f, 47.2f, -47.8f);
        path.quadTo(48.2f, -47.4f, 48.5f, -43.6f);
        finish(c);
        c.drawCircle(47.2f, -43.4f, .55f, p);
        fill(Ui.mix(dark, fore, .3f));
        c.drawRoundRect(41, -50, 42.4f, -43, .7f, .7f, p);
        // Dome of glazed tiles on its drum.
        fill(dark);
        c.drawRect(41, -56, 44, -54.2f, p);
        fill(trim);
        c.drawRect(44, -56, 50, -54.2f, p);
        begin(40.6f, -56);
        path.cubicTo(40.6f, -60.6f, 43, -63, 45.5f, -64.4f);
        path.cubicTo(48, -63, 50.4f, -60.6f, 50.4f, -56);
        path.close();
        shader(new LinearGradient(40.6f, 0, 50.4f, 0, new int[]{tone(0xff1c4f63), tone(0xff2f8280), tone(0xff66b8a0)}, new float[]{0, .45f, 1}, CLAMP));
        c.drawPath(path, p);
        begin(47.6f, -63);
        path.cubicTo(49.8f, -61.4f, 50.4f, -59, 50.4f, -56);
        path.lineTo(49, -56);
        path.cubicTo(49, -59, 48.6f, -61, 47.6f, -63);
        fill(sun.edge, night ? .45f : .8f);
        finish(c);
        for (int i = 0; i < 2; i++) {
            begin(45.5f, -64.2f); path.quadTo(43.6f + 3.4f * i, -60.6f, 43.6f + 3.2f * i, -56);
            stroke(c, .3f, Ui.alpha(fore, .35f));
        }
        fill(trim);
        c.drawRoundRect(44.7f, -66, 46.3f, -63.6f, .5f, .5f, p);
        line(c, 45.5f, -66, 45.5f, -70, .6f, trim);
        line(c, 44.2f, -68.7f, 46.8f, -68.7f, .6f, trim);
        fill(night ? 0xffffe7ad : tone(0xfffffbe8));
        c.drawCircle(47.2f, -35.4f, 2.7f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(.5f);
        p.setColor(dark);
        c.drawCircle(47.2f, -35.4f, 2.7f, p);
        line(c, 47.2f, -35.4f, 47.2f, -37.3f, .45f, fore);
        line(c, 47.2f, -35.4f, 48.4f, -34.8f, .45f, fore);
    }
    /** The front of the church, beside its tower. */
    private void nave(Canvas c) {
        int wall = tone(0xfffff0d2), dark = Ui.mix(wall, tone(0xff8a5a86), .42f), trim = Ui.mix(wall, sun.edge, .35f), tiles = tone(0xffb9493c);
        fill(tiles);
        polygon(c, 50, -24, 58.4f, -31.4f, 70, -24);
        shader(new LinearGradient(51, 0, 68, 0, Ui.mix(wall, dark, .8f), wall, CLAMP));
        polygon(c, 51, -4, 51, -24, 59.6f, -30.6f, 68, -24, 68, -4);
        fill(dark, .7f);
        c.drawRect(51, -24, 68, -23, p);
        fill(trim);
        c.drawRect(50.4f, -25, 68.6f, -23.8f, p);
        begin(50.2f, -24.2f); path.lineTo(59.6f, -31.4f); path.lineTo(68.8f, -24.2f);
        stroke(c, 1, trim);
        fill(dark);
        for (int i = 0; i < 3; i++) c.drawRect(53 + 6 * i, -23, 54.2f + 6 * i, -4, p);
        fill(night ? 0xffffc26b : tone(0xff4b5d86));
        c.drawCircle(59.6f, -26.8f, 1.2f, p);
    }

    /** A tall painted front that looks at the harbor: arches for the boats below, floors above. */
    private void front(Canvas c, float x, float y, float a, float b, int paint, int columns, int awning) {
        int wall = tone(WALLS[paint]), dark = Ui.mix(wall, tone(0xff8d4a72), .52f), pale = Ui.mix(wall, tone(0xfffff4dc), .55f), tiles = tone(0xffc9543f), sunny = tone(0xfff5825c);
        float top = y - b, base = y - 6;
        shader(new LinearGradient(x, 0, x + a, 0, new int[]{Ui.mix(wall, dark, .55f), Ui.mix(wall, dark, .12f), Ui.mix(wall, sun.edge, night ? .06f : .20f)}, new float[]{0, .16f, 1}, CLAMP));
        c.drawRect(x, top, x + a, y + 4, p);
        shader(new LinearGradient(x, 0, x + a, 0, Ui.mix(pale, dark, .5f), pale, CLAMP));
        c.drawRect(x, base, x + a, y + 4, p);
        fill(Ui.mix(pale, sun.edge, night ? .1f : .4f));
        c.drawRect(x, base - .4f, x + a, base + .3f, p);
        // Shadow of the eaves, then the tiles.
        fill(Ui.mix(dark, fore, .25f), .55f);
        c.drawRect(x, top, x + a, top + 1.4f, p);
        shader(new LinearGradient(x, 0, x + a, 0, Ui.mix(tiles, fore, .18f), sunny, CLAMP));
        polygon(c, x - .7f, top + .4f, x + 1.4f, top - 2.8f, x + a - 1.6f, top - 2.8f, x + a + .7f, top + .4f);
        for (float t = 2.4f; t < a - 1; t += 1.9f) line(c, x + t, top - 2.6f, x + t + (t / a - .5f) * 1.4f, top, .26f, Ui.alpha(tiles, .8f));
        line(c, x + a - 1.6f, top - 2.8f, x + a + .7f, top + .3f, .5f, Ui.alpha(sun.edge, night ? .5f : .9f));
        line(c, x + 1.4f, top - 2.8f, x + a - 1.6f, top - 2.8f, .5f, Ui.mix(sunny, sun.edge, .5f));
        if (awning == 0) {
            fill(dark);
            c.drawRect(x + a * .24f, top - 5.6f, x + a * .24f + 2, top - 1.6f, p);
            fill(tiles);
            c.drawRect(x + a * .24f - .4f, top - 6.2f, x + a * .24f + 2.4f, top - 5.4f, p);
        }
        float cell = a / columns;
        for (int col = 0; col < columns; col++) {
            float middle = x + cell * (col + .5f), half = Math.min(1.9f, cell * .32f);
            boolean open = night && (paint + col) % 2 == 0;
            fill(Ui.mix(pale, sun.edge, .3f));
            c.drawRoundRect(middle - half - .5f, y - 5, middle + half + .5f, y + 6, half + .5f, half + .5f, p);
            fill(open ? 0xffffbe62 : Ui.mix(fore, dark, .14f));
            c.drawRoundRect(middle - half, y - 4.5f, middle + half, y + 6, half, half, p);
            for (int row = 0; top + 2.6f + row * 5.2f + 3.6f < base; row++)
                window(c, middle - 1.05f, top + 2.6f + row * 5.2f, paint + row * 2 + col * 3 + (int) x, row == 1 && awning == 0 ? 2 : 0);
        }
        if (awning > 0) awning(c, x + .8f, y - 4.4f, a - 1.6f, awning == 1 ? 0xfff3694b : 0xff2f8f8a);
    }
    /** Steps that climb between two walls. */
    private void alley(Canvas c, float x, float y) {
        int stone = tone(0xffcf9d8c);
        shader(new LinearGradient(0, -20, 0, y, Ui.mix(fore, stone, .72f), Ui.mix(fore, stone, .14f), CLAMP));
        c.drawRect(x, -19, x + 7, y + 3, p);
        for (int i = 0; i < 4; i++) {
            fill(Ui.mix(fore, stone, .55f - .1f * i));
            c.drawRect(x, y - 1 - 2.2f * i, x + 7, y - .4f - 2.2f * i, p);
        }
    }

    private void quay(Canvas c) {
        int stone = tone(0xffcf957e), pale = Ui.mix(stone, sun.edge, .5f), dark = Ui.mix(stone, fore, .5f);
        shader(new LinearGradient(0, -2, 0, 13, stone, dark, CLAMP));
        polygon(c, 0, -2, 70, 1, 93, 3.4f, 128, 3.6f, 128, 9, 100, 10.6f, 60, 12.6f, 0, 14);
        // Rows of large stones.
        for (int i = 0; i < 13; i++) {
            float x = 27 + 7.7f * i + 3 * seed(i), y = 4.6f + (i % 3) * 1.9f;
            line(c, x, y + x * .012f, x + 2.4f, y + .06f + x * .012f, .32f, Ui.alpha(dark, .55f));
        }
        // Shelters for the boats, smaller and closer as they go away.
        float x = 36, wide = 7;
        for (int i = 0; i < 6; i++) {
            float high = wide * .86f, foot = 13.4f - x * .031f, top = foot - high - .6f;
            c.save();
            path.rewind();
            path.moveTo(x, foot + 1);
            path.lineTo(x, top + wide * .5f);
            path.cubicTo(x, top - wide * .12f, x + wide, top - wide * .12f, x + wide, top + wide * .5f);
            path.lineTo(x + wide, foot + 1);
            path.close();
            c.clipPath(path);
            fill(Ui.mix(pale, stone, .3f));
            c.drawRect(x, top - 1, x + wide, foot + 1, p);
            c.translate(wide * .12f, wide * .10f);
            fill(Ui.mix(fore, stone, .08f));
            c.drawPath(path, p);
            c.restore();
            x += wide + 2.2f + 1.5f * wide * (.55f + .3f * seed(i + 4)) * .6f;
            wide *= .88f;
        }
        fill(pale);
        polygon(c, 0, -2.6f, 70, .4f, 93, 2.8f, 129, 3, 129, 4.4f, 93, 4.2f, 70, 1.8f, 0, -1);
        fill(dark, .5f);
        polygon(c, 0, -1, 70, 1.8f, 93, 4.2f, 129, 4.4f, 129, 5, 93, 4.9f, 70, 2.6f, 0, -.2f);
        // Wet foot of the wall.
        fill(fore, .55f);
        polygon(c, 24, 12.4f, 60, 11.5f, 100, 9.5f, 128, 8.1f, 128, 9.4f, 100, 10.9f, 60, 13, 24, 13.8f);
        // Lanterns along the walk.
        for (int i = 0; i < 4; i++) {
            float at = i == 0 ? 37.8f : i == 1 ? 67.6f : i == 2 ? 101 : 121, y = i == 0 ? -.8f : i == 1 ? .6f : 3, s = i == 0 ? 8 : i == 1 ? 7.4f : 7;
            line(c, at, y, at, y - s, .5f, fore);
            line(c, at - .8f, y - .2f, at + .8f, y - .2f, .6f, fore);
            fill(night ? 0xffffdf95 : tone(0xfffff2d0));
            c.drawCircle(at, y - s - .9f, 1.05f, p);
            line(c, at - .8f, y - s - 1.9f, at + .8f, y - s - 1.9f, .5f, fore);
            if (night) glow(c, at, y - s - .9f, 7, 0xffffb95a, .55f);
        }
        boat(c, 98, 11, .95f, 0xffef6a4c); boat(c, 111, 9.4f, .8f, 0xff3f8fb0); boat(c, 122.6f, 10.6f, -.9f, 0xfff4c35f);
        point(c);
        jetty(c);
    }
    /** The near point: rock, a path down to the jetty, and what grows between the stones. */
    private void point(Canvas c) {
        int stone = Ui.mix(rock, sun.edge, .16f), warm = Ui.mix(tone(0xffc98d86), sun.edge, .3f);
        shader(new LinearGradient(0, -24, 0, 20, Ui.mix(fore, green, .45f), fore, CLAMP));
        begin(-33, -24);
        path.quadTo(-8, -23, 8, -12); path.quadTo(20, -5, 30, 1); path.quadTo(42, 5, 50, 9.6f); path.quadTo(60, 13, 70, 17.6f);
        path.lineTo(40, 21); path.lineTo(-33, 27);
        finish(c);
        // Faces of the rock that look at the sun.
        shader(new LinearGradient(0, 0, 14, 22, stone, Ui.mix(rock, fore, .5f), CLAMP));
        polygon(c, -33, 0, 4, 1.4f, 18, 3, 27, 9.6f, 45, 13.4f, 55, 19.4f, 14, 19, -33, 23);
        fill(Ui.mix(rock, fore, .42f));
        polygon(c, -33, 9, -8, 8, 4, 12, 16, 12.6f, 24, 19.4f, -33, 23);
        polygon(c, 24, 8, 33, 10.8f, 37, 19.2f, 29, 19);
        fill(stone, .9f);
        polygon(c, -14, 9, -6, 8.8f, 2, 13, -4, 17, -12, 14);
        // The path, in steps.
        int count = c.save();
        begin(3, -2);
        path.quadTo(15, -1, 19, 3); path.quadTo(23, 8.4f, 32, 10.6f); path.quadTo(44, 13, 51, 19.4f);
        path.lineTo(41, 19.4f); path.quadTo(35, 14.6f, 25, 12.4f); path.quadTo(15, 9.6f, 11, 3.6f); path.quadTo(9, 1, 3, -2);
        path.close();
        fill(warm);
        c.drawPath(path, p);
        c.clipPath(path);
        for (int i = 0; i < 8; i++) {
            float f = i / 7f, x = mix(12, 50, f), y = 1.4f + 18 * f - 3 * sin(PI * f);
            line(c, x - 6, y + 3.4f, x + 4, y + .4f, .8f, Ui.mix(warm, fore, .30f));
        }
        c.restoreToCount(count);
        for (int i = 0; i < 3; i++) agave(c, i == 0 ? 33 : i == 1 ? 57 : -1, i == 0 ? 6.4f : i == 1 ? 16 : 1, i == 1 ? .7f : 1);
    }
    /** Leaves like blades, from one root. */
    private void agave(Canvas c, float x, float y, float s) {
        for (int i = 0; i < 7; i++) {
            float lean = (i - 3) * .42f, tall = (6.4f - .5f * Math.abs(i - 3)) * s, tx = x + tall * sin(lean), ty = y - tall * (float) Math.cos(lean);
            fill(Ui.mix(Ui.mix(green, fore, .30f), Ui.mix(leaf, sun.edge, .25f), i / 6f));
            begin(x - .7f * s, y);
            path.quadTo((x + tx) / 2 - .9f * s, (y + ty) / 2, tx, ty);
            path.quadTo((x + tx) / 2 + .9f * s, (y + ty) / 2 + .3f, x + .7f * s, y);
            finish(c);
        }
    }
    /** Where the boats are going. */
    private void jetty(Canvas c) {
        int wood = tone(0xffbd8060), dark = Ui.mix(wood, fore, .6f);
        for (int i = 0; i < 5; i++) {
            float x = i == 0 ? -20 : i == 1 ? -3 : i == 2 ? 15 : i == 3 ? 31 : 47, y = 25 + .03f * (x + 34), deep = i % 2 == 0 ? 6.4f : 5.2f;
            // The posts are lost in the water, which has a ring around each of them.
            shader(new LinearGradient(0, y, 0, y + deep + 2, new int[]{dark, dark, dark & 0xffffff}, new float[]{0, .55f, 1}, CLAMP));
            c.drawRect(x - .9f, y - 1, x + .9f, y + deep + 2, p);
            fill(sun.spark, .5f);
            dash(c, x - 2.6f, y + deep * .72f, 5.4f, .7f);
        }
        shader(new LinearGradient(-32, 0, 52, 0, Ui.mix(wood, dark, .5f), Ui.mix(wood, sun.edge, .18f), CLAMP));
        polygon(c, -34, 20, 50, 23.4f, 52.6f, 26, -34, 23.6f);
        for (int i = 0; i < 19; i++) {
            float x = -31 + i * 4.5f;
            line(c, x, 20.2f + (x + 34) * .040f, x + .8f, 23.6f + (x + 34) * .028f, .28f, Ui.alpha(fore, .5f));
        }
        fill(dark);
        polygon(c, -34, 23.6f, 52.6f, 26, 52.6f, 27.6f, -34, 25.6f);
        fill(sun.edge, night ? .4f : .7f);
        polygon(c, -4, 21.1f, 50, 23.3f, 50.6f, 23.9f, -4, 21.7f);
        // A bollard with its rope, and the light that shows the way.
        fill(fore);
        c.drawRoundRect(35.4f, 20.8f, 37.4f, 24.4f, .8f, .8f, p);
        c.drawRoundRect(34.9f, 20.4f, 37.9f, 21.6f, .6f, .6f, p);
        begin(37, 23.4f); path.quadTo(41, 25.6f, 43, 24.2f);
        stroke(c, .5f, tone(0xfff3ddb4));
        line(c, 48, 24.4f, 48, 15.4f, 1, dark);
        fill(night ? 0xffffe3a0 : tone(0xfffff0c8));
        c.drawRoundRect(46.7f, 12.6f, 49.3f, 15.6f, .8f, .8f, p);
        fill(dark);
        polygon(c, 46, 12.9f, 48, 11, 50, 12.9f);
        line(c, 46.5f, 15.7f, 49.5f, 15.7f, .7f, dark);
        if (night) glow(c, 48, 14, 13, 0xffffb95a, .6f);
    }
    /** A gozzo at its mooring. s is its size, negative when it looks to the left. */
    private void boat(Canvas c, float x, float y, float s, int color) {
        c.save();
        c.translate(x, y);
        c.scale(s, Math.abs(s));
        fill(fore, .35f);
        dash(c, -5.4f, 1.3f, 11, 1.4f);
        fill(tone(color));
        begin(-5.8f, -2.4f);
        path.quadTo(0, -.7f, 6.4f, -3.2f);
        path.quadTo(5.2f, .4f, 3, 1.3f);
        path.lineTo(-3.6f, 1.3f);
        path.quadTo(-5.4f, .2f, -5.8f, -2.4f);
        finish(c);
        fill(fore, .28f);
        begin(-5.2f, -.3f); path.quadTo(0, .5f, 4.6f, -.2f); path.lineTo(3, 1.3f); path.lineTo(-3.6f, 1.3f);
        finish(c);
        begin(-5.8f, -2.4f);
        path.quadTo(0, -.7f, 6.4f, -3.2f);
        stroke(c, .7f, Ui.mix(tone(0xfffff6df), sun.edge, .3f));
        line(c, .2f, -1.6f, .2f, -9, .5f, tone(0xff7a4f48));
        // The sail is rolled up on its yard.
        line(c, -3.4f, -5.2f, 4, -9.4f, .9f, tone(0xfffff1d6));
        c.restore();
    }

    /** A wind-shaped maritime pine frames the terraces. */
    private void pine(Canvas c) {
        limb(c, 1, -30, -3, -52, -15, -62, 4.4f, 1.6f);
        limb(c, 3, -38, 16, -50, 27, -68, 4, 1.6f);
        limb(c, 17, -53.6f, 21, -62, 20, -70, 2, 1);
        limb(c, -11, 14, 3, -14, 2, -42, 9.4f, 5);
        limb(c, 2, -40, 2.4f, -56, 9, -74, 5, 1.8f);
        // Flat cushions of needles, one over the other: shade below, sun above.
        float[][] pads = {{-15, -64, 14, 6}, {27, -68, 16, 6}, {5, -71.4f, 18, 6.6f}, {-7, -77, 14, 6}, {34, -74.6f, 12, 5}, {17, -80, 17, 7}};
        for (int i = 0; i < pads.length; i++) {
            float x = pads[i][0], y = pads[i][1], a = pads[i][2], b = pads[i][3];
            path.rewind();
            for (int n = 0; n < 5; n++) {
                float f = (n - 2) / 2f, r = a * (.30f + .10f * seed(i * 7 + n)), px = x + f * (a - r), high = b * (1.12f - .55f * f * f);
                path.addOval(px - r, y - high, px + r, y + b * .5f, Path.Direction.CW);
            }
            path.addOval(x - a * .8f, y - b * .5f, x + a * .8f, y + b * .5f, Path.Direction.CW);
            c.save();
            c.clipPath(path);
            fill(Ui.mix(leaf, sun.edge, night ? .14f : .30f));
            c.drawRect(x - a - 1, y - b * 1.4f, x + a + 1, y + b, p);
            fill(Ui.mix(green, leaf, .42f));
            c.translate(-1.4f, b * .24f);
            c.drawPath(path, p);
            shader(new LinearGradient(x + a, 0, x - a, 0, Ui.mix(green, fore, .30f), Ui.mix(green, fore, .62f), CLAMP));
            c.translate(-2, b * .32f);
            c.drawPath(path, p);
            c.restore();
        }
    }
    /** A branch that gets thinner along a curve, with the sun on its right. */
    private void limb(Canvas c, float x, float y, float bendX, float bendY, float endX, float endY, float from, float to) {
        for (int i = 0; i < 2; i++) {
            float a = from / 2, b = to / 2, in = i == 0 ? -1 : .42f;
            begin(x + in * a, y);
            path.quadTo(bendX + in * (a + b) / 2, bendY, endX + in * b, endY);
            path.lineTo(endX + b, endY);
            path.quadTo(bendX + (a + b) / 2, bendY, x + a, y);
            fill(i == 0 ? fore : Ui.mix(Ui.mix(fore, tone(0xffa8645a), .55f), sun.edge, night ? .05f : .2f));
            finish(c);
        }
    }

    private static final int[] WALLS = {0xffffc985, 0xffee9280, 0xffffeac4, 0xffffa668, 0xfff6b9ae};
    private static final int[] SHUTTERS = {0xff2f7f78, 0xff3c6f9e, 0xff4f8f63};
    /** Left wall in the shade, right wall in the light, tiles with the sun on their edge. */
    private void home(Canvas c, float x, float y, float a, float b, int paint, int style) {
        int wall = tone(WALLS[paint]), dark = Ui.mix(wall, tone(0xff8d4a72), .52f);
        float top = y - b, turn = x + a * .31f;
        shader(new LinearGradient(turn, top, x + a, y, Ui.mix(wall, sun.edge, night ? .06f : .22f), Ui.mix(wall, dark, .22f), CLAMP));
        c.drawRect(x, top, x + a, y, p);
        shader(new LinearGradient(0, top, 0, y, dark, Ui.mix(dark, fore, .22f), CLAMP));
        c.drawRect(x, top, turn, y, p);
        // Shadow of the eaves.
        fill(Ui.mix(dark, fore, .3f), .55f);
        c.drawRect(turn, top, x + a, top + 1.5f, p);
        int tiles = tone(0xffc9543f), sunny = tone(0xfff5825c);
        fill(Ui.mix(tiles, fore, .28f));
        polygon(c, x - 1.1f, top + .3f, x + a * .33f, top - 4.2f, x + a * .36f, top + .3f);
        shader(new LinearGradient(x, 0, x + a, 0, tiles, sunny, CLAMP));
        polygon(c, x + a * .31f, top + .3f, x + a * .33f, top - 4.2f, x + a * .76f, top - 4.2f, x + a + 1.1f, top + .3f);
        for (float t = .42f; t < .95f; t += .13f)
            line(c, x + a * (.33f + (t - .33f) * .68f), top - 4, x + a * t + .4f, top, .28f, Ui.alpha(tiles, .8f));
        line(c, x + a * .33f, top - 4.2f, x + a * .76f, top - 4.2f, .6f, Ui.mix(sunny, sun.edge, .55f));
        line(c, x + a * .76f, top - 4.2f, x + a + 1.1f, top + .2f, .6f, Ui.alpha(sun.edge, night ? .55f : .95f));
        if (style > 0) {
            fill(dark);
            c.drawRect(x + a * .5f, top - 7, x + a * .5f + 2.2f, top - 3.4f, p);
            fill(tiles);
            c.drawRect(x + a * .5f - .4f, top - 7.6f, x + a * .5f + 2.6f, top - 6.8f, p);
        }
        int columns = a > 16 ? 2 : 1;
        for (int row = 0; row * 5.4f + 6 < b; row++) for (int col = 0; col < columns; col++)
            window(c, x + a * (columns == 2 ? .43f + col * .28f : .56f), top + 3 + row * 5.4f, paint + row * 2 + col * 3 + (int) x, style);
        if (b > 12) window(c, x + a * .1f, top + 4, paint + (int) y + 2, -1);
    }
    private void window(Canvas c, float x, float y, int id, int style) {
        float w = 2.1f, h = 3.1f;
        if (style >= 0) {
            fill(tone(SHUTTERS[Math.abs(id) % 3]));
            c.drawRect(x - 1, y, x - .1f, y + h, p);
            c.drawRect(x + w + .1f, y, x + w + 1, y + h, p);
        }
        fill(night ? 0xff1a1f4a : tone(0xff3a3f63));
        c.drawRect(x, y, x + w, y + h, p);
        fill(tone(0xfffff3d8), night ? .35f : .9f);
        c.drawRect(x - .3f, y + h, x + w + .3f, y + h + .55f, p);
        boolean on = night && Math.floorMod(id * 7 + 3, 10) < 6;
        if (on || !night) {
            if (night) glow(c, x + 1, y + 1.5f, 5.5f, 0xffffa844, .42f);
            shader(new LinearGradient(x, y, x, y + h, night ? 0xffffe6a2 : tone(0xff9cc6e6), night ? 0xffffb253 : tone(0xff4a5583), CLAMP));
            c.drawRect(x, y, x + w, y + h, p);
        } else if (lit < LAMPS && id % 2 == 0) {
            lamps[lit * 3] = x * scale;
            lamps[lit * 3 + 1] = line + y * scale;
            lamps[lit * 3 + 2] = seed(lit + 5);
            lit++;
        }
        if (style == 2) {
            // A balcony with something in bloom.
            fill(fore, .8f);
            c.drawRect(x - 1.4f, y + h + .3f, x + w + 1.4f, y + h + .8f, p);
            fill(tone(id % 3 == 0 ? 0xffff6f7a : 0xffffc64f));
            c.drawCircle(x - .4f, y + h - .1f, .75f, p);
            c.drawCircle(x + 1.3f, y + h - .2f, .85f, p);
            c.drawCircle(x + 2.6f, y + h, .6f, p);
        }
    }
    private void awning(Canvas c, float x, float y, float a, int color) {
        int stripes = Math.round(a / 2.1f) | 1;
        float one = a / stripes;
        for (int i = 0; i < stripes; i++) {
            fill(tone(i % 2 == 0 ? color : 0xfffff4de));
            polygon(c, x + i * one, y, x + i * one + one, y, x + i * one * 1.04f + one, y + 2.4f, x + i * one * 1.04f - .2f, y + 2.4f);
        }
    }
    private void bush(Canvas c, float x, float y, float r) {
        shader(new RadialGradient(x + r * .3f, y - r * .5f, r * 1.3f, leaf, Ui.mix(green, fore, .4f), CLAMP));
        c.drawCircle(x, y, r * .7f, p);
        c.drawCircle(x + r * .7f, y + r * .15f, r * .5f, p);
        c.drawCircle(x - r * .7f, y + r * .2f, r * .45f, p);
    }
    private void cypress(Canvas c, float x, float base, float b) {
        shader(new LinearGradient(x - 3, 0, x + 3, 0, new int[]{Ui.mix(green, fore, .75f), Ui.mix(green, fore, .3f), Ui.mix(leaf, sun.edge, night ? .12f : .35f)}, new float[]{0, .55f, 1}, CLAMP));
        begin(x, base - b);
        path.cubicTo(x - 3, base - b * .35f, x - 3.5f, base, x, base);
        path.cubicTo(x + 3.3f, base, x + 3.8f, base - b * .3f, x, base - b);
        finish(c);
    }

    // Lighthouse

    void lighthouse(Canvas c) {
        c.save();
        c.translate(tower, line);
        c.scale(scale, scale);
        headland(c);
        // The sun is on the other side of it: everything here is lit from the left.
        c.save();
        c.translate(32, 0);
        c.scale(-1, 1);
        home(c, 1, -15.4f, 17, 10, 2, 1);
        c.restore();
        cypress(c, 41, -16.4f, 17); cypress(c, 36.4f, -15.4f, 27); cypress(c, 50, -18, 22);
        int white = tone(0xfffffaeb), red = tone(0xffee5a42), dark = tone(0xff9a86b4);
        int[] round = {Ui.mix(white, sun.edge, .35f), white, Ui.mix(white, dark, .42f), Ui.mix(white, dark, .85f)}, band = {Ui.mix(red, 0xffffb48a, .3f), red, Ui.mix(red, fore, .30f), Ui.mix(red, fore, .52f)};
        float[] at = {0, .34f, .68f, 1};
        // Two courses of stone, the lower one wider, then a tower that opens like the trunk of a tree.
        course(c, 10.8f, -12.4f, -9.4f, 4);
        course(c, 9.2f, -15.2f, -12.4f, 3);
        brow(c);
        begin(-5, -47);
        path.quadTo(-5.4f, -27, -8.4f, -15);
        path.quadTo(0, -13.8f, 8.4f, -15);
        path.quadTo(5.4f, -27, 5, -47);
        path.close();
        shader(new LinearGradient(-7, 0, 7, 0, round, at, CLAMP));
        c.drawPath(path, p);
        c.save();
        c.clipPath(path);
        shader(new LinearGradient(-7, 0, 7, 0, band, at, CLAMP));
        for (int i = 0; i < 2; i++) {
            float y = i == 0 ? -39.6f : -26.4f;
            begin(-9, y); path.quadTo(0, y + 2.4f, 9, y); path.lineTo(9, y + 7); path.quadTo(0, y + 9.4f, -9, y + 7);
            finish(c);
        }
        // Shadow of the gallery.
        fill(fore, .32f);
        begin(-9, -47); path.lineTo(9, -47); path.lineTo(9, -42.6f); path.quadTo(0, -43.6f, -9, -45.4f);
        finish(c);
        c.restore();
        fill(night ? 0xffffd27a : fore);
        c.drawRoundRect(-1.1f, -32.4f, 1.1f, -28.8f, 1.1f, 1.1f, p);
        begin(-1.7f, -14.4f); path.lineTo(-1.7f, -17.8f); path.cubicTo(-1.6f, -20, 1.6f, -20, 1.7f, -17.8f); path.lineTo(1.7f, -14.4f);
        finish(c);
        // Lantern room: glass in diagonal bars.
        shader(new LinearGradient(0, -57, 0, -48.6f, night ? 0xfffff6cf : tone(0xffd9eff4), night ? 0xffffc860 : tone(0xffffd68a), CLAMP));
        c.drawRect(-4.8f, -57, 4.8f, -48, p);
        int count = c.save();
        c.clipRect(-4.8f, -57, 4.8f, -48);
        for (int i = -2; i < 3; i++) {
            line(c, i * 3.2f - 3.2f, -57, i * 3.2f + 3.2f, -48, .45f, fore);
            line(c, i * 3.2f + 3.2f, -57, i * 3.2f - 3.2f, -48, .45f, fore);
        }
        c.restoreToCount(count);
        fill(fore);
        c.drawRect(-5.3f, -57.4f, -4.5f, -48, p);
        c.drawRect(4.5f, -57.4f, 5.3f, -48, p);
        c.drawRect(-6.2f, -58, 6.2f, -56.8f, p);
        // Gallery on its corbels.
        polygon(c, -8.8f, -48.4f, 8.8f, -48.4f, 8.8f, -47.2f, 5.2f, -44.2f, -5.2f, -44.2f, -8.8f, -47.2f);
        fill(Ui.mix(fore, sun.edge, night ? .35f : .5f));
        c.drawRect(-8.8f, -48.4f, 3, -47.7f, p);
        for (int i = 0; i < 6; i++) line(c, -8.2f + i * 3.28f, -51.8f, -8.2f + i * 3.28f, -48.4f, .36f, fore);
        line(c, -8.6f, -51.9f, 8.6f, -51.9f, .55f, fore);
        // Copper cap with its vent.
        shader(new LinearGradient(-7, 0, 7, 0, new int[]{Ui.mix(red, 0xffffc49a, .42f), red, Ui.mix(red, fore, .5f)}, new float[]{0, .42f, 1}, CLAMP));
        begin(-7, -57.8f); path.cubicTo(-6, -61.4f, -3, -63.4f, -1, -65.4f); path.lineTo(1, -65.4f); path.cubicTo(3, -63.4f, 6, -61.4f, 7, -57.8f);
        finish(c);
        fill(Ui.mix(red, fore, .45f));
        c.drawRoundRect(-1.5f, -67.2f, 1.5f, -64.8f, 1.1f, 1.1f, p);
        line(c, 0, -67, 0, -71, .55f, fore);
        if (night) glow(c, 0, -52, 16, 0xffffd27a, .5f);
        c.restore();
    }
    /** A ring of stones around the tower, as wide as a on each side. */
    private void course(Canvas c, float a, float top, float bottom, int joints) {
        int stone = Ui.mix(rock, tone(0xffe8c9ae), .55f), dark = Ui.mix(rock, fore, .5f);
        begin(-a, top);
        path.quadTo(0, top + 1.6f, a, top); path.lineTo(a, bottom); path.quadTo(0, bottom + 1.8f, -a, bottom);
        path.close();
        shader(new LinearGradient(-a, 0, a, 0, new int[]{Ui.mix(stone, sun.edge, .35f), stone, Ui.mix(stone, dark, .6f), dark}, new float[]{0, .3f, .66f, 1}, CLAMP));
        c.drawPath(path, p);
        begin(.3f - a, top + .2f); path.quadTo(0, top + 1.7f, a - .3f, top + .2f);
        stroke(c, .5f, Ui.alpha(sun.edge, night ? .3f : .6f));
        // Closer to one another where the ring turns away.
        for (int i = 0; i < joints; i++) {
            float f = (i + .5f) / joints * 2 - 1, x = a * sin(f * 1.35f), drop = .8f * (1 - f * f);
            line(c, x, top + drop + .7f, x, bottom + drop - .3f, .4f, Ui.alpha(dark, .7f));
        }
    }
    /** One mass of rock: a shoulder and a buttress turned to the sun, the folds beside them in the shade, and beds that all dip the same way. */
    private void headland(Canvas c) {
        int pale = Ui.mix(Ui.mix(rock, tone(0xffecc6a2), .54f), sun.edge, night ? .05f : .14f), cool = Ui.mix(rock, fore, .34f), deep = Ui.mix(rock, fore, .74f);
        shader(new LinearGradient(-34, 0, 56, 0, cool, deep, CLAMP));
        polygon(c, -86, 8, -77, 4.8f, -66, 3, -59, -1, -48, -2.8f, -41.6f, -8, -29, -10.6f, 10, -13, 40, -21, 130, -36, 130, 16, -60, 9);
        // What faces the sun is one shape, so the beds know on which side of a fold they are.
        Path faces = new Path();
        faces.moveTo(-86, 8); faces.lineTo(-77, 4.8f); faces.lineTo(-66, 3); faces.lineTo(-59, -1); faces.lineTo(-48, -2.8f); faces.lineTo(-41.6f, -8); faces.lineTo(-29, -10.6f);
        faces.lineTo(-17, -12); faces.lineTo(-25, -4.4f); faces.lineTo(-23.4f, -.6f); faces.lineTo(-37, 9);
        faces.close();
        faces.moveTo(-3, -12); faces.lineTo(11, -13); faces.lineTo(4.4f, -4.6f); faces.lineTo(6.6f, -.4f); faces.lineTo(-7, 10); faces.lineTo(-15, 10); faces.lineTo(-8.4f, 0); faces.lineTo(-10, -3.6f);
        faces.close();
        shader(new LinearGradient(-60, 0, 14, 0, pale, Ui.mix(pale, rock, .42f), CLAMP));
        c.drawPath(faces, p);
        for (int side = 0; side < 2; side++) {
            c.save();
            if (side == 0) c.clipPath(faces); else c.clipOutPath(faces);
            if (side == 0) fill(cool, .55f); else fill(pale, .42f);
            for (int i = 0; i < BEDS.length; i += 4) {
                float x = BEDS[i], y = BEDS[i + 1] + 1.3f * side, len = BEDS[i + 2], high = BEDS[i + 3];
                polygon(c, x, y, x + len, y - .24f * len, x + len * .7f, y - .168f * len + high);
            }
            c.restore();
        }
        // The turf hangs over the edge.
        turf();
        begin(-31, -10.2f);
        path.quadTo(-18, -15, -8, -15); path.quadTo(8, -15, 14, -17.4f); path.quadTo(24, -19.4f, 34, -20); path.quadTo(48, -23, 72, -30); path.lineTo(130, -38);
        path.lineTo(130, -27); path.lineTo(40, -14); path.lineTo(-10, -9);
        finish(c);
        // The wet foot, with two stones that fell from above.
        fill(Ui.mix(rock, fore, .86f));
        begin(-86, 8);
        path.lineTo(-72, 6.4f); path.lineTo(-54, 6.8f); path.lineTo(-40, 5); path.lineTo(-26, 6.6f); path.lineTo(-8, 5.4f); path.lineTo(10, 6.6f); path.lineTo(26, 3.6f); path.lineTo(48, 3); path.lineTo(130, -6);
        path.lineTo(130, 20); path.lineTo(30, 14.6f); path.lineTo(-30, 10);
        finish(c);
        fill(pale, .8f);
        polygon(c, -47, 5.9f, -40, 5, -35.6f, 5.5f, -41, 7);
        polygon(c, -5, 5.6f, 0, 5.9f, -3, 7.2f, -9.4f, 6.8f);
    }
    /** x, y, length and thickness of the beds that show in the rock. */
    private static final float[] BEDS = {-70, 5.6f, 42, 1.1f, -46, 6, 30, .8f, -30, -4.6f, 26, .9f, -24, 4, 46, 1.2f, 4, 4.6f, 44, 1, 14, -5, 34, 1.3f, -12, 7, 20, .7f};
    private void turf() {
        shader(new LinearGradient(-20, 0, 60, 0, Ui.mix(Ui.mix(green, leaf, .75f), sun.edge, night ? .04f : .14f), Ui.mix(green, fore, .38f), CLAMP));
    }
    /** The edge of the turf again, in front of what stands on it: walls and trunks go into the ground. */
    private void brow(Canvas c) {
        // Shadows on the grass, all away from the sun.
        fill(Ui.mix(green, fore, .7f), .55f);
        polygon(c, 9, -11.6f, 9, -13, 15, -13.8f, 17, -12);
        begin(-31, -10.2f);
        path.quadTo(-20, -11.6f, -11, -11); path.quadTo(0, -9.2f, 9, -11.2f); path.quadTo(12, -14.6f, 18, -15.6f); path.quadTo(27, -16.4f, 34, -17); path.quadTo(50, -20.6f, 72, -26); path.lineTo(130, -34);
        path.lineTo(130, -26); path.quadTo(70, -19, 54, -15.4f); path.quadTo(45, -15.8f, 38, -12); path.quadTo(29, -13.4f, 22, -10.4f); path.quadTo(14, -10.8f, 9, -7.8f);
        path.quadTo(1, -8.8f, -6, -6.4f); path.quadTo(-12, -9, -19, -7.8f); path.quadTo(-24, -10, -31, -10.2f);
        path.close();
        fill(Ui.mix(rock, fore, .8f), .6f);
        c.translate(.5f, 1);
        c.drawPath(path, p);
        c.translate(-.5f, -1);
        turf();
        c.drawPath(path, p);
    }

    /** Hills, houses and rocks as the water sees them: upside down, the shore at the top. */
    void mirrored(Canvas c) {
        shader(new LinearGradient(0, 0, 0, line, new int[]{sun.sky[4], sun.sky[3], sun.sky[2], sun.sky[1]}, new float[]{0, .14f, .40f, 1}, CLAMP));
        c.drawRect(-60, 0, w + 60, line, p);
        if (!night) glow(c, sx, line - sy, radius * 4, sun.glow, .6f);
        c.save();
        c.translate(0, line);
        c.scale(1, -1);
        hills(c);
        c.restore();
        c.save();
        c.translate(0, line + 13 * scale);
        c.scale(1, -1);
        village(c);
        c.restore();
        c.save();
        c.translate(0, line + 5 * scale);
        c.scale(1, -1);
        lighthouse(c);
        c.restore();
    }
}
