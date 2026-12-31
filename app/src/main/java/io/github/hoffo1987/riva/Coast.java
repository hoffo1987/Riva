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
        /** Center of the sun, half under the horizon. */
        private float low = 86;
        Pier(Ui u) {
            super(u, Hour.GOLD, Hour.DUSK);
            far = new RivaSail(u);
        }
        @Override float[] close() { return new float[]{2, 118, 106}; }
        @Override void size(float half, float scale) {
            super.size(half, scale);
            low = tiny ? 34 : 88;
        }
        @Override void release() { super.release(); if (far != null) far.release(); }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 2) { tail(c); return; }
            if (sheet == 3) { ring(c); return; }
            if (sheet == 0) {
                sky(c, 104, low, night ? tiny ? 82 : 56 : 93, night ? tiny ? 11 : 15 : 27);
                cloud(c, -40, 42, .86f);
                cloud(c, half - 22, 34, .62f);
                hills(c, 104, 1.1f, 1);
                if (!tiny) {
                    float x = -half + 6;
                    for (int i = 0; i < 6; i++) house(c, x + i * 11, 104.4f, 10 + i * 5 % 4, 18 - i * 1.6f + i * 7 % 5, i * 3 % 4);
                    cypress(c, x + 69, 104.4f, 15);
                    cypress(c, x + 75, 104.4f, 10);
                }
                sea(c, 104, 196, low);
                return;
            }
            int face = lit(0xffdb9f7e, .06f), top = lit(0xfff8d8b0, .10f), end = lit(0xffffbd84, .16f);
            float l = -half - 16;
            // What the quay leaves on the water.
            shader(new LinearGradient(0, 172, 0, 198, fore & 0xffffff | 0xa8000000, fore & 0xffffff, CLAMP));
            shape(c, l, 172, 74, 172, 86, 162, 70, 198, l, 198);
            for (int i = 0; i < 18; i++) {
                float f = i / 18f, len = 16 + i * 37 % 40;
                fill(i % 3 == 0 ? end : face);
                p.setAlpha((int) (by(120, 80) * (1 - f)));
                wave(c, Math.min(66 - f * 14 - len, l + i * 71 % (int) (half + 60)), 175 + f * 20, len, .9f + 1.3f * f);
            }
            stones(c, l, 139.4f, 74, 173, 11.2f, face);
            fill(end);
            shape(c, 74, 139, 86, 128, 86, 161, 74, 173);
            fill(dim(end, .3f));
            shape(c, 74, 150.2f, 86, 139, 86, 139.7f, 74, 150.9f);
            shape(c, 74, 161.4f, 86, 150, 86, 150.7f, 74, 162.1f);
            // Weed where the tide has been.
            fill(by(0xff3d6b62, 0xff14283f));
            begin(l, 173.4f);
            q.lineTo(l, 166);
            for (float x = l; x < 74; x += 17) q.quadTo(x + 8, 162.4f + Math.floorMod(Math.round(x * 5), 5), Math.min(74, x + 17), 166.4f);
            q.lineTo(86, 155);
            q.lineTo(86, 161.4f);
            q.lineTo(74, 173.4f);
            end(c);
            fill(by(0xccfff3da, 0x88d6c9f0));
            wave(c, l + 20, 173.6f, 70, 1.3f);
            wave(c, -64, 174, 46, 1);
            wave(c, 14, 173.6f, 62, 1.4f);
            // The slabs on top stand out over the wall.
            fill(0x50301848);
            c.drawRect(l, 139.4f, 74, 142, p);
            fill(top);
            shape(c, l, 123.6f, 86, 123.6f, 74, 134.6f, l, 134.6f);
            fill(Ui.mix(top, face, .5f));
            c.drawRect(l, 134.4f, 74, 139.6f, p);
            fill(Ui.mix(end, 0xffffffff, night ? .04f : .16f));
            shape(c, 74, 134.6f, 86, 123.6f, 86, 128.4f, 74, 139.6f);
            fill(by(0xb0fff6dc, 0x70c8c6f4));
            c.drawRect(l, 134.1f, 74, 134.9f, p);
            for (int i = 0; i < 9; i++) {
                float x = 52 - i * 33 - i * i % 5;
                fill(dim(top, .28f));
                shape(c, x + 9.6f, 123.6f, x + 10.2f, 123.6f, x, 134.4f, x - .8f, 134.4f);
                c.drawRect(x - .8f, 134.6f, x, 139.6f, p);
            }
            // Long shadows, away from the sun.
            fill(by(0x58542a62, 0x660a0c30));
            begin(12, 131);
            q.lineTo(-9, 134.4f);
            q.lineTo(-74, 134.4f);
            q.quadTo(-84, 131, -70, 129.4f);
            end(c);
            if (!tiny) shape(c, -92, 128.6f, -90, 130.6f, -128, 134.4f, -134, 134.4f);
            lamp(c);
            c.save();
            c.translate(-6, 132);
            bollard(c);
            c.restore();
            fill(by(0x48401c50, 0x500a0c30));
            begin(24, 135);
            q.quadTo(20, 146, 21, 160);
            q.lineTo(24, 160);
            q.quadTo(23, 146, 28, 135);
            end(c);
            // The plate the ring hangs from.
            fill(fore);
            c.drawRoundRect(47, 142.6f, 57, 151.4f, 1.6f, 1.6f, p);
            fill(by(0xff41568f, 0xff33427c));
            c.drawCircle(49.1f, 144.7f, .8f, p);
            c.drawCircle(54.9f, 144.7f, .8f, p);
            cord(c, 3, 126.4f, 16, 130.6f, 25, 123.6f, 27.4f, 131, 3.4f, lit(0xffffe2ac, .46f));
        }
        private void lamp(Canvas c) {
            int warm = by(0xffffa468, 0xffd98a62);
            float x = tiny ? -58 : -94;
            if (night) {
                shader(new RadialGradient(x + 20, 78, 62, new int[]{0x66ffc872, 0x22ffb05c, 0x00ffb050}, new float[]{0, .4f, 1}, CLAMP));
                c.drawCircle(x + 20, 78, 62, p);
                c.save();
                c.translate(x + 20, 129.4f);
                c.scale(1, .12f);
                shader(new RadialGradient(0, 0, 44, 0x90ffc872, 0x00ffb050, CLAMP));
                c.drawCircle(0, 0, 44, p);
                c.restore();
            }
            fill(fore);
            shape(c, x - 1.5f, 128, x - 1.1f, 62, x + 1.1f, 62, x + 1.5f, 128);
            shape(c, x - 4.6f, 129.6f, x - 2.6f, 116, x + 2.6f, 116, x + 4.6f, 129.6f);
            c.drawRoundRect(x - 6, 128.4f, x + 6, 131, 1.2f, 1.2f, p);
            c.drawRoundRect(x - 3.4f, 114.6f, x + 3.4f, 116.8f, 1, 1, p);
            c.drawRoundRect(x - 2.4f, 76, x + 2.4f, 78, .9f, .9f, p);
            begin(x, 63);
            q.cubicTo(x, 45, x + 20, 43, x + 20, 53.4f);
            trace(c, 2, fore);
            begin(x + .6f, 74);
            q.cubicTo(x + 6, 72, x + 8, 64, x + 4, 60);
            q.cubicTo(x + 1.6f, 57.6f, x + .4f, 62, x + 3.4f, 63);
            trace(c, 1.1f, fore);
            line(c, x + .9f, 79, x + 1.2f, 114, .5f, warm);
            line(c, x + 3, 118, x + 4.2f, 128, .5f, warm);
            lantern(c, x + 20, 79.6f, 1.14f, .5f);
        }
        /** Cast iron, with the mark of many ropes. Feet at the origin. */
        private void bollard(Canvas c) {
            int cord = lit(0xffffe2ac, .46f);
            fill(dim(fore, .3f));
            begin(-19, 0);
            q.cubicTo(-19, -5.4f, 19, -5.4f, 19, 0);
            q.cubicTo(19, 4.4f, -19, 4.4f, -19, 0);
            end(c);
            fill(fore);
            begin(-19, -1.6f);
            q.cubicTo(-19, -7, 19, -7, 19, -1.6f);
            q.cubicTo(19, 2.8f, -19, 2.8f, -19, -1.6f);
            end(c);
            begin(-13, -3);
            q.quadTo(-9, -6, -9, -11);
            q.lineTo(-9, -22);
            q.lineTo(9, -22);
            q.lineTo(9, -11);
            q.quadTo(9, -6, 13, -3);
            q.quadTo(0, 1, -13, -3);
            end(c);
            for (int i = 0; i < 3; i++) {
                float y = -8 - i * 3.9f;
                cord(c, -9.8f, y, -5, y + 2.8f, 5, y + 2.8f, 9.8f, y, 3.7f, cord);
            }
            fill(0x50201040);
            begin(-10.6f, -17);
            q.quadTo(0, -13, 10.6f, -17);
            q.lineTo(9, -22);
            q.lineTo(-9, -22);
            end(c);
            fill(fore);
            begin(-9, -19.6f);
            q.cubicTo(-15, -20.4f, -20, -22.4f, -20, -27);
            q.cubicTo(-20, -32.6f, -11, -35, 0, -35);
            q.cubicTo(11, -35, 20, -32.6f, 20, -27);
            q.cubicTo(20, -22.4f, 15, -20.4f, 9, -19.6f);
            q.quadTo(0, -18, -9, -19.6f);
            end(c);
            fill(by(0xff41568f, 0xff33427c));
            begin(-16.6f, -29.4f);
            q.cubicTo(-13, -34.4f, 9, -35.6f, 15.6f, -30.6f);
            q.cubicTo(8, -32, -8, -31.8f, -16.6f, -29.4f);
            end(c);
            fill(by(0xffff9a62, 0xffd98a68));
            begin(11, -33.7f);
            q.cubicTo(16.6f, -32.2f, 20, -30, 20, -27);
            q.cubicTo(20, -22.4f, 15, -20.4f, 9, -19.6f);
            q.cubicTo(18, -22.6f, 18.6f, -29.4f, 11, -33.7f);
            end(c);
            begin(15.4f, -5);
            q.quadTo(19.4f, -3.4f, 18.6f, -.8f);
            trace(c, .8f, by(0xffff9a62, 0xffd98a68));
        }
        /** The loose end, hanging from the edge at the origin. Whipped with red thread, so that it does not come undone. */
        private void tail(Canvas c) {
            int cord = lit(0xffffe2ac, .46f);
            cord(c, 0, 0, 2, 6, -1.4f, 13, -1.4f, 25, 3.4f, cord);
            line(c, -1.4f, 24.6f, -1.4f, 26.4f, 3.7f, lit(0xffe2563e, .4f));
            line(c, -1.8f, 28, -3, 31.6f, 1, cord);
            line(c, -1, 28, .2f, 32, 1, cord);
        }
        private void ring(Canvas c) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3);
            p.setColor(0x40301848);
            c.drawCircle(-1.8f, 10.8f, 8.6f, p);
            p.setColor(fore);
            c.drawCircle(0, 9.4f, 8.6f, p);
            p.setStrokeWidth(.9f);
            p.setColor(by(0xffff9a62, 0xffd98a68));
            c.drawArc(-9.3f, .1f, 9.3f, 18.7f, -56, 112, false, p);
            p.setStyle(Paint.Style.FILL);
            fill(fore);
            c.drawRoundRect(-2.2f, -1.8f, 2.2f, 3, 1.4f, 1.4f, p);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 104, 60, low);
            float g = swell(touch), away = (tiny ? 42 : 34) + 9 * sin(t * .11f);
            far.draw(c, away, 107.8f + .3f * sin(t * 1.4f), .15f, 1.6f * sin(t * 1.2f), .5f * sin(t * 2));
            fill(by(0xff34548a, 0xff141d48));
            p.setAlpha(110);
            wave(c, away - 9, 109.4f + .3f * sin(t * 1.7f), 17, 1.2f);
            bird(c, 2 + 7 * sin(t * .23f), 58 + 2 * sin(t * .5f), .7f, sin(t * 3.1f));
            sheet(c, 1);
            // Rings spread from the edge of the stone.
            for (int i = 0; i < 3; i++) {
                float f = (t * .16f + i / 3f) % 1f;
                fill(by(0xfffff6dc, 0xffd6c9f0));
                p.setAlpha((int) (110 * sin(PI * f)));
                wave(c, 34 - 34 * f, 176 + 9 * f + i, 48 + 40 * f, 1.1f);
            }
            c.save();
            c.translate(27.4f, 131);
            c.rotate(-2.4f * sin(t * 1.1f) - 10 * shake(touch, 2.5f));
            sheet(c, 2, -5, -3, 5, 36);
            c.restore();
            c.save();
            c.translate(52, 147);
            c.rotate(2.4f * sin(t * .9f) + 34 * shake(touch, 2.2f));
            sheet(c, 3, -13, -3, 12, 21);
            c.restore();
            float look = touch < 1 ? 1 - 2 * ease(Math.min(1, touch * 5)) * (1 - ease((touch - .75f) * 4)) : sin(t * .55f) > -.4f ? 1 : -1;
            gull(c, -6, 97.4f - 5 * g, 1.12f, look, g * (.6f + .4f * sin(touch * 40)));
        }
    }

    /** The beam goes over the water and finds nothing. */
    private static final class Lighthouse extends Vista {
        private final Shader beam, core, back, halo, pool;
        Lighthouse(Ui u) {
            super(u, Hour.VIOLET, Hour.NIGHT);
            beam = new LinearGradient(0, 0, 0, 112, new int[]{by(0xb8ffeeb0, 0xa0ffeeb0), by(0x70ffe8a8, 0x50ffe8a8), by(0x18ffe8b0, 0x10ffe8a8)}, new float[]{0, .5f, 1}, CLAMP);
            core = new LinearGradient(0, 0, 0, 112, new int[]{0xf0fff9dc, 0x66fff0b8, 0x10ffe8a8}, new float[]{0, .45f, 1}, CLAMP);
            back = new LinearGradient(0, 0, 130, 0, by(0x90fff0b8, 0x70ffeeb0), 0x00ffe8a8, CLAMP);
            halo = new RadialGradient(0, 0, 46, new int[]{0xf0fff4c8, 0x66ffd98c, 0x1cffc878, 0x00ffc070}, new float[]{0, .26f, .6f, 1}, CLAMP);
            pool = new RadialGradient(0, 0, 40, new int[]{by(0xb8fff2c4, 0x90ffefc0), by(0x50ffe6b0, 0x38ffe8a8), 0x00ffe8a8}, new float[]{0, .5f, 1}, CLAMP);
        }
        @Override float[] close() { return new float[]{-42, 90, 124}; }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 0) {
                // The sun has just gone: only its glow is left, low on the right.
                sky(c, 124, half * .72f, 138, 19);
                cloud(c, 34, 40, .9f);
                cloud(c, half - 26, 78, .7f);
                hills(c, 124, .8f, -1);
                sea(c, 124, 206, half * .72f);
                return;
            }
            if (sheet == 2) { body(c); return; }
            rocks(c);
            if (!tiny) {
                cypress(c, -121, 136, 30);
                cypress(c, -129, 138, 20);
            }
            house(c, -106, 135.4f, 26, 20, 2);
            fill(dim(by(0xffcf5a43, 0xff46355f), .3f));
            c.drawRect(-99, 105, -95.6f, 113, p);
            tower(c);
        }
        private void rocks(Canvas c) {
            float l = -half - 16;
            fill(Ui.mix(rock, fore, .25f));
            begin(l, 176);
            q.lineTo(l, 143);
            q.quadTo(-128, 131, -104, 133.6f);
            q.quadTo(-84, 129, -46, 131);
            q.lineTo(-33, 136);
            q.lineTo(-25, 147);
            q.lineTo(-12, 153);
            q.lineTo(-4, 165);
            q.lineTo(10, 172);
            q.lineTo(4, 176);
            end(c);
            // Faces towards the last light.
            fill(by(0xffc9748a, 0xff5a5688));
            shape(c, -46, 131, -33, 136, -25, 147, -31, 158, -42, 146);
            shape(c, -12, 153, -4, 165, 10, 172, -6, 174, -17, 163);
            fill(by(0xff8c5a88, 0xff454678));
            shape(c, -25, 147, -12, 153, -17, 163, -31, 158);
            shape(c, -42, 146, -31, 158, -17, 163, -6, 174, -40, 174, -56, 158);
            shape(c, -92, 146, -74, 142, -66, 156, -84, 166);
            fill(Ui.mix(rock, fore, .62f));
            shape(c, l, 160, -110, 150, -92, 146, -84, 166, -70, 176, l, 176);
            fill(fore);
            shape(c, l, 168, -120, 163, -98, 172, -84, 166, -70, 176, l, 178);
            // Grass on top.
            fill(leaf);
            begin(l, 143);
            q.quadTo(-128, 131, -104, 133.6f);
            q.quadTo(-84, 129, -46, 131);
            q.quadTo(-58, 138, -72, 137);
            q.quadTo(-88, 143, -104, 140);
            q.quadTo(-124, 142, l, 154);
            end(c);
            fill(by(0xff6f9a86, 0xff2c4a70));
            begin(-104, 133.6f);
            q.quadTo(-84, 129, -46, 131);
            q.quadTo(-70, 133, -104, 133.6f);
            end(c);
            // Steps cut from the door to the landing.
            for (int i = 0; i < 6; i++) {
                float x = -47 + i * 6.2f - (i > 2 ? 1 : 0), y = 132 + i * 5.6f;
                fill(by(0xffffd9b8, 0xffa9a4d0));
                shape(c, x, y, x + 8, y, x + 7, y + 1.8f, x - 1, y + 1.8f);
                fill(by(0xffa8688c, 0xff4a4a7e));
                c.drawRect(x - 1, y + 1.8f, x + 7, y + 5.6f, p);
            }
            // Foam where the rock enters the water.
            fill(by(0xe0ffe9dc, 0xb0cfd0f4));
            begin(l, 176);
            q.quadTo(-120, 172.6f, -92, 175.6f);
            q.quadTo(-60, 172, -34, 175);
            q.quadTo(-10, 172.4f, 14, 173.4f);
            q.quadTo(20, 175, 8, 176.6f);
            q.quadTo(-30, 180, -70, 177.6f);
            q.quadTo(-110, 180, l, 178.4f);
            end(c);
        }
        private void tower(Canvas c) {
            float base = 134, top = 57;
            int white = by(0xfffff2e2, 0xffe6dcec), red = by(0xffe4503f, 0xffc5564e);
            c.save();
            begin(-66.4f, top);
            q.quadTo(-67.4f, 104, -72.6f, base);
            q.quadTo(-58, base + 3.4f, -43.4f, base);
            q.quadTo(-48.6f, 104, -49.6f, top);
            q.close();
            c.clipPath(q);
            fill(white);
            c.drawRect(-75, top, -40, base + 4, p);
            fill(red);
            // The bands sag in the middle: the tower is round.
            for (int i = 0; i < 3; i++) {
                float y = 57 + i * 30;
                begin(-76, y);
                q.quadTo(-58, y + 4, -40, y);
                q.lineTo(-40, y + 15);
                q.quadTo(-58, y + 19, -76, y + 15);
                end(c);
            }
            // Shade away from the sunset, and a warm edge towards it.
            fill(by(0x5c5a2a7c, 0x70141a50));
            begin(-76, top);
            q.lineTo(-62.4f, top);
            q.quadTo(-62.8f, 104, -64, base + 4);
            q.lineTo(-76, base + 4);
            end(c);
            fill(by(0x305a2a7c, 0x3a141a50));
            begin(-62.4f, top);
            q.lineTo(-57, top);
            q.quadTo(-57, 104, -56, base + 4);
            q.lineTo(-64, base + 4);
            q.quadTo(-62.8f, 104, -62.4f, top);
            end(c);
            fill(by(0x80ffc89a, 0x50ffcf9a));
            begin(-51.6f, top);
            q.quadTo(-50.8f, 104, -46.4f, base + 4);
            q.lineTo(-40, base + 4);
            q.lineTo(-40, top);
            end(c);
            fill(0x50301848);
            c.drawRect(-76, top, -40, top + 4.4f, p);
            c.restore();
            // Door with its arch, and two windows on the way up.
            fill(by(0xffffd9b8, 0xffa9a4d0));
            begin(-62.2f, 136.4f);
            q.lineTo(-62.2f, 124.4f);
            q.cubicTo(-62.2f, 118.2f, -53.8f, 118.2f, -53.8f, 124.4f);
            q.lineTo(-53.8f, 136.4f);
            end(c);
            fill(fore);
            begin(-61, 136);
            q.lineTo(-61, 124.6f);
            q.cubicTo(-61, 119.8f, -55, 119.8f, -55, 124.6f);
            q.lineTo(-55, 136);
            end(c);
            fill(0xffffcf76);
            c.drawCircle(-56.6f, 129.4f, .6f, p);
            for (int i = 0; i < 2; i++) {
                float y = 78 + i * 24;
                fill(by(0xffffe3c8, 0xffa9a4d0));
                c.drawRoundRect(-60.6f, y - .9f, -55.4f, y + 8.4f, 2.6f, 2.6f, p);
                fill(night ? light : fore);
                c.drawRoundRect(-59.6f, y, -56.4f, y + 7.4f, 1.6f, 1.6f, p);
            }
            // Gallery on its brackets.
            fill(dim(fore, .2f));
            for (int i = 0; i < 4; i++) {
                float x = -66 + i * 5.4f;
                shape(c, x - 1.2f, 57, x + 1.2f, 57, x + .5f + (x + 58) * -.1f, 62.4f, x - .5f + (x + 58) * -.1f, 62.4f);
            }
            fill(fore);
            c.drawRoundRect(-72.4f, 54.6f, -43.6f, 57.8f, 1.2f, 1.2f, p);
            line(c, -71.6f, 48.4f, -44.4f, 48.4f, .8f, fore);
            for (int i = 0; i < 9; i++) {
                float a = (i - 4) / 4f, x = -58 + 13.4f * sin(a * PI / 2);
                line(c, x, 48.6f, x, 55, .55f, fore);
            }
            line(c, -45, 48, -44.4f, 55, .5f, by(0xffffa87c, 0xffd98a68));
            // The lens, behind its panes.
            fill(0xffffedb4);
            c.drawRect(-65.4f, 39, -50.6f, 54.8f, p);
            fill(0xffffffff);
            c.drawOval(-61.6f, 41, -54.4f, 53.6f, p);
            fill(0x70f0a848);
            for (int i = 0; i < 3; i++) c.drawRect(-61.4f, 43.6f + i * 3.2f, -54.6f, 44.1f + i * 3.2f, p);
            for (int i = 0; i < 4; i++) line(c, -65.4f + i * 4.93f, 39, -65.4f + i * 4.93f, 54.8f, .7f, fore);
            fill(fore);
            c.drawRoundRect(-67.6f, 37, -48.4f, 39.4f, .8f, .8f, p);
            fill(red);
            begin(-67, 37.2f);
            q.cubicTo(-65.6f, 30, -62, 26.4f, -58, 25.6f);
            q.cubicTo(-54, 26.4f, -50.4f, 30, -49, 37.2f);
            end(c);
            fill(by(0x5c5a2a7c, 0x70141a50));
            begin(-67, 37.2f);
            q.cubicTo(-65.6f, 30, -62, 26.4f, -58, 25.6f);
            q.cubicTo(-60, 28, -61.4f, 32, -61.6f, 37.2f);
            end(c);
            fill(by(0x90ffc89a, 0x60ffcf9a));
            begin(-55.6f, 26.6f);
            q.cubicTo(-52.6f, 28.6f, -50, 32, -49, 37.2f);
            q.lineTo(-51.2f, 37.2f);
            q.cubicTo(-51.8f, 32, -53.4f, 29, -55.6f, 26.6f);
            end(c);
            fill(fore);
            c.drawRoundRect(-59.4f, 23.6f, -56.6f, 26.2f, .9f, .9f, p);
            line(c, -58, 24, -58, 14.6f, .8f, fore);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            float g = swell(touch);
            // Down to the water and up again: it reads the sea in slow lines.
            float turn = 32 + 6 * sin(t * .55f + 1.2f) + 16 * shake(touch, 1);
            c.save();
            c.translate(-58, 47.4f);
            float reach = 103 / (float) Math.tan(Math.toRadians(turn)), x = -58 + reach;
            for (int i = 0; i < 2; i++) {
                float wide = i == 0 ? 48 : 21;
                shader(i == 0 ? beam : core);
                p.setAlpha((int) (195 + 60 * g));
                begin(3, -4.4f + i * 2);
                q.lineTo(reach + wide, 101);
                q.cubicTo(reach + wide * .9f, 112, reach - wide * .9f, 112, reach - wide, 101);
                q.lineTo(-1, 5.6f - i * 2);
                end(c);
            }
            c.save();
            c.scale(-1, 1);
            c.rotate(-turn * .5f);
            shader(back);
            begin(4, -3.4f);
            q.lineTo(320, -26);
            q.lineTo(320, 26);
            q.lineTo(4, 3.4f);
            end(c);
            c.restore();
            c.restore();
            // Where the light touches the water.
            c.save();
            c.translate(x, 151);
            c.scale(1.7f, .42f);
            shader(pool);
            c.drawCircle(0, 0, 40, p);
            c.restore();
            for (int i = 0; i < 13; i++) {
                float a = sin(t * 1.4f + i * 2.3f), wx = x - 58 + i * 47 % 116, near = 1 - Math.abs(wx - x) / 66;
                fill(0xfffffbe6);
                p.setAlpha((int) (Math.max(0, near) * (150 + 70 * a)));
                wave(c, wx, 141 + i * 31 % 24, 9 + 5 * a, 1.2f);
            }
            sheet(c, 1);
            c.save();
            c.translate(-58, 47.4f);
            shader(halo);
            p.setAlpha((int) (by(170, 210) + 40 * g + 12 * sin(t * 2.1f)));
            c.drawCircle(0, 0, 46, p);
            c.restore();
            buoy(c, t, touch, g, turn);
        }
        private void body(Canvas c) {
            fill(by(0xffe4503f, 0xffc5564e));
            begin(-14, -1);
            q.quadTo(-8, -9, -6.4f, -22);
            q.lineTo(6.4f, -22);
            q.quadTo(8, -9, 14, -1);
            q.quadTo(0, 5.4f, -14, -1);
            end(c);
            fill(by(0xfffff2e2, 0xffd9d3ea));
            begin(-9.8f, -8);
            q.quadTo(-8.2f, -11.6f, -7.4f, -15.6f);
            q.quadTo(0, -13, 7.4f, -15.6f);
            q.quadTo(8.2f, -11.6f, 9.8f, -8);
            q.quadTo(0, -4.4f, -9.8f, -8);
            end(c);
            // The beam comes from the left, the sunset from the right.
            fill(by(0x485a2a7c, 0x58141a50));
            begin(-2, -22);
            q.quadTo(-3, -8, -1, 2);
            q.quadTo(8, 2, 11, .2f);
            q.quadTo(5.4f, -9, 4.4f, -22);
            end(c);
            fill(0x90fff0c0);
            begin(-6.4f, -22);
            q.lineTo(-4.6f, -22);
            q.quadTo(-6, -9, -11, .2f);
            q.lineTo(-14, -1);
            q.quadTo(-8, -9, -6.4f, -22);
            end(c);
            fill(fore);
            c.drawRoundRect(-8, -24.6f, 8, -21.4f, 1.5f, 1.5f, p);
        }
        /** A buoy with someone who has seen everything already. */
        private void buoy(Canvas c, float t, float touch, float g, float turn) {
            float bob = 1.2f * sin(t * 1.3f), tilt = 3 * sin(t * 1.05f) + 9 * shake(touch, 2);
            c.save();
            c.translate(80, 171 + bob);
            fill(fore);
            p.setAlpha(96);
            wave(c, -20, 4.4f, 40, 5);
            c.rotate(tilt);
            sheet(c, 2, -16, -26, 16, 6);
            gull(c, -1, -24.8f - 5 * g, .84f, turn > 31 ? 1 : -1, g * (.6f + .4f * sin(touch * 40)));
            c.restore();
            fill(by(0xffffe9dc, 0xffcbbfe8));
            p.setAlpha(190);
            wave(c, 61, 173.4f, 38 + 3 * sin(t), 1.5f);
        }
    }

    /** Half open on the wet sand. A touch opens it, and shows what it is keeping the place for. */
    private static final class Shell extends Vista {
        private static final int LOBES = 9;
        private final Shader nacre, dish, coral, under, pearl, glow;
        Shell(Ui u) {
            super(u, Hour.DAWN, Hour.DUSK);
            nacre = new RadialGradient(0, 0, 74, new int[]{lit(0xffd99ac8, .30f), lit(0xfff6c0d2, .34f), lit(0xffffe0d4, .40f), lit(0xfffff6e6, .46f)}, new float[]{.1f, .42f, .74f, 1}, CLAMP);
            dish = new LinearGradient(0, -12, 0, 15, lit(0xffb06aa8, .16f), lit(0xffffd6cc, .38f), CLAMP);
            coral = new LinearGradient(-66, -20, 66, -40, new int[]{lit(0xffc9484c, .16f), lit(0xfff27258, .28f), lit(0xffffb184, .38f)}, null, CLAMP);
            under = new LinearGradient(-60, 4, 60, 20, new int[]{lit(0xffb23f50, .12f), lit(0xffee6c55, .24f), lit(0xffffa477, .34f)}, null, CLAMP);
            pearl = new RadialGradient(4, -5, 15, new int[]{0xffffffff, lit(0xfffff1e4, .80f), lit(0xffeab9d2, .62f), lit(0xff9a84cc, .48f)}, new float[]{0, .3f, .72f, 1}, CLAMP);
            glow = new RadialGradient(0, 0, 46, new int[]{0xd8fff6d6, 0x55ffe2b0, 0x00ffd9a0}, new float[]{0, .4f, 1}, CLAMP);
        }
        @Override float[] close() { return new float[]{0, 128, 142}; }
        /** The line the last wave left on the sand, y lower than the middle of the beach. */
        private void shore(float y) {
            begin(-half - 14, 107 + y);
            q.cubicTo(-90, 91 + y, -30, 115 + y, 30, 101 + y);
            q.cubicTo(80, 91 + y, 120, 103 + y, half + 14, 91 + y);
        }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 1) { inside(c); return; }
            if (sheet == 2) { outside(c); return; }
            sky(c, 58, 96, night ? 30 : 40, night ? 12 : 15);
            cloud(c, -78, 28, .8f);
            cloud(c, 20, 36, .46f);
            hills(c, 58, .62f, 1);
            sea(c, 58, 128, 96);
            shader(new LinearGradient(0, 96, 0, 200, lit(0xffffe6bc, .16f), lit(0xfff0b48c, .08f), CLAMP));
            shore(1);
            q.lineTo(half + 14, 214);
            q.lineTo(-half - 14, 214);
            end(c);
            // Wet where the wave has been: darker, with the sky in it.
            shader(new LinearGradient(0, 98, 0, 128, new int[]{lit(0xffc98f94, .10f), lit(0xffe0a890, .10f) & 0xffffff | 0xa0000000}, null, CLAMP));
            shore(1);
            q.lineTo(half + 14, 106);
            q.cubicTo(120, 120, 80, 106, 30, 117);
            q.cubicTo(-30, 132, -90, 108, -half - 14, 124);
            end(c);
            fill(by(0x70fff3e0, 0x38cfc4f0));
            begin(24, 113);
            q.cubicTo(60, 106, 84, 103, 128, 111);
            q.cubicTo(96, 110, 62, 112, 24, 113);
            end(c);
            // Three ripples of the wind, and a few grains.
            for (int i = 0; i < 3; i++) {
                float y = 146 + i * 17;
                fill(i % 2 == 0 ? 0x16803a50 : 0x20fff2dc);
                begin(-half - 14, y);
                q.cubicTo(-80, y - 7, -20, y + 7, 40, y - 2);
                q.cubicTo(90, y - 9, 130, y + 5, half + 14, y - 4);
                q.cubicTo(130, y + 8, 90, y - 5, 40, y + 1);
                q.cubicTo(-20, y + 10, -80, y - 5, -half - 14, y);
                end(c);
            }
            for (int i = 0; i < 26; i++) {
                fill(i % 2 == 0 ? 0x38ffffff : 0x26703a50);
                c.drawCircle(-half + i * 61.7f % (half * 2), 128 + i * i * 7 % 66, .5f + i % 4 * .2f, p);
            }
            star(c, -108, 160, 17, -14);
            pebble(c, 104, 146, 8, 4.8f, lit(0xffa99bc4, .10f));
            pebble(c, 116, 149, 5, 3, lit(0xfff7e6da, .18f));
            // The shell lies here, and the sun is behind it.
            fill(by(0x5a7c3458, 0x74080c28));
            begin(50, 172);
            q.cubicTo(44, 184, -10, 187, -46, 185);
            q.cubicTo(-84, 183, -92, 176, -70, 171);
            q.cubicTo(-30, 164, 40, 163, 50, 172);
            end(c);
            // Grass of the dune, against the light.
            if (!tiny) for (int i = 0; i < 7; i++) {
                float x = half - 4 - i * 6.1f, lean = 14 + i * 5 % 9 * 1.7f, tip = 148 + i * 17 % 31;
                begin(x - 2.6f, 212);
                q.cubicTo(x - 3, 190, x - lean * .5f, tip + 12, x - lean * 1.6f, tip);
                q.cubicTo(x - lean * .3f, tip + 14, x + 1.6f, 190, x + 2.8f, 212);
                fill(i % 3 == 0 ? by(0xff5f9a7c, 0xff31486e) : i % 3 == 1 ? leaf : by(0xff3a7470, 0xff243c60));
                end(c);
            }
        }
        private void pebble(Canvas c, float x, float y, float a, float b, int tint) {
            fill(by(0x4a7c3458, 0x60080c28));
            c.drawOval(x - a - 5, y - b * .1f, x + a * .8f, y + b * 1.2f, p);
            fill(dim(tint, .36f));
            c.drawOval(x - a, y - b, x + a, y + b, p);
            fill(tint);
            begin(x - a * .5f, y - b * .86f);
            q.cubicTo(x + a * .5f, y - b * 1.3f, x + a * 1.1f, y - b * .3f, x + a * .9f, y + b * .4f);
            q.cubicTo(x + a * .3f, y + b * .3f, x - a * .3f, y - b * .1f, x - a * .5f, y - b * .86f);
            end(c);
        }
        private void star(Canvas c, float x, float y, float r, float turn) {
            fill(by(0x4a7c3458, 0x60080c28));
            c.drawOval(x - r * 1.2f, y + r * .05f, x + r * .8f, y + r * .8f, p);
            c.save();
            c.translate(x, y);
            c.scale(1, .72f);
            Forms.trace(q, Forms.Kind.STARFISH, Forms.Kind.STARFISH, 0, 0, 1.6f, r, turn);
            fill(lit(0xffc4504a, .14f));
            c.drawPath(q, p);
            Forms.trace(q, Forms.Kind.STARFISH, Forms.Kind.STARFISH, 0, 0, 0, r, turn);
            fill(lit(0xffff8a5c, .24f));
            c.drawPath(q, p);
            Forms.trace(q, Forms.Kind.STARFISH, Forms.Kind.STARFISH, 0, 1, -1.4f, r * .62f, turn);
            fill(lit(0xffffb488, .30f));
            c.drawPath(q, p);
            c.restore();
            for (int i = 0; i < 5; i++) for (int k = 1; k < 4; k++) {
                double a = Math.toRadians(turn + 18 + 72 * i);
                fill(0x88fff1d8);
                c.drawCircle(x + (float) Math.cos(a) * r * .2f * k, y + (float) Math.sin(a) * r * .145f * k, 1.1f - k * .18f, p);
            }
        }
        /** Angle of a rib of the upper valve, 0 to LOBES from left to right. */
        private double rib(float i) { return Math.toRadians(270 - 64 + 128 * i / LOBES); }
        /** How long the shell is at that rib: the middle ones are the longest. */
        private float reach(float i, float r) { return r * (1 - .13f * (float) Math.pow(Math.abs(i * 2 / LOBES - 1), 2.4f)); }
        /** A fan with rounded lobes, from the hinge at the origin. */
        private void fan(float r, float tall) {
            begin(-8, 0);
            for (int i = 0; i <= LOBES; i++) {
                float k = reach(i, r), x = k * (float) Math.cos(rib(i)), y = k * (float) Math.sin(rib(i)) * tall;
                if (i == 0) { q.quadTo(x * .62f, y * .5f, x, y); continue; }
                float m = reach(i - .5f, r) * 1.12f;
                q.quadTo(m * (float) Math.cos(rib(i - .5f)), m * (float) Math.sin(rib(i - .5f)) * tall, x, y);
            }
            q.quadTo(reach(LOBES, r) * (float) Math.cos(rib(LOBES)) * .62f, reach(LOBES, r) * (float) Math.sin(rib(LOBES)) * tall * .5f, 8, 0);
        }
        /** Point i of the lip in front, and its height. */
        private float lipX(float i, float r) { return -r * (float) Math.cos(Math.PI * i / LOBES); }
        private float lipY(float i, float r) { return 1 + r * .24f * (float) Math.sin(Math.PI * i / LOBES); }
        private void lip(float r) {
            for (int i = 1; i <= LOBES; i++) q.quadTo(lipX(i - .5f, r * 1.045f), lipY(i - .5f, r * 1.2f) + 1, lipX(i, r), lipY(i, r));
        }
        /** The lower valve does not move: its inside, then its outside, which hides the foot of the pearl. */
        private void inside(Canvas c) {
            begin(lipX(0, 62), lipY(0, 62));
            q.cubicTo(-58, -14, 58, -14, lipX(LOBES, 62), lipY(LOBES, 62));
            q.cubicTo(56, 22, -56, 22, -62, 1);
            shader(dish);
            end(c);
            for (int i = 1; i < LOBES; i++) line(c, lipX(i, 12), -7, lipX(i, 59), lipY(i, 59), .9f, by(0x48a04890, 0x58301c60));
        }
        private void outside(Canvas c) {
            begin(lipX(0, 62), lipY(0, 62));
            lip(62);
            q.cubicTo(57, 20, 34, 32, 0, 33);
            q.cubicTo(-34, 32, -57, 20, -62, 1);
            shader(under);
            end(c);
            for (int i = 0; i < LOBES; i++) {
                float x = lipX(i, 62), m = lipX(i + .5f, 64);
                fill(by(0x3c8a1840, 0x50200c34));
                begin(x, lipY(i, 62));
                q.quadTo(x * .86f, 24, x * .2f, 32.6f);
                q.lineTo(m * .2f, 32.8f);
                q.quadTo(m * .9f, 26, m, lipY(i + .5f, 70));
                end(c);
            }
            begin(lipX(0, 62), lipY(0, 62));
            lip(62);
            trace(c, 2.2f, lit(0xffffeedc, .5f));
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 58, 34, 96);
            // The last wave comes up the sand and goes back.
            float up = 6 * sin(t * .7f);
            for (int i = 0; i < 2; i++) {
                float y = up * (1 - i * .4f) + i * 5;
                shore(y);
                q.lineTo(half + 14, 95 + y);
                q.cubicTo(120, 108 + y, 80, 94 + y, 30, 106 + y);
                q.cubicTo(-30, 121 + y, -90, 95 + y, -half - 14, 111 + y);
                fill(i == 0 ? by(0xe6ffffff, 0xaad9d2f2) : by(0x70ffffff, 0x50d9d2f2));
                end(c);
            }
            float g = swell(touch), open = .74f + .035f * sin(t * .9f) + .22f * g;
            c.save();
            c.translate(0, 152);
            // Upper valve, seen from inside: ears at the hinge, edge, mother of pearl.
            c.save();
            c.translate(0, -6);
            for (int side = -1; side < 2; side += 2) {
                shader(coral);
                begin(0, 0);
                q.lineTo(side * 27, -1);
                q.quadTo(side * 23, -8 * open, side * 27, -20 * open);
                q.quadTo(side * 14, -21 * open, side * 6, -24 * open);
                end(c);
                line(c, side * 9, -8 * open, side * 24, -12 * open, .8f, by(0x50801c44, 0x60200c34));
            }
            fan(80, open + .02f);
            shader(coral);
            end(c);
            fan(73, open);
            shader(nacre);
            end(c);
            for (int i = 0; i < LOBES; i++) {
                // Every rib has a side towards the sun and one away from it.
                double a = rib(i), m = rib(i + .5f);
                float r = reach(i, 71), k = reach(i + .5f, 76.4f);
                fill(by(0x3cb0508c, 0x50301c60));
                begin(8 * (float) Math.cos(a), 8 * (float) Math.sin(a) * open);
                q.lineTo(r * (float) Math.cos(a), r * (float) Math.sin(a) * open);
                q.lineTo(k * (float) Math.cos(m), k * (float) Math.sin(m) * open);
                end(c);
            }
            c.restore();
            // Lower valve: inside, pearl, outside.
            sheet(c, 1, -66, -12, 66, 22);
            c.save();
            c.translate(0, -4);
            shader(glow);
            p.setAlpha((int) (by(120, 150) + 100 * g + 14 * sin(t * 1.6f)));
            c.drawCircle(0, 0, 46, p);
            fill(by(0x66803a78, 0x80180f3a));
            c.drawOval(-19, 7, 11, 14, p);
            pearl(c);
            c.restore();
            sheet(c, 2, -68, -4, 68, 36);
            // What it is waiting for.
            if (touch < 1) for (int i = 0; i < 3; i++) {
                float f = Math.max(0, Math.min(1, touch * 1.5f - i * .16f));
                heart(c, (i - 1) * 21 * f + 3 * sin(f * 6 + i), -14 - 58 * f - (i == 1 ? 12 : 0), (i == 1 ? 1.25f : .85f) * ease(f * 4), sin(PI * f));
            }
            c.restore();
        }
        /** In a pearl there is the whole bay: the horizon, the sand, and a sail. */
        private void pearl(Canvas c) {
            shader(pearl);
            c.drawCircle(0, 0, 13, p);
            fill(by(0x4c5f8fc0, 0x60303c80));
            begin(-12, 3);
            q.quadTo(0, 7, 12.2f, 2.4f);
            q.quadTo(11.4f, 5, 10, 7);
            q.quadTo(0, 10.4f, -10, 7);
            end(c);
            fill(by(0x70ffd9b0, 0x50b08090));
            begin(-10, 7);
            q.quadTo(0, 10.4f, 10, 7);
            q.cubicTo(6, 14, -6, 14, -10, 7);
            end(c);
            fill(lit(0xffff7a50, .6f));
            begin(-4.6f, 4.9f);
            q.lineTo(-4.2f, -1.4f);
            q.quadTo(-1.6f, 1.6f, -1, 5.4f);
            end(c);
            fill(0xeeffffff);
            begin(1.6f, -9.6f);
            q.cubicTo(6, -10, 9.4f, -6.4f, 9.4f, -2.4f);
            q.cubicTo(7.6f, -4.6f, 5, -7.4f, 1.6f, -9.6f);
            end(c);
        }
        private void heart(Canvas c, float x, float y, float s, float alpha) {
            if (alpha <= 0 || s <= 0) return;
            c.save();
            c.translate(x, y);
            c.scale(s, s);
            fill(by(0xffef5f43, 0xffff9a7c));
            p.setAlpha((int) (255 * alpha));
            begin(0, 7.4f);
            q.cubicTo(-13, -1, -8.6f, -9.4f, -4, -8);
            q.quadTo(-1.2f, -7.2f, 0, -4.4f);
            q.quadTo(1.2f, -7.2f, 4, -8);
            q.cubicTo(8.6f, -9.4f, 13, -1, 0, 7.4f);
            end(c);
            c.restore();
        }
    }

    /** Not a breath of wind: the pennant hangs, the sea is a mirror, and somebody has put his feet in it. */
    private static final class Becalmed extends Vista {
        private final Shader cloth, jib, glass;
        Becalmed(Ui u) {
            super(u, Hour.MIST, Hour.NIGHT);
            cloth = new LinearGradient(-46, -30, -4, -44, new int[]{lit(0xfffffcf2, .62f), lit(0xfffff3d8, .56f), lit(0xfff3cfae, .44f)}, null, CLAMP);
            jib = new LinearGradient(4, -40, 42, -36, new int[]{lit(0xffeec4a4, .42f), lit(0xfffff3d8, .56f), lit(0xfffffaee, .60f)}, null, CLAMP);
            // What the mirror gives back is paler the higher it was.
            glass = new LinearGradient(0, -12, 0, -88, by(0xe6fff3dc, 0x96a5abdc), by(0x30fff3dc, 0x18a5abdc), CLAMP);
        }
        @Override float[] close() { return new float[]{2, 98, 134}; }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 1) { hull(c); return; }
            if (sheet == 2) {
                // Mist lying on the water, at the feet of the hills.
                fill(by(0xfffffdf4, 0xff8f96cc));
                float[][] fog = {{-half - 40, 98, 210, 10}, {24, 102, half + 10, 8}, {-70, 106, 170, 5}};
                for (float[] f : fog) for (int i = 0; i < 3; i++) {
                    p.setAlpha(by(78, 24) + i * 14);
                    wave(c, f[0] + i * 13, f[1] + i * 1.2f, f[2] - i * 30, f[3] - i * 2.4f);
                }
                return;
            }
            sky(c, 106, -92, night ? 44 : 64, night ? 14 : 19);
            cloud(c, half - 34, 44, .8f);
            hills(c, 106, .72f, 1);
            // The same sky, upside down.
            int[] sky = hour.sky;
            shader(new LinearGradient(0, 106, 0, 204, new int[]{Ui.mix(sky[4], haze, .3f),
                    Ui.mix(sky[3], water, .12f), Ui.mix(sky[2], water, by(34, 50) / 100f), Ui.mix(sky[1], water, by(62, 70) / 100f), Ui.mix(water, deep, by(40, 70) / 100f)},
                    new float[]{0, .16f, .42f, .74f, 1}, CLAMP));
            c.drawRect(-half - 14, 106, half + 14, 214, p);
            int save = c.saveLayerAlpha(-half - 14, 106, half + 14, 160, by(96, 80));
            c.translate(0, 212);
            c.scale(1, -1);
            hills(c, 106, .56f, 1);
            c.restoreToCount(save);
            // The light comes down in one straight ladder.
            for (int i = 0; i < 12; i++) {
                float f = i / 12f, len = 34 - 15 * f + i * 7 % 6;
                fill(by(0xfffffbe6, 0xffe6e0ff));
                p.setAlpha((int) (225 * (1 - .8f * f)));
                wave(c, -92 - len / 2 + i * 5 % 3, 109 + f * f * 30 + f * 26, len, 1.3f + f);
            }
            for (int i = 0; i < 9; i++) {
                fill(i % 2 == 0 ? by(0x66ffffff, 0x2cb8c2ff) : by(0x24406a88, 0x30101a48));
                float y = 126 + i * 31 % 70, len = 40 + i * 43 % 80;
                wave(c, -half + i * 97 % (half * 2) - 20, y, len, .8f + (y - 120) * .01f);
            }
        }
        private void hull(Canvas c) {
            // Cabin and deck.
            fill(lit(0xfffff4dc, .56f));
            begin(-27, -9);
            q.quadTo(-25, -15.4f, -21, -15.6f);
            q.lineTo(9, -15.6f);
            q.quadTo(15, -14.4f, 19, -9);
            end(c);
            fill(lit(0xffd9a88c, .3f));
            begin(-27, -9);
            q.quadTo(-25, -15.4f, -21, -15.6f);
            q.quadTo(-19, -12, -19, -9);
            end(c);
            fill(lit(0xffc27a4c, .3f));
            c.drawRoundRect(-23, -16.8f, 11, -15, .9f, .9f, p);
            for (int i = 0; i < 3; i++) {
                fill(night ? light : fore);
                c.drawRoundRect(-16 + 8.6f * i, -13.4f, -10 + 8.6f * i, -10.6f, 1.2f, 1.2f, p);
            }
            for (int i = 0; i < 3; i++) line(c, 22 + i * 8.4f, -11 - i * .7f, 22 + i * 8.4f, -16.4f - i * .7f, .6f, fore);
            begin(22, -16.4f);
            q.quadTo(26, -15.6f, 30.4f, -17.1f);
            q.quadTo(35, -16.4f, 38.8f, -17.8f);
            q.lineTo(56, -14);
            trace(c, .5f, fore);
            begin(-50, -11);
            q.lineTo(-50, -17);
            q.lineTo(-37, -16);
            q.lineTo(-37, -10);
            trace(c, .7f, fore);
            // Topsides: sky above, shade under the turn, light at the stern.
            shader(new LinearGradient(0, -13, 0, 2, new int[]{by(0xff33599a, 0xff2f3f7a), by(0xff1c3a74, 0xff1b2656), fore}, null, CLAMP));
            begin(-55, -12);
            q.quadTo(-6, -6, 58, -14);
            q.cubicTo(53, -7, 48, -2, 42, 1);
            q.quadTo(0, 2.4f, -44, 1);
            q.quadTo(-53, -3, -55, -12);
            end(c);
            fill(by(0x88ffe2b8, 0x50aebcff));
            begin(-55, -12);
            q.quadTo(-52, -11.6f, -48, -11.2f);
            q.quadTo(-47, -3, -40, 1.1f);
            q.lineTo(-44, 1);
            q.quadTo(-53, -3, -55, -12);
            end(c);
            fill(lit(0xffff7748, .6f));
            begin(-54.6f, -10);
            q.quadTo(-6, -4, 56.4f, -11.8f);
            q.lineTo(55.4f, -10.2f);
            q.quadTo(-6, -2.2f, -54.2f, -8.2f);
            end(c);
            begin(-55, -12);
            q.quadTo(-6, -6, 58, -14);
            trace(c, 1.3f, lit(0xfffff4dc, .6f));
            fill(by(0xffffedc5, 0xffffca65));
            for (int i = 0; i < 3; i++) c.drawCircle(-22 + i * 7, -3.2f, 1.1f, p);
            sailor(c);
        }
        /** Straw hat, striped shirt, and all the time in the world. */
        private void sailor(Canvas c) {
            int skin = lit(0xffd98e66, .34f), trousers = lit(0xffe9dcc4, .4f), shirt = lit(0xfffffaf0, .6f), stripe = by(0xff2d4f8f, 0xff2a3a78);
            // Legs over the side, feet under the water line.
            for (int i = 0; i < 2; i++) {
                float x = 38 + i * 3.4f;
                begin(x - 2, -13.6f);
                q.quadTo(x + 2.4f, -14, x + 2.6f, -10.4f);
                q.lineTo(x + 2.4f, -5);
                trace(c, 2.5f, i == 0 ? dim(trousers, .24f) : trousers);
                line(c, x + 2.4f, -5, x + 2.6f, 2.6f, 1.5f, i == 0 ? dim(skin, .2f) : skin);
            }
            fill(shirt);
            begin(33.4f, -13);
            q.cubicTo(33, -18, 33.8f, -22.4f, 36.4f, -23.6f);
            q.cubicTo(39.6f, -23.8f, 40.8f, -20, 39.8f, -13);
            end(c);
            for (int i = 0; i < 3; i++) line(c, 34.2f, -15.4f - i * 2.4f, 39.6f, -15.4f - i * 2.4f, .8f, stripe);
            // Leaning back on one arm.
            begin(35.2f, -21.6f);
            q.quadTo(32, -18, 31, -13.4f);
            trace(c, 1.7f, shirt);
            line(c, 31.2f, -14.6f, 30.6f, -13, 1.5f, skin);
            line(c, 37.8f, -23.6f, 38, -25.4f, 1.7f, skin);
            fill(skin);
            c.drawOval(36, -29.6f, 40.8f, -24.4f, p);
            fill(lit(0xffffdf96, .5f));
            begin(32.6f, -27.2f);
            q.quadTo(38, -29, 43.4f, -26.6f);
            q.quadTo(41, -28.4f, 41, -29.4f);
            q.cubicTo(40.6f, -32.4f, 36.4f, -32.6f, 35.8f, -29.4f);
            q.quadTo(35, -28, 32.6f, -27.2f);
            end(c);
            line(c, 35.9f, -29, 41, -28.9f, .9f, lit(0xffe2563e, .5f));
        }
        /** Cloth between hanging, with w 0, and full with 1. */
        private void main(float w) {
            begin(-4.6f, -90);
            q.cubicTo(-9 - 9 * w, -70, -15 - 22 * w, -46 + 2 * w, -32 - 13 * w, -30 + 6 * w);
            q.quadTo(-41 - 5 * w, -25 + w, -46 - w, -18.6f);
            q.quadTo(-36, -13 - 5 * w, -28, -17.2f);
            q.quadTo(-19, -12.4f - 5 * w, -4.6f, -16.4f);
        }
        private void fore(float w) {
            begin(-.4f, -86);
            q.cubicTo(11 + 7 * w, -64, 24 + 7 * w, -43, 44, -19);
            q.cubicTo(34 - 6 * w, -12 - 9 * w, 22 - 4 * w, -19 - 2 * w, 4 - w, -16);
            q.cubicTo(9 - 6 * w, -34, 5 - 4 * w, -62, -.4f, -86);
        }
        /** A hanging fold: a blade of shade from high up to the foot. */
        private void fold(Canvas c, float x, float y, float tx, float ty, float wide, int tint) {
            fill(tint);
            begin(x, y);
            q.cubicTo(x + (tx - x) * .1f + wide * .6f, y + (ty - y) * .4f, tx + wide * 1.1f, y + (ty - y) * .7f, tx + wide, ty);
            q.quadTo(tx + wide * .4f, ty + 1.6f, tx, ty);
            q.cubicTo(tx + wide * .1f, y + (ty - y) * .7f, x + (tx - x) * .1f, y + (ty - y) * .4f, x, y);
            end(c);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            c.save();
            c.translate(5 * sin(t * .21f), 0);
            sheet(c, 2);
            c.restore();
            float g = swell(touch), w = g * .95f, bob = .35f * sin(t * .8f) + .8f * shake(touch, 2);
            float roll = .5f * sin(t * .62f) + 1.4f * g + 1.6f * shake(touch, 1.5f);
            // The mirror: the same three shapes, and a few lines that break them.
            c.save();
            c.translate(2, 141);
            c.scale(1, -.8f);
            c.rotate(roll);
            shader(glass);
            main(w);
            end(c);
            fore(w);
            end(c);
            fill(fore);
            p.setAlpha(by(190, 200));
            begin(-55, -12);
            q.quadTo(-6, -6, 58, -14);
            q.quadTo(50, -3, 42, 1);
            q.lineTo(-44, 1);
            q.quadTo(-53, -3, -55, -12);
            end(c);
            fill(by(0x99e8c8a4, 0x608088c0));
            c.drawOval(33, -27, 42, -12, p);
            line(c, -3, -97, -3, -12, 1.6f, by(0x4c152953, 0x660e1938));
            c.restore();
            for (int i = 0; i < 9; i++) {
                float y = 151 + i * i * .5f + i * 1.8f, k = sin(t * .7f + i * 1.9f), len = 44 + i * 29 % 40 + (6 + 26 * g) * k;
                fill(i % 2 == 0 ? by(0xffe2f0e6, 0xff6a78b8) : by(0xff9ccfd2, 0xff2c3a7a));
                p.setAlpha((int) (by(150, 110) + 60 * g));
                wave(c, 2 - len / 2 + i * 37 % 44 - 21 + 3 * k, y, len, .9f + .13f * i);
            }
            // His feet are the only thing that moves the sea.
            p.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < 2; i++) {
                float f = (t * .22f + i * .5f) % 1f;
                p.setStrokeWidth(1.1f - .7f * f);
                p.setColor(by(0xffffffff, 0xffc3ccff));
                p.setAlpha((int) (190 * (1 - f)));
                c.drawOval(45 - 5 - 17 * f, 142.6f - 1.2f - 4 * f, 45 + 5 + 17 * f, 142.6f + 1.2f + 4 * f, p);
            }
            p.setStyle(Paint.Style.FILL);
            c.save();
            c.translate(2, 140 + bob);
            c.rotate(roll);
            line(c, -50, -12, -3, -96, .5f, by(0x90604358, 0x909aa0d8));
            line(c, -3, -99, -3, -8, 2.2f, lit(0xff8a5340, .24f));
            line(c, -3.6f, -98, -3.6f, -12, .7f, lit(0xffffcf9c, .5f));
            // The pennant: down along the mast, and out with the wind.
            float wag = w * sin(touch * 34);
            fill(lit(0xffff6d48, .72f));
            begin(-3, -99);
            q.cubicTo(-6.4f - 6 * w, -99.6f - 2 * w, -7.4f - 12 * w, -94 - 2 * w + wag, -6.4f - 21 * w, -84 - 12 * w + 2 * wag);
            q.lineTo(-7.6f - 23 * w, -78 - 14 * w + wag);
            q.cubicTo(-4 - 14 * w, -83 - 8 * w + wag, -5 - 8 * w, -89 - w, -3, -91);
            end(c);
            fill(lit(0xffc9402f, .56f));
            begin(-3, -96.4f);
            q.cubicTo(-5 - 6 * w, -94, -4.4f - 12 * w, -88 - 5 * w + wag, -7.6f - 23 * w, -78 - 14 * w + wag);
            q.cubicTo(-4 - 14 * w, -83 - 8 * w + wag, -5 - 8 * w, -89 - w, -3, -91);
            end(c);
            line(c, -47.4f, -16, -3, -13.8f, 1.9f, lit(0xff8a5340, .24f));
            shader(cloth);
            main(w);
            end(c);
            // Folds, only while there is no wind.
            int shade = (int) (by(92, 120) * (1 - w)) << 24 | by(0xffc98a78, 0xff30386c) & 0xffffff;
            fold(c, -6.4f, -82, -16, -15.2f, 6.4f, shade);
            fold(c, -11, -58, -33, -15.6f, 6, shade);
            shader(jib);
            fore(w);
            end(c);
            fold(c, 2, -80, 9, -17, 6.6f, shade);
            fold(c, 11, -56, 25, -17.4f, 6, shade);
            // One orange cloth sewn along the foot.
            fill(lit(0xfffa7945, .62f));
            begin(-46 - w, -18.6f);
            q.quadTo(-36, -13 - 5 * w, -28, -17.2f);
            q.quadTo(-19, -12.4f - 5 * w, -4.6f, -16.4f);
            q.lineTo(-4.6f, -19.2f);
            q.quadTo(-19, -15.4f - 5 * w, -28, -20);
            q.quadTo(-35, -16.4f - 5 * w, -44 - w, -21.2f);
            end(c);
            line(c, -2.2f, -92, 56, -13.6f, .6f, by(0xb0644852, 0xb09aa0d8));
            sheet(c, 1, -60, -36, 62, 5);
            c.restore();
        }
    }

    /** The bottle has come back, the message has not. A small fish has come to see for itself. */
    private static final class Bottle extends Vista {
        private Shader swell;
        Bottle(Ui u) { super(u, Hour.LAGOON, Hour.DEEP); }
        @Override float[] close() { return new float[]{4, 130, 152}; }
        @Override void size(float half, float scale) {
            super.size(half, scale);
            swell = new LinearGradient(0, 144, 0, 206, new int[]{water & 0xffffff | by(0x34000000, 0x40000000), Ui.mix(water, deep, .3f) & 0xffffff | by(0x90000000, 0x98000000), deep & 0xffffff | 0xe0000000}, new float[]{0, .4f, 1}, CLAMP);
        }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 1) { glass(c); return; }
            if (sheet == 2) { cork(c); return; }
            if (sheet == 3) { fish(c); return; }
            sky(c, 92, 74, night ? 44 : 80, night ? 15 : 24);
            cloud(c, -74, 40, .95f);
            cloud(c, half - 14, 30, .62f);
            // The shore it has left: one island, too far to call.
            float x = tiny ? -44 : -half * .54f;
            int land = Ui.mix(hour.land, hour.haze, .24f);
            fill(land);
            begin(x - 38, 92.4f);
            q.cubicTo(x - 30, 90, x - 27, 82, x - 19, 79);
            q.cubicTo(x - 12, 77, x - 8, 72.4f, x - 1, 72);
            q.cubicTo(x + 9, 72, x + 10, 80, x + 19, 83);
            q.cubicTo(x + 28, 85, x + 30, 90, x + 44, 92.4f);
            end(c);
            fill(dim(land, by(26, 40) / 100f));
            shape(c, x - 3, 72.2f, x - 1, 80, x - 7, 84, x - 5, 92.4f, x - 38, 92.4f, x - 30, 88.6f, x - 24, 82, x - 19, 79, x - 11, 76.6f);
            shape(c, x + 15, 81.4f, x + 16, 86, x + 12, 88, x + 13, 92.4f, x + 1, 92.4f, x + 6, 86);
            sea(c, 92, 206, 74);
        }
        /** The outline, lying on its side with the neck to the right; in is the thickness left out. */
        private void outline(float in) {
            begin(-48 + in, -12);
            q.quadTo(-48 + in, -20 + in, -39, -20 + in);
            q.lineTo(9, -20 + in);
            q.cubicTo(27, -20 + in, 27, -7.6f + in * .8f, 40, -7.2f + in * .8f);
            q.lineTo(58, -6.6f + in * .8f);
            q.lineTo(58, 6.6f - in * .8f);
            q.lineTo(40, 7.2f - in * .8f);
            q.cubicTo(27, 7.6f - in * .8f, 27, 20 - in, 9, 20 - in);
            q.lineTo(-39, 20 - in);
            q.quadTo(-48 + in, 20 - in, -48 + in, 12);
            q.close();
        }
        private void glass(Canvas c) {
            int edge = by(0xff17766c, 0xffa4f0e0);
            // The wall of the glass is dark where we look through more of it.
            outline(0);
            fill(edge & 0xffffff | by(0xc8000000, 0xe0000000));
            c.drawPath(q, p);
            outline(2.6f);
            shader(new LinearGradient(0, -18, 0, 18, new int[]{by(0xffd6f6e4, 0xff9adcd4), by(0xffa6e2cf, 0xff62b2b4), by(0xff5dbcae, 0xff3f8f9c)}, new float[]{0, .45f, 1}, CLAMP));
            p.setAlpha(by(212, 226));
            c.drawPath(q, p);
            // Through it, the horizon comes bent and upside down.
            c.save();
            c.clipPath(q);
            fill(by(0x5cffd493, 0x4488a890));
            begin(-46, 4);
            q.cubicTo(-26, 12, 4, 13, 26, 3);
            q.quadTo(34, 0, 40, 1);
            q.lineTo(40, 5);
            q.cubicTo(26, 7, 22, 18, 6, 18);
            q.lineTo(-46, 18);
            end(c);
            fill(edge & 0xffffff | 0x30000000);
            begin(-46, -18);
            q.lineTo(6, -18);
            q.cubicTo(24, -17, 25, -6, 40, -5);
            q.lineTo(40, -2);
            q.cubicTo(20, -4, 20, -10, 4, -11);
            q.lineTo(-46, -11);
            end(c);
            // The bottom is pushed in, as in every wine bottle.
            fill(edge & 0xffffff | 0x70000000);
            begin(-48, -14);
            q.cubicTo(-44, -7, -33, -4, -33, 0);
            q.cubicTo(-33, 4, -44, 7, -48, 14);
            end(c);
            fill(by(0x88f4fff0, 0x50d0fff4));
            begin(-46, -9);
            q.cubicTo(-42, -5, -35.4f, -3, -35, 0);
            q.quadTo(-40, -3, -46, -4);
            end(c);
            // Only the ribbon that held the paper is left, still curled around nothing.
            int red = lit(0xffef5a3e, .8f), back = dim(red, .4f);
            c.drawOval(-8, 13.6f, 17, 17.6f, tint(0x50103c48));
            begin(-3, 3);
            q.cubicTo(-7.4f, 4, -7.4f, 16, -2.4f, 16);
            q.lineTo(1.6f, 15.4f);
            q.cubicTo(-2.4f, 14, -2, 5, 1, 4);
            fill(back);
            end(c);
            begin(1, 4);
            q.cubicTo(6.4f, 2.4f, 9.6f, 13, 4, 16.4f);
            q.lineTo(-2.4f, 16);
            q.cubicTo(4, 13, 3, 5, -3, 3);
            q.quadTo(-1, 2.6f, 1, 4);
            fill(red);
            end(c);
            begin(3, 15.8f);
            q.cubicTo(8, 12, 12, 17, 18, 12.6f);
            q.lineTo(16.6f, 16.4f);
            q.lineTo(20, 16.8f);
            q.cubicTo(13, 20.6f, 9, 15.6f, 4, 17.4f);
            fill(red);
            end(c);
            c.restore();
            // Shoulders, neck and lip.
            fill(edge);
            c.drawRoundRect(53.4f, -9, 60.6f, 9, 2.6f, 2.6f, p);
            fill(by(0xff0f5a5c, 0xff3c8a92));
            c.drawOval(58, -7.6f, 62, 7.6f, p);
            fill(by(0xff0a3c48, 0xff10344a));
            c.drawOval(58.9f, -5.4f, 61.3f, 5.4f, p);
            // Light from above right: one long window, and its echo below.
            fill(0xf2ffffff);
            begin(-38, -15.4f);
            q.lineTo(6, -15.4f);
            q.cubicTo(13, -15, 17, -12, 19.4f, -8.6f);
            q.cubicTo(14, -11, 10, -11.6f, 4, -11.6f);
            q.lineTo(-36, -11.6f);
            q.quadTo(-39.4f, -13, -38, -15.4f);
            end(c);
            c.drawRoundRect(33, -4.4f, 50, -2.6f, .9f, .9f, p);
            c.drawRoundRect(54.8f, -6.8f, 56.6f, -1, .8f, .8f, p);
            fill(by(0x90ffe9b8, 0x70c8fff0));
            begin(-40, 16);
            q.lineTo(4, 16);
            q.cubicTo(14, 15.6f, 19, 11, 22, 7);
            q.cubicTo(20, 13, 15, 17.4f, 6, 17.6f);
            q.lineTo(-39, 17.6f);
            end(c);
        }
        private Paint tint(int color) { fill(color); return p; }
        private void cork(Canvas c) {
            int side = lit(0xffd79a5e, .5f);
            fill(side);
            begin(-7.6f, -4.6f);
            q.lineTo(6.6f, -5.6f);
            q.lineTo(6.6f, 5.6f);
            q.lineTo(-7.6f, 4.6f);
            q.quadTo(-10, 0, -7.6f, -4.6f);
            end(c);
            fill(dim(side, .4f));
            begin(-8.6f, 1);
            q.lineTo(6.6f, 1.6f);
            q.lineTo(6.6f, 5.6f);
            q.lineTo(-7.6f, 4.6f);
            end(c);
            fill(lit(0xfff6cc98, .5f));
            c.drawOval(4.2f, -5.6f, 9, 5.6f, p);
            fill(dim(side, .5f));
            c.drawOval(-4, -2.4f, -2, -1.2f, p);
            c.drawOval(.4f, -1, 1.8f, .2f, p);
            c.drawCircle(6.6f, 1.4f, .7f, p);
        }
        /** Swimming to the left, a little below the surface. */
        private void fish(Canvas c) {
            int body = by(0xffff8a48, 0xffff9a6c);
            fill(dim(body, .28f));
            begin(7, 0);
            q.cubicTo(11, -2, 13, -6, 16.4f, -5.6f);
            q.quadTo(14, 0, 16, 5.4f);
            q.cubicTo(12.6f, 5, 11, 2, 7, 0);
            end(c);
            begin(-1, -5);
            q.cubicTo(1, -9, 5, -8.6f, 6.6f, -7.4f);
            q.quadTo(5, -5, 5, -3);
            end(c);
            fill(body);
            begin(-10, .6f);
            q.cubicTo(-6, -6.4f, 3, -6.6f, 9.4f, 0);
            q.cubicTo(3, 6, -6, 5.6f, -10, .6f);
            end(c);
            fill(by(0xffffe4b8, 0xffffd8bc));
            begin(-9.4f, 1.2f);
            q.cubicTo(-4, 3.4f, 3, 3.4f, 9, .4f);
            q.cubicTo(3, 6, -6, 5.6f, -9.4f, 1.2f);
            end(c);
            begin(-2.6f, -4.6f);
            q.quadTo(-.4f, 0, -2.4f, 4.4f);
            trace(c, 1.1f, 0xc8fff6e6);
            fill(0xffffffff);
            c.drawCircle(-5.6f, -1, 1.7f, p);
            fill(fore);
            c.drawCircle(-6, -1.2f, .95f, p);
        }
        private float crest(float x, float t) { return 150 + 3.2f * sin(x * .031f + t * 1.05f) + 1.5f * sin(x * .071f - t * .8f); }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 92, 50, 74);
            float dip = 13 * shake(touch, 1.5f), y = crest(0, t) - 17 + dip, tilt = -17 + 3.4f * sin(t * 1.05f + .6f) + 15 * shake(touch, 1.5f);
            c.save();
            c.translate(-6, y);
            c.rotate(tilt);
            c.scale(1.25f, 1.25f);
            sheet(c, 1, -50, -22, 64, 22);
            c.restore();
            // It looks into the neck, and swims off for a moment when the bottle jumps.
            c.save();
            c.translate((tiny ? 58 : 90) + 2.4f * sin(t * .8f) + 26 * swell(touch), 167 + 1.6f * sin(t * 1.3f));
            c.rotate(24 + 3 * sin(t * 1.7f));
            c.scale(1.12f, 1.12f);
            sheet(c, 3, -12, -10, 18, 8);
            c.restore();
            float cx = 124, cy = crest(cx, t) - 2 - 24 * swell(Math.min(1, touch * 1.7f));
            c.save();
            c.translate(cx, cy);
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
            for (int i = 0; i < 8; i++) {
                float f = sin(t * 1.05f + i * 1.7f), x = i < 3 ? -58 + i * 33 + 3 * f : -half + i * 83 % (half * 2), wy = i < 3 ? crest(x + 12, t) + .4f : 162 + i * 13 % 34;
                fill(i < 3 ? by(0xfffffbea, 0xffc4f4ec) : by(0xffb4ecd8, 0xff5fa8b0));
                p.setAlpha((int) ((i < 3 ? 205 : 80) + 40 * f));
                wave(c, x, wy, 22 + 5 * f + i % 3 * 6, 1.6f);
            }
        }
    }

    /** The gate of the harbor, closed. The lamp is on: somebody has the key, and the cat knows it. */
    private static final class Gate extends Vista {
        private final Shader glow;
        Gate(Ui u) {
            super(u, Hour.NOON, Hour.DUSK);
            glow = new RadialGradient(0, 0, 46, new int[]{by(0x9cfff0b8, 0xccffd98a), by(0x38ffd98a, 0x55ffb35c), 0x00ffb050}, new float[]{0, .4f, 1}, CLAMP);
        }
        @Override float[] close() { return new float[]{0, 120, 136}; }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 0) {
                sky(c, 112, 20, night ? 66 : 84, night ? 9 : 12);
                hills(c, 112, .7f, 1);
                sea(c, 112, 180, 20);
                return;
            }
            if (sheet == 2) { iron(c); return; }
            if (sheet == 3) { lock(c); return; }
            float l = -half - 14, r = half + 14;
            int wall = lit(0xfff0a06c, .20f), base = lit(0xffd08a76, .12f), cap = lit(0xffd9583e, .24f);
            // Wall with the opening left out.
            q.rewind();
            q.setFillType(android.graphics.Path.FillType.EVEN_ODD);
            q.moveTo(l, 30);
            q.lineTo(-64, 30);
            q.cubicTo(-52, 30, -46, 12, 0, 12);
            q.cubicTo(46, 12, 52, 30, 64, 30);
            q.lineTo(r, 30);
            q.lineTo(r, 174);
            q.lineTo(l, 174);
            q.close();
            arch(43);
            shader(new LinearGradient(l, 0, r, 0, new int[]{Ui.mix(wall, by(0xffb8506a, 0xff141a44), .30f), wall, lit(0xffffc08a, .24f)}, new float[]{0, .5f, 1}, CLAMP));
            c.drawPath(q, p);
            q.setFillType(android.graphics.Path.FillType.WINDING);
            // Where the plaster has gone there are bricks.
            if (!tiny) {
                bare(c, -half + 30, 112, 1);
                bare(c, 102, 128, .8f);
            }
            stones(c, l, 148, -55, 174, 8.8f, base);
            stones(c, 55, 148, r, 174, 8.8f, base);
            fill(0x44501848);
            c.drawRect(l, 147, -55, 148.6f, p);
            c.drawRect(55, 147, r, 148.6f, p);
            coping(c, cap);
            surround(c);
            // Ground, with the light of the arch and the shadow of the bars coming towards us.
            shader(new LinearGradient(0, 172, 0, 208, lit(0xffeab890, .16f), lit(0xffc08478, .08f), CLAMP));
            c.drawRect(l, 172, r, 214, p);
            for (int row = 0; row < 3; row++) {
                float y = 178.6f + row * (8 + row * 3);
                fill(0x26602048);
                c.drawRect(l, y, r, y + .9f, p);
                for (int i = -5; i < 6; i++) {
                    float x = (i + row % 2 * .5f) * (38 + row * 12);
                    c.drawRect(x, y, x + 1, y + 8 + row * 3, p);
                }
            }
            fill(by(0x70fff4cc, 0x30ffe0b0));
            shape(c, -43, 172, 43, 172, 60, 214, -88, 214);
            for (int i = 0; i < 7; i++) {
                float x = -36 + i * 12;
                fill(by(0x5c5a2458, 0x70080a24));
                shape(c, x - .9f, 172, x + 1.1f, 172, x * 1.72f - 12, 214, x * 1.72f - 16.4f, 214);
            }
            if (!tiny) bougainvillea(c);
            cat(c);
            // Lamp on its bracket.
            fill(0x40501848);
            begin(-99, 60);
            q.lineTo(-95, 58);
            q.lineTo(-95, 82);
            q.lineTo(-99, 84);
            end(c);
            fill(fore);
            c.drawRoundRect(-97.6f, 54, -94, 78, 1.4f, 1.4f, p);
            begin(-95, 58);
            q.cubicTo(-88, 52, -78, 51, -77, 60.6f);
            trace(c, 2.2f, fore);
            begin(-95, 74);
            q.cubicTo(-86, 73, -83, 64, -88, 61);
            q.cubicTo(-92, 59, -93, 65, -89, 65.4f);
            trace(c, 1.3f, fore);
            lantern(c, -77, 87.6f, 1.16f, .6f);
        }
        private void bare(Canvas c, float x, float y, float s) {
            fill(lit(0xffffc79a, .24f));
            begin(x - 14 * s, y + 1);
            q.quadTo(x - 13 * s, y - 9 * s, x - 2 * s, y - 8 * s);
            q.quadTo(x + 13 * s, y - 11 * s, x + 15 * s, y);
            q.quadTo(x + 19 * s, y + 10 * s, x + 6 * s, y + 9 * s);
            q.quadTo(x - 13 * s, y + 13 * s, x - 14 * s, y + 1);
            q.close();
            c.drawPath(q, p);

            c.save();
            c.clipPath(q);
            fill(lit(0xffc8745a, .12f));
            c.drawRect(x - 20 * s, y - 12 * s, x + 20 * s, y + 14 * s, p);
            for (int row = 0; row < 5; row++) for (int i = 0; i < 4; i++) {
                float bx = x - 20 * s + i * 11 * s + row % 2 * 5 * s, h = y - 11 * s + row * 5 * s;
                fill(lit((i + row) % 3 == 0 ? 0xffb9604e : 0xffd98866, .12f));
                c.drawRoundRect(bx, h, bx + 10 * s, h + 4 * s, .8f, .8f, p);
            }
            c.restore();
        }
        /** Round tiles along the top; they climb over the arch. */
        private float top(float x) {
            float k = Math.max(0, 1 - Math.abs(x) / 64);
            return 30 - 18 * k * k * (3 - 2 * k) / Math.max(1, .92f + .08f * k);
        }
        private void coping(Canvas c, int cap) {
            fill(0x50501848);
            begin(-half - 14, 36);
            for (float x = -half - 14; x < half + 22; x += 8) q.lineTo(x, top(x) + 6.4f);
            for (float x = half + 18; x > -half - 22; x -= 8) q.lineTo(x, top(x));
            end(c);
            int n = (int) (half / 7.6f) + 2;
            for (int i = -n; i <= n; i++) {
                float x = i * 7.6f, y = top(x);
                fill(i % 3 == 0 ? cap : i % 2 == 0 ? Ui.mix(cap, 0xffffb088, night ? .10f : .22f) : dim(cap, .1f));
                begin(x - 4.2f, y + 3);
                q.lineTo(x - 3.4f, y - 4);
                q.quadTo(x, y - 8.4f, x + 3.4f, y - 4);
                q.lineTo(x + 4.2f, y + 3);
                q.quadTo(x, y + 1, x - 4.2f, y + 3);
                end(c);
                fill(dim(cap, .46f));
                begin(x - 4.2f, y + 3);
                q.quadTo(x, y - 1.6f, x + 4.2f, y + 3);
                q.quadTo(x, y + 1.6f, x - 4.2f, y + 3);
                end(c);
                line(c, x + 1.4f, y - 5.6f, x + 1.9f, y - .4f, .8f, by(0x80ffe0c0, 0x40c8c0ff));
            }
        }
        /** Dressed stones around the arch, each with its own joint. */
        private void surround(Canvas c) {
            int[] tones = {lit(0xfffff4dc, .3f), lit(0xfff6dfc0, .26f), lit(0xffffeacc, .28f)};
            int joint = dim(tones[1], .34f);
            for (int side = -1; side < 2; side += 2) for (int i = 0; i < 6; i++) {
                float y = 88 + i * 14.4f, wide = i % 2 == 0 ? 15 : 10.6f;
                fill(joint);
                c.drawRect(side < 0 ? -43 - wide - .4f : 43, y - .4f, side < 0 ? -43 : 43.4f + wide, y + 14.6f, p);
                fill(tones[(i + side + 3) % 3]);
                c.drawRoundRect(side < 0 ? -43 - wide : 43, y + .4f, side < 0 ? -43 : 43 + wide, y + 13.6f, 1, 1, p);
            }
            for (int i = 0; i < 9; i++) {
                double a = Math.PI + (i + .05) * Math.PI / 9, b = Math.PI + (i + .95) * Math.PI / 9;
                float out = i == 4 ? 62 : i % 2 == 0 ? 57.6f : 54, in = i == 4 ? 40.6f : 43;
                fill(i == 4 ? lit(0xfffffaea, .4f) : tones[i % 3]);
                shape(c, in * (float) Math.cos(a), 88 + in * (float) Math.sin(a), out * (float) Math.cos(a), 88 + out * (float) Math.sin(a),
                        out * (float) Math.cos(b), 88 + out * (float) Math.sin(b), in * (float) Math.cos(b), 88 + in * (float) Math.sin(b));
            }
            // How thick the wall is: lit inside on the left, in the shade on the right.
            fill(lit(0xfffff8e4, .4f));
            begin(-43, 172);
            q.lineTo(-43, 88);
            q.arcTo(-43, 45, 43, 131, 180, 70, false);
            q.cubicTo(-32, 52, -37.6f, 70, -37.6f, 90);
            q.lineTo(-37.6f, 172);
            end(c);
            fill(dim(tones[1], .42f));
            begin(43, 172);
            q.lineTo(43, 88);
            q.arcTo(-43, 45, 43, 131, 0, -110, false);
            q.cubicTo(20, 48, 38, 62, 38, 90);
            q.lineTo(38, 172);
            end(c);
        }
        private void arch(float r) {
            q.moveTo(-r, 174);
            q.lineTo(-r, 88);
            q.arcTo(-r, 88 - r, r, 88 + r, 180, 180, false);
            q.lineTo(r, 174);
            q.close();
        }
        /** Over the wall from the garden behind: long branches, leaves, and flowers in bunches of three. */
        private void bougainvillea(Canvas c) {
            float r = half + 4;
            int dark = by(0xff2f6a58, 0xff1b3350), green = by(0xff5d9a68, 0xff34577a), pink = lit(0xffee4f8c, .34f), pale = lit(0xffff8db4, .40f), deep = lit(0xffb52a72, .24f);
            float[][] arms = {{r, 14, r - 40, 8, r - 72, 27}, {r, 24, r - 34, 24, r - 52, 62}, {r, 34, r - 20, 48, r - 24, 88}};
            for (float[] a : arms) {
                begin(a[0], a[1]);
                q.quadTo(a[2], a[3], a[4], a[5]);
                trace(c, 1.4f, dark);
            }
            for (int pass = 0; pass < 2; pass++) for (int k = 0; k < arms.length; k++) for (int i = 0; i < 9; i++) {
                float[] a = arms[k];
                float f = (i + pass * .5f) / 9f, g = 1 - f, x = g * g * a[0] + 2 * g * f * a[2] + f * f * a[4], y = g * g * a[1] + 2 * g * f * a[3] + f * f * a[5];
                float s = 1.25f - .5f * f, turn = i * 67 + k * 31 + pass * 40;
                x += 5 * g * sin(i * 2.3f + k);
                y += 6 * g * sin(i * 1.7f + k * 2);
                c.save();
                c.translate(x, y);
                c.rotate(turn);
                c.scale(s, s);
                if (pass == 0) {
                    for (int n = 0; n < 2; n++) {
                        fill(n == 0 ? dark : green);
                        begin(0, 0);
                        q.cubicTo(3, -5, 8, -5, 11, 0);
                        q.cubicTo(8, 3.4f, 3, 3.4f, 0, 0);
                        end(c);
                        c.rotate(128);
                    }
                } else for (int n = 0; n < 3; n++) {
                    fill(n == 0 ? deep : n == 1 ? pink : pale);
                    begin(0, 0);
                    q.cubicTo(-4.6f, -2.6f, -4, -7.4f, 0, -8.6f);
                    q.cubicTo(4, -7.4f, 4.6f, -2.6f, 0, 0);
                    end(c);
                    c.rotate(118);
                }
                c.restore();
            }
        }
        /** Sitting with its back to us, in front of the bars. */
        private void cat(Canvas c) {
            int coat = by(0xff2b2f58, 0xff121838), warm = by(0xffffb27c, 0xffd99a78);
            c.save();
            c.translate(tiny ? 20 : 24, tiny ? 177 : 184);
            if (tiny) c.scale(1.1f, 1.1f);
            fill(by(0x5c5a2458, 0x70080a24));
            begin(8, 0);
            q.cubicTo(0, 5, -22, 12, -30, 13);
            q.cubicTo(-34, 10, -20, 2, -9, -2);
            end(c);
            fill(coat);
            begin(-9.4f, -1);
            q.cubicTo(-11, -9, -7, -15, -5.4f, -19.6f);
            q.quadTo(-7.4f, -23, -6.8f, -26.4f);
            q.lineTo(-7.2f, -32);
            q.lineTo(-3.4f, -29.4f);
            q.quadTo(-.6f, -30.2f, 2, -29.4f);
            q.lineTo(5.8f, -32);
            q.lineTo(5.6f, -26.4f);
            q.quadTo(6.2f, -23, 4.4f, -19.6f);
            q.cubicTo(6.6f, -15, 10.4f, -9, 8.8f, -1);
            q.quadTo(0, 2.4f, -9.4f, -1);
            end(c);
            begin(6, -1.4f);
            q.cubicTo(15, .6f, 20, -2, 18.6f, -6.4f);
            q.cubicTo(17.6f, -9.4f, 14.6f, -8.6f, 15.4f, -6.2f);
            trace(c, 3, coat);
            if (night) {
                // The moon beyond the bars draws the head, the shoulder and the tail.
                begin(-9, -3);
                q.cubicTo(-10.4f, -9.6f, -6.6f, -15, -5, -19.6f);
                q.quadTo(-6.9f, -23, -6.3f, -26.4f);
                q.lineTo(-6.7f, -31);
                q.lineTo(-3.4f, -28.9f);
                q.quadTo(-.6f, -29.7f, 2, -28.9f);
                q.lineTo(5.3f, -31);
                q.moveTo(9, -.8f);
                q.cubicTo(15, -.2f, 18.4f, -2.6f, 17.6f, -6.2f);
                trace(c, tiny ? 1.5f : .9f, 0xffa9b4ea);
            }
            // The sun is in front of it, high on the right.
            begin(5.6f, -31);
            q.lineTo(5.4f, -26.4f);
            q.quadTo(6, -23, 4.2f, -19.6f);
            q.cubicTo(6.4f, -15, 10, -9, 8.6f, -2.4f);
            trace(c, night && tiny ? 1.5f : .9f, warm);
            line(c, -5.2f, -20, 4, -20, tiny ? 2.2f : 1.5f, lit(0xffe9503e, .8f));
            c.restore();
        }
        private void iron(Canvas c) {
            int warm = by(0xffffb27c, 0xffc98a78);
            // Fixed fan over the leaves.
            for (int i = 1; i < 8; i++) {
                double a = Math.PI + i * Math.PI / 8;
                line(c, 12 * (float) Math.cos(a), 88 + 12 * (float) Math.sin(a), 39 * (float) Math.cos(a), 88 + 39 * (float) Math.sin(a), 1.7f, fore);
            }
            begin(-12, 88);
            q.arcTo(-12, 76, 12, 100, 180, 180, true);
            trace(c, 2, fore);
            begin(-27, 88);
            q.arcTo(-27, 61, 27, 115, 180, 180, true);
            trace(c, 1.4f, fore);
            begin(-39.4f, 90);
            q.arcTo(-39.4f, 50.6f, 39.4f, 129.4f, 180, 180, true);
            trace(c, 2.4f, fore);
            // Two leaves: bars, rails, and one wave of scrolls between the rails.
            for (int side = -1; side < 2; side += 2) {
                for (int i = 0; i < 3; i++) {
                    float x = side * (12 + i * 9);
                    line(c, x, 90, x, 171, 1.9f, fore);
                    line(c, x + .7f, 92, x + .7f, 170, .5f, warm);
                    fill(fore);
                    c.drawCircle(x, 148, 1.9f, p);
                }
                line(c, side * 2.6f, 89, side * 2.6f, 172, 3, fore);
                line(c, side * 38.4f, 89, side * 38.4f, 172, 2.6f, fore);
                begin(side * 5, 122.6f);
                q.cubicTo(side * 8, 109, side * 22, 108, side * 21.6f, 116);
                q.cubicTo(side * 21.4f, 120.4f, side * 15.6f, 120, side * 16.6f, 116.4f);
                trace(c, 1.8f, fore);
                begin(side * 21.6f, 116);
                q.cubicTo(side * 22, 124, side * 34, 124, side * 34.6f, 116.6f);
                q.cubicTo(side * 34.8f, 111.6f, side * 28.6f, 111.8f, side * 29.4f, 116);
                trace(c, 1.8f, fore);
            }
            line(c, 3.6f, 90, 3.6f, 171, .6f, warm);
            for (float y : new float[]{88.6f, 107.6f, 124.6f, 166}) {
                line(c, -40, y, 40, y, 2.6f, fore);
                line(c, -39, y - .9f, 39, y - .9f, .5f, warm);
            }
        }
        private void lock(Canvas c) {
            begin(-5, 2);
            q.lineTo(-5, -3);
            q.cubicTo(-5, -9.6f, 5, -9.6f, 5, -3);
            q.lineTo(5, 2);
            trace(c, 2.8f, by(0xff7c88b0, 0xff6a70a0));
            begin(3.6f, -5.4f);
            q.quadTo(5, -4.4f, 5, -2);
            q.lineTo(5, 1);
            trace(c, 1, by(0xffffffff, 0xffd8dcff));
            fill(lit(0xffb8662c, .4f));
            c.drawRoundRect(-9.6f, .6f, 9.6f, 17.4f, 3.4f, 3.4f, p);
            shader(new LinearGradient(-9, 0, 9, 14, new int[]{lit(0xfff0a63e, .5f), lit(0xffffd272, .62f), lit(0xffffecae, .7f)}, null, CLAMP));
            c.drawRoundRect(-9.6f, 0, 9.6f, 15.6f, 3.2f, 3.2f, p);
            fill(fore);
            c.drawCircle(0, 6.6f, 2.2f, p);
            shape(c, -.9f, 7, .9f, 7, 1.7f, 12, -1.7f, 12);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 112, 54, 20);
            // Two boats inside, out of reach.
            for (int i = 0; i < 2; i++) {
                float x = -21 + i * 41, y = 136 + i * 8 + .7f * sin(t * 1.2f + i), tall = 40 + i * 9;
                fill(fore);
                p.setAlpha(60);
                wave(c, x - 13, y + 2.4f, 27, 2.6f);
                c.save();
                c.translate(x, y);
                c.rotate(1.8f * sin(t * .95f + i * 2));
                begin(-11, -4);
                q.lineTo(0, -tall + 1);
                q.lineTo(11, -4);
                trace(c, .5f, by(0x90604358, 0x909aa0d8));
                line(c, 0, -tall, 0, 0, 1.3f, lit(0xffa8674a, .3f));
                line(c, -10, -9, 0, -8, 2.6f, lit(0xfffff4dc, .5f));
                fill(i == 0 ? by(0xff234a86, 0xff1c2a60) : lit(0xffe8553c, .3f));
                begin(-14, -5);
                q.quadTo(0, -3, 15, -6.4f);
                q.quadTo(13, 0, 9, 2.4f);
                q.lineTo(-10, 2.4f);
                q.quadTo(-13, 0, -14, -5);
                end(c);
                begin(-14, -5);
                q.quadTo(0, -3, 15, -6.4f);
                trace(c, 1, lit(0xfffff4dc, .5f));
                c.restore();
            }
            float rattle = 1.5f * shake(touch, 6);
            c.save();
            c.translate(rattle, 0);
            sheet(c, 2, -44, 44, 45, 175);
            c.restore();
            sheet(c, 1);
            c.save();
            c.translate(rattle, 126);
            c.rotate(1.6f * sin(t * 1.1f) + 26 * shake(touch, 2.5f));
            sheet(c, 3, -11, -11, 11, 18);
            c.restore();
            c.save();
            c.translate(-77, 78);
            shader(glow);
            p.setAlpha(Math.min(255, (int) (190 + 18 * sin(t * 2.3f) + 9 * sin(t * 5.1f) + 60 * swell(touch))));
            c.drawCircle(0, 0, 46, p);
            // A moth, around the glass and never in front of the roof of the lamp.
            float a = t * 1.9f + .5f, beat = .55f + .45f * Math.abs(sin(t * 11 + 1));
            c.translate(21 * sin(a), 8 + 9 * sin(a * 1.7f + 1));
            c.rotate(24 * sin(a * .8f + .6f));
            for (int side = -1; side < 2; side += 2) {
                float w = side * beat;
                fill(by(0xfffff3cf, 0xffffe9bc));
                begin(0, -.8f);
                q.cubicTo(1.4f * w, -3.6f, 4.6f * w, -3.8f, 4.8f * w, -1.8f);
                q.cubicTo(4.8f * w, -.2f, 2.4f * w, .6f, 0, .7f);
                end(c);
                fill(by(0xfff0cf96, 0xffd9b486));
                begin(0, .2f);
                q.cubicTo(1.6f * w, .2f, 3.4f * w, .8f, 3 * w, 2.1f);
                q.cubicTo(2.4f * w, 3, .8f * w, 2.4f, 0, 1.4f);
                end(c);
            }
            fill(by(0xff8a5a3c, 0xff6a4648));
            c.drawOval(-.6f, -1.6f, .6f, 2, p);
            c.restore();
        }
    }

    /** The sand decides how long, and a snail is walking past. A touch turns the glass over. */
    private static final class Hourglass extends Vista {
        private final Shader glass, sand;
        /** How much is still above at the moment from, and whether the last turn has been seen. */
        private float above = .74f, from, seen = 1, before = .74f;
        Hourglass(Ui u) {
            super(u, Hour.AMBER, Hour.EMBER);
            glass = new LinearGradient(-26, 0, 26, 0, new int[]{by(0x96fff6e0, 0x66c4d0ff), by(0x30ffffff, 0x1cc4d0ff), by(0x10ffffff, 0x10c4d0ff), by(0x74fff6e0, 0x50ffd9b0)}, new float[]{0, .28f, .72f, 1}, CLAMP);
            sand = new LinearGradient(-23, 0, 23, 0, new int[]{lit(0xffc4502f, .5f), lit(0xffee8038, .6f), lit(0xffffb95e, .7f), lit(0xffffdf96, .76f)}, new float[]{0, .34f, .78f, 1}, CLAMP);
        }
        @Override float[] close() { return new float[]{0, 101, 146}; }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 1) { frame(c); return; }
            sky(c, 122, night ? tiny ? 56 : 78 : 0, night ? tiny ? 52 : 44 : 88, night ? 15 : 52);
            if (!tiny) {
                cloud(c, -half + 46, 56, .8f);
                cloud(c, half - 30, 38, .66f);
            }
            hills(c, 122, .95f, 1);
            sea(c, 122, 190, night ? 78 : 0);
            float l = -half - 14, r = half + 14;
            int top = lit(0xffffd9a4, .14f), face = lit(0xffd58a68, .08f);
            fill(top);
            c.drawRect(l, 157, r, 172, p);
            fill(by(0x90fff2cc, 0x50ffd0b0));
            c.drawRect(l, 157, r, 158.2f, p);
            stones(c, l, 178, r, 214, 12.4f, face);
            fill(Ui.mix(top, face, .5f));
            c.drawRect(l, 171.4f, r, 178, p);
            fill(by(0x70fff2cc, 0x40ffd0b0));
            c.drawRect(l, 171, r, 171.8f, p);
            fill(0x50401440);
            c.drawRect(l, 178, r, 180.8f, p);
            for (float x = l + 23; x < r; x += 58) {
                fill(dim(top, .3f));
                shape(c, x, 157, x + .7f, 157, x + x * .06f + .8f, 171.4f, x + x * .06f, 171.4f);
                c.drawRect(x + x * .06f, 171.4f, x + x * .06f + .8f, 178, p);
            }
            // The sun is behind: the frame leaves its shadow in front, and the glass a fan of light.
            fill(by(0x6a7a2a48, 0x700c0a28));
            shape(c, -39, 163, 39, 163, 60, 171.4f, -60, 171.4f);
            shape(c, -60, 171.4f, 60, 171.4f, 60, 178, -60, 178);
            if (!night) {
                fill(0xb8ffb450);
                begin(-19, 164.4f);
                q.lineTo(19, 164.4f);
                q.lineTo(31, 171.4f);
                q.lineTo(-31, 171.4f);
                end(c);
                fill(0xd8fff0b4);
                begin(-3, 164.4f);
                q.lineTo(5, 164.4f);
                q.quadTo(13, 168, 20, 171.4f);
                q.lineTo(-12, 171.4f);
                q.quadTo(-3, 168, -3, 164.4f);
                end(c);
            }
            if (!tiny) snail(c, 94, 169.4f);
        }
        /** Going the other way, without hurry. */
        private void snail(Canvas c, float x, float y) {
            int body = lit(0xffb4705c, .3f), shell = lit(0xffef7b48, .4f), dark = lit(0xff9c3a44, .24f), rim = lit(0xffffe0a4, .6f);
            c.save();
            c.translate(x, y);
            fill(by(0x6a7a2a48, 0x700c0a28));
            begin(-14, .4f);
            q.lineTo(15, 0);
            q.quadTo(24, 2, 22, 2.2f);
            q.lineTo(-6, 2.4f);
            end(c);
            // Where it has been.
            fill(by(0x88fff6d8, 0x55ffd9d0));
            begin(-13, .2f);
            q.quadTo(-30, -.6f, -half * .24f, .6f);
            q.quadTo(-30, 1.6f, -13, 1);
            end(c);
            fill(body);
            begin(-15, .8f);
            q.quadTo(-8, -3.4f, 4, -3);
            q.cubicTo(9, -3, 8.6f, -9.4f, 12, -10.4f);
            q.cubicTo(16, -11, 17, -7, 15.4f, -4);
            q.quadTo(14, .8f, 9, .8f);
            end(c);
            line(c, 13, -9.4f, 14.4f, -15.4f, .9f, body);
            line(c, 14.6f, -9, 18, -14, .9f, body);
            fill(fore);
            c.drawCircle(14.5f, -15.6f, 1.1f, p);
            c.drawCircle(18.2f, -14.2f, 1.1f, p);
            fill(dark);
            c.drawCircle(-1.4f, -8.4f, 8.4f, p);
            fill(shell);
            c.drawCircle(-.8f, -9, 7.4f, p);
            begin(5.6f, -5.6f);
            q.cubicTo(2, -.6f, -6.6f, -4, -5.4f, -10);
            q.cubicTo(-4.4f, -14.4f, 2.6f, -14, 2.6f, -9.4f);
            q.cubicTo(2.6f, -6, -2, -6.4f, -1.4f, -9);
            trace(c, 1.4f, dark);
            begin(-4, -15.6f);
            q.cubicTo(1, -17.6f, 6.6f, -14, 6.4f, -8.6f);
            trace(c, 1, rim);
            c.restore();
        }
        private void frame(Canvas c) {
            int wood = lit(0xff6e2f38, .22f), lip = lit(0xffb8593e, .3f), shine = lit(0xffffb878, .5f), dark = dim(wood, .4f);
            for (int side = -1; side < 2; side += 2) for (int end = -1; end < 2; end += 2) {
                // Half a turned column: foot, ring, belly, ring in the middle.
                c.save();
                c.translate(side * 32, 0);
                c.scale(1, end);
                fill(wood);
                begin(-3, 52);
                q.quadTo(-3.6f, 47, -1.8f, 45.4f);
                q.cubicTo(-1.8f, 40, -4, 34, -3.6f, 25);
                q.cubicTo(-3.4f, 16, -1.8f, 10, -1.6f, 5);
                q.lineTo(-1.6f, 0);
                q.lineTo(1.6f, 0);
                q.lineTo(1.6f, 5);
                q.cubicTo(1.8f, 10, 3.4f, 16, 3.6f, 25);
                q.cubicTo(4, 34, 1.8f, 40, 1.8f, 45.4f);
                q.quadTo(3.6f, 47, 3, 52);
                end(c);
                fill(dark);
                c.drawRoundRect(-3.4f, 43.6f, 3.4f, 46.4f, 1.3f, 1.3f, p);
                c.drawRoundRect(-3, 5, 3, 7.4f, 1.1f, 1.1f, p);
                c.drawRoundRect(-3.8f, -1.6f, 3.8f, 3.4f, 2.4f, 2.4f, p);
                fill(lip);
                begin(1, 42);
                q.cubicTo(1.6f, 37, 3, 32, 2.8f, 25);
                q.cubicTo(2.6f, 18, 1.4f, 13, 1, 9);
                q.cubicTo(1, 14, 1.4f, 20, 1.2f, 26);
                q.cubicTo(1.2f, 32, .6f, 37, 1, 42);
                end(c);
                fill(shine);
                c.drawRoundRect(1, 44.2f, 2.8f, 45.4f, .6f, .6f, p);
                c.drawRoundRect(1, .2f, 3, 1.6f, .6f, .6f, p);
                c.restore();
            }
            for (int side = -1; side < 2; side += 2) {
                float y = side * 58;
                // The collar that holds the glass, then the plate with its two mouldings.
                fill(dark);
                begin(-27, side * 53);
                q.quadTo(-26, side * 47.4f, -21, side * 46.6f);
                q.lineTo(21, side * 46.6f);
                q.quadTo(26, side * 47.4f, 27, side * 53);
                end(c);
                fill(wood);
                c.drawRoundRect(-39, y - 5.6f, 39, y + 5.6f, 2.4f, 2.4f, p);
                c.drawRoundRect(-42, y - 2.8f, 42, y + 2.8f, 2.6f, 2.6f, p);
                fill(lip);
                c.drawRoundRect(-40, y - 2, 41, y + .2f, 1, 1, p);
                fill(shine);
                c.drawRoundRect(-14, y - 1.9f, 40, y - .9f, .5f, .5f, p);
                c.drawRoundRect(4, y - 5.4f, 37.6f, y - 4.5f, .4f, .4f, p);
            }
        }
        /** Half of the glass at a distance from the neck, 0 to 1. */
        private static float wide(float f) {
            float open = sin(Math.max(0, Math.min(1, f * 1.36f)) * PI / 2);
            return 2 + 22.4f * (float) Math.pow(open, 1.7f) * (1 - .2f * (float) Math.pow(Math.max(0, f - .6f) / .4f, 2));
        }
        /** One side of the glass as a single curve, from one distance to another. */
        private void wall(float a, float b, float side, float x) {
            float step = (b - a) / 12;
            for (int i = 1; i < 12; i++) {
                float f = a + step * i, g = f + step;
                q.quadTo(x * wide(f), side * f * 47, x * (wide(f) + wide(g)) / 2, side * (f + g) * 23.5f);
            }
            q.lineTo(x * wide(b), side * b * 47);
        }
        /** Everything between two distances from the neck, up with side -1 and down with 1. peak lifts the middle. */
        private void body(float a, float b, float side, float peak) {
            q.rewind();
            q.moveTo(-wide(a), side * a * 47);
            wall(a, b, side, -1);
            if (peak != 0 && side < 0) q.quadTo(0, side * b * 47 + peak, wide(b), side * b * 47); else q.lineTo(wide(b), side * b * 47);
            wall(b, a, side, 1);
            if (peak != 0 && side > 0) q.quadTo(0, side * a * 47 - peak, -wide(a), side * a * 47);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 122, 34, night ? 78 : 0);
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
            // The surface that is sinking, seen from a little above.
            fill(lit(0xffffe6a8, .8f));
            begin(-wide(high), -high * 47);
            q.quadTo(0, -high * 47 + 5, wide(high), -high * 47);
            q.quadTo(0, -high * 47 + 1, -wide(high), -high * 47);
            end(c);
            if (touch >= 1 || turn >= 150) {
                float end = low * 47 - 6;
                fill(lit(0xffffd080, .7f));
                c.drawRect(-.75f, 0, .75f, end, p);
                for (int i = 0; i < 5; i++) {
                    float f = (t * 1.5f + i * .2f) % 1f;
                    c.drawCircle(i % 2 == 0 ? -1.1f : 1.1f, f * end, .8f, p);
                }
            }
            for (int side = -1; side < 2; side += 2) {
                body(0, 1, side, 0);
                trace(c, 1.5f, by(0xd8fffaf0, 0xa0c9d0ff));
                // The window in the glass: a blade, not a line.
                fill(by(0xc8ffffff, 0x80ffffff));
                begin(-wide(.84f) + 3.4f, side * 40);
                q.cubicTo(-wide(.7f) + 2.6f, side * 32, -wide(.5f) + 3, side * 22, -wide(.32f) + 3, side * 15.6f);
                q.cubicTo(-wide(.5f) + 6.4f, side * 23, -wide(.7f) + 6.4f, side * 32, -wide(.84f) + 6.4f, side * 40);
                end(c);
            }
            sheet(c, 1, -44, -66, 44, 66);
            c.restore();
        }
    }

    /** The waterline is at the gunwale, and the gull has brought one more photo. */
    private static final class Laden extends Vista {
        private Shader front;
        Laden(Ui u) { super(u, Hour.DAY, Hour.NIGHT); }
        @Override float[] close() { return new float[]{0, 113, 124}; }
        @Override void size(float half, float scale) {
            super.size(half, scale);
            front = new LinearGradient(0, 143, 0, 206, new int[]{Ui.mix(water, haze, .10f) & 0xffffff | 0xb4000000, Ui.mix(water, deep, .4f) & 0xffffff | 0xec000000, deep}, new float[]{0, .34f, 1}, CLAMP);
        }
        @Override void draw(Canvas c, int sheet) {
            switch (sheet) {
                case 0:
                    float x = tiny ? -40 : -104;
                    sky(c, 92, x, tiny ? 74 : night ? 44 : 40, night ? 14 : 18);
                    if (!tiny) {
                        cloud(c, 96, 44, 1.1f);
                        cloud(c, -half + 6, 72, .6f);
                    }
                    hills(c, 92, .9f, -1);
                    sea(c, 92, 206, x);
                    break;
                case 1: hull(c); break;
                case 2: first(c); break;
                case 3: second(c); break;
                case 5: photo(c, 11, 13.4f, 1); break;
                case 6: few(c); break;
                default: third(c);
            }
        }
        /** Upper edge of a gozzo: low in the middle, high at both ends. */
        private void sheer() {
            begin(-84, -15);
            q.cubicTo(-50, -2, 40, 0, 86, -19);
        }
        private void hull(Canvas c) {
            int white = lit(0xfffff8e8, .4f), blue = lit(0xff2b86ae, .2f), wood = lit(0xffc27a4c, .28f);
            // The rudder, and the post that rises at the bow.
            fill(dim(wood, .3f));
            shape(c, -84, -17, -89, -18, -90, 14, -80, 18, -76, 6);
            fill(wood);
            begin(82, -14);
            q.quadTo(86, -22, 87, -31);
            q.quadTo(90, -33, 92, -30);
            q.quadTo(92, -16, 82, 2);
            end(c);
            line(c, -87, -16.6f, -70, -21, 2, wood);
            shader(new LinearGradient(-84, 0, 86, 0, new int[]{white, white, dim(white, .34f)}, new float[]{0, .45f, 1}, CLAMP));
            sheer();
            q.cubicTo(84, 4, 74, 20, 50, 27);
            q.quadTo(0, 34, -52, 27);
            q.cubicTo(-74, 20, -82, 4, -84, -15);
            end(c);
            // Two planks, following the edge.
            for (int i = 0; i < 2; i++) {
                float k = 9 + i * 7;
                begin(-83 + i * 3, -14 + k);
                q.cubicTo(-50, -2 + k, 40, k, 84 - i * 3, -18 + k);
                trace(c, .8f, 0x3a402060);
            }
            fill(blue);
            sheer();
            q.lineTo(85.4f, -12.6f);
            q.cubicTo(40, 6.4f, -50, 4.4f, -83.2f, -8.6f);
            end(c);
            sheer();
            trace(c, 3.2f, wood);
            begin(-84, -16);
            q.cubicTo(-50, -3, 40, -1, 86, -20);
            trace(c, .9f, lit(0xffffd9a4, .5f));
            // An eye at the bow, so that it finds the way home.
            fill(lit(0xfffff8e8, .5f));
            begin(62, -4.6f);
            q.quadTo(68, -11, 76, -9.6f);
            q.quadTo(72, -3, 62, -4.6f);
            end(c);
            fill(fore);
            c.drawCircle(69.6f, -7.2f, 1.7f, p);
        }
        private void crate(Canvas c, float l, float t, float r, float b) {
            int plank = lit(0xffeab074, .3f), dark = lit(0xff9a5638, .16f), frame = lit(0xffcf8a54, .24f);
            fill(plank);
            c.drawRect(l, t, r, b, p);
            for (float y = t + 6.6f; y < b - 2; y += 6.4f) {
                fill(dark);
                c.drawRect(l, y, r, y + .8f, p);
                fill(0x30fff4d8);
                c.drawRect(l, y + .8f, r, y + 1.7f, p);
            }
            line(c, l + 4, b - 3, r - 4, t + 3, 4.2f, dark);
            line(c, l + 4, b - 3.8f, r - 4, t + 2.2f, 3, lit(0xfff6c48c, .3f));
            fill(frame);
            c.drawRect(l, t, r, t + 3.6f, p);
            c.drawRect(l, b - 3.6f, r, b, p);
            c.drawRect(l, t, l + 3.6f, b, p);
            c.drawRect(r - 3.6f, t, r, b, p);
            fill(0x70fff0cc);
            c.drawRect(l, t, r, t + .9f, p);
            c.drawRect(l, t, l + .9f, b, p);
            fill(0x38341450);
            c.drawRect(r - 3.6f, t + 3.6f, r, b, p);
            fill(dark);
            for (int i = 0; i < 4; i++) c.drawCircle(i % 2 == 0 ? l + 1.9f : r - 1.9f, i < 2 ? t + 1.9f : b - 1.9f, .6f, p);
        }
        private void trunk(Canvas c, float l, float t, float r, float b, int body, int strap) {
            float seam = t + (b - t) * .36f, k = (r - l) * .2f;
            fill(body);
            c.drawRoundRect(l, t, r, b, 3.6f, 3.6f, p);
            fill(Ui.mix(body, 0xffffffff, night ? .06f : .2f));
            begin(l, seam);
            q.lineTo(l, t + 3.6f);
            q.quadTo(l, t, l + 3.6f, t);
            q.lineTo(r - 3.6f, t);
            q.quadTo(r, t, r, t + 3.6f);
            q.lineTo(r, seam);
            end(c);
            fill(dim(body, .5f));
            c.drawRect(l, seam, r, seam + 1.1f, p);
            for (int i = 0; i < 2; i++) {
                float x = i == 0 ? l + k : r - k - 4.4f;
                fill(strap);
                c.drawRect(x, t, x + 4.4f, b, p);
                fill(dim(strap, .34f));
                c.drawRect(x + 3.3f, t, x + 4.4f, b, p);
                fill(lit(0xffffe6a4, .5f));
                c.drawRoundRect(x - .7f, seam + 2, x + 5.1f, seam + 6.4f, 1, 1, p);
                fill(dim(strap, .5f));
                c.drawRect(x + 1, seam + 3.4f, x + 3.4f, seam + 5, p);
            }
            // Corners, lock, and a sticker from the last journey.
            fill(lit(0xffffd98a, .4f));
            for (int i = 0; i < 4; i++) {
                float x = i % 2 == 0 ? l : r, y = i < 2 ? t : b, dx = i % 2 == 0 ? 5 : -5, dy = i < 2 ? 5 : -5;
                begin(x + dx * .1f, y + dy * .9f);
                q.quadTo(x, y, x + dx * .9f, y + dy * .1f);
                q.lineTo(x + dx * 1.1f, y + dy * .1f);
                q.quadTo(x + dx * .9f, y + dy * .9f, x + dx * .1f, y + dy * 1.1f);
                end(c);
            }
            c.drawRoundRect((l + r) / 2 - 3, seam - 1.6f, (l + r) / 2 + 3, seam + 5, 1, 1, p);
            fill(fore);
            c.drawCircle((l + r) / 2, seam + 2.2f, 1, p);
            fill(0x38341450);
            c.drawRoundRect(r - 3, t + 2, r, b - 2, 1.4f, 1.4f, p);
        }
        /** Dark where one thing rests on another. */
        private void rest(Canvas c, float l, float r, float y) {
            fill(by(0x58341450, 0x70080a24));
            shape(c, l, y, r + 5, y, r, y + 4.4f, l + 2, y + 2.4f);
        }
        private void put(Canvas c, float x, float y, float turn, float w, float h, int which) {
            c.save();
            c.translate(x, y);
            c.rotate(turn);
            photo(c, w, h, which);
            c.restore();
        }
        private void first(Canvas c) {
            put(c, 41, -20, 9, 34, 42, 3);
            put(c, -52, -18, -16, 26, 34, 0);
            crate(c, -54, -36, -12, 4);
            trunk(c, -13, -28, 35, 4, lit(0xff3f62ae, .2f), lit(0xffffb27c, .34f));
            crate(c, 36, -23, 63, 2);
            // Shadow of the floor above.
            rest(c, -34, 10, -36);
            fill(by(0x48341450, 0x60080a24));
            c.drawRect(-13, -36, -12, 4, p);
        }
        private void second(Canvas c) {
            put(c, 27, -17, 12, 40, 34, 0);
            put(c, -42, -18, -11, 30, 38, 2);
            trunk(c, -34, -24, 11, 0, lit(0xffea6243, .26f), lit(0xffffe6bc, .36f));
            rest(c, -27, -2, -24);
        }
        private void third(Canvas c) {
            // A reel of film, and one more photo.
            fill(fore);
            c.drawCircle(-15, -14.6f, 14.6f, p);
            fill(by(0xff8fa0cc, 0xff4c5c98));
            c.drawCircle(-15.4f, -15, 13, p);
            fill(by(0xff6578b4, 0xff36447c));
            c.drawCircle(-14.8f, -14.4f, 12.2f, p);
            fill(fore);
            for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * .4 - .5;
                c.drawCircle(-15 + 7.4f * (float) Math.cos(a), -14.6f + 7.4f * (float) Math.sin(a), 3.1f, p);
            }
            c.drawCircle(-15, -14.6f, 1.7f, p);
            put(c, 14, -15.6f, 7, 34, 28, 1);
        }
        /** For the small size: the same load, told with one trunk and two photos. */
        private void few(Canvas c) {
            put(c, -28, -28, -13, 36, 46, 2);
            put(c, 29, -26, 12, 40, 44, 0);
            trunk(c, -25, -39, 25, 4, lit(0xffea6243, .46f), lit(0xffffe6bc, .5f));
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 92, 46, tiny ? -40 : -104);
            float g = swell(touch), k = shake(touch, 2.4f), roll = 1.2f * sin(t * .95f) + 2.6f * k, y = 148 + .9f * sin(t * 1.2f) + 2.4f * g;
            c.save();
            c.translate(0, y);
            c.rotate(roll);
            if (tiny) {
                sheet(c, 6, -58, -62, 62, 6);
                gull(c, 0, -39 - 8 * g, 1.15f, sin(t * .6f) > -.3f ? 1 : -1, g * (.6f + .4f * sin(touch * 42)));
                c.scale(.66f, .72f);
            } else {
                c.save();
                c.translate(0, -5);
                sheet(c, 2, -74, -50, 70, 6);
                c.translate(-2, -35);
                c.rotate(1.1f * sin(t * .95f + .5f) + 3.2f * k);
                sheet(c, 3, -66, -46, 58, 6);
                c.translate(0, -24);
                c.rotate(1.3f * sin(t * .95f + 1) + 5 * k);
                c.save();
                c.translate(0, -7 * g);
                sheet(c, 4, -34, -40, 40, 6);
                float look = sin(t * .6f) > -.3f ? 1 : -1, high = -29.4f - 8 * g;
                gull(c, -15, high, .84f, look, g * (.6f + .4f * sin(touch * 42)));
                // In its bill, held by a corner.
                c.translate(-15 + look * 12.6f, high - 9.4f);
                c.rotate(look * (12 + 5 * sin(t * 1.6f) + 14 * k));
                sheet(c, 5, -8, -9, 8, 10);
                c.restore();
                c.restore();
            }
            sheet(c, 1, -92, -36, 94, 36);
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
                float f = sin(t * 1.2f + i * 1.7f), x = i < 5 ? -88 + i * 36 + 3 * f : -half + i * 83 % (half * 2), wy = i < 5 ? crest(x + 14, t, g) + .4f : 168 + i * 13 % 30;
                fill(i < 5 ? by(0xffffffff, 0xffc3ccff) : by(0xffc9eef6, 0xff5f78c0));
                p.setAlpha((int) ((i < 5 ? 215 : 90) + 40 * f));
                wave(c, x, wy, 26 + 5 * f + i % 3 * 5, 1.8f);
            }
            // Drops from the side.
            for (int i = 0; i < 4; i++) {
                float f = (t * .7f + i * .27f) % 1f;
                fill(by(0xffffffff, 0xffd9cdf0));
                p.setAlpha((int) (200 * (1 - f) * (.35f + .65f * g)));
                c.drawCircle((i % 2 == 0 ? -84 : 90) + (i - 1.5f) * 2 * f * 3, 143 - 16 * f + 24 * f * f, 1.3f, p);
            }
        }
        private float crest(float x, float t, float g) { return 147.5f + 1.7f * sin(x * .037f + t * 1.1f) + 1.1f * sin(x * .083f - t * .9f) + 1.4f * g * sin(x * .06f + t * 5); }
    }

    /** The music belongs to someone: there is a seal on the neck. A touch plays it here, and it stays here. */
    private static final class Mandolin extends Vista {
        /** From the nut to the bridge, and where the nut is. */
        private static final float SCALE = 105, NUT = -85;
        private final Shader top;
        Mandolin(Ui u) {
            super(u, Hour.LEMON, Hour.DEEP);
            top = new LinearGradient(-34, -20, 34, 30, new int[]{lit(0xffffe2a2, .5f), lit(0xfff9bd68, .42f), lit(0xffdd8344, .34f)}, new float[]{0, .5f, 1}, CLAMP);
        }
        @Override float[] close() { return new float[]{8, 98, 146}; }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 1) { body(c); return; }
            float r = half + 14, l = -r, x = tiny ? -40 : -88;
            sky(c, 118, x, night ? tiny ? 58 : 88 : 84, night ? 14 : 22);
            if (!tiny) cloud(c, half - 26, 74, .6f);
            hills(c, 118, .8f, -1);
            sea(c, 118, 180, x);
            int slab = lit(0xffffeccc, .12f), face = lit(0xffd8b08c, .08f), shade = by(0x5c5a3a5c, 0x74060f24);
            fill(slab);
            c.drawRect(l, 156, r, 171, p);
            fill(by(0xb0fffbe6, 0x5088d8d0));
            c.drawRect(l, 156, r, 157.2f, p);
            stones(c, l, 177, r, 214, 12.4f, face);
            fill(Ui.mix(slab, face, .5f));
            c.drawRect(l, 170.6f, r, 177, p);
            fill(0x482c1848);
            c.drawRect(l, 177, r, 179.6f, p);
            // Shadows go away from the sun, along the wall and up the pillar.
            fill(shade);
            begin(-22, 160);
            q.cubicTo(-10, 157, 20, 157, 54, 158);
            q.lineTo(54, 167);
            q.cubicTo(20, 168, -16, 168, -22, 160);
            end(c);
            shape(c, 96, 160, 148, 163, 148, 170.6f, 96, 170.6f);
            pillar(c, face, slab, shade);
            // The beam of the pergola, and the lemons over it.
            int wood = lit(0xff8d6a54, .12f);
            fill(wood);
            c.drawRect(l, 9, r, 19, p);
            fill(dim(wood, .4f));
            c.drawRect(l, 15.6f, r, 19, p);
            fill(by(0x80ffe9b4, 0x3088d8d0));
            c.drawRect(l, 9, r, 10, p);
            if (!tiny) {
                branch(c, -half + 8, 14, 1, 7);
                branch(c, half - 12, 15, -1, 5);
                lemon(c, -half + 26, 47, 11, 84);
                lemon(c, -half + 52, 56, 12, 98);
                lemon(c, -half + 77, 44, 10.4f, 76);
                lemon(c, half - 32, 47, 11, 96);
            } else {
                branch(c, -half - 2, 14, 1, 5);
                lemon(c, -half + 22, 46, 12, 92);
            }
            if (tiny) return;
            // One has fallen.
            fill(shade);
            begin(-70, 163);
            q.quadTo(-50, 160, -38, 164);
            q.quadTo(-46, 168.6f, -64, 167.6f);
            end(c);
            lemon(c, -62, 158.4f, 10.6f, 16);
        }
        private void pillar(Canvas c, int face, int slab, int shade) {
            stones(c, 55, 30, 95, 160, 13, Ui.mix(face, slab, .35f));
            fill(shade);
            shape(c, 80, 30, 95, 30, 95, 161, 84, 161);
            fill(by(0x70fffbe6, 0x4088d8d0));
            c.drawRect(55, 30, 57, 160, p);
            // Shadow of the head of the mandolin.
            fill(shade);
            begin(56, 58);
            q.lineTo(68, 50);
            q.lineTo(72, 58);
            q.lineTo(60, 82);
            q.lineTo(56, 90);
            end(c);
            fill(slab);
            c.drawRect(50, 18, 100, 28, p);
            fill(dim(slab, .3f));
            c.drawRect(52, 27.4f, 98, 31, p);
            c.drawRect(86, 18, 100, 28, p);
            fill(shade);
            c.drawRect(50, 19, 100, 22, p);
            fill(Ui.mix(slab, face, .45f));
            c.drawRect(51, 152, 99, 161, p);
            fill(dim(slab, .38f));
            c.drawRect(86, 152, 99, 161, p);
            fill(by(0x90fffbe6, 0x5088d8d0));
            c.drawRect(51, 152, 86, 153, p);
        }
        /** Leaves in pairs along a hanging branch; side 1 grows to the right. */
        private void branch(Canvas c, float x, float y, float side, int many) {
            begin(x - side * 24, y - 8);
            q.quadTo(x + side * 20, y + 4, x + side * many * 12, y + 10);
            trace(c, 2.2f, by(0xff6b5548, 0xff1a2a3c));
            for (int i = 0; i < many * 2; i++) {
                float f = i / (many * 2f), px = x + side * many * 12 * f, py = y - 3 + 13 * f;
                c.save();
                c.translate(px, py);
                c.rotate(side > 0 ? 40 + i * 47 % 70 : 140 - i * 47 % 70);
                float s = .85f + i * 5 % 4 * .12f;
                c.scale(s, s);
                fill(i % 3 == 0 ? by(0xff2f6e58, 0xff12384a) : by(0xff4a8f62, 0xff1f5560));
                begin(0, 0);
                q.cubicTo(6, -7, 17, -7, 24, 0);
                q.lineTo(0, 0);
                end(c);
                fill(i % 3 == 0 ? by(0xff4a8f62, 0xff1f5560) : by(0xff7fb86a, 0xff3a7a74));
                begin(0, 0);
                q.cubicTo(6, 6, 17, 6, 24, 0);
                q.lineTo(0, 0);
                end(c);
                c.restore();
            }
        }
        private void lemon(Canvas c, float x, float y, float s, float turn) {
            int skin = lit(0xffffd43e, .56f);
            c.save();
            c.translate(x, y);
            c.rotate(turn);
            c.scale(s / 10, s / 10);
            for (int k = 0; k < 2; k++) {
                // The whole fruit in shade, then the side towards the sun.
                begin(-13, 0);
                q.cubicTo(-9, -9.6f, 7, -10, 11.6f, -2.2f);
                q.quadTo(15, -1.4f, 15, 0);
                if (k == 0) {
                    q.quadTo(15, 1.6f, 11.6f, 2.4f);
                    q.cubicTo(7, 10, -9, 9.6f, -13, 0);
                    fill(Ui.mix(skin, by(0xffc4762a, 0xff0c3a50), .55f));
                } else {
                    q.cubicTo(8, 4.6f, -5, 6.4f, -13, 0);
                    fill(skin);
                }
                end(c);
            }
            fill(by(0xc0fffbd8, 0x70e0fff4));
            begin(-6, -5.6f);
            q.quadTo(-1, -8, 4, -6.4f);
            q.quadTo(-1, -5.4f, -6, -5.6f);
            end(c);
            c.restore();
        }
        /** The table of a Neapolitan mandolin, in from its edge. */
        private void table(float in) {
            begin(-4.8f, -46 + in * 1.6f);
            q.cubicTo(-9, -31 + in, -34 + in, -17 + in * .4f, -34 + in, 9);
            q.cubicTo(-34 + in, 27 - in * .4f, -19 + in * .5f, 39 - in, 0, 39 - in);
            q.cubicTo(19 - in * .5f, 39 - in, 34 - in, 27 - in * .4f, 34 - in, 9);
            q.cubicTo(34 - in, -17 + in * .4f, 9, -31 + in, 4.8f, -46 + in * 1.6f);
        }
        private void body(Canvas c) {
            int back = lit(0xff70303a, .2f), neck = lit(0xff5a2c3a, .18f), ivory = lit(0xfffff4dc, .5f), dark = by(0xff351a34, 0xff0a1c2c), brass = lit(0xffffd98a, .5f);
            // Head: four pegs on each side, and a carved end.
            for (int side = -1; side < 2; side += 2) for (int i = 0; i < 4; i++) {
                float y = NUT - 7 - i * 6.6f, x = side * (6.4f + i * .5f);
                line(c, x, y, x + side * 4.4f, y, 1.2f, brass);
                fill(side < 0 ? ivory : dim(ivory, .2f));
                c.drawRoundRect(x + side * 5.8f - 2.2f, y - 2.4f, x + side * 5.8f + 2.2f, y + 2.4f, 1.6f, 1.6f, p);
            }
            fill(dim(neck, .4f));
            shape(c, -3.6f, NUT, 4.8f, NUT, 6, -44, -4.8f, -44);
            fill(neck);
            begin(-3.8f, NUT + 2);
            q.quadTo(-6.6f, NUT - 4, -7.4f, NUT - 28);
            q.cubicTo(-7.6f, NUT - 34, -3.4f, NUT - 30, 0, NUT - 35);
            q.cubicTo(3.4f, NUT - 30, 7.6f, NUT - 34, 7.4f, NUT - 28);
            q.quadTo(6.6f, NUT - 4, 3.8f, NUT + 2);
            end(c);
            fill(by(0x58ffc890, 0x4088d8d0));
            begin(-3.8f, NUT + 2);
            q.quadTo(-6.6f, NUT - 4, -7.4f, NUT - 28);
            q.lineTo(-5.8f, NUT - 28);
            q.quadTo(-5, NUT - 6, -2.8f, NUT + 2);
            end(c);
            for (int side = -1; side < 2; side += 2) for (int i = 0; i < 4; i++) {
                fill(brass);
                c.drawCircle(side * (3.2f + i * .3f), NUT - 7 - i * 6.6f, 1.1f, p);
            }
            // The bowl shows on the side away from the sun, stave by stave.
            c.save();
            c.translate(4.4f, .8f);
            table(0);
            fill(back);
            end(c);
            c.restore();
            begin(33, -6);
            q.cubicTo(38.6f, 6, 37.6f, 24, 22, 34);
            trace(c, .8f, lit(0xffc9704c, .3f));
            // Table: dark edge, ivory binding, spruce.
            table(0);
            fill(dark);
            end(c);
            table(.9f);
            fill(ivory);
            end(c);
            table(2.5f);
            shader(top);
            end(c);
            for (int i = -4; i < 5; i++) {
                float x = i * 6.6f + (i & 1) * .8f, e = Math.abs(x) / 32;
                line(c, x, -26 + 34 * e * e, x, 34 - 14 * e * e, .5f, 0x24803020);
            }
            fill(by(0x70fff6d8, 0x4098e8dc));
            begin(-29.6f, 6);
            q.cubicTo(-29, -10, -14, -20, -9, -31);
            q.cubicTo(-12, -18, -24, -9, -25, 8);
            end(c);
            // Rosette and mouth.
            fill(dark);
            c.drawOval(-13.4f, -16.8f, 13.4f, 4.8f, p);
            fill(ivory);
            c.drawOval(-12.6f, -16, 12.6f, 4, p);
            for (int i = 0; i < 18; i++) {
                double a = i * Math.PI / 9;
                fill(i % 2 == 0 ? lit(0xffe0563e, .4f) : lit(0xff2f7f7c, .3f));
                c.drawCircle(11.2f * (float) Math.cos(a), -6 + 8.7f * (float) Math.sin(a), 1.05f, p);
            }
            fill(dark);
            c.drawOval(-9.8f, -13.4f, 9.8f, 1.4f, p);
            fill(by(0x70a85a48, 0x502f6f76));
            begin(-9, -3.6f);
            q.quadTo(0, -1.4f, 9, -3.6f);
            q.cubicTo(6, 3, -6, 3, -9, -3.6f);
            end(c);
            // Tortoiseshell where the plectrum strikes.
            fill(lit(0xff7a2f34, .2f));
            begin(-9, 7);
            q.cubicTo(-14, 7.4f, -17, 11, -14, 14.6f);
            q.cubicTo(-8, 18, 8, 18, 14, 14.6f);
            q.cubicTo(17, 11, 14, 7.4f, 9, 7);
            q.quadTo(0, 9.4f, -9, 7);
            end(c);
            fill(lit(0xffc9603c, .3f));
            c.drawOval(-10, 9.6f, -4, 12.4f, p);
            c.drawOval(2, 12, 9, 14.4f, p);
            // Fingerboard, with every fret where it plays in tune.
            fill(dark);
            begin(-3.8f, NUT);
            q.lineTo(3.8f, NUT);
            q.lineTo(5.4f, -18);
            q.quadTo(0, -13.6f, -5.4f, -18);
            end(c);
            for (int i = 1; i < 16; i++) {
                float f = 1 - (float) Math.pow(2, -i / 12.0), y = NUT + SCALE * f, w = 3.8f + 1.6f * (y - NUT) / 67;
                line(c, -w, y, w, y, .55f, brass);
                if (i == 5 || i == 7 || i == 10 || i == 12) {
                    fill(ivory);
                    c.drawCircle(0, y - (SCALE * (float) Math.pow(2, -i / 12.0)) * .029f, .9f, p);
                }
            }
            fill(ivory);
            c.drawRect(-4, NUT - 1, 4, NUT + .8f, p);
            // Bridge, and the plate the strings are hooked to.
            fill(0x50401430);
            c.drawRoundRect(-12, 20.4f, 14, 24.4f, 1.6f, 1.6f, p);
            fill(neck);
            c.drawRoundRect(-13, 18.8f, 13, 22.8f, 1.6f, 1.6f, p);
            fill(ivory);
            c.drawRect(-7.4f, 18.8f, 7.4f, 20.2f, p);
            for (int i = 0; i < 4; i++) for (int k = 0; k < 2; k++) {
                float x = (i - 1.5f) * 3.5f + k * 1.1f - .55f;
                line(c, x, 20, x * .8f, 35, .45f, by(0xfffff4d6, 0xffb8e8e0));
            }
            fill(brass);
            begin(-6, 33.4f);
            q.lineTo(6, 33.4f);
            q.lineTo(4.6f, 40.6f);
            q.quadTo(0, 42.4f, -4.6f, 40.6f);
            end(c);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 118, 34, tiny ? -40 : -88);
            float ring = touch < 1 ? (1 - touch) * 1.7f : 0;
            c.save();
            // It stands on the wall and leans on the pillar.
            c.translate(-4, 163);
            c.rotate(23 + .5f * shake(touch, 3));
            c.scale(.9f, .9f);
            c.translate(0, -40);
            sheet(c, 1, -44, -124, 44, 44);
            for (int i = 0; i < 4; i++) {
                float x = i - 1.5f, bend = 2 * ring * sin(touch * 190 + i * 1.6f);
                begin(x * 1.7f - .3f, NUT - 6);
                q.lineTo(x * 1.7f - .3f, NUT);
                q.quadTo(x * 2.6f - .42f + bend, -32, x * 3.5f - .55f, 20);
                q.moveTo(x * 1.7f + .3f, NUT - 6);
                q.lineTo(x * 1.7f + .3f, NUT);
                q.quadTo(x * 2.6f + .42f + bend, -32, x * 3.5f + .55f, 20);
                trace(c, .45f, by(0xfffff8e4, 0xffcdf4ec));
            }
            // The seal.
            float sway = 3 * sin(t * 1.1f) + 16 * shake(touch, 2);
            int red = lit(0xffee5236, .7f), low = dim(red, .36f);
            c.translate(0, -58);
            line(c, -5, -.8f, 5.4f, .8f, 4.6f, low);
            line(c, -5, -1.4f, 5, 0, 3.4f, red);
            c.rotate(-23 + sway);
            fill(low);
            begin(1, 1);
            q.quadTo(-6, 10, -6.6f, 25);
            q.lineTo(-2.6f, 22);
            q.lineTo(.8f, 26);
            q.quadTo(1, 12, 5, 2);
            end(c);
            fill(red);
            begin(-1, 1);
            q.quadTo(5.6f, 10, 6, 28);
            q.lineTo(9.4f, 23.8f);
            q.lineTo(13.4f, 26.6f);
            q.quadTo(12, 10, 6, 1);
            end(c);
            wax(c);
            c.restore();
            if (touch < 1) for (int i = 0; i < 4; i++) {
                float f = Math.max(0, Math.min(1, touch * 1.45f - i * .13f));
                note(c, 14 + i * 17 + 9 * f + 3 * sin(f * 8 + i), 112 - 58 * f - i * 7, .9f + .14f * i, sin(PI * f), i % 2 == 0);
            }
        }
        /** Red wax with an open ring pressed in: the C of whoever wrote the song. */
        private void wax(Canvas c) {
            fill(lit(0xff8c1f30, .36f));
            begin(-6, -4);
            q.cubicTo(-3, -9.6f, 4, -8.4f, 7, -6);
            q.cubicTo(12, -3, 10, 2, 9.6f, 5);
            q.cubicTo(7, 10.4f, 1, 8.6f, -2, 8.6f);
            q.cubicTo(-8, 8, -9.4f, 1, -6, -4);
            end(c);
            fill(lit(0xffd23c3a, .56f));
            c.drawCircle(1.2f, .2f, 6.2f, p);
            fill(lit(0xffb02a34, .44f));
            c.drawCircle(1.5f, .6f, 5, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f);
            p.setColor(lit(0xffffb8a0, .7f));
            c.drawArc(-1.2f, -2.2f, 3.8f, 2.8f, 48, 264, false, p);
            p.setStyle(Paint.Style.FILL);
        }
        private void note(Canvas c, float x, float y, float s, float alpha, boolean pair) {
            int ink = by(0xff22306a, 0xffffe2a8) & 0xffffff | (int) (255 * Math.max(0, alpha)) << 24;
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
            super(u, Hour.ROSE, Hour.NIGHT);
            sail = new RivaSail(u);
            lamp = new RadialGradient(0, 0, 26, new int[]{by(0xb0fff0b8, 0xe0ffd98a), 0x00ffb050}, null, CLAMP);
        }
        @Override float[] close() { return new float[]{6, 112, 128}; }
        @Override void release() { super.release(); if (sail != null) sail.release(); }
        @Override void draw(Canvas c, int sheet) {
            float sun = 45, l = -half - 14, r = half + 14;
            sky(c, 104, sun, night ? tiny ? 74 : 44 : 84, night ? 15 : 24);
            if (!tiny) cloud(c, half - 28, 46, .8f);
            hills(c, 104, 1.05f, 1);
            sea(c, 104, 206, sun);
            c.save();
            // In the small picture the village comes nearer to the boat.
            c.translate(tiny ? 17 : 0, 0);
            village(c, tiny ? l - 17 : l);
            c.restore();
            // Far enough to leave the path of the sun open.
            c.save();
            c.translate(24, 0);
            mole(c, r);
            c.restore();
        }
        private void village(Canvas c, float l) {
            int quay = lit(0xffffdcb8, .14f), face = lit(0xffd09a88, .08f);
            // The hill, dark against the light, with a terrace wall for every row.
            fill(by(0xff3f7a70, 0xff1a2c4c));
            begin(l, 128);
            q.lineTo(l, 40);
            q.cubicTo(-158, 37, -140, 48, -122, 58);
            q.cubicTo(-104, 70, -92, 88, -72, 100);
            q.quadTo(-58, 108, -46, 124);
            q.lineTo(-46, 128);
            end(c);
            fill(by(0xff6fa07c, 0xff27406a));
            begin(-158, 40);
            q.cubicTo(-144, 44, -134, 51, -122, 58);
            q.cubicTo(-104, 70, -92, 88, -72, 100);
            q.quadTo(-88, 96, -98, 86);
            q.cubicTo(-112, 70, -132, 56, -158, 40);
            end(c);
            for (int i = 0; i < 5; i++) cypress(c, -164 + i * 9.6f, 48 + i * i * .9f, 15 + i * 7 % 9);
            campanile(c, -128, 86);
            // Two rows up the hill, with gardens between, then the tall houses on the water.
            float[][] up = {{-207, 82, 14, 18, 3}, {-192, 77, 13, 20, 2}, {-203, 100, 13, 17, 1}, {-188, 98, 13, 19, 0},
                    {-176, 78, 13, 17, 1}, {-160, 80, 12, 14, 3}, {-146, 82, 13, 18, 0}, {-172, 98, 14, 18, 2}, {-155, 100, 12, 16, 0}, {-119, 97, 13, 17, 1}, {-103, 101, 12, 14, 3}};
            // As many quarters as the view is wide.
            for (float x = 0; x - 63 > l; x -= 153) for (float[] h : up) house(c, x + h[0], h[1], h[2], h[3], (int) h[4]);
            for (int i = 0; i < 5; i++) {
                fill(i % 2 == 0 ? leaf : by(0xff4f8f78, 0xff213a60));
                float x = -140 + i * 13.7f, y = 101 + i * 1.4f;
                begin(x - 8, y + 4);
                q.cubicTo(x - 9, y - 3, x - 3, y - 6, x, y - 4);
                q.cubicTo(x + 5, y - 7, x + 10, y - 1, x + 8, y + 4);
                end(c);
            }
            float[][] front = {{-216, 15, 28, 2}, {-200, 15, 31, 1}, {-184, 16, 34, 0}, {-168, 15, 29, 3}, {-153, 16, 36, 1}, {-137, 14, 27, 2}, {-107, 15, 33, 3}, {-92, 14, 28, 0}, {-78, 15, 23, 1}};
            for (float x = 0; x - 63 > l; x -= 153) for (float[] h : front) house(c, x + h[0], 122.4f, h[1], h[2], (int) h[3]);
            laundry(c);
            // The quay with its steps, and the wall down to the water.
            fill(quay);
            shape(c, l, 121.6f, -57, 121.6f, -50, 128.6f, l, 128.6f);
            fill(by(0x48503060, 0x58080a24));
            shape(c, l, 121.6f, -66, 121.6f, -70, 124, l, 124);
            stones(c, l, 128.6f, -50, 139, 5.2f, face);
            fill(by(0x90fff0d8, 0x40c8c4f4));
            c.drawRect(l, 128.2f, -50, 129, p);
            for (int i = 0; i < 3; i++) {
                fill(quay);
                c.drawRect(-50, 129 + i * 3.4f, -45 + i * 4, 130.4f + i * 3.4f, p);
                fill(face);
                c.drawRect(-50, 130.4f + i * 3.4f, -45 + i * 4, 139, p);
            }
            // Walls and lights again in the water, already breaking up.
            for (int i = 0; i < 18; i++) {
                int[] tones = {lit(0xffffbd66, .4f), lit(0xfff28a72, .4f), lit(0xfffff0cc, .4f), fore};
                fill(night && i % 3 == 0 ? light : tones[i % 4]);
                p.setAlpha((int) (by(130, 90) * (1 - i / 22f)));
                float len = 9 + i * 7 % 13;
                wave(c, Math.max(l, -176) + i * 53 % 122, 141 + i * 1.7f, len, 1.2f + i * .05f);
            }
        }
        /** The bell tower, over all the roofs. */
        private void campanile(Canvas c, float x, float y) {
            int wall = lit(0xfffff0d0, .16f), shade = dim(wall, .34f), band = lit(0xffef8a62, .14f);
            fill(wall);
            c.drawRect(x - 6, y - 48, x + 6, y + 8, p);
            fill(shade);
            c.drawRect(x - 6, y - 48, x - 2, y + 8, p);
            fill(band);
            c.drawRect(x - 7, y - 49.4f, x + 7, y - 47.4f, p);
            c.drawRect(x - 7, y - 32, x + 7, y - 30.4f, p);
            fill(night ? light : fore);
            c.drawRoundRect(x - 1.8f, y - 44, x + 3.4f, y - 33.6f, 2.6f, 2.6f, p);
            fill(lit(0xffffd98a, .3f));
            begin(x - .8f, y - 36);
            q.quadTo(x + .8f, y - 43, x + 2.4f, y - 36);
            end(c);
            fill(fore);
            c.drawCircle(x + .8f, y - 24, 2.4f, p);
            fill(wall);
            c.drawCircle(x + .8f, y - 24, 1.7f, p);
            line(c, x + .8f, y - 24, x + .8f, y - 25.3f, .4f, fore);
            fill(lit(0xff2f8a80, .16f));
            begin(x - 6, y - 49.4f);
            q.cubicTo(x - 6, y - 57, x - 2, y - 57, x, y - 62);
            q.cubicTo(x + 2, y - 57, x + 6, y - 57, x + 6, y - 49.4f);
            end(c);
            line(c, x, y - 61, x, y - 67, .7f, fore);
            line(c, x - 1.8f, y - 65, x + 1.8f, y - 65, .7f, fore);
        }
        /** Between two houses, the washing of somebody who has just come back from the sea. */
        private void laundry(Canvas c) {
            fill(by(0xff35666a, 0xff14254a));
            c.drawRect(-123, 108, -107, 122.4f, p);
            begin(-123.4f, 101);
            q.quadTo(-115, 104.6f, -106.8f, 100);
            trace(c, .5f, fore);
            int[] tones = {lit(0xfffffaf0, .5f), lit(0xffee5f42, .4f), lit(0xfffffaf0, .5f), lit(0xff3f8fc0, .3f)};
            for (int i = 0; i < 4; i++) {
                float x = -121.6f + i * 3.6f, y = 101.6f + (i == 1 || i == 2 ? 1 : .2f), tall = 4.4f + i * 5 % 3 * 1.1f;
                fill(tones[i]);
                shape(c, x, y, x + 2.9f, y, x + 3.1f, y + tall, x + .3f, y + tall + .5f);
            }
        }
        private void mole(Canvas c, float r) {
            int top = lit(0xffffdcb8, .16f), face = lit(0xffd9a48c, .08f);
            fill(top);
            shape(c, 58, 112, r, 112, r, 119, 50, 119);
            fill(Ui.mix(top, 0xffffffff, .2f));
            c.drawRect(50, 118.6f, r, 119.6f, p);
            stones(c, 50, 119.6f, r, 130, 5.2f, face);
            // Blocks thrown in front, against the south wind.
            for (float x = 44; x < r; x += 12) {
                float h = 6 + x * 7 % 5, w = 11 + x * 3 % 4;
                fill(Ui.mix(rock, face, .3f));
                shape(c, x - 1, 131.6f, x + 1, 131.6f - h, x + w * .6f, 130.4f - h, x + w, 131.6f - h * .5f, x + w + 1, 131.6f);
                fill(Ui.mix(rock, face, .62f));
                shape(c, x + 1, 131.6f - h, x + w * .6f, 130.4f - h, x + w, 131.6f - h * .5f, x + w * .5f, 131.6f - h * .55f);
            }
            fill(by(0xe0fff4e6, 0x90cfd0f4));
            wave(c, 40, 131.8f, r - 40, 1.6f);
            for (int i = 0; i < 9; i++) {
                fill(i % 2 == 0 ? fore : face);
                p.setAlpha(100 - i * 8);
                wave(c, 50 + i * 41 % 96, 134.4f + i * 2, 20 + i * 5 % 14, 1.3f);
            }
            // Long shadow on the stones, then the light itself.
            fill(by(0x48503060, 0x58080a24));
            shape(c, 72, 116.6f, 85, 116.6f, 100, 119, 84, 119);
            int white = lit(0xfffff6e4, .5f), red = lit(0xffef5a3e, .46f);
            fill(white);
            shape(c, 72.6f, 78, 81.4f, 78, 84.6f, 116.6f, 69.4f, 116.6f);
            fill(red);
            shape(c, 71.7f, 88, 82.3f, 88, 83.4f, 101, 70.6f, 101);
            fill(by(0x50602a70, 0x60141a50));
            shape(c, 78.6f, 78, 81.4f, 78, 84.6f, 116.6f, 79.6f, 116.6f);
            fill(fore);
            c.drawRoundRect(75, 107.4f, 79, 116.6f, 1.9f, 1.9f, p);
            c.drawRoundRect(68.6f, 75.4f, 85.4f, 78.4f, .8f, .8f, p);
            line(c, 69.4f, 72, 84.6f, 72, .6f, fore);
            for (int i = 0; i < 5; i++) line(c, 69.4f + i * 3.8f, 72, 69.4f + i * 3.8f, 76, .5f, fore);
            fill(0xffffedb4);
            c.drawRoundRect(72.8f, 65.4f, 81.2f, 75.6f, .8f, .8f, p);
            fill(0xffffffff);
            c.drawOval(75, 67, 79, 74.6f, p);
            line(c, 74.4f, 65.4f, 74.4f, 75.6f, .6f, fore);
            line(c, 79.6f, 65.4f, 79.6f, 75.6f, .6f, fore);
            fill(red);
            begin(71, 66);
            q.cubicTo(72, 61, 75, 59.4f, 77, 58.6f);
            q.cubicTo(79, 59.4f, 82, 61, 83, 66);
            end(c);
            fill(fore);
            c.drawCircle(77, 57.8f, 1.2f, p);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 104, 60, 45);
            c.save();
            c.translate(101, 71);
            shader(lamp);
            p.setAlpha((int) (200 + 40 * sin(t * 1.4f)));
            c.drawCircle(0, 0, 26, p);
            c.restore();
            float g = swell(touch), bob = .8f * sin(t * 1.3f) + 2 * shake(touch, 2), x = 0, y = 164;
            // Under the hull, broken by the water.
            fill(by(0x70203a78, 0x700a1034));
            c.drawOval(x - 56, y - 3, x + 54, y + 6, p);
            for (int i = 0; i < 12; i++) {
                float f = sin(t * 1.5f + i * 2), len = (i < 3 ? 104 - i * 8 : 74 - i * 4.6f) * (1 + .06f * f);
                fill(i < 3 ? fore : i == 3 ? 0xffff8a5c : by(0xfffff3dc, 0xffcfc0e0));
                p.setAlpha((int) (by(170, 150) * (1 - i / 13f)));
                wave(c, x - len / 2 + 5 * f + i % 2 * 5 - 4, y + 2 + i * 2.8f, len, 1.6f + i % 3 * .5f);
            }
            // The chain hangs in its own curve, and the ring where it touches the water.
            begin(x + 54, y - 11 + bob);
            q.quadTo(x + 63, y + 4, x + 78, y + 8);
            trace(c, .9f, fore);
            float ring = t * .3f % 1f;
            fill(by(0xfffff6dc, 0xffd6c9f0));
            p.setAlpha((int) (150 * (1 - ring)));
            wave(c, x + 78 - 5 - 9 * ring, y + 8, 10 + 18 * ring, 1.4f);
            sail.draw(c, x, y + bob, 1.04f, 1.1f * sin(t * 1.1f) + 3 * g + 2 * shake(touch, 2), .5f * sin(t * 2.2f) + .6f * g);
        }
    }

    /** Pointed at the sea, and only the gull in front of it: from there it must be a very large gull. */
    private static final class Spyglass extends Vista {
        private final Shader brass, brassTop;
        Spyglass(Ui u) {
            super(u, Hour.NOON, Hour.NIGHT);
            brass = new LinearGradient(0, -12, 0, 12, new int[]{lit(0xffffe08a, .5f), lit(0xfffff4c0, .6f), lit(0xfff0ae42, .44f), lit(0xffb4602c, .3f), lit(0xffe89c50, .36f)}, new float[]{0, .2f, .46f, .82f, 1}, CLAMP);
            brassTop = new LinearGradient(0, -14, 0, 14, new int[]{by(0xff2f5590, 0xff26356c), by(0xff5d86bc, 0xff4c5c98), by(0xff1d3c74, 0xff18244f), by(0xff10244e, 0xff0b1230)}, new float[]{0, .22f, .5f, 1}, CLAMP);
        }
        @Override float[] close() { return new float[]{27, 106, 162}; }
        @Override void draw(Canvas c, int sheet) {
            if (sheet == 1) { tube(c); return; }
            if (sheet == 2) { legs(c); return; }
            float l = -half - 14, r = half + 14, sun = tiny ? -14 : -78;
            sky(c, 106, sun, night ? 44 : 46, night ? 14 : 18);
            cloud(c, 104, 56, .95f);
            hills(c, 106, .8f, -1);
            sea(c, 106, 190, sun);
            terrace(c, l, r);
            if (!tiny) pine(c, l);
        }
        private void terrace(Canvas c, float l, float r) {
            int stone = lit(0xfffff8e8, .20f), shade = lit(0xffb9b4cc, .08f), floor = lit(0xffffe2bc, .12f);
            fill(floor);
            c.drawRect(l, 178, r, 214, p);
            for (int i = -7; i < 8; i++) line(c, i * 34, 178, i * 47, 214, .8f, dim(floor, .22f));
            line(c, l, 193, r, 193, .8f, dim(floor, .22f));
            // Shadow of the balusters on the floor, towards us.
            float first = -18 * (float) Math.ceil(half / 18) - 9;
            for (float x = first; x < r; x += 18) {
                fill(by(0x1e5a3a70, 0x30080a24));
                shape(c, x - 4, 180, x + 4, 180, x * 1.12f + 16, 192, x * 1.12f + 6, 192);
            }
            fill(by(0x1e5a3a70, 0x30080a24));
            shape(c, l, 192, r, 192, r, 200, l, 200);
            for (float x = first; x < r; x += 18) baluster(c, x, stone, shade);
            fill(stone);
            c.drawRoundRect(l, 128, r, 136.4f, 2, 2, p);
            c.drawRect(l, 136, r, 139, p);
            c.drawRect(l, 173, r, 180, p);
            fill(shade);
            c.drawRect(l, 134.6f, r, 136.4f, p);
            c.drawRect(l, 138, r, 139.8f, p);
            c.drawRect(l, 177.8f, r, 180.4f, p);
            fill(by(0xffffffff, 0x90dfe2ff));
            c.drawRect(l, 128, r, 129.2f, p);
            c.drawRect(l, 173, r, 173.8f, p);
            // Joints of the rail.
            for (int i = -2; i < 3; i++) {
                fill(shade);
                c.drawRect(i * 72 + 27, 128.4f, i * 72 + 27.7f, 136, p);
            }
        }
        /** Turned stone: base, belly, neck, ring, plate. */
        private void baluster(Canvas c, float x, int stone, int shade) {
            for (int k = 0; k < 2; k++) {
                fill(k == 0 ? stone : shade);
                begin(x + (k == 0 ? -3 : .8f), 143);
                if (k == 0) q.cubicTo(x - 2.4f, 149, x - 6.6f, 153, x - 6.6f, 159.4f); else q.cubicTo(x + 2, 149, x + 3, 153, x + 2.6f, 159.4f);
                if (k == 0) q.cubicTo(x - 6.6f, 165, x - 3.4f, 167, x - 3, 169.6f); else q.cubicTo(x + 2.4f, 165, x + .8f, 167, x + .8f, 169.6f);
                q.lineTo(x + 3, 169.6f);
                q.cubicTo(x + 3.4f, 167, x + 6.6f, 165, x + 6.6f, 159.4f);
                q.cubicTo(x + 6.6f, 153, x + 2.4f, 149, x + 3, 143);
                end(c);
            }
            fill(stone);
            c.drawRect(x - 5.4f, 138, x + 5.4f, 143.4f, p);
            c.drawRoundRect(x - 4.2f, 143, x + 4.2f, 145.6f, 1.2f, 1.2f, p);
            c.drawRect(x - 5.6f, 169.4f, x + 5.6f, 173.4f, p);
            fill(shade);
            c.drawRect(x + 1.6f, 138, x + 5.4f, 143.4f, p);
            c.drawRoundRect(x + 1, 143, x + 4.2f, 145.6f, 1.2f, 1.2f, p);
            c.drawRect(x + 1.6f, 169.4f, x + 5.6f, 173.4f, p);
        }
        /** The umbrella pine leans in from the side. */
        private void pine(Canvas c, float l) {
            int bark = by(0xff7a4c50, 0xff141c40);
            fill(bark);
            begin(l, 86);
            q.cubicTo(l + 16, 74, l + 26, 54, l + 34, 30);
            q.lineTo(l + 38, 31);
            q.cubicTo(l + 32, 58, l + 22, 82, l, 98);
            end(c);
            line(c, l + 27, 54, l + 60, 36, 2.4f, bark);
            line(c, l + 33, 36, l + 14, 22, 2.2f, bark);
            line(c, l + 44, 45, l + 74, 47, 1.6f, bark);
            // Flat crowns, each lit on the side of the sun and dark below.
            float[][] crowns = {{2, 22, 38, 17}, {72, 48, 40, 11}, {38, 24, 58, 18}, {74, 34, 46, 14}};
            for (float[] f : crowns) for (int k = 0; k < 3; k++) {
                fill(k == 0 ? by(0xff1f5a5c, 0xff0e1836) : k == 1 ? by(0xff2f7f6a, 0xff1b2f54) : by(0xff68ab7c, 0xff31507e));
                float w = f[2] * (1 - k * .17f), h = f[3] * (1 - k * .24f), x = l + f[0] + k * 2.6f, y = f[1] - k * 1.6f;
                begin(x - w / 2, y);
                q.cubicTo(x - w * .56f, y - h * .42f, x - w * .40f, y - h * .66f, x - w * .27f, y - h * .58f);
                q.cubicTo(x - w * .20f, y - h * .98f, x + w * .06f, y - h, x + w * .11f, y - h * .72f);
                q.cubicTo(x + w * .24f, y - h * .94f, x + w * .42f, y - h * .72f, x + w * .39f, y - h * .42f);
                q.cubicTo(x + w * .54f, y - h * .40f, x + w * .55f, y - h * .06f, x + w * .46f, y);
                q.quadTo(x + w * .2f, y + h * (k == 0 ? .2f : -.16f), x, y + h * (k == 0 ? .08f : -.10f));
                q.quadTo(x - w * .26f, y + h * (k == 0 ? .22f : -.18f), x - w / 2, y);
                end(c);
            }
        }
        private void legs(Canvas c) {
            int wood = lit(0xffa8573c, .24f), edge = lit(0xffffb878, .4f), dark = dim(wood, .5f);
            fill(by(0x505a3a70, 0x60080a24));
            c.drawOval(-34, 77, 52, 85, p);
            line(c, 0, 0, 6, 73, 3.4f, dark);
            line(c, 6, 72, 6.3f, 76, 3.6f, fore);
            line(c, -15, 40, 4, 44, 1.2f, fore);
            line(c, 15, 40, 4, 44, 1.2f, fore);
            for (int side = -1; side < 2; side += 2) {
                // Two rails above, one below, and the clamp between them.
                line(c, side * 1.6f, 0, side * 16, 40, 2, wood);
                line(c, side * 5.4f, 0, side * 18, 40, 2, side < 0 ? wood : dark);
                line(c, side * 15.6f, 36, side * 31, 79, 3.6f, side < 0 ? wood : dark);
                line(c, side * 15.6f - 1.1f, 36, side * 31 - 1.1f, 79, .8f, edge);
                line(c, side * 1.6f - .5f, 2, side * 16 - .5f, 38, .6f, edge);
                line(c, side * 15.4f, 36, side * 17.6f, 42, 6, fore);
                line(c, side * 30.8f, 78, side * 32, 82, 4.4f, fore);
            }
            fill(fore);
            c.drawRoundRect(-8, -4, 8, 4.6f, 2.6f, 2.6f, p);
            c.drawRoundRect(-3, -12, 3, 0, 1.4f, 1.4f, p);
            fill(lit(0xffffe08a, .5f));
            c.drawCircle(0, .2f, 2.4f, p);
        }
        private void tube(Canvas c) {
            // Three draws, each with its ring, and the big barrel covered in blue leather.
            shader(brass);
            // Half closed in the small size, where there is no room for all of it and the gull.
            if (!tiny) c.drawRect(-62, -5, -40, 5, p);
            c.drawRect(tiny ? -36 : -44, -6.8f, -16, 6.8f, p);
            c.drawRect(-20, -8.8f, 14, 8.8f, p);
            shader(brassTop);
            shape(c, 10, -11, 58, -13, 58, 13, 10, 11);
            shader(brass);
            float[][] rings = {{-44, 7.8f, 3.6f}, {-19, 9.8f, 4}, {9, 12.6f, 5}, {30, 12.8f, 1.8f}, {56, 14.8f, 8}};
            if (tiny) rings[0][0] = -37;
            for (float[] f : rings) c.drawRoundRect(f[0], -f[1], f[0] + f[2], f[1], 1.2f, 1.2f, p);
            fill(0x46401838);
            for (float[] f : rings) c.drawRect(f[0] - 1.4f, -f[1] + 2, f[0], f[1] - 2, p);
            fill(fore);
            float eye = tiny ? 25 : 0;
            begin(-61 + eye, -5);
            q.quadTo(-66 + eye, -6, -68 + eye, -7.4f);
            q.lineTo(-68 + eye, 7.4f);
            q.quadTo(-66 + eye, 6, -61 + eye, 5);
            end(c);
            fill(0x60ffffff);
            if (!tiny) c.drawRect(-59, -3.4f, -46, -2.4f, p);
            c.drawRect(tiny ? -32 : -38, -4.6f, -21, -3.4f, p);
            c.drawRect(-13, -5.8f, 7, -4.4f, p);
            // The lens, seen from its edge.
            fill(fore);
            c.drawOval(60.4f, -13.6f, 67.4f, 13.6f, p);
            fill(by(0xff9fe0ea, 0xff6f86c4));
            c.drawOval(61.6f, -11.8f, 67, 11.8f, p);
            fill(0xe0ffffff);
            c.drawOval(63.2f, -8.6f, 65.6f, -.6f, p);
        }
        @Override void play(Canvas c, float t, float touch) {
            sheet(c, 0);
            glitter(c, t, 106, 22, tiny ? -14 : -78);
            c.save();
            c.translate(-8, 114);
            sheet(c, 2, -42, -14, 56, 88);
            float turn = -4 + 2.4f * sin(t * .5f) + (touch < 1 ? -9 * sin(touch * 2 * PI) * (1 - touch * .5f) : 0);
            c.translate(0, -16);
            c.rotate(turn);
            sheet(c, 1, -78, -17, 72, 17);
            // A glint runs along the glass.
            float f = sin(t * .9f + .8f), g = Math.max(0, f) + swell(touch);
            c.translate(64.6f, -5);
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
            // It came to look inside, and looks away only when it is disturbed.
            float g2 = swell(touch);
            c.save();
            c.translate(tiny ? 78 : 90, 128.4f - 7 * g2);
            c.scale(-1, 1);
            gull(c, 0, 0, tiny ? 1.1f : 1.3f, touch < 1 && touch > .35f ? -1 : 1, g2 * (.6f + .4f * sin(touch * 40)));
            c.restore();
        }
    }
}
