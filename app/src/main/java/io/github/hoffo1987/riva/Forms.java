package io.github.hoffo1987.riva;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;

/** Shapes found on a beach. Each is a radius by angle, so any two can melt into each other. */
final class Forms {
    enum Kind { BUOY, SHELL, SUN, STARFISH, HELM, SAIL, PEBBLE, KITE, ROCK, FAN, DROP }

    private static final int STEPS = 120;
    /** Read many times a frame while two shapes melt. */
    private static final float[][] REACH = new float[Kind.values().length][];

    private Forms() {}

    static float radius(Kind k, double a) {
        switch (k) {
            case SHELL: return lobes(a, 8, .15, .05);
            case SUN: return lobes(a, 12, .1, .08);
            case STARFISH: return (float) (.69 + .31 * Math.pow(.5 + .5 * Math.cos(5 * (a + Math.PI / 2)), 1.12));
            case HELM: return lobes(a + Math.PI / 4, 4, .25, .16);
            case SAIL: return (float) (.83 + .15 * Math.cos(3 * (a + Math.PI / 2)) + .02 * Math.cos(6 * a));
            case PEBBLE: return round(a, 3.4);
            case KITE: return round(a, 1.6);
            case ROCK: return (float) (.94 + .035 * Math.cos(2 * a + .9) + .03 * Math.cos(3 * a - .8) + .012 * Math.cos(5 * a + 2));
            case FAN:
                // Ribs on the open side of the shell, a plain hinge below.
                double open = .5 - .5 * Math.sin(a);
                return (float) (.9 + (lobes(a, 14, .13, .06) - .9) * open * open * (3 - 2 * open));
            case DROP: return (float) (.86 + .045 * Math.sin(a) + .185 * Math.exp(7 * (-Math.sin(a) - 1)));
            default: return 1;
        }
    }
    /** Full petals with soft valleys between them. */
    private static float lobes(double a, int n, double deep, double soft) {
        double c = Math.cos(n * a / 2), low = Math.sqrt(soft);
        return (float) (1 - deep + deep * (Math.sqrt(c * c * (1 - soft) + soft) - low) / (1 - low));
    }
    private static float round(double a, double n) {
        double c = Math.cos(a), s = Math.sin(a), soft = .012, full = Math.pow(Math.pow(1 + soft, n / 2) + Math.pow(soft, n / 2), -1 / n);
        return (float) (Math.pow(Math.pow(c * c + soft, n / 2) + Math.pow(s * s + soft, n / 2), -1 / n) / full);
    }

    private static float[] reach(Kind k) {
        float[] r = REACH[k.ordinal()];
        if (r != null) return r;
        r = new float[STEPS];
        for (int i = 0; i < STEPS; i++) r[i] = radius(k, 2 * Math.PI * i / STEPS);
        return REACH[k.ordinal()] = r;
    }

    /** Closed curve between two shapes. turn in degrees. */
    static void trace(Path out, Kind from, Kind to, float t, float cx, float cy, float r, float turn) {
        out.rewind();
        double base = Math.toRadians(turn);
        float px = 0, py = 0;
        float[] one = reach(from), two = reach(to);
        for (int i = 0; i <= STEPS + 1; i++) {
            int k = i % STEPS;
            double a = 2 * Math.PI * k / STEPS + base;
            float reach = r * (one[k] * (1 - t) + two[k] * t);
            float x = cx + reach * (float) Math.cos(a), y = cy + reach * (float) Math.sin(a);
            if (i == 1) out.moveTo((px + x) / 2, (py + y) / 2);
            else if (i > 1) out.quadTo(px, py, (px + x) / 2, (py + y) / 2);
            px = x;
            py = y;
        }
        out.close();
    }

    /** Shape as a background. It also gives the view its outline and its ripple mask. */
    static final class Fill extends Drawable {
        final Kind kind;
        final int color;
        private final boolean deep;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), rim;
        private final Path path = new Path(), edge = new Path();

        Fill(Kind kind, int color) { this(kind, color, false); }
        /** deep: light falls on it from above, as on a pebble that is still wet. */
        Fill(Kind kind, int color, boolean deep) {
            this.kind = kind;
            this.color = color;
            this.deep = deep;
            rim = deep ? new Paint(Paint.ANTI_ALIAS_FLAG) : null;
            p.setColor(color);
        }
        @Override protected void onBoundsChange(Rect b) {
            float x = b.exactCenterX(), y = b.exactCenterY(), r = Math.min(b.width(), b.height()) / 2f;
            trace(path, kind, kind, 0, x, y, r, 0);
            if (!deep || r <= 0) return;
            // Tones of the same color, never gray: the shape stays flat, only its light changes.
            boolean pale = Color.luminance(color) > .55f, night = Color.luminance(color) < .1f;
            int light = tone(color, pale ? .5f : .86f, night ? 1.42f : 1.14f), shade = tone(color, pale ? 1.42f : 1.08f, pale ? .985f : .86f);
            p.setShader(new LinearGradient(x - .35f * r, y - r, x + .35f * r, y + r, new int[]{light, color, shade}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
            float wide = Math.max(1, r * .045f);
            trace(edge, kind, kind, 0, x, y, r - wide / 2, 0);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(wide);
            // A pale shape on a white card is held by a line of its own color, a deep one catches the light on top.
            int line = pale ? tone(color, 3.2f, .93f) : 0xffffffff;
            rim.setShader(new LinearGradient(x, y - r, x, y + r, Ui.alpha(line, pale ? .22f : .34f), Ui.alpha(line, pale ? .85f : .03f), Shader.TileMode.CLAMP));
        }
        private static int tone(int color, float vivid, float bright) {
            float[] hsv = new float[3];
            Color.colorToHSV(color, hsv);
            hsv[1] = Math.min(1, hsv[1] * vivid);
            hsv[2] = Math.min(1, hsv[2] * bright);
            return Color.HSVToColor(hsv);
        }
        @Override public void draw(Canvas c) {
            c.drawPath(path, p);
            if (deep) c.drawPath(edge, rim);
        }
        @Override public void setAlpha(int alpha) {
            p.setAlpha(alpha);
            if (deep) rim.setAlpha(alpha);
            invalidateSelf();
        }
        @Override public void setColorFilter(ColorFilter f) {
            p.setColorFilter(f);
            if (deep) rim.setColorFilter(f);
            invalidateSelf();
        }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public void getOutline(Outline o) {
            if (Build.VERSION.SDK_INT >= 30) o.setPath(path);
            else o.setOval(getBounds());
            o.setAlpha(0);
        }
    }
}
