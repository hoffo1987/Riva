package io.github.hoffo1987.riva;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;

/** Who lives in the bay: gulls, windows, the lighthouse, now and then a surprise, and the welcome for a boat that arrives. */
final class BayLife extends BayInk {
    /** Seconds from the first gull to the last flag. */
    static final float PARTY = 5.2f;
    /** The first surprise, then one every so many seconds. Never two together. */
    private static final float FIRST = 8, EVERY = 17;
    private static final int[] FLAGS = {0xffff7a48, 0xfffff4dd, 0xff2f9c96, 0xffffc857};

    private final BayCoast coast;
    private final BayLight sun;
    private final boolean night;
    /** clear is where the title ends: nothing bright goes behind it. */
    private final float w, line, k, clear;
    private final int bird, birdLight, accent, seed;
    private final LinearGradient ray, skin;
    private final RadialGradient lamp, warm, lime, smoke;
    private final RadialGradient[] bursts = new RadialGradient[SHELLS.length];
    /** Direction of the light seen from above: across the bay and away from us. */
    float beamX, beamY, beam;
    /** What the fireworks and the lighthouse throw on the water. */
    float flash;

    BayLife(Ui ui, BayCoast coast, BayLight sun, int seed) {
        this.coast = coast;
        this.sun = sun;
        this.seed = seed;
        night = sun.night;
        w = coast.w;
        line = coast.line;
        k = coast.scale;
        clear = Math.max(coast.inset, coast.title) + 8;
        accent = BayCoast.accent(ui);
        bird = night ? Ui.mix(0xff10163a, sun.sky[3], .35f) : Ui.mix(0xff33426f, sun.haze, .12f);
        birdLight = Ui.mix(bird, sun.lit, night ? .35f : .72f);
        ray = new LinearGradient(0, 0, 1, 0, new int[]{0xe6fff3c4, 0x66ffe39a, 0x00ffe08a}, new float[]{0, .35f, 1}, CLAMP);
        skin = new LinearGradient(0, -5, 0, 4, new int[]{Ui.mix(0xff8fb4e0, sun.edge, .25f), Ui.mix(0xff3f649c, sun.deep, .2f), Ui.mix(0xff345489, sun.deep, .3f)}, new float[]{0, .4f, 1}, CLAMP);
        lamp = new RadialGradient(0, 0, 1, new int[]{0xffffffff, 0xd9fff0bd, 0x55ffcf74, 0x00ffb765}, new float[]{0, .12f, .4f, 1}, CLAMP);
        warm = glow(0xffffa844);
        lime = glow(0xffd8ff7a);
        smoke = glow(Ui.mix(sun.lit, sun.shade, night ? .5f : .18f));
        for (int i = 0; i < bursts.length; i++) bursts[i] = glow(spark(i));
    }

    private static RadialGradient glow(int color) {
        return new RadialGradient(0, 0, 1, new int[]{color, Ui.alpha(color, .44f), color & 0xffffff}, new float[]{0, .45f, 1}, CLAMP);
    }

    /** party counts the seconds since the last arrival, and is negative when nobody is celebrating. */
    void turn(float t, float party) {
        boolean feast = party >= 0 && party < PARTY;
        float a = t * .72f - .5f;
        if (feast) a += 5.6f * ease(0, 1.8f, party);
        beamX = (float) Math.cos(a);
        beamY = sin(a);
        float burst = feast ? ease(0, .18f, party) * (1 - ease(.35f, 1.7f, party)) : 0;
        beam = night ? .85f + burst : burst;
        flash = burst * .3f;
        if (night && feast) for (int i = 0; i < SHELLS.length; i++) {
            float age = party - SHELLS[i][0] - .45f;
            if (age > 0) flash = Math.max(flash, .55f * ease(0, .06f, age) * (1 - ease(.1f, 1.1f, age)));
        }
    }

    // Sky

