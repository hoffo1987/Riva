package io.github.hoffo1987.riva;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RenderNode;
import android.graphics.Shader;

/**
 * The hand behind the illustrated states: one light, one palette, and the things seen on the same small Riviera
 * as the bay. x is 0 in the middle of the picture and y runs from 0 to 200, whatever the size of the view.
 */
abstract class Vista {
    static final float HIGH = 200;
    static final float PI = (float) Math.PI;
    static final Shader.TileMode CLAMP = Shader.TileMode.CLAMP;
    /** Drawn beyond the edges, for the parts that drift. */
    private static final int BLEED = 8;
    private static final float[] STOPS = {0, .34f, .62f, .86f, 1};

    /**
     * The light of a picture: what glows, the haze on the horizon, clouds in the light and in the shade, the land far
     * away, the sea and how much of it comes from there, then the sky from the top to the horizon. The last four
     * belong to the dark theme.
     */
    enum Hour {
        DAWN(0xffffefc2, 0xffffe3d0, 0xfffff6ea, 0xffeab8cf, 0xffa488b4, 0xff74bfd0, .56f, 0xffbcd3f2, 0xffd3d6f2, 0xfff4d2de, 0xffffd1bf, 0xffffeac8),
        /** No wind and no color yet. */
        MIST(0xfffff4d6, 0xfff3ecdc, 0xfffffbf0, 0xffcfd9e0, 0xff86a6b8, 0xff7fc4c8, .66f, 0xffa9d3df, 0xffc6e4e4, 0xffe6efe2, 0xfffaf0dc, 0xffffe8cc),
        DAY(0xfffff6d2, 0xffe2f2ee, 0xfffffaf0, 0xffa9cfe6, 0xff6d8fbd, 0xff4fbcd4, .62f, 0xff4fabe4, 0xff7dc4ee, 0xffb0def0, 0xffd8f0ee, 0xfffff4d8),
        NOON(0xfffff8d8, 0xffeaf6e6, 0xfffffdf4, 0xffa6d8d6, 0xff5f9fae, 0xff35b9b6, .70f, 0xff57c3cc, 0xff86d8d6, 0xffbcebde, 0xffe4f5e0, 0xfffff4d2),
        GOLD(0xffffbf70, 0xffffd5b0, 0xfffff1dc, 0xffd99bb6, 0xff8d6a9c, 0xff5fb0c8, .46f, 0xffa9b6ee, 0xffbfb2ea, 0xffefafc2, 0xffffa787, 0xffffd592),
        ROSE(0xffffc894, 0xffffd6c4, 0xfffff0e6, 0xffe39bb4, 0xffa0709e, 0xff66a6c4, .46f, 0xffb4c2f2, 0xffd6bcec, 0xfff7b9cc, 0xffffb3a2, 0xffffdaa8),
        AMBER(0xffffd37e, 0xffffd79a, 0xffffe6b4, 0xffe07c5e, 0xffa8566a, 0xff4d9fb4, .40f, 0xffe48a7c, 0xfff59b6e, 0xffffae5e, 0xffffc468, 0xffffe09a),
        LAGOON(0xffffd894, 0xfff7e2b4, 0xfffff3d6, 0xff8cbcb4, 0xff4f8592, 0xff2fa79e, .74f, 0xff74c4c4, 0xff9cd6c6, 0xffcfe4bc, 0xfff6e0a6, 0xffffca86),
        LEMON(0xfffff0a8, 0xfffff0c2, 0xfffffbe2, 0xffc9d3a4, 0xff7f9c8c, 0xff58b5b0, .62f, 0xffaedfd8, 0xffcdead0, 0xffeef0c0, 0xffffeaa4, 0xffffdc92),
        VIOLET(0xffffb48c, 0xffe9a3b4, 0xffd9a8cc, 0xff8467ac, 0xff5f4c8c, 0xff5479b4, .46f, 0xff4f56a6, 0xff7466b6, 0xffa679bb, 0xffe392ab, 0xffffbb92),
        DUSK(0xffb7b2ff, 0xffa677a5, 0xff5a4f88, 0xff322f66, 0xff4a4580, 0xff273f75, .74f, 0xff131a3b, 0xff212e64, 0xff514782, 0xff91618e, 0xffed997e),
        NIGHT(0xffa9c4ff, 0xff5f5f95, 0xff343f78, 0xff1b2454, 0xff2a3468, 0xff273f75, .74f, 0xff0c1230, 0xff141e4c, 0xff263267, 0xff474882, 0xff80658f),
        EMBER(0xffffb38a, 0xffb0606a, 0xff6a3a66, 0xff3a2352, 0xff47305e, 0xff313a6e, .74f, 0xff171434, 0xff2c1f4c, 0xff5b2f5e, 0xff9c4c5e, 0xfff0915f),
        DEEP(0xffa6f0e2, 0xff5d9a9c, 0xff2a5e72, 0xff133a50, 0xff1f4a60, 0xff1c5a6c, .76f, 0xff081b2e, 0xff0c2c42, 0xff154a5c, 0xff2f6f76, 0xff88a890);

        final int glow, haze, cloud, shade, land, sea;
        final float much;
        final int[] sky;
        Hour(int glow, int haze, int cloud, int shade, int land, int sea, float much, int... sky) {
            this.glow = glow;
            this.haze = haze;
            this.cloud = cloud;
            this.shade = shade;
            this.land = land;
            this.sea = sea;
            this.much = much;
            this.sky = sky;
        }
    }

    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    final Path q = new Path();
    final Hour hour;
    final boolean night;
    /** Sea from the haze to the foreground, stone and leaves, and the warm light on them. */
    final int haze, water, deep, fore, rock, leaf, light, accent;
    /** Half of the width in view, in units. */
    float half = 160;
    /** In a small round or square view: only the subject, and what makes it understood. */
    boolean tiny;
    /** Where the light is. The sky sets it, and everything drawn after it turns its bright side there. */
    float sun = 1000;
    private final Paint smooth = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private RenderNode[] sheets = {};
    private float scale = 1;

