package io.github.hoffo1987.riva;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.TargetApi;
import android.app.Activity;
import android.graphics.Outline;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.window.SplashScreenView;

/** From the launch screen to the bay: the page comes in from the edges and the porthole closes on the sea of Home. */
@TargetApi(31)
final class Launch {
    private static final int MILLIS = 340, LATE = 2000, PATIENCE = 600;

    private Launch() {}

    static void handOver(Activity a, Ui u) {
        long since = SystemClock.uptimeMillis();
        a.getSplashScreen().setOnExitAnimationListener(v -> {
            // The system gives up handing over the picture after two seconds and then sends an empty page: that one just goes.
            if (!u.fx.enabled() || !v.isAttachedToWindow() || SystemClock.uptimeMillis() - since > LATE) { v.remove(); return; }
            // Home still has work to do after its first frame: the passage waits for a quiet moment, though not for long, or it would skip.
            Runnable go = () -> { if (!v.getClipToOutline()) close(v, u.landscape() ? 0 : -.2f * v.getHeight()); };
            a.getMainLooper().getQueue().addIdleHandler(() -> { go.run(); return false; });
            v.postDelayed(go, PATIENCE);
        });
    }

    private static void close(SplashScreenView v, float rise) {
        float x = v.getWidth() / 2f, y = v.getHeight() / 2f, all = (float) Math.hypot(x, y);
        View icon = v.getIconView();
        // The icon may live on a surface of its own, which no clip touches: it is made smaller instead. Two thirds of it are picture.
        float porthole = icon == null ? 0 : icon.getWidth() / 3f;
        float[] reach = {all};
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) {
                int r = Math.round(reach[0]);
                o.setRoundRect(Math.round(x) - r, Math.round(y) - r, Math.round(x) + r, Math.round(y) + r, r);
            }
        });
        v.setClipToOutline(true);
        ValueAnimator shut = ValueAnimator.ofFloat(0, 1);
        shut.setDuration(MILLIS);
        shut.setInterpolator(Motion.SOFT);
        shut.addUpdateListener(t -> {
            float q = Math.min(1, (float) t.getAnimatedValue());
            reach[0] = all * (1 - q);
            v.invalidateOutline();
            v.setTranslationY(rise * q);
            if (porthole == 0) return;
            float size = Math.min(1, reach[0] / porthole);
            icon.setScaleX(size);
            icon.setScaleY(size);
        });
        shut.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator done) { v.remove(); }
        });
        shut.start();
    }
}
