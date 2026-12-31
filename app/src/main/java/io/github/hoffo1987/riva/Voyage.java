package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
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
    private static final int ART = 104, GAP = 40;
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
        u.pad(rows, 16, 16, 16, 18);
        for (int i = 0; i < 3; i++) {
            if (i > 0) u.gap(rows, u.tight() ? 24 : GAP);
            View place = places[i] = new View(u.a);
            LinearLayout text = u.col();
            u.add(text, u.text(words[i][0], 16, true, u.ink));
            u.gap(text, 3);
            u.add(text, u.text(words[i][1], 14, false, u.muted));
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
        private static final int MAP = 0, LAND = 1, APP = 4, PHOTO = 5, POINTS = 220;
        private final Ui u;
        private final Drawable app;
        private final RivaIcon share, tick;
        private final RivaSail sail;
        private final boolean sailing;
        private final float[] sx = new float[3], sy = new float[3], x = new float[POINTS], y = new float[POINTS], far = new float[POINTS];
        private float high = 400;
        /** Where the route passes behind the second stop, from 0 to 1. */
        private float behind = .5f;

        Chart(Ui u, Drawable app, boolean sailing) {
            super(u, Hour.DAY, Hour.NIGHT);
            this.u = u;
            this.app = app;
            this.sailing = sailing;
            app.setBounds(0, 0, 96, 96);
            share = new RivaIcon("share", u.onAccent, 24);
            tick = new RivaIcon("tick", u.dark ? 0xff2a1408 : 0xffffffff, 24);
            sail = new RivaSail(u);
        }
        @Override float story() { return 7.8f; }
        @Override float[] whole(int w, int h) {
            high = h / u.density;
            return new float[]{0, high / 2, high};
        }
        @Override void release() { super.release(); if (sail != null) sail.release(); }
        void stop(int i, float atX, float atY) { sx[i] = atX; sy[i] = atY; }

        /** Across the free water between two stops, and behind the second one. */
        void route() {
            float a = (sy[0] + sy[1]) / 2 + 3, b = (sy[1] + sy[2]) / 2 + 3;
            int n = 0;
            n = curve(n, 80, sx[0] + 10 * side(), a - 34, sx[0] + 14 * side(), a + 6, sx[1] - 70 * side(), a - 4, sx[1] - 6 * side(), a + 14);
            int in = n;
            n = curve(n, 60, sx[1] - 6 * side(), a + 14, sx[1] + 34 * side(), sy[1] - 10, sx[1] + 34 * side(), sy[1] + 20, sx[1] - 4 * side(), b - 12);
            curve(n, 80, sx[1] - 4 * side(), b - 12, sx[1] - 50 * side(), b + 10, sx[2] + 90 * side(), b + 4, sx[2] + 14 * side(), b + 2);
            for (int i = 1; i < POINTS; i++) far[i] = far[i - 1] + (float) Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]);
            behind = far[in] / Math.max(1, far[POINTS - 1]);
        }
        /** 1 when the first stop is on the left. */
        private float side() { return sx[0] <= sx[1] ? 1 : -1; }
        private int curve(int from, int count, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy) {
            for (int i = 0; i < count; i++) {
                float f = i / (count - 1f), g = 1 - f;
                x[from + i] = g * g * g * ax + 3 * g * g * f * bx + 3 * g * f * f * cx + f * f * f * dx;
                y[from + i] = g * g * g * ay + 3 * g * g * f * by + 3 * g * f * f * cy + f * f * f * dy;
            }
            return from + count;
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
            // Depths around the land.
            for (int k = 0; k < 3; k++) for (int i = 0; i < 3; i++) {
                fill(night ? 0x14a9d6ff : k == 0 ? 0x40ffffff : 0x59ffffff);
                blob(sx[i], sy[i] + 26, 74 - k * 11, 44 - k * 9, i * 2.1f + k * .5f);
                c.drawPath(q, p);
            }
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
        /** A coast line that is never a perfect ellipse. */
        private void blob(float cx, float cy, float a, float b, float seed) {
            q.rewind();
            for (int i = 0; i <= 40; i++) {
                double at = i * Math.PI / 20;
                float k = 1 + .06f * sin((float) at * 3 + seed) + .035f * sin((float) at * 5 - seed * 2);
                float px = cx + a * k * (float) Math.cos(at), py = cy + b * k * (float) Math.sin(at);
                if (i == 0) q.moveTo(px, py); else q.lineTo(px, py);
            }
            q.close();
        }
        private void island(Canvas c, float cx, float cy, float seed) {
            fill(night ? 0x55cfe0ff : 0xd9ffffff);
            blob(cx, cy, 51, 19, seed);
            c.drawPath(q, p);
            fill(lit(0xffd99a72, .1f));
            blob(cx, cy + 1.6f, 47.6f, 16.4f, seed);
            c.drawPath(q, p);
            fill(lit(0xffffe0ae, .16f));
            blob(cx, cy - 1, 47, 15.4f, seed);
            c.drawPath(q, p);
            fill(by(0xff8dbd8c, 0xff2c4a62));
            blob(cx - 5, cy - 4.4f, 36, 9.4f, seed + 1);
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
            cypress(c, cx + 34, cy + 29, 25);
            fill(by(0x44503a50, 0x66080a24));
            c.drawOval(cx - 24, cy + 27, cx + 30, cy + 35, p);
            fill(by(0xff101d44, 0xff0a1028));
            c.drawRoundRect(cx - 21, cy - 47, cx + 21, cy + 32, 8, 8, p);
            fill(by(0xffffb18a, 0xff8a6a86));
            c.drawRoundRect(cx + 19.6f, cy - 40, cx + 21, cy + 25, .7f, .7f, p);
            c.save();
            q.rewind();
            q.addRoundRect(cx - 18.6f, cy - 44.6f, cx + 18.6f, cy + 29.6f, 5.8f, 5.8f, android.graphics.Path.Direction.CW);
            c.clipPath(q);
            fill(u.surface);
            c.drawRect(cx - 19, cy - 45, cx + 19, cy + 30, p);
            fill(Ui.mix(u.sun, 0xffffffff, .2f));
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
            cypress(c, cx - 37, cy + 29, 22);
            house(c, cx + 25, cy + 30, 15, 17, 1);
            fill(by(0x44503a50, 0x66080a24));
            c.drawOval(cx - 34, cy + 28, cx + 32, cy + 35, p);
            line(c, cx - 18, cy + 2, cx - 18, cy + 31, 3.4f, by(0xff8a5a5c, 0xff2a2648));
            line(c, cx + 18, cy + 2, cx + 18, cy + 31, 3.4f, by(0xff8a5a5c, 0xff2a2648));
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
        /** Home, with its light on. */
        private void harbor(Canvas c, float cx, float cy) {
            island(c, cx, cy + 32, 4.4f);
            cypress(c, cx - 38, cy + 30, 24);
            house(c, cx - 33, cy + 31, 14, 21, 0);
            house(c, cx - 19, cy + 32, 13, 17, 2);
            house(c, cx - 6, cy + 32, 12, 13, 3);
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
            float leg = Lesson.at(t, 1, 2.4f) * behind + Lesson.at(t, 3.7f, 2.7f) * (1 - behind);
            if (sailing) route(c, t, leg);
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
            float seal = 1 - Lesson.at(t, .1f, .3f) + Lesson.pop(t, 6.7f);
            if (seal > .01f) {
                c.save();
                c.translate(sx[2] + 24, sy[2] + 29);
                c.scale(seal, seal);
                Forms.trace(q, Forms.Kind.SHELL, Forms.Kind.SHELL, 0, 0, 0, 13, 0);
                fill(u.surface);
                c.drawPath(q, p);
                Forms.trace(q, Forms.Kind.SHELL, Forms.Kind.SHELL, 0, 0, 0, 10.6f, 0);
                fill(u.sun);
                c.drawPath(q, p);
                glyph(c, tick, 0, 0, 13);
                c.restore();
            }
        }
        private void glyph(Canvas c, RivaIcon icon, float cx, float cy, float size) {
            c.save();
            c.translate(cx - size / 2, cy - size / 2);
            c.scale(size / 24, size / 24);
            icon.draw(c);
            c.restore();
        }
        private void route(Canvas c, float t, float leg) {
            float all = far[POINTS - 1], here = leg * all, next = 0;
            int at = 0;
            for (int i = 0; i < POINTS; i++) {
                if (far[i] <= here) at = i;
                if (far[i] < next) continue;
                next = far[i] + 8.6f;
                boolean sailed = far[i] <= here;
                fill(sailed ? u.sun : Ui.alpha(night ? 0xffcfe0ff : Ui.mix(water, fore, .35f), .5f));
                c.drawCircle(x[i], y[i], sailed ? 2.1f : 1.7f, p);
            }
            int to = Math.min(POINTS - 1, at + 1);
            float f = to == at ? 0 : (here - far[at]) / Math.max(.01f, far[to] - far[at]);
            float bx = x[at] + (x[to] - x[at]) * f, by = y[at] + (y[to] - y[at]) * f + .7f * sin(t * 2);
            // The bow turns while the boat is behind the second stop.
            float turn = side() * (1 - 2 * Lesson.at(leg, behind - .02f, .12f)), going = Math.min(1, 4 * Math.min(leg, 1 - leg));
            fill(night ? 0x66cfe0ff : 0xccffffff);
            wave(c, bx - 17, by + .6f, 34, 2.2f);
            wave(c, bx - 13 - turn * 15 * going, by + 2.6f, 26, 1.6f);
            c.save();
            c.translate(bx, by);
            c.scale(Math.abs(turn) < .12f ? .12f : turn, 1);
            sail.draw(c, 0, 0, .36f, 1.6f * sin(t * 1.8f) - 2 * going, .3f + .6f * going);
            c.restore();
        }
    }
}