    void sky(Canvas c, float t, float wind, float party) {
        if (night) twinkle(c, t);
        else flock(c, t, wind);
        int event = event(t);
        float age = age(t);
        if (event >= 0 && night && kind(event) == 0) star(c, event, age);
        if (party >= 0 && party < PARTY && night) for (int i = 0; i < SHELLS.length; i++) shell(c, i, party - SHELLS[i][0]);
    }

    private int event(float t) { return t < FIRST ? -1 : (int) ((t - FIRST) / EVERY); }
    private float age(float t) { return (t - FIRST) % EVERY; }
    private int kind(int event) { return (event + seed) & 1; }

    private void twinkle(Canvas c, float t) {
        for (int i = 0; i < 9; i++) {
            float a = .5f + .5f * sin(t * (.9f + .8f * seed(i)) + i * 4.1f);
            float x = w * (.06f + .9f * seed(i + 31)), y = coast.inset * .6f + (line - coast.inset * .6f - 78 * k) * seed(i + 77);
            if (coast.text(x, y) || Math.abs(x - coast.sx) < coast.radius * 1.5f && Math.abs(y - coast.sy) < coast.radius * 1.5f) continue;
            fill(sun.spark, .9f * sun.stars);
            glint(c, x, y, .8f + a * a * 3);
        }
    }

    private void flock(Canvas c, float t, float wind) {
        float x = w * .335f + 20 * sin(t * .13f), y = coast.sy < line - 60 ? line - 84 * k : coast.sy - 20;
        for (int i = 0; i < 5; i++) {
            float back = i == 0 ? 0 : (i + 1) / 2, side = i % 2 == 0 ? 1 : -1;
            float px = x - back * 13 - 3 * side + 3 * sin(t * .5f + i * 1.7f), py = y + back * side * 6.4f + 3 * sin(t * .43f + i * 1.1f) - Math.abs(wind) * 3;
            gull(c, px, py, .82f - .09f * back, t * (6.1f + .5f * seed(i)) + i * 1.9f, sail(t * .55f + i * .8f), -.10f + wind * .12f);
        }
        // One of them keeps to itself.
        float a = t * .21f + 1;
        gull(c, w * .80f + 34 * (float) Math.cos(a), line - 62 * k + 9 * sin(a * 2), .56f, t * 5.4f, sail(t * .4f), .1f * sin(a));
    }
    /** Some beats, then a glide. */
    private static float sail(float t) { return ease(-.35f, .35f, sin(t)); }

    /** Wings of two bones: the hand follows the arm with a delay, which is what makes a beat look like one. */
    private void gull(Canvas c, float x, float y, float size, float phase, float beat, float tilt) {
        c.save();
        c.translate(x, y);
        c.rotate((float) Math.toDegrees(tilt));
        c.scale(size, size);
        float arm = .34f * (1 - beat) + beat * (.12f + .72f * sin(phase)), hand = -.12f * (1 - beat) + beat * (-.10f + .86f * sin(phase - 1.05f));
        float lift = -beat * .9f * sin(phase);
        c.translate(0, lift);
        for (int side = -1; side < 2; side += 2) {
            float reach = side < 0 ? .86f : 1, ex = side * 5.4f * reach * (float) Math.cos(arm), ey = -5.4f * sin(arm);
            float tx = ex + side * 7.2f * reach * (float) Math.cos(hand), ty = ey - 7.2f * sin(hand);
            fill(bird);
            begin(side * .3f, -1.1f);
            path.quadTo(ex * .55f, ey * .8f - 1.5f, ex, ey - .7f);
            path.quadTo((ex + tx) * .5f, (ey + ty) * .5f - .8f, tx, ty);
            path.quadTo((ex + tx) * .5f - side * .6f, (ey + ty) * .5f + 1.1f, ex - side * .3f, ey + 1.5f);
            path.quadTo(ex * .5f, ey * .6f + 1.7f, side * .2f, 1.1f);
            finish(c);
        }
        fill(birdLight);
        begin(-3.8f, .5f);
        path.quadTo(-.6f, -1.7f, 3, -.6f);
        path.quadTo(4.3f, -.4f, 4.9f, .3f);
        path.quadTo(1, 2.1f, -3.8f, .5f);
        finish(c);
        c.restore();
    }