    Vista(Ui u, Hour day, Hour dark) {
        hour = u.dark ? dark : day;
        night = u.dark;
        accent = Ui.neutrals(u.a, u.palette, false).accent;
        // A warm accent, from Corallo or from the wallpaper, would turn the sea to mud: it only gets a breath of it.
        int marine = Ui.mix(0xff14629c, accent, Color.red(accent) > Color.blue(accent) ? .15f : .39f);
        water = Ui.mix(marine, hour.sea, hour.much);
        deep = Ui.mix(marine, 0xff121c4e, night ? .84f : .50f);
        haze = hour.haze;
        fore = night ? 0xff0e1938 : 0xff152953;
        rock = night ? 0xff2b3260 : 0xff4b5786;
        leaf = night ? 0xff1a3150 : 0xff2f6a6e;
        light = night ? 0xffffca65 : 0xffffe0aa;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
    }

    /** One moment. t in seconds, touch from 0 to 1 after a tap and 1 at rest. Nothing is allocated here. */
    abstract void play(Canvas c, float t, float touch);
    /** One of the parts that never change, recorded once and then only composited. */
    abstract void draw(Canvas c, int sheet);
    /** Seconds of a story that runs once, or 0 for a scene that only breathes. */
    float story() { return 0; }
    /** Center of the view on the picture, and how much of it is seen from top to bottom. The width follows. */
    float[] whole(int w, int h) { return new float[]{0, HIGH / 2, HIGH}; }
    /** Where the subject is, for the round size: center, and how much of the picture is in view. */
    float[] close() { return new float[]{0, 110, 128}; }

    // Sheets

    void size(float half, float scale) {
        release();
        this.half = half;
        tiny = half < 110;
        this.scale = scale;
    }
    void release() {
        for (RenderNode n : sheets) if (n != null) n.discardDisplayList();
        sheets = new RenderNode[0];
    }
    final void sheet(Canvas c, int index) { sheet(c, index, -half - BLEED, -BLEED, half + BLEED, HIGH + BLEED); }
    /** With the box that holds it, for a part that moves by itself. */
    final void sheet(Canvas c, int index, float l, float t, float r, float b) {
        if (!c.isHardwareAccelerated()) { draw(c, index); return; }
        if (index >= sheets.length) sheets = java.util.Arrays.copyOf(sheets, index + 1);
        int x = (int) Math.floor(l * scale), y = (int) Math.floor(t * scale);
        RenderNode n = sheets[index];
        if (n == null || !n.hasDisplayList()) {
            sheets[index] = n = new RenderNode("scene");
            n.setUseCompositingLayer(true, smooth);
            n.setPosition(0, 0, (int) Math.ceil(r * scale) - x, (int) Math.ceil(b * scale) - y);
            Canvas on = n.beginRecording();
            try {
                on.translate(-x, -y);
                on.scale(scale, scale);
                draw(on, index);
            } finally { n.endRecording(); }
        }
        c.save();
        c.translate(x / scale, y / scale);
        c.scale(1 / scale, 1 / scale);
        c.drawRenderNode(n);
        c.restore();
    }

    // Movement

    static float sin(float r) { return (float) Math.sin(r); }
    /** 0 at both ends of the touch, 1 in the middle, soft at both ends. */
    static float swell(float touch) { float s = sin(PI * touch); return s * s; }
    /** A shake that dies out while the touch runs. */
    static float shake(float touch, float turns) { return touch >= 1 ? 0 : (1 - touch) * (1 - touch) * sin(touch * turns * 2 * PI); }
    static float ease(float f) { f = Math.max(0, Math.min(1, f)); return f * f * (3 - 2 * f); }

    // Color

    int by(int day, int dark) { return night ? dark : day; }
    /** 1 when the light comes from the right of a place, -1 when it comes from the left. */
    float side(float x) { return sun >= x ? 1 : -1; }
    /** The middle tone of a thing, and the cool one where the light does not reach. */
    int dim(int tint, float much) { return Ui.mix(tint, by(0xff54306e, 0xff10143c), much); }
    /** The same thing by moonlight. left is how much of its own color a lamp nearby keeps, up to 1. */
    int lit(int day) { return lit(day, .2f); }
    int lit(int day, float left) {
        if (!night) return day;
        int cold = Color.rgb(Color.red(day) * 90 / 255, Color.green(day) * 104 / 255, 38 + Color.blue(day) * 140 / 255);
        return Ui.mix(cold, day, left);
    }

    // Sky and sea

    void sky(Canvas c, float line, float sx, float sy, float r) {
        sun = sx;
        shader(new LinearGradient(0, 0, 0, line, hour.sky, STOPS, CLAMP));
        c.drawRect(-half - BLEED, -BLEED, half + BLEED, line + 1, p);
        shader(new RadialGradient(sx, sy, r * 5.2f, new int[]{hour.glow, hour.glow & 0xffffff | 0x74000000, hour.glow & 0xffffff | 0x20000000, hour.glow & 0xffffff}, new float[]{0, .3f, .62f, 1}, CLAMP));
        p.setAlpha(night ? 105 : 235);
        c.drawRect(-half - BLEED, -BLEED, half + BLEED, line + 1, p);
        if (night) for (int i = 0; i < 52; i++) {
            // Fewer and fewer towards the horizon, and a few larger than the others.
            float f = (i * i * 11 % 257) / 257f, x = -half + (i * 137 % 241) / 241f * half * 2, y = 4 + (line - 24) * f * f;
            if ((x - sx) * (x - sx) + (y - sy) * (y - sy) < 5 * r * r) continue;
            fill(i % 5 == 0 ? 0xf0fff2cc : 0xffd9e6ff);
            p.setAlpha((int) ((i % 7 == 0 ? 240 : 120 + i * 53 % 70) * (1 - .6f * f)));
            c.drawCircle(x, y, i % 11 == 0 ? 1.05f : .4f + i % 4 * .13f, p);
        }
        if (!night) {
            shader(new LinearGradient(0, sy - r, 0, sy + r, 0xfffffef0, Ui.mix(0xffffe9a4, hour.glow, .55f), CLAMP));
            c.drawCircle(sx, sy, r, p);
            return;
        }
        // The dark of the moon is only just there.
        fill(0x1ce6ecff);
        c.drawCircle(sx, sy, r, p);
        shader(new LinearGradient(sx + r * .6f, sy - r, sx - r * .6f, sy + r, 0xffffffff, 0xffffe8c4, CLAMP));
        q.rewind();
        q.arcTo(sx - r, sy - r, sx + r, sy + r, 12.9f, 226.2f, true);
        float ix = sx + .42f * r * .643f, iy = sy - .42f * r * .766f, in = .92f * r;
        q.arcTo(ix - in, iy - in, ix + in, iy + in, 218.3f, -176.6f, false);
        end(c);
    }

