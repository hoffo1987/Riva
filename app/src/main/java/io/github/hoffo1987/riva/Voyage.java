package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/**
 * The first save, as a short route on a sea chart: the post, Riva in the list of apps, the file at home.
 * The boat sails it once. The words are ordinary text beside each stop.
 */
@SuppressLint("ViewConstructor")
final class Voyage extends FrameLayout {
    private static final int ART = 104, GAP = 36;
    private final Ui u;
    private final Chart chart;
    private final Scene scene;
    private final LinearLayout rows;
    private final View[] places = new View[3];

    Voyage(Ui u, int[][] words) {
        super(u.a);
        this.u = u;
        chart = new Chart(u, u.a.getApplicationInfo().loadIcon(u.a.getPackageManager()), !u.tight());
        scene = new Scene(u, chart, 0);
        addView(scene, Ui.M, Ui.M);
        rows = u.col();
        u.pad(rows, 16, 16, 16, 16);
        for (int i = 0; i < 3; i++) {
            if (i > 0) u.gap(rows, u.tight() ? 24 : GAP);
            View place = places[i] = new View(u.a);
            LinearLayout text = u.col();
            u.add(text, u.row(words[i][0]));
            u.gap(text, 4);
            u.add(text, u.body(words[i][1]));
            text.setScreenReaderFocusable(true);
            if (u.tight()) {
                u.add(rows, place, ART, ART);
                u.gap(rows, 8);
                u.add(rows, text);
                continue;
            }
            LinearLayout row = u.row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            if (i == 1) u.flex(row, text); else u.add(row, place, ART, ART);
            u.gap(row, 16);
            if (i == 1) u.add(row, place, ART, ART); else u.flex(row, text);
            u.add(rows, row);
        }
        addView(rows, Ui.M, Ui.W);
    }

