package io.github.hoffo1987.riva;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;

/**
 * The guide, played on a phone that stands on the shore. Each one is a short story that runs once and stops
 * on the moment that explains the gesture. That moment is also all there is without animations.
 */
abstract class Lesson extends Vista {
    /** Half of the phone and of its screen, and where they begin and end. */
    private static final float BODY = 47, GLASS = 42.6f, HEAD = 9, FOOT = 187, SKY = 13.4f, LOW = 182.6f;
    private static final float LEDGE = 180;
    /** The size the icon of the app is recorded at. */
    private static final float ICON = 16;

    final Ui u;
    /** The icon people look for in the list of apps. */
    final Drawable app;
    private final RivaIcon tick;
    private final float length;
    /** Where the light comes from: 1 with the sun on the right, -1 on the left. */
    private final float sun;

    private Lesson(Ui u, Drawable app, Hour day, Hour dark, float sun, float length) {
        super(u, day, dark);
        this.u = u;
        this.app = app;
        this.length = length;
        this.sun = sun;
        tick = new RivaIcon("tick", u.onSail, 24);
        app.setBounds(0, 0, 96, 96);
    }
    @Override float story() { return length; }

    static Lesson share(Ui u, Drawable app) { return new Share(u, app); }
    static Lesson paste(Ui u, Drawable app) { return new Paste(u, app); }
    static Lesson slides(Ui u, Drawable app) { return new Slides(u, app); }
    static Lesson files(Ui u, Drawable app) { return new Files(u, app); }
    static Lesson battery(Ui u, Drawable app, String free, String saver) { return new Battery(u, app, free, saver); }

    /** Sheets up to 9 belong to each lesson. */
    private static final int PHONE = 10, APP = 11, PHOTO = 12, HAND = 16;

    // Stage

    /** The coast, the wall where the phone stands, and its shadow. */
    void shore(Canvas c, float side, float sx, float sy) {
        float l = -half - 14, r = half + 14;
        sky(c, 120, sx, sy, night ? 13 : 17);
        cloud(c, -half * .62f * side, 34, .62f);
        cloud(c, half * .8f * side, 62, .5f);
        hills(c, 120, 1.05f, side);
        sea(c, 120, 192, sx);
        shader(new LinearGradient(0, LEDGE - 5, 0, LEDGE + 11, lit(0xfffce3c0, .06f), lit(0xfff3cba4, .06f), CLAMP));
        c.drawRect(l, LEDGE - 5, r, LEDGE + 11, p);
        fill(0x66fff8e4);
        c.drawRect(l, LEDGE - 5, r, LEDGE - 4, p);
        // The slabs run towards whoever looks.
        for (float x = -half * .86f; x < r; x += half * .43f) {
            begin(x, LEDGE - 4);
            q.lineTo(x * 1.09f, LEDGE + 10);
            trace(c, .5f, 0x2a803a58);
        }
        fill(lit(0xffffecd0, .1f));
        c.drawRect(l, LEDGE + 10, r, LEDGE + 14.6f, p);
        stones(c, l, LEDGE + 14.6f, r, 214, 11, lit(0xffd9a183, .04f));
        fill(0x33401c50);
        c.drawRect(l, LEDGE + 14.6f, r, LEDGE + 16, p);
        // The sun is behind the phone: its shadow comes forward, away from the light.
        fill(by(0x4c803a58, 0x66080a24));
        shape(c, -BODY + 5, FOOT - 3, BODY - 5, FOOT - 3, BODY - 2 - 17 * sun, LEDGE + 10, -BODY + 2 - 17 * sun, LEDGE + 10);
        fill(by(0x66602a50, 0x77080a24));
        c.drawOval(-BODY + 1, FOOT - 3, BODY - 1, FOOT + 2, p);
    }

    @Override void draw(Canvas c, int sheet) {
        if (sheet == PHONE) {
            int edge = by(0xff0e1a3e, 0xff090e22);
            c.save();
            c.scale(sun, 1);
            // The keys are always on the right.
            for (int i = 0; i < 2; i++) box(c, sun > 0 ? BODY - 2 : -BODY - 1.1f, 52 + i * 21, sun > 0 ? BODY + 1.1f : -BODY + 2, 64 + i * 26, 1, sun > 0 ? by(0xffd98f86, 0xff6d577a) : by(0xff2c3d74, 0xff222c56));
            shader(new LinearGradient(-BODY, 60, BODY, 0, new int[]{by(0xff46598f, 0xff39467a), by(0xff1b2c5c, 0xff141c40), by(0xff33447c, 0xff2a3562), by(0xffffb18a, 0xff8a6a86), by(0xffffdcae, 0xffc0a0ac)}, new float[]{0, .4f, .7f, .92f, 1}, CLAMP));
            c.drawRoundRect(-BODY, HEAD, BODY, FOOT, 14.6f, 14.6f, p);
            fill(edge);
            c.drawRoundRect(-BODY + 1.3f, HEAD + 1.3f, BODY - 1.3f, FOOT - 1.3f, 13.4f, 13.4f, p);
            c.restore();
        } else if (sheet == HAND || sheet == HAND + 1) {
            hand(c, sheet == HAND ? sun : -sun);
        } else if (sheet == APP) {
            c.scale(ICON / 96f, ICON / 96f);
            app.draw(c);
        } else photo(c, 1, 1, sheet - PHOTO);
    }

    /** Everything after this is on the screen, until off. */
    void on(Canvas c, int color) {
        sheet(c, PHONE, -BODY - 2, HEAD - 1, BODY + 2, FOOT + 1);
        c.save();
        q.rewind();
        q.addRoundRect(-GLASS, SKY, GLASS, LOW, 10.4f, 10.4f, android.graphics.Path.Direction.CW);
        c.clipPath(q);
        fill(color);
        c.drawRect(-GLASS, SKY, GLASS, LOW, p);
    }
    void off(Canvas c) {
        fill(by(0xff0e1a3e, 0xff090e22));
        c.drawCircle(0, SKY + 5.4f, 2, p);
        fill(Ui.alpha(u.ink, .5f));
        c.drawRoundRect(-12, LOW - 3.4f, 12, LOW - 2.2f, .6f, .6f, p);
        c.restore();
        // Light across the glass.
        fill(0x0dffffff);
        begin(sun * (GLASS - 4), SKY + 1);
        q.lineTo(sun * GLASS, SKY + 12);
        q.lineTo(sun * GLASS, SKY + 70);
        q.lineTo(sun * (GLASS - 34), SKY);
        end(c);
    }

