package io.github.hoffo1987.riva;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import java.util.HashMap;
import java.util.Map;

/** Rows of a column that make room for each other. What the layout moves starts from where it was and goes there on a spring. */
final class Wake {
    private Wake() {}

    /** Call it before adding, removing or hiding rows of this column. Once for every frame is enough, more do no harm. */
    static void ease(Ui u, ViewGroup column) {
        if (!u.fx.enabled() || !column.isLaidOut() || !column.isShown() || column.getTag(R.id.flowing) != null) return;
        Map<View, Float> was = new HashMap<>();
        for (int i = 0; i < column.getChildCount(); i++) {
            View v = column.getChildAt(i);
            if (v.getVisibility() == View.VISIBLE && v.getHeight() > 0) was.put(v, v.getTop() + v.getTranslationY());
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
                    Float y = was.get(v);
                    if (y == null || v.getVisibility() != View.VISIBLE || Math.abs(y - v.getTop()) < 1) continue;
                    spring(u, v, y - v.getTop());
                }
                return true;
            }
        });
    }
    private static void spring(Ui u, View v, float from) {
        Swell s = (Swell) v.getTag(R.id.flow);
        if (s == null) v.setTag(R.id.flow, s = new Swell(u.fx, 0, .8, 380, .5f, v::setTranslationY));
        // It was still arriving by itself: from here on the spring brings it.
        v.animate().cancel();
        v.setAlpha(1);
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