    private void star(Canvas c, int event, float age) {
        float f = age / .95f;
        if (f >= 1) return;
        float x = w * (.30f + .34f * seed(event + 3)) + 96 * f, y = clear + 14 * seed(event + 9) + 34 * f, tail = 52 * sin(PI * Math.min(1, f * 1.15f));
        c.save();
        c.translate(x, y);
        c.rotate(180 + 22.6f);
        c.scale(tail, 1);
        shader(ray);
        p.setAlpha(Math.round(255 * sin(PI * f)));
        begin(0, -.9f);
        path.lineTo(1, 0);
        path.lineTo(0, .9f);
        finish(c);
        c.restore();
        fill(0xffffffff, sin(PI * f));
        glint(c, x, y, 3.4f);
    }

    /** When it leaves, where it opens, how wide and in which color. */
    private static final float[][] SHELLS = {{.25f, .20f, 112, 37, 0}, {.85f, .41f, 134, 48, 3}, {1.35f, .10f, 138, 34, 2}, {1.95f, .31f, 104, 42, 1}, {2.55f, .53f, 124, 38, 0}};
    private static int spark(int index) {
        int color = (int) SHELLS[index][4];
        return color == 1 ? 0xffc9b8ff : FLAGS[color];
    }
    private void shell(Canvas c, int index, float age) {
        if (age < 0 || age > 2.1f) return;
        float[] s = SHELLS[index];
        float x = w * s[1], top = Math.max(56 * k, Math.min(line - clear - .8f * s[3], s[2] * k)), y = line - top, rise = .45f;
        int color = spark(index);
        if (age < rise) {
            float f = age / rise, at = y + (top - 30 * k) * (1 - f) * (1 - f);
            line(c, x, at, x, at + 11 * (1 - f) + 2, 1.3f, Ui.alpha(0xffffe2a8, .9f));
            return;
        }
        float f = (age - rise) / 1.65f, open = 1 - (1 - f) * (1 - f) * (1 - f), fade = 1 - ease(.45f, 1, f), r = s[3] * open;
        light(c, x, y, s[3] * 1.5f, bursts[index], .34f * (1 - ease(0, .4f, f)));
        for (int ring = 0; ring < 2; ring++) for (int i = 0; i < 18; i++) {
            // No two sparks fly equally far, and the farther they are the more they hang.
            float a = (i + ring * .5f + .5f * seed(i + 37 * index)) * 2 * PI / 18, far = r * (ring == 0 ? .80f + .28f * seed(i + 19 * index) : .40f + .26f * seed(i + 11 * index)), fall = (12 + 12 * seed(i + 5 * index)) * f * f;
            float dx = (float) Math.cos(a), dy = sin(a), spark = .6f + .4f * sin(age * 31 + i * 2.7f);
            float near = Math.max(0, far - s[3] * (.42f - .30f * f));
            // The tail stays higher than the head while the spark falls.
            line(c, x + dx * near, y + dy * near + fall * .5f, x + dx * far, y + dy * far + fall, (ring == 0 ? 2 : 1.4f) * (1 - .45f * f),
                    Ui.alpha(ring == 0 ? color : 0xfffff2cf, fade * spark));
        }
    }
    private void light(Canvas c, float x, float y, float r, RadialGradient glow, float alpha) {
        if (alpha <= .004f) return;
        c.save();
        c.translate(x, y);
        c.scale(r, r);
        shader(glow);
        p.setAlpha(Math.round(255 * Math.min(1, alpha)));
        c.drawCircle(0, 0, 1, p);
        c.restore();
    }

    // Water

