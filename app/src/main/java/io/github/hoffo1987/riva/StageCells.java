package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * Buttons that share one body. The pressed one swells and pushes its neighbors, the chosen one rounds off
 * and separates from them.
 */
@SuppressLint("ViewConstructor")
final class StageCells extends ViewGroup {
    private static final float OUTER = 28, INNER = 6;

    private final MainActivity a;
    private final Ui u;
    private final int fill, pressed, chosen, height, gap;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float[] radii = new float[8];
    /** Outer corners in dp: top left, top right, bottom right, bottom left. */
    private float topLeft = OUTER, topRight = OUTER, bottomRight = OUTER, bottomLeft = OUTER;
    private boolean radio;
    /** Pixels, when a piece beside this one is taller. */
    int least;

    StageCells(MainActivity a, int fill, int pressed, int chosen, int heightDp) {
        super(a);
        this.a = a;
        u = a.ui;
        this.fill = fill;
        this.pressed = pressed;
        this.chosen = chosen;
        height = heightDp;
        gap = u.dp(3);
        setWillNotDraw(false);
    }

    /** One of these is always chosen. */
    void radio() { radio = true; }

    Cell add(String icon, int color, CharSequence label, Runnable click) {
        ImageView v = u.icon(icon, color, 24);
        Cell c = new Cell(v, label, click);
        c.setTooltipText(label);
        addView(c);
        return c;
    }
    Cell add(TextView v, CharSequence label, Runnable click) {
        v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        Cell c = new Cell(v, label, click);
        addView(c);
        return c;
    }

    void corners(float tl, float tr, float br, float bl) {
        if (tl == topLeft && tr == topRight && br == bottomRight && bl == bottomLeft) return;
        topLeft = tl;
        topRight = tr;
        bottomRight = br;
        bottomLeft = bl;
        invalidate();
    }

    @Override protected void onMeasure(int ws, int hs) {
        int n = getChildCount(), wide = MeasureSpec.getMode(ws) == MeasureSpec.UNSPECIFIED ? n * u.dp(60) : MeasureSpec.getSize(ws);
        int tall = Math.max(least, u.dp(height));
        for (int i = 0; i < n; i++) {
            View v = getChildAt(i);
            v.measure(MeasureSpec.makeMeasureSpec((wide - gap * (n - 1)) / n, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            tall = Math.max(tall, v.getMeasuredHeight());
        }
        for (int i = 0; i < n; i++) getChildAt(i).measure(MeasureSpec.makeMeasureSpec((wide - gap * (n - 1)) / n, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(tall, MeasureSpec.EXACTLY));
        setMeasuredDimension(wide, tall);
    }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { place(); }

    private void place() {
        int n = getChildCount();
        if (n == 0 || getWidth() == 0) return;
        float sum = 0, room = getWidth() - gap * (n - 1), at = 0;
        for (int i = 0; i < n; i++) sum += 1 + .26f * ((Cell) getChildAt(i)).press.value;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < n; i++) {
            Cell c = (Cell) getChildAt(rtl ? n - 1 - i : i);
            float w = room * (1 + .26f * c.press.value) / sum;
            c.from = at;
            c.to = at + w;
            // The child keeps its size and slides, so nothing is measured while it moves.
            int x = Math.round(at + (w - c.getMeasuredWidth()) / 2);
            c.layout(x, 0, x + c.getMeasuredWidth(), getHeight());
            at += w + gap;
        }
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        int n = getChildCount();
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < n; i++) {
            Cell v = (Cell) getChildAt(rtl ? n - 1 - i : i);
            float press = Math.max(0, Math.min(1, v.press.value)), on = Math.max(0, Math.min(1, v.on.value));
            float round = Math.max(press * .7f, on);
            boolean first = i == 0, last = i == n - 1;
            corner(0, first ? topLeft : INNER, round);
            corner(2, last ? topRight : INNER, round);
            corner(4, last ? bottomRight : INNER, round);
            corner(6, first ? bottomLeft : INNER, round);
            path.rewind();
            path.addRoundRect(v.from, 0, v.to, getHeight(), radii, Path.Direction.CW);
            p.setColor(Ui.mix(Ui.mix(fill, chosen, on), pressed, press * (1 - on * .6f)));
            c.drawPath(path, p);
        }
    }
    private void corner(int i, float rest, float round) {
        radii[i] = radii[i + 1] = u.density * (rest + (OUTER - rest) * round);
    }

    final class Cell extends FrameLayout {
        final View face;
        final Swell press, on;
        private float from, to;
        private boolean chosen, held;

        Cell(View face, CharSequence label, Runnable click) {
            super(a);
            this.face = face;
            press = new Swell(a.ui.fx, 0, .58, 700, .002f, v -> place());
            on = new Swell(a.ui.fx, 0, .8, 700, .002f, v -> StageCells.this.invalidate());
            addView(face, u.frame(Ui.W, Ui.W, Gravity.CENTER));
            setContentDescription(label);
            Drawable ring = new StageTone(u).hit(24, false);
            setForeground(ring);
            setDefaultFocusHighlightEnabled(false);
            setFocusable(true);
            setOnClickListener(v -> {
                u.buzz(v, HapticFeedbackConstants.VIRTUAL_KEY);
                click.run();
            });
        }
        void choose(boolean value, boolean move) {
            chosen = value;
            setSelected(value);
            if (move) on.to(value ? 1 : 0); else on.jump(value ? 1 : 0);
        }
        void icon(String name, int color) { ((ImageView) face).setImageDrawable(u.pict(name, color, 24)); }

        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            // Called by the constructor of View as well.
            if (press == null || isPressed() == held) return;
            held = isPressed();
            press.to(held ? 1 : 0);
            RivaIcon glyph = RivaIcon.find(this);
            if (glyph != null) glyph.pressure(held && u.fx.enabled() ? 1 : 0);
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
            super.onInitializeAccessibilityNodeInfo(n);
            n.setClassName(radio ? "android.widget.RadioButton" : Button.class.getName());
            n.setCheckable(radio);
            n.setChecked(radio && chosen);
            if (radio) n.setSelected(false);
        }
    }
}
