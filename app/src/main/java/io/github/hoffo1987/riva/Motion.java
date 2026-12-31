package io.github.hoffo1987.riva;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewPropertyAnimator;
import android.view.animation.Interpolator;

/** Movement shared by the programmatic views. Things that travel use springs, colour and alpha never bounce. */
final class Motion {
    /** Damped spring from rest, sampled as an interpolator. It can pass 1 before settling. */
    static final class Spring implements Interpolator {
        final long millis;
        private final double damping, omega, wave;

        Spring(double damping, double stiffness) {
            this.damping = damping;
            omega = Math.sqrt(stiffness);
            wave = omega * Math.sqrt(Math.max(0, 1 - damping * damping));
            millis = Math.round((damping < 1 ? 6.2 / (damping * omega) : 8.4 / omega) * 1000);
        }
        @Override public float getInterpolation(float x) {
            if (x <= 0) return 0;
            if (x >= 1) return 1;
            double t = x * millis / 1000;
            if (damping >= 1) return (float) (1 - Math.exp(-omega * t) * (1 + omega * t));
            double fade = Math.exp(-damping * omega * t);
            return (float) (1 - fade * (Math.cos(wave * t) + damping * omega / wave * Math.sin(wave * t)));
        }
    }

    /** Controls and small parts. */
    static final Spring QUICK = new Spring(.90, 900);
    /** Pages, panels and anything as large as the screen. */
    static final Spring SOFT = new Spring(.90, 400);
    /** A mark that changes, or a control that is let go. */
    static final Spring LIVELY = new Spring(.82, 700);
    /** Only for the tick of a file that has been saved: the one thing that may bounce. */
    static final Spring SEAL = new Spring(.60, 560);
    /** Alpha and colour. */
    static final Spring EFFECT = new Spring(1, 1500);

    private final Ui ui;
    private long bayStarted = -1;
    /** Where this window was last touched, in its pixels. fingerX is -1 before the first touch. */
    float fingerX = -1, fingerY;
    private final int[] spot = new int[2];

    Motion(Ui ui) { this.ui = ui; }

    boolean enabled() { return ui.motion && ValueAnimator.areAnimatorsEnabled(); }

    // The first archive query can rebuild Home right after its first layout.
    // Continue the same arrival instead of sending the boat back to the edge.
    long bayElapsed() {
        long now = SystemClock.uptimeMillis();
        if (bayStarted < 0 || now - bayStarted > 1800) bayStarted = now;
        return now - bayStarted;
    }

    void finger(MotionEvent e) {
        fingerX = e.getX();
        fingerY = e.getY();
    }
    /** What changes in many places together runs out from the finger, as on water. Milliseconds this one waits. */
    long ripple(View v) {
        View window = v.getRootView();
        v.getLocationInWindow(spot);
        float x = fingerX < 0 ? window.getWidth() / 2f : fingerX, y = fingerX < 0 ? window.getHeight() : fingerY;
        // From the nearest edge: the one under the finger starts at once.
        float dx = Math.max(0, Math.max(spot[0] - x, x - spot[0] - v.getWidth())), dy = Math.max(0, Math.max(spot[1] - y, y - spot[1] - v.getHeight()));
        return Math.min(220, Math.round(Math.hypot(dx, dy) / ui.density * .42));
    }

    ViewPropertyAnimator move(View view, Spring spring) {
        ViewPropertyAnimator animator = view.animate();
        animator.cancel();
        return animator.setListener(null).setUpdateListener(null).setStartDelay(0)
                .setDuration(spring.millis).setInterpolator(spring);
    }

    void enter(View view, int offset) {
        if (!enabled()) return;
        if (offset == 0) { fadeIn(view); return; }
        view.setTranslationY(ui.dp(offset));
        view.setAlpha(0);
        move(view, SOFT).translationY(0).alpha(1).start();
    }

    void fadeIn(View view) {
        if (!enabled()) { view.setAlpha(1); return; }
        view.setAlpha(0);
        move(view, EFFECT).alpha(1).start();
    }
    void thumbnail(View image) { fadeIn(image); }

