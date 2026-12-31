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
 * and separates from them. The last one can stand apart, when it does something that should not be hit by mistake.
 */
@SuppressLint("ViewConstructor")
final class StageCells extends ViewGroup {
    private static final float OUTER = 28, INNER = 4;

    private final MainActivity a;
    private final Ui u;
    private final int fill, pressed, chosen, height, gap, wide;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float[] radii = new float[8];
    /** Outer corners in dp: top left, top right, bottom right, bottom left. */
    private float topLeft = OUTER, topRight = OUTER, bottomRight = OUTER, bottomLeft = OUTER;
    /** Top corners on the two sides of the wide space. */
    private float seam = OUTER;
    private boolean radio, apart;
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
        gap = u.dp(4);
        wide = u.dp(12);
        setWillNotDraw(false);
    }

    /** One of these is always chosen. */
    void radio() { radio = true; }
    /** The last one keeps its distance. */
    void apart() { apart = true; }

    Cell add(String icon, int color, CharSequence label, Runnable click) {
        ImageView v = u.icon(icon, color, 24);
        Cell c = new Cell(v, label, click);
        c.setTooltipText(label);
        addView(c);
        return c;
    }
    /** With its name below, for as long as every name fits. label is what is spoken. */
    Cell add(String icon, int color, CharSequence label, CharSequence name, int quiet, Runnable click) {
        Cell c = add(icon, color, label, click);
        c.name = u.one(name, 12, false, quiet);
        c.name.setEllipsize(null);
        c.name.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        c.removeView(c.face);
        android.widget.LinearLayout box = u.col();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        u.add(box, c.face, 24, 24);
        android.widget.LinearLayout.LayoutParams p = new android.widget.LinearLayout.LayoutParams(Ui.W, Ui.W);
        p.topMargin = u.dp(4);
        box.addView(c.name, p);
        c.addView(box, u.frame(Ui.W, Ui.W, Gravity.CENTER));
        return c;
    }
    Cell add(TextView v, CharSequence label, Runnable click) {
        v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        Cell c = new Cell(v, label, click);
        addView(c);
        return c;
    }

    void corners(float tl, float tr, float br, float bl, float between) {
        if (tl == topLeft && tr == topRight && br == bottomRight && bl == bottomLeft && between == seam) return;
        topLeft = tl;
        topRight = tr;
        bottomRight = br;
        bottomLeft = bl;
        seam = between;
        invalidate();
    }

    @Override protected void onMeasure(int ws, int hs) {
        int n = getChildCount(), all = MeasureSpec.getMode(ws) == MeasureSpec.UNSPECIFIED ? n * u.dp(60) : MeasureSpec.getSize(ws);
        int tall = Math.max(least, u.dp(height)), one = Math.max(0, all - gaps()) / Math.max(1, n);
        // All the names or none: a row with holes in it looks broken. On its side a phone has no height to give them.
        boolean names = !u.landscape();
        for (int i = 0; i < n; i++) {
            TextView name = ((Cell) getChildAt(i)).name;
            names &= name != null && name.getPaint().measureText(name.getText().toString()) + u.dp(8) <= one;
        }
        for (int i = 0; i < n; i++) {
            Cell v = (Cell) getChildAt(i);
            if (v.name != null) v.name.setVisibility(names ? VISIBLE : GONE);
            v.measure(MeasureSpec.makeMeasureSpec(one, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            tall = Math.max(tall, v.getMeasuredHeight() + (names ? u.dp(20) : 0));
        }
        for (int i = 0; i < n; i++) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(one, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(tall, MeasureSpec.EXACTLY));
        setMeasuredDimension(all, tall);
    }
    private int gaps() { return Math.max(0, gap * (getChildCount() - 1) + (apart ? wide - gap : 0)); }
    /** Whether the wide space comes after this place, counted from the left. */
    private boolean split(int place, int n, boolean rtl) { return apart && n > 1 && place == (rtl ? 0 : n - 2); }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { place(); }

    private void place() {
        int n = getChildCount();
        if (n == 0 || getWidth() == 0) return;
        float sum = 0, room = getWidth() - gaps(), at = 0;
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
            at += w + (split(i, n, rtl) ? wide : gap);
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
            boolean first = i == 0, last = i == n - 1, before = split(i, n, rtl), after = i > 0 && split(i - 1, n, rtl);
            corner(0, first ? topLeft : after ? seam : INNER, round);
            corner(2, last ? topRight : before ? seam : INNER, round);
            corner(4, last ? bottomRight : before ? OUTER : INNER, round);
            corner(6, first ? bottomLeft : after ? OUTER : INNER, round);
            path.rewind();
            path.addRoundRect(v.from, 0, v.to, getHeight(), radii, Path.Direction.CW);
            p.setColor(Ui.mix(Ui.mix(fill, chosen, on), pressed, press * (1 - on * .6f)));
            c.drawPath(path, p);
        }
    }
    /** A favorite throws a ring and a few drops, over the button and never out of it. */
    @Override protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        for (int i = 0; i < getChildCount(); i++) {
            Cell v = (Cell) getChildAt(i);
            float t = v.splash.value;
            if (t <= 0 || t >= 1) continue;
            float d = u.density, x = v.getLeft() + v.getWidth() / 2f, y = v.top() , out = 1 - (1 - t) * (1 - t);
            p.setColor(Ui.alpha(v.spray, .7f * (1 - t)));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.4f * d * (1 - t));
            c.drawCircle(x, y, (8 + 14 * out) * d, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.alpha(v.spray, Math.min(1, 2 * (1 - t))));
            for (int k = 0; k < 8; k++) {
                double way = Math.PI * (k / 4.0 + .125);
                float far = (11 + (k % 2 == 0 ? 15 : 11) * out) * d;
                c.drawCircle(x + far * (float) Math.cos(way), y + far * (float) Math.sin(way), (k % 2 == 0 ? 2 : 1.5f) * d * (1 - t * .6f), p);
            }
        }
    }
    private void corner(int i, float rest, float round) {
        radii[i] = radii[i + 1] = u.density * (rest + (OUTER - rest) * round);
    }

    final class Cell extends FrameLayout {
        final View face;
        final Swell press, on, splash;
        TextView name;
        private int spray;
        private float from, to;
        private boolean chosen, held;

        Cell(View face, CharSequence label, Runnable click) {
            super(a);
            this.face = face;
            press = new Swell(a.ui.fx, 0, .82, 700, .002f, v -> place());
            on = new Swell(a.ui.fx, 0, .8, 700, .002f, v -> StageCells.this.invalidate());
            splash = new Swell(a.ui.fx, 1, 1, 90, .004f, v -> StageCells.this.invalidate());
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
        void splash(int color) {
            if (!u.fx.enabled()) return;
            spray = color;
            splash.jump(0);
            splash.to(1);
        }
        /** Middle of the icon, wherever its name puts it. */
        private float top() { return face.getHeight() / 2f + face.getTop() + (face.getParent() == this ? 0 : ((View) face.getParent()).getTop()); }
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
