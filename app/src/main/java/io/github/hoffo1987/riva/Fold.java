package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.widget.ImageView;

/** A picture that can be folded in three like a letter. 1 is open and costs what any picture costs. */
@SuppressLint("ViewConstructor")
class Fold extends ImageView {
    private static final int PARTS = 3;
    private final float corner;
    private final Paint shade = new Paint();
    private final Path round = new Path();
    private final Matrix lean = new Matrix();
    private final float[] flat = new float[8], leaning = new float[8];
    private float open = 1;

    Fold(Ui u, int radius) {
        super(u.a);
        corner = u.dp(radius);
        u.clip(this, u.high, radius);
    }

    void open(float to) {
        open = Math.max(0, Math.min(1, to));
        // The plain background is a whole square and knows nothing of folds.
        getBackground().setAlpha(open < 1 ? 0 : 255);
        setClipToOutline(open >= 1);
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        round.rewind();
        round.addRoundRect(0, 0, w, h, corner, corner, Path.Direction.CW);
    }

    @Override protected void onDraw(Canvas c) {
        if (open >= 1) { super.onDraw(c); return; }
        double angle = (1 - open) * Math.PI * .47;
        float w = getWidth(), h = getHeight() / (float) PARTS, cos = (float) Math.cos(angle), sin = (float) Math.sin(angle), y = (getHeight() - getHeight() * cos) / 2;
        for (int i = 0; i < PARTS; i++, y += h * cos) {
            float far = i % 2 * sin * w * .09f, near = (i + 1) % 2 * sin * w * .09f;
            corners(flat, 0, 0, i * h, w, (i + 1) * h);
            corners(leaning, far, near, y, w, y + h * cos);
            if (!lean.setPolyToPoly(flat, 0, leaning, 0, 4)) continue;
            c.save();
            c.concat(lean);
            c.clipRect(0, i * h, w, (i + 1) * h);
            c.clipPath(round);
            super.onDraw(c);
            shade.setColor(Ui.alpha(0xff101430, (i % 2 == 0 ? .12f : .42f) * sin));
            c.drawRect(0, i * h, w, (i + 1) * h, shade);
            c.restore();
        }
    }
    private static void corners(float[] to, float top, float bottom, float y0, float w, float y1) {
        to[0] = top; to[1] = y0;
        to[2] = w - top; to[3] = y0;
        to[4] = w - bottom; to[5] = y1;
        to[6] = bottom; to[7] = y1;
    }
}