    /** From the horizon down to a depth, with the light of the sun lying on it. */
    void sea(Canvas c, float line, float bottom, float sx) {
        float tall = bottom - line;
        shader(new LinearGradient(0, line, 0, bottom, new int[]{haze, Ui.mix(haze, water, .58f), water, Ui.mix(water, deep, .62f), deep}, new float[]{0, .07f, .30f, .74f, 1}, CLAMP));
        c.drawRect(-half - BLEED, line, half + BLEED, bottom + BLEED, p);
        c.save();
        c.translate(sx, line);
        c.scale(1, tall / 74);
        shader(new RadialGradient(0, 0, 74, new int[]{hour.glow & 0xffffff | by(0xc4, 0x6c) << 24, hour.glow & 0xffffff | by(0x38, 0x20) << 24, hour.glow & 0xffffff}, new float[]{0, .5f, 1}, CLAMP));
        c.drawRect(-74, 0, 74, 74, p);
        c.restore();
        // Low swell in bands: close together far away, long and apart near us.
        int crest = Ui.mix(water, haze, night ? .5f : .72f), hollow = Ui.mix(water, deep, .75f);
        for (int row = 0; row < 11; row++) {
            float f = (row + .6f) / 11, y = line + tall * f * f + 1.2f, step = 26 + 74 * f;
            for (float x = -half - 20 + row * 37 % 31; x < half + 10; x += step * (1 + (Math.round(x) * 7 + row * 5 & 7) * .09f)) {
                int h = Math.floorMod(Math.round(x * 3) * 13 + row * 29, 11);
                if (h > 7) continue;
                fill(h % 3 == 0 ? hollow : crest);
                p.setAlpha(h % 3 == 0 ? 74 : by(96, 62));
                wave(c, x, y + h * .34f * f, step * (.34f + h * .05f), .6f + 1.5f * f);
            }
        }
        // A column of broken light, narrow where the sun is and wider as it comes to us.
        for (int i = 0; i < 17; i++) {
            float f = i / 17f, wide = (5 + 26 * f) * (.7f + (i * 7 & 3) * .16f);
            fill(by(0xfffff3c0, 0xffffe9d4));
            p.setAlpha((int) (by(190, 150) * (1 - .82f * f)));
            wave(c, sx - wide / 2 + (2 + 11 * f) * sin(i * 2.4f), line + 1.2f + f * f * tall * .84f, wide, .7f + 1.5f * f);
        }
    }
    /** The part of the glitter that moves. */
    void glitter(Canvas c, float t, float line, float tall, float sx) {
        for (int i = 0; i < 10; i++) {
            float r = i / 10f, f = sin(t * (1.9f - r * .8f) + i * 2.1f), len = (5 + i * 17 % 9 + 15 * r) * (1 + .34f * f);
            fill(by(0xfffff9d8, 0xfffff0dc));
            p.setAlpha((int) ((150 + 70 * f) * (1 - r * .72f)));
            wave(c, sx + len * .4f * sin(t * .87f + i * 2.14f) - len * .5f, line + 1.5f + tall * r * r, len, .8f + 1.3f * r);
        }
    }

    /** Round heads on a flat bottom, bright on the side of the sun. Three of them, chosen by the place. */
    void cloud(Canvas c, float x, float y, float zoom) {
        c.save();
        c.translate(x, y);
        c.scale(zoom * side(x), zoom);
        int kind = Math.floorMod(Math.round(x * .7f + y), 3);
        q.rewind();
        for (int i = 0; i < HEADS[kind].length; i += 3) q.addCircle(HEADS[kind][i], HEADS[kind][i + 1], HEADS[kind][i + 2], Path.Direction.CW);
        fill(hour.shade);
        p.setAlpha(by(150, 170));
        c.clipRect(-90, -60, 90, 6);
        c.clipPath(q);
        c.drawRect(-90, -60, 90, 6, p);
        c.translate(3.4f, -6.4f);
        fill(hour.cloud);
        p.setAlpha(by(240, 150));
        c.drawPath(q, p);
        c.restore();
    }
    /** Center and radius of the heads. The bottom is cut at 6. */
    private static final float[][] HEADS = {
            {-47, 11, 9, -34, 5, 11, -17, -1, 15, 5, -9, 18, 24, 0, 13, 38, 7, 9, 51, 11, 8},
            {-58, 13, 10, -42, 8, 9, -26, 4, 11, -8, 2, 10, 8, 7, 9, 23, 0, 12, 39, 5, 10, 56, 12, 9},
            {-36, 10, 9, -22, 3, 12, -4, -5, 14, 13, 3, 11, 30, 9, 10, 46, 13, 9}};

