package io.github.hoffo1987.riva;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * Riva's own icons, on a 24 unit grid. One hand for all: a line of the same weight, soft corners, and sea inside
 * every closed shape. The water is the second tone; it rises under the finger, breaks on release and settles.
 * A glyph owns no animator: while a gesture lasts, each frame asks for the next one, and then nothing moves.
 */
class RivaIcon extends Drawable {
    private static final float WEIGHT = 1.8f, SEA = .44f, PI = (float) Math.PI;
    /** One gesture, from the finger that leaves to the still picture. */
    private static final int MILLIS = 640;

    private String name, was;
    private final int size;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();
    private final Path wave = new Path(), wet = new Path();
    private int color, water, inset, opacity = 255;
    private float active, reveal = 1;
    private long since;
    private boolean landing, falling, soaked;
    /** press: under the finger. q: time of the gesture, 1 at rest. swing: a decaying sway. bump: there and back. */
    float press, q = 1, swing, bump;

    RivaIcon(String name, int color, int size) {
        this.name = name;
        this.color = water = color;
        this.size = size;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        setBounds(0, 0, size, size);
    }

    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void setAlpha(int alpha) { opacity = alpha; invalidateSelf(); }
    @Override public int getAlpha() { return opacity; }
    @Override public void setColorFilter(ColorFilter filter) { p.setColorFilter(filter); invalidateSelf(); }
    @Override public ColorFilter getColorFilter() { return p.getColorFilter(); }
    @Override public void setTint(int tint) { color = water = tint; invalidateSelf(); }

    /** The color of the water, when it is not that of the line. */
    RivaIcon sea(int tone) { water = tone; return this; }

    void selection(float amount, int tone, int cutout) {
        if (amount == active && color == tone && inset == cutout) return;
        active = amount;
        color = tone;
        inset = cutout;
        soaked = false;
        invalidateSelf();
    }

    /** 0 to 1 while the finger is down, back to 0 after. The first step back starts the gesture. */
    void pressure(float value) {
        if (press == value) return;
        if (value > press) falling = false;
        else if (!falling && press > .3f) {
            falling = true;
            start(false);
        }
        press = value;
        soaked = false;
        invalidateSelf();
    }

    /** A tick draws itself with this value. Everything else makes its entrance once, when the value starts from 0. */
    void reveal(float value) {
        if (value < .5f && since == 0 && !name.equals("tick")) start(true);
        reveal = value;
        invalidateSelf();
    }

    /** Becomes another icon. Shapes that belong together melt, the others change places. */
    void turn(String next, int tone, int sea) {
        color = tone;
        water = sea;
        if (!next.equals(name)) {
            was = name;
            name = next;
            start(true);
        }
        soaked = false;
        invalidateSelf();
    }

    private void start(boolean arrives) {
        since = SystemClock.uptimeMillis();
        landing = arrives;
        soaked = false;
        if (!arrives) was = null;
    }

    /** Look at controls and their immediate rows, skipping independently clickable children. */
    static RivaIcon find(View host) {
        return find(host, 2);
    }

