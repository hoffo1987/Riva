package io.github.hoffo1987.riva;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** The pictures of Scene. Each has one subject, one light and one thing that moves. */
final class Coast {
    private Coast() {}

    static Vista of(Ui u, Scene.Kind kind) {
        switch (kind) {
            case EMPTY: return new Pier(u);
            case SEARCH: return new Lighthouse(u);
            case FAVORITES: return new Shell(u);
            case OFFLINE: return new Becalmed(u);
            case GONE: return new Bottle(u);
            case CLOSED: return new Gate(u);
            case WAIT: return new Hourglass(u);
            case FULL: return new Laden(u);
            case RIGHTS: return new Mandolin(u);
            case HARBOR: return new Harbor(u);
            default: return new Spyglass(u);
        }
    }

    /** An empty quay: the ring and the rope are waiting for a boat, and so is the gull. */
    private static final class Pier extends Vista {
        private final RivaSail far;
        Pier(Ui u) {
            super(u, Hour.GOLD, Hour.DUSK);
            far = new RivaSail(u);
        }
        @Override float[] close() { return new float[]{-4, 128, 104}; }
        @Override void release() { super.release(); if (far != null) far.release(); }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 0) {
                sky(c, 104, 88, night ? 58 : 82, night ? 15 : 19);
                cloud(c, -48, 38, .82f);
                cloud(c, half - 26, 30, .6f);
                cloud(c, 34, 62, .42f);
                hills(c, 104, 1.05f, 1);
                float x = -half + 6;
                for (int i = 0; i < 7; i++) house(c, x + i * 11, 104 - (i > 4 ? 0 : 2), 10 + i * 5 % 4, 17 - i * 1.4f + i * 7 % 5, i * 3 % 4);
                cypress(c, x + 79, 104, 13);
                cypress(c, x + 86, 104, 9);
                sea(c, 104, 196, 88);
                return;
            }
            int face = lit(0xffd9a183, .04f), top = lit(0xfff6d3ab, .06f), side = lit(0xffffbd8c, .10f);
            float l = -half - 16;
            // What the quay leaves on the water.
            for (int i = 0; i < 26; i++) {
                float f = i / 26f, len = 20 + i * 37 % 46;
                fill(i % 3 == 0 ? fore : i % 3 == 1 ? face : top);
                p.setAlpha((int) (by(120, 90) * (1 - f)));
                wave(c, Math.min(56 - f * 10 - len * .6f, l + i * 71 % (int) (half + 60)), 173 + f * 26, len, 1.6f + 1.6f * f);
            }
            stones(c, l, 137, 70, 172, 11.6f, face);
            fill(side);
            shape(c, 70, 137, 83, 126, 83, 159, 70, 172);
            fill(0x22201848);
            shape(c, 70, 148.6f, 83, 137, 83, 138, 70, 149.6f);
            shape(c, 70, 160.2f, 83, 148.4f, 83, 149.4f, 70, 161.2f);
            // Weed and wet stone at the waterline.
            fill(Ui.mix(face, by(0xff2f6a6e, 0xff16264a), .62f));
            begin(l, 166);
            for (float x = l; x < 70; x += 13) q.quadTo(x + 6.5f, 162.6f + (x * 7 % 3), Math.min(70, x + 13), 166);
            q.lineTo(83, 153);
            q.lineTo(83, 161);
            q.lineTo(70, 174);
            q.lineTo(l, 174);
            end(c);
            fill(by(0xccfff3da, 0x88d6c9f0));
            wave(c, l + 20, 174, 64, 1.5f);
            wave(c, -70, 174.4f, 52, 1.2f);
            wave(c, 6, 174, 58, 1.6f);
            fill(top);
            shape(c, l, 126, 83, 126, 70, 137, l, 137);
            fill(0x30fffbe8);
            shape(c, l, 126, 83, 126, 81.6f, 127.3f, l, 127.3f);
            for (int i = 0; i < 9; i++) {
                float x = 58 - i * 27;
                fill(0x1c201848);
                shape(c, x + 9, 127, x + 10, 127, x - 1.4f, 137, x - 2.6f, 137);
            }
            fill(by(0xffffe9c8, 0xffa98fae));
            c.drawRect(l, 136.4f, 70, 137.6f, p);
            // Lamp post.
            int iron = fore;
            fill(0x2a201848);
            c.drawOval(-104, 130.5f, -76, 133.5f, p);
            fill(iron);
            shape(c, -91.4f, 132, -90.4f, 60, -87.6f, 60, -86.6f, 132);
            c.drawRoundRect(-94, 127, -84, 132.5f, 1.5f, 1.5f, p);
            c.drawRect(-92, 104, -86, 106, p);
            fill(by(0x55ffc79a, 0x66ffb070));
            c.drawRect(-88.4f, 61, -87.6f, 126, p);
            begin(-89, 62);
            q.cubicTo(-89, 46, -74, 44, -70, 54);
            trace(c, 2.3f, iron);
            lantern(c, -70, 80, 1.1f, .5f);
            // Bollard with three turns of rope.
            fill(0x33201848);
            c.drawOval(-38, 129.5f, 8, 135.5f, p);
            fill(iron);
            begin(-23, 132);
            q.quadTo(-22, 127, -18.6f, 125);
            q.lineTo(-18.6f, 113);
            q.quadTo(-25, 112, -25, 107);
            q.quadTo(-24, 101, -11, 101);
            q.quadTo(2, 101, 3, 107);
            q.quadTo(3, 112, -3.4f, 113);
            q.lineTo(-3.4f, 125);
            q.quadTo(0, 127, 1, 132);
            end(c);
            fill(by(0xff3a4d86, 0xff2a3768));
            begin(-21, 104.6f);
            q.quadTo(-11, 101.4f, 0, 104.6f);
            q.quadTo(-10, 103.6f, -21, 104.6f);
            end(c);
            fill(by(0xffff9a68, 0xffd98a6a));
            begin(1.4f, 104);
            q.quadTo(3.8f, 108, 0, 111);
            q.quadTo(1.6f, 107.6f, 1.4f, 104);
            end(c);
            c.drawRoundRect(-5.2f, 114, -4, 124.4f, .6f, .6f, p);
            rope(c);
        }
        private void rope(Canvas c) {
            int cord = lit(0xffffe6b4, .25f), seam = lit(0xffc98f5c, .13f);
            for (int i = 0; i < 3; i++) {
                float y = 115.6f + i * 3.7f;
                begin(-20.4f, y);
                q.quadTo(-11, y + 2.6f, -1.6f, y);
                trace(c, 3.5f, seam);
                trace(c, 2.7f, cord);
                for (int k = 0; k < 5; k++) line(c, -17 + k * 3.2f, y + 1.9f, -15.8f + k * 3.2f, y - .1f, .5f, seam);
            }
            // The loose end lies on the stone and goes over the edge.
            begin(-3, 122.6f);
            q.cubicTo(10, 126, 4, 133, 13, 132.6f);
            trace(c, 3.5f, seam);
            trace(c, 2.7f, cord);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 104, 60, 88);
            float g = swell(touch), away = 20 + 9 * sin(t * .11f);
            far.draw(c, away, 107.6f + .3f * sin(t * 1.4f), .13f, 1.6f * sin(t * 1.2f), .5f * sin(t * 2));
            fill(by(0xfffff3cf, 0xffc9b4d8));
            p.setAlpha(150);
            wave(c, away - 8, 109 + .3f * sin(t * 1.7f), 15, 1);
            bird(c, -4 + 7 * sin(t * .23f), 40 + 2 * sin(t * .5f), .8f, sin(t * 3.1f));
            bird(c, 14 + 7 * sin(t * .23f + .3f), 47 + 2 * sin(t * .5f + 1), .6f, sin(t * 3.4f + 1));
            sheet(c, 1);
            // Rings spread from the edge of the stone.
            for (int i = 0; i < 3; i++) {
                float f = (t * .16f + i / 3f) % 1f;
                fill(by(0xfffff6dc, 0xffd6c9f0));
                p.setAlpha((int) (120 * sin(PI * f)));
                wave(c, 34 - 34 * f, 175 + 9 * f + i, 48 + 40 * f, 1.3f);
            }
            float sway = 1.4f * sin(t * 1.1f) + 5 * shake(touch, 2.5f);
            int cord = lit(0xffffe6b4, .25f), seam = lit(0xffc98f5c, .13f);
            begin(12, 132.6f);
            q.cubicTo(20, 132.4f, 19, 139, 19, 145);
            q.quadTo(19 + sway * .5f, 154, 18.6f + sway, 160);
            trace(c, 3.5f, seam);
            trace(c, 2.7f, cord);
            line(c, 18.6f + sway, 159.6f, 17 + sway * 1.3f, 164, 1.2f, cord);
            line(c, 18.6f + sway, 159.6f, 20 + sway * 1.3f, 164.4f, 1.2f, cord);
            // The ring.
            c.save();
            c.translate(44, 146.5f);
            fill(fore);
            c.drawCircle(0, 0, 5, p);
            fill(by(0xff54689f, 0xff3b4a80));
            c.drawCircle(-.6f, -.8f, 2.6f, p);
            c.rotate(2.4f * sin(t * .9f) + 34 * shake(touch, 2.2f));
            fill(0);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3.6f);
            p.setColor(0x33201848);
            c.drawCircle(1.6f, 11.4f, 9.6f, p);
            p.setColor(fore);
            c.drawCircle(0, 10.2f, 9.6f, p);
            p.setStrokeWidth(1.1f);
            p.setColor(by(0xffff9a68, 0xffe39a78));
            c.drawArc(-8.7f, 1.5f, 8.7f, 18.9f, -50, 110, false, p);
            p.setStyle(Paint.Style.FILL);
            c.restore();
            float look = touch < 1 ? 1 - 2 * ease(Math.min(1, touch * 5)) * (1 - ease((touch - .75f) * 4)) : sin(t * .55f) > -.4f ? 1 : -1;
            gull(c, -11, 101.4f - 5 * g, .92f, look, g * (.6f + .4f * sin(touch * 40)));
        }
    }

    /** The beam goes over the water and finds nothing. */
    private static final class Lighthouse extends Vista {
        private final Shader beam, back, halo, pool;
        Lighthouse(Ui u) {
            super(u, Hour.GOLD, Hour.NIGHT);
            beam = new LinearGradient(0, 0, 0, 112, new int[]{by(0xf4fff6c4, 0xe0ffeeb0), by(0xa8ffefb4, 0x74ffe8a8), by(0x30fff2c0, 0x1effe8a8)}, new float[]{0, .45f, 1}, CLAMP);
            back = new LinearGradient(0, 0, 130, 0, by(0x90fff6c4, 0x70ffeeb0), 0x00ffe8a8, CLAMP);
            halo = new RadialGradient(0, 0, 40, new int[]{0xfffff4c8, 0x70ffd98c, 0x00ffc070}, new float[]{0, .34f, 1}, CLAMP);
            pool = new RadialGradient(0, 0, 40, new int[]{by(0xb8fff8d2, 0x90ffefc0), 0x00ffe8a8}, null, CLAMP);
        }
        @Override float[] close() { return new float[]{-46, 92, 124}; }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 0) {
                sky(c, 124, half + 30, 60, 16);
                shader(new LinearGradient(0, 0, 0, 124, by(0x5a4a4bb0, 0x00000000), by(0x14704f9c, 0), CLAMP));
                c.drawRect(-half - 14, -14, half + 14, 124, p);
                cloud(c, 28, 34, .9f);
                cloud(c, half - 30, 84, .74f);
                hills(c, 124, .8f, -1);
                sea(c, 124, 206, half + 60);
                return;
            }
            // Island.
            fill(rock);
            begin(-half - 16, 168);
            q.lineTo(-half - 16, 140);
            q.quadTo(-120, 131, -96, 134);
            q.quadTo(-78, 126, -50, 130);
            q.lineTo(-30, 139);
            q.lineTo(-14, 150);
            q.lineTo(-4, 162);
            q.lineTo(-22, 170);
            end(c);
            fill(by(0xffbe7880, 0xff5e5377));
            begin(-50, 130);
            q.lineTo(-30, 139);
            q.lineTo(-14, 150);
            q.lineTo(-4, 162);
            q.lineTo(-20, 160);
            q.lineTo(-34, 148);
            end(c);
            fill(leaf);
            begin(-half - 16, 146);
            q.quadTo(-126, 128, -98, 133);
            q.quadTo(-80, 125, -56, 129);
            q.quadTo(-70, 138, -94, 140);
            q.quadTo(-120, 142, -half - 16, 156);
            end(c);
            fill(fore);
            begin(-half - 16, 176);
            q.lineTo(-half - 16, 158);
            q.lineTo(-112, 152);
            q.lineTo(-88, 156);
            q.lineTo(-64, 151);
            q.lineTo(-40, 160);
            q.lineTo(-16, 163);
            q.lineTo(4, 170);
            q.lineTo(-20, 175);
            end(c);
            fill(0xc3ffe8cd);
            wave(c, -34, 175, 46, 1.5f);
            wave(c, -96, 177, 50, 1.3f);
            // Steps to the door.
            for (int i = 0; i < 5; i++) {
                fill(i % 2 == 0 ? by(0xffffd9b4, 0xff8f7c9c) : by(0xffd99f8c, 0xff64587c));
                c.drawRect(-50 + i * 6, 134 + i * 5.4f, -40 + i * 6, 139.6f + i * 5.4f, p);
            }
            house(c, -106, 135, 26, 21, 2);
            cypress(c, -114, 137, 27);
            cypress(c, -122, 139, 19);
            // Tower.
            float base = 134, top = 57;
            fill(by(0xfffff6de, 0xffe9cbb8));
            shape(c, -67, top, -49, top, -44, base, -72, base);
            fill(by(0xffec5b41, 0xffcf6256));
            shape(c, -67.8f, 70, -48.2f, 70, -47.2f, 85, -68.8f, 85);
            shape(c, -69.8f, 100, -46.2f, 100, -45.2f, 115, -70.8f, 115);
            shader(new LinearGradient(-72, 0, -44, 0, new int[]{0x66402460, 0x28402460, 0x00ffffff, 0x30fff0d0}, new float[]{0, .34f, .62f, 1}, CLAMP));
            shape(c, -67, top, -49, top, -44, base, -72, base);
            fill(fore);
            c.drawRoundRect(-61, 122, -55, base, 3, 3, p);
            c.drawRect(-61, 126, -55, base, p);
            fill(night ? light : fore);
            c.drawRoundRect(-60, 89, -56.4f, 95.6f, 1.8f, 1.8f, p);
            c.drawRoundRect(-60, 75, -56.4f, 81, 1.8f, 1.8f, p);
            // Gallery and lamp room.
            fill(fore);
            shape(c, -72, 57.6f, -44, 57.6f, -46.4f, 61, -69.6f, 61);
            c.drawRect(-71, 50.6f, -45, 51.7f, p);
            for (int i = 0; i < 7; i++) c.drawRect(-71 + i * 4.2f, 51, -70.2f + i * 4.2f, 58, p);
            fill(0xffffe9a8);
            c.drawRect(-65.6f, 40, -50.4f, 57.6f, p);
            fill(fore);
            for (int i = 0; i < 4; i++) c.drawRect(-66 + i * 5.2f, 40, -65 + i * 5.2f, 57.6f, p);
            c.drawRect(-67.4f, 38.6f, -48.6f, 41, p);
            fill(by(0xffe94c3e, 0xffcc5954));
            begin(-68, 39);
            q.quadTo(-65, 27, -58, 25);
            q.quadTo(-51, 27, -48, 39);
            end(c);
            fill(by(0x44fff0d0, 0x33ffd0b0));
            begin(-57, 25.4f);
            q.quadTo(-51, 28, -48.6f, 38.6f);
            q.lineTo(-53, 38.6f);
            q.quadTo(-53.6f, 30, -57, 25.4f);
            end(c);
            line(c, -58, 25, -58, 15, 1.3f, fore);
            fill(light);
            c.drawCircle(-58, 15, 1.8f, p);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            float g = swell(touch);
            // Down to the water and up again: it reads the sea in slow lines.
            float turn = 32 + 6 * sin(t * .55f + 1.2f) + 16 * shake(touch, 1);
            c.save();
            c.translate(-58, 48.6f);
            float reach = 103 / (float) Math.tan(Math.toRadians(turn)), x = -58 + reach;
            shader(beam);
            p.setAlpha((int) (205 + 50 * g));
            begin(2, -3);
            q.lineTo(reach + 50, 100);
            q.quadTo(reach + 46, 113, reach - 6, 113);
            q.quadTo(reach - 44, 112, reach - 50, 101);
            q.lineTo(-1, 3);
            end(c);
            c.save();
            c.scale(-1, 1);
            c.rotate(-turn * .5f);
            shader(back);
            begin(4, -2.4f);
            q.lineTo(320, -24);
            q.lineTo(320, 24);
            q.lineTo(4, 2.4f);
            end(c);
            c.restore();
            c.restore();
            // Where the light touches the water.
            c.save();
            c.translate(x, 150);
            c.scale(1.7f, .42f);
            shader(pool);
            c.drawCircle(0, 0, 40, p);
            c.restore();
            for (int i = 0; i < 13; i++) {
                float a = sin(t * 1.4f + i * 2.3f), wx = x - 58 + i * 47 % 116, near = 1 - Math.abs(wx - x) / 66;
                fill(0xfffffbe6);
                p.setAlpha((int) (Math.max(0, near) * (150 + 70 * a)));
                wave(c, wx, 141 + i * 31 % 24, 9 + 5 * a, 1.5f);
            }
            sheet(c, 1);
            c.save();
            c.translate(-58, 48.6f);
            shader(halo);
            p.setAlpha((int) (by(150, 210) + 40 * g + 12 * sin(t * 2.1f)));
            c.drawCircle(0, 0, 40, p);
            c.restore();
            // A buoy with someone who has seen everything already.
            float bob = 1.2f * sin(t * 1.3f), tilt = 3 * sin(t * 1.05f) + 9 * shake(touch, 2);
            c.save();
            c.translate(78, 170 + bob);
            fill(fore);
            p.setAlpha(80);
            wave(c, -17, 3, 36, 4);
            c.rotate(tilt);
            fill(by(0xffef5f43, 0xffd06357));
            begin(-13, 0);
            q.lineTo(-6, -20);
            q.lineTo(6, -20);
            q.lineTo(13, 0);
            q.quadTo(0, 6, -13, 0);
            end(c);
            fill(by(0xfffff3d6, 0xffdccfe0));
            begin(-10.6f, -7);
            q.lineTo(-8.4f, -13.4f);
            q.lineTo(8.4f, -13.4f);
            q.lineTo(10.6f, -7);
            q.quadTo(0, -4, -10.6f, -7);
            end(c);
            fill(0x30301848);
            begin(-13, 0);
            q.lineTo(-6, -20);
            q.lineTo(-1, -20);
            q.lineTo(-3, 3);
            q.quadTo(-9, 2.6f, -13, 0);
            end(c);
            fill(fore);
            c.drawRoundRect(-7, -23, 7, -19.6f, 1.4f, 1.4f, p);
            gull(c, -1, -23 - 5 * g, .74f, turn > 31 ? -1 : 1, g * (.6f + .4f * sin(touch * 40)));
            c.restore();
            fill(by(0xfffff6dc, 0xffcbbfe8));
            p.setAlpha(170);
            wave(c, 60, 173.6f, 37 + 3 * sin(t), 1.5f);
        }
    }

    /** Half open on the wet sand. A touch opens it, and shows what it is keeping the place for. */
    private static final class Shell extends Vista {
        private final Shader nacre, dish, coral, under, pearl, glow;
        Shell(Ui u) {
            super(u, Hour.DAWN, Hour.DUSK);
            nacre = new RadialGradient(0, 0, 72, new int[]{lit(0xfffff8ea, .42f), lit(0xffffdcd2, .32f), lit(0xffe9b3d6, .25f), lit(0xffb79be0, .23f)}, new float[]{0, .4f, .78f, 1}, CLAMP);
            dish = new LinearGradient(0, -13, 0, 13, lit(0xffb77bb4, .13f), lit(0xffffd9cf, .32f), CLAMP);
            coral = new LinearGradient(-60, -70, 60, -10, new int[]{lit(0xffd2574f, .13f), lit(0xffff8f6b, .25f), lit(0xffffb98a, .29f)}, null, CLAMP);
            under = new LinearGradient(-50, 0, 50, 34, new int[]{lit(0xffc24b4c, .10f), lit(0xfffb8463, .21f), lit(0xffffb082, .25f)}, null, CLAMP);
            pearl = new RadialGradient(3, -4, 13, new int[]{0xffffffff, lit(0xfffff1e4, .47f), lit(0xffe3b9d8, .36f), lit(0xffa98fd4, .32f)}, new float[]{0, .35f, .78f, 1}, CLAMP);
            glow = new RadialGradient(0, 0, 46, new int[]{0xd8fff6d6, 0x55ffe2b0, 0x00ffd9a0}, new float[]{0, .4f, 1}, CLAMP);
        }
        @Override float[] close() { return new float[]{0, 130, 124}; }
        @Override void draw(Canvas c, int sheet) {
            sky(c, 58, 96, night ? 30 : 44, night ? 12 : 15);
            cloud(c, -70, 26, .8f);
            cloud(c, 26, 34, .5f);
            hills(c, 58, .62f, 1);
            sea(c, 58, 128, 96);
            // Sand, wet where the last wave has been.
            shader(new LinearGradient(0, 96, 0, 200, lit(0xffffe3b4, .13f), lit(0xfff2b98a, .06f), CLAMP));
            begin(-half - 14, 108);
            q.cubicTo(-90, 92, -30, 116, 30, 102);
            q.cubicTo(80, 92, 120, 104, half + 14, 92);
            q.lineTo(half + 14, 214);
            q.lineTo(-half - 14, 214);
            end(c);
            fill(lit(0xffd99a86, .04f));
            p.setAlpha(120);
            begin(-half - 14, 108);
            q.cubicTo(-90, 92, -30, 116, 30, 102);
            q.cubicTo(80, 92, 120, 104, half + 14, 92);
            q.lineTo(half + 14, 104);
            q.cubicTo(120, 118, 80, 104, 30, 115);
            q.cubicTo(-30, 130, -90, 106, -half - 14, 122);
            end(c);
            for (int i = 0; i < 70; i++) {
                float x = -half + i * 61.7f % (half * 2), y = 122 + i * i * 7 % 74;
                fill(i % 3 == 0 ? 0x30ffffff : i % 3 == 1 ? 0x26884a50 : 0x1f3c2a60);
                c.drawCircle(x, y, .5f + i % 4 * .22f, p);
            }
            for (int i = 0; i < 6; i++) {
                float y = 136 + i * 12;
                begin(-half - 14, y);
                q.cubicTo(-80, y - 7, -20, y + 7, 40, y - 2);
                q.cubicTo(90, y - 9, 130, y + 5, half + 14, y - 4);
                trace(c, 1.1f, 0x1c9a4c56);
            }
            star(c, -104, 158, 17, -14);
            pebble(c, 98, 142, 9, 5.4f, lit(0xffb9a9c9, .08f));
            pebble(c, 112, 146, 5.4f, 3.4f, lit(0xfff3e0d4, .13f));
            pebble(c, -72, 184, 7, 4, lit(0xff8f88b8, .06f));
            pebble(c, 74, 186, 11, 6, lit(0xffe9cfc4, .11f));
            // Grass of the dune.
            for (int i = 0; i < 9; i++) {
                float x = half - 6 - i * 4.4f, lean = 9 + i * 5 % 8;
                float tip = 158 + i * 11 % 21;
                begin(x - 2.2f, 210);
                q.quadTo(x - 3.4f, 184, x - lean * 1.5f, tip);
                q.quadTo(x + 1, 184, x + 2.6f, 210);
                fill(i % 3 == 0 ? by(0xff5f9a7c, 0xff31486e) : i % 3 == 1 ? leaf : by(0xff3f7f78, 0xff243c60));
                end(c);
            }
            // Where the shell lies.
            fill(by(0x4a8a3f58, 0x66080c24));
            c.drawOval(-72, 170, 58, 188, p);
        }
        private void pebble(Canvas c, float x, float y, float a, float b, int tint) {
            fill(0x33502c50);
            c.drawOval(x - a - 2, y - b * .3f, x + a - 1, y + b * 1.2f, p);
            fill(tint);
            c.drawOval(x - a, y - b, x + a, y + b, p);
            fill(0x44fff6e4);
            c.drawOval(x - a * .2f, y - b * .8f, x + a * .75f, y - b * .05f, p);
        }
        private void star(Canvas c, float x, float y, float r, float turn) {
            fill(0x44702c48);
            c.drawOval(x - r, y - r * .1f, x + r * .9f, y + r * .8f, p);
            c.save();
            c.translate(x, y);
            c.scale(1, .72f);
            Forms.trace(q, Forms.Kind.STARFISH, Forms.Kind.STARFISH, 0, 0, 0, r, turn);
            fill(lit(0xffff8a5c, .19f));
            c.drawPath(q, p);
            Forms.trace(q, Forms.Kind.STARFISH, Forms.Kind.STARFISH, 0, 1, -1.4f, r * .66f, turn);
            fill(lit(0xffffb184, .23f));
            c.drawPath(q, p);
            c.restore();
            for (int i = 0; i < 5; i++) for (int k = 1; k < 4; k++) {
                double a = Math.toRadians(turn + 18 + 72 * i);
                fill(0x88fff1d8);
                c.drawCircle(x + (float) Math.cos(a) * r * .2f * k, y + (float) Math.sin(a) * r * .145f * k, 1.1f - k * .18f, p);
            }
        }
        /** A fan with rounded lobes, from the hinge at the origin. */
        private void fan(float r, float tall, float spread) {
            int lobes = 9;
            q.rewind();
            q.moveTo(-9, 0);
            double from = Math.toRadians(180 + 90 - spread), step = Math.toRadians(2 * spread / lobes);
            for (int i = 0; i <= lobes; i++) {
                double a = from + step * i;
                float k = r * (1 - .10f * (float) Math.pow(Math.abs(i - lobes / 2f) / (lobes / 2f), 2));
                float x = k * (float) Math.cos(a), y = k * (float) Math.sin(a) * tall;
                if (i == 0) { q.lineTo(x, y); continue; }
                double m = a - step / 2;
                float far = k * 1.115f;
                q.quadTo(far * (float) Math.cos(m), far * (float) Math.sin(m) * tall, x, y);
            }
            q.lineTo(9, 0);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 58, 34, 96);
            // The last wave comes up the sand and goes back.
            float up = 6 * sin(t * .7f);
            for (int i = 0; i < 2; i++) {
                float y = up * (1 - i * .4f) + i * 5;
                begin(-half - 14, 107 + y);
                q.cubicTo(-90, 91 + y, -30, 115 + y, 30, 101 + y);
                q.cubicTo(80, 91 + y, 120, 103 + y, half + 14, 91 + y);
                q.lineTo(half + 14, 96 + y);
                q.cubicTo(120, 109 + y, 80, 96 + y, 30, 106 + y);
                q.cubicTo(-30, 121 + y, -90, 97 + y, -half - 14, 112 + y);
                fill(i == 0 ? by(0xe6ffffff, 0xaad9d2f2) : by(0x70ffffff, 0x50d9d2f2));
                end(c);
            }
            float g = swell(touch), open = .58f + .035f * sin(t * .9f) + .34f * g;
            c.save();
            c.translate(0, 146);
            // Upper valve: its thickness, then the inside.
            c.save();
            c.translate(0, 4);
            fan(70, open + .05f, 76);
            shader(coral);
            end(c);
            fan(64, open, 76);
            shader(nacre);
            end(c);
            for (int i = 1; i < 9; i++) {
                double a = Math.toRadians(180 + 14 + i * 152 / 9.0);
                float dx = (float) Math.cos(a), dy = (float) Math.sin(a) * open;
                begin(dx * 12, dy * 12);
                q.lineTo(dx * 60, dy * 60);
                trace(c, 1.4f, by(0x3ab0609c, 0x44402a70));
                begin(dx * 14 + .9f, dy * 14);
                q.lineTo(dx * 59 + 1.3f, dy * 59);
                trace(c, .8f, by(0x90fffaf0, 0x50fff0ff));
            }
            c.restore();
            // Lower valve: inside, pearl, lip, outside.
            shader(dish);
            c.drawOval(-59, -11, 59, 15, p);
            c.save();
            c.translate(0, -3);
            shader(glow);
            p.setAlpha((int) (by(110, 150) + 105 * g + 14 * sin(t * 1.6f)));
            c.drawCircle(0, 0, 46, p);
            fill(by(0x55803a78, 0x77180f3a));
            c.drawOval(-12, 7, 13, 13, p);
            shader(pearl);
            c.drawCircle(0, 0, 11, p);
            fill(0xe6ffffff);
            c.drawOval(1.4f, -7.4f, 6.4f, -3.4f, p);
            c.restore();
            begin(-61, 2);
            for (int i = 0; i < 9; i++) {
                double a = Math.toRadians(180 - (i + 1) * 20), m = Math.toRadians(180 - (i + .5f) * 20);
                q.quadTo(62 * (float) Math.cos(m), 3 + 18.6f * (float) Math.sin(m), 61 * (float) Math.cos(a), 2 + 13 * (float) Math.sin(a));
            }
            q.cubicTo(56, 22, 32, 39, 0, 39);
            q.cubicTo(-32, 39, -56, 22, -61, 2);
            shader(under);
            end(c);
            for (int i = 1; i < 9; i++) {
                double a = Math.toRadians(180 - i * 20);
                float x = 61 * (float) Math.cos(a), y = 3 + 13 * (float) Math.sin(a);
                begin(x, y);
                q.quadTo(x * .72f, y + (38 - y) * .7f, x * .12f, 38);
                trace(c, 1.5f, by(0x44901f3c, 0x55200c34));
                begin(x + 1.6f, y + .6f);
                q.quadTo(x * .72f + 1.8f, y + (38 - y) * .66f, x * .12f + 1, 37);
                trace(c, .8f, by(0x70ffe2c4, 0x40ffd0c0));
            }
            begin(-61, 2);
            for (int i = 0; i < 9; i++) {
                double a = Math.toRadians(180 - (i + 1) * 20), m = Math.toRadians(180 - (i + .5f) * 20);
                q.quadTo(62 * (float) Math.cos(m), 3 + 18.6f * (float) Math.sin(m), 61 * (float) Math.cos(a), 2 + 13 * (float) Math.sin(a));
            }
            trace(c, 2, lit(0xffffe6cd, .34f));
            // What it is waiting for.
            if (touch < 1) for (int i = 0; i < 3; i++) {
                float f = Math.max(0, Math.min(1, touch * 1.5f - i * .16f));
                heart(c, (i - 1) * 21 * f + 3 * sin(f * 6 + i), -14 - 58 * f - (i == 1 ? 12 : 0), (i == 1 ? 1.25f : .85f) * ease(f * 4), sin(PI * f));
            }
            c.restore();
        }
        private void heart(Canvas c, float x, float y, float s, float alpha) {
            if (alpha <= 0 || s <= 0) return;
            c.save();
            c.translate(x, y);
            c.scale(s, s);
            fill(by(0xffef5f43, 0xffff9a7c));
            p.setAlpha((int) (255 * alpha));
            begin(0, 7);
            q.cubicTo(-12, -1, -8, -9, -3.6f, -8);
            q.quadTo(-1, -7.6f, 0, -4.6f);
            q.quadTo(1, -7.6f, 3.6f, -8);
            q.cubicTo(8, -9, 12, -1, 0, 7);
            end(c);
            c.restore();
        }
    }

    /** Not a breath of wind: the pennant hangs, and the sea is a mirror. */
    private static final class Becalmed extends Vista {
        private final Shader cloth, jib;
        Becalmed(Ui u) {
            super(u, Hour.DAWN, Hour.NIGHT);
            cloth = new LinearGradient(-46, -30, -6, -40, new int[]{lit(0xfffffaec, .5f), lit(0xffffeecb, .46f), lit(0xffffd6a2, .42f)}, null, CLAMP);
            jib = new LinearGradient(2, -40, 40, -40, new int[]{lit(0xffffce8e, .42f), lit(0xffffefcc, .5f)}, null, CLAMP);
        }
        @Override float[] close() { return new float[]{2, 98, 128}; }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 1) { hull(c); return; }
            if (sheet == 2) {
                fill(by(0xffffffff, 0xff8f96cc));
                float[][] fog = {{-half - 40, 92, 190, 11}, {20, 97, half + 10, 9}, {-60, 101, 150, 6}};
                for (float[] f : fog) for (int i = 0; i < 3; i++) {
                    p.setAlpha(by(64, 22) + i * 12);
                    wave(c, f[0] + i * 11, f[1] + i * 1.4f, f[2] - i * 22, f[3] - i * 2.6f);
                }
                return;
            }
            sky(c, 106, -82, night ? 44 : 70, night ? 14 : 18);
            cloud(c, 62, 34, .8f);
            cloud(c, half - 10, 60, .55f);
            cloud(c, -30, 52, .4f);
            hills(c, 106, .7f, 1);
            // The same sky, upside down.
            int[] sky = hour.sky;
            shader(new LinearGradient(0, 106, 0, 204, new int[]{sky[4], Ui.mix(sky[3], haze, .35f), Ui.mix(sky[2], water, by(38, 55) / 100f), Ui.mix(water, deep, by(10, 50) / 100f), deep},
                    new float[]{0, .12f, .36f, .72f, 1}, CLAMP));
            c.drawRect(-half - 14, 106, half + 14, 214, p);
            int save = c.saveLayerAlpha(-half - 14, 106, half + 14, 160, 90);
            c.translate(0, 212);
            c.scale(1, -1);
            hills(c, 106, .5f, 1);
            c.restoreToCount(save);
            for (int i = 0; i < 11; i++) {
                float f = i / 11f, len = 30 - 11 * f + i * 7 % 5;
                fill(by(0xfffff6d8, 0xffe6e0ff));
                p.setAlpha((int) (210 * (1 - .8f * f)));
                wave(c, -82 - len / 2, 109 + f * 46, len, 1.7f);
            }
            for (int i = 0; i < 16; i++) {
                fill(i % 2 == 0 ? 0x40ffffff : 0x1c1c2a70);
                float y = 122 + i * 31 % 76, len = 34 + i * 43 % 70;
                wave(c, -half + i * 97 % (half * 2) - 20, y, len, .8f + (y - 120) * .008f);
            }
        }
        private void hull(Canvas c) {
            fill(lit(0xfffffae9, .5f));
            begin(-28, -9);
            q.lineTo(-20, -15);
            q.lineTo(10, -15);
            q.lineTo(21, -9);
            end(c);
            fill(fore);
            c.drawRoundRect(-22, -16, 12, -14, 1, 1, p);
            for (int i = 0; i < 3; i++) {
                fill(night ? light : fore);
                c.drawRoundRect(-18 + 10 * i, -13.6f, -10 + 10 * i, -10.6f, .9f, .9f, p);
            }
            for (int i = 0; i < 4; i++) line(c, 21 + i * 9, -11 - i * .8f, 21 + i * 9, -7.6f - i * .8f, .6f, fore);
            line(c, 21, -11, 48, -13.4f, .6f, fore);
            line(c, -50, -15, -50, -10, .8f, fore);
            line(c, -50, -15, -36, -13, .7f, fore);
            shader(new LinearGradient(-48, -14, 22, 6, new int[]{by(0xff1b2c58, 0xff101936), by(0xff3a4c80, 0xff2a3768), fore}, null, CLAMP));
            begin(-55, -12);
            q.quadTo(-6, -7, 57, -13);
            q.lineTo(43, -1);
            q.quadTo(35, 1, -40, 0);
            q.quadTo(-52, -1, -55, -12);
            end(c);
            fill(lit(0xffff7748, .5f));
            begin(-55, -12);
            q.quadTo(-5, -7, 57, -13);
            q.lineTo(53, -9.6f);
            q.quadTo(-9, -5, -54, -9);
            end(c);
            begin(-55, -12);
            q.quadTo(-5, -8, 57, -13);
            trace(c, 1.1f, lit(0xfffffae9, .5f));
            fill(by(0xffffedc5, 0xffffca65));
            for (int i = 0; i < 4; i++) c.drawCircle(9 + i * 7, -4.5f - i * .18f, 1.1f, p);
        }
        /** Cloth between hanging, with w 0, and full with 1. */
        private void main(float w) {
            begin(-6, -89);
            q.cubicTo(-11 - 8 * w, -67, -19 - 18 * w, -41 + 2 * w, -46 - 2 * w, -19.5f);
            q.quadTo(-28, -11.6f - 2.4f * w, -6, -16.6f);
        }
        private void fore(float w) {
            begin(.6f, -83);
            q.quadTo(19 + 11 * w, -50 - 4 * w, 44, -18);
            q.quadTo(27 - 6 * w, -10 - 12 * w, 5 - 4 * w, -13.6f);
            q.quadTo(9 - 4 * w, -46, .6f, -83);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            float g = swell(touch), w = g * .95f, bob = .35f * sin(t * .8f) + .8f * shake(touch, 2);
            float roll = .5f * sin(t * .62f) + 1.4f * g + 1.6f * shake(touch, 1.5f);
            // The mirror: the same three shapes, and a few lines that break them.
            c.save();
            c.translate(2, 140);
            c.scale(1, -.86f);
            c.rotate(roll);
            fill(by(0xfffff4dd, 0xff9a9cd0));
            p.setAlpha(by(120, 70));
            main(w);
            end(c);
            p.setAlpha(by(96, 54));
            fore(w);
            end(c);
            fill(fore);
            p.setAlpha(170);
            begin(-55, -12);
            q.quadTo(-6, -7, 57, -13);
            q.lineTo(43, -1);
            q.lineTo(-42, 0);
            end(c);
            line(c, -3, -97, -3, -12, 1.8f, by(0x66152953, 0x660e1938));
            c.restore();
            for (int i = 0; i < 9; i++) {
                float y = 146 + i * i * .62f + i * 1.8f, k = sin(t * .7f + i * 1.9f), len = 52 + i * 29 % 40 + (6 + 26 * g) * k;
                fill(i % 2 == 0 ? by(0xffcfe3f4, 0xff6a78b8) : by(0xff8fb7dc, 0xff2c3a7a));
                p.setAlpha((int) (by(140, 120) + 60 * g));
                wave(c, 2 - len / 2 + i * 37 % 34 - 16 + 3 * k, y, len, 1.1f + .1f * i);
            }
            c.save();
            c.translate(2, 139 + bob);
            c.rotate(roll);
            line(c, -49, -10, -3, -93, .7f, 0x96604358);
            line(c, -2, -90, 51, -11, .7f, 0xb8644852);
            line(c, -3, -98, -3, -8, 2, fore);
            line(c, -2.4f, -98, -2.4f, -12, .75f, lit(0xffffb87e, .4f));
            // The pennant: down along the mast, and out with the wind.
            float e = 1 - w, wag = w * sin(touch * 34);
            fill(lit(0xffff6d48, .62f));
            begin(-3, -99);
            q.cubicTo(-7 - 3 * w, -98 - 4 * w, -8 - 9 * w, -92 - 2 * w + wag, -7.6f - 18.4f * w, -80 - 15 * w + 2 * wag);
            q.lineTo(-6 - 14 * w, -83 - 8 * w + wag);
            q.lineTo(-3.8f - 21 * w, -78.6f - 8.4f * w + wag);
            q.quadTo(-4.8f - 8 * w, -88 - 2 * w, -3, -91);
            end(c);
            fill(lit(0xffd44a3a, .5f));
            begin(-3, -97 + 6 * w);
            q.quadTo(-4.6f - 6 * w, -90, -3.8f - 21 * w, -78.6f - 8.4f * w + wag);
            q.quadTo(-3 - 5 * w, -86 - 2 * w, -3, -91);
            end(c);
            shader(cloth);
            main(w);
            end(c);
            // Folds, only while there is no wind.
            for (int i = 0; i < 4; i++) {
                float x = -11 - i * 8.2f, top = -72 + i * 13.5f;
                begin(x + 2, top);
                q.cubicTo(x + 5, top + 14, x - 3, -34 + i * 2, x - 1.4f, -17.4f + i * .3f);
                trace(c, 1.7f, lit(0xffe39a6a, .3f) & 0xffffff | (int) (120 * e) << 24);
                begin(x + 3.6f, top + 3);
                q.cubicTo(x + 6.6f, top + 16, x - 1.4f, -34 + i * 2, x + .4f, -17.4f);
                trace(c, 1, 0xffffff | (int) (by(170, 60) * e) << 24);
            }
            begin(-46 - 2 * w, -19.5f);
            q.quadTo(-28, -11.6f - 2.4f * w, -6, -16.6f);
            q.lineTo(-6, -19.4f);
            q.quadTo(-28, -15 - 3 * w, -43.4f, -22.4f - 2 * w);
            fill(lit(0xfffa7945, .5f));
            end(c);
            shader(jib);
            fore(w);
            end(c);
            for (int i = 0; i < 2; i++) {
                begin(6 + i * 7, -68 + i * 13);
                q.cubicTo(13 + i * 8, -50, 8 + i * 9, -34, 13 + i * 10, -14);
                trace(c, 1.6f, lit(0xffe39a6a, .3f) & 0xffffff | (int) (110 * e) << 24);
            }
            begin(.6f, -83);
            q.quadTo(19 + 11 * w, -50 - 4 * w, 44, -18);
            trace(c, 1.9f, lit(0xffff9756, .46f));
            line(c, -47, -17.6f, -3, -14.5f, 1.7f, fore);
            sheet(c, 1, -60, -20, 62, 5);
            c.restore();
            c.save();
            c.translate(5 * sin(t * .21f), 0);
            sheet(c, 2);
            c.restore();
        }
    }

    /** The bottle has come back, the message has not. The day is almost over. */
    private static final class Bottle extends Vista {
        private Shader swell;
        Bottle(Ui u) { super(u, Hour.GOLD, Hour.DUSK); }
        @Override float[] close() { return new float[]{6, 126, 146}; }
        @Override void size(float half, float scale) {
            super.size(half, scale);
            swell = new LinearGradient(0, 140, 0, 206, new int[]{Ui.mix(water, haze, .18f) & 0xffffff | 0xd2000000, water & 0xffffff | 0xe8000000, deep}, new float[]{0, .35f, 1}, CLAMP);
        }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 1) { glass(c); return; }
            if (sheet == 2) { cork(c); return; }
            sky(c, 96, 66, night ? 46 : 94, night ? 15 : 25);
            cloud(c, -66, 34, .95f);
            cloud(c, 36, 50, .5f);
            cloud(c, half - 18, 26, .62f);
            hills(c, 96, .8f, -1);
            sea(c, 96, 206, 66);
            // A shore too far to reach.
            begin(-half - 14, 96);
            q.quadTo(-half + 10, 86, -half + 34, 90);
            q.quadTo(-half + 52, 91, -half + 66, 96);
            fill(rock);
            end(c);
        }
        private void glass(Canvas c) {
            int edge = by(0xff1c6f78, 0xff5fb8bd);
            q.rewind();
            q.moveTo(-47, -13);
            q.quadTo(-47, -19, -41, -19);
            q.lineTo(12, -19);
            q.cubicTo(26, -19, 27, -7.4f, 38, -7);
            q.lineTo(55, -7);
            q.lineTo(55, 7);
            q.lineTo(38, 7);
            q.cubicTo(27, 7.4f, 26, 19, 12, 19);
            q.lineTo(-41, 19);
            q.quadTo(-47, 19, -47, 13);
            shader(new LinearGradient(0, -19, 0, 19, new int[]{by(0x70d8fff2, 0x5ca8e8ea), by(0x5a7fd9cf, 0x406fb8d0), by(0xa82f9aa0, 0x8a2a6f94)}, new float[]{0, .5f, 1}, CLAMP));
            end(c);
            q.close();
            trace(c, 1.7f, edge & 0xffffff | 0xd8000000);
            // Thick glass at the bottom, and light through it.
            fill(edge & 0xffffff | 0x58000000);
            begin(-47, -12);
            q.quadTo(-36, 0, -47, 12);
            end(c);
            fill(by(0x66ffd9a6, 0x44ffcf9c));
            begin(-40, 8);
            q.quadTo(-12, 15, 14, 11);
            q.quadTo(24, 9, 30, 4);
            q.quadTo(26, 14.6f, 12, 16.4f);
            q.lineTo(-38, 16.4f);
            end(c);
            fill(0xd6ffffff);
            c.drawRoundRect(-38, -14.6f, 8, -11.4f, 1.6f, 1.6f, p);
            c.drawCircle(13.4f, -12, 1.6f, p);
            fill(0x7affffff);
            c.drawRoundRect(-36, -9, -8, -7.6f, .8f, .8f, p);
            c.drawRoundRect(38, -4.6f, 51, -2.9f, .9f, .9f, p);
            // Only the ribbon that held the paper is left.
            begin(-20, 12);
            q.cubicTo(-14, 5, -6, 15, 0, 9);
            q.cubicTo(3, 6, 7, 11, 4, 13.6f);
            trace(c, 2.1f, lit(0xffee5c40, .7f));
            // Lip of the neck.
            fill(edge & 0xffffff | 0xb4000000);
            c.drawRoundRect(51, -8.8f, 57.4f, 8.8f, 2.4f, 2.4f, p);
            fill(0x9affffff);
            c.drawRoundRect(52.4f, -6.6f, 54, 1, .8f, .8f, p);
        }
        private void cork(Canvas c) {
            fill(lit(0xffd79a5e, .4f));
            c.drawRoundRect(-7, -5, 7, 5, 2.2f, 2.2f, p);
            fill(lit(0xfff2c38c, .4f));
            c.drawOval(3.6f, -5, 9, 5, p);
            fill(lit(0xffa96b3e, .3f));
            c.drawCircle(-3, -1.6f, .8f, p);
            c.drawCircle(.6f, 2, .7f, p);
            c.drawCircle(6.4f, 1, .6f, p);
        }
        private float crest(float x, float t) { return 151 + 3.2f * sin(x * .031f + t * 1.05f) + 1.5f * sin(x * .071f - t * .8f); }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 96, 52, 66);
            float dip = 13 * shake(touch, 1.5f), y = crest(0, t) - 18 + dip, tilt = -21 + 3.4f * sin(t * 1.05f + .6f) + 15 * shake(touch, 1.5f);
            c.save();
            c.translate(-2, y);
            c.rotate(tilt);
            c.scale(1.2f, 1.2f);
            sheet(c, 1, -52, -24, 62, 24);
            c.restore();
            float cy = crest(96, t) - 2 - 24 * swell(Math.min(1, touch * 1.7f));
            c.save();
            c.translate(96, cy);
            c.rotate(-24 + 9 * sin(t * 1.3f) + (touch < 1 ? 360 * ease(touch * 1.7f) : 0));
            sheet(c, 2, -12, -8, 12, 8);
            c.restore();
            // The nearest swell covers what is under water.
            begin(-half - 14, 216);
            for (float x = -half - 14; ; x += 12) {
                q.lineTo(x, crest(x, t));
                if (x > half + 14) break;
            }
            q.lineTo(half + 26, 216);
            shader(swell);
            end(c);
            for (int i = 0; i < 9; i++) {
                float f = sin(t * 1.05f + i * 1.7f), x = i < 3 ? -46 + i * 30 + 3 * f : -half + i * 83 % (half * 2), wy = i < 3 ? crest(x + 12, t) + .6f : 164 + i * 13 % 32;
                fill(i < 3 ? by(0xfffff8e4, 0xffd9cdf0) : by(0xffa9dcf0, 0xff6f86c4));
                p.setAlpha((int) ((i < 3 ? 200 : 90) + 40 * f));
                wave(c, x, wy, 22 + 5 * f + i % 3 * 6, 1.6f);
            }
        }
    }

    /** The gate of the harbor, closed. The lamp is on: somebody has the key. */
    private static final class Gate extends Vista {
        private final Shader glow;
        Gate(Ui u) {
            super(u, Hour.GOLD, Hour.DUSK);
            glow = new RadialGradient(0, 0, 46, new int[]{by(0x9cfff0b8, 0xccffd98a), by(0x38ffd98a, 0x55ffb35c), 0x00ffb050}, new float[]{0, .4f, 1}, CLAMP);
        }
        @Override float[] close() { return new float[]{-8, 104, 128}; }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 0) {
                sky(c, 116, 14, night ? 64 : 92, night ? 10 : 15);
                hills(c, 116, .7f, 1);
                sea(c, 116, 176, 14);
                return;
            }
            if (sheet == 2) { iron(c); return; }
            if (sheet == 3) { lock(c); return; }
            float l = -half - 14, r = half + 14;
            int wall = lit(0xfff3b184, .16f), base = lit(0xffc98d84, .1f), cap = lit(0xffe8694c, .2f);
            // Wall with the opening left out.
            q.rewind();
            q.setFillType(android.graphics.Path.FillType.EVEN_ODD);
            q.moveTo(l, 30);
            q.lineTo(-62, 30);
            q.quadTo(-56, 10, 0, 8);
            q.quadTo(56, 10, 62, 30);
            q.lineTo(r, 30);
            q.lineTo(r, 174);
            q.lineTo(l, 174);
            q.close();
            arch(43);
            shader(new LinearGradient(l, 0, r, 0, new int[]{Ui.mix(wall, by(0xffb8607a, 0xff141a44), .34f), wall, lit(0xffffc894, .2f)}, new float[]{0, .5f, 1}, CLAMP));
            c.drawPath(q, p);
            q.setFillType(android.graphics.Path.FillType.WINDING);
            // Old plaster.
            for (int i = 0; i < 13; i++) {
                float x = l + i * 67.3f % (r - l), y = 44 + i * 41 % 88;
                if (Math.abs(x) < 74) continue;
                fill(i % 2 == 0 ? 0x1affffff : 0x14702a50);
                c.drawRoundRect(x, y, x + 13 + i * 5 % 9, y + 4.4f, 1.4f, 1.4f, p);
            }
            stones(c, l, 146, -57, 174, 9.4f, base);
            stones(c, 57, 146, r, 174, 9.4f, base);
            // Tiles along the top.
            for (int side = -1; side < 2; side += 2) for (float x = 64; x < half + 16; x += 8.4f) {
                fill(((int) (x / 8.4f)) % 2 == 0 ? cap : lit(0xfff68a62, .2f));
                c.drawRoundRect(side * x - 4.6f, 24, side * x + 4.6f, 32, 3.2f, 3.2f, p);
                fill(0x40301040);
                c.drawRect(side * x - 4.6f, 30.6f, side * x + 4.6f, 32.4f, p);
            }
            begin(-63, 30);
            q.quadTo(-56, 9, 0, 7);
            q.quadTo(56, 9, 63, 30);
            trace(c, 5.4f, cap);
            begin(-62, 27.4f);
            q.quadTo(-55, 7.4f, 0, 5.4f);
            q.quadTo(55, 7.4f, 62, 27.4f);
            trace(c, 1.3f, lit(0xffffb38a, .3f));
            // Dressed stones around the arch.
            int[] tones = {lit(0xfffff0d2, .2f), lit(0xfff6d8b4, .2f), lit(0xffffe6c2, .2f)};
            for (int side = -1; side < 2; side += 2) for (int i = 0; i < 6; i++) {
                float y = 88 + i * 14.4f, wide = i % 2 == 0 ? 15 : 11;
                fill(tones[(i + side + 3) % 3]);
                c.drawRect(side < 0 ? -43 - wide : 43, y, side < 0 ? -43 : 43 + wide, y + 13.6f, p);
            }
            for (int i = 0; i < 9; i++) {
                double a = Math.PI + (i + .04) * Math.PI / 9, b = Math.PI + (i + .96) * Math.PI / 9;
                float out = i == 4 ? 60 : i % 2 == 0 ? 57 : 54;
                fill(i == 4 ? lit(0xfffff6e0, .3f) : tones[i % 3]);
                shape(c, 43 * (float) Math.cos(a), 88 + 43 * (float) Math.sin(a), out * (float) Math.cos(a), 88 + out * (float) Math.sin(a),
                        out * (float) Math.cos(b), 88 + out * (float) Math.sin(b), 43 * (float) Math.cos(b), 88 + 43 * (float) Math.sin(b));
            }
            // Thickness of the wall, on the side away from the light.
            fill(0x55401848);
            q.rewind();
            q.moveTo(-43, 174);
            q.lineTo(-43, 88);
            q.arcTo(-43, 45, 43, 131, 180, 140, false);
            q.lineTo(30, 62);
            q.cubicTo(8, 40, -36, 52, -37, 92);
            q.lineTo(-37, 174);
            end(c);
            // Ground, with the shadow of the bars coming towards us.
            shader(new LinearGradient(0, 172, 0, 208, lit(0xffe9b390, .12f), lit(0xffb87f80, .06f), CLAMP));
            c.drawRect(l, 172, r, 214, p);
            fill(by(0x55fff0c4, 0x2affe0b0));
            shape(c, -43, 172, 43, 172, 74, 214, -74, 214);
            for (int i = 0; i < 9; i++) {
                float x = -40 + i * 10;
                fill(by(0x55501f4c, 0x66080a24));
                shape(c, x - .8f, 172, x + 1, 172, x * 1.7f + 2.6f, 214, x * 1.7f - 1.4f, 214);
            }
            for (int i = 0; i < 26; i++) {
                float y = 178 + i * 13 % 24;
                fill(i % 2 == 0 ? 0x24ffffff : 0x20401848);
                c.drawOval(l + i * 83 % (r - l), y, l + i * 83 % (r - l) + 12, y + 2.6f, p);
            }
            leaves(c, r);
            // Bracket of the lamp, and a letter box nobody has answered.
            begin(-84, 62);
            q.cubicTo(-84, 54, -72, 52, -70, 60);
            trace(c, 2.2f, fore);
            line(c, -84, 56, -84, 74, 2.4f, fore);
            lantern(c, -70, 85, 1.16f, .6f);
        }
        private void arch(float r) {
            q.moveTo(-r, 174);
            q.lineTo(-r, 88);
            q.arcTo(-r, 88 - r, r, 88 + r, 180, 180, false);
            q.lineTo(r, 174);
            q.close();
        }
        /** Bougainvillea over the wall. */
        private void leaves(Canvas c, float r) {
            for (int i = 0; i < 74; i++) {
                float f = i / 74f, x = r - 6 - f * 74 + sin(i * 2.1f) * 7, y = 26 + i * 29 % 34 * (1 - f * .72f) + sin(i * 1.3f) * 6, s = 3.4f + i * 7 % 4 * .8f;
                fill(i % 4 == 0 ? leaf : i % 4 == 1 ? by(0xff4a8a7c, 0xff2c4668) : i % 4 == 2 ? lit(0xffd9447e, .24f) : lit(0xfff472a0, .24f));
                c.save();
                c.rotate(i * 47, x, y);
                c.drawOval(x - s, y - s * .62f, x + s, y + s * .62f, p);
                c.restore();
            }
        }
        private void iron(Canvas c) {
            int warm = by(0xffff9a68, 0xffc98a78);
            for (int i = 0; i < 9; i++) {
                float x = -40 + i * 10, top = 88 - (float) Math.sqrt(Math.max(0, 41 * 41 - x * x));
                if (i == 4) continue;
                line(c, x, top + 9, x, 172, 2.2f, fore);
                line(c, x + .8f, top + 10, x + .8f, 171, .5f, warm);
                fill(fore);
                shape(c, x - 2.8f, top + 10, x, top + 3, x + 2.8f, top + 10, x, top + 12.6f);
            }
            line(c, -2.4f, 52, -2.4f, 172, 3, fore);
            line(c, 2.4f, 52, 2.4f, 172, 3, fore);
            line(c, 3.4f, 53, 3.4f, 171, .6f, warm);
            for (float y : new float[]{84, 126, 164}) {
                line(c, -42, y, 42, y, 3, fore);
                line(c, -41, y - 1, 41, y - 1, .6f, warm);
            }
            // Scrolls like waves between the rails.
            for (int side = -1; side < 2; side += 2) for (int i = 0; i < 2; i++) {
                float x = 13.4f + i * 18;
                begin(side * (x - 7), 105);
                q.cubicTo(side * (x - 7), 91, side * (x + 8), 91, side * (x + 7), 103);
                q.cubicTo(side * (x + 6), 111, side * (x - 3), 109, side * (x - 1.4f), 102.6f);
                trace(c, 2, fore);
                begin(side * (x - 7), 105);
                q.cubicTo(side * (x - 7), 119, side * (x + 8), 120, side * (x + 7), 110);
                trace(c, 2, fore);
            }
        }
        private void lock(Canvas c) {
            begin(-5, 1);
            q.cubicTo(-5, -9, 5, -9, 5, 1);
            trace(c, 2.6f, by(0xffd9dbe8, 0xff9a9cc0));
            shader(new LinearGradient(-9, 0, 9, 16, new int[]{lit(0xffffdf8a, .55f), lit(0xfff2a63c, .5f), lit(0xffc9742e, .42f)}, null, CLAMP));
            c.drawRoundRect(-9, 0, 9, 16, 3.4f, 3.4f, p);
            fill(0x80fff6d0);
            c.drawRoundRect(-7, 1.6f, 7, 3, .7f, .7f, p);
            fill(fore);
            c.drawCircle(0, 7, 2.1f, p);
            shape(c, -.9f, 7, .9f, 7, 1.6f, 12, -1.6f, 12);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 116, 50, 14);
            // Two masts inside, out of reach.
            for (int i = 0; i < 2; i++) {
                float x = -20 + i * 42, y = 134 + i * 7 + .7f * sin(t * 1.2f + i), tall = 34 + i * 8;
                c.save();
                c.translate(x, y);
                c.rotate(1.8f * sin(t * .95f + i * 2));
                line(c, 0, -tall, 0, 0, 1.3f, fore);
                line(c, 0, -tall + 1, 11, -3, .5f, fore);
                line(c, 0, -tall + 1, -10, -3, .5f, fore);
                line(c, -9, -7, 0, -6, 1.8f, by(0xfffff0d2, 0xffb7a9cf));
                fill(i == 0 ? fore : by(0xffe85a42, 0xffa94f58));
                begin(-13, -4);
                q.lineTo(14, -5);
                q.lineTo(10, 2);
                q.lineTo(-10, 2);
                end(c);
                c.restore();
            }
            float rattle = 1.5f * shake(touch, 6);
            c.save();
            c.translate(rattle, 0);
            sheet(c, 2, -44, 44, 45, 175);
            c.restore();
            sheet(c, 1);
            c.save();
            c.translate(rattle, 122);
            c.rotate(1.6f * sin(t * 1.1f) + 26 * shake(touch, 2.5f));
            sheet(c, 3, -11, -9, 11, 18);
            c.restore();
            c.save();
            c.translate(-70, 76);
            shader(glow);
            p.setAlpha(Math.min(255, (int) (190 + 18 * sin(t * 2.3f) + 9 * sin(t * 5.1f) + 60 * swell(touch))));
            c.drawCircle(0, 0, 46, p);
            // A moth.
            float a = t * 1.9f;
            fill(by(0xfffff8e0, 0xfffff0cc));
            c.drawOval(17 * sin(a) - 1.8f, 11 * sin(a * 1.7f + 1) - 1.2f, 17 * sin(a) + 1.8f, 11 * sin(a * 1.7f + 1) + 1.2f, p);
            c.restore();
        }
    }

    /** The sand decides how long. A touch turns the glass over. */
    private static final class Hourglass extends Vista {
        private final Shader glass, sand;
        /** How much is still above at the moment from, and whether the last turn has been seen. */
        private float above = .74f, from, seen = 1, before = .74f;
        Hourglass(Ui u) {
            super(u, Hour.GOLD, Hour.DUSK);
            glass = new LinearGradient(-25, 0, 25, 0, new int[]{by(0x72ffffff, 0x50c4d0ff), by(0x1effffff, 0x14c4d0ff), by(0x0affffff, 0x0ac4d0ff), by(0x5cffffff, 0x44ffd9b0)}, new float[]{0, .3f, .7f, 1}, CLAMP);
            sand = new LinearGradient(-22, 0, 22, 0, new int[]{lit(0xffd9663c, .5f), lit(0xfff79a4c, .6f), lit(0xffffc978, .7f)}, null, CLAMP);
        }
        @Override float[] close() { return new float[]{0, 100, 140}; }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 1) { frame(c); return; }
            sky(c, 122, night ? 74 : 0, night ? 46 : 84, night ? 14 : 34);
            cloud(c, -104, 40, .72f);
            cloud(c, 96, 74, .66f);
            cloud(c, half + 4, 30, .6f);
            hills(c, 122, .95f, 1);
            sea(c, 122, 190, night ? 74 : 0);
            float l = -half - 14, r = half + 14;
            fill(lit(0xfff8d9b4, .06f));
            shape(c, l, 157, r, 157, r, 172, l, 172);
            fill(0x44fff8e4);
            c.drawRect(l, 157, r, 158.4f, p);
            stones(c, l, 177, r, 214, 13, lit(0xffd9a183, .04f));
            fill(lit(0xffffe9c8, .1f));
            c.drawRect(l, 170, r, 177, p);
            fill(0x40301848);
            c.drawRect(l, 177, r, 179.4f, p);
            // Light through the glass on the stone, and the shadow of the frame.
            fill(by(0x55803a58, 0x66080a24));
            shape(c, -38, 163, 38, 163, 58, 172, -58, 172);
            if (!night) {
                fill(0x8affc27a);
                shape(c, -22, 163.4f, 22, 163.4f, 34, 172, -34, 172);
            }
            shell(c, 108, 165, lit(0xffff9a78, .3f));
            shell(c, 120, 168, lit(0xffffd9b8, .3f));
        }
        private void shell(Canvas c, float x, float y, int tint) {
            fill(0x33502c50);
            c.drawOval(x - 8, y - .5f, x + 7, y + 2.6f, p);
            fill(tint);
            begin(x - 6.4f, y);
            q.cubicTo(x - 8, y - 8, x + 8, y - 8, x + 6.4f, y);
            q.quadTo(x, y + 2, x - 6.4f, y);
            end(c);
            for (int i = -2; i < 3; i++) line(c, x + i * .7f, y + .4f, x + i * 2.5f, y - 5, .5f, 0x44802c40);
        }
        private void frame(Canvas c) {
            int wood = lit(0xff7a3f3c, .24f), lip = lit(0xffc9704c, .3f), shine = lit(0xffffb07a, .4f);
            for (int side = -1; side < 2; side += 2) {
                float x = side * 31;
                line(c, x, -52, x, 52, 4.6f, wood);
                line(c, x + 1, -50, x + 1, 50, 1.1f, lip);
                for (float y : new float[]{-34, 0, 34}) {
                    fill(wood);
                    c.drawRoundRect(x - 4, y - 3.4f, x + 4, y + 3.4f, 3, 3, p);
                    fill(shine);
                    c.drawRoundRect(x + .4f, y - 2, x + 2.6f, y + 1.6f, 1, 1, p);
                }
            }
            for (int side = -1; side < 2; side += 2) {
                float y = side * 58;
                fill(wood);
                c.drawRoundRect(-40, y - 5.4f, 40, y + 5.4f, 3.4f, 3.4f, p);
                fill(lip);
                c.drawRoundRect(-40, y - 5.4f, 40, y - 1, 2.6f, 2.6f, p);
                fill(shine);
                c.drawRoundRect(-32, y - 4.6f, 38, y - 3.4f, .6f, .6f, p);
                fill(wood);
                c.drawRoundRect(-27, side * 50 - 3.4f, 27, side * 50 + 3.4f, 2.4f, 2.4f, p);
            }
        }
        /** Half of the glass at a distance from the neck, 0 to 1. */
        private static float wide(float f) {
            float open = sin(Math.min(1, f * 1.42f) * PI / 2);
            return 2 + 21.5f * open * open * (1 - .16f * Math.max(0, f - .72f) / .28f);
        }
        /** Everything between two distances from the neck, up with side -1 and down with 1. peak lifts the middle. */
        private void body(float a, float b, float side, float peak) {
            q.rewind();
            for (int i = 0; i <= 12; i++) {
                float f = a + (b - a) * i / 12;
                if (i == 0) q.moveTo(-wide(f), side * f * 47); else q.lineTo(-wide(f), side * f * 47);
            }
            if (peak != 0 && side < 0) q.quadTo(0, side * b * 47 + peak, wide(b), side * b * 47); else q.lineTo(wide(b), side * b * 47);
            for (int i = 11; i >= 0; i--) {
                float f = a + (b - a) * i / 12;
                q.lineTo(wide(f), side * f * 47);
            }
            if (peak != 0 && side > 0) q.quadTo(0, side * a * 47 - peak, -wide(a), side * a * 47);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 122, 34, night ? 74 : 0);
            float now = Math.max(.12f, above - (t - from) * .016f);
            if (touch < seen && touch < 1) { before = now; above = Math.min(.88f, 1.06f - now); from = t; now = above; }
            seen = touch;
            float turn = touch < 1 ? 180 * Motion.LIVELY.getInterpolation(Math.min(1, touch * 1.25f)) : 180;
            float left = turn < 90 ? before : now;
            c.save();
            c.translate(0, 100);
            c.rotate(turn < 90 ? turn : turn - 180);
            body(0, 1, -1, 0);
            shader(glass);
            end(c);
            body(0, 1, 1, 0);
            end(c);
            // Volume, not height: the level drops slowly while the glass is wide.
            float high = .34f + .58f * left, low = 1 - (.10f + .56f * (1 - left));
            shader(sand);
            body(0, high, -1, 5);
            end(c);
            body(low, 1, 1, 13);
            end(c);
            if (touch >= 1 || turn >= 150) {
                float end = low * 47 - 6;
                fill(lit(0xffffb868, .66f));
                c.drawRect(-.75f, 0, .75f, end, p);
                for (int i = 0; i < 5; i++) {
                    float f = (t * 1.5f + i * .2f) % 1f;
                    c.drawCircle(i % 2 == 0 ? -1.1f : 1.1f, f * end, .8f, p);
                }
            }
            for (int side = -1; side < 2; side += 2) {
                body(0, 1, side, 0);
                trace(c, 1.3f, by(0xb8ffffff, 0x8cc9d0ff));
                begin(-wide(.9f) + 4, side * 41);
                q.quadTo(-wide(.55f) + 3.4f, side * 24, -wide(.3f) + 3.4f, side * 15);
                trace(c, 2, by(0xb0ffffff, 0x66ffffff));
            }
            sheet(c, 1, -44, -66, 44, 66);
            c.restore();
        }
    }

    /** The waterline is at the gunwale, and there is still a photo to load. */
    private static final class Laden extends Vista {
        private Shader front;
        Laden(Ui u) { super(u, Hour.DAY, Hour.DUSK); }
        @Override float[] close() { return new float[]{0, 100, 140}; }
        @Override void size(float half, float scale) {
            super.size(half, scale);
            front = new LinearGradient(0, 142, 0, 206, new int[]{Ui.mix(water, haze, .22f) & 0xffffff | 0xa8000000, water & 0xffffff | 0xcc000000, deep}, new float[]{0, .4f, 1}, CLAMP);
        }
        @Override void draw(Canvas c, int sheet) {
            switch (sheet) {
                case 0:
                    sky(c, 92, -92, night ? 44 : 40, night ? 14 : 17);
                    cloud(c, 84, 36, 1);
                    cloud(c, -26, 26, .5f);
                    cloud(c, -half + 6, 66, .5f);
                    hills(c, 92, .9f, -1);
                    sea(c, 92, 206, -92);
                    break;
                case 1: hull(c); break;
                case 2: first(c); break;
                case 3: second(c); break;
                default: third(c);
            }
        }
        private void hull(Canvas c) {
            int white = lit(0xfffff6e4, .3f), blue = by(0xff2f7f9c, 0xff24446e), red = lit(0xffef5f43, .3f);
            shader(new LinearGradient(-80, 0, 80, 0, new int[]{Ui.mix(white, by(0xffb08cb0, 0xff20264f), .5f), white, white}, new float[]{0, .5f, 1}, CLAMP));
            begin(-78, -10);
            q.quadTo(0, 2, 84, -16);
            q.quadTo(80, 14, 58, 28);
            q.quadTo(0, 38, -56, 28);
            q.quadTo(-74, 14, -78, -10);
            end(c);
            fill(red);
            begin(-74.6f, 5);
            q.quadTo(0, 16, 80, 2);
            q.quadTo(74, 18, 58, 28);
            q.quadTo(0, 38, -56, 28);
            q.quadTo(-70, 18, -74.6f, 5);
            end(c);
            begin(-78, -10);
            q.quadTo(0, 2, 84, -16);
            q.lineTo(83, -9);
            q.quadTo(0, 9, -77, -3.6f);
            fill(blue);
            end(c);
            begin(-78, -10);
            q.quadTo(0, 2, 84, -16);
            trace(c, 2.6f, lit(0xffb9704c, .2f));
            line(c, 84, -16, 87, -24, 3, lit(0xffb9704c, .2f));
            fill(fore);
            c.drawCircle(68, -8, 1.6f, p);
        }
        private void crate(Canvas c, float l, float t, float r, float b) {
            int plank = lit(0xffe2a468, .2f), dark = lit(0xffa9663f, .12f);
            fill(plank);
            c.drawRect(l, t, r, b, p);
            for (float y = t + 6; y < b - 2; y += 6.4f) { fill(dark); c.drawRect(l, y, r, y + .9f, p); }
            fill(0x22fff4d8);
            c.drawRect((l + r) / 2, t, r, b, p);
            line(c, l + 4, b - 3, r - 4, t + 3, 3.4f, dark);
            line(c, l + 4, b - 3.6f, r - 4, t + 2.4f, 2.2f, lit(0xfff0bb80, .2f));
            fill(0);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3);
            p.setColor(lit(0xffc98450, .16f));
            c.drawRect(l + 1.5f, t + 1.5f, r - 1.5f, b - 1.5f, p);
            p.setStyle(Paint.Style.FILL);
        }
        private void trunk(Canvas c, float l, float t, float r, float b, int body, int strap) {
            fill(body);
            c.drawRoundRect(l, t, r, b, 4, 4, p);
            fill(0x24ffffff);
            c.drawRoundRect(l + 2, t + 1.4f, r - 2, t + 4, 1.4f, 1.4f, p);
            fill(0x2a140c30);
            c.drawRect(l, t + (b - t) * .38f, r, t + (b - t) * .38f + 1.2f, p);
            fill(strap);
            float k = (r - l) * .22f;
            c.drawRect(l + k, t, l + k + 4, b, p);
            c.drawRect(r - k - 4, t, r - k, b, p);
            fill(lit(0xffffd98a, .4f));
            c.drawRoundRect((l + r) / 2 - 3, t + (b - t) * .32f, (l + r) / 2 + 3, t + (b - t) * .56f, 1, 1, p);
        }
        private void put(Canvas c, float x, float y, float turn, float w, float h, int which) {
            c.save();
            c.translate(x, y);
            c.rotate(turn);
            photo(c, w, h, which);
            c.restore();
        }
        private void first(Canvas c) {
            put(c, 40, -20, 9, 34, 42, 3);
            crate(c, -54, -36, -12, 2);
            trunk(c, -13, -28, 35, 3, lit(0xff3d4f8f, .2f), lit(0xffffb27c, .3f));
            crate(c, 35, -22, 62, 0);
        }
        private void second(Canvas c) {
            put(c, 26, -17, 12, 40, 34, 0);
            put(c, -42, -18, -11, 30, 38, 2);
            trunk(c, -34, -24, 10, 0, lit(0xffe8694c, .24f), lit(0xffffe0b0, .3f));
        }
        private void third(Canvas c) {
            // A reel of film, and one more photo.
            fill(fore);
            c.drawCircle(-15, -14.6f, 14.6f, p);
            fill(by(0xff5a6db0, 0xff3b4a80));
            c.drawCircle(-15, -14.6f, 12.4f, p);
            fill(fore);
            for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * .4 - .5;
                c.drawCircle(-15 + 7.4f * (float) Math.cos(a), -14.6f + 7.4f * (float) Math.sin(a), 3, p);
            }
            c.drawCircle(-15, -14.6f, 1.7f, p);
            put(c, 14, -15.6f, 7, 34, 28, 1);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 92, 46, -92);
            float g = swell(touch), k = shake(touch, 2.4f), roll = 1.2f * sin(t * .95f) + 2.6f * k, y = 146 + .9f * sin(t * 1.2f) + 2.4f * g;
            c.save();
            c.translate(0, y);
            c.rotate(roll);
            c.save();
            c.translate(0, -5);
            sheet(c, 2, -62, -50, 70, 6);
            c.translate(-2, -35);
            c.rotate(1.1f * sin(t * .95f + .5f) + 3.2f * k);
            sheet(c, 3, -66, -46, 58, 6);
            c.translate(0, -24);
            c.rotate(1.3f * sin(t * .95f + 1) + 5 * k);
            c.save();
            c.translate(0, -7 * g);
            sheet(c, 4, -34, -40, 40, 6);
            gull(c, -15, -29.4f - 8 * g, .8f, sin(t * .6f) > -.3f ? 1 : -1, g * (.6f + .4f * sin(touch * 42)));
            c.restore();
            c.restore();
            sheet(c, 1, -82, -28, 92, 40);
            c.restore();
            // Water a hand below the edge.
            begin(-half - 14, 216);
            for (float x = -half - 14; ; x += 12) {
                q.lineTo(x, crest(x, t, g));
                if (x > half + 14) break;
            }
            q.lineTo(half + 26, 216);
            shader(front);
            end(c);
            for (int i = 0; i < 10; i++) {
                float f = sin(t * 1.2f + i * 1.7f), x = i < 5 ? -84 + i * 36 + 3 * f : -half + i * 83 % (half * 2), wy = i < 5 ? crest(x + 14, t, g) + .4f : 168 + i * 13 % 30;
                fill(i < 5 ? by(0xffffffff, 0xffd9cdf0) : by(0xffc9eef6, 0xff6f86c4));
                p.setAlpha((int) ((i < 5 ? 205 : 100) + 40 * f));
                wave(c, x, wy, 26 + 5 * f + i % 3 * 5, 1.8f);
            }
            // Drops from the side.
            for (int i = 0; i < 4; i++) {
                float f = (t * .7f + i * .27f) % 1f;
                fill(by(0xffffffff, 0xffd9cdf0));
                p.setAlpha((int) (200 * (1 - f) * (.35f + .65f * g)));
                c.drawCircle((i % 2 == 0 ? -80 : 88) + (i - 1.5f) * 2 * f * 3, 143 - 16 * f + 24 * f * f, 1.3f, p);
            }
        }
        private float crest(float x, float t, float g) { return 146.5f + 1.7f * sin(x * .037f + t * 1.1f) + 1.1f * sin(x * .083f - t * .9f) + 1.4f * g * sin(x * .06f + t * 5); }
    }

    /** The music belongs to someone: there is a seal on the neck. A touch plays it here, and it stays here. */
    private static final class Mandolin extends Vista {
        private final Shader top;
        Mandolin(Ui u) {
            super(u, Hour.GOLD, Hour.DUSK);
            top = new RadialGradient(10, -14, 62, new int[]{lit(0xffffd796, .4f), lit(0xfff2a25a, .34f), lit(0xffc9643c, .28f)}, new float[]{0, .5f, 1}, CLAMP);
        }
        @Override float[] close() { return new float[]{2, 100, 148}; }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 1) { body(c); return; }
            float r = half + 14, l = -r;
            sky(c, 112, 96, night ? 46 : 78, night ? 14 : 19);
            cloud(c, -76, 32, .8f);
            cloud(c, 60, 40, .5f);
            hills(c, 112, .85f, 1);
            sea(c, 112, 180, 96);
            fill(lit(0xfff8d9b4, .06f));
            c.drawRect(l, 158, r, 172, p);
            fill(0x44fff8e4);
            c.drawRect(l, 158, r, 159.4f, p);
            fill(lit(0xffffe9c8, .1f));
            c.drawRect(l, 171, r, 177.4f, p);
            stones(c, l, 177.4f, r, 214, 13, lit(0xffd9a183, .04f));
            fill(0x40301848);
            c.drawRect(l, 177.4f, r, 179.6f, p);
            // A branch of lemons comes down from the pergola.
            begin(l, 16);
            q.cubicTo(l + 30, 26, l + 46, 24, l + 66, 48);
            trace(c, 2.6f, by(0xff6b4a4e, 0xff2a2648));
            for (int i = 0; i < 13; i++) {
                float f = i / 12f, x = l + 8 + 60 * f, y = 18 + 30 * f * f + 3 * sin(i * 2.4f);
                c.save();
                c.translate(x, y);
                c.rotate(i % 2 == 0 ? 58 + i * 5 : -34 + i * 6);
                fill(i % 3 == 0 ? by(0xff4a8a7c, 0xff2c4668) : leaf);
                begin(0, 0);
                q.quadTo(9, -6.4f, 19, 0);
                q.quadTo(9, 5, 0, 0);
                end(c);
                c.restore();
            }
            lemon(c, l + 40, 46, 12, 70);
            lemon(c, l + 66, 63, 11, 96);
            lemon(c, l + 20, 38, 9.6f, 84);
            fill(0x44502c50);
            c.drawOval(72, 163, 100, 167.4f, p);
            lemon(c, 86, 157.6f, 10.6f, 14);
            // Shadow of the instrument on the stone.
            fill(by(0x55803a58, 0x66080a24));
            c.drawOval(-54, 160.6f, 26, 168, p);
        }
        private void lemon(Canvas c, float x, float y, float s, float turn) {
            c.save();
            c.translate(x, y);
            c.rotate(turn);
            c.scale(s / 10, s / 10);
            fill(lit(0xffffd24f, .4f));
            begin(-13, 0);
            q.cubicTo(-9, -9.6f, 7, -10, 11.6f, -2);
            q.quadTo(14.4f, 0, 11.6f, 2);
            q.cubicTo(7, 10, -9, 9.6f, -13, 0);
            end(c);
            fill(0x50fff6c0);
            c.drawOval(-6, -6.4f, 5, -1.4f, p);
            fill(lit(0x55d98a2c, .4f));
            begin(-13, 0);
            q.cubicTo(-9, 9.6f, 7, 10, 11.6f, 2);
            q.cubicTo(5, 6, -6, 6, -13, 0);
            p.setAlpha(110);
            end(c);
            c.restore();
        }
        private void body(Canvas c) {
            int back = lit(0xff7a3440, .2f), neck = lit(0xff5c2f3c, .16f), ivory = lit(0xfffff0d2, .4f);
            // Neck and head.
            fill(neck);
            shape(c, -4.6f, -36, -3.6f, -100, 3.6f, -100, 4.6f, -36);
            begin(-4.6f, -98);
            q.lineTo(-8, -122);
            q.quadTo(0, -129, 8, -122);
            q.lineTo(4.6f, -98);
            end(c);
            for (int side = -1; side < 2; side += 2) for (int i = 0; i < 4; i++) {
                float y = -119 + i * 5.4f;
                line(c, side * 6, y, side * 11, y, 1.2f, lit(0xffd9b27a, .3f));
                fill(ivory);
                c.drawOval(side * 12.6f - 2.4f, y - 1.9f, side * 12.6f + 2.4f, y + 1.9f, p);
            }
            for (int i = 0; i < 9; i++) line(c, -4.2f, -94 + i * 6.8f - i * i * .16f, 4.2f, -94 + i * 6.8f - i * i * .16f, .8f, lit(0xffe9c48a, .3f));
            fill(ivory);
            c.drawRect(-4.6f, -99.4f, 4.6f, -97.4f, p);
            // Bowl behind, then the front.
            for (int k = 0; k < 2; k++) {
                float o = k == 0 ? 0 : 3;
                if (k == 0) fill(back); else shader(top);
                begin(-4.6f + o * .3f, -44 + o);
                q.cubicTo(-9, -32, -37 + o, -20, -37 + o, 6);
                q.cubicTo(-37 + o, 27 - o * .4f, -20, 39 - o, 0, 39 - o);
                q.cubicTo(20, 39 - o, 37 - o, 27 - o * .4f, 37 - o, 6);
                q.cubicTo(37 - o, -20, 9, -32, 4.6f - o * .3f, -44 + o);
                end(c);
            }
            trace(c, 1, lit(0xffffe6b4, .4f));
            fill(lit(0xff5c2f3c, .16f));
            begin(4, 1);
            q.quadTo(24, -2, 29, 14);
            q.quadTo(20, 25, 4, 22);
            end(c);
            // Rosette.
            fill(ivory);
            c.drawCircle(0, -9, 11.4f, p);
            fill(lit(0xffc9543c, .3f));
            c.drawCircle(0, -9, 10.2f, p);
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                fill(ivory);
                c.drawCircle(9.4f * (float) Math.cos(a), -9 + 9.4f * (float) Math.sin(a), .8f, p);
            }
            fill(by(0xff3a1c34, 0xff10122c));
            c.drawCircle(0, -9, 8.2f, p);
            fill(neck);
            shape(c, -4.4f, -44, 4.4f, -44, 4.2f, -20, -4.2f, -20);
            c.drawRoundRect(-12, 19, 12, 22.4f, 1.4f, 1.4f, p);
            fill(lit(0xffffd98a, .4f));
            c.drawRoundRect(-5, 32, 5, 38, 1.4f, 1.4f, p);
            fill(0x46fff8e0);
            begin(-30, 4);
            q.cubicTo(-30, -12, -16, -22, -10, -30);
            q.cubicTo(-14, -18, -24, -8, -25, 6);
            end(c);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 112, 40, 96);
            float ring = touch < 1 ? (1 - touch) * 1.7f : 0;
            c.save();
            c.translate(-14, 126);
            c.rotate(24 + .8f * shake(touch, 3));
            c.scale(.94f, .94f);
            sheet(c, 1, -42, -132, 42, 42);
            for (int i = 0; i < 4; i++) {
                float x = (i - 1.5f) * 1.9f;
                begin(x * .9f, -98);
                q.quadTo(x + 2 * ring * sin(touch * 190 + i * 1.6f), -38, x * 1.1f, 34);
                trace(c, .75f, by(0xfffff4d6, 0xffd9d0ea));
            }
            // The seal.
            float sway = 3 * sin(t * 1.1f) + 16 * shake(touch, 2);
            c.translate(0, -66);
            line(c, -6, 0, 6, 0, 4.4f, lit(0xffef5f43, .5f));
            c.rotate(-24 + sway);
            fill(lit(0xffef5f43, .5f));
            begin(-1, 0);
            q.lineTo(6, 0);
            q.lineTo(9, 27);
            q.lineTo(5, 23.6f);
            q.lineTo(1.6f, 27.6f);
            end(c);
            fill(lit(0xffc93f34, .44f));
            begin(1, 0);
            q.lineTo(-5, 1);
            q.lineTo(-7.6f, 24);
            q.lineTo(-3.8f, 21.4f);
            q.lineTo(-.6f, 25);
            end(c);
            fill(lit(0xff9c2a34, .4f));
            for (int i = 0; i < 9; i++) c.drawCircle(.6f + 7 * sin(i * .698f), 1 + 7 * sin(i * .698f + PI / 2), 2.4f, p);
            c.drawCircle(.6f, 1, 7.6f, p);
            fill(lit(0xffd9544a, .5f));
            c.drawCircle(.6f, 1, 5.6f, p);
            fill(lit(0xffffc9b0, .5f));
            c.drawCircle(.6f, 1, 2.6f, p);
            fill(lit(0xffd9544a, .5f));
            c.drawCircle(.6f, 1, 1.4f, p);
            c.restore();
            if (touch < 1) for (int i = 0; i < 4; i++) {
                float f = Math.max(0, Math.min(1, touch * 1.45f - i * .13f));
                note(c, 18 + i * 17 + 9 * f + 3 * sin(f * 8 + i), 104 - 58 * f - i * 7, .9f + .14f * i, sin(PI * f), i % 2 == 0);
            }
        }
        private void note(Canvas c, float x, float y, float s, float alpha, boolean pair) {
            int ink = by(0xff2a2f6c, 0xffffd9a0) & 0xffffff | (int) (255 * Math.max(0, alpha)) << 24;
            c.save();
            c.translate(x, y);
            c.scale(s, s);
            c.rotate(-8);
            fill(ink);
            c.drawOval(-4.4f, -2.8f, 3, 2.8f, p);
            line(c, 2.4f, 0, 2.4f, -15, 1.3f, ink);
            if (pair) {
                line(c, 2.4f, -15, 12, -17, 2.4f, ink);
                line(c, 12, -2, 12, -17, 1.3f, ink);
                c.drawOval(5.2f, -4.8f, 12.6f, .8f, p);
            } else line(c, 2.4f, -15, 7.4f, -10, 1.6f, ink);
            c.restore();
        }
    }

    /** At anchor behind the mole. What is saved is home. */
    private static final class Harbor extends Vista {
        private final RivaSail sail;
        private final Shader lamp;
        Harbor(Ui u) {
            super(u, Hour.GOLD, Hour.NIGHT);
            sail = new RivaSail(u);
            lamp = new RadialGradient(0, 0, 26, new int[]{by(0xb0fff0b8, 0xe0ffd98a), 0x00ffb050}, null, CLAMP);
        }
        @Override float[] close() { return new float[]{6, 112, 124}; }
        @Override void release() { super.release(); if (sail != null) sail.release(); }
        @Override void draw(Canvas c, int sheet) {
            sky(c, 104, 74, night ? 44 : 80, night ? 15 : 20);
            cloud(c, -4, 34, .7f);
            cloud(c, half - 14, 44, .6f);
            hills(c, 104, 1.1f, 1);
            sea(c, 104, 206, 74);
            float l = -half - 14, r = half + 14;
            // The hill of the village, in steps down to the water.
            fill(leaf);
            begin(l, 128);
            q.lineTo(l, 44);
            q.cubicTo(-150, 40, -128, 58, -112, 72);
            q.cubicTo(-96, 84, -84, 96, -58, 116);
            q.lineTo(-56, 128);
            end(c);
            fill(by(0xff4a8a7c, 0xff22385c));
            begin(l, 74);
            q.cubicTo(-150, 66, -128, 78, -108, 92);
            q.lineTo(-88, 112);
            q.lineTo(l, 116);
            end(c);
            for (int i = 0; i < 6; i++) cypress(c, l + 12 + i * 11, 56 + i * 5.2f, 15 + i * 7 % 9);
            for (int row = 0; row < 3; row++) for (int i = 0; i < 6 - row; i++) {
                float x = l + 4 + i * 16.4f + row * 7, y = 82 + row * 17 + i * 3.4f;
                house(c, x, y, 13 + (i + row) % 3 * 2, 18 + (i * 5 + row * 3) % 8, (i * 3 + row) % 4);
            }
            fill(lit(0xffe9b795, .1f));
            shape(c, l, 121, -52, 121, -46, 129, l, 129);
            stones(c, l, 128, -46, 139, 5.6f, lit(0xffc98d84, .06f));
            for (int i = 0; i < 12; i++) {
                fill(i % 2 == 0 ? fore : lit(0xffe9b795, .1f));
                p.setAlpha(110 - i * 7);
                wave(c, l + 6 + i * 37 % 86, 142 + i * 2.2f, 22 + i * 5 % 14, 1.4f);
            }
            // The mole with its light.
            fill(lit(0xfff6d3ab, .1f));
            shape(c, 60, 112, r, 112, r, 119, 52, 119);
            stones(c, 52, 118.6f, r, 130, 5.8f, lit(0xffd9a183, .06f));
            fill(rock);
            begin(44, 131);
            for (float x = 44; x < r; x += 13) q.quadTo(x + 6, 122 + x * 7 % 5, x + 13, 131);
            end(c);
            for (int i = 0; i < 12; i++) {
                fill(i % 2 == 0 ? fore : lit(0xffd9a183, .06f));
                p.setAlpha(110 - i * 7);
                wave(c, 50 + i * 41 % 96, 133 + i * 1.9f, 20 + i * 5 % 14, 1.3f);
            }
            fill(0x33201848);
            c.drawOval(66, 114, 90, 118, p);
            fill(lit(0xfffff3dc, .4f));
            shape(c, 72, 78, 82, 78, 85, 116, 69, 116);
            fill(lit(0xffef5f43, .4f));
            shape(c, 71.4f, 86, 82.6f, 86, 83.6f, 98, 70.4f, 98);
            fill(0x33402460);
            shape(c, 72, 78, 75.4f, 78, 74, 116, 69, 116);
            fill(fore);
            c.drawRect(69, 75.4f, 85, 78.4f, p);
            fill(0xffffe6a0);
            c.drawRoundRect(72.6f, 66, 81.4f, 75.6f, 1, 1, p);
            fill(fore);
            c.drawRect(76.5f, 66, 77.5f, 75.6f, p);
            begin(70.6f, 66.4f);
            q.quadTo(77, 56, 83.4f, 66.4f);
            fill(by(0xffe94c3e, 0xffcc5954));
            end(c);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 104, 60, 74);
            c.save();
            c.translate(77, 71);
            shader(lamp);
            p.setAlpha((int) (200 + 40 * sin(t * 1.4f)));
            c.drawCircle(0, 0, 26, p);
            c.restore();
            float g = swell(touch), bob = .8f * sin(t * 1.3f) + 2 * shake(touch, 2), x = 0, y = 164;
            // Under the hull, broken by the water.
            fill(0x55201a50);
            c.drawOval(x - 58, y - 4, x + 56, y + 7, p);
            for (int i = 0; i < 12; i++) {
                float f = sin(t * 1.5f + i * 2), len = (100 - i * 6) * (1 + .06f * f);
                fill(i < 2 ? fore : i < 4 ? 0xffff8a5c : by(0xffffe9b8, 0xffcfc0e0));
                p.setAlpha((int) (150 * (1 - i / 12f)));
                wave(c, x - len / 2 + 5 * f, y + 2 + i * 2.7f, len, 2.2f);
            }
            // The chain, and the ring where it touches the water.
            line(c, x + 54, y - 11 + bob, x + 74, y + 8, .9f, fore);
            float ring = t * .3f % 1f;
            fill(by(0xfffff6dc, 0xffd6c9f0));
            p.setAlpha((int) (150 * (1 - ring)));
            wave(c, x + 74 - 5 - 9 * ring, y + 8, 10 + 18 * ring, 1.4f);
            sail.draw(c, x, y + bob, 1.04f, 1.1f * sin(t * 1.1f) + 3 * g + 2 * shake(touch, 2), .5f * sin(t * 2.2f) + .6f * g);
        }
    }

    /** Pointed at the sea, and only the gull in front of it. */
    private static final class Spyglass extends Vista {
        private final Shader brass, brassTop;
        Spyglass(Ui u) {
            super(u, Hour.DAY, Hour.NIGHT);
            brass = new LinearGradient(0, -12, 0, 12, new int[]{lit(0xffffedb0, .5f), lit(0xfff2b24c, .42f), lit(0xffb9662c, .3f), lit(0xffe0964a, .34f)}, new float[]{0, .34f, .8f, 1}, CLAMP);
            brassTop = new LinearGradient(0, -14, 0, 14, new int[]{by(0xff3d5490, 0xff2c3a70), fore, by(0xff101f47, 0xff0a1230)}, null, CLAMP);
        }
        @Override float[] close() { return new float[]{0, 102, 138}; }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 1) { tube(c); return; }
            if (sheet == 2) { legs(c); return; }
            float l = -half - 14, r = half + 14;
            sky(c, 108, night ? 92 : -96, night ? 44 : 36, night ? 14 : 17);
            cloud(c, 40, 44, .95f);
            cloud(c, -34, 72, .5f);
            cloud(c, half - 4, 78, .55f);
            hills(c, 108, .85f, -1);
            sea(c, 108, 160, night ? 92 : -96);
            // Balustrade of the terrace.
            int stone = lit(0xfffff0d8, .12f), shade = lit(0xffd9b4b0, .06f);
            fill(lit(0xffe9b795, .05f));
            c.drawRect(l, 182, r, 214, p);
            for (float x = l + 4; x < r; x += 17) {
                fill(stone);
                begin(x + 4, 142);
                q.cubicTo(x + 5, 150, x - 1, 154, x - 1, 162);
                q.cubicTo(x - 1, 170, x + 4, 171, x + 3, 176);
                q.lineTo(x + 11, 176);
                q.cubicTo(x + 10, 171, x + 15, 170, x + 15, 162);
                q.cubicTo(x + 15, 154, x + 9, 150, x + 10, 142);
                end(c);
                fill(shade);
                begin(x + 4, 142);
                q.cubicTo(x + 5, 150, x - 1, 154, x - 1, 162);
                q.cubicTo(x - 1, 170, x + 4, 171, x + 3, 176);
                q.lineTo(x + 6, 176);
                q.cubicTo(x + 6, 170, x + 3, 168, x + 3.4f, 161);
                q.cubicTo(x + 4, 154, x + 8, 150, x + 6.6f, 142);
                end(c);
            }
            fill(stone);
            c.drawRoundRect(l, 132, r, 142, 2.4f, 2.4f, p);
            c.drawRect(l, 175, r, 183, p);
            fill(shade);
            c.drawRect(l, 139.4f, r, 143, p);
            c.drawRect(l, 180.6f, r, 183.6f, p);
            fill(0x99ffffff);
            c.drawRect(l, 132.4f, r, 133.7f, p);
            fill(by(0x40803a58, 0x55080a24));
            c.drawOval(-50, 190, 52, 203, p);
            pine(c, l);
        }
        /** The umbrella pine leans in from the side. */
        private void pine(Canvas c, float l) {
            begin(l, 70);
            q.cubicTo(l + 24, 58, l + 34, 40, l + 60, 30);
            trace(c, 3.4f, by(0xff5c4454, 0xff141c40));
            begin(l + 20, 56);
            q.quadTo(l + 40, 54, l + 52, 48);
            trace(c, 2.2f, by(0xff5c4454, 0xff141c40));
            float[][] tufts = {{8, 18, 48, 20}, {44, 20, 50, 17}, {74, 34, 34, 12}, {22, 34, 42, 14}, {58, 47, 32, 10}};
            for (int k = 0; k < 3; k++) for (float[] f : tufts) {
                fill(k == 0 ? by(0xff1f5160, 0xff101a38) : k == 1 ? leaf : by(0xff5e9984, 0xff31486e));
                float w = f[2] * (1 - k * .16f), h = f[3] * (1 - k * .3f), x = l + f[0] + k * 2.4f, y = f[1] - k * 3.2f;
                begin(x - w / 2, y + h * .3f);
                q.cubicTo(x - w * .46f, y - h * .5f, x - w * .2f, y - h * .62f, x - w * .04f, y - h * .42f);
                q.cubicTo(x + w * .1f, y - h * .78f, x + w * .44f, y - h * .5f, x + w / 2, y + h * .3f);
                q.quadTo(x + w * .2f, y + h * (k == 2 ? -.1f : .5f), x - w / 2, y + h * .3f);
                end(c);
            }
        }
        private void legs(Canvas c) {
            int wood = lit(0xff8a4a3c, .2f), edge = lit(0xffd98a5c, .3f);
            line(c, 0, 0, 3, 72, 3.6f, Ui.mix(wood, fore, .4f));
            for (int side = -1; side < 2; side += 2) {
                line(c, side * 2, 0, side * 33, 80, 4.6f, wood);
                line(c, side * 2 + 1, 1, side * 33 + 1, 79, 1.1f, edge);
                line(c, side * 33, 78, side * 34.4f, 83, 5, fore);
                line(c, side * 17, 39, side * 19, 44, 6, fore);
            }
            line(c, -17, 42, 17, 42, 1.4f, fore);
            fill(fore);
            c.drawRoundRect(-8, -8, 8, 5, 3, 3, p);
            fill(lit(0xffffd98a, .4f));
            c.drawCircle(0, -1.4f, 2.6f, p);
        }
        private void tube(Canvas c) {
            shader(brass);
            c.drawRoundRect(-66, -6, -22, 6, 1.6f, 1.6f, p);
            c.drawRoundRect(-30, -8.4f, 18, 8.4f, 1.6f, 1.6f, p);
            shader(brassTop);
            shape(c, 10, -10.6f, 62, -13, 62, 13, 10, 10.6f);
            shader(brass);
            for (float[] r : new float[][]{{-70, 7.4f, 6}, {-27, 9.6f, 5}, {9, 12, 5}, {58, 14.6f, 7}}) c.drawRoundRect(r[0], -r[1], r[0] + r[2], r[1], 1.8f, 1.8f, p);
            fill(fore);
            c.drawRoundRect(-75, -5.4f, -69, 5.4f, 2, 2, p);
            fill(by(0x99fff6d8, 0x66ffe9c0));
            c.drawRoundRect(-58, -4, -32, -2.7f, .6f, .6f, p);
            c.drawRoundRect(-18, -6, 6, -4.6f, .6f, .6f, p);
            fill(0x30ffffff);
            c.drawRoundRect(18, -9, 55, -7, 1, 1, p);
            // The lens, seen from its edge.
            fill(by(0xffbfe6f6, 0xff6f86c4));
            c.drawOval(62, -13, 68.6f, 13, p);
            fill(0xccffffff);
            c.drawOval(64, -9, 66.6f, -1, p);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 108, 24, night ? 92 : -96);
            bird(c, 104 + 6 * sin(t * .3f), 60 + 2 * sin(t * .6f), .8f, sin(t * 3));
            c.save();
            c.translate(-2, 116);
            sheet(c, 2, -42, -12, 42, 90);
            float turn = -13 + 3.4f * sin(t * .5f) + (touch < 1 ? -9 * sin(touch * 2 * PI) * (1 - touch * .5f) : 0);
            c.translate(0, -8);
            c.rotate(turn);
            sheet(c, 1, -78, -17, 72, 17);
            // A glint runs along the glass.
            float f = sin(t * .9f + .8f), g = Math.max(0, f) + swell(touch);
            c.translate(65.6f, -5);
            c.rotate(-turn);
            fill(0xffffffff);
            float s = 7 * Math.min(1.3f, g * g);
            if (s > .3f) {
                begin(0, -s);
                q.quadTo(s * .1f, -s * .1f, s, 0);
                q.quadTo(s * .1f, s * .1f, 0, s);
                q.quadTo(-s * .1f, s * .1f, -s, 0);
                q.quadTo(-s * .1f, -s * .1f, 0, -s);
                end(c);
            }
            c.restore();
            float g2 = swell(touch);
            gull(c, 98, 132 - 7 * g2, 1.15f, touch < 1 && touch > .35f ? 1 : -1, g2 * (.6f + .4f * sin(touch * 40)));
        }
    }
}