    /** Two ranges far away, lighter the farther they are. up scales them, side mirrors them. */
    void hills(Canvas c, float line, float up, float side) {
        float s = Math.max(.7f, half / 160);
        cape(c, -196 * side * s, line, 232 * side * s, 47 * up, 0, .62f);
        cape(c, 200 * side * s, line, -136 * side * s, 27 * up, 2, .5f);
        cape(c, -192 * side * s, line, 146 * side * s, 31 * up, 1, .24f);
    }
    /** Ridges as points and curves in a square: x from the land to the tip, y up. Then the peaks from which a spur comes down. */
    private static final float[][] RIDGE = {
            {.0f, .92f, .10f, 1.02f, .15f, .84f, .22f, .80f, .29f, .77f, .33f, .86f, .39f, .72f, .47f, .52f, .55f, .54f, .62f, .40f, .70f, .27f, .80f, .30f, .87f, .15f, .93f, .06f, .97f, .05f, 1, 0},
            {.0f, .78f, .08f, .80f, .13f, 1.04f, .22f, .98f, .33f, .90f, .36f, .60f, .47f, .56f, .57f, .52f, .60f, .62f, .68f, .52f, .77f, .40f, .82f, .20f, .90f, .16f, .95f, .13f, .97f, .06f, 1, 0},
            {.0f, .70f, .14f, .74f, .22f, .98f, .34f, .96f, .45f, .93f, .52f, .62f, .62f, .50f, .70f, .41f, .76f, .44f, .82f, .32f, .88f, .20f, .94f, .16f, 1, 0}};
    private static final float[][] SPURS = {{.07f, .93f, .335f, .80f, .56f, .53f}, {.15f, 1.02f, .62f, .60f}, {.25f, .97f, .76f, .43f}};

    /** A headland from the land at x to its tip, w away and h high. The air between, from 0 to 1, takes its color. */
    void cape(Canvas c, float x, float line, float w, float h, int kind, float air) {
        float[] r = RIDGE[kind], s = SPURS[kind];
        int body = Ui.mix(Ui.mix(hour.land, accent, .10f), Ui.mix(hour.sky[3], hour.sky[4], .5f), air);
        c.save();
        c.translate(x, line);
        c.scale(w, -h);
        begin(0, 0);
        q.lineTo(r[0], r[1]);
        for (int i = 2; i + 5 < r.length; i += 6) q.cubicTo(r[i], r[i + 1], r[i + 2], r[i + 3], r[i + 4], r[i + 5]);
        q.lineTo(1, 0);
        fill(body);
        end(c);
        c.clipPath(q);
        // One spine from the ridge to the water parts light from shade, and the shade goes out along the slope.
        int cool = by(0x483f3470, 0x560c1236);
        for (int i = 0; i < s.length; i += 2) {
            float px = s[i], py = s[i + 1], k = side(x + w / 2) * py * h / w;
            begin(px, 1.2f);
            q.lineTo(px, py);
            q.quadTo(px + k * .10f, py * .74f, px + k * .40f, py * .56f);
            q.quadTo(px + k * .62f, py * .42f, px + k * .68f, py * .28f);
            q.quadTo(px + k * .78f, py * .10f, px + k * 1.2f, 0);
            q.lineTo(px - k * 4.5f, 0);
            q.lineTo(px - k * 4.5f, 1.2f);
            // It runs across the spine, not across the picture.
            float n = -3 * k * py / (py * py + 1.44f * k * k);
            shader(new LinearGradient(px, py, px + n * py, py + n * 1.2f * k, cool, cool & 0xffffff, CLAMP));
            end(c);
        }
        c.restore();
    }

    // Things on the coast

    /** A block of quay, course by course. No two stones are alike, and each has its own lit edge. */
    void stones(Canvas c, float l, float t, float r, float b, float row, int face) {
        fill(dim(face, .34f));
        c.drawRect(l, t, r, b, p);
        float gap = Math.min(.5f, row * .05f), round = row * .10f;
        int k = 0;
        for (float y = t; y < b - .5f; y += row, k++) {
            float end = Math.min(b, y + row);
            float x = l - (k * 53 % 17) / 17f * row * 1.6f;
            for (int n = 0; x < r; n++) {
                int h = Math.floorMod(n * 31 + k * 57 + n * n * 5, 9);
                float to = x + row * (1.25f + h * .16f), left = Math.max(l, x + gap), right = Math.min(r, to - gap);
                if (right > left) {
                    fill(h % 4 == 0 ? Ui.mix(face, 0xffffffff, .10f) : h % 4 == 1 ? dim(face, .10f) : h == 6 ? dim(face, .17f) : face);
                    c.drawRoundRect(left, y + gap, right, end - gap, round, round, p);
                    fill(by(0x4cfff4dc, 0x26cfd8ff));
                    c.drawRoundRect(left + round, y + gap, right - round, y + gap + row * .07f, row * .03f, row * .03f, p);
                }
                x = to;
            }
        }
    }

    /** A rope along a curve, laid from left to right, w thick. */
    void cord(Canvas c, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, float w, int tint) {
        int seam = dim(tint, .46f);
        begin(ax, ay);
        q.cubicTo(bx, by, cx, cy, dx, dy);
        trace(c, w + .7f, seam);
        trace(c, w - .2f, tint);
        int many = Math.max(2, Math.round((Math.abs(bx - ax) + Math.abs(by - ay) + Math.abs(cx - bx) + Math.abs(cy - by) + Math.abs(dx - cx) + Math.abs(dy - cy)) / (w * .92f)));
        for (int i = 0; i < many; i++) {
            float f = (i + .5f) / many, g = 1 - f;
            float x = g * g * g * ax + 3 * g * g * f * bx + 3 * g * f * f * cx + f * f * f * dx, y = g * g * g * ay + 3 * g * g * f * by + 3 * g * f * f * cy + f * f * f * dy;
            float tx = g * g * (bx - ax) + 2 * g * f * (cx - bx) + f * f * (dx - cx), ty = g * g * (by - ay) + 2 * g * f * (cy - by) + f * f * (dy - cy);
            float k = w * .44f / Math.max(.01f, (float) Math.sqrt(tx * tx + ty * ty));
            tx *= k;
            ty *= k;
            line(c, x - tx * .8f - ty, y - ty * .8f + tx, x + tx * .8f + ty, y + ty * .8f - tx, w * .15f, seam);
        }
    }