    @Override protected void onMeasure(int w, int h) {
        // The words decide how tall the sea is.
        rows.measure(MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        scene.measure(MeasureSpec.makeMeasureSpec(rows.getMeasuredWidth(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(rows.getMeasuredHeight(), MeasureSpec.EXACTLY));
        setMeasuredDimension(rows.getMeasuredWidth(), rows.getMeasuredHeight());
    }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        rows.layout(0, 0, r - l, b - t);
        for (int i = 0; i < 3; i++) {
            View v = places[i];
            float x = v.getLeft() + v.getWidth() / 2f, y = v.getTop() + v.getHeight() / 2f;
            for (View p = (View) v.getParent(); p != rows; p = (View) p.getParent()) { x += p.getLeft(); y += p.getTop(); }
            chart.stop(i, (x - (r - l) / 2f) / u.density, y / u.density);
        }
        chart.route();
        scene.layout(0, 0, r - l, b - t);
    }

    /** Measured in dp, from the middle of the top edge. */
    static final class Chart extends Vista {
        private static final int MAP = 0, LAND = 1, APP = 4, PHOTO = 5, HALF = 90, POINTS = 2 * HALF;
        private static final float[] SEED = {.6f, 2.2f, 4.4f};
        private final Ui u;
        private final Drawable app;
        private final RivaIcon share, tick;
        private final RivaSail sail;
        private final boolean sailing;
        private final float[] sx = new float[3], sy = new float[3], x = new float[POINTS], y = new float[POINTS], far = new float[POINTS];
        private float high = 400;
        /** How much of the route comes before the second stop, from 0 to 1. */
        private float first = .5f;

        Chart(Ui u, Drawable app, boolean sailing) {
            super(u, Hour.DAY, Hour.NIGHT);
            this.u = u;
            this.app = app;
            this.sailing = sailing;
            app.setBounds(0, 0, 96, 96);
            share = new RivaIcon("share", u.onAccent, 24);
            tick = new RivaIcon("tick", u.onSail, 24);
            sail = new RivaSail(u);
        }
        @Override float story() { return 7.8f; }
        @Override float[] whole(int w, int h) {
            high = h / u.density;
            return new float[]{0, high / 2, high};
        }
        @Override void release() { super.release(); if (sail != null) sail.release(); }
        void stop(int i, float atX, float atY) { sx[i] = atX; sy[i] = atY; }

        /** In two legs, all on free water: from shore to shore, to the icon of Riva and on from the other side of its island. */
        void route() {
            float a = (sy[0] + sy[1]) / 2 + 3, b = (sy[1] + sy[2]) / 2 + 3;
            curve(0, sx[0] + 6 * side(), sy[0] + 70, sx[0] + 40 * side(), a + 14, sx[1] - 26 - 74 * side(), a + 6, sx[1] - 26, sy[1] - 52);
            curve(HALF, sx[1] - 4 * side(), sy[1] + 73, sx[1] - 50 * side(), b + 14, sx[2] + 40 * side(), b + 12, sx[2] - 13, b + 25);
            for (int i = 1; i < POINTS; i++) far[i] = far[i - 1] + (i == HALF ? 0 : (float) Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]));
            first = far[HALF] / Math.max(1, far[POINTS - 1]);
        }
        /** 1 when the first stop is on the left. */
        private float side() { return sx[0] <= sx[1] ? 1 : -1; }
        private void curve(int from, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy) {
            for (int i = 0; i < HALF; i++) {
                float f = i / (HALF - 1f), g = 1 - f;
                x[from + i] = g * g * g * ax + 3 * g * g * f * bx + 3 * g * f * f * cx + f * f * f * dx;
                y[from + i] = g * g * g * ay + 3 * g * g * f * by + 3 * g * f * f * cy + f * f * f * dy;
            }
        }

        // What stays still

        @Override void draw(Canvas c, int sheet) {
            if (sheet == MAP) map(c);
            else if (sheet == LAND) post(c, sx[0], sy[0]);
            else if (sheet == LAND + 1) list(c, sx[1], sy[1]);
            else if (sheet == LAND + 2) harbor(c, sx[2], sy[2]);
            else if (sheet == APP) { c.scale(.25f, .25f); app.draw(c); }
            else photo(c, 30, 37, sheet - PHOTO);
        }
        private int paper(float amount) { return night ? Ui.mix(Ui.mix(0xff101836, u.surface, .3f), water, amount) : Ui.mix(0xffffffff, water, amount); }

        private void map(Canvas c) {
            shader(new LinearGradient(0, 0, 0, high, paper(by(20, 26) / 100f), paper(by(33, 48) / 100f), CLAMP));
            c.drawRect(-half - 1, -1, half + 1, high + 1, p);
            // Meridians and parallels.
            fill(night ? 0x16cfe0ff : 0x3affffff);
            for (float g = 46; g < high; g += 62) c.drawRect(-half, g, half, g + 1, p);
            for (float g = -half + 40; g < half; g += 62) c.drawRect(g, 0, g + 1, high, p);
            // Depths around the land, all with the outline of their island.
            for (int k = 0; k < 3; k++) for (int i = 0; i < 3; i++) {
                fill(night ? 0x14a9d6ff : k == 0 ? 0x40ffffff : 0x59ffffff);
                blob(sx[i], sy[i] + 31, 73 - k * 8, 39 - k * 7, SEED[i]);
                c.drawPath(q, p);
            }
            frame(c);
            // Small waves in the open.
            int ink = Ui.alpha(night ? 0xffcfe0ff : water, night ? .22f : .42f);
            for (int i = 0; i < 26; i++) {
                float wx = -half + 14 + i * 89.3f % (half * 2 - 28), wy = 18 + i * i * 37 % Math.max(1, high - 36);
                // Never behind the words, which are below each stop when there is no route.
                boolean free = sailing;
                for (int s = 0; s < 3; s++) {
                    if (sailing) free &= Math.abs(wy - sy[s]) > 54;
                    else free |= Math.abs(wy - sy[s]) < 36 && Math.abs(wx - sx[s]) > 88;
                }
                if (!free) continue;
                begin(wx - 6, wy);
                q.quadTo(wx - 3, wy - 3.4f, wx, wy);
                q.quadTo(wx + 3, wy + 3.4f, wx + 6, wy);
                trace(c, 1.3f, ink);
            }
        }
        /** The edge of a chart, with its scale. */
        private void frame(Canvas c) {
            int ink = Ui.alpha(night ? 0xffcfe0ff : Ui.mix(water, fore, .35f), night ? .20f : .30f);
            fill(ink);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(.8f);
            c.drawRoundRect(-half + 5, 5, half - 5, high - 5, 20, 20, p);
            p.setStyle(android.graphics.Paint.Style.FILL);
            for (float g = 46; g < high - 46; g += 62) for (int i = -1; i < 2; i += 2) c.drawRect(i * (half - 6.4f) - 1.4f, g, i * (half - 6.4f) + 1.4f, g + 31, p);
            for (float g = -half + 40; g < half - 60; g += 62) for (int i = 0; i < 2; i++) c.drawRect(g, i * (high - 12.8f) + 5, g + 31, i * (high - 12.8f) + 7.8f, p);
        }
        /** A coast line that is never a perfect ellipse. */
        private void blob(float cx, float cy, float a, float b, float seed) {
            q.rewind();
            float px = 0, py = 0;
            for (int i = 0; i <= 25; i++) {
                double at = i * Math.PI / 12;
                float k = 1 + .045f * sin((float) at * 2 + seed) + .035f * sin((float) at * 3 - seed * 2);
                float nx = cx + a * k * (float) Math.cos(at), ny = cy + b * k * (float) Math.sin(at);
                if (i == 1) q.moveTo((px + nx) / 2, (py + ny) / 2); else if (i > 1) q.quadTo(px, py, (px + nx) / 2, (py + ny) / 2);
                px = nx;
                py = ny;
            }
            q.close();
        }
        private void island(Canvas c, float cx, float cy, float seed) {
            fill(night ? 0x55cfe0ff : 0xd9ffffff);
            blob(cx, cy + 2.4f, 52, 19.4f, seed);
            c.drawPath(q, p);
            // The rock under the sand, in shade away from the light.
            shader(new LinearGradient(cx - 50, 0, cx + 50, 0, by(0xffb9756c, 0xff33366a), by(0xffe2a47c, 0xff565a92), CLAMP));
            blob(cx, cy + 3.6f, 48, 15.8f, seed);
            c.drawPath(q, p);
            fill(by(0xffffe4b8, 0xff8086b8));
            blob(cx, cy - 1, 48, 15.2f, seed);
            c.drawPath(q, p);
            fill(by(0xff76ad84, 0xff2c4d6a));
            blob(cx - 3, cy - 3.4f, 39, 10.6f, seed);
            c.drawPath(q, p);
            fill(by(0xff93c48f, 0xff375d78));
            blob(cx + 1, cy - 4.6f, 34, 8.4f, seed);
            c.drawPath(q, p);
        }
        private void pine(Canvas c, float at, float base, float s) {
            line(c, at, base, at + 1.6f * s, base - 26 * s, 2.6f * s, by(0xff7a5360, 0xff1b2146));
            line(c, at + s, base - 17 * s, at + 8 * s, base - 25 * s, 1.6f * s, by(0xff7a5360, 0xff1b2146));
            for (int k = 0; k < 3; k++) {
                fill(k == 0 ? by(0xff1f5160, 0xff142141) : k == 1 ? leaf : by(0xff5e9984, 0xff31486e));
                float w = 1 - k * .16f, up = k * 2.4f * s;
                c.drawOval(at + (2 - 18 * w) * s, base - 38 * s - up, at + (4 + 10 * w) * s, base - (27 + 2 * k) * s - up, p);
                c.drawOval(at + (4 - 6 * w) * s, base - 34 * s - up, at + (8 + 14 * w) * s, base - (24 + 2 * k) * s - up, p);
            }
        }
        /** The post, on a phone as tall as a house. */
        private void post(Canvas c, float cx, float cy) {
            island(c, cx, cy + 32, .6f);
            pine(c, cx - 31, cy + 30, 1.05f);
            cypress(c, cx + 41, cy + 29, 24);
            fill(by(0x44503a50, 0x66080a24));
            c.drawOval(cx - 24, cy + 27, cx + 30, cy + 35, p);
            shader(new LinearGradient(cx - 21, cy, cx + 21, cy - 30, new int[]{by(0xff33447c, 0xff2a3562), by(0xff1b2c5c, 0xff141c40), by(0xffffb18a, 0xff8a6a86)}, new float[]{0, .5f, 1}, CLAMP));
            c.drawRoundRect(cx - 21, cy - 47, cx + 21, cy + 32, 8, 8, p);
            fill(by(0xff101d44, 0xff0a1028));
            c.drawRoundRect(cx - 20.2f, cy - 46.2f, cx + 20.2f, cy + 31.2f, 7.2f, 7.2f, p);
            c.save();
            q.rewind();
            q.addRoundRect(cx - 18.6f, cy - 44.6f, cx + 18.6f, cy + 29.6f, 5.8f, 5.8f, android.graphics.Path.Direction.CW);
            c.clipPath(q);
            fill(u.surface);
            c.drawRect(cx - 19, cy - 45, cx + 19, cy + 30, p);
            fill(u.sail);
            c.drawCircle(cx - 12.6f, cy - 36.4f, 3, p);
            fill(Ui.alpha(u.ink, .7f));
            c.drawRoundRect(cx - 7, cy - 37.6f, cx + 8, cy - 35.4f, 1.1f, 1.1f, p);
            c.save();
            c.translate(cx, cy - 10);
            c.clipRect(-19, -21, 19, 21);
            photo(c, 46, 50, 0);
            c.restore();
            fill(Ui.alpha(u.muted, .5f));
            c.drawRoundRect(cx - 14, cy + 17, cx + 4, cy + 19.2f, 1.1f, 1.1f, p);
            c.drawRoundRect(cx - 14, cy + 22, cx - 2, cy + 24.2f, 1.1f, 1.1f, p);
            c.restore();
        }
        /** The list of apps, standing like a signpost. */
        private void list(Canvas c, float cx, float cy) {
            island(c, cx, cy + 32, 2.2f);
            fill(by(0x44503a50, 0x66080a24));
            c.drawOval(cx - 36, cy + 27, cx + 30, cy + 33, p);
            int wood = by(0xff9a6660, 0xff3a3868), dim = by(0xff7a4c55, 0xff262650);
            for (int i = -1; i < 2; i += 2) {
                line(c, cx + i * 27, cy + 2, cx + i * 27, cy + 29, 4, dim);
                line(c, cx + i * 27 + .7f, cy + 2, cx + i * 27 + .7f, cy + 29, 2.4f, wood);
                bush(c, cx + i * 30, cy + 31, 1);
            }
            cat(c, cx + 5, cy + 31);
            fill(by(0x33142050, 0x55060a1e));
            c.drawRoundRect(cx - 47, cy - 37, cx + 49, cy + 12, 13, 13, p);
            fill(u.surface);
            c.drawRoundRect(cx - 48, cy - 40, cx + 48, cy + 9, 13, 13, p);
            fill(Ui.alpha(u.accent, .16f));
            c.drawRoundRect(cx - 43, cy - 35, cx - 9, cy + 5, 9, 9, p);
            for (int i = 0; i < 2; i++) {
                float at = cx + 7 + i * 26;
                fill(i == 0 ? by(0xffb9e0d4, 0xff3a5f66) : by(0xfff6cdb9, 0xff75505c));
                c.drawRoundRect(at - 9.4f, cy - 28, at + 9.4f, cy - 9.2f, 6, 6, p);
                fill(Ui.alpha(u.muted, .4f));
                c.drawRoundRect(at - 6, cy - 4.4f, at + 6, cy - 2, 1.2f, 1.2f, p);
            }
        }
        private void bush(Canvas c, float x, float y, float s) {
            for (int i = 0; i < 2; i++) {
                float k = s * (1 - .3f * i), up = y - 2.4f * i * s;
                fill(i == 0 ? leaf : by(0xff5e9984, 0xff31486e));
                begin(x + (i * 1.4f - 8) * k, up);
                q.cubicTo(x - 9 * k, up - 5 * k, x - 4 * k, up - 7 * k, x - 2.4f * k, up - 5.4f * k);
                q.cubicTo(x - 1 * k, up - 9 * k, x + 5 * k, up - 8 * k, x + 4.6f * k, up - 4.4f * k);
                q.cubicTo(x + 9 * k, up - 5 * k, x + 9 * k, up - 1 * k, x + 8 * k, up);
                end(c);
            }
        }
        /** Whoever has always lived here, looking at the sea. */
        private void cat(Canvas c, float x, float y) {
            // At night the moon finds one edge of it.
            if (night) cat(c, x + .9f, y - .5f, 0xffa9b8ee);
            cat(c, x, y, by(0xff26315f, 0xff10163a));
        }
        private void cat(Canvas c, float x, float y, int coat) {
            fill(coat);
            begin(x - 3.4f, y);
            q.cubicTo(x - 4.6f, y - 6, x - 1.6f, y - 7, x - 1.8f, y - 10);
            q.lineTo(x - 2.2f, y - 14.6f);
            q.lineTo(x + .2f, y - 13);
            q.lineTo(x + 2.2f, y - 13);
            q.lineTo(x + 4.4f, y - 14.6f);
            q.lineTo(x + 4.4f, y - 10.6f);
            q.cubicTo(x + 4.2f, y - 8.4f, x + 3.4f, y - 8, x + 3.6f, y - 6);
            q.lineTo(x + 4, y);
            end(c);
            begin(x - 2, y - .8f);
            q.cubicTo(x - 9, y + .4f, x - 10.6f, y - 4, x - 7.6f, y - 6);
            trace(c, 1.7f, coat);
        }
        /** Home, with its light on. */
        private void harbor(Canvas c, float cx, float cy) {
            island(c, cx, cy + 32, 4.4f);
            cypress(c, cx - 41, cy + 30, 25);
            // The village fits behind the pictures that are about to arrive.
            house(c, cx - 25, cy + 27, 11, 20, 0);
            house(c, cx - 14, cy + 28, 11, 16, 2);
            house(c, cx - 3, cy + 28, 10, 12, 3);
            if (night) {
                shader(new RadialGradient(cx + 29.5f, cy - 18.6f, 20, 0x70ffca65, 0x00ffca65, CLAMP));
                c.drawCircle(cx + 29.5f, cy - 18.6f, 20, p);
            }
            fill(lit(0xfffff3dc, .3f));
            shape(c, cx + 25, cy - 12, cx + 34, cy - 12, cx + 37, cy + 32, cx + 22, cy + 32);
            fill(lit(0xffef5f43, .3f));
            shape(c, cx + 24.4f, cy - 3, cx + 34.6f, cy - 3, cx + 35.5f, cy + 9, cx + 23.5f, cy + 9);
            shape(c, cx + 22.9f, cy + 19, cx + 36.1f, cy + 19, cx + 36.6f, cy + 26, cx + 22.4f, cy + 26);
            fill(0x33402460);
            shape(c, cx + 25, cy - 12, cx + 28, cy - 12, cx + 27, cy + 32, cx + 22, cy + 32);
            fill(fore);
            c.drawRect(cx + 22, cy - 14.6f, cx + 37, cy - 11.6f, p);
            fill(0xffffe6a0);
            c.drawRoundRect(cx + 25.4f, cy - 23, cx + 33.6f, cy - 14.4f, 1, 1, p);
            fill(by(0xffe94c3e, 0xffcc5954));
            begin(cx + 23.4f, cy - 22.6f);
            q.quadTo(cx + 29.5f, cy - 33, cx + 35.6f, cy - 22.6f);
            end(c);
        }

        // What moves

        @Override void play(Canvas c, float t, float touch) {
            sheet(c, MAP, -half - 1, -1, half + 1, high + 1);
            float leg = Lesson.at(t, 1, 2.4f) * first + Lesson.at(t, 3.7f, 2.7f) * (1 - first);
            if (sailing) route(c, leg);
            for (int i = 0; i < 3; i++) sheet(c, LAND + i, sx[i] - 62, sy[i] - 54, sx[i] + 62, sy[i] + 60);

            // The button on the post.
            float ring = Math.max(0, Math.min(1, (t - .45f) / .8f)), press = sin(PI * Math.max(0, Math.min(1, (t - .4f) / .4f)));
            float bx = sx[0] + 20, by = sy[0] + 15;
            if (ring > 0 && ring < 1) {
                fill(Ui.alpha(u.accent, .4f * (1 - ring)));
                c.drawCircle(bx, by, 13 + 13 * ring, p);
            }
            fill(u.surface);
            c.drawCircle(bx, by, 15.4f * (1 - .1f * press), p);
            fill(u.accent);
            c.drawCircle(bx, by, 13 * (1 - .1f * press), p);
            glyph(c, share, bx, by, 15);

            float hop = Math.max(0, Math.min(1, (t - 3.1f) / .8f)), grow = 1 + .16f * sin(PI * hop) * (1 - hop);
            float ax = sx[1] - 26, ay = sy[1] - 20.2f - 7 * swell(hop);
            if (hop > 0 && hop < 1) {
                fill(Ui.alpha(u.accent, .34f * (1 - hop)));
                float o = 13 + 12 * hop;
                c.drawRoundRect(ax - o, ay - o, ax + o, ay + o, 10, 10, p);
            }
            c.save();
            c.translate(ax, ay);
            c.scale(grow, grow);
            c.translate(-12, -12);
            sheet(c, APP, 0, 0, 24, 24);
            c.restore();
            fill(u.ink);
            p.setTypeface(u.heavy);
            p.setTextSize(9);
            p.setTextAlign(android.graphics.Paint.Align.CENTER);
            c.drawText("Riva", ax, sy[1] + 1.8f, p);

            // The pictures come home, one after the other.
            for (int i = 0; i < 3; i++) {
                float f = 1 - Lesson.at(t, .1f, .3f) + Lesson.pop(t, 6 + i * .16f);
                if (f <= .01f) continue;
                c.save();
                c.translate(sx[2] - 16 + i * 14, sy[2] + 12 - (i == 1 ? 7 : 0) + 16 * (1 - Math.min(1, f)));
                c.rotate(-13 + i * 13);
                c.scale(f, f);
                sheet(c, PHOTO + i, -16, -20, 18, 21);
                c.restore();
            }
            float seal = 1 - Lesson.at(t, .1f, .3f) + Lesson.seal(t, 6.7f);
            if (seal > .01f) {
                c.save();
                c.translate(sx[2] + 24, sy[2] + 29);
                c.scale(seal, seal);
                Forms.trace(q, Forms.Kind.SHELL, Forms.Kind.SHELL, 0, 0, 0, 13, 0);
                fill(u.surface);
                c.drawPath(q, p);
                Forms.trace(q, Forms.Kind.SHELL, Forms.Kind.SHELL, 0, 0, 0, 10.6f, 0);
                fill(u.sail);
                c.drawPath(q, p);
                glyph(c, tick, 0, 0, 13);
                c.restore();
            }
            if (sailing) boat(c, t, leg, ax, ay);
        }
        private void glyph(Canvas c, RivaIcon icon, float cx, float cy, float size) {
            c.save();
            c.translate(cx - size / 2, cy - size / 2);
            c.scale(size / 24, size / 24);
            icon.draw(c);
            c.restore();
        }
        private void route(Canvas c, float leg) {
            float here = leg * far[POINTS - 1], next = 0;
            for (int i = 1; i < POINTS; i++) for (; next <= far[i]; next += 8.8f) {
                // Not under the hull.
                if (Math.abs(next - here) < 24) continue;
                float g = (next - far[i - 1]) / Math.max(.01f, far[i] - far[i - 1]), dx = x[i - 1] + (x[i] - x[i - 1]) * g, dy = y[i - 1] + (y[i] - y[i - 1]) * g;
                boolean sailed = next <= here;
                fill(sailed ? u.sail : Ui.alpha(night ? 0xffcfe0ff : Ui.mix(water, fore, .35f), .5f));
                c.drawCircle(dx, dy, sailed ? 2.1f : 1.7f, p);
            }
        }
        /** In front of everything: it goes into the icon at ax, ay, which is the same boat, and comes out on the other side of the island. */
        private void boat(Canvas c, float t, float leg, float ax, float ay) {
            boolean back = t >= 3.6f;
            float in = back ? 0 : Lesson.at(t, 3.05f, .45f), size = back ? Lesson.spring(t, 3.7f, .8f) : 1 - in, here = leg * far[POINTS - 1];
            if (size < .02f) return;
            int at = back ? HALF : 0, end = at + HALF - 1;
            while (at < end - 1 && far[at + 1] <= here) at++;
            float f = Math.min(1, (here - far[at]) / Math.max(.01f, far[at + 1] - far[at]));
            float bx = x[at] + (x[at + 1] - x[at]) * f, by = y[at] + (y[at + 1] - y[at]) * f + .7f * sin(t * 2);
            float bow = back ? -side() : side(), going = Math.min(1, 4 * Math.min(leg, 1 - leg));
            c.save();
            c.translate(bx + (ax - bx) * in, by + (ay - by) * in);
            c.scale(size, size);
            fill(Ui.alpha(night ? 0xffcfe0ff : 0xffffffff, by(204, 102) / 255f * (1 - in)));
            wave(c, -17, .6f, 34, 2.2f);
            wave(c, -13 - bow * 15 * going, 2.6f, 26, 1.6f);
            c.scale(bow, 1);
            sail.draw(c, 0, 0, .36f, 1.6f * sin(t * 1.8f) - 2 * going, .3f + .6f * going);
            c.restore();
        }
    }
}
