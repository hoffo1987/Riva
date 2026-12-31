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

    /** The sky from the top to the horizon. The first three belong to the light theme, the others to the dark one. */
    enum Hour {
        DAWN(0xffffe6b4, 0xffd9e2ff, 0xffc3d1fb, 0xffefcfe5, 0xffffccb6, 0xfffff0cf),
        DAY(0xfffff3c4, 0xffbfddff, 0xff93cdfb, 0xffb5dcf8, 0xffdcecf4, 0xfffff0cd),
        GOLD(0xffffb861, 0xffc5cffc, 0xffb3b8f3, 0xffe6b4d6, 0xffffa58c, 0xffffd592),
        DUSK(0xffb7b2ff, 0xff131a3b, 0xff212e64, 0xff514782, 0xff91618e, 0xffed997e),
        NIGHT(0xffa9c4ff, 0xff0c1230, 0xff141e4c, 0xff263267, 0xff474882, 0xff80658f);

        final int glow;
        final int[] sky;
        Hour(int glow, int... sky) { this.glow = glow; this.sky = sky; }
        boolean dark() { return this == DUSK || this == NIGHT; }
    }

    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    final Path q = new Path();
    final Hour hour;
    final boolean night;
    /** Sea from the haze to the foreground, stone and leaves, and the warm light on them. */
    final int haze, water, deep, fore, rock, leaf, light, accent;
    /** Half of the width in view, in units. */
    float half = 160;
    private final Paint smooth = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private RenderNode[] sheets = {};
    private float scale = 1;

    Vista(Ui u, Hour day, Hour dark) {
        hour = u.dark ? dark : day;
        night = u.dark;
        accent = u.palette == Ui.DYNAMIC ? u.a.getColor(android.R.color.system_accent1_600) : Ui.DAY[u.palette];
        int marine = Ui.mix(0xff14629c, accent, u.palette == 2 ? .15f : .39f);
        water = Ui.mix(marine, night ? 0xff273f75 : hour == Hour.DAY ? 0xff5fc6e0 : 0xff6ebed7, night ? .74f : hour == Hour.DAY ? .60f : .46f);
        deep = Ui.mix(marine, 0xff121c4e, night ? .84f : .50f);
        haze = hour == Hour.DAWN ? 0xffffe0cb : hour == Hour.DAY ? 0xffd9eef2 : hour == Hour.GOLD ? 0xffffd7bb : hour == Hour.DUSK ? 0xffa677a5 : 0xff5f5f95;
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
    /** The same thing by moonlight. left is how much of its own color a lamp nearby keeps, up to 1. */
    int lit(int day) { return lit(day, .2f); }
    int lit(int day, float left) {
        if (!night) return day;
        int cold = Color.rgb(Color.red(day) * 100 / 255, Color.green(day) * 98 / 255, 28 + Color.blue(day) * 142 / 255);
        return Ui.mix(cold, day, left);
    }

    // Sky and sea

    void sky(Canvas c, float line, float sx, float sy, float r) {
        shader(new LinearGradient(0, 0, 0, line, hour.sky, STOPS, CLAMP));
        c.drawRect(-half - BLEED, -BLEED, half + BLEED, line + 1, p);
        shader(new RadialGradient(sx, sy, r * 4.2f, new int[]{hour.glow, hour.glow & 0xffffff | 0x80000000, hour.glow & 0xffffff}, new float[]{0, .36f, 1}, CLAMP));
        p.setAlpha(night ? 120 : 225);
        c.drawRect(-half - BLEED, -BLEED, half + BLEED, line + 1, p);
        if (night) for (int i = 0; i < 46; i++) {
            float x = -half + (i * 137 % 241) / 241f * half * 2, y = 6 + (line - 34) * (i * i * 11 % 257) / 257f;
            if ((x - sx) * (x - sx) + (y - sy) * (y - sy) < 3 * r * r) continue;
            fill(i % 4 == 0 ? 0xe0fff5cf : 0x9fe0f0ff);
            c.drawCircle(x, y, .45f + i % 4 * .2f, p);
        }
        fill(night ? 0x12fff1eb : 0x38fff4d0);
        c.drawCircle(sx, sy, r * 1.62f, p);
        fill(night ? 0x18fff5eb : 0x40fff4cf);
        c.drawCircle(sx, sy, r * 1.28f, p);
        shader(new LinearGradient(0, sy - r, 0, sy + r, 0xfffffff4, night ? 0xffffdba6 : 0xffffd883, CLAMP));
        if (!night) { c.drawCircle(sx, sy, r, p); return; }
        c.save();
        c.translate(sx, sy);
        c.scale(r, r);
        begin(.27f, -.96f);
        q.cubicTo(-.52f, -1.2f, -1.29f, -.33f, -.90f, .44f);
        q.cubicTo(-.47f, 1.34f, .78f, 1.11f, .99f, .18f);
        q.cubicTo(.26f, .62f, -.4f, -.32f, .27f, -.96f);
        end(c);
        c.restore();
    }

    /** From the horizon down to a depth, with the path of light under the sun. */
    void sea(Canvas c, float line, float bottom, float sx) {
        shader(new LinearGradient(0, line, 0, bottom, new int[]{haze, Ui.mix(haze, water, .62f), water, deep}, new float[]{0, .10f, .34f, 1}, CLAMP));
        c.drawRect(-half - BLEED, line, half + BLEED, bottom + BLEED, p);
        shader(new LinearGradient(0, line, 0, bottom, night ? 0x66fee0cb : 0xa8ffe9a6, 0x00ffc695, CLAMP));
        shape(c, sx - 7, line, sx + 7, line, sx + 46, bottom, sx - 42, bottom);
        float tall = bottom - line;
        int many = Math.round(half * .62f);
        for (int i = 0; i < many; i++) {
            float x = -half + (i * 127.3f + 33) % (half * 2), f = (i * i * 5.27f + 17 * i) % 101 / 101f;
            fill(i % 3 == 0 ? 0x3070cef1 : i % 3 == 1 ? 0x2c9bf6f2 : 0x2a2c2f66);
            wave(c, x, line + 2 + f * tall, (6 + i * 17 % 34) * (.35f + 1.1f * f), .7f + 1.5f * f);
        }
        for (int i = 0; i < 9; i++) {
            float f = i / 9f;
            fill(by(0xfffff2b5, 0xffffe8d2));
            p.setAlpha((int) (150 * (1 - .75f * f)));
            wave(c, sx - 6 - 9 * f + 5 * sin(i * 2.4f), line + 2 + f * f * tall * .8f, 9 + 24 * f, .9f + 1.4f * f);
        }
    }
    /** The part of the glitter that moves. */
    void glitter(Canvas c, float t, float line, float tall, float sx) {
        for (int i = 0; i < 10; i++) {
            float r = i / 10f, f = sin(t * (1.9f - r * .8f) + i * 2.1f), len = (7 + i * 17 % 9 + 15 * r) * (1 + .34f * f);
            fill(by(0xfffff6c9, 0xffffe8d2));
            p.setAlpha((int) ((150 + 70 * f) * (1 - r * .72f)));
            wave(c, sx + len * .4f * sin(t * .87f + i * 2.14f) - len * .5f, line + 1.5f + tall * r * r, len, .9f + 1.3f * r);
        }
    }

    void cloud(Canvas c, float x, float y, float zoom) {
        c.save();
        c.translate(x, y);
        c.scale(zoom, zoom);
        fill(night ? 0x3d5962a0 : 0xd0fff4ee);
        begin(-58, 6);
        q.quadTo(-52, 2, -41, 3);
        q.quadTo(-37, -4, -27, -1);
        q.cubicTo(-25, -9, -17, -13, -9, -9);
        q.cubicTo(-4, -23, 16, -19, 19, -7);
        q.quadTo(28, -11, 32, -1);
        q.quadTo(41, -4, 45, 3);
        q.quadTo(60, 2, 66, 6);
        end(c);
        fill(night ? 0x35bb82be : 0x66ffb3a0);
        begin(-56, 6);
        q.quadTo(-30, 4, -21, 5);
        q.quadTo(-10, 0, 4, 2);
        q.quadTo(13, -7, 25, 1);
        q.quadTo(37, 1, 40, 5);
        q.lineTo(66, 6);
        end(c);
        c.restore();
    }

    /** Two ranges far away, lighter the farther they are. up scales them, side mirrors them. */
    void hills(Canvas c, float line, float up, float side) {
        int far = Ui.mix(accent, hour == Hour.NIGHT ? 0xff54547f : night ? 0xff9a6386 : hour == Hour.DAY ? 0xffb9c3df : 0xffffb19f, night ? .69f : .78f);
        c.save();
        c.translate(0, line);
        c.scale(side * half / 160, up);
        fill(Ui.mix(far, by(0xffffe0c4, 0xff8a6d9c), .30f));
        begin(-190, 0);
        q.lineTo(-190, -40);
        q.lineTo(-158, -46);
        q.lineTo(-131, -34);
        q.lineTo(-112, -38);
        q.lineTo(-80, -22);
        q.lineTo(-62, -25);
        q.lineTo(-28, -9);
        q.lineTo(-10, -10);
        q.lineTo(30, 0);
        end(c);
        fill(Ui.mix(far, rock, .30f));
        begin(-190, 0);
        q.lineTo(-190, -27);
        q.lineTo(-160, -31);
        q.lineTo(-142, -22);
        q.lineTo(-121, -23);
        q.lineTo(-98, -11);
        q.lineTo(-84, -12);
        q.lineTo(-50, 0);
        end(c);
        fill(Ui.mix(far, by(0xffffe0c4, 0xff8a6d9c), .18f));
        begin(190, 0);
        q.lineTo(190, -26);
        q.lineTo(164, -28);
        q.lineTo(143, -17);
        q.lineTo(128, -18);
        q.lineTo(96, -5);
        q.lineTo(74, 0);
        end(c);
        c.restore();
    }

    // Things on the coast

    /** A block of quay, course by course. The light comes from the side of the sun. */
    void stones(Canvas c, float l, float t, float r, float b, float row, int face) {
        fill(face);
        c.drawRect(l, t, r, b, p);
        int k = 0;
        for (float y = t; y < b - .5f; y += row, k++) {
            float end = Math.min(b, y + row);
            for (float x = l - k % 2 * row * .9f; x < r; x += row * 1.8f) {
                int h = Math.floorMod(Math.round(x * 7) * 31 + k * 57, 7);
                if (h < 3) {
                    fill(h == 0 ? 0x1affffff : h == 1 ? 0x14201848 : 0x0dffe2b8);
                    c.drawRect(Math.max(l, x), y, Math.min(r, x + row * 1.8f), end, p);
                }
                fill(0x2a1c1846);
                if (x > l) c.drawRect(x - .4f, y, x + .4f, end, p);
            }
            fill(0x331c1846);
            c.drawRect(l, end - .5f, r, end + .3f, p);
            fill(0x24fff3d8);
            c.drawRect(l, y + .3f, r, y + 1, p);
        }
    }

    /** Standing at x, y with its feet, looking right with look 1 and left with -1. wing lifts from 0 to 1. */
    void gull(Canvas c, float x, float y, float s, float look, float wing) {
        int body = by(0xfffffaf0, 0xffcfcfe8), back = by(0xff8fa0c8, 0xff6a76a8), tip = by(0xff26315f, 0xff141c42), beak = by(0xfff08a3c, 0xffe08a4e);
        c.save();
        c.translate(x, y);
        c.scale(s, s);
        line(c, -1, -6, -1, 0, 1, beak);
        line(c, 3, -6, 3, 0, 1, beak);
        line(c, -1, 0, 1.5f, 0, 1, beak);
        line(c, 3, 0, 5.5f, 0, 1, beak);
        fill(tip);
        begin(-10, -10);
        q.lineTo(-20, -8.5f);
        q.lineTo(-10, -6.5f);
        end(c);
        fill(body);
        begin(-13, -8);
        q.cubicTo(-9, -15, -1, -17, 4, -20);
        q.cubicTo(8, -20, 11, -14, 9, -9.5f);
        q.cubicTo(6, -4, -4, -4, -13, -8);
        end(c);
        float hx = 5.4f + 1.3f * look;
        c.drawCircle(hx, -20.5f, 4.5f, p);
        fill(beak);
        begin(hx + 3.4f * look, -22.3f);
        q.quadTo(hx + 7 * look, -21.8f, hx + 9.6f * look, -18.6f);
        q.quadTo(hx + 6 * look, -18.6f, hx + 3.2f * look, -18.7f);
        end(c);
        fill(tip);
        c.drawCircle(hx + 1.7f * look, -21.4f, .85f, p);
        c.save();
        c.rotate(-62 * wing, 4, -14);
        fill(back);
        begin(5, -14.6f);
        q.cubicTo(0, -17 - 5 * wing, -9, -14, -19, -8.8f);
        q.cubicTo(-10, -7.4f, 2, -6.6f, 5, -14.6f);
        end(c);
        fill(tip);
        begin(-11, -11.9f);
        q.lineTo(-19, -8.8f);
        q.quadTo(-14, -8, -10, -8.2f);
        end(c);
        c.restore();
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

    void cypress(Canvas c, float x, float base, float b) {
        fill(by(0xff1f5160, 0xff142141));
        begin(x, base - b);
        q.cubicTo(x - b * .14f, base - b * .35f, x - b * .18f, base, x, base);
        q.cubicTo(x + b * .18f, base, x + b * .2f, base - b * .3f, x, base - b);
        end(c);
        fill(by(0xff4a8a7c, 0xff31406a));
        begin(x, base - b);
        q.quadTo(x + b * .2f, base - b * .3f, x + b * .07f, base - b * .05f);
        q.quadTo(x + b * .01f, base - b * .4f, x, base - b);
        end(c);
    }

    void house(Canvas c, float x, float y, float a, float b, int shade) {
        int wall = shade == 0 ? 0xffffc783 : shade == 1 ? 0xffe98e77 : shade == 2 ? 0xffffe8be : 0xfffba365;
        if (night) wall = Ui.mix(0xff222456, wall, .32f);
        float roof = y - b;
        fill(wall);
        c.drawRect(x, roof, x + a, y, p);
        fill(Ui.mix(wall, by(0xffa24563, 0xff151941), .45f));
        c.drawRect(x, roof, x + a * .3f, y, p);
        fill(by(0xffd8604a, 0xff4a3a68));
        shape(c, x - 1, roof + .6f, x + a * .28f, roof - b * .22f, x + a * .8f, roof - b * .22f, x + a + 1, roof + .6f);
        for (int row = 0; row * 6 + 6 < b; row++) for (int col = 0; col < (a > 13 ? 2 : 1); col++) {
            float wx = x + a * (.42f + col * .28f), wy = roof + 3 + row * 6;
            boolean on = night && (shade + row + col) % 3 != 0;
            fill(on ? 0xffffcf76 : fore);
            c.drawRect(wx, wy, wx + 2.2f, wy + 3.3f, p);
            if (on) { fill(0x24ffbb30); c.drawCircle(wx + 1.1f, wy + 1.6f, 4, p); }
        }
    }

    /** A saved picture, w by h around the origin: four small views of the same coast. */
    void photo(Canvas c, float w, float h, int which) {
        float edge = Math.min(w, h) * .075f, l = -w / 2 + edge, t = -h / 2 + edge, r = w / 2 - edge, b = h / 2 - edge, round = edge * 1.1f;
        fill(by(0x33142050, 0x55060a1e));
        c.drawRoundRect(-w / 2 + edge * .5f, -h / 2 + edge, w / 2 + edge * .7f, h / 2 + edge * 1.2f, round, round, p);
        fill(by(0xfffffdf6, 0xffd9d8ec));
        c.drawRoundRect(-w / 2, -h / 2, w / 2, h / 2, round * 1.5f, round * 1.5f, p);
        c.save();
        c.clipRect(l, t, r, b);
        int k = Math.floorMod(which, 4);
        float line = t + (b - t) * (k == 3 ? .62f : .56f);
        fill(k == 0 ? 0xffffb08e : k == 1 ? 0xff9ad4f6 : k == 2 ? 0xff3b3f86 : 0xffffd9a0);
        c.drawRect(l, t, r, b, p);
        fill(k == 0 ? 0xffffd6a0 : k == 1 ? 0xffd2ecf6 : k == 2 ? 0xff7a65a6 : 0xffffeccb);
        c.drawRect(l, t + (line - t) * .6f, r, line, p);
        fill(k == 2 ? 0xfffff0c8 : 0xfffff8dc);
        c.drawCircle(l + (r - l) * (k == 0 ? .66f : k == 1 ? .26f : k == 2 ? .7f : .5f), t + (line - t) * (k == 0 ? .74f : .42f), (b - t) * .13f, p);
        if (k == 3) {
            fill(0xffd77a62);
            shape(c, l, line, l + (r - l) * .36f, t + (line - t) * .45f, l + (r - l) * .7f, line + 1, l + (r - l) * .5f, b, l, b);
            fill(0xff4d5a96);
            shape(c, l + (r - l) * .3f, b, l + (r - l) * .72f, t + (line - t) * .62f, r, line, r, b);
            fill(0xff2f6a6e);
            shape(c, l, b, l, line + (b - line) * .25f, r, b - (b - line) * .3f, r, b);
        } else {
            fill(k == 0 ? 0xff5a66b8 : k == 1 ? 0xff3f9fc4 : 0xff232a63);
            c.drawRect(l, line, r, b, p);
            fill(k == 0 ? 0xff3d4694 : k == 1 ? 0xff2c79a8 : 0xff171d4b);
            c.drawRect(l, line + (b - line) * .55f, r, b, p);
            float x = l + (r - l) * (k == 0 ? .36f : k == 1 ? .64f : .34f), s = (b - t) * .4f;
            fill(0xfffff8e6);
            shape(c, x - s * .05f, line - s * .72f, x - s * .05f, line + s * .06f, x - s * .42f, line + s * .06f);
            fill(0xffffa05e);
            shape(c, x + s * .04f, line - s * .62f, x + s * .4f, line + s * .06f, x + s * .04f, line + s * .06f);
            fill(0xff1b2450);
            shape(c, x - s * .5f, line + s * .12f, x + s * .5f, line + s * .12f, x + s * .34f, line + s * .3f, x - s * .36f, line + s * .3f);
        }
        c.restore();
    }

    /** A lantern with its glass, hung or standing at the origin of its base. bright from 0 to 1. */
    void lantern(Canvas c, float x, float y, float s, float bright) {
        c.save();
        c.translate(x, y);
        c.scale(s, s);
        int iron = by(0xff1d2c58, 0xff0d1534);
        fill(iron);
        c.drawRect(-4.5f, -2, 4.5f, 0, p);
        shape(c, -7, -17, 0, -23, 7, -17);
        c.drawCircle(0, -23.5f, 1.3f, p);
        fill(Ui.mix(by(0xffffe2a0, 0xffffc55e), 0xfffff6d8, bright * .7f));
        shape(c, -4, -2, -6, -16.5f, 6, -16.5f, 4, -2);
        fill(0xffffffee);
        c.drawOval(-1.8f, -12, 1.8f, -5, p);
        fill(iron);
        c.drawRect(-.4f, -16.5f, .4f, -2, p);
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