    /** Wing and flight feathers, folded and then open, in the same order. */
    private static final float[] FOLDED = {6.4f, -13.4f, 5, -17.4f, -1.6f, -16.6f, -7, -13.8f, -12, -11.2f, -15, -10, -18, -9.2f, -14, -7.6f, -8.6f, -6.4f, -3.6f, -6.8f, 1.6f, -7.2f, 5.4f, -9.4f, 6.4f, -13.4f,
            -10.4f, -12, -15, -10.6f, -19, -9.4f, -25, -8.4f, -20, -7.2f, -15, -6.8f, -10, -7.2f},
            OPEN = {6.4f, -13.4f, 7, -20, 4, -27, 1, -31, -3, -35, -8, -37.4f, -14, -39, -13, -33, -11.6f, -28, -8.4f, -23, -6, -19, -4, -13, 6.4f, -13.4f,
                    -5.6f, -36, -11, -39, -18, -42, -25, -43.4f, -21, -38, -16, -33.6f, -9.4f, -31};
    private float feather(int i, float open) { return FOLDED[i] + (OPEN[i] - FOLDED[i]) * open; }

    /** Standing at x, y with its feet, looking right with look 1 and left with -1. wing lifts from 0 to 1. */
    void gull(Canvas c, float x, float y, float s, float look, float wing) {
        int body = by(0xfffffaf0, 0xffd3d6ee), cool = by(0xffc3bfe0, 0xff868cbc), back = by(0xff8a9cc6, 0xff66739f), tip = by(0xff222b56, 0xff10183c), beak = by(0xffffb03a, 0xffe6a24e), leg = by(0xfff2835c, 0xffb9705f);
        float lit = side(x);
        c.save();
        c.translate(x, y);
        c.scale(s, s);
        // Legs with their joint, then webbed feet.
        begin(-2, -6);
        q.lineTo(-1.4f, -3);
        q.lineTo(-1.7f, -.5f);
        q.moveTo(1.6f, -6);
        q.lineTo(2.2f, -3);
        q.lineTo(1.9f, -.5f);
        trace(c, .9f, leg);
        fill(leg);
        begin(-2.2f, -1.2f);
        for (float fx = -1.4f; fx < 3; fx += 3.6f) {
            q.moveTo(fx - .8f, -1.2f);
            q.lineTo(fx + 3.8f, -.1f);
            q.lineTo(fx + 3.4f, .4f);
            q.lineTo(fx - 1.8f, .4f);
            q.close();
        }
        end(c);
        // Tail, back and breast in one line.
        fill(body);
        begin(-21.4f, -7.4f);
        q.cubicTo(-12, -11.4f, -4, -14.6f, .4f, -17.6f);
        q.quadTo(1.6f, -20, 2.4f, -20.6f);
        q.quadTo(6, -20.6f, 7.4f, -18);
        q.cubicTo(8.8f, -15.6f, 11.4f, -13.4f, 10, -9.6f);
        q.cubicTo(8.4f, -5.4f, 3, -4, -2, -4);
        q.cubicTo(-9, -4, -12, -6, -20.6f, -5.9f);
        end(c);
        fill(cool);
        begin(-19, -6.3f);
        q.cubicTo(-10, -7.4f, -2, -5.6f, 9.6f, -8.8f);
        q.cubicTo(7.8f, -5.2f, 3, -4, -2, -4);
        q.cubicTo(-9, -4, -12, -6, -19, -6.3f);
        end(c);
        // The head turns on the neck.
        c.save();
        c.translate(5.2f, 0);
        // It keeps its roundness while it turns: the brow and the nape trade places, and only the bill gets shorter.
        float to = .5f + look / 2, from = 1 - to, full = 1.2f * (1 - Math.abs(look)), wider = look < 0 ? -full : full;
        fill(body);
        begin(-2.4f, -16);
        q.cubicTo(-3.4f, -18.8f, -4 - 1.6f * from, -19.6f, -4 - 1.6f * from, -21.6f);
        q.cubicTo(-4 - 1.4f * from, -23.8f, -3.2f - .4f * from, -25.6f, look, -25.6f);
        q.cubicTo(3.2f + .4f * to, -25.6f, 4 + 1.4f * to, -23.8f, 4 + 1.6f * to, -21.6f);
        q.cubicTo(4 + 1.6f * to, -19.6f, 3.4f, -18.8f, 2.4f, -16);
        end(c);
        // Of the two eyes, the side of the head hides one.
        fill(tip);
        for (int i = -1; i < 2; i += 2) {
            float eye = 4.5f * look + 1.9f * i, wide = Math.min(.8f, 3.6f - Math.abs(eye));
            if (wide > 0) c.drawOval(eye - wide, -23.3f, eye + wide, -21.7f, p);
        }
        fill(beak);
        begin(5 * look - wider, -22.8f);
        q.lineTo(9.4f * look, -22.5f);
        q.quadTo(11.8f * look + wider, -22.1f, 11.4f * look + wider, -19.7f);
        q.quadTo(10.6f * look, -20.5f + full, 9.4f * look, -20.2f + full);
        q.quadTo(7 * look, -19.4f, 5 * look - wider, -19.8f);
        q.quadTo(4.2f * look - wider, -21.3f, 5 * look - wider, -22.8f);
        end(c);
        fill(0xffe2503c);
        c.drawOval(8.8f * look - .55f * Math.abs(look), -21.4f, 8.8f * look + .55f * Math.abs(look), -20.4f, p);
        c.restore();
        fill(tip);
        begin(feather(26, wing), feather(27, wing));
        q.cubicTo(feather(28, wing), feather(29, wing), feather(30, wing), feather(31, wing), feather(32, wing), feather(33, wing));
        q.cubicTo(feather(34, wing), feather(35, wing), feather(36, wing), feather(37, wing), feather(38, wing), feather(39, wing));
        end(c);
        // The back, over its white hem.
        begin(feather(0, wing), feather(1, wing));
        for (int i = 2; i < 26; i += 6) q.cubicTo(feather(i, wing), feather(i + 1, wing), feather(i + 2, wing), feather(i + 3, wing), feather(i + 4, wing), feather(i + 5, wing));
        q.close();
        c.save();
        c.translate(-.7f, .8f);
        fill(body);
        c.drawPath(q, p);
        c.restore();
        fill(back);
        c.drawPath(q, p);
        // The sun along the breast, or along the back.
        if (lit > 0) {
            begin(9, -16.2f);
            q.cubicTo(10.2f, -14, 10.7f, -11.6f, 9.4f, -8.8f);
        } else {
            begin(1.2f, -19.4f);
            q.cubicTo(1, -22.4f, 1.8f, -25, 5.4f, -25.2f);
        }
        trace(c, .8f, by(0xffffd18a, 0xffffcf9a));
        c.restore();
    }
    /** Two strokes far away in the sky. */
    void bird(Canvas c, float x, float y, float s, float beat) {
        fill(by(0xff3a4678, 0xff9aa3cf));
        begin(x - 8 * s, y - (2 + 2 * beat) * s);
        q.quadTo(x - 3 * s, y - (4 + beat) * s, x, y - s);
        q.quadTo(x + 4 * s, y - (4.5f + beat) * s, x + 8 * s, y - (2 + 2 * beat) * s);
        q.quadTo(x + 4 * s, y - 2 * s, x, y + 1.3f * s);
        q.quadTo(x - 3 * s, y - 2 * s, x - 8 * s, y - (2 + 2 * beat) * s);
        end(c);
    }

