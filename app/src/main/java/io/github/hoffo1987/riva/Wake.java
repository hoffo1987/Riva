package io.github.hoffo1987.riva;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import java.util.HashMap;
import java.util.Map;

/** Rows of a column that make room for each other. What the layout moves starts from where it was and goes there on a
 * spring, and what is new comes in when the others have made room. */
final class Wake {
    private Wake() {}

    /** Call it before adding, removing or hiding rows of this column. Once for every frame is enough, more do no harm. */
    static void ease(Ui u, ViewGroup column) {
        if (!u.fx.enabled() || !column.isLaidOut() || !column.isShown() || column.getTag(R.id.flowing) != null) return;
        // For each one its place in the layout, and where it is seen.
        Map<View, float[]> was = new HashMap<>();
        for (int i = 0; i < column.getChildCount(); i++) {
            View v = column.getChildAt(i);
            if (v.getVisibility() == View.VISIBLE && v.getHeight() > 0) was.put(v, new float[]{v.getTop(), v.getTop() + v.getTranslationY()});
        }
        // The column is already as short as it will be: what still has to get there is drawn outside of it.
        if (column.getParent() instanceof ViewGroup) ((ViewGroup) column.getParent()).setClipChildren(false);
        column.setTag(R.id.flowing, true);
        ViewTreeObserver frames = column.getViewTreeObserver();
        frames.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                // A page that was built again is never laid out: it must not be kept.
                boolean gone = !column.isAttachedToWindow();
                if (!gone && column.isLayoutRequested()) return true;
                (frames.isAlive() ? frames : column.getViewTreeObserver()).removeOnPreDrawListener(this);
                column.setTag(R.id.flowing, null);
                if (gone) return true;
                for (int i = 0; i < column.getChildCount(); i++) {
                    View v = column.getChildAt(i);
                    float[] y = was.get(v);
                    if (v.getVisibility() != View.VISIBLE || v.getHeight() == 0) continue;
                    if (y == null) {
                        v.setAlpha(0);
                        u.fx.move(v, Motion.SOFT).setStartDelay(70).alpha(1).start();
                        spring(u, v, u.dp(16));
                    } else if (y[0] != v.getTop()) spring(u, v, y[1] - v.getTop());
                    // The others keep their place, and the movement they may still have.
                }
                return true;
            }
        });
    }
    private static void spring(Ui u, View v, float from) {
        Swell s = (Swell) v.getTag(R.id.flow);
        if (s == null) v.setTag(R.id.flow, s = new Swell(u.fx, 0, .8, 380, .5f, v::setTranslationY));
        float speed = s.running() ? s.velocity : 0;
        s.jump(from);
        s.to(0, speed, null);
    }

    /** The row folds away on top of its neighbors, which are already closing the gap. */
    static void remove(Ui u, ViewGroup column, View row) {
        if (!u.fx.enabled() || !column.isLaidOut() || !column.isShown() || row.getHeight() == 0) { column.removeView(row); return; }
        column.getOverlay().add(row);
        row.setPivotX(row.getWidth() / 2f);
        row.setPivotY(row.getHeight() / 2f);
        row.animate().cancel();
        row.animate().setStartDelay(0).setDuration(Motion.EFFECT.millis).setInterpolator(Motion.EFFECT).alpha(0).scaleX(.9f).scaleY(.55f)
                .withEndAction(() -> column.getOverlay().remove(row)).start();
    }
}
