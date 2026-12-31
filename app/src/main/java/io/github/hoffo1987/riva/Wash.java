package io.github.hoffo1987.riva;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.AnimationUtils;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

/**
 * The pages and the dock of one theme. When another color is chosen, a wave leaves the finger and washes this one away:
 * the new pages are already under it, whole and at the same place, so the water only uncovers them.
 */
@SuppressLint("ViewConstructor")
final class Wash extends FrameLayout {
    private static final int MILLIS = 560, POINTS = 72;
    private static final float TAU = (float) (2 * Math.PI);

    private final Ui u;
    private final Paint hole = new Paint(Paint.ANTI_ALIAS_FLAG), water = new Paint(Paint.ANTI_ALIAS_FLAG), foam = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path edge = new Path(), lip = new Path(), lace = new Path();
    private final Matrix fit = new Matrix();
    private RadialGradient depth;
    private boolean leaving, fading;
    private int ground;
    private float x, y, far, radius, rich, time;
    /** 1, and down to 0 within a few frames on a phone that falls behind: a plain circle finishes the passage. */
    private float able = 1;
    private boolean plain;
    private int frames, late;
    private long last;
    private ValueAnimator run;
    private Runnable passed, done;

    Wash(Ui u) {
        super(u.a);
        this.u = u;
        hole.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
    }

    boolean fading() { return fading; }

    /** Nothing here can be touched or read any more: what is under it answers. */
    private void leave(int page) {
        leaving = true;
        ground = page;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        // The pages have no ground of their own, and the window already has the next one.
        invalidate();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e) { return !leaving && super.dispatchTouchEvent(e); }
    @Override protected boolean dispatchHoverEvent(MotionEvent e) { return !leaving && super.dispatchHoverEvent(e); }

    /** The old page fades over the new one. */
    void fade(int page) {
        leave(page);
        fading = true;
        u.fx.move(this, Motion.EFFECT).setDuration(220).alpha(0).withLayer().setListener(u.fx.once(this, this::end)).start();
    }