    /** A flame of leaves, with the light on one side only. */
    void cypress(Canvas c, float x, float base, float b) {
        float k = side(x) * b;
        fill(by(0xff1d4a5a, 0xff111c3a));
        begin(x, base - b);
        q.cubicTo(x - b * .07f, base - b * .74f, x - b * .17f, base - b * .44f, x - b * .15f, base - b * .16f);
        q.quadTo(x - b * .12f, base - b * .03f, x - b * .02f, base);
        q.lineTo(x + b * .02f, base);
        q.quadTo(x + b * .12f, base - b * .03f, x + b * .15f, base - b * .16f);
        q.cubicTo(x + b * .17f, base - b * .44f, x + b * .07f, base - b * .74f, x, base - b);
        end(c);
        fill(by(0xff4c8a72, 0xff2c3f68));
        begin(x, base - b);
        q.cubicTo(x + k * .07f, base - b * .74f, x + k * .17f, base - b * .44f, x + k * .15f, base - b * .16f);
        q.cubicTo(x + k * .07f, base - b * .22f, x + k * .10f, base - b * .40f, x + k * .03f, base - b * .5f);
        q.cubicTo(x + k * .07f, base - b * .64f, x, base - b * .8f, x, base - b);
        end(c);
    }

    /** Painted plaster, a tiled roof with its overhang, shutters. The wall that turns away from the sun is in the shade. */
    void house(Canvas c, float x, float y, float a, float b, int shade) {
        int wall = shade == 0 ? 0xffffc46f : shade == 1 ? 0xffe98468 : shade == 2 ? 0xffffe7c0 : 0xfff5a58c, tile = by(0xffcf5a43, 0xff46355f);
        if (night) wall = Ui.mix(0xff20234f, wall, .30f);
        boolean right = side(x + a / 2) > 0;
        float roof = y - b, dark = a * .27f, l = right ? x + dark : x, r = right ? x + a : x + a - dark, up = Math.min(5, a * .26f);
        fill(wall);
        c.drawRect(l, roof, r, y, p);
        fill(dim(wall, by(36, 46) / 100f));
        c.drawRect(right ? x : r, roof, right ? l : x + a, y, p);
        fill(0x30401c50);
        c.drawRect(l, roof, r, roof + 1.3f, p);
        fill(tile);
        shape(c, l - .4f, roof + .5f, l + (right ? .8f : 1.6f), roof - up, r - (right ? 1.6f : .8f), roof - up, r + 1, roof + .5f);
        fill(dim(tile, .34f));
        if (right) shape(c, x - 1, roof + .5f, l + .8f, roof - up, l + .2f, roof + .5f);
        else shape(c, r - .2f, roof + .5f, r - .8f, roof - up, x + a + 1, roof + .5f);
        int many = a > 12.5f ? 2 : 1, green = by(0xff3f7f78, 0xff1a2c50);
        for (int row = 0; row * 6 + 7 < b; row++) for (int col = 0; col < many; col++) {
            float wx = l + (r - l) * (col + 1) / (many + 1) - 1, wy = roof + 3 + row * 6;
            boolean on = night && (shade + row + col) % 3 != 0;
            if (on) { fill(0x26ffb74a); c.drawCircle(wx + 1, wy + 1.7f, 4, p); }
            fill(green);
            c.drawRect(wx - .95f, wy - .1f, wx + 2.95f, wy + 3.4f, p);
            fill(on ? 0xffffcf76 : fore);
            c.drawRect(wx, wy, wx + 2, wy + 3.3f, p);
        }
    }

    /** Sky and sea of the four photos, from the top and from the horizon down. */
    private static final int[][] SKIES = {{0xffee8a8c, 0xffffb592, 0xffffe2a8}, {0xff62b6ea, 0xffa6dbf3, 0xfff2f6e2}, {0xff1b2160, 0xff4a4696, 0xffa877ac}, {0xffffbe7c, 0xffffdc9c, 0xfffff1cf}},
            SEAS = {{0xffe8a09c, 0xff6c62b2, 0xff343a86}, {0xff86dad8, 0xff2f9dc4, 0xff1e689f}, {0xff7f6cae, 0xff303b88, 0xff161c50}, {0xff9adccb, 0xff3b9fab, 0xff2b7f94}};
    /** Made at the first photo and kept: a lesson draws them in every frame. */
    private final Shader[] inks = new Shader[8];