    /** Far away, so it is drawn before the land. */
    void far(Canvas c, float t) {
        float f = (t * .0052f + .22f) % 1, x = w * (.40f + .24f * f), y = line + 1.3f + .25f * sin(t * 1.3f), a = clamp(Math.min(f, 1 - f) * 14);
        c.save();
        c.translate(x, y);
        c.scale(.8f * k, .8f * k);
        c.rotate(1.2f * sin(t * 1.1f));
        fill(Ui.mix(0xff2b3b6b, sun.haze, .35f), a);
        begin(-9, -3); path.quadTo(0, -2, 10, -4.6f); path.quadTo(8.6f, 0, 7, .6f); path.lineTo(-7.6f, .6f); finish(c);
        fill(Ui.mix(0xfffff0d8, sun.haze, night ? .55f : .25f), a);
        c.drawRect(-5.6f, -7, -.8f, -2.5f, p);
        fill(Ui.mix(0xffe0664c, sun.haze, .25f), a);
        c.drawRect(-6.2f, -8, -.2f, -6.8f, p);
        line(c, 2.4f, -3, 2.4f, -12, .6f, Ui.alpha(Ui.mix(0xff2b3b6b, sun.haze, .3f), a));
        line(c, 2.4f, -11, 7.6f, -4, .35f, Ui.alpha(Ui.mix(0xff2b3b6b, sun.haze, .3f), a));
        c.restore();
        if (night) light(c, x + 2 * k, y - 10 * k, 5, warm, .9f * a * (.7f + .3f * sin(t * 2.2f)));
        dash(c, x - 7, y + 1.4f, 15, .7f);
    }

    void near(Canvas c, float t) {
        int event = event(t);
        if (event < 0) return;
        if (!night) { if (kind(event) == 0) dolphin(c, event, age(t)); }
        else if (kind(event) == 1) fireflies(c, t, age(t));
    }

