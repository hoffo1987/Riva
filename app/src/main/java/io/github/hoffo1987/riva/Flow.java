package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.view.View;
import android.view.ViewGroup;

/** Chips on as many lines as they need. */
@SuppressLint("ViewConstructor")
final class Flow extends ViewGroup {
    private final int gap;
    Flow(Ui u, int gapDp) {
        super(u.a);
        gap = u.dp(gapDp);
    }
    @Override protected void onMeasure(int ws, int hs) {
        int width = MeasureSpec.getSize(ws), x = 0, y = 0, line = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            v.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
            if (x > 0 && x + v.getMeasuredWidth() > width) { x = 0; y += line + gap; line = 0; }
            x += v.getMeasuredWidth() + gap;
            line = Math.max(line, v.getMeasuredHeight());
        }
        setMeasuredDimension(width, y + line);
    }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        int width = r - l, x = 0, y = 0, line = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            int w = v.getMeasuredWidth(), h = v.getMeasuredHeight();
            if (x > 0 && x + w > width) { x = 0; y += line + gap; line = 0; }
            int left = rtl ? width - x - w : x;
            v.layout(left, y, left + w, y + h);
            x += w + gap;
            line = Math.max(line, h);
        }
    }
}