    /** A saved picture, w by h around the origin: four small posters of the same coast. */
    void photo(Canvas c, float w, float h, int which) {
        float edge = Math.min(w, h) * .075f, l = -w / 2 + edge, t = -h / 2 + edge, r = w / 2 - edge, b = h / 2 - edge, round = edge * 1.1f;
        fill(by(0x33142050, 0x55060a1e));
        c.drawRoundRect(-w / 2 + edge * .5f, -h / 2 + edge, w / 2 + edge * .7f, h / 2 + edge * 1.2f, round, round, p);
        int k = Math.floorMod(which, 4);
        // A hundred units from top to bottom, whatever the size. The smallest ones keep only what can be seen.
        float unit = (b - t) / 100, wide = (r - l) / unit;
        boolean fine = Math.min(w, h) > 20;
        c.save();
        // The edge of a clip is rough when the photo leans: the border hides it.
        c.clipRect(l - edge / 2, t - edge / 2, r + edge / 2, b + edge / 2);
        c.translate(l, t);
        c.scale(unit, unit);
        if (inks[k] == null) {
            float line = k == 3 ? 62 : 60;
            inks[k] = new LinearGradient(0, 0, 0, line, SKIES[k], null, CLAMP);
            inks[k + 4] = new LinearGradient(0, line, 0, 104, SEAS[k], new float[]{0, .34f, 1}, CLAMP);
        }
        if (k == 3) cove(c, wide, fine); else voyage(c, wide, k, fine);
        c.restore();
        fill(by(0xfffffdf6, 0xffd9d8ec));
        q.rewind();
        q.addRoundRect(-w / 2, -h / 2, w / 2, h / 2, round * 1.5f, round * 1.5f, Path.Direction.CW);
        q.addRoundRect(l, t, r, b, round * .4f, round * .4f, Path.Direction.CCW);
        c.drawPath(q, p);
    }
    /** The boat sails towards the light: at sunset, at noon, under the moon. */
    private void voyage(Canvas c, float wide, int k, boolean fine) {
        float sx = wide * (k == 0 ? .74f : k == 1 ? .24f : .77f), sy = k == 0 ? 54 : k == 1 ? 22 : 24, r = k == 0 ? 17 : k == 1 ? 11 : 12;
        int glow = k == 1 ? 0xfffffbe0 : 0xfffff0c2;
        shader(inks[k]);
        c.drawRect(-9, -9, wide + 9, 61, p);
        if (fine) {
            fill(glow & 0xffffff | (k == 2 ? 0x1e000000 : 0x38000000));
            c.drawCircle(sx, sy, r * 1.6f, p);
            if (k == 2) {
                fill(0xd0fff4d8);
                c.drawCircle(wide * .14f, 12, 1.1f, p);
                c.drawCircle(wide * .52f, 9, .9f, p);
                c.drawCircle(wide * .92f, 45, .9f, p);
            } else if (k == 1) {
                q.rewind();
                q.addRoundRect(wide - 21, 17, wide + 14, 23, 3, 3, Path.Direction.CW);
                q.addCircle(wide - 11, 16, 5.6f, Path.Direction.CW);
                q.addCircle(wide - 1, 14, 8, Path.Direction.CW);
                fill(0xe0ffffff);
                c.drawPath(q, p);
            }
        }
        fill(glow);
        if (k == 2) {
            q.rewind();
            q.arcTo(sx - r, sy - r, sx + r, sy + r, 12.9f, 226.2f, true);
            float ix = sx + .27f * r, iy = sy - .32f * r, in = .92f * r;
            q.arcTo(ix - in, iy - in, ix + in, iy + in, 218.3f, -176.6f, false);
            end(c);
        } else c.drawCircle(sx, sy, r, p);
        if (fine) {
            // The coast it leaves behind.
            float to = k == 1 ? wide + 9 : -9, d = k == 1 ? -1 : 1;
            fill(k == 0 ? 0xffc27a92 : k == 1 ? 0xff6fb0c8 : 0xff5a4c90);
            begin(to, 61);
            q.lineTo(to, 40);
            q.cubicTo(to + d * 14, 34, to + d * 22, 42, to + d * 30, 46);
            q.cubicTo(to + d * 38, 45, to + d * 46, 56, to + d * 60, 61);
            end(c);
        }
        shader(inks[k + 4]);
        c.drawRect(-9, 60, wide + 9, 109, p);
        fill(glow);
        p.setAlpha(k == 1 ? 150 : 215);
        for (int i = 0; i < (fine ? 4 : 2); i++) wave(c, sx - 12 + i * i * 1.3f - (i & 1) * 5, 65 + i * (fine ? 8.6f : 14), 24 - i * 3, 2.6f);
        float s = Math.min(48, wide * .60f);
        c.save();
        c.translate(wide * (k == 1 ? .63f : .37f), 68);
        c.scale(k == 1 ? -s : s, s);
        if (fine) {
            fill(SEAS[k][2] & 0xffffff | 0x90000000);
            wave(c, -.50f, .21f, 1.02f, .13f);
        }
        // Mainsail, the side of it that is turned away from the sun, and the jib.
        fill(k == 2 ? 0xfff4ecf6 : 0xfffffaea);
        begin(-.03f, -1.06f);
        q.cubicTo(-.24f, -.78f, -.44f, -.46f, -.50f, -.10f);
        q.quadTo(-.26f, -.02f, -.03f, -.09f);
        end(c);
        if (fine) {
            fill(k == 0 ? 0xffe9b7b4 : k == 1 ? 0xffb9d3ea : 0xffa79fd6);
            begin(-.03f, -1.06f);
            q.cubicTo(-.24f, -.78f, -.44f, -.46f, -.50f, -.10f);
            q.quadTo(-.40f, -.055f, -.28f, -.052f);
            q.cubicTo(-.26f, -.42f, -.17f, -.76f, -.03f, -1.06f);
            end(c);
        }
        fill(k == 0 ? 0xfff0603c : 0xffff8848);
        begin(.03f, -.96f);
        q.cubicTo(.20f, -.72f, .42f, -.38f, .55f, -.10f);
        q.quadTo(.32f, -.02f, .10f, -.12f);
        q.quadTo(.18f, -.54f, .03f, -.96f);
        end(c);
        fill(0xff1b2450);
        begin(-.52f, 0);
        q.quadTo(.02f, .09f, .62f, -.05f);
        q.quadTo(.50f, .19f, .34f, .21f);
        q.lineTo(-.36f, .21f);
        q.quadTo(-.49f, .16f, -.52f, 0);
        end(c);
        begin(-.51f, .01f);
        q.quadTo(.02f, .10f, .61f, -.04f);
        trace(c, .055f, 0xffffe6bc);
        c.restore();
    }
    /** The same bay from the land: a red cliff in the last sun, and two cypresses that lean on each other. */
    private void cove(Canvas c, float wide, boolean fine) {
        float sx = wide * .56f;
        shader(inks[3]);
        c.drawRect(-9, -9, wide + 9, 63, p);
        if (fine) {
            fill(0x50fffbe0);
            c.drawCircle(sx, 38, 21, p);
        }
        fill(0xfffffbe6);
        c.drawCircle(sx, 38, 13, p);
        fill(0xff8583ba);
        begin(wide + 9, 63);
        q.lineTo(wide + 9, 32);
        q.cubicTo(wide - 8, 30, wide - 14, 42, wide - 24, 46);
        q.cubicTo(wide - 33, 48, wide - 38, 59, wide - 50, 63);
        end(c);
        shader(inks[7]);
        c.drawRect(-9, 62, wide + 9, 109, p);
        if (fine) {
            fill(0xc8fffbe0);
            for (int i = 0; i < 3; i++) wave(c, sx - 10 + i * 4 - (i & 1) * 7, 66 + i * 5, 21 - i * 4, 2);
        }
        // First the face that does not see the sun, then the one that does.
        for (int i = fine ? 0 : 1; i < 2; i++) {
            fill(i == 0 ? 0xffa9506a : 0xffe9805c);
            begin(fine && i == 1 ? wide * .24f : -9, 92);
            if (fine && i == 1) {
                q.quadTo(wide * .29f, 58, wide * .21f, 47);
                q.quadTo(wide * .12f, 36, wide * .14f, 17);
            } else {
                q.lineTo(-9, 21);
                q.quadTo(wide * .05f, 17, wide * .14f, 17);
            }
            q.quadTo(wide * .22f, 17, wide * .25f, 30);
            q.cubicTo(wide * .28f, 42, wide * .36f, 41, wide * .40f, 56);
            q.quadTo(wide * .43f, 67, wide * .52f, 72);
            q.quadTo(wide * .46f, 77, wide * .43f, 92);
            end(c);
        }
        tree(c, wide * .80f, 92, 50, 0xff1d4a5a);
        if (fine) tree(c, wide * .80f + 11, 92, 37, 0xff285f62);
        fill(0xff2f6f68);
        begin(-9, 109);
        q.lineTo(-9, 76);
        q.cubicTo(wide * .22f, 70, wide * .42f, 92, wide * .64f, 86);
        q.cubicTo(wide * .80f, 81, wide * .92f, 76, wide + 9, 77);
        q.lineTo(wide + 9, 109);
        end(c);
    }
    /** A cypress in one stroke. */
    private void tree(Canvas c, float x, float base, float b, int tint) {
        fill(tint);
        begin(x, base - b);
        q.cubicTo(x - b * .10f, base - b * .7f, x - b * .22f, base - b * .3f, x - b * .11f, base);
        q.lineTo(x + b * .11f, base);
        q.cubicTo(x + b * .22f, base - b * .3f, x + b * .10f, base - b * .7f, x, base - b);
        end(c);
    }

