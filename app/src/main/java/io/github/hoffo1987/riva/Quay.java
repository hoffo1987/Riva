package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.widget.ImageView;

/**
 * The paste button, the one block in the full accent. While something is arriving it turns round and fills with water
 * up to what has arrived, then a tick is drawn on the orange of the sail and the button is itself again. It can be tapped all along.
 */
@SuppressLint("ViewConstructor")
final class Quay extends ImageView {
    /** Corners in dp, at rest and at work. */
    static final int SQUARE = 20;
    private static final int BUSY = 28, STAY = 1000;
    private final Ui u;
    private final GradientDrawable back;
    private final RivaIcon paste, tick;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path water = new Path();
    private final Surf surf;
    private final int empty, foam;
    private final String name;
    private final TextPaint pen;
    /** How far the drawing stands above the middle, and the word below it. */
    private final float rise, base;
    private final Swell work, level, won, calm;
    private float progress = -1, t;
    private long last;
    private final Runnable over = this::over;

    /** name is null where the names of the tabs are hidden too. icon and gap are those of a tab, in dp. */
    Quay(Ui u, String name, int icon, int gap) {
        super(u.a);
        this.u = u;
        this.name = name;
        back = u.shape(u.accent, SQUARE);
        paste = new RivaIcon("paste", u.onAccent, u.dp(name == null ? 26 : icon));
        tick = new RivaIcon("tick", u.onSail, u.dp(30));
        pen = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        pen.setTypeface(u.heavy);
        pen.setTextSize(Dock.type(u));
        pen.setTextAlign(Paint.Align.CENTER);
        pen.setColor(u.onAccent);
        surf = new Surf(u.dp(34), u.dp(30));
        empty = Ui.mix(u.accent, u.dark ? 0xffffffff : 0xff10143a, u.dark ? .5f : .42f);
        foam = Ui.mix(u.accent, 0xffffffff, u.dark ? .85f : .7f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        work = new Swell(u.fx, 0, .8, 320, .004f, v -> round());
        level = new Swell(u.fx, 0, 1, 90, .002f, v -> invalidate());
        won = new Swell(u.fx, 0, .72, 420, .004f, v -> invalidate());
        calm = new Swell(u.fx, 1, 1, 60, .01f, v -> invalidate());
        setImageDrawable(paste);
        setScaleType(ScaleType.CENTER);
        setBackground(back);
        setClipToOutline(true);
        // The drawing goes up by half of what the word below it takes.
        rise = name == null ? 0 : (u.dp(gap) + pen.descent() - pen.ascent()) / 2;
        base = u.dp(icon) / 2f - rise + u.dp(gap) - pen.ascent();
    }

    /** progress is -1 while nothing can be measured. */
    void busy(boolean on, float value) {
        progress = value;
        if (on) {
            if (work.target != 1) level.jump(0);
            level.to(value < 0 ? .3f : .08f + .86f * value);
            if (work.target != 1) work.to(1);
        } else if (work.target != 0) work.to(0);
        invalidate();
    }

    /** The water goes flat while nothing can arrive: a wait can last for hours. */
    void still(boolean value) {
        float next = value ? 0 : 1;
        if (next != calm.target) calm.to(next);
    }

    /** Everything that was asked for is in the archive. */
    void landed() {
        removeCallbacks(over);
        tick.reveal(u.fx.enabled() ? 0 : 1);
        won.to(1);
        u.fx.draw(tick);
        postDelayed(over, STAY);
    }
    private void over() { won.to(0); }

    private void round() {
        float w = Math.max(0, Math.min(1, work.value));
        back.setCornerRadius(u.density * (SQUARE + (BUSY - SQUARE) * w));
        invalidateOutline();
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        boolean run = u.fx.enabled() && isShown();
        if (run) t += last == 0 || now - last > 100 ? .016f : (now - last) * .001f;
        last = now;
        float w = getWidth(), h = getHeight(), d = u.density, on = Math.max(0, Math.min(1, work.value)), light = Math.max(0, won.value);
        if (on > .01f) {
            c.drawColor(Ui.alpha(empty, on));
            float y = h - h * (1 - on * (1 - Math.max(0, Math.min(1.05f, level.value)))), amp = 2.6f * d * calm.value;
            sea(c, y - 1.5f * d, t * .8f + 7, amp, Ui.alpha(foam, .42f * on));
            sea(c, y, t, amp, u.accent);
        }
        if (light < 1) {
            int save = c.save();
            float s = (1 - .12f * on) * (1 - .5f * light);
            c.scale(s, s, w / 2, h / 2);
            // Its picture belongs to this view: setting it asks for another frame, so only when it changes.
            int seen = Math.round(255 * Math.max(0, 1 - 1.6f * light));
            if (paste.getAlpha() != seen) paste.setAlpha(seen);
            c.translate(0, -rise);
            super.onDraw(c);
            if (name != null) {
                pen.setAlpha(seen);
                c.drawText(name, w / 2, h / 2 + rise + base, pen);
            }
            c.restoreToCount(save);
        }
        if (light > .004f) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.alpha(u.sail, Math.min(1, light * 2.4f)));
            c.drawCircle(w / 2, h / 2, w * .72f * Math.min(1.1f, light), p);
            int save = c.save();
            c.translate(w / 2 - tick.getIntrinsicWidth() / 2f, h / 2 - tick.getIntrinsicHeight() / 2f);
            float s = .6f + .4f * light;
            c.scale(s, s, tick.getIntrinsicWidth() / 2f, tick.getIntrinsicHeight() / 2f);
            tick.setAlpha(Math.round(255 * Math.min(1, light * 1.4f)));
            tick.draw(c);
            c.restoreToCount(save);
        }
        if (run && on > .01f && calm.value > 0) postInvalidateOnAnimation();
    }

    private void sea(Canvas c, float y, float t, float amp, int color) {
        water.rewind();
        surf.trace(water, 0, getWidth(), y, t, amp, 3 * u.density, 0);
        water.lineTo(getWidth(), getHeight());
        water.lineTo(0, getHeight());
        water.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawPath(water, p);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(over);
        super.onDetachedFromWindow();
    }
}
