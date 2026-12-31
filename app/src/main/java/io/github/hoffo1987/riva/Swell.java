package io.github.hoffo1987.riva;

import android.animation.ValueAnimator;
import android.os.Build;
import android.view.Choreographer;

/**
 * A value on a spring. Sent somewhere else halfway it keeps the speed it has, so nothing that uses it
 * has to finish before the next touch. Motion.Spring is for the many things that only ever start from rest.
 */
final class Swell implements Choreographer.FrameCallback {
    interface Step { void at(float value); }

    private final Motion fx;
    private double decay, wave;
    private final float grain;
    private final Step step;
    private double from, speed, clock;
    private long last;
    private boolean on, once;
    private Runnable done;
    float value, target;
    /** Units per second. */
    float velocity;

    /** grain is the smallest difference anyone can see: a pixel, or a small part of 1. */
    Swell(Motion fx, float value, double damping, double stiffness, float grain, Step step) {
        this.fx = fx;
        this.value = target = value;
        this.grain = grain;
        this.step = step;
        tune(damping, stiffness);
    }

    /** Another spring from the next to() on. */
    Swell tune(double damping, double stiffness) {
        double omega = Math.sqrt(stiffness), held = Math.min(.9995, damping);
        decay = held * omega;
        wave = omega * Math.sqrt(1 - held * held);
        return this;
    }

    boolean running() { return on; }

    void stop() {
        if (on) Choreographer.getInstance().removeFrameCallback(this);
        on = false;
        done = null;
        velocity = 0;
        target = value;
    }

    void jump(float to) {
        stop();
        value = target = to;
        step.at(to);
    }

    void to(float end) { to(end, velocity, null); }
    void to(float end, Runnable done) { to(end, velocity, done); }
    /** done runs only if nothing else takes over first. */
    void to(float end, float speed, Runnable done) { go(end, speed, false, done); }
    /** For something that leaves: over as soon as it is there, without swinging back into view. */
    void away(float end, float speed, Runnable done) { go(end, speed, true, done); }

    private void go(float end, float start, boolean first, Runnable then) {
        if (on && end == target && start == velocity && first == once) { done = then; return; }
        if (!fx.enabled() || Math.abs(value - end) < grain && Math.abs(start) < grain * 20) {
            stop();
            value = target = end;
            step.at(end);
            if (then != null) then.run();
            return;
        }
        target = end;
        velocity = start;
        from = value - end;
        speed = (start + decay * from) / wave;
        clock = 0;
        last = 0;
        once = first;
        done = then;
        if (on) return;
        on = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override public void doFrame(long now) {
        if (!on) return;
        // A slow frame delays the movement instead of eating a piece of it.
        clock += last == 0 ? .008 : Math.min(.034, (now - last) / 1e9 / pace());
        last = now;
        double fade = Math.exp(-decay * clock), cos = Math.cos(wave * clock), sin = Math.sin(wave * clock);
        double at = fade * (from * cos + speed * sin);
        velocity = (float) (fade * ((speed * wave - decay * from) * cos - (from * wave + decay * speed) * sin));
        boolean over = fade * (Math.abs(from) + Math.abs(speed)) < grain || once && (from > 0 ? at <= grain : at >= -grain);
        value = over ? target : (float) (target + at);
        if (!over) {
            Choreographer.getInstance().postFrameCallback(this);
            step.at(value);
            return;
        }
        Runnable then = done;
        on = false;
        done = null;
        velocity = 0;
        step.at(value);
        if (then != null && !on) then.run();
    }

    private static float pace() { return Build.VERSION.SDK_INT >= 33 ? Math.max(.1f, ValueAnimator.getDurationScale()) : 1; }
}