    /** Runs at the end even when the animation is replaced or motion is off. */
    void leave(View view, float dx, float dy, Runnable done) {
        if (!enabled() || !view.isAttachedToWindow()) { done.run(); return; }
        move(view, EFFECT).translationX(dx).translationY(dy).alpha(0).setListener(once(view, done)).start();
    }

    AnimatorListenerAdapter once(View view, Runnable done) {
        return new AnimatorListenerAdapter() {
            private boolean complete;
            @Override public void onAnimationEnd(Animator animator) {
                if (complete) return;
                complete = true;
                view.animate().setListener(null);
                done.run();
            }
        };
    }

    void count(View label) {
        if (!enabled() || label instanceof Digits && ((Digits) label).roll()) return;
        label.setAlpha(.3f);
        label.setTranslationY(ui.dp(7));
        move(label, QUICK).alpha(1).translationY(0).start();
    }

    /** Something small arrives and wants to be seen once. */
    void land(View v) { land(v, LIVELY); }
    /** The tick of a saved file. */
    void seal(View v) { land(v, SEAL); }
    private void land(View v, Spring spring) {
        if (!enabled()) return;
        v.setScaleX(.4f);
        v.setScaleY(.4f);
        move(v, spring).scaleX(1).scaleY(1).start();
        drawIcon(v);
    }

    void icon(View glyph, boolean active) {
        if (!enabled()) return;
        glyph.setScaleX(active ? .6f : 1.12f);
        glyph.setScaleY(active ? .6f : 1.12f);
        move(glyph, active ? LIVELY : QUICK).scaleX(1).scaleY(1).start();
        if (active) drawIcon(glyph);
    }

    private void drawIcon(View host) {
        RivaIcon symbol = RivaIcon.find(host);
        if (symbol != null) draw(symbol);
    }
    /** The pen goes over the drawing once. */
    void draw(RivaIcon symbol) {
        if (!enabled()) { symbol.reveal(1); return; }
        ValueAnimator ink = ValueAnimator.ofFloat(0, 1);
        ink.setDuration(320);
        ink.addUpdateListener(v -> symbol.reveal((float) v.getAnimatedValue()));
        ink.start();
    }

    /** Pressed, focused and hovered states follow the shape of the control. */
    void feedback(View view, Drawable shape, Ui.Toggle toggle) { feedback(view, shape, toggle, shade(shape), ui.ink); }
    /** tint is the pressed state, edge the ring of the keyboard. For controls on a ground that is not the page's. */
    void feedback(View view, Drawable shape, Ui.Toggle toggle, int tint, int edge) {
        Drawable ring = outline(shape, edge);
        if (enabled()) {
            RippleDrawable press = new PressRipple(tint, mask(shape, Color.WHITE), toggle);
            StateListDrawable focus = new StateListDrawable();
            focus.addState(new int[]{android.R.attr.state_focused}, ring);
            focus.addState(new int[0], new android.graphics.drawable.ColorDrawable(0));
            view.setForeground(new Pressable(press, focus));
        } else {
            StateListDrawable states = new StateListDrawable();
            states.addState(new int[]{android.R.attr.state_pressed}, mask(shape, tint));
            states.addState(new int[]{android.R.attr.state_focused}, ring);
            states.addState(new int[]{android.R.attr.state_hovered}, mask(shape, tint));
            view.setForeground(states);
        }
        // Our own ring replaces the platform highlight, which ignores rounded corners.
        view.setDefaultFocusHighlightEnabled(false);
    }

    /** The finger darkens a pale control and lightens a dark one, so a pressed button keeps its own color. */
    private int shade(Drawable like) {
        GradientDrawable fill = like instanceof Ui.Inset ? ((Ui.Inset) like).shape : like instanceof GradientDrawable ? (GradientDrawable) like : null;
        ColorStateList color = fill == null ? null : fill.getColor();
        int back = color == null || Color.alpha(color.getDefaultColor()) < 255 ? ui.bg : color.getDefaultColor();
        boolean pale = Color.luminance(back) > .3f;
        return pale == ui.dark ? Ui.alpha(ui.onAccent, .12f) : Ui.alpha(ui.ink, ui.dark ? .16f : .10f);
    }