    // Parts

    /** How far something that starts at a moment and takes a while has come. */
    static float at(float t, float from, float takes) { return ease((t - from) / takes); }
    static float spring(float t, float from, float takes) { return Motion.SOFT.getInterpolation(Math.max(0, Math.min(1, (t - from) / takes))); }
    /** The seal of something saved, the only thing that bounces. */
    static float seal(float t, float from) { return Motion.SEAL.getInterpolation(Math.max(0, Math.min(1, (t - from) / .9f))); }
    static float pop(float t, float from) { return Motion.LIVELY.getInterpolation(Math.max(0, Math.min(1, (t - from) / .9f))); }

    void bar(Canvas c, float x, float y, float w, float h, int color) {
        fill(color);
        c.drawRoundRect(x, y, x + w, y + h, h / 2, h / 2, p);
    }
    void box(Canvas c, float l, float t, float r, float b, float round, int color) {
        fill(color);
        c.drawRoundRect(l, t, r, b, round, round, p);
    }
    void icon(Canvas c, RivaIcon icon, float x, float y, float size) {
        c.save();
        c.translate(x - size / 2, y - size / 2);
        c.scale(size / 24, size / 24);
        icon.draw(c);
        c.restore();
    }
    void app(Canvas c, float x, float y, float size) {
        c.save();
        c.translate(x - size / 2, y - size / 2);
        c.scale(size / ICON, size / ICON);
        sheet(c, APP, 0, 0, ICON, ICON);
        c.restore();
    }
    void picture(Canvas c, float x, float y, float w, float h, int which) {
        c.save();
        c.translate(x, y);
        photo(c, w, h, which);
        c.restore();
    }
    /** The tick of something saved. */
    void done(Canvas c, float x, float y, float size, float f) {
        if (f <= 0) return;
        c.save();
        c.translate(x, y);
        c.scale(f, f);
        Forms.trace(q, Forms.Kind.SHELL, Forms.Kind.SHELL, 0, 0, 0, size * .64f, 0);
        fill(u.surface);
        c.drawPath(q, p);
        Forms.trace(q, Forms.Kind.SHELL, Forms.Kind.SHELL, 0, 0, 0, size * .5f, 0);
        fill(u.sail);
        c.drawPath(q, p);
        icon(c, tick, 0, 0, size * .66f);
        c.restore();
    }
    /** The hand that shows the gesture, with its fingertip at x, y. It comes from below and goes back there: seen from 0 to 1. */
    void finger(Canvas c, float x, float y, float seen, float press) { finger(c, x, y, 24, seen, press); }
    /** lean is where the arm comes from, in degrees from straight below: to the right, or to the left with the other hand when negative. */
    void finger(Canvas c, float x, float y, float lean, float seen, float press) {
        if (seen <= 0) return;
        boolean down = press > 0 && press < 1;
        if (down) {
            fill(Ui.alpha(u.accent, .5f * (1 - press)));
            c.drawCircle(x, y, 5 + 13 * press, p);
        }
        float side = lean < 0 ? -1 : 1, a = lean * side * PI / 180;
        // Out of the picture by the shorter way.
        float away = Math.min((HIGH + 8 - y) / (float) Math.cos(a), (half + 14 - x * side) / Math.max(.01f, sin(a)));
        c.save();
        c.translate(x, y);
        c.scale(side, 1);
        c.rotate(-lean * side);
        c.translate(0, away * (1 - seen));
        if (down) {
            float s = 1 - .07f * sin(PI * Math.min(1, press * 2));
            c.scale(s, s);
        }
        sheet(c, lean < 0 ? HAND + 1 : HAND, -18, -8, 34, arm() + 4);
        c.restore();
    }
    /** From the fingertip to the end of the sleeve, which is always out of the picture. */
    private float arm() { return half < 150 ? half * 1.16f + 6 : 210; }
    /** For something in the middle of the phone: from beside it, or from below when the picture is wide and its edge far away. */
    float beside() { return half < 150 ? 60 : 48; }
    /** A right hand seen from the back, the index stretched and the sleeve of a sailor. light is the side it comes from. */
    private void hand(Canvas c, float light) {
        float end = arm();
        int skin = lit(0xffe9a27c, .34f), dim = lit(0xffc67a68, .30f), warm = lit(0xffffd0a4, .42f), cotton = by(0xfffff3e0, 0xff8d90b8), blue = by(0xff24407c, 0xff5a6196);
        c.save();
        c.translate(-2.2f * light, 3);
        fill(by(0x300c1640, 0x200c1640));
        palm(c);
        c.restore();
        fill(cotton);
        sleeve(c, 54, end);
        fill(blue);
        for (float y = 64; y < end - 4; y += 8.4f) sleeve(c, y, y + 3.8f);
        fill(by(0x30401c50, 0x40080a24));
        if (light > 0) shape(c, 0, 58, 5, 58, 4, end, -2, end); else shape(c, 17, 58, 22, 58, 24, end, 18, end);
        fill(skin);
        palm(c);
        // What the light behind the phone finds: one edge of the index and of the hand.
        fill(warm);
        if (light > 0) {
            begin(1.6f, -2.6f);
            q.cubicTo(3.2f, -2, 3.9f, -.6f, 3.9f, 1.2f);
            q.cubicTo(4, 8, 4.6f, 14, 4.8f, 20);
            q.cubicTo(3.6f, 14, 2.8f, 5, 1.6f, -2.6f);
            end(c);
            begin(21, 22.7f);
            q.cubicTo(23.4f, 22.5f, 25.1f, 24.4f, 25, 27.6f);
            q.cubicTo(25.2f, 38, 21.6f, 43, 20.4f, 52);
            q.cubicTo(20.2f, 43, 24.4f, 33, 21, 22.7f);
            end(c);
        } else {
            begin(-1.6f, -2.6f);
            q.cubicTo(-3.2f, -2, -3.9f, -.6f, -3.9f, 1.2f);
            q.cubicTo(-4.2f, 10, -5.2f, 21, -4.6f, 31.8f);
            q.cubicTo(-3.4f, 21, -2.6f, 8, -1.6f, -2.6f);
            end(c);
            begin(-8.8f, 25.7f);
            q.cubicTo(-10.2f, 25.6f, -11.3f, 26.6f, -11.4f, 28.4f);
            q.cubicTo(-11.6f, 32.6f, -8.6f, 37, -5.4f, 41.6f);
            q.cubicTo(-7, 36, -10, 31, -8.8f, 25.7f);
            end(c);
        }
        begin(4.8f, 20);
        q.quadTo(4.6f, 26, 6.4f, 31);
        q.moveTo(12.6f, 21);
        q.quadTo(12, 26, 13, 30.4f);
        q.moveTo(19.4f, 23.6f);
        q.quadTo(18.6f, 27.6f, 19, 31);
        q.moveTo(-4.6f, 31.8f);
        q.quadTo(-4.4f, 35.6f, -1.8f, 38.6f);
        q.moveTo(-1.7f, 11.6f);
        q.quadTo(.2f, 10.6f, 2, 11.6f);
        trace(c, .9f, dim);
        box(c, -2.2f, -1.9f, 2.2f, 3.4f, 2.1f, lit(0xffffdcc6, .4f));
        box(c, -1.4f, 49.6f, 23.4f, 58.6f, 2.4f, blue);
        box(c, -1.4f, 49.6f, 23.4f, 57, 2.4f, cotton);
    }
    /** A round of the sleeve, from one height to another. */
    private void sleeve(Canvas c, float from, float to) {
        float a = (from - 54) / 40, b = (to - 54) / 40;
        begin(-a, from);
        q.quadTo(11, from + 2.6f, 22 + a, from);
        q.lineTo(22 + b, to);
        q.quadTo(11, to + 2.6f, -b, to);
        end(c);
    }
    private void palm(Canvas c) {
        begin(-3.9f, 1.2f);
        q.cubicTo(-3.9f, -4.4f, 3.9f, -4.4f, 3.9f, 1.2f);
        q.cubicTo(4, 8, 4.6f, 14, 4.8f, 20);
        q.cubicTo(5.6f, 15.6f, 12.4f, 15.8f, 12.6f, 21);
        q.cubicTo(13.6f, 17.8f, 19.4f, 18.6f, 19.4f, 23.6f);
        q.cubicTo(20.6f, 21.4f, 25.2f, 22.6f, 25, 27.6f);
        q.cubicTo(25.2f, 38, 21.6f, 43, 20.4f, 52);
        q.lineTo(1.6f, 52);
        q.cubicTo(.6f, 47.4f, -2.6f, 45.6f, -5.4f, 41.6f);
        q.cubicTo(-8.6f, 37, -11.6f, 32.6f, -11.4f, 28.4f);
        q.cubicTo(-11, 24.8f, -7.2f, 25, -6.6f, 28);
        q.cubicTo(-6.2f, 30.2f, -5.4f, 31.4f, -4.6f, 31.8f);
        q.cubicTo(-5.2f, 21, -4.2f, 10, -3.9f, 1.2f);
        end(c);
    }
    void words(Canvas c, String text, float x, float y, float size, boolean bold, int color, Paint.Align align) {
        fill(color);
        p.setTypeface(bold ? u.heavy : u.regular);
        p.setTextSize(size);
        p.setTextAlign(align);
        c.drawText(text, x, y, p);
    }
    /** The line of water of a download, from l to r, with its boat. */
    void water(Canvas c, float l, float r, float y, float f, float t, int color) {
        fill(Ui.alpha(color, .22f));
        c.drawRoundRect(l, y - 1.1f, r, y + 1.1f, 1.1f, 1.1f, p);
        float x = l + (r - l) * f;
        if (f > .02f) {
            begin(l, y);
            float px = l, py = y;
            for (float at = l + 3; at < x; at += 3) {
                float yy = y + 1.1f * sin(at * .5f - t * 7) * Math.min(1, (x - at) / 6);
                q.quadTo(px, py, (px + at) / 2, (py + yy) / 2);
                px = at;
                py = yy;
            }
            q.quadTo(px, py, x, y);
            trace(c, 2.2f, color);
        }
        boat(c, x, y - .4f + .3f * sin(t * 6), .68f, by(0xff1b2c58, 0xffe7e5fb), u.sail, Ui.mix(u.sail, 0xffffffff, .45f));
    }
    /** The boat of the icon at its smallest. y is the water. */
    void boat(Canvas c, float x, float y, float s, int hull, int main, int jib) {
        c.save();
        c.translate(x, y);
        c.scale(s, s);
        c.rotate(-3);
        line(c, 0, -17, 0, -2, .9f, hull);
        fill(main);
        begin(-.7f, -16.4f);
        q.cubicTo(-4.4f, -13.4f, -6.8f, -9.6f, -7.4f, -5.4f);
        q.quadTo(-3.8f, -4, -.7f, -4.6f);
        end(c);
        fill(jib);
        begin(.8f, -14.2f);
        q.cubicTo(4, -11.8f, 6.6f, -8.8f, 7.8f, -5.4f);
        q.quadTo(4.4f, -4.2f, 1.3f, -4.7f);
        q.quadTo(2.6f, -9.4f, .8f, -14.2f);
        end(c);
        fill(hull);
        begin(-7.6f, -3.2f);
        q.quadTo(0, -1.4f, 8.6f, -3.8f);
        q.cubicTo(7.8f, -.8f, 6.4f, 1.2f, 4, 1.2f);
        q.lineTo(-4.4f, 1.2f);
        q.cubicTo(-6.4f, 1.2f, -7.4f, -1, -7.6f, -3.2f);
        end(c);
        c.restore();
    }

