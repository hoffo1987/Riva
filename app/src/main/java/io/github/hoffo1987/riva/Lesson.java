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

    private Lesson(Ui u, Drawable app, Hour day, Hour dark, float length) {
        super(u, day, dark);
        this.u = u;
        this.app = app;
        this.length = length;
        tick = new RivaIcon("tick", 0xffffffff, 24);
        app.setBounds(0, 0, 96, 96);
    }
    @Override float story() { return length; }

    static Lesson share(Ui u, Drawable app) { return new Share(u, app); }
    static Lesson paste(Ui u, Drawable app) { return new Paste(u, app); }
    static Lesson slides(Ui u, Drawable app) { return new Slides(u, app); }
    static Lesson files(Ui u, Drawable app) { return new Files(u, app); }
    static Lesson battery(Ui u, Drawable app, String free, String saver) { return new Battery(u, app, free, saver); }

    /** Sheets up to 9 belong to each lesson. */
    private static final int PHONE = 10, APP = 11, PHOTO = 12;

    // Stage

    /** The coast, the wall where the phone stands, and its shadow. */
    void shore(Canvas c, float side, float sx, float sy) {
        float l = -half - 14, r = half + 14;
        sky(c, 120, sx, sy, night ? 13 : 17);
        cloud(c, -half * .62f * side, 34, .62f);
        cloud(c, half * .8f * side, 62, .5f);
        hills(c, 120, 1.05f, side);
        sea(c, 120, 192, sx);
        fill(lit(0xfff8d9b4, .06f));
        c.drawRect(l, LEDGE - 5, r, LEDGE + 11, p);
        fill(0x44fff8e4);
        c.drawRect(l, LEDGE - 5, r, LEDGE - 3.8f, p);
        fill(lit(0xffffe9c8, .1f));
        c.drawRect(l, LEDGE + 10, r, LEDGE + 14.6f, p);
        stones(c, l, LEDGE + 14.6f, r, 214, 11, lit(0xffd9a183, .04f));
        fill(by(0x66803a58, 0x77080a24));
        c.drawOval(-56, FOOT - 5, 62, FOOT + 4, p);
    }

    @Override void draw(Canvas c, int sheet) {
        if (sheet == PHONE) {
            fill(by(0xff0e1a3e, 0xff090e22));
            c.drawRoundRect(-BODY, HEAD, BODY, FOOT, 14.6f, 14.6f, p);
            shader(new LinearGradient(-BODY, 0, BODY, 0, new int[]{by(0xff46598f, 0xff39467a), by(0xff1b2c5c, 0xff141c40), by(0xffffb18a, 0xff8a6a86)}, new float[]{0, .5f, 1}, CLAMP));
            c.drawRoundRect(-BODY, HEAD, BODY, FOOT, 14.6f, 14.6f, p);
            fill(by(0xff0e1a3e, 0xff090e22));
            c.drawRoundRect(-BODY + 1.3f, HEAD + 1.3f, BODY - 1.3f, FOOT - 1.3f, 13.4f, 13.4f, p);
        } else if (sheet == APP) {
            c.scale(ICON / 96f, ICON / 96f);
            app.draw(c);
        } else photo(c, 1, 1, sheet - PHOTO);
    }

    /** Everything after this is on the screen, until off. */
    void on(Canvas c, int color) {
        sheet(c, PHONE, -BODY - 1, HEAD - 1, BODY + 1, FOOT + 1);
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
        begin(GLASS - 4, SKY + 1);
        q.lineTo(GLASS, SKY + 12);
        q.lineTo(GLASS, SKY + 70);
        q.lineTo(GLASS - 34, SKY);
        end(c);
    }

    // Parts

    /** How far something that starts at a moment and takes a while has come. */
    static float at(float t, float from, float takes) { return ease((t - from) / takes); }
    static float spring(float t, float from, float takes) { return Motion.SOFT.getInterpolation(Math.max(0, Math.min(1, (t - from) / takes))); }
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
        fill(u.sun);
        c.drawPath(q, p);
        icon(c, tick, 0, 0, size * .66f);
        c.restore();
    }
    /** Where a finger rests: seen from 0 to 1, and pressed from 0 to 1. */
    void finger(Canvas c, float x, float y, float seen, float press) {
        if (seen <= 0) return;
        float r = 7.4f * (1.25f - .25f * seen) * (1 - .18f * sin(PI * Math.min(1, press * 2)));
        if (press > 0 && press < 1) {
            fill(Ui.alpha(u.accent, .5f * (1 - press) * seen));
            c.drawCircle(x, y, r + 11 * press, p);
        }
        fill(Ui.alpha(0xff0c1640, .20f * seen));
        c.drawCircle(x + .8f, y + 1.6f, r + .8f, p);
        fill(Ui.alpha(0xffffffff, .92f * seen));
        c.drawCircle(x, y, r, p);
        fill(Ui.alpha(u.sun, .95f * seen));
        c.drawCircle(x, y, r - 1.5f, p);
        fill(Ui.alpha(0xffffffff, .34f * seen));
        c.drawCircle(x - 1.6f, y - 1.8f, r * .36f, p);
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
            for (float at = l; at < x; at += 3) q.lineTo(at, y + 1.1f * sin(at * .5f - t * 7) * Math.min(1, (x - at) / 6));
            q.lineTo(x, y);
            trace(c, 2.2f, color);
        }
        c.save();
        c.translate(x, y);
        c.scale(.84f, .84f);
        c.translate(-x, -y);
        float tip = y - 1 + .4f * sin(t * 6);
        fill(by(0xff1b2c58, 0xffe7e5fb));
        begin(x - 6, tip - 2.4f);
        q.lineTo(x + 6.4f, tip - 2.4f);
        q.lineTo(x + 4, tip + .8f);
        q.lineTo(x - 4.4f, tip + .8f);
        end(c);
        fill(u.sun);
        begin(x - .6f, tip - 12.4f);
        q.lineTo(x - .6f, tip - 3.4f);
        q.lineTo(x - 5.6f, tip - 3.4f);
        end(c);
        fill(Ui.mix(u.sun, 0xffffffff, .45f));
        begin(x + .6f, tip - 10.8f);
        q.lineTo(x + 5, tip - 3.4f);
        q.lineTo(x + .6f, tip - 3.4f);
        end(c);
        c.restore();
    }

    // Lessons

    /** A post, the button to share it, Riva in the list, and back to the post. */
    private static final class Share extends Lesson {
        private final RivaIcon heart, send, keep;
        private final RivaSail far;
        Share(Ui u, Drawable app) {
            super(u, app, Hour.GOLD, Hour.DUSK, 9.4f);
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
            if (t < 7) finger(c, -14.4f - 6 * go, 128.6f + 3 * go, at(t, .7f, .4f) * (1 - at(t, 3.6f, .3f)), t < 2.6f ? (t - 1.4f) / .6f : (t - 3.15f) / .6f);
            else finger(c, -20.4f, 131.6f + 14 * (1 - again), again, 0);
            off(c);
        }
        private void post(Canvas c) {
            fill(Ui.mix(u.sun, 0xffffffff, .2f));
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
                done(c, 18.4f, 147.6f, 8.6f, pop(t, 6.1f));
            }
            water(c, -35, 35, 163, go, t, u.accent);
            c.restore();
        }
    }

    /** The link goes from the clipboard to the field with one touch. */
    private static final class Paste extends Lesson {
        private final RivaIcon link, paste, home, folder, tune, small;
        Paste(Ui u, Drawable app) {
            super(u, app, Hour.DAY, Hour.NIGHT, 7.6f);
            link = new RivaIcon("link", u.onAccent, 24);
            small = new RivaIcon("link", u.accent, 24);
            paste = new RivaIcon("paste", u.onAccent, 24);
            home = new RivaIcon("home", u.onAccent, 24);
            folder = new RivaIcon("folder", u.muted, 24);
            tune = new RivaIcon("settings", u.muted, 24);
        }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 0) {
                shore(c, -1, -half + 34, night ? 40 : 46);
                // A lemon for whoever waits.
                fill(0x44502c50);
                c.drawOval(half - 44, LEDGE + 4, half - 18, LEDGE + 8.4f, p);
                fill(by(0xffffd24f, 0xffcda65c));
                begin(half - 45, LEDGE - .4f);
                q.cubicTo(half - 41, LEDGE - 10, half - 26, LEDGE - 10, half - 21, LEDGE - 1);
                q.quadTo(half - 18, LEDGE + 1, half - 21, LEDGE + 2.6f);
                q.cubicTo(half - 26, LEDGE + 10, half - 41, LEDGE + 9, half - 45, LEDGE - .4f);
                end(c);
                fill(0x50fff6c0);
                c.drawOval(half - 38, LEDGE - 6.4f, half - 28, LEDGE - 2, p);
            } else if (sheet == 1) bay(c);
            else super.draw(c, sheet);
        }
        /** Home, as it is above the link. */
        private void bay(Canvas c) {
            int[] sky = hour.sky;
            shader(new LinearGradient(0, SKY, 0, 58, new int[]{sky[1], sky[2], sky[3]}, null, CLAMP));
            c.drawRect(-GLASS, SKY, GLASS, 59, p);
            fill(night ? 0xfffff6de : 0xffffe9a0);
            c.drawCircle(24, 40, 6.6f, p);
            fill(Ui.mix(accent, sky[2], .7f));
            shape(c, -GLASS, 58, -GLASS, 44, -28, 47, -14, 54, 2, 58);
            shape(c, 10, 58, 28, 50, GLASS, 46, GLASS, 58);
            shader(new LinearGradient(0, 58, 0, 80, water, deep, CLAMP));
            c.drawRect(-GLASS, 57.6f, GLASS, 90, p);
            fill(0x66fff2c0);
            for (int i = 0; i < 5; i++) wave(c, 17 - i * 1.4f, 60 + i * 3.2f, 14 + i * 2.4f, 1);
            fill(u.bg);
            begin(-GLASS, 90);
            q.lineTo(-GLASS, 77);
            q.cubicTo(-22, 72, -8, 81, 10, 77);
            q.cubicTo(24, 74, 34, 80, GLASS, 76);
            q.lineTo(GLASS, 90);
            end(c);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 120, 44, -half + 34);
            on(c, u.bg);
            sheet(c, 1, -GLASS - 1, SKY - 1, GLASS + 1, 91);
            words(c, "Riva", -36, 35, 13, true, night ? 0xfffbf9ff : 0xff131f4a, Paint.Align.LEFT);
            // A small boat of the same fleet.
            float bob = .5f * sin(t * 1.6f);
            fill(0xfffffaec);
            begin(-8.8f, 50 + bob);
            q.lineTo(-8.8f, 66 + bob);
            q.lineTo(-17, 66 + bob);
            end(c);
            fill(0xffffb066);
            begin(-7.4f, 53 + bob);
            q.lineTo(-.4f, 66 + bob);
            q.lineTo(-7.4f, 66 + bob);
            end(c);
            fill(fore);
            begin(-19, 67 + bob);
            q.lineTo(2, 67 + bob);
            q.lineTo(-1.6f, 71 + bob);
            q.lineTo(-16, 71 + bob);
            end(c);
            float in = at(t, 1.9f, .8f), row = spring(t, 2.9f, .8f), go = at(t, 3.2f, 1.6f), land = pop(t, 4.8f);
            box(c, -37, 82, 37, 97, 7.5f, u.surface);
            icon(c, small, -29.4f, 89.5f, 7.4f);
            bar(c, -23, 88.1f, 30, 2.8f, Ui.alpha(u.muted, .32f));
            if (in >= 1) bar(c, -23, 88.1f, 52, 2.8f, Ui.alpha(u.ink, .8f));
            if (row > 0) {
                c.save();
                c.translate(0, 16 * (1 - row));
                box(c, -37, 103, 37, 129, 8.5f, Ui.alpha(u.surface, Math.min(1, row)));
                if (land > 0) {
                    c.save();
                    c.translate(-25.4f, 116);
                    c.scale(land, land);
                    picture(c, 0, 0, 17, 17, 1);
                    c.restore();
                } else app(c, -25.4f, 116, 14);
                bar(c, -13, 108.4f, 34, 3.2f, Ui.alpha(u.ink, .82f * row));
                if (go < 1) water(c, -12, 30, 123, go, t, u.accent);
                else bar(c, -13, 117.4f, 22, 2.6f, Ui.alpha(u.muted, .5f));
                done(c, 28.6f, 116, 9.6f, pop(t, 5));
                c.restore();
            }
            bar(c, -36, 137, 30, 4, Ui.alpha(u.ink, .7f));
            for (int i = 0; i < 3; i++) box(c, -37 + i * 25.4f, 146, -13.8f + i * 25.4f, 190, 5, u.high);
            // The dock and the button beside it.
            box(c, -37.4f, 159, 15.6f, 175.4f, 8.2f, Ui.alpha(0xff0c1640, .10f));
            box(c, -38, 157.6f, 15, 174, 8.2f, u.surface);
            box(c, -36, 159.4f, -15, 172.2f, 6.4f, u.accent);
            icon(c, home, -25.4f, 165.8f, 7.6f);
            icon(c, folder, -7, 165.8f, 7.6f);
            icon(c, tune, 6.6f, 165.8f, 7.6f);
            float press = sin(PI * Math.max(0, Math.min(1, (t - 1.5f) / .5f))), halo = at(t, 6.4f, .8f);
            if (halo > 0) {
                fill(Ui.alpha(u.accent, .24f * halo));
                c.drawRoundRect(28.6f - 12.4f, 165.8f - 12.4f, 28.6f + 12.4f, 165.8f + 12.4f, 9, 9, p);
            }
            float s = 8.2f * (1 - .1f * press);
            box(c, 28.6f - s, 165.8f - s, 28.6f + s, 165.8f + s, 6, u.accent);
            icon(c, paste, 28.6f, 165.8f, 9.4f);
            float back = at(t, 6, .7f);
            if (t < 5.5f) finger(c, 32.6f, 171 + 16 * (1 - at(t, .8f, .6f)), at(t, .8f, .4f) * (1 - at(t, 2.2f, .3f)), (t - 1.5f) / .6f);
            else finger(c, 33.6f, 172.6f + 14 * (1 - back), back, 0);
            off(c);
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
            icon(c, link, -12.6f, 0, 8.4f);
            bar(c, -5.4f, -1.5f, 20, 3, Ui.alpha(u.onAccent, .85f * seen));
            c.restore();
        }
    }

    /** Three pictures of one post come forward. The first and the third are wanted. */
    private static final class Slides extends Lesson {
        private static final float W = 52, H = 68;
        private static final String[] NUMBERS = {"1", "2", "3"};
        Slides(Ui u, Drawable app) { super(u, app, Hour.DAWN, Hour.DUSK, 7.2f); }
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
            finger(c, 26, 163, at(t, 4, .4f) * (1 - at(t, 5.1f, .3f)), (t - 4.5f) / .6f);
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
                Forms.trace(q, Forms.Kind.BUOY, Forms.Kind.SHELL, chosen, W / 2 - 9.4f, -H / 2 + 9.4f, 8.6f * (1 + .22f * sin(PI * chosen)), 0);
                fill(chosen > 0 ? Ui.mix(u.surface, u.accent, chosen) : u.surface);
                c.drawPath(q, p);
                words(c, NUMBERS[i], W / 2 - 9.4f, -H / 2 + 12.6f, 9, true, chosen > .5f ? u.onAccent : u.onTint, Paint.Align.CENTER);
                if (i != 1) done(c, -W / 2 + 4, H / 2 - 3, 15, pop(t, 5.6f + i * .09f));
                c.restore();
            }
            // On the first, then on the third.
            float over = at(t, 2.5f, .5f);
            if (t < 4) finger(c, -reach + 2 * reach * over, 104 + 12 * (1 - at(t, 1.5f, .4f)) - 9 * sin(PI * over), at(t, 1.5f, .3f) * (1 - at(t, 3.6f, .3f)), t < 2.9f ? (t - 2) / .5f : (t - 3.1f) / .5f);
        }
    }

    /** The folder, opened. */
    private static final class Files extends Lesson {
        private final RivaIcon folder, next, white;
        Files(Ui u, Drawable app) {
            super(u, app, Hour.GOLD, Hour.NIGHT, 4.6f);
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
        /** The same photos, in a trunk on the wall. */
        private void chest(Canvas c, float x, float y) {
            fill(by(0x55803a58, 0x66080a24));
            c.drawOval(x - 28, y - 4, x + 30, y + 3, p);
            for (int i = 0; i < 3; i++) {
                c.save();
                c.translate(x - 13 + i * 13, y - 30 - (i == 1 ? 6 : 0));
                c.rotate(-13 + i * 13);
                super.photo(c, 21, 26, i + 1);
                c.restore();
            }
            fill(lit(0xffe8694c, .24f));
            c.drawRoundRect(x - 25, y - 25, x + 25, y, 3.6f, 3.6f, p);
            fill(0x24ffffff);
            c.drawRoundRect(x - 23, y - 23.6f, x + 23, y - 21, 1.2f, 1.2f, p);
            fill(lit(0xffffe0b0, .3f));
            c.drawRect(x - 15, y - 25, x - 11, y, p);
            c.drawRect(x + 11, y - 25, x + 15, y, p);
            fill(lit(0xffffd98a, .4f));
            c.drawRoundRect(x - 3.4f, y - 19, x + 3.4f, y - 12, 1.2f, 1.2f, p);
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
            finger(c, 4, 81.6f + 12 * (1 - at(t, .7f, .4f)), at(t, .7f, .3f) * (1 - at(t, 1.8f, .3f)), press);
            off(c);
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
            super(u, app, Hour.GOLD, Hour.DUSK, 8.6f);
            sail = new RivaSail(u);
            this.free = free;
            this.saver = saver;
        }
        @Override void release() { super.release(); if (sail != null) sail.release(); }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 0) {
                shore(c, 1, -half + 34, night ? 42 : 72);
                // A mole to arrive at.
                float x = half - 12;
                fill(lit(0xfff6d3ab, .1f));
                shape(c, x, 146, half + 14, 146, half + 14, 151, x - 5, 151);
                stones(c, x - 5, 151, half + 14, 163, 5.6f, lit(0xffd9a183, .06f));
                fill(fore);
                c.drawRoundRect(x + 2, 138, x + 8, 147, 1.6f, 1.6f, p);
                c.drawRoundRect(x + .6f, 137, x + 9.4f, 140, 1.4f, 1.4f, p);
            } else super.draw(c, sheet);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 120, 44, -half + 34);
            float go = ease((t - 2.9f) / 4), from = -half - 32, to = half - 34, x = from + (to - from) * go;
            float bob = .7f * sin(t * 1.5f);
            fill(by(0x88fff2cf, 0x66cfc0e0));
            wave(c, x - 24, 163.4f, 46, 1.6f);
            wave(c, x - 24 - 26 * sin(PI * go), 166, 40, 1.2f);
            sail.draw(c, x, 162 + bob, .46f, 1.6f * sin(t * 1.2f) + 1.4f * sin(PI * go), .8f * sin(PI * go) + .3f * sin(t * 2));
            done(c, x + 15, 122 + bob, 13, pop(t, 6.9f));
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
            finger(c, 26, 90 + 13 * (1 - at(t, .8f, .5f)), at(t, .8f, .4f) * (1 - at(t, 2.3f, .3f)), press);
            // Asleep, until the boat has arrived.
            float dark = at(t, 2.7f, .4f) * (1 - at(t, 7.5f, .6f));
            if (dark > 0) {
                fill(Ui.alpha(0xff070b1c, .95f * dark));
                c.drawRect(-GLASS, SKY, GLASS, LOW, p);
            }
            off(c);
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