    private Drawable mask(Drawable like, int color) {
        if (like instanceof Ui.Inset) {
            Ui.Inset in = (Ui.Inset) like;
            return new Ui.Inset((GradientDrawable) mask(in.shape, color), in.across, in.down);
        }
        if (like instanceof Forms.Fill) return new Forms.Fill(((Forms.Fill) like).kind, color);
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        copyCorners(like, d);
        return d;
    }
    private Drawable outline(Drawable like, int color) {
        if (like instanceof Ui.Inset) {
            Ui.Inset in = (Ui.Inset) like;
            return new Ui.Inset((GradientDrawable) outline(in.shape, color), in.across, in.down);
        }
        GradientDrawable d = new GradientDrawable();
        d.setColor(0);
        d.setStroke(ui.dp(3), color);
        copyCorners(like, d);
        return d;
    }
    private void copyCorners(Drawable like, GradientDrawable to) {
        float all = ui.dp(20);
        if (like instanceof GradientDrawable) {
            GradientDrawable from = (GradientDrawable) like;
            float[] radii = null;
            // The getter throws on some versions when a single radius was set.
            try { radii = from.getCornerRadii(); } catch (NullPointerException ignored) {}
            if (radii != null) { to.setCornerRadii(radii); return; }
            all = from.getCornerRadius();
        }
        to.setCornerRadius(all);
    }

    private static final class Pressable extends LayerDrawable {
        Pressable(RippleDrawable ripple, Drawable focus) { super(new Drawable[]{ripple, focus}); }
    }

    /** Native pressed state works with scroll cancellation, long press, D-pad and touch.
     * The animator exists only for the item being touched, even in a large archive. */
    private final class PressRipple extends RippleDrawable {
        private final Ui.Toggle toggle;
        private ValueAnimator response;
        private RivaIcon glyph;
        private boolean pressed;
        private float pressure;

        PressRipple(int tint, Drawable mask, Ui.Toggle toggle) {
            super(ColorStateList.valueOf(tint), null, mask);
            this.toggle = toggle;
        }

        private View host() {
            Callback back = getCallback();
            while (back instanceof Drawable) back = ((Drawable) back).getCallback();
            return back instanceof View ? (View) back : null;
        }

        @Override protected boolean onStateChange(int[] state) {
            boolean changed = super.onStateChange(state);
            View host = host();
            if (host == null) return changed;
            boolean down = host.isPressed() && host.isEnabled();
            if (down == pressed) return changed;
            pressed = down;
            if (response != null) response.cancel();
            if (!enabled() || !host.isAttachedToWindow() || !host.isEnabled()) {
                apply(host, 0, 0);
                return changed;
            }
            if (down) glyph = RivaIcon.find(host);
            // Never under .98: a wide row moves by a few dp at its edges, and a small control says it with its icon.
            float span = Math.max(1, Math.max(host.getWidth(), host.getHeight()));
            float amount = Math.min(.02f, ui.dp(toggle == null ? 7 : 4) / span);
            float from = down ? pressure : Math.max(.7f, pressure);
            Spring spring = down ? EFFECT : LIVELY;
            response = ValueAnimator.ofFloat(0, 1);
            response.setInterpolator(spring);
            response.setDuration(spring.millis);
            response.addUpdateListener(v -> {
                float f = (float) v.getAnimatedValue();
                apply(host, amount, down ? from + (1 - from) * f : from * (1 - f));
            });
            response.start();
            return changed;
        }

        private void apply(View host, float amount, float value) {
            pressure = value;
            host.setScaleX(1 - amount * value);
            host.setScaleY(1 - amount * value);
            if (toggle != null) toggle.pressure(value);
            if (glyph == null) return;
            glyph.pressure(Math.max(0, Math.min(1, value * 1.18f)));
            if (!pressed && value == 0) glyph = null;
        }

        @Override public boolean setVisible(boolean visible, boolean restart) {
            if (!visible && response != null) {
                response.cancel();
                response = null;
                pressed = false;
                View host = host();
                if (host != null) apply(host, 0, 0);
            }
            return super.setVisible(visible, restart);
        }
    }
}
