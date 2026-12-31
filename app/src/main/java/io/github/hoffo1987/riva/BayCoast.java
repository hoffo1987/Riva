package io.github.hoffo1987.riva;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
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
        shader(new LinearGradient(0, 0, 0, line, sun.sky, new float[]{0, .36f, .62f, .86f, 1}, CLAMP));
        c.drawRect(-bleed, -bleed, w + bleed, line + bleed, p);
        if (sun.stars > 0) stars(c);
        glow(c, sx, sy, radius * 7.5f, sun.glow, night ? .34f : .62f);
        glow(c, sx, sy, radius * 3.1f, sun.glow, night ? .42f : .85f);
        if (night) moon(c);
        else {
            fill(sun.sun, .16f);
            c.drawCircle(sx, sy, radius * 1.62f, p);
            fill(sun.sun, .22f);
            c.drawCircle(sx, sy, radius * 1.26f, p);
            shader(new LinearGradient(sx, sy - radius, sx, sy + radius, new int[]{0xffffffff, sun.sun, sun.rim}, new float[]{0, .35f, 1}, CLAMP));
            c.drawCircle(sx, sy, radius, p);
        }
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
        for (float[] sea : new float[][]{{.26f, -.44f, .22f}, {.50f, -.16f, .15f}, {.20f, -.08f, .20f}, {.60f, .24f, .09f}, {-.34f, -.30f, .24f}, {-.52f, .06f, .16f}, {-.22f, .52f, .11f}, {.24f, .56f, .07f}}) {
            fill(0xffa79bc0, .22f);
            c.drawCircle(sea[0] * r * side, sea[1] * r, sea[2] * r, p);
        }
        c.restore();
        c.restore();
    }

    /** A fan of soft light around the origin. It turns very slowly behind the clouds and leaves the disc alone. */
    void rays(Canvas c, float reach) {
        int color = Ui.mix(sun.glow, 0xffffffff, .45f);
        float rim = radius * 1.26f / reach;
        shader(new RadialGradient(0, 0, reach, new int[]{color & 0xffffff, color & 0xffffff, Ui.alpha(color, .55f * sun.rays), Ui.alpha(color, .26f * sun.rays), color & 0xffffff},
                new float[]{0, rim, rim + .01f, .5f, .98f}, CLAMP));
        for (int i = 0; i < 17; i++) {
            float a = (i + .5f * seed(i)) * 2 * PI / 17, half = .035f + .085f * seed(i + 30);
            begin(0, 0);
            path.lineTo(reach * (float) Math.cos(a - half), reach * sin(a - half));
            path.lineTo(reach * (float) Math.cos(a + half), reach * sin(a + half));
            finish(c);
        }
    }

    void highClouds(Canvas c) {
        float air = line - inset;
        cirrus(c, w * .24f, line - air * .60f, 1.1f);
        cirrus(c, w * .80f, line - air * .66f, .9f);
        cloud(c, 3, w * .34f, line - air * .50f, .62f, .8f);
        cloud(c, 21, w * .60f, line - air * .41f, .40f, .6f);
        cloud(c, 11, w * 1.0f, line - air * .55f, .80f, .75f);
    }
    void lowClouds(Canvas c) {
        float air = line - inset;
        cloud(c, 5, w * .94f, line - air * .39f, 1.02f, 1);
        cloud(c, 8, w * .46f, line - air * .27f, .58f, .9f);
        cloud(c, 14, w * .10f, line - air * .36f, .96f, 1);
    }

    /** Streaks of ice, almost only light. */
    private void cirrus(Canvas c, float x, float y, float zoom) {
        for (int i = 0; i < 6; i++) {
            float at = x + (seed(i + 60) - .5f) * 96 * zoom, up = y + (i - 2.5f) * 4.2f * zoom, len = (30 + 46 * seed(i + 70)) * zoom;
            shader(new LinearGradient(at, up, at + len, up, new int[]{sun.lit & 0xffffff, Ui.alpha(sun.lit, night ? .16f : .5f), sun.lit & 0xffffff}, null, CLAMP));
            begin(at, up);
            path.quadTo(at + len * .45f, up - 3.4f * zoom, at + len, up - 5 * zoom);
            path.quadTo(at + len * .5f, up - .6f * zoom, at, up);
            finish(c);
        }
    }

    /** Heaped puffs over a flat base, in three tones: every one moves a little further toward the sun. */
    private void cloud(Canvas c, int seed, float x, float y, float zoom, float solid) {
        float dx = Math.signum(sx - x) * Math.min(1, Math.abs(sx - x) / 60), high = clamp(1 - sun.y * 1.5f), squash = night ? .62f : mix(.56f, .92f, high);
        Path whole = heap(seed, 0, 0, 1), body = heap(seed, dx * 3.4f, -2.6f - 1.6f * high, .97f), lit = heap(seed, dx * 8, -6 - 3 * high, .86f);
        c.save();
        c.translate(x, y);
        c.scale(zoom, zoom * squash);
        c.saveLayerAlpha(-80, -56, 80, 8, Math.round(255 * (night ? .72f : .97f) * solid));
        shader(new LinearGradient(0, -34, 0, 0, sun.shade, Ui.mix(sun.shade, sun.sky[4], night ? .1f : .45f), CLAMP));
        c.drawPath(whole, p);
        c.clipPath(whole);
        shader(new LinearGradient(0, -34, 0, 1, Ui.mix(sun.body, sun.lit, .3f), Ui.mix(sun.body, sun.shade, .5f), CLAMP));
        c.drawPath(body, p);
        shader(new LinearGradient(0, -38, 0, -5, new int[]{sun.lit, sun.lit, Ui.alpha(sun.lit, 0)}, new float[]{0, .3f, 1}, CLAMP));
        c.drawPath(lit, p);
        c.restore();
        c.restore();
    }
    private Path heap(int seed, float dx, float dy, float grow) {
        Path all = new Path(), one = new Path();
        all.addRoundRect(-48 + dx, -7 + dy, 48 + dx, dy, 3.5f, 3.5f, Path.Direction.CW);
        float lean = seed(seed) * .5f - .25f;
        for (int i = 0; i < 11; i++) {
            float f = i / 5f - 1, hump = (float) Math.exp(-3.2f * (f - lean) * (f - lean)), r = (4 + 10.5f * hump * (.7f + .55f * seed(seed * 17 + i))) * grow;
            one.rewind();
            one.addCircle(52 * f + 5 * (seed(seed * 5 + i) - .5f) + dx, -r * .55f - 13 * hump * seed(seed * 9 + i) + dy, r, Path.Direction.CW);
            all.op(one, Path.Op.UNION);
        }
        one.rewind();
        one.addRect(-200, dy, 200, 90, Path.Direction.CW);
        all.op(one, Path.Op.DIFFERENCE);
        return all;
    }

    // Hills

    /** From the ridge in the haze to the headlands, each one nearer, darker and more definite. */
    void hills(Canvas c) {
        c.save();
        c.translate(0, line);
        float k = w / 384;
        c.scale(k, scale);
        int air = Ui.mix(sun.sky[4], sun.haze, .35f);
        range(c, k, Ui.mix(ridge, air, .66f), Ui.mix(ridge, air, .90f), .35f, true, -40, 0, -40, -56, -8, -52, 18, -47, 49, -52, 66, -43, 88, -46, 116, -34, 136, -38, 150, -50, 165, -58, 178, -49, 186, -51,
                208, -36, 228, -27, 244, -29, 256, -17, 276, -19, 297, -31, 317, -39, 338, -36, 360, -46, 392, -57, 424, -52, 424, 0);
        range(c, k, Ui.mix(ridge, air, .40f), Ui.mix(ridge, air, .74f), .5f, true, -40, 0, -40, -66, -10, -69, 21, -61, 44, -56, 62, -58, 80, -47, 96, -49, 118, -39, 134, -31, 150, -36, 164, -32, 178, -22,
                196, -24, 222, -9, 250, -6, 282, 0);
        range(c, k, Ui.mix(ridge, rock, .22f), Ui.mix(ridge, air, .52f), .7f, true, 424, 0, 424, -78, 396, -71, 378, -60, 362, -58, 348, -57, 330, -41, 315, -29, 300, -26, 287, -17, 262, -12, 240, -5, 214, 0);
        haze(c, .5f);
        range(c, k, Ui.mix(ridge, rock, .42f), Ui.mix(ridge, air, .34f), .6f, true, -40, 0, -40, -50, -6, -52, 27, -45, 46, -48, 63, -43, 79, -33, 98, -34, 118, -28, 136, -19, 160, -18, 185, -8, 206, -5, 238, 0);
        range(c, k, Ui.mix(ridge, rock, .72f), Ui.mix(rock, air, .28f), .8f, true, 424, 0, 424, -56, 398, -57, 378, -51, 364, -49, 350, -37, 328, -33, 316, -25, 293, -13, 268, -9, 246, 0);
        haze(c, .7f);
        range(c, k, Ui.mix(rock, ridge, .12f), Ui.mix(rock, air, .16f), .55f, false, -40, 0, -40, -72, -8, -66, 8, -58, 20, -59, 37, -49, 55, -35, 77, -31, 97, -22, 108, -22, 130, -12, 146, -10, 164, -4, 192, 1);
        range(c, k, Ui.mix(rock, fore, .40f), Ui.mix(rock, fore, .1f), .8f, false, 424, 0, 424, -53, 404, -47, 384, -38, 360, -32, 343, -29, 328, -14, 313, -11, 290, -4, 268, 1);
        c.restore();
    }
    private void range(Canvas c, float k, int top, int bottom, float rim, boolean soft, float... xy) {
        float peak = 0;
        for (int i = 1; i < xy.length; i += 2) peak = Math.min(peak, xy[i]);
        if (soft) curve(xy);
        else {
            begin(xy[0], xy[1]);
            for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
        }
        path.close();
        shader(new LinearGradient(0, peak, 0, 0, new int[]{top, Ui.mix(top, bottom, .3f), bottom}, new float[]{0, .4f, 1}, CLAMP));
        c.drawPath(path, p);
        c.save();
        c.clipPath(path);
        // Slopes that face the sun, then the ridge itself catching the light.
        float at = sx / k, up = (sy - line) / scale, crest = rim * (night ? .5f : .9f);
        for (int i = 2; i < xy.length - 4; i += 2) {
            float x = xy[i], y = xy[i + 1], endX = xy[i + 2], endY = xy[i + 3], middle = (x + endX) / 2, high = Math.min(y, endY);
            boolean left = middle < at;
            float slope = (endY - y) * Math.signum(endX - x) * (left ? 1 : -1), near = 1 - Math.min(1, Math.abs(middle - at) / 270);
            if (slope <= 1 || near <= 0) continue;
            shader(new LinearGradient(0, high, 0, Math.max(y, endY) + 20, Ui.alpha(sun.edge, .5f * near * rim * (night ? .5f : 1)), sun.edge & 0xffffff, CLAMP));
            Path face = new Path();
            face.moveTo(x, y - 3);
            face.lineTo(endX, endY - 3);
            face.lineTo(endX + (left ? -8 : 8), 2);
            face.lineTo(x + (left ? -17 : 17), 2);
            face.close();
            c.drawPath(face, p);
        }
        shader(new RadialGradient(at, up, 270, new int[]{Ui.alpha(sun.edge, crest), Ui.alpha(sun.edge, crest * .4f), sun.edge & 0xffffff}, new float[]{0, .4f, 1}, CLAMP));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.3f);
        c.drawPath(path, p);
        c.restore();
    }
    /** Air that settles between one hill and the next. */
    private void haze(Canvas c, float much) {
        int air = Ui.mix(sun.sky[4], sun.lit, .3f);
        shader(new LinearGradient(0, -30, 0, 1, air & 0xffffff, Ui.alpha(air, much * (.22f + .5f * sun.mist)), CLAMP));
        c.drawRect(-40, -30, 424, 1, p);
    }

    // Village

    void village(Canvas c) {
        lit = 0;
        c.save();
        c.translate(0, line);
        c.scale(scale, scale);
        shader(new LinearGradient(0, -55, 40, 16, Ui.mix(green, leaf, .35f), Ui.mix(green, fore, .55f), CLAMP));
        polygon(c, -32, 16, -32, -53, 18, -50, 37, -39, 64, -32, 82, -23, 98, -16, 112, -6, 135, 2, 162, 5, 158, 9, 65, 11);
        for (int i = 0; i < 15; i++) cypress(c, -4 + 8.1f * i, -46 + i * 3.9f, 8 + i * 13 % 16);
        home(c, -7, -34, 19, 23, 1, 2); home(c, 13, -29, 22, 18, 0, 1); home(c, 30, -25, 18, 15, 2, 0);
        home(c, 54, -20, 12, 16, 3, 1); home(c, 66, -16, 14, 10, 4, 0);
        cypress(c, 58, -20, 27); cypress(c, 85, -12, 22);
        church(c);
        home(c, -8, -16, 25, 24, 2, 1); home(c, 14, -13, 15, 20, 3, 2); home(c, 28, -11, 19, 17, 1, 1);
        home(c, 46, -12, 17, 20, 0, 2); home(c, 63, -7, 15, 12, 4, 1); home(c, 80, -5, 13, 11, 0, 0);
        home(c, 92, -2, 10, 9, 3, 0);
        cypress(c, 23, -9, 24); cypress(c, 56, -8, 14); cypress(c, 73, -3, 19);
        bush(c, 10, -10, 6); bush(c, 44, -8, 5); bush(c, 79, -2, 5);
        shader(new LinearGradient(0, -25, 0, 10, Ui.mix(green, fore, .35f), fore, CLAMP));
        polygon(c, -33, -25, 0, -22, 27, -16, 47, -11, 62, -13, 89, -8, 118, -4, 128, 3, 155, 5, 124, 10, 64, 9, -33, 17);
        home(c, 6, 0, 20, 14, 3, 1); home(c, 28, 2, 17, 12, 2, 0); home(c, 52, 1, 18, 11, 1, 1);
        home(c, 73, 3, 13, 8, 2, 0); home(c, 90, 3, 13, 8, 4, 0);
        awning(c, 30, -3.2f, 12); awning(c, 55, -3.4f, 11); awning(c, 75, -1.8f, 9);
        quay(c);
        pine(c);
        c.restore();
    }

    /** Limestone bell tower with a glazed dome and a clock. */
    private void church(Canvas c) {
        int stone = tone(0xffffe0b0), dark = Ui.mix(stone, tone(0xffa7667c), .55f);
        shader(new LinearGradient(40, 0, 51.5f, 0, new int[]{dark, Ui.mix(stone, dark, .7f), stone, Ui.mix(stone, sun.edge, .5f)}, new float[]{0, .36f, .44f, 1}, CLAMP));
        c.drawRect(40, -54, 51, -13, p);
        fill(rock);
        c.drawRect(39, -54.6f, 52, -52.6f, p);
        c.drawRect(39, -42, 52, -40.6f, p);
        fill(sun.edge, .8f);
        c.drawRect(45, -54.6f, 52, -54, p);
        c.drawRect(45, -42, 52, -41.5f, p);
        fill(night ? 0xffffc26b : tone(0xff5d414c));
        c.drawRoundRect(44.6f, -51, 48.8f, -44, 2.1f, 2.1f, p);
        c.drawRect(44.6f, -47, 48.8f, -44, p);
        fill(tone(0xffb98a4a));
        begin(45.4f, -44.8f);
        path.quadTo(45.7f, -48.6f, 46.7f, -48.8f);
        path.quadTo(47.7f, -48.6f, 48, -44.8f);
        finish(c);
        shader(new LinearGradient(40, 0, 51, 0, new int[]{tone(0xff1d5668), tone(0xff3f978f), tone(0xff8fd0b4)}, null, CLAMP));
        begin(40, -54.6f);
        path.quadTo(40, -61, 45.5f, -65);
        path.quadTo(51, -61, 51, -54.6f);
        finish(c);
        begin(46.6f, -64);
        path.quadTo(50.4f, -61, 50.6f, -55);
        stroke(c, .7f, Ui.alpha(sun.edge, .9f));
        fill(sun.edge);
        c.drawRect(45.1f, -70, 45.9f, -64, p);
        c.drawRect(43.8f, -68.6f, 47.2f, -67.8f, p);
        fill(night ? 0xffffe7ad : 0xfffff8dd);
        c.drawCircle(47, -36, 2.3f, p);
        line(c, 47, -36, 47, -37.6f, .5f, fore);
        line(c, 47, -36, 48, -35.4f, .5f, fore);
    }

    private void quay(Canvas c) {
        int stone = tone(0xffd49a80), pale = Ui.mix(stone, sun.edge, .5f);
        shader(new LinearGradient(0, -2, 0, 13, stone, Ui.mix(stone, fore, .45f), CLAMP));
        polygon(c, 0, -2, 70, 1, 93, 4, 126, 4, 125, 8, 90, 10, 0, 13);
        fill(pale);
        polygon(c, 0, -2.4f, 70, .6f, 93, 3.5f, 127, 3.5f, 127, 4.7f, 93, 4.8f, 70, 2, 0, -.6f);
        for (int i = 0; i < 9; i++) {
            float x = 34 + 8.4f * i;
            fill(fore);
            c.drawRoundRect(x, 4.4f, x + 5.4f, 14, 2.7f, 2.7f, p);
            begin(x + .4f, 7);
            path.quadTo(x + 2.7f, 2.9f, x + 5, 7);
            stroke(c, .5f, Ui.alpha(pale, .75f));
        }
        // Lanterns along the walk.
        for (int i = 0; i < 4; i++) {
            float x = 41 + 25 * i, y = i == 0 ? -.4f : i == 1 ? 1 : 4;
            line(c, x, y, x, y - 7, .55f, fore);
            fill(night ? 0xffffdf95 : tone(0xfffff2d0));
            c.drawCircle(x, y - 7.6f, 1.05f, p);
            if (night) glow(c, x, y - 7.6f, 7, 0xffffb95a, .55f);
        }
        boat(c, 101, 9.5f, 0xffef6a4c); boat(c, 113, 8.4f, 0xff3f8fb0); boat(c, 124, 9.8f, 0xfff4c35f);
        fill(fore);
        polygon(c, -30, -24, -1, -21, 23, -5, 40, 5, 52, 8, 62, 13, 74, 16, 56, 18, 41, 21, -30, 27);
        shader(new LinearGradient(0, 0, 14, 22, Ui.mix(rock, sun.edge, .16f), Ui.mix(rock, fore, .5f), CLAMP));
        polygon(c, -27, 1, 20, 2, 28, 9, 48, 13, 53, 19, 15, 18, -27, 23);
        fill(Ui.mix(tone(0xffc98d86), sun.edge, .3f));
        polygon(c, 6, 1, 20, 2, 27, 9, 48, 13, 53, 19, 46, 16.6f, 24, 12, 18, 5);
        jetty(c);
    }
    /** Where the boats are going. */
    private void jetty(Canvas c) {
        int wood = tone(0xffb77a5c), dark = Ui.mix(wood, fore, .6f);
        for (int i = 0; i < 6; i++) line(c, -20 + i * 13.5f, 20 + i * .7f, -20 + i * 13.5f, 32 + i * .7f, 1.7f, dark);
        shader(new LinearGradient(-32, 0, 52, 0, dark, wood, CLAMP));
        polygon(c, -34, 20, 50, 23.6f, 52, 26, -34, 23.6f);
        fill(dark);
        polygon(c, -34, 23.6f, 52, 26, 52, 27.4f, -34, 25.4f);
        for (int i = 0; i < 17; i++) line(c, -30 + i * 4.9f, 20.6f + i * .2f, -30.4f + i * 4.9f, 23.4f + i * .16f, .3f, Ui.alpha(fore, .5f));
        fill(sun.edge, .7f);
        polygon(c, 8, 21.6f, 50, 23.4f, 50, 24, 8, 22.2f);
        line(c, 48, 24, 48, 15, 1.2f, dark);
        fill(night ? 0xffffe3a0 : tone(0xfffff0c8));
        c.drawCircle(48, 13.8f, 1.7f, p);
        if (night) glow(c, 48, 13.8f, 13, 0xffffb95a, .6f);
        line(c, 46.6f, 15.3f, 49.4f, 15.3f, .7f, dark);
    }
    private void boat(Canvas c, float x, float y, int color) {
        fill(tone(color));
        begin(x - 5, y - 1.6f);
        path.quadTo(x, y - .7f, x + 5.4f, y - 2.2f);
        path.quadTo(x + 4, y + 1.2f, x, y + 1.2f);
        path.quadTo(x - 4, y + 1.2f, x - 5, y - 1.6f);
        finish(c);
        begin(x - 5, y - 1.6f);
        path.quadTo(x, y - .7f, x + 5.4f, y - 2.2f);
        stroke(c, .6f, Ui.mix(tone(0xfffff6df), sun.edge, .4f));
        line(c, x - .6f, y - 1.2f, x - .6f, y - 9, .45f, tone(0xff6a4a4a));
    }

    /** A wind-shaped maritime pine frames the terraces. */
    private void pine(Canvas c) {
        fill(fore);
        begin(-13, 10); path.quadTo(5, -33, 6, -74); path.lineTo(10, -71);
        path.quadTo(11, -44, 25, -36); path.quadTo(14, -38, 9, -56); path.lineTo(4, 5); finish(c);
        begin(6, -49); path.quadTo(24, -62, 26, -76); path.lineTo(30, -75);
        path.quadTo(22, -56, 6, -43); finish(c);
        begin(4, 2); path.quadTo(9.4f, -40, 9.2f, -70);
        stroke(c, .9f, Ui.alpha(sun.edge, night ? .28f : .5f));
        // Flat cushions of needles, one over the other: shade below, sun above.
        float[][] pads = {{-14, -67, 15, 5.5f}, {24, -71, 17, 6}, {4, -74, 19, 7}, {-6, -80, 14, 5.5f}, {33, -77, 14, 5}, {15, -83, 17, 7}, {26, -86, 10, 4}};
        for (int i = 0; i < pads.length; i++) {
            float x = pads[i][0], y = pads[i][1], a = pads[i][2], b = pads[i][3];
            Path pad = new Path();
            pad.moveTo(x - a, y + b * .35f);
            pad.cubicTo(x - a * .98f, y - b * .7f, x - a * .4f, y - b * 1.25f, x, y - b);
            pad.cubicTo(x + a * .45f, y - b * 1.3f, x + a * .96f, y - b * .6f, x + a, y + b * .25f);
            pad.quadTo(x + a * .5f, y + b * .5f, x + a * .1f, y + b * .72f);
            pad.quadTo(x - a * .55f, y + b * .66f, x - a, y + b * .35f);
            pad.close();
            shader(new LinearGradient(x - a * .2f, y - b * 1.1f, x - a * .05f, y + b * .7f,
                    new int[]{Ui.mix(leaf, sun.edge, .22f), Ui.mix(green, leaf, .35f), Ui.mix(green, fore, .72f)}, new float[]{0, .4f, 1}, CLAMP));
            c.drawPath(pad, p);
            c.save();
            c.clipPath(pad);
            for (int n = 0; n < 9; n++) {
                float f = seed(i * 20 + n), xx = x - a * .8f + a * 1.7f * f;
                fill(Ui.mix(leaf, sun.edge, .35f), .20f + .4f * f);
                dash(c, xx, y - b * (.75f - .7f * seed(i * 31 + n)), 5.5f, 1.1f);
            }
            p.setStrokeWidth(1.1f);
            shader(new LinearGradient(x, 0, x + a, 0, sun.edge & 0xffffff, Ui.alpha(sun.edge, night ? .5f : .85f), CLAMP));
            p.setStyle(Paint.Style.STROKE);
            c.drawPath(pad, p);
            c.restore();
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
    private void awning(Canvas c, float x, float y, float a) {
        int stripes = Math.round(a / 2);
        for (int i = 0; i < stripes; i++) {
            fill(tone(i % 2 == 0 ? 0xfff3694b : 0xfffff4de));
            polygon(c, x + i * 2, y, x + i * 2 + 2, y, x + i * 2 + 1.7f, y + 2.6f, x + i * 2 - .3f, y + 2.6f);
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
        int white = tone(0xfffffaeb), red = tone(0xffee5a42), dark = tone(0xffa77896);
        int[] round = {Ui.mix(white, sun.edge, .3f), white, Ui.mix(white, dark, .45f), Ui.mix(white, dark, .8f)}, band = {Ui.mix(red, 0xffffb48a, .3f), red, Ui.mix(red, fore, .3f), Ui.mix(red, fore, .5f)};
        float[] at = {0, .3f, .72f, 1};
        shader(new LinearGradient(-7, 0, 7, 0, round, at, CLAMP));
        polygon(c, -5, -47, 5, -47, 8, -12, -8, -12);
        shader(new LinearGradient(-7, 0, 7, 0, band, at, CLAMP));
        for (int i = 0; i < 2; i++) {
            float y = i == 0 ? -39.4f : -26, half = i == 0 ? 5.65f : 6.8f;
            begin(-half, y); path.quadTo(0, y + 1.6f, half, y); path.lineTo(half + .55f, y + 6.6f);
            path.quadTo(0, y + 8.4f, -half - .55f, y + 6.6f); finish(c);
        }
        fill(night ? 0xffffd27a : fore);
        c.drawRoundRect(-1.2f, -31.4f, 1.2f, -27.6f, 1.2f, 1.2f, p);
        c.drawRoundRect(-1.4f, -18.6f, 1.4f, -12, 1.4f, 1.4f, p);
        fill(fore);
        c.drawRect(-6, -57, 6, -47, p);
        polygon(c, -8.6f, -48.4f, 8.6f, -48.4f, 6.4f, -45.4f, -6.4f, -45.4f);
        shader(new LinearGradient(0, -55.6f, 0, -48.6f, night ? 0xfffff6cf : tone(0xffcfeaf2), night ? 0xffffc860 : tone(0xffffd68a), CLAMP));
        c.drawRect(-4.6f, -55.6f, 4.6f, -48.6f, p);
        fill(fore);
        for (int i = -1; i < 2; i++) c.drawRect(i * 2.4f - .25f, -56, i * 2.4f + .25f, -48, p);
        for (int i = 0; i < 6; i++) line(c, -8 + i * 3.2f, -51.6f, -8 + i * 3.2f, -48, .4f, fore);
        line(c, -8.4f, -51.6f, 8.4f, -51.6f, .6f, fore);
        shader(new LinearGradient(-8, 0, 8, 0, Ui.mix(red, sun.edge, .35f), Ui.mix(red, fore, .45f), CLAMP));
        begin(-8, -56.6f); path.quadTo(-6, -62.4f, 0, -63.6f); path.quadTo(6, -62.4f, 8, -56.6f); finish(c);
        line(c, 0, -63, 0, -69, .8f, fore);
        fill(Ui.mix(0xffffd68a, sun.edge, .5f));
        c.drawCircle(0, -65, 1.1f, p);
        home(c, 10, -16, 15, 10, 2, 1);
        cypress(c, 31, -16, 21); cypress(c, 38, -24, 22); cypress(c, 45, -23, 15);
        shader(new LinearGradient(-60, 0, 60, 10, Ui.mix(rock, sun.edge, .1f), Ui.mix(rock, fore, .55f), CLAMP));
        polygon(c, -79, 6, -60, 2, -48, 0, -29, -10, -15, -13, 0, -18, 24, -19, 40, -28, 111, -32, 114, 10);
        fill(Ui.mix(tone(0xffc98a88), sun.edge, night ? .12f : .34f));
        polygon(c, -69, 6, -47, -1, -29, -10, -15, -13, 7, -18, -9, -11, -20, -10, -33, -5, -52, 3);
        shader(new LinearGradient(0, -32, 0, -12, Ui.mix(green, leaf, .5f), Ui.mix(green, fore, .4f), CLAMP));
        polygon(c, -34, -10, -24, -16, -7, -19, 14, -19, 27, -23, 41, -31, 75, -32, 59, -27, 14, -15);
        shader(new LinearGradient(0, -20, 0, 14, Ui.mix(fore, rock, .3f), fore, CLAMP));
        polygon(c, -62, 8, -41, 3, -28, 5, -21, -1, -4, -1, 9, -10, 21, -9, 29, -17, 44, -20, 136, -21, 133, 19, 43, 17, 35, 13, 21, 14, 7, 9, -12, 8, -19, 9);
        fill(Ui.mix(rock, sun.edge, night ? .1f : .28f), .85f);
        polygon(c, -21, 4, 9, -10, 22, -9, 6, -6, -2, 1, -14, 2);
        polygon(c, 24, -4, 34, -12, 52, -14, 40, -9, 33, -3);
        if (night) glow(c, 0, -52, 16, 0xffffd27a, .5f);
        c.restore();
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