    private void dolphin(Canvas c, int event, float age) {
        float way = seed(event + 40) > .5f ? 1 : -1, from = w * (way > 0 ? .60f : .86f), y = line + (coast.h - line) * .37f, size = .92f * k;
        for (int i = 0; i < 2; i++) {
            float f = (age - i * 1.15f) / 1.05f, x = from + way * 44 * i;
            if (f < -.02f || f > 1.7f) continue;
            for (int end = 0; end < 2; end++) splash(c, x + way * 34 * end, y, (f - end * .93f) / .7f, size);
            if (f < 0 || f > 1) continue;
            float px = x + way * 34 * f, py = y - 21 * size * 4 * f * (1 - f) + 5, angle = (float) Math.toDegrees(Math.atan2(-21 * size * 4 * (1 - 2 * f), 34));
            c.save();
            c.clipRect(px - 60, y - 60, px + 60, y + .5f);
            c.translate(px, py);
            c.scale(way * size, size);
            c.rotate(angle);
            float bend = 3.2f * (1 - 2 * f);
            shader(skin);
            begin(13.6f, .8f);
            path.quadTo(11, -1.4f, 9, -1.9f); path.quadTo(5.4f, -4.4f, 0, -4.1f);
            path.quadTo(-1.6f, -7.4f, -5, -7.8f); path.quadTo(-4, -5.2f, -4.2f, -3.4f);
            path.quadTo(-9, -1.8f - bend * .3f, -13, -bend); path.quadTo(-15.4f, -3.4f - bend, -17.6f, -3 - bend);
            path.quadTo(-15.8f, -.9f - bend, -15.6f, .2f - bend); path.quadTo(-16.4f, 2 - bend, -16.6f, 3 - bend); path.quadTo(-14, 2.2f - bend, -12.4f, 1.1f - bend);
            path.quadTo(-6, 3.4f, 1, 3.2f); path.quadTo(8, 3, 13.6f, .8f);
            finish(c);
            fill(Ui.mix(0xfff2f7ff, sun.shoal, .12f), .92f);
            begin(12.6f, 1); path.quadTo(5, 1.2f, -4, 2.6f); path.quadTo(1, 3.6f, 6, 2.9f); path.quadTo(10, 2.3f, 12.6f, 1); finish(c);
            fill(Ui.mix(0xff27406f, sun.deep, .3f));
            begin(4.6f, 1.8f); path.quadTo(2.6f, 5.6f, -.6f, 6.4f); path.quadTo(.4f, 3.6f, 1.6f, 1.9f); finish(c);
            c.drawCircle(9.2f, -.2f, .5f, p);
            c.restore();
        }
    }
    /** f runs from 0 to 1 while the drops fall and the ring opens. */
    private void splash(Canvas c, float x, float y, float f, float size) {
        if (f <= 0 || f >= 1) return;
        fill(sun.spark, .9f * (1 - f));
        for (int i = 0; i < 9; i++) {
            float side = (i - 4) / 4f, up = (9 + 9 * seed(i + 2)) * size * 4 * f * (1 - f);
            if (up > .4f) c.drawCircle(x + side * (3 + 13 * f) * size, y - up, (1.35f - .7f * f) * size, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f * (1 - f) + .3f);
        float r = (4 + 22 * f) * size;
        c.drawOval(x - r, y - r * .26f, x + r, y + r * .26f, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void fireflies(Canvas c, float t, float age) {
        float life = ease(0, 1.4f, age) * (1 - ease(7.5f, 9.5f, age));
        if (life <= 0) return;
        for (int i = 0; i < 11; i++) {
            float x = (6 + 78 * seed(i + 4)) * k + 9 * sin(t * (.4f + .3f * seed(i)) + i), y = line - (2 + 38 * seed(i + 14)) * k + 7 * sin(t * (.6f + .3f * seed(i + 7)) + i * 2);
            float pulse = life * ease(-.2f, .8f, sin(t * (1.4f + seed(i + 21)) + i * 1.9f));
            light(c, x, y, 5.4f, lime, .55f * pulse);
            fill(0xfffbffd2, pulse);
            c.drawCircle(x, y, .85f, p);
        }
    }

    // Village

    /** Everything that moves on land. The canvas already follows the parallax of the village. */
    void village(Canvas c, float t, float wind, float party) {
        if (night) windows(c, t);
        smoke(c, t, wind);
        laundry(c, t, wind);
        if (party >= 0 && party < PARTY) {
            flags(c, t, party);
            if (!night) alarm(c, party);
        }
    }
    private void windows(Canvas c, float t) {
        float[] at = coast.lamps;
        for (int i = 0; i < BayCoast.LAMPS; i++) {
            float x = at[i * 3], y = at[i * 3 + 1], on = ease(-.07f, .07f, sin(t * (.10f + .09f * seed(i + 60)) + at[i * 3 + 2] * 2 * PI));
            if (on <= 0 || y == 0) continue;
            light(c, x + k, y + 1.5f * k, 5.5f * k, warm, .34f * on);
            fill(0xffffd07c, on);
            c.drawRect(x, y, x + 2.1f * k, y + 3.1f * k, p);
        }
    }
    private void smoke(Canvas c, float t, float wind) {
        for (int i = 0; i < 6; i++) {
            float f = (t * .115f + i / 6f) % 1, x = (22.6f + 17 * f * f + 2.6f * sin(f * 7 - t * .7f) * f + 20 * wind * f * f) * k, y = line - (41 + 32 * f) * k;
            light(c, x, y, (1.8f + 7.6f * f) * k, smoke, .62f * sin(PI * Math.min(1, .06f + f * 1.06f)) * (1 - f * .6f));
        }
    }
    private void laundry(Canvas c, float t, float wind) {
        // Across the alley, from one house to the other.
        float x = 48.8f * k, y = line - 13.6f * k;
        line(c, x, y, x + 7 * k, y + .3f * k, .35f, Ui.alpha(coastInk(), .8f));
        for (int i = 0; i < 3; i++) {
            float at = x + (.75f + 1.95f * i) * k, sway = (.3f * sin(t * 2.6f + i) + 1.1f * wind) * k, drop = (i == 1 ? 3.8f : i == 0 ? 3 : 2.2f) * k;
            fill(Ui.mix(i == 0 ? 0xffffffff : i == 1 ? 0xffff8a70 : 0xff8ecbe0, sun.veil, sun.cover));
            begin(at, y + .1f * k); path.lineTo(at + 1.6f * k, y + .2f * k);
            path.lineTo(at + 1.6f * k + sway, y + drop); path.lineTo(at + sway, y + drop); finish(c);
        }
    }
    private int coastInk() { return night ? 0xff10173c : 0xff2a3f63; }

    /** Two garlands run down from the bell tower, wave for a while and are pulled in again. */
    private void flags(Canvas c, float t, float party) {
        float out = ease(.1f, 1.1f, party) * (1 - ease(PARTY - .9f, PARTY, party));
        garland(c, t, out, 45.5f, -65, 121, -4.6f, 13, 12);
        garland(c, t, out, 45.5f, -65, 9, -36, 9, 7);
    }
    private void garland(Canvas c, float t, float out, float x, float y, float endX, float endY, float sag, int count) {
        for (int i = 0; i < count; i++) {
            float f = (i + .5f) / count, g = f + .72f / count;
            if (f > out) return;
            float ax = x + (endX - x) * f, ay = y + (endY - y) * f + sag * 4 * f * (1 - f), bx = x + (endX - x) * g, by = y + (endY - y) * g + sag * 4 * g * (1 - g);
            float swing = .9f * sin(t * 4.2f + i * .9f), pop = ease(f - .02f, f + .12f, out);
            line(c, ax * k, line + ay * k, bx * k, line + by * k, .5f, Ui.alpha(coastInk(), .7f));
            fill(i % 4 == 2 ? accent : FLAGS[i % 4]);
            begin(ax * k, line + ay * k); path.lineTo(bx * k, line + by * k);
            path.lineTo(((ax + bx) / 2 + swing) * k, line + ((ay + by) / 2 + 5.6f * pop) * k); finish(c);
        }
    }
    /** By day the whole flock of the quay takes off, at night only the light answers. */
    private void alarm(Canvas c, float party) {
        for (int i = 0; i < 8; i++) {
            float age = party - .15f - .16f * i;
            if (age < 0 || age > 3.6f) continue;
            float from = (52 + 9 * i) * k, x = from + age * (17 + 9 * seed(i + 8)) * (i % 3 == 0 ? -.35f : 1), climb = age * 15 + age * age * 9;
            // They are gone before they reach the title.
            float y = line - 2 * k - climb, far = ease(clear, clear + 24, y);
            if (far > 0) gull(c, x, y, (.5f + .5f * Math.min(1, age * .5f) * (.6f + .4f * seed(i))) * far, age * 15 + i * 2, 1, -.35f);
        }
    }

    // Lighthouse

    void lighthouse(Canvas c, float t, float party) {
        if (beam <= .01f) return;
        float x = coast.tower, y = coast.lamp;
        for (int side = 1; side > -2; side -= 2) {
            float across = beamX * side, toward = Math.max(0, -beamY * side), reach = (26 + 190 * Math.abs(across)) * k;
            c.save();
            c.translate(x, y);
            c.rotate((float) Math.toDegrees(Math.atan2(7 + 46 * toward, across * 150)));
            c.scale(reach, 1);
            shader(ray);
            p.setAlpha(Math.round(255 * Math.min(1, beam) * (.16f + .46f * Math.abs(across)) * (side > 0 ? 1 : .55f)));
            float wide = (3 + 15 * Math.abs(across) + 20 * toward) * k;
            begin(0, -1.6f * k); path.lineTo(1, -wide); path.lineTo(1, wide); path.lineTo(0, 1.6f * k); finish(c);
            c.restore();
        }
        // Straight into our eyes, for a moment.
        float glare = (float) Math.pow(Math.max(0, -beamY), 18), size = (17 + 30 * glare + 34 * flash) * k;
        c.save();
        c.translate(x, y);
        c.scale(size, size);
        shader(lamp);
        p.setAlpha(Math.round(255 * Math.min(1, beam * (.55f + .45f * glare))));
        c.drawCircle(0, 0, 1, p);
        c.restore();
        if (glare > .05f || party >= 0 && party < 1.4f) {
            fill(0xffffffff, Math.min(1, glare + flash * 2.4f));
            glint(c, x, y, (10 + 15 * glare + (night ? 30 : 12) * flash) * k);
        }
    }
}