    private static RivaIcon find(View host, int depth) {
        if (host instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) host;
            for (int i = 0; depth > 0 && i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.isClickable() || child.getVisibility() != View.VISIBLE) continue;
                RivaIcon icon = find(child, depth - 1);
                if (icon != null) return icon;
            }
        } else if (host instanceof ImageView) {
            Drawable drawable = ((ImageView) host).getDrawable();
            if (drawable instanceof RivaIcon) return (RivaIcon) drawable;
        } else if (host instanceof TextView) {
            for (Drawable drawable : ((TextView) host).getCompoundDrawablesRelative())
                if (drawable instanceof RivaIcon) return (RivaIcon) drawable;
        }
        return null;
    }

    /** Alternate ink pass inside the navigation bar's moving mask. */
    void drawOnSurface(Canvas c, int ink, int cutout) {
        int base = color, sea = water, detail = inset;
        color = water = ink;
        inset = cutout;
        draw(c);
        color = base;
        water = sea;
        inset = detail;
    }

    @Override public void draw(Canvas c) {
        Rect bounds = getBounds();
        if (bounds.isEmpty() || opacity == 0) return;
        q = since == 0 ? 1 : (SystemClock.uptimeMillis() - since) / (float) MILLIS;
        if (q >= 1) {
            q = 1;
            if (since != 0) soaked = false;
            since = 0;
            was = null;
            landing = false;
        }
        float rest = (1 - q) * (1 - q);
        swing = q == 1 ? 0 : (float) Math.sin(3 * PI * q) * rest;
        bump = q == 1 ? 0 : (float) Math.sin(PI * Math.sqrt(q));
        int save = c.save();
        float scale = Math.min(bounds.width(), bounds.height()) / 24f;
        c.translate(bounds.exactCenterX(), bounds.exactCenterY());
        c.scale(scale, scale);
        c.translate(-12, -12);
        paint(c);
        c.restoreToCount(save);
        if (since != 0) invalidateSelf();
    }

    void paint(Canvas c) {
        p.setStrokeWidth(WEIGHT);
        line();
        if (was == null || family(was).equals(family(name))) { render(c, name); return; }
        // Two strangers: the old one sinks, the new one surfaces.
        float half = q / .36f, out = opacity;
        int save = c.save();
        if (half < 1) {
            c.scale(1 - .45f * half, 1 - .45f * half, 12, 12);
            opacity = Math.round(out * (1 - half));
            line();
            render(c, was);
        } else {
            float in = spring((q - .36f) / .64f);
            c.scale(.55f + .45f * in, .55f + .45f * in, 12, 12);
            opacity = Math.round(out * Math.min(1, (q - .36f) / .2f));
            line();
            render(c, name);
        }
        opacity = Math.round(out);
        c.restoreToCount(save);
    }

    private static String family(String name) {
        switch (name) {
            case "liked": return "heart";
            case "pause": return "play";
            case "close": return "plus";
            case "list": return "grid";
            case "hidden": return "eye";
            default: return name;
        }
    }
    /** Where two shapes of a family stand: 0 is the first, 1 the second, which has this name. */
    private float side(String second, float done) {
        float to = second.equals(name) ? 1 : 0;
        return was == null ? to : to + (1 - 2 * to) * (1 - done);
    }

    // Tools

    static float spring(float x) { return Motion.LIVELY.getInterpolation(x); }
    /** Smooth passage from 0 to 1 while the gesture goes from a to b. */
    float part(float a, float b) {
        float t = Math.max(0, Math.min(1, (q - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    private void paint(Paint.Style style, int tone, float amount) {
        p.setStyle(style);
        p.setColor(tone);
        p.setAlpha(Math.round(Color.alpha(tone) * (opacity / 255f) * Math.max(0, Math.min(1, amount))));
    }
    private void line() { paint(Paint.Style.STROKE, color, 1); }
    private void line(float amount) { paint(Paint.Style.STROKE, color, amount); }
    /** A stroke that has no water to hold, in the color of the water: every glyph has its two tones. */
    private void second(float amount) { paint(Paint.Style.STROKE, water, amount); }
    private void solid(float amount) { paint(Paint.Style.FILL, color, amount); }

    private void dot(Canvas c, float x, float y, float radius) {
        solid(1);
        c.drawCircle(x, y, radius, p);
        line();
    }

    /** A block with the soft corners of a pebble: the curve starts early and never shows where. */
    void block(float l, float t, float r, float b, float round) {
        float e = Math.min(round * 1.32f, Math.min(r - l, b - t) / 2), k = e * .3f;
        path.moveTo(l + e, t);
        path.lineTo(r - e, t);
        path.cubicTo(r - k, t, r, t + k, r, t + e);
        path.lineTo(r, b - e);
        path.cubicTo(r, b - k, r - k, b, r - e, b);
        path.lineTo(l + e, b);
        path.cubicTo(l + k, b, l, b - k, l, b - e);
        path.lineTo(l, t + e);
        path.cubicTo(l, t + k, l + k, t, l + e, t);
        path.close();
    }
    private void only(float l, float t, float r, float b, float round) {
        path.rewind();
        block(l, t, r, b, round);
    }

    /** Fills path up to y with water. At rest the shape of the water is kept, so a still icon is two plain paths. */
    private void pour(Canvas c, float y, float amount) {
        if (!soaked) {
            float h = 1.45f + 1.4f * Math.abs(swing) + .4f * press;
            y -= 1.3f * press + 1.6f * swing;
            // Two crests cross the shape before the sea is flat again.
            float x = -24 + 6.4f * 4 * (1 - (1 - q) * (1 - q));
            wave.rewind();
            wave.moveTo(x, y);
            for (int i = 0; x < 26; i++, x += 6.4f) wave.quadTo(x + 3.2f, y + (i % 2 == 0 ? -h : h), x + 6.4f, y);
            wave.lineTo(x, 30);
            wave.lineTo(-24, 30);
            wave.close();
            wet.op(wave, path, Path.Op.INTERSECT);
            soaked = since == 0 && press == 0;
        }
        paint(Paint.Style.FILL, water, amount);
        c.drawPath(wet, p);
    }
    /** Water, then the line. */
    private void body(Canvas c, float y) {
        pour(c, y, SEA);
        line();
        c.drawPath(path, p);
    }
    /** A body that fills up to the brim when it is chosen. */
    private void body(Canvas c, float y, float full) {
        if (full <= 0) { body(c, y); return; }
        if (full < 1) {
            int sea = water;
            soaked = false;
            water = Ui.mix(sea, color, full);
            pour(c, y - (y + 2) * full, SEA + (1 - SEA) * full);
            water = sea;
        } else {
            solid(1);
            c.drawPath(path, p);
        }
        line();
        c.drawPath(path, p);
    }

    /** Head of an arrow that points right at x, y. The tip is as soft as every other corner. */
    private void head(float x, float y, float reach) {
        path.moveTo(x - reach, y - reach);
        path.lineTo(x - 1.05f, y - 1.05f);
        path.quadTo(x, y, x - 1.05f, y + 1.05f);
        path.lineTo(x - reach, y + reach);
    }
    private void down(float x, float y, float reach) {
        path.moveTo(x - reach, y - reach);
        path.lineTo(x - 1.05f, y - 1.05f);
        path.quadTo(x, y, x + 1.05f, y - 1.05f);
        path.lineTo(x + reach, y - reach);
    }

    // The set

    /** Drops thrown by a full heart, where it leaves room for them: angle, distance, size. */
    private static final float[] SPLASH = {-1.57f, 11, 1.2f, -2.4f, 14, 1.5f, -.74f, 14, 1.5f, .72f, 13.4f, 1.6f, 2.42f, 13.4f, 1.6f, 1.05f, 12.4f, 1, 2.09f, 12.4f, 1};

    private void house(Canvas c) {
        float lift = active * (1 - active) * 4, roof = 2.75f - .7f * lift + 1.2f * press - .8f * swing;
        path.rewind();
        path.moveTo(3.1f, 11.3f);
        path.cubicTo(3.1f, 9.9f, 3.7f, 8.9f, 4.7f, 8.1f);
        path.lineTo(9.8f, roof + .85f);
        path.cubicTo(11.1f, roof - .28f, 12.9f, roof - .28f, 14.2f, roof + .85f);
        path.lineTo(19.3f, 8.1f);
        path.cubicTo(20.3f, 8.9f, 20.9f, 9.9f, 20.9f, 11.3f);
        path.lineTo(20.9f, 15.6f);
        path.cubicTo(20.9f, 19.4f, 19.4f, 20.9f, 15.6f, 20.9f);
        path.lineTo(8.4f, 20.9f);
        path.cubicTo(4.6f, 20.9f, 3.1f, 19.4f, 3.1f, 15.6f);
        path.close();
        body(c, 14.6f, active);
        // The same crest, engraved in the full house.
        if (active <= 0) return;
        paint(Paint.Style.STROKE, inset, active);
        float y = 15.4f - .9f * lift, crest = 1.3f + .9f * lift + 1.2f * swing;
        path.rewind();
        path.moveTo(7.4f, y);
        path.cubicTo(9.2f, y - crest, 10.4f, y - crest, 12, y);
        path.cubicTo(13.6f, y + crest, 14.8f, y + crest, 16.6f, y);
        c.drawPath(path, p);
    }

    private void folder(Canvas c) {
        float open = Math.max(active * (1 - active) * 4, Math.max(.65f * press, bump));
        path.rewind();
        path.moveTo(3.6f, 11);
        path.lineTo(3.6f, 7.7f);
        path.cubicTo(3.6f, 5, 4.6f, 4, 7.2f, 4);
        path.lineTo(8.6f, 4);
        path.cubicTo(10.9f, 4, 11.1f, 6.4f, 13.4f, 6.4f);
        path.lineTo(16.8f, 6.4f);
        path.cubicTo(19.4f, 6.4f, 20.4f, 7.4f, 20.4f, 10);
        path.lineTo(20.4f, 11);
        line();
        c.drawPath(path, p);
        if (open > .02f || active > 0) {
            // A sheet rises out of the opening folder, then tucks back inside.
            int save = c.save();
            c.rotate(4 * open, 12, 12);
            paint(Paint.Style.FILL, active > 0 ? color : water, Math.min(1, open * 1.4f + active));
            float top = 9.4f - .9f * active - 2.6f * open;
            c.drawRoundRect(6.6f, top, 17.4f, 12.2f, 1.6f, 1.6f, p);
            c.restoreToCount(save);
        }
        float top = 10.1f + open * 1.7f, lean = .75f * open;
        path.rewind();
        path.moveTo(5.2f - lean, top);
        path.lineTo(18.8f + lean, top);
        path.cubicTo(20.6f + lean, top, 21.5f + lean, top + 1, 21.2f + lean, top + 2.7f);
        path.lineTo(20.5f, 17.1f);
        path.cubicTo(20.1f, 19.4f, 18.9f, 20.4f, 16.6f, 20.4f);
        path.lineTo(7.4f, 20.4f);
        path.cubicTo(5.1f, 20.4f, 3.9f, 19.4f, 3.5f, 17.1f);
        path.lineTo(2.8f - lean, top + 2.7f);
        path.cubicTo(2.5f - lean, top + 1, 3.4f - lean, top, 5.2f - lean, top);
        path.close();
        body(c, 15.4f, active);
        if (active > 0) {
            paint(Paint.Style.STROKE, inset, active);
            c.drawLine(9.8f, 15.4f + .6f * open, 14.2f, 15.4f + .6f * open, p);
        }
    }

    /** Sliders. The knobs change ends when the tab is chosen, and go for a walk when it is pressed. */
    private void sliders(Canvas c, int count) {
        path.rewind();
        float r = count == 2 ? 3 : 2.3f;
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < count; i++) {
            float slide = active + (i % 2 == 0 ? 1 : -1) * active * (1 - active) * .68f;
            float to = 8.4f + slide * 7.2f + (1 - 2 * slide) * (press * 2.4f + 7.2f * bump);
            float x = i % 2 == 0 ? to : 24 - to, y = count == 2 ? 7.4f + 9.2f * i : 5.2f + 6.8f * i;
            if (pass == 0) {
                path.addCircle(x, y, r, Path.Direction.CW);
                line();
                if (x - r - 1.1f > 3.1f) c.drawLine(3.1f, y, x - r, y, p);
                if (x + r + 1.1f < 20.9f) c.drawLine(x + r, y, 20.9f, y, p);
            } else if (active > 0) {
                paint(Paint.Style.FILL, inset, active);
                c.drawCircle(x, y, 1.2f, p);
            }
            if (pass == 0 && i == count - 1) {
                paint(Paint.Style.FILL, active > 0 ? color : water, SEA + (1 - SEA) * active);
                c.drawPath(path, p);
                line();
                c.drawPath(path, p);
            }
        }
    }

    private void tick(Canvas c, float progress, float weight) {
        float a = Math.min(1, progress / .36f), b = Math.max(0, (progress - .36f) / .64f);
        p.setStrokeWidth(weight);
        path.rewind();
        path.moveTo(4.7f, 12.7f);
        path.quadTo(4.7f + 2.5f * a, 12.7f + 1.9f * a, 4.7f + 4.9f * a, 12.7f + 4.9f * a);
        // The long stroke leans back like a sail before it reaches the top.
        if (b > 0) path.quadTo(9.6f + 3.6f * b, 17.6f - 7 * b, 9.6f + 9.9f * b, 17.6f - 11.3f * b);
        c.drawPath(path, p);
        p.setStrokeWidth(WEIGHT);
    }

    private void heart(Canvas c) {
        boolean loved = "liked".equals(name), joy = loved && landing;
        float full = joy ? part(.04f, .42f) : side("liked", part(0, .5f));
        float beat = joy ? .74f + .26f * spring(q) : 1 - .1f * press + .09f * swing;
        int save = c.save();
        c.scale(beat, beat, 12, 12.6f);
        path.rewind();
        path.moveTo(12, 20.7f);
        path.cubicTo(11.2f, 20.7f, 2.8f, 15.7f, 2.8f, 9.3f);
        path.cubicTo(2.8f, 5.9f, 5.1f, 3.9f, 7.6f, 3.9f);
        path.cubicTo(9.6f, 3.9f, 11.1f, 4.9f, 12, 6.6f);
        path.cubicTo(12.9f, 4.9f, 14.4f, 3.9f, 16.4f, 3.9f);
        path.cubicTo(18.9f, 3.9f, 21.2f, 5.9f, 21.2f, 9.3f);
        path.cubicTo(21.2f, 15.7f, 12.8f, 20.7f, 12, 20.7f);
        path.close();
        body(c, 12.4f, full);
        c.restoreToCount(save);
        float splash = part(.24f, .8f);
        if (!joy || splash <= 0 || splash >= 1) return;
        solid(1);
        for (int i = 0; i < SPLASH.length; i += 3) {
            float far = SPLASH[i + 1] * (.62f + .38f * splash);
            c.drawCircle(12 + far * (float) Math.cos(SPLASH[i]), 12 + far * (float) Math.sin(SPLASH[i]), SPLASH[i + 2] * (1 - splash * splash), p);
        }
    }

    /** Four windows on one sea, or three lines of a list. */
    private void tiles(Canvas c) {
        boolean rows = "list".equals(name);
        float m = side("list", spring(q));
        if (was == null) m += (rows ? -1 : 1) * Math.min(1, .3f * press + bump);
        m = Math.max(0, Math.min(1, m));
        path.rewind();
        for (int i = 0; i < 4; i++) {
            boolean right = i % 2 == 1;
            float x = right ? 13.5f : 3.3f, y = i < 2 ? 3.3f : 13.5f, to = i < 2 ? 5.7f : 18.3f, l, t, r, b;
            l = x + ((right ? 9.6f : 3.9f) - x) * m;
            r = x + 7.2f + ((right ? 20.5f : 5.1f) - x - 7.2f) * m;
            t = y + (to - (right ? .01f : .6f) - y) * m;
            b = y + 7.2f + (to + (right ? .01f : .6f) - y - 7.2f) * m;
            if (r - l > .1f && b - t > .1f) block(l, t, r, b, 2.3f * (1 - m) + .5f * m);
            else { path.moveTo(l, to); path.lineTo(r, to); }
        }
        if (m < 1) pour(c, 17.4f, SEA * (1 - m));
        if (m > 0) { solid(m); c.drawPath(path, p); }
        line();
        c.drawPath(path, p);
        if (m <= .15f) return;
        float grow = (m - .15f) / .85f;
        paint(Paint.Style.FILL, water, grow);
        c.drawCircle(4.5f, 5.7f, 1.55f, p);
        c.drawCircle(4.5f, 18.3f, 1.55f, p);
        c.drawCircle(4.5f, 12, 1.55f * grow, p);
        line(grow);
        c.drawLine(9.6f, 12, 9.6f + 10.9f * grow, 12, p);
        line();
    }

    /** Two halves of a triangle that part into two pillars. */
    private void player(Canvas c) {
        float m = Math.max(0, Math.min(1.1f, side("pause", spring(q)))), in = m == 0 ? -.5f * press : 1.2f * press;
        solid(1);
        p.setStyle(Paint.Style.FILL_AND_STROKE);
        p.setStrokeWidth(3.9f);
        path.rewind();
        path.moveTo(7.4f, 6 + .2f * m);
        path.lineTo(12.6f - 4.7f * m + in, 9 - 2.8f * m);
        path.lineTo(12.6f - 4.7f * m + in, 15 + 2.8f * m);
        path.lineTo(7.4f, 18 - .2f * m);
        path.close();
        path.moveTo(12.5f + 3.6f * m - in, 8.95f - 2.75f * m);
        path.lineTo(17.8f - 1.2f * m, 12 - 5.8f * m);
        path.lineTo(17.8f - 1.2f * m, 12 + 5.8f * m);
        path.lineTo(12.5f + 3.6f * m - in, 15.05f + 2.75f * m);
        path.close();
        c.drawPath(path, p);
        p.setStrokeWidth(WEIGHT);
    }

    private void eye(Canvas c) {
        float shut = Math.max(0, Math.min(1, side("hidden", part(0, .5f)))), lid = Math.max(shut, Math.max(.45f * press, was == null ? bump : 0));
        float up = 5.2f + 9.6f * lid, low = 18.8f - 1.2f * lid;
        path.rewind();
        path.moveTo(2.5f, 12);
        path.cubicTo(6.4f, up - .9f, 17.6f, up - .9f, 21.5f, 12);
        path.cubicTo(17.6f, low + .9f, 6.4f, low + .9f, 2.5f, 12);
        path.close();
        if (lid < 1) {
            pour(c, 12.6f, SEA * (1 - lid));
            int save = c.save();
            c.clipPath(path);
            solid(1);
            c.drawCircle(12 + 1.6f * swing, 12, 3.1f, p);
            c.restoreToCount(save);
            line();
            c.drawPath(path, p);
        } else {
            line();
            path.rewind();
            path.moveTo(2.5f, 12);
            path.cubicTo(6.4f, low + .9f, 17.6f, low + .9f, 21.5f, 12);
            c.drawPath(path, p);
        }
        if (shut <= 0) return;
        line(shut);
        c.drawLine(12, 17.6f, 12, 17.6f + 2.4f * shut, p);
        c.drawLine(6.6f, 16.2f, 6.6f - 1.3f * shut, 16.2f + 2 * shut, p);
        c.drawLine(17.4f, 16.2f, 17.4f + 1.3f * shut, 16.2f + 2 * shut, p);
        line();
    }

    /** The arrow falls into the bay, the water rises, and the next one is already on its way. */
    private void download(Canvas c) {
        float fall = q == 1 ? 0 : part(0, .3f), back = q == 1 ? 1 : spring((q - .32f) / .68f);
        float high = q == 1 ? 0 : part(.12f, .34f) * (1 - part(.45f, 1));
        path.rewind();
        path.moveTo(3.2f, 14.6f);
        path.lineTo(3.2f, 16.2f);
        path.cubicTo(3.2f, 19.6f, 4.6f, 20.8f, 7.6f, 20.8f);
        path.lineTo(16.4f, 20.8f);
        path.cubicTo(19.4f, 20.8f, 20.8f, 19.6f, 20.8f, 16.2f);
        path.lineTo(20.8f, 14.6f);
        pour(c, 17.1f - 1.9f * high, SEA + .15f * high);
        line();
        c.drawPath(path, p);
        float dy = -1.6f * press, seen = 1;
        if (q < .32f) { dy += 6.4f * fall; seen = 1 - part(.16f, .3f); }
        else if (q < 1) { dy -= 7 * (1 - back); seen = part(.32f, .5f); }
        line(seen);
        path.rewind();
        path.moveTo(12, 3 + dy);
        path.lineTo(12, 13 + dy);
        down(12, 13.7f + dy, 4.2f);
        c.drawPath(path, p);
        line();
    }

    /** A clipboard that holds a link. The two halves are pulled apart by the finger and snap together. */
    private void paste(Canvas c) {
        only(3.6f, 4.4f, 20.4f, 21.2f, 4.2f);
        body(c, 16.2f);
        solid(1);
        c.drawRoundRect(7.6f, 2.2f - .5f * press, 16.4f, 6.6f - .5f * press, 2.2f, 2.2f, p);
        // The two halves of the link let go under the finger and snap shut.
        float apart = 1.7f * press - 1.5f * swing, size = 1 - .12f * press + .14f * bump;
        c.scale(size, size, 12, 13.6f);
        p.setStrokeWidth(1.6f);
        line();
        for (int i = -1; i <= 1; i += 2) {
            float x = 12 + i * apart;
            path.rewind();
            path.moveTo(x + i * 1.9f, 10.7f);
            path.lineTo(x + i * 2.3f, 10.7f);
            path.cubicTo(x + i * 6.1f, 10.7f, x + i * 6.1f, 16.5f, x + i * 2.3f, 16.5f);
            path.lineTo(x + i * 1.9f, 16.5f);
            c.drawPath(path, p);
        }
        c.drawLine(10.3f, 13.6f, 13.7f, 13.6f, p);
        p.setStrokeWidth(WEIGHT);
    }

    /** The arrow sails off to the right and comes back from the left. */
    private void share(Canvas c) {
        float go = q == 1 ? 0 : part(0, .34f), in = q == 1 ? 1 : spring((q - .36f) / .64f);
        float dx = -1.3f * press, seen = 1;
        if (q < .36f) { dx += 11 * go * go; seen = 1 - part(.12f, .34f); }
        else if (q < 1) { dx -= 9 * (1 - in); seen = part(.36f, .52f); }
        int all = opacity;
        opacity = Math.round(all * seen);
        c.translate(dx, -.35f * dx);
        path.rewind();
        path.moveTo(12.6f, 6.2f);
        path.cubicTo(12.6f, 4.3f, 14, 3.7f, 15.4f, 4.9f);
        path.lineTo(20.7f, 9.6f);
        path.cubicTo(21.7f, 10.5f, 21.7f, 11.6f, 20.7f, 12.5f);
        path.lineTo(15.4f, 17.2f);
        path.cubicTo(14, 18.4f, 12.6f, 17.8f, 12.6f, 15.9f);
        path.cubicTo(12.6f, 14.9f, 12.2f, 14.6f, 11.4f, 14.7f);
        path.cubicTo(8.4f, 15, 6.2f, 16.4f, 4.4f, 19);
        path.cubicTo(3.6f, 20.2f, 2.4f, 19.8f, 2.5f, 18.4f);
        path.cubicTo(2.8f, 12.6f, 6.2f, 8.4f, 11.4f, 7.6f);
        path.cubicTo(12.2f, 7.5f, 12.6f, 7.2f, 12.6f, 6.2f);
        path.close();
        body(c, 12.2f);
        opacity = all;
        line();
    }

    private void trash(Canvas c) {
        path.rewind();
        path.moveTo(5, 8.7f);
        path.lineTo(18.9f, 8.7f);
        path.lineTo(18.1f, 17.6f);
        path.cubicTo(17.9f, 20, 16.7f, 21.1f, 14.4f, 21.1f);
        path.lineTo(9.6f, 21.1f);
        path.cubicTo(7.3f, 21.1f, 6.1f, 20, 5.9f, 17.6f);
        path.lineTo(5.1f, 8.7f);
        pour(c, 14.2f, SEA);
        path.rewind();
        path.moveTo(5.1f, 9.2f);
        path.lineTo(5.9f, 17.6f);
        path.cubicTo(6.1f, 20, 7.3f, 21.1f, 9.6f, 21.1f);
        path.lineTo(14.4f, 21.1f);
        path.cubicTo(16.7f, 21.1f, 17.9f, 20, 18.1f, 17.6f);
        path.lineTo(18.9f, 9.2f);
        line();
        c.drawPath(path, p);
        c.drawLine(10, 12, 10.2f, 16.8f, p);
        c.drawLine(14, 12, 13.8f, 16.8f, p);
        c.rotate(9 * press + 24 * bump, 20, 6);
        c.translate(0, -.5f * bump);
        c.drawLine(3.6f, 6, 20.4f, 6, p);
        path.rewind();
        path.moveTo(8.8f, 5.6f);
        path.cubicTo(9, 3.4f, 9.9f, 2.8f, 12, 2.8f);
        path.cubicTo(14.1f, 2.8f, 15, 3.4f, 15.2f, 5.6f);
        c.drawPath(path, p);
    }

    private void lens(Canvas c, boolean more) {
        // The lens goes around once, looking for something.
        float turn = 2 * PI * part(0, .85f), far = 1.9f * bump;
        c.translate(far * (float) Math.sin(turn), far * .8f * ((float) Math.cos(turn) - 1) + .6f * press);
        path.rewind();
        path.addCircle(10.6f, 10.6f, 7.3f, Path.Direction.CW);
        body(c, 12.2f);
        p.setStrokeWidth(2.3f);
        c.drawLine(16.6f, 16.6f, 20.4f, 20.4f, p);
        p.setStrokeWidth(WEIGHT);
        if (more) {
            c.drawLine(7.8f, 10.6f, 13.4f, 10.6f, p);
            c.drawLine(10.6f, 7.8f, 10.6f, 13.4f, p);
        }
    }

    private void bell(Canvas c) {
        int save = c.save();
        c.rotate(-7 * press + 22 * swing, 12, 3);
        path.rewind();
        path.moveTo(12, 3.1f);
        path.cubicTo(8.3f, 3.1f, 6, 5.9f, 6, 9.4f);
        path.cubicTo(6, 12.8f, 5.3f, 14, 4.3f, 15.2f);
        path.cubicTo(3.4f, 16.4f, 4, 17.6f, 5.5f, 17.6f);
        path.lineTo(18.5f, 17.6f);
        path.cubicTo(20, 17.6f, 20.6f, 16.4f, 19.7f, 15.2f);
        path.cubicTo(18.7f, 14, 18, 12.8f, 18, 9.4f);
        path.cubicTo(18, 5.9f, 15.7f, 3.1f, 12, 3.1f);
        path.close();
        body(c, 12.2f);
        c.restoreToCount(save);
        // The clapper follows late.
        path.rewind();
        float x = 12 - 5 * swing;
        path.moveTo(x - 2.3f, 20.4f);
        path.cubicTo(x - 1.2f, 21.6f, x + 1.2f, 21.6f, x + 2.3f, 20.4f);
        second(1);
        c.drawPath(path, p);
    }

    private void wifi(Canvas c) {
        for (int i = 2; i >= 0; i--) {
            float on = q == 1 ? 1 - .5f * press * (i > 0 ? 1 : 0) : Math.max(.22f, part(.12f + .2f * i, .34f + .2f * i));
            if (i == 0) { dot(c, 12, 18.3f - 1.2f * bump, 1.6f); continue; }
            float r = i == 1 ? 6.2f : 11.2f, y = i == 1 ? 13.7f : 9.2f, half = r * .82f;
            if (i == 1) second(on); else line(on);
            path.rewind();
            path.moveTo(12 - half, y);
            path.cubicTo(12 - half * .52f, y - r * .42f, 12 + half * .52f, y - r * .42f, 12 + half, y);
            c.drawPath(path, p);
        }
        line();
    }

    private void refresh(Canvas c) {
        c.rotate(-28 * press + (q == 1 ? 0 : 360 * spring(q)), 12, 12);
        path.rewind();
        path.addArc(3.6f, 3.6f, 20.4f, 20.4f, 22, 292);
        c.drawPath(path, p);
        path.rewind();
        path.moveTo(19.9f, 3.4f);
        path.lineTo(19.9f, 6.9f);
        path.quadTo(19.9f, 8.3f, 18.5f, 8.3f);
        path.lineTo(15, 8.3f);
        c.drawPath(path, p);
    }

    private void link(Canvas c) {
        float apart = 1.3f * press - 1.5f * swing;
        c.rotate(-45, 12, 12);
        for (int i = -1; i <= 1; i += 2) {
            float x = 12 + i * apart;
            path.rewind();
            path.moveTo(x + i * 2.3f, 7.7f);
            if (i > 0) second(1);
            path.lineTo(x + i * 4.4f, 7.7f);
            path.cubicTo(x + i * 10.8f, 7.7f, x + i * 10.8f, 16.3f, x + i * 4.4f, 16.3f);
            path.lineTo(x + i * 2.3f, 16.3f);
            c.drawPath(path, p);
        }
        line();
        c.drawLine(8.6f, 12, 15.4f, 12, p);
    }

    private void render(Canvas c, String name) {
        float shift = press * 1.5f;
        switch (name) {
            case "home": house(c); break;
            case "folder": folder(c); break;
            case "settings": sliders(c, 2); break;
            case "tune": sliders(c, 3); break;
            case "tick":
                c.scale(1 - .1f * press + .1f * swing, 1 - .1f * press + .1f * swing, 12, 12);
                tick(c, landing ? part(0, .6f) : reveal, 2.35f);
                break;
            case "download": download(c); break;
            case "paste":
            case "clipboard": paste(c); break;
            case "heart":
            case "liked": heart(c); break;
            case "grid":
            case "list": tiles(c); break;
            case "play":
            case "pause": player(c); break;
            case "eye":
            case "hidden": eye(c); break;
            case "share": share(c); break;
            case "trash": trash(c); break;
            case "search":
            case "zoom": lens(c, "zoom".equals(name)); break;
            case "bell": bell(c); break;
            case "wifi": wifi(c); break;
            case "refresh": refresh(c); break;
            case "link": link(c); break;
            case "plus":
            case "close":
                c.rotate(45 * side("close", spring(q)) + 16 * press + (was == null && q < 1 ? 90 * spring(q) : 0), 12, 12);
                float arm = 7.8f - .5f * side("close", spring(q));
                c.drawLine(12 - arm, 12, 12 + arm, 12, p);
                c.drawLine(12, 12 - arm, 12, 12 + arm, p);
                break;
            case "mark":
            case "bookmark":
                c.rotate(-6 * press + 9 * swing, 12, 3);
                path.rewind();
                path.moveTo(5.2f, 7);
                path.cubicTo(5.2f, 4.2f, 6.4f, 3, 9.2f, 3);
                path.lineTo(14.8f, 3);
                path.cubicTo(17.6f, 3, 18.8f, 4.2f, 18.8f, 7);
                path.lineTo(18.8f, 19.1f);
                path.cubicTo(18.8f, 20.9f, 17.6f, 21.4f, 16.2f, 20.4f);
                path.lineTo(13.3f, 18.2f);
                path.quadTo(12, 17.3f, 10.7f, 18.2f);
                path.lineTo(7.8f, 20.4f);
                path.cubicTo(6.4f, 21.4f, 5.2f, 20.9f, 5.2f, 19.1f);
                path.close();
                body(c, 11.6f);
                break;
            case "filter":
                path.rewind();
                path.moveTo(5.4f, 3.9f);
                path.lineTo(18.6f, 3.9f);
                path.cubicTo(21, 3.9f, 21.6f, 5.6f, 20.2f, 7.2f);
                path.lineTo(15.4f, 12.6f);
                path.cubicTo(14.9f, 13.2f, 14.7f, 13.7f, 14.7f, 14.4f);
                path.lineTo(14.7f, 16.9f);
                path.cubicTo(14.7f, 17.9f, 14.3f, 18.5f, 13.5f, 18.9f);
                path.lineTo(11.2f, 20.2f);
                path.cubicTo(10.1f, 20.8f, 9.3f, 20.3f, 9.3f, 19.1f);
                path.lineTo(9.3f, 14.4f);
                path.cubicTo(9.3f, 13.7f, 9.1f, 13.2f, 8.6f, 12.6f);
                path.lineTo(3.8f, 7.2f);
                path.cubicTo(2.4f, 5.6f, 3, 3.9f, 5.4f, 3.9f);
                path.close();
                body(c, 7.6f + 4 * bump);
                break;
            case "sort":
                for (int i = 0; i < 3; i++) {
                    float late = q == 1 ? 1 : part(.1f * i, .5f + .16f * i), wide = 9.3f - 2.9f * i;
                    c.drawLine(3.6f, 6 + 6 * i, 3.6f + wide * (.35f + .65f * late) - shift * (1 - .3f * i), 6 + 6 * i, p);
                }
                float dive = shift + 2.2f * swing;
                second(1);
                c.drawLine(17.6f, 5.4f + dive * .5f, 17.6f, 18 + dive, p);
                path.rewind();
                down(17.6f, 18.7f + dive, 3.7f);
                c.drawPath(path, p);
                break;
            case "count":
                c.rotate(8 * swing, 12, 12);
                second(1);
                c.drawLine(9.9f, 3.9f, 7.3f, 20.1f, p);
                c.drawLine(16.7f, 3.9f, 14.1f, 20.1f, p);
                line();
                c.drawLine(4.6f, 8.9f - shift * .3f, 20.4f, 8.9f - shift * .3f, p);
                c.drawLine(3.6f, 15.1f + shift * .3f, 19.4f, 15.1f + shift * .3f, p);
                break;
            case "select":
                only(3.2f, 3.2f, 20.8f, 20.8f, 5);
                body(c, 13.6f);
                c.scale(.62f, .62f, 12, 12);
                tick(c, q < 1 ? spring(q) : 1, 2.9f);
                break;
            case "palette":
                c.rotate(press * 10 + 14 * swing, 12, 12);
                path.rewind();
                path.moveTo(12.3f, 21.1f);
                path.cubicTo(6.8f, 21.1f, 2.7f, 17.2f, 2.7f, 12);
                path.cubicTo(2.7f, 6.8f, 6.9f, 2.9f, 12.1f, 2.9f);
                path.cubicTo(17.3f, 2.9f, 21.3f, 6.5f, 21.3f, 11.2f);
                path.cubicTo(21.3f, 14.4f, 19.2f, 15.2f, 16.9f, 15);
                path.cubicTo(14.7f, 14.8f, 13.7f, 16.1f, 14.3f, 17.8f);
                path.cubicTo(15, 19.8f, 14.4f, 21.1f, 12.3f, 21.1f);
                path.close();
                body(c, 12.4f);
                for (int i = 0; i < 4; i++) {
                    double a = Math.toRadians(168 + 46 * i);
                    dot(c, 12 + 5.4f * (float) Math.cos(a), 11.6f + 5.2f * (float) Math.sin(a), 1.35f * (q == 1 ? 1 : spring((q - .1f * i) / .6f)));
                }
                break;
            case "shield":
                path.rewind();
                path.moveTo(10.6f, 3.2f);
                path.cubicTo(11.5f, 2.7f, 12.5f, 2.7f, 13.4f, 3.2f);
                path.cubicTo(14.9f, 4, 16.6f, 4.6f, 18.4f, 4.9f);
                path.cubicTo(19.6f, 5.1f, 20.2f, 5.8f, 20.2f, 7);
                path.lineTo(20.2f, 10.8f);
                path.cubicTo(20.2f, 15.8f, 17.7f, 19.2f, 13.4f, 21);
                path.cubicTo(12.5f, 21.4f, 11.5f, 21.4f, 10.6f, 21);
                path.cubicTo(6.3f, 19.2f, 3.8f, 15.8f, 3.8f, 10.8f);
                path.lineTo(3.8f, 7);
                path.cubicTo(3.8f, 5.8f, 4.4f, 5.1f, 5.6f, 4.9f);
                path.cubicTo(7.4f, 4.6f, 9.1f, 4, 10.6f, 3.2f);
                path.close();
                body(c, 13.6f);
                c.scale(.55f, .55f, 12, 11.6f);
                tick(c, q < 1 ? spring(q) : 1, 3.2f);
                break;
            case "language":
                path.rewind();
                path.addCircle(12, 12, 9.1f, Path.Direction.CW);
                body(c, 13);
                // The meridian goes once around the globe.
                float turn = (float) Math.cos(2 * PI * part(0, .9f)), wide = 4.1f * turn * (1 - .3f * press);
                path.rewind();
                path.moveTo(12, 2.9f);
                path.cubicTo(12 + wide * 1.32f, 7.4f, 12 + wide * 1.32f, 16.6f, 12, 21.1f);
                path.cubicTo(12 - wide * 1.32f, 16.6f, 12 - wide * 1.32f, 7.4f, 12, 2.9f);
                path.moveTo(3.4f, 9.2f);
                path.cubicTo(7, 10.6f, 17, 10.6f, 20.6f, 9.2f);
                c.drawPath(path, p);
                break;
            case "bolt":
                c.rotate(-6 * press, 12, 12);
                c.translate(0, 2.2f * swing);
                path.rewind();
                path.moveTo(12.7f, 3.3f);
                path.cubicTo(13.7f, 2, 15, 2.5f, 14.8f, 4.2f);
                path.lineTo(14.2f, 8.4f);
                path.cubicTo(14.1f, 9.2f, 14.4f, 9.5f, 15.1f, 9.5f);
                path.lineTo(17.7f, 9.5f);
                path.cubicTo(19.4f, 9.5f, 20, 10.7f, 19, 12);
                path.lineTo(11.3f, 20.7f);
                path.cubicTo(10.3f, 22, 9, 21.5f, 9.2f, 19.8f);
                path.lineTo(9.8f, 15.6f);
                path.cubicTo(9.9f, 14.8f, 9.6f, 14.5f, 8.9f, 14.5f);
                path.lineTo(6.3f, 14.5f);
                path.cubicTo(4.6f, 14.5f, 4, 13.3f, 5, 12);
                path.close();
                body(c, 11.6f);
                break;
            case "photo":
                // Dunes, and the sun that comes up behind them.
                path.rewind();
                path.moveTo(4.1f, 16.4f);
                path.cubicTo(6, 12.4f, 8.7f, 11.7f, 11.2f, 14.6f);
                path.cubicTo(12.4f, 16, 13.2f, 15.8f, 14.4f, 14);
                path.cubicTo(16, 11.4f, 18.4f, 11.2f, 20.7f, 13.6f);
                wet.set(path);
                path.lineTo(20.8f, 15.9f);
                path.cubicTo(20.8f, 19.4f, 19.4f, 20.8f, 15.9f, 20.8f);
                path.lineTo(8.1f, 20.8f);
                path.cubicTo(4.6f, 20.8f, 3.2f, 19.4f, 3.3f, 17);
                path.close();
                paint(Paint.Style.FILL, water, SEA);
                c.drawPath(path, p);
                line();
                c.drawPath(wet, p);
                only(3.2f, 3.2f, 20.8f, 20.8f, 5);
                c.drawPath(path, p);
                dot(c, 8.4f, 8.6f + 3.4f * press - 2.6f * swing, 1.75f);
                break;
            case "video":
                only(2.5f, 5.4f, 14.7f, 18.6f, 4.3f);
                body(c, 13);
                float zoom = 1.1f * press + 1.6f * swing;
                path.rewind();
                path.moveTo(17.4f + zoom, 10);
                path.lineTo(19.5f + zoom, 8.2f);
                path.cubicTo(20.6f + zoom, 7.3f, 21.6f + zoom, 7.8f, 21.6f + zoom, 9.2f);
                path.lineTo(21.6f + zoom, 14.8f);
                path.cubicTo(21.6f + zoom, 16.2f, 20.6f + zoom, 16.7f, 19.5f + zoom, 15.8f);
                path.lineTo(17.4f + zoom, 14);
                path.close();
                c.drawPath(path, p);
                break;
            case "arrow":
            case "back":
            case "previous":
            case "next":
                boolean reverse = "back".equals(name) || "previous".equals(name), small = "previous".equals(name) || "next".equals(name);
                if (reverse != (getLayoutDirection() == View.LAYOUT_DIRECTION_RTL)) c.scale(-1, 1, 12, 12);
                c.translate(shift + 3.2f * swing, 0);
                path.rewind();
                if (small) head(15.8f, 12, 6.3f);
                else {
                    path.moveTo(4, 12);
                    path.lineTo(19.2f, 12);
                    head(20.2f, 12, 6.5f);
                }
                c.drawPath(path, p);
                break;
            case "dots":
            case "more":
                for (int i = -1; i <= 1; i++) {
                    float t = q * 1.5f - .2f * (i + 1);
                    dot(c, 12 + i * 6.5f, 12 + .9f * press - (t > 0 && t < 1 ? 3.6f * (float) Math.sin(PI * t) * (1 - .5f * t) : 0), 1.75f);
                }
                break;
            case "system":
                c.rotate(press * 14 + (q == 1 ? 0 : 360 * spring(q)), 12, 12);
                path.rewind();
                path.addCircle(12, 12, 9, Path.Direction.CW);
                c.drawPath(path, p);
                path.rewind();
                path.moveTo(12, 3);
                path.cubicTo(15.6f, 9, 8.4f, 15, 12, 21);
                path.cubicTo(7, 21, 3, 17, 3, 12);
                path.cubicTo(3, 7, 7, 3, 12, 3);
                solid(1);
                c.drawPath(path, p);
                break;
            case "sun":
                path.rewind();
                path.addCircle(12, 12, 4.6f, Path.Direction.CW);
                body(c, 12.4f);
                c.rotate(press * 14 + (q == 1 ? 0 : 90 * spring(q)), 12, 12);
                second(1);
                for (int i = 0; i < 8; i++) {
                    c.drawLine(12, 2.6f, 12, 3.8f + press, p);
                    c.rotate(45, 12, 12);
                }
                break;
            case "moon":
                c.rotate(-press * 10 - 16 * swing, 12, 12);
                path.rewind();
                path.moveTo(10.9f, 3.4f);
                path.cubicTo(5.9f, 3.9f, 2.9f, 7.8f, 2.9f, 12);
                path.cubicTo(2.9f, 17, 6.9f, 21.1f, 12, 21.1f);
                path.cubicTo(16.3f, 21.1f, 20.1f, 18, 20.7f, 13.1f);
                path.cubicTo(20.8f, 12, 19.7f, 11.6f, 18.9f, 12.3f);
                path.cubicTo(14.6f, 15.6f, 8.4f, 10.6f, 11.8f, 5);
                path.cubicTo(12.3f, 4, 11.9f, 3.3f, 10.9f, 3.4f);
                path.close();
                body(c, 14);
                break;
            case "motion":
                // A ball that rolls, and the air it leaves behind.
                float roll = 2.4f * press - 3.4f * swing;
                for (int i = 0; i < 2; i++) {
                    float x = 8.2f - 3.6f * i - roll * (.4f + .5f * i), tall = 4.9f - 1.5f * i;
                    second(i == 0 ? 1 : .6f);
                    path.rewind();
                    path.moveTo(x, 12 - tall);
                    path.cubicTo(x - 2.4f, 12 - tall * .4f, x - 2.4f, 12 + tall * .4f, x, 12 + tall);
                    c.drawPath(path, p);
                }
                path.rewind();
                path.addCircle(15.2f - roll, 12, 5.8f, Path.Direction.CW);
                body(c, 13);
                break;
            case "wave":
                for (int i = 0; i < 5; i++) {
                    float h = i == 0 || i == 4 ? 2 : i == 2 ? 4.4f : 7.6f;
                    h = Math.max(.6f, Math.min(8.4f, h + (i % 2 == 0 ? shift : -shift)
                            + (q == 1 ? 0 : 5 * (float) Math.sin(2 * PI * (2 * q + .23f * i)) * (1 - q))));
                    if (i % 2 == 0) second(1); else line();
                    c.drawLine(3.8f + 4.1f * i, 12 - h, 3.8f + 4.1f * i, 12 + h, p);
                }
                break;
            case "clock":
                path.rewind();
                path.addCircle(12, 12, 9.1f, Path.Direction.CW);
                body(c, 13.4f);
                float hour = q == 1 ? 0 : 360 * part(0, .9f);
                c.rotate(hour / 12, 12, 12);
                c.drawLine(12, 12, 15.6f, 14.2f, p);
                c.rotate(hour * 11 / 12 - 24 * press, 12, 12);
                c.drawLine(12, 12, 12, 6.7f, p);
                break;
            case "person":
                c.drawCircle(12 + 1.4f * swing, 7.2f + press, 4.1f, p);
                path.rewind();
                path.moveTo(4.2f, 19);
                path.cubicTo(4.2f, 15.8f, 7.4f, 14.3f, 12, 14.3f);
                path.cubicTo(16.6f, 14.3f, 19.8f, 15.8f, 19.8f, 19);
                path.cubicTo(19.8f, 20.4f, 19, 21.1f, 17.6f, 21.1f);
                path.lineTo(6.4f, 21.1f);
                path.cubicTo(5, 21.1f, 4.2f, 20.4f, 4.2f, 19);
                path.close();
                body(c, 17.7f);
                break;
            case "phone":
                c.rotate(4 * press + (q == 1 ? 0 : 9 * (float) Math.sin(8 * PI * q) * (1 - q)), 12, 12);
                only(5.6f, 2.6f, 18.4f, 21.4f, 4);
                body(c, 13);
                c.drawLine(10.6f, 18, 13.4f, 18, p);
                break;
            case "edit":
                c.rotate(-7 * press, 4, 20);
                c.translate(2.2f * swing, 0);
                path.rewind();
                path.moveTo(3.7f, 18.6f);
                path.lineTo(4.3f, 15.9f);
                path.cubicTo(4.5f, 15, 4.9f, 14.3f, 5.6f, 13.6f);
                path.lineTo(15.3f, 3.9f);
                path.cubicTo(16.9f, 2.4f, 18.7f, 2.6f, 20.1f, 3.9f);
                path.cubicTo(21.4f, 5.3f, 21.6f, 7.1f, 20.1f, 8.7f);
                path.lineTo(10.4f, 18.4f);
                path.cubicTo(9.7f, 19.1f, 9, 19.5f, 8.1f, 19.7f);
                path.lineTo(5.4f, 20.3f);
                path.cubicTo(4.1f, 20.6f, 3.4f, 19.9f, 3.7f, 18.6f);
                path.close();
                body(c, 14.4f);
                c.drawLine(13.4f, 5.9f, 18.1f, 10.6f, p);
                break;
            case "help":
                path.rewind();
                path.addCircle(12, 12, 9.1f, Path.Direction.CW);
                body(c, 13.4f);
                c.rotate(press * 8 + 20 * swing, 12, 16);
                path.rewind();
                path.moveTo(9.4f, 9.3f);
                path.cubicTo(9.9f, 6.4f, 14.7f, 6.5f, 14.7f, 9.6f);
                path.cubicTo(14.7f, 11.6f, 12, 11.6f, 12, 13.4f);
                c.drawPath(path, p);
                dot(c, 12, 16.6f, 1.15f);
                break;
            case "info":
                path.rewind();
                path.addCircle(12, 12, 9.1f, Path.Direction.CW);
                body(c, 13.4f);
                dot(c, 12, 7.6f + press - 2.4f * Math.abs(swing), 1.2f);
                c.drawLine(12, 11.3f, 12, 16.4f, p);
                break;
            case "lock":
                float loose = 1.9f * bump;
                path.rewind();
                path.moveTo(7.8f, 10.4f);
                path.lineTo(7.8f, 7.1f + press - loose);
                path.cubicTo(7.8f, 1.6f + press - loose, 16.2f, 1.6f + press - loose, 16.2f, 7.1f + press - loose);
                path.lineTo(16.2f, loose > .4f ? 8.8f - loose : 10.4f);
                c.drawPath(path, p);
                only(4.6f, 10.4f, 19.4f, 21.1f, 3.8f);
                body(c, 16);
                c.drawLine(12, 14.6f, 12, 16.6f, p);
                break;
            case "open":
                path.rewind();
                path.moveTo(9.8f, 4.6f);
                path.lineTo(8.6f, 4.6f);
                path.cubicTo(4.7f, 4.6f, 3.3f, 6, 3.3f, 9.9f);
                path.lineTo(3.3f, 15.4f);
                path.cubicTo(3.3f, 19.3f, 4.7f, 20.7f, 8.6f, 20.7f);
                path.lineTo(14.1f, 20.7f);
                path.cubicTo(18, 20.7f, 19.4f, 19.3f, 19.4f, 15.4f);
                path.lineTo(19.4f, 14.2f);
                pour(c, 14, SEA);
                line();
                c.drawPath(path, p);
                fly(c, 11.4f, 12.6f, 20.4f, 3.6f, 5.8f);
                break;
            case "go": fly(c, 5.6f, 18.4f, 18.4f, 5.6f, 9.6f); break;
            default: throw new IllegalArgumentException("Icona mancante: " + name);
        }
    }

    /** An arrow towards the top corner. It leaves, and another one takes its place. */
    private void fly(Canvas c, float x, float y, float xx, float yy, float reach) {
        float go = q == 1 ? 0 : part(0, .32f), d = -1.2f * press, seen = 1;
        if (q < .34f) { d += 5 * go * go; seen = 1 - part(.12f, .32f); }
        else if (q < 1) { d -= 4 * (1 - spring((q - .34f) / .66f)); seen = part(.34f, .5f); }
        line(seen);
        path.rewind();
        path.moveTo(x + d, y - d);
        path.lineTo(xx - .4f + d, yy + .4f - d);
        path.moveTo(xx - reach + d, yy - d);
        path.lineTo(xx - 1.5f + d, yy - d);
        path.quadTo(xx + d, yy - d, xx + d, yy + 1.5f - d);
        path.lineTo(xx + d, yy + reach - d);
        c.drawPath(path, p);
        line();
    }
}