    /** A lantern with its glass, hung or standing at the origin of its base. bright from 0 to 1. */
    void lantern(Canvas c, float x, float y, float s, float bright) {
        int iron = by(0xff1b2a56, 0xff0b1230), rim = by(0xffffa468, 0xffd98a62);
        c.save();
        c.translate(x, y);
        c.scale(s, s);
        // Four panes that open upwards, seen from the front: one whole and the edges of two.
        fill(Ui.mix(by(0xffffcf7c, 0xffffb045), 0xffffffff, bright * .16f));
        shape(c, -4.2f, -2.4f, -6.4f, -16, 6.4f, -16, 4.2f, -2.4f);
        fill(Ui.mix(by(0xffffeab2, 0xffffdc86), 0xffffffff, bright * .4f));
        shape(c, -2.6f, -2.4f, -4, -16, 4, -16, 2.6f, -2.4f);
        fill(0xfffffdf0);
        begin(0, -12.6f);
        q.cubicTo(2.6f, -9, 1.9f, -5, 0, -5);
        q.cubicTo(-1.9f, -5, -2.6f, -9, 0, -12.6f);
        end(c);
        line(c, -4.2f, -2.4f, -6.4f, -16, .9f, iron);
        line(c, 4.2f, -2.4f, 6.4f, -16, .9f, iron);
        line(c, -2.6f, -2.4f, -4, -16, .55f, iron);
        line(c, 2.6f, -2.4f, 4, -16, .55f, iron);
        fill(iron);
        c.drawRoundRect(-5, -2.8f, 5, -.8f, .6f, .6f, p);
        shape(c, -1.8f, -1, 1.8f, -1, 0, 1.8f);
        begin(-8.2f, -15.6f);
        q.quadTo(-4.6f, -17.4f, -3, -21);
        q.lineTo(3, -21);
        q.quadTo(4.6f, -17.4f, 8.2f, -15.6f);
        end(c);
        c.drawRoundRect(-2.2f, -23, 2.2f, -20.8f, .8f, .8f, p);
        c.drawCircle(0, -23.8f, 1.1f, p);
        float k = side(x);
        begin(k * 3, -20.6f);
        q.quadTo(k * 4.6f, -17.4f, k * 7.6f, -16);
        trace(c, .55f, rim);
        c.restore();
    }

    // Strokes of the brush

    void fill(int tint) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(tint); }
    void shader(Shader gradient) { fill(0xffffffff); p.setShader(gradient); }
    void begin(float x, float y) { q.rewind(); q.moveTo(x, y); }
    void end(Canvas c) { q.close(); c.drawPath(q, p); }
    /** The path as it is, as a line. */
    void trace(Canvas c, float w, int tint) {
        fill(tint);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        c.drawPath(q, p);
        p.setStyle(Paint.Style.FILL);
    }
    void line(Canvas c, float x, float y, float tx, float ty, float w, int tint) {
        fill(tint);
        p.setStrokeWidth(w);
        c.drawLine(x, y, tx, ty, p);
    }
    void wave(Canvas c, float x, float y, float len, float tall) { c.drawOval(x, y - tall * .5f, x + len, y + tall * .5f, p); }
    /** Straight sides. Only for the sheets: the list of points is made at every call. */
    void shape(Canvas c, float... xy) {
        begin(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) q.lineTo(xy[i], xy[i + 1]);
        end(c);
    }
}