    /**
     * next is the theme that comes in, page the color of this one. passed runs when the water reaches the middle of the
     * status bar, done at the end, whatever ends it.
     */
    void open(Ui next, int page, float fromX, float fromY, float clock, Runnable passed, Runnable done) {
        leave(page);
        this.passed = passed;
        this.done = done;
        x = fromX;
        y = fromY;
        int w = getWidth(), h = getHeight();
        far = (float) Math.hypot(Math.max(x, w - x), Math.max(y, h - y));
        float bar = (float) Math.hypot(x - w / 2f, y - clock);
        int sea = next.accent;
        depth = new RadialGradient(0, 0, 1, new int[]{Ui.alpha(sea, 0), Ui.alpha(sea, .05f), Ui.alpha(sea, .2f), Ui.alpha(sea, .46f)}, new float[]{0, .42f, .8f, 1}, Shader.TileMode.CLAMP);
        water.setShader(depth);
        water.setDither(true);
        foam.setColor(0xffffffff);
        // One picture that the water can be cut out of. Cutting every part of the page along a curve costs far more.
        setLayerType(LAYER_TYPE_HARDWARE, null);
        run = ValueAnimator.ofFloat(0, 1);
        run.setDuration(MILLIS);
        run.setRepeatCount(ValueAnimator.INFINITE);
        run.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            private final PathInterpolator ease = new PathInterpolator(.4f, 0, .2f, 1);
            @Override public void onAnimationUpdate(ValueAnimator v) {
                // Its own clock: a frame that comes late moves the water by one step, never by a leap.
                long now = AnimationUtils.currentAnimationTimeMillis(), step = last == 0 ? 0 : now - last;
                last = now;
                pace(step);
                time += Math.min(24, step) / 1000f;
                float at = Math.min(1, time * 1000 / MILLIS), t = ease.getInterpolation(at);
                // The last stretch is out of sight: the edge has to pass the corner with all its crests.
                radius = (far + u.dp(24)) * t;
                if (plain) able = Math.max(0, able - .2f);
                rich = able * Math.min(1, radius / u.dp(90)) * (1 - smooth(.55f, 1, t));
                if (radius > bar) pass();
                if (at >= 1) { v.pause(); post(Wash.this::end); return; }
                shape();
                invalidate();
            }
        });
        // The new pages are measured and drawn once out of sight. Only then does the clock of the wave start.
        ViewTreeObserver tree = getViewTreeObserver();
        tree.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                (tree.isAlive() ? tree : getViewTreeObserver()).removeOnPreDrawListener(this);
                postOnAnimation(() -> postOnAnimation(() -> { if (run != null) run.start(); }));
                return true;
            }
        });
        invalidate();
    }

    /** The first two frames build the layer and are always slow: they say nothing about the phone. */
    private void pace(long step) {
        if (plain || ++frames > 9) return;
        if (frames > 3 && step > 40) late++;
        plain = late > 2;
    }

    private void pass() {
        Runnable then = passed;
        passed = null;
        if (then != null) then.run();
    }
    /** At once, from anywhere. */
    void end() {
        leaving = true;
        ValueAnimator r = run;
        run = null;
        if (r != null) {
            r.removeAllUpdateListeners();
            r.cancel();
            pass();
        }
        animate().cancel();
        if (getParent() != null) ((ViewGroup) getParent()).removeView(this);
        Runnable then = done;
        done = null;
        if (then != null) then.run();
    }

    private static float smooth(float a, float b, float x) {
        float t = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    /** Height of the edge over its circle. Three swells that run along it at different speeds, never the same twice. */
    private float crest(float at, float shift) {
        return .5f * (float) Math.sin(3 * at + 4.1f * time + shift) + .34f * (float) Math.sin(5 * at - 6.3f * time + 1.7f + shift * 2)
                + .16f * (float) Math.sin(11 * at + 8 * time + 4.1f - shift);
    }
    private void shape() {
        edge.rewind();
        lip.rewind();
        lace.rewind();
        if (radius <= 0) return;
        if (able == 0) { edge.addCircle(x, y, radius, Path.Direction.CW); return; }
        // A small ring has small waves, or it would look like a cog.
        float high = Math.min(u.density * 10, radius * .09f) * rich;
        ring(edge, 0, high, 0, 0);
        // Foam is thick where the water has just arrived and almost nothing where it draws back.
        lip.addPath(edge);
        ring(lip, .9f, high * 1.1f, u.density * 3.4f, u.density * 1.9f);
        ring(lace, 2.2f, high * 1.3f, u.density * 22, 0);
        ring(lace, 2.6f, high * 1.4f, u.density * 23.4f, u.density * .5f);
        lip.setFillType(Path.FillType.EVEN_ODD);
        lace.setFillType(Path.FillType.EVEN_ODD);
    }
    /** A closed curve through the middle of its points, so it has no corners. */
    private void ring(Path out, float shift, float high, float back, float breath) {
        float px = 0, py = 0;
        for (int i = 0; i <= POINTS + 1; i++) {
            float at = TAU * (i % POINTS) / POINTS, up = crest(at, shift);
            float r = Math.max(0, radius + high * up - back + breath * (float) Math.sin(5 * at - 3 * time));
            float cx = x + r * (float) Math.cos(at), cy = y + r * (float) Math.sin(at);
            if (i == 1) out.moveTo((px + cx) / 2, (py + cy) / 2);
            else if (i > 1) out.quadTo(px, py, (px + cx) / 2, (py + cy) / 2);
            px = cx;
            py = cy;
        }
        out.close();
    }

    @Override protected void dispatchDraw(Canvas c) {
        if (leaving) c.drawColor(ground);
        super.dispatchDraw(c);
        if (depth == null || radius <= 0) return;
        c.drawPath(edge, hole);
        if (rich <= 0) return;
        fit.setScale(radius, radius);
        fit.postTranslate(x, y);
        depth.setLocalMatrix(fit);
        water.setAlpha(Math.round(255 * rich));
        c.drawPath(edge, water);
        foam.setAlpha(Math.round(90 * rich));
        c.drawPath(lace, foam);
        foam.setAlpha(Math.round(235 * rich));
        c.drawPath(lip, foam);
    }
}