    // Lessons

    /** A post, the button to share it, Riva in the list, and back to the post. */
    private static final class Share extends Lesson {
        private final RivaIcon heart, send, keep;
        private final RivaSail far;
        Share(Ui u, Drawable app) {
            super(u, app, Hour.GOLD, Hour.DUSK, 1, 9.4f);
            heart = new RivaIcon("heart", u.ink, 24);
            send = new RivaIcon("share", u.ink, 24);
            keep = new RivaIcon("bookmark", u.ink, 24);
            far = new RivaSail(u);
        }
        @Override void release() { super.release(); if (far != null) far.release(); }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 0) {
                shore(c, 1, half - 32, night ? 44 : 74);
                float x = -half - 2;
                for (int i = 0; i < 6; i++) house(c, x + i * 11, 120 - (i > 3 ? 0 : 2), 10 + i * 5 % 4, 20 - i * 1.6f + i * 7 % 5, (i * 3 + 1) % 4);
                cypress(c, x + 69, 120, 15);
            } else super.draw(c, sheet);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 120, 44, half - 32);
            far.draw(c, half - 30 + 5 * sin(t * .3f), 152 + .6f * sin(t * 1.3f), .4f, 1.5f * sin(t * 1.1f), .5f * sin(t * 2));
            on(c, u.surface);
            post(c);
            float up = spring(t, 1.75f, .8f) * (1 - at(t, 3.7f, .4f)) + spring(t, 8.0f, .8f), panel = spring(t, 4, .8f) * (1 - at(t, 7.1f, .45f));
            fill(Ui.alpha(0xff0a1030, .42f * Math.min(1, Math.max(up, panel))));
            c.drawRect(-GLASS, SKY, GLASS, LOW, p);
            if (panel > 0) panel(c, t, panel);
            if (up > 0) list(c, t, up);
            // First on the button of the post, then on Riva.
            float go = at(t, 2.3f, .6f), again = at(t, 8.2f, .7f);
            off(c);
            if (t < 7) finger(c, -14 - 7 * go, 130.6f + 6.4f * go, at(t, .7f, .4f) * (1 - at(t, 3.6f, .3f)), t < 2.6f ? (t - 1.4f) / .6f : (t - 3.15f) / .6f);
            else finger(c, -21, 137, again, 0);
        }
        private void post(Canvas c) {
            fill(u.sail);
            c.drawCircle(-33.4f, 33, 4.6f, p);
            bar(c, -26, 29.6f, 27, 3, Ui.alpha(u.ink, .82f));
            bar(c, -26, 34.4f, 17, 2.4f, Ui.alpha(u.muted, .5f));
            c.save();
            c.translate(0, 82.5f);
            sheet(c, PHOTO, -GLASS, -36, GLASS, 36);
            c.restore();
            icon(c, heart, -33.6f, 128.6f, 10.6f);
            icon(c, send, -14.4f, 128.6f, 10.6f);
            icon(c, keep, 34, 128.6f, 10.6f);
            bar(c, -38, 139, 52, 3, Ui.alpha(u.ink, .62f));
            bar(c, -38, 145, 68, 2.6f, Ui.alpha(u.muted, .4f));
            bar(c, -38, 150, 42, 2.6f, Ui.alpha(u.muted, .4f));
            fill(Ui.alpha(u.muted, .3f));
            c.drawCircle(-33.4f, 166, 4.6f, p);
            bar(c, -26, 162.6f, 24, 3, Ui.alpha(u.muted, .4f));
        }
        @Override void photo(Canvas c, float w, float h, int which) {
            // The post fills the width of the screen, without the white edge of a print.
            if (w != 1) { super.photo(c, w, h, which); return; }
            c.clipRect(-GLASS, -36, GLASS, 36);
            super.photo(c, 102, 88, 0);
        }
        /** The list of the phone, with Riva pinned in front. */
        private void list(Canvas c, float t, float f) {
            c.save();
            c.translate(0, 76 * (1 - f));
            box(c, -GLASS, 108, GLASS, LOW + 12, 10, u.low);
            bar(c, -7, 111.6f, 14, 1.7f, Ui.alpha(u.muted, .45f));
            bar(c, -36, 118, 34, 3, Ui.alpha(u.ink, .7f));
            float press = t < 7 ? sin(PI * Math.max(0, Math.min(1, (t - 3.15f) / .5f))) : 0, near = t < 7 ? at(t, 2.6f, .4f) : at(t, 8.6f, .5f);
            box(c, -39, 125, -18.2f, 153.6f, 6, Ui.alpha(u.accent, .16f * near + .1f * press));
            for (int i = 1; i < 4; i++) {
                float x = -28.6f + i * 19.2f;
                box(c, x - 7.4f, 129.6f, x + 7.4f, 144.4f, 5, i == 1 ? by(0xffb9e0d4, 0xff3a5f66) : i == 2 ? by(0xffd3cdf2, 0xff4a4a86) : by(0xfff6cdb9, 0xff75505c));
                bar(c, x - 5, 147.6f, 10, 2, Ui.alpha(u.muted, .45f));
            }
            app(c, -28.6f, 137, 15.4f * (1 - .1f * press));
            words(c, "Riva", -28.6f, 151.4f, 5.8f, true, u.ink, Paint.Align.CENTER);
            for (int i = 0; i < 2; i++) {
                box(c, -36, 159 + i * 10, 36, 166.6f + i * 10, 3.8f, u.surface);
                bar(c, -32, 161.8f + i * 10, 24 + i * 9, 2.2f, Ui.alpha(u.muted, .45f));
            }
            c.restore();
        }
        /** Riva answers over the same app. */
        private void panel(Canvas c, float t, float f) {
            float go = at(t, 4.5f, 1.4f), land = pop(t, 5.8f);
            c.save();
            c.translate(0, 76 * (1 - f));
            box(c, -GLASS, 120, GLASS, LOW + 12, 11, u.low);
            bar(c, -7, 123.6f, 14, 1.7f, Ui.alpha(u.muted, .45f));
            bar(c, -36, 132, go < 1 ? 38 : 32, 4, Ui.alpha(u.ink, .86f));
            bar(c, -36, 139.6f, 25, 2.8f, Ui.alpha(u.muted, .5f));
            app(c, 28, 138, 14 * (1 - Math.min(1, land)));
            if (land > 0) {
                c.save();
                c.translate(27.6f, 139);
                c.scale(land, land);
                picture(c, 0, 0, 19, 19, 0);
                c.restore();
                done(c, 18.4f, 147.6f, 8.6f, seal(t, 6.1f));
            }
            water(c, -35, 35, 163, go, t, u.accent);
            c.restore();
        }
    }

    /** The link goes from the clipboard to the field with one touch. */
    private static final class Paste extends Lesson {
        private final RivaIcon link, paste, bare, home, folder, tune, small;
        Paste(Ui u, Drawable app) {
            super(u, app, Hour.DAY, Hour.NIGHT, -1, 7.6f);
            link = new RivaIcon("link", u.onAccent, 24);
            small = new RivaIcon("link", u.muted, 24);
            paste = new RivaIcon("paste", u.onAccent, 24);
            bare = new RivaIcon("paste", u.accent, 24);
            home = new RivaIcon("home", u.onTint, 24).full();
            folder = new RivaIcon("folder", u.muted, 24);
            tune = new RivaIcon("settings", u.muted, 24);
        }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 0) {
                shore(c, -1, -half + 34, night ? 40 : 46);
                lemon(c, half - 33, LEDGE + 1);
            } else if (sheet == 1) bay(c);
            else super.draw(c, sheet);
        }
        /** For whoever waits. */
        private void lemon(Canvas c, float x, float y) {
            c.save();
            c.translate(x, y);
            fill(by(0x55803a58, 0x66080a24));
            c.drawOval(-9, 2.6f, 20, 8.4f, p);
            c.rotate(-9);
            int peel = lit(0xffffd04a, .5f), dim = lit(0xffeda03c, .4f);
            // The leaf is still on it.
            fill(lit(0xff4f8f5c, .24f));
            begin(-10.6f, -1.6f);
            q.cubicTo(-9, -9, -1, -13.6f, 6, -11.8f);
            q.cubicTo(3.4f, -6, -3.4f, -2, -10.6f, -1.6f);
            end(c);
            begin(-10.6f, -1.6f);
            q.quadTo(-4, -7.6f, 3, -10);
            trace(c, .6f, lit(0xffa9cf86, .3f));
            fill(peel);
            begin(-12, .2f);
            q.cubicTo(-8.6f, -8.6f, 5.4f, -9, 10, -2);
            q.quadTo(12, -1.4f, 13.6f, .4f);
            q.quadTo(12, 2, 10.4f, 2.2f);
            q.cubicTo(6, 9, -8, 8.6f, -12, .2f);
            end(c);
            fill(dim);
            begin(13.6f, .4f);
            q.quadTo(12, 2, 10.4f, 2.2f);
            q.cubicTo(6, 9, -8, 8.6f, -12, .2f);
            q.cubicTo(-5, 5.4f, 5, 4.6f, 13.6f, .4f);
            end(c);
            fill(0x80fff6c0);
            c.drawOval(-7, -4.6f, -.6f, -2, p);
            c.restore();
        }
        /** Home, as it is above the link. */
        private void bay(Canvas c) {
            int[] sky = hour.sky;
            shader(new LinearGradient(0, SKY, 0, 58, new int[]{sky[1], sky[2], sky[3]}, null, CLAMP));
            c.drawRect(-GLASS, SKY, GLASS, 59, p);
            fill(night ? 0x22fff6de : 0x55fff0b8);
            c.drawCircle(24, 41, 10.4f, p);
            fill(night ? 0xfffff6de : 0xffffe08c);
            c.drawCircle(24, 41, 6.6f, p);
            fill(Ui.mix(accent, sky[2], .78f));
            begin(-GLASS, 58);
            q.lineTo(-GLASS, 43);
            q.cubicTo(-34, 42, -29, 48.6f, -22, 48);
            q.cubicTo(-14, 47.4f, -8, 54, 4, 58);
            end(c);
            fill(Ui.mix(accent, sky[2], .58f));
            begin(-GLASS, 58);
            q.lineTo(-GLASS, 50);
            q.cubicTo(-34, 49.4f, -30, 55, -18, 58);
            end(c);
            begin(20, 58);
            q.cubicTo(29, 56.6f, 34, 51.4f, GLASS, 51);
            q.lineTo(GLASS, 58);
            end(c);
            shader(new LinearGradient(0, 58, 0, 80, water, deep, CLAMP));
            c.drawRect(-GLASS, 57.6f, GLASS, 84, p);
            fill(0x66fff2c0);
            for (int i = 0; i < 5; i++) wave(c, 17 - i * 1.4f, 60 + i * 3.2f, 14 + i * 2.4f, 1);
            // The wave leaves a line of foam on the page.
            fill(by(0x8cffffff, 0x4cbcd0f4));
            edge(c, -1.5f, 86);
            fill(u.bg);
            edge(c, 0, 90);
        }
        private void edge(Canvas c, float dy, float bottom) {
            begin(-GLASS, bottom);
            q.lineTo(-GLASS, 77 + dy);
            q.cubicTo(-25, 72.4f + dy, -9, 81.4f + dy, 9, 78 + dy);
            q.cubicTo(23, 75.4f + dy, 32, 74.6f + dy, GLASS, 78 + dy);
            q.lineTo(GLASS, bottom);
            end(c);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 120, 44, -half + 34);
            on(c, u.bg);
            sheet(c, 1, -GLASS - 1, SKY - 1, GLASS + 1, 91);
            words(c, "Riva", -36, 35, 13, true, night ? 0xfffbf9ff : 0xff131f4a, Paint.Align.LEFT);
            // A small boat of the same fleet.
            boat(c, -9, 70.4f + .5f * sin(t * 1.6f), 1.16f, fore, 0xfffffaec, u.sail);
            float in = at(t, 1.9f, .8f), row = spring(t, 2.9f, .8f), go = at(t, 3.2f, 1.6f), land = pop(t, 4.8f);
            box(c, -37, 82, 37, 97, 7.5f, u.surface);
            icon(c, small, -29.4f, 89.5f, 7.4f);
            if (in < 1) {
                bar(c, -23, 88.1f, 20, 2.8f, Ui.alpha(u.muted, .32f));
                icon(c, bare, 29.4f, 89.5f, 8);
            } else bar(c, -23, 88.1f, 52, 2.8f, Ui.alpha(u.ink, .8f));
            if (row > 0) {
                c.save();
                // It grows out of the field, never over the title below.
                c.scale(row, row, 0, 103);
                box(c, -37, 103, 37, 129, 8.5f, u.surface);
                if (land > 0) {
                    c.save();
                    c.translate(-25.4f, 116);
                    c.scale(land, land);
                    picture(c, 0, 0, 17, 17, 1);
                    c.restore();
                } else app(c, -25.4f, 116, 14);
                bar(c, -13, 108.4f, 34, 3.2f, Ui.alpha(u.ink, .82f));
                if (go < 1) water(c, -12, 30, 123, go, t, u.accent);
                else bar(c, -13, 117.4f, 22, 2.6f, Ui.alpha(u.muted, .5f));
                done(c, 28.6f, 116, 9.6f, seal(t, 5));
                c.restore();
            }
            bar(c, -36, 137, 30, 4, Ui.alpha(u.ink, .7f));
            for (int i = 0; i < 3; i++) box(c, -37 + i * 25.4f, 146, -13.8f + i * 25.4f, 190, 5, u.high);
            // The dock and the button beside it.
            box(c, -37.6f, 158.6f, 15.4f, 175.6f, 7, Ui.alpha(0xff0c1640, .10f));
            box(c, -38, 157.4f, 15, 174.4f, 7, u.dark ? u.high : u.surface);
            box(c, -36.4f, 159, -20.4f, 172.8f, 5.6f, u.tint);
            for (int i = 0; i < 3; i++) {
                float x = -28.4f + i * 17;
                icon(c, i == 0 ? home : i == 1 ? folder : tune, x, 163.8f, 6.8f);
                bar(c, x - 4.6f, 169.2f, 9.2f, 1.7f, i == 0 ? u.onTint : Ui.alpha(u.muted, .6f));
            }
            float press = sin(PI * Math.max(0, Math.min(1, (t - 1.5f) / .5f))), halo = at(t, 6.4f, .8f);
            if (halo > 0) {
                fill(Ui.alpha(u.accent, .24f * halo));
                c.drawRoundRect(28.6f - 12.4f, 165.8f - 12.4f, 28.6f + 12.4f, 165.8f + 12.4f, 9, 9, p);
            }
            float s = 8.2f * (1 - .1f * press);
            box(c, 28.6f - s, 165.8f - s, 28.6f + s, 165.8f + s, 6, u.accent);
            icon(c, paste, 28.6f, 165.8f, 9.4f);
            float back = at(t, 6, .7f);
            off(c);
            if (t < 5.5f) finger(c, 31.4f, 169.4f + 10 * (1 - at(t, .8f, .6f)), at(t, .8f, .4f) * (1 - at(t, 2.2f, .3f)), (t - 1.5f) / .6f);
            else finger(c, 32.4f, 170.4f, back, 0);
            // What was copied waits beside the phone.
            float rest = 1 - at(t, 1.9f, .25f), fx = -half * .74f, x = fx + (-4 - fx) * in, y = 96 + 2.4f * sin(t * 1.4f) * (1 - in) - 26 * sin(PI * in) - 6.5f * in;
            float seen = in >= 1 ? 0 : 1;
            if (t > 5.6f) { seen = at(t, 5.6f, .6f); x = fx; y = 96 + 2.4f * sin(t * 1.4f); rest = 1; }
            if (seen <= 0) return;
            c.save();
            c.translate(x, y);
            c.rotate(-7 * rest);
            float w = 21;
            fill(Ui.alpha(0xff0c1640, .2f * seen));
            c.drawRoundRect(-w + 1, -6.6f + 2, w + 1, 8.6f + 1, 7.6f, 7.6f, p);
            fill(Ui.alpha(u.accent, seen));
            c.drawRoundRect(-w, -7.6f, w, 7.6f, 7.6f, 7.6f, p);
            link.setAlpha((int) (255 * seen));
            icon(c, link, -12.6f, 0, 8.4f);
            bar(c, -5.4f, -1.5f, 20, 3, Ui.alpha(u.onAccent, .85f * seen));
            c.restore();
        }
    }

    /** Three pictures of one post come forward. The first and the third are wanted. */
    private static final class Slides extends Lesson {
        private static final float W = 52, H = 68;
        private final RivaIcon mark;
        Slides(Ui u, Drawable app) {
            super(u, app, Hour.DAWN, Hour.DUSK, 1, 7.2f);
            mark = new RivaIcon("tick", u.onAccent, 24);
        }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 0) {
                shore(c, 1, half - 40, night ? 40 : 60);
            } else super.draw(c, sheet);
        }
        @Override void photo(Canvas c, float w, float h, int which) {
            if (w == 1) super.photo(c, W, H, which == 0 ? 3 : which == 1 ? 2 : 1); else super.photo(c, w, h, which);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 120, 44, half - 40);
            on(c, u.low);
            bar(c, -7, 26, 14, 1.7f, Ui.alpha(u.muted, .4f));
            bar(c, -36, 33, 46, 4.4f, Ui.alpha(u.ink, .84f));
            bar(c, -36, 41, 30, 2.8f, Ui.alpha(u.muted, .5f));
            for (int i = 0; i < 3; i++) box(c, -37 + i * 25.2f, 74, -13.4f + i * 25.2f, 106, 5, Ui.alpha(u.high, .9f));
            float ready = at(t, 2.4f, .4f), save = Math.max(0, Math.min(1, (t - 4.5f) / .6f));
            box(c, -37, 151, 37, 168, 8.5f, Ui.mix(u.high, u.accent, ready));
            bar(c, -14, 158, 28, 3.6f, Ui.mix(u.muted, u.onAccent, ready));
            if (save > 0 && save < 1) box(c, -37, 151, 37, 168, 8.5f, Ui.alpha(u.onAccent, .3f * sin(PI * save)));
            off(c);
            float reach = Math.min(63, half - W / 2 - 8);
            for (int k = 0; k < 3; k++) {
                // The one in the middle goes behind the others.
                int i = k == 0 ? 1 : k == 1 ? 0 : 2;
                float out = spring(t, .5f + i * .12f, .9f), chosen = i == 1 ? 0 : at(t, i == 0 ? 2.1f : 3.2f, .3f), left = i == 1 ? at(t, 3.6f, .5f) : 0;
                float x = (i - 1) * (25.2f + (reach - 25.2f) * out), y = 90 + (i == 1 ? 5 : 0) * out + 1.4f * sin(t * 1.2f + i * 1.9f) * out;
                float hop = i == 1 ? 0 : -11 * sin(PI * at(t, 5.2f + i * .09f, .55f));
                float s = (.42f + .58f * out) * (1 + .045f * sin(PI * Math.max(0, Math.min(1, (t - (i == 0 ? 2 : 3.1f)) / .4f))) * (i == 1 ? 0 : 1)) * (1 - .1f * left);
                c.save();
                c.translate(x, y + hop);
                c.scale(s, s);
                c.rotate((i - 1) * 3 * out);
                if (chosen > 0) box(c, -W / 2 - 3.4f, -H / 2 - 3.4f, W / 2 + 3.4f, H / 2 + 3.4f, 8, Ui.alpha(u.accent, chosen));
                sheet(c, PHOTO + i, -W / 2 - 4, -H / 2 - 4, W / 2 + 7, H / 2 + 8);
                if (left > 0) box(c, -W / 2, -H / 2, W / 2, H / 2, 5, Ui.alpha(u.low, .46f * left));
                // The same round tick as over the pictures of the app.
                float mx = W / 2 - 9.4f, my = -H / 2 + 9.4f, m = 1 + .16f * sin(PI * chosen);
                fill(0xffffffff);
                c.drawCircle(mx, my, 8 * m, p);
                fill(Ui.mix(0xff6b7690, u.accent, chosen));
                c.drawCircle(mx, my, 6.7f * m, p);
                if (chosen > 0) icon(c, mark, mx, my, 9.4f * chosen);
                if (i != 1) done(c, -W / 2 + 4, H / 2 - 3, 15, seal(t, 5.6f + i * .09f));
                c.restore();
            }
            // On the first and on the third, each with the hand of its side, then on the button.
            finger(c, -reach - 4, 104, -48, at(t, 1.5f, .3f) * (1 - at(t, 2.55f, .3f)), (t - 2) / .5f);
            if (t < 4) finger(c, reach + 4, 104, 48, at(t, 2.7f, .3f) * (1 - at(t, 3.6f, .3f)), (t - 3.1f) / .5f);
            else finger(c, 27, 161.6f, 40, at(t, 4, .4f) * (1 - at(t, 5.1f, .3f)), (t - 4.5f) / .6f);
        }
    }

    /** The folder, opened. */
    private static final class Files extends Lesson {
        private final RivaIcon folder, next, white;
        Files(Ui u, Drawable app) {
            super(u, app, Hour.GOLD, Hour.NIGHT, -1, 4.6f);
            folder = new RivaIcon("folder", u.accent, 24);
            white = new RivaIcon("folder", u.onAccent, 24);
            next = new RivaIcon("next", u.muted, 24);
        }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 0) {
                shore(c, -1, -half + 36, night ? 42 : 72);
                chest(c, half - 34, LEDGE + 6);
            } else super.draw(c, sheet);
        }
        /** The same photos, in an open suitcase on the wall. */
        private void chest(Canvas c, float x, float y) {
            int hide = lit(0xffd98a5c, .3f), dim = lit(0xffa9583f, .26f), brass = lit(0xffffd98a, .5f);
            fill(by(0x4c803a58, 0x66080a24));
            shape(c, x - 24, y - 4, x + 24, y - 4, x + 36, y + 4, x - 12, y + 4);
            // The lid leans back, with its lining in the light.
            fill(dim);
            begin(x - 23, y - 22);
            q.lineTo(x - 21, y - 43);
            q.quadTo(x - 20.6f, y - 47, x - 16.6f, y - 47);
            q.lineTo(x + 16.6f, y - 47);
            q.quadTo(x + 20.6f, y - 47, x + 21, y - 43);
            q.lineTo(x + 23, y - 22);
            end(c);
            fill(lit(0xfffbe3c2, .16f));
            begin(x - 20.4f, y - 22);
            q.lineTo(x - 18.6f, y - 42.4f);
            q.quadTo(x - 18.4f, y - 44.6f, x - 16, y - 44.6f);
            q.lineTo(x + 16, y - 44.6f);
            q.quadTo(x + 18.4f, y - 44.6f, x + 18.6f, y - 42.4f);
            q.lineTo(x + 20.4f, y - 22);
            end(c);
            for (int i = 0; i < 3; i++) {
                c.save();
                c.translate(x + (i == 1 ? 11 : i == 2 ? 0 : -11), y - 27 - (i == 2 ? 4 : 0));
                c.rotate(i == 1 ? 11 : i == 2 ? -2 : -12);
                super.photo(c, 19, 24, i + 1);
                c.restore();
            }
            fill(hide);
            c.drawRoundRect(x - 24.4f, y - 24, x + 24.4f, y, 3.8f, 3.8f, p);
            fill(dim);
            for (int i = -1; i < 2; i += 2) {
                begin(x + i * 24.4f, y - 7);
                q.quadTo(x + i * 18.6f, y - 5.8f, x + i * 17.4f, y);
                q.lineTo(x + i * 21, y);
                q.quadTo(x + i * 24.4f, y, x + i * 24.4f, y - 3.6f);
                end(c);
            }
            fill(lit(0xffffbe8c, .4f));
            c.drawRoundRect(x - 24, y - 23.8f, x + 24, y - 21.6f, 1, 1, p);
            fill(dim);
            c.drawRect(x - 16, y - 21.6f, x - 12, y, p);
            c.drawRect(x + 12, y - 21.6f, x + 16, y, p);
            fill(brass);
            c.drawRoundRect(x - 16.8f, y - 18, x - 11.2f, y - 13.6f, 1, 1, p);
            c.drawRoundRect(x + 11.2f, y - 18, x + 16.8f, y - 13.6f, 1, 1, p);
            line(c, x - 4.6f, y - 17.4f, x - 4.6f, y - 15, 1.6f, brass);
            line(c, x + 4.6f, y - 17.4f, x + 4.6f, y - 15, 1.6f, brass);
            line(c, x - 5.4f, y - 14.6f, x + 5.4f, y - 14.6f, 2.4f, dim);
            // A label from the last holiday: a sun on the sea.
            fill(lit(0xff2f8fb0, .3f));
            c.drawCircle(x + 5, y - 6, 4, p);
            fill(lit(0xffffd98a, .6f));
            c.drawArc(x + 2.7f, y - 8.2f, x + 7.3f, y - 3.6f, 180, 180, true, p);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 120, 44, -half + 36);
            on(c, u.bg);
            float open = spring(t, 1.7f, .7f);
            c.save();
            c.translate(-86 * open, 0);
            icon(c, folder, -31, 34, 10);
            words(c, "Download", -23, 36.6f, 8, true, u.ink, Paint.Align.LEFT);
            float press = Math.max(0, Math.min(1, (t - 1.3f) / .5f));
            for (int i = 0; i < 5; i++) {
                float y = 48 + i * 23;
                box(c, -37, y, 37, y + 20, 6.4f, i == 1 ? Ui.mix(u.surface, u.accent, .16f + .14f * sin(PI * press)) : u.surface);
                box(c, -33, y + 3, -19, y + 17, 5, i == 1 ? u.accent : u.high);
                if (i == 1) {
                    icon(c, white, -26, y + 10, 8.6f);
                    words(c, "Riva", -14, y + 12.8f, 7.6f, true, u.ink, Paint.Align.LEFT);
                    icon(c, next, 30, y + 10, 7);
                } else bar(c, -14, y + 8.4f, 22 + i * 7 % 16, 3.2f, Ui.alpha(u.muted, .4f));
            }
            c.restore();
            c.save();
            c.translate(86 * (1 - open), 0);
            words(c, "Download/Riva", -36, 36.8f, 8, true, u.ink, Paint.Align.LEFT);
            for (int i = 0; i < 9; i++) {
                float f = pop(t, 2.1f + i * .13f), x = -25.4f + i % 3 * 25.4f, y = 59 + i / 3 * 34;
                box(c, x - 11.7f, y - 15.8f, x + 11.7f, y + 15.8f, 5, u.high);
                if (f <= 0) continue;
                c.save();
                c.translate(x, y);
                c.scale(f, f);
                sheet(c, PHOTO + i % 4, -13, -17, 13, 18);
                c.restore();
            }
            c.restore();
            off(c);
            finger(c, 16, 82.6f, beside(), at(t, .7f, .4f) * (1 - at(t, 1.8f, .3f)), press);
        }
        @Override void photo(Canvas c, float w, float h, int which) {
            if (w == 1) super.photo(c, 23.4f, 31.6f, which); else super.photo(c, w, h, which);
        }
    }

    /** The choice in the page of the phone, and what it is for: the screen sleeps, the boat goes on. */
    private static final class Battery extends Lesson {
        private final RivaSail sail;
        private final String free, saver;
        Battery(Ui u, Drawable app, String free, String saver) {
            super(u, app, Hour.GOLD, Hour.DUSK, -1, 8.6f);
            sail = new RivaSail(u);
            this.free = free;
            this.saver = saver;
        }
        @Override void release() { super.release(); if (sail != null) sail.release(); }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 0) {
                shore(c, 1, -half + 34, night ? 42 : 72);
                // A mole to arrive at, with its lamp.
                float x = half - 15.6f;
                stones(c, x - 1, 150, half + 14, 163, 5.6f, lit(0xffd9a183, .06f));
                fill(lit(0xfffce0ba, .1f));
                shape(c, x + 1, 146.4f, half + 14, 146.4f, half + 14, 150.6f, x - 2, 150.6f);
                fill(by(0x40152953, 0x55060a20));
                shape(c, x - 2, 163, half + 14, 163, half + 14, 165.4f, x + 2, 165.4f);
                c.save();
                c.scale(.86f, .86f, x + 7.6f, 148);
                fill(lit(0xfffff3e0, .2f));
                shape(c, x + 4.6f, 129, x + 9.4f, 129, x + 10.6f, 148, x + 3.4f, 148);
                fill(lit(0xffe4552f, .3f));
                shape(c, x + 4.2f, 135, x + 9.8f, 135, x + 10.1f, 140.4f, x + 3.9f, 140.4f);
                fill(by(0x55fff0b8, 0x40ffca65));
                c.drawCircle(x + 7, 126, by(5, 8), p);
                fill(by(0xffffe9a0, 0xffffd98a));
                c.drawRect(x + 5.2f, 123.6f, x + 8.8f, 129, p);
                fill(fore);
                c.drawRoundRect(x + 3.4f, 128.4f, x + 10.6f, 129.8f, .6f, .6f, p);
                begin(x + 4, 124.2f);
                q.quadTo(x + 7, 119.6f, x + 10, 124.2f);
                end(c);
                c.restore();
            } else super.draw(c, sheet);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 120, 44, -half + 34);
            float go = ease((t - 2.9f) / 4), from = -half - 32, to = half - 40, x = from + (to - from) * go;
            float bob = .7f * sin(t * 1.5f);
            fill(by(0x88fff2cf, 0x66cfc0e0));
            wave(c, x - 24, 163.4f, 46, 1.6f);
            wave(c, x - 24 - 26 * sin(PI * go), 166, 40, 1.2f);
            sail.draw(c, x, 162 + bob, .46f, 1.6f * sin(t * 1.2f) + 1.4f * sin(PI * go), .8f * sin(PI * go) + .3f * sin(t * 2));
            done(c, x + 15, 122 + bob, 13, seal(t, 6.9f));
            on(c, u.bg);
            app(c, -28.4f, 37, 15);
            bar(c, -17, 32, 32, 4.4f, Ui.alpha(u.ink, .84f));
            bar(c, -17, 39.6f, 22, 2.8f, Ui.alpha(u.muted, .5f));
            for (int i = 0; i < 3; i++) box(c, -37 + i * 25.4f, 51, -13.8f + i * 25.4f, 66, 5, u.surface);
            float set = at(t, 1.7f, .3f), press = Math.max(0, Math.min(1, (t - 1.5f) / .5f));
            box(c, -37, 74, 37, 97, 7, Ui.mix(u.surface, u.accent, .15f * set + .12f * sin(PI * press)));
            box(c, -37, 98.6f, 37, 121.6f, 7, u.surface);
            for (int i = 0; i < 2; i++) {
                float y = 85.6f + i * 24.6f, chosen = i == 0 ? set : 1 - set;
                fill(Ui.mix(u.muted, u.accent, chosen));
                c.drawCircle(-29, y, 4.6f, p);
                fill(u.surface);
                c.drawCircle(-29, y, 3.4f - 1.4f * chosen, p);
                if (chosen > 0) {
                    fill(u.accent);
                    c.drawCircle(-29, y, 2.6f * chosen, p);
                }
                words(c, i == 0 ? free : saver, -21, y + 2.3f, fit(i == 0 ? free : saver), i == 0, i == 0 ? u.ink : u.muted, Paint.Align.LEFT);
            }
            for (int i = 0; i < 2; i++) {
                box(c, -37, 130 + i * 22, 37, 149 + i * 22, 6.4f, u.surface);
                bar(c, -31, 138 + i * 22, 36 - i * 9, 3.2f, Ui.alpha(u.muted, .4f));
            }
            // Asleep, until the boat has arrived.
            float dark = at(t, 2.7f, .4f) * (1 - at(t, 7.5f, .6f));
            if (dark > 0) {
                fill(Ui.alpha(0xff070b1c, .95f * dark));
                c.drawRect(-GLASS, SKY, GLASS, LOW, p);
            }
            off(c);
            finger(c, 35.4f, 88, beside(), at(t, .8f, .4f) * (1 - at(t, 2.3f, .3f)), press);
        }
        private float size;
        /** Both names at the size at which the longer one fits. */
        private float fit(String text) {
            if (size > 0) return size;
            p.setTypeface(u.heavy);
            p.setTextSize(7);
            return size = Math.min(7, 7 * 50 / Math.max(p.measureText(free), p.measureText(saver)));
        }
    }
}
