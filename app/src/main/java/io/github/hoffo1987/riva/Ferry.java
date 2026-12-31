package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import java.util.ArrayList;
import java.util.List;

/**
 * Carries the pictures that two pages have in common from one to the other, so they are the same pictures and not
 * new ones. Sent back halfway, they turn round.
 */
@SuppressLint("ViewConstructor")
final class Ferry extends View {
    /** Which page the pictures started from. */
    final int home;
    private final ViewGroup pages;
    private final List<Load> loads = new ArrayList<>();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path shape = new Path();
    private final Matrix fit = new Matrix();
    private final RectF box = new RectF();
    private final float[] radii = new float[8];
    private final Swell way;
    private boolean over;

    private static final class Load {
        View from, to;
        final Rect a = new Rect(), b = new Rect();
        float[] ra, rb;
        Bitmap picture;
        BitmapShader shader;
        /** How far down a tall picture is cut, in each place. */
        float ca, cb;
    }

    Ferry(Ui u, ViewGroup pages, int home) {
        super(u.a);
        this.pages = pages;
        this.home = home;
        way = new Swell(u.fx, 0, .86, 270, .001f, v -> move());
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Nothing is taken on board without a picture, or when one of the two places cannot be seen. */
    void take(View from, View to) {
        if (from == null || to == null || !from.isAttachedToWindow() || !to.isAttachedToWindow()) return;
        for (Load l : loads) if (l.to == to) return;
        Load l = new Load();
        l.from = from;
        l.to = to;
        Bitmap one = picture(from), two = picture(to);
        l.picture = one == null || two != null && two.getWidth() > one.getWidth() ? two : one;
        if (l.picture == null || !place(l) || !seen(l.a) || !seen(l.b)) return;
        l.ra = radii(from);
        l.rb = radii(to);
        l.ca = from instanceof ArchiveGrid.Tile ? .42f : .5f;
        l.cb = to instanceof ArchiveGrid.Tile ? .42f : .5f;
        l.shader = new BitmapShader(l.picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        loads.add(l);
    }
    private boolean seen(Rect r) { return r.width() > 0 && r.bottom > 0 && r.top < pages.getHeight() && r.right > 0 && r.left < pages.getWidth(); }
    /** Positions without the movement of the pages themselves. They are read again all the way: lists can scroll. */
    private boolean place(Load l) {
        if (!inside(l.from) || !inside(l.to)) return false;
        l.a.set(0, 0, l.from.getWidth(), l.from.getHeight());
        l.b.set(0, 0, l.to.getWidth(), l.to.getHeight());
        pages.offsetDescendantRectToMyCoords(l.from, l.a);
        pages.offsetDescendantRectToMyCoords(l.to, l.b);
        return true;
    }
    private boolean inside(View v) {
        for (Object p = v.getParent(); p instanceof View; p = ((View) p).getParent()) if (p == pages) return true;
        return false;
    }

    static Bitmap picture(View tile) {
        View v = tile instanceof ViewGroup && ((ViewGroup) tile).getChildCount() > 0 ? ((ViewGroup) tile).getChildAt(0) : tile;
        Drawable d = v instanceof ImageView ? ((ImageView) v).getDrawable() : null;
        return d instanceof BitmapDrawable ? ((BitmapDrawable) d).getBitmap() : null;
    }
    static float[] radii(View tile) {
        if (tile instanceof ArchiveGrid.Tile) return ((ArchiveGrid.Tile) tile).radii();
        if (tile.getBackground() instanceof GradientDrawable) {
            // The getter throws on some versions when a single radius was set.
            try {
                float[] r = ((GradientDrawable) tile.getBackground()).getCornerRadii();
                if (r != null) return r;
            } catch (NullPointerException ignored) {}
        }
        return new float[8];
    }

    boolean leave() {
        if (loads.isEmpty()) return false;
        pages.addView(this, Ui.M, Ui.M);
        // Called just before a frame is drawn: waiting for the next layout would leave that frame without pictures.
        measure(MeasureSpec.makeMeasureSpec(pages.getWidth(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(pages.getHeight(), MeasureSpec.EXACTLY));
        layout(0, 0, pages.getWidth(), pages.getHeight());
        for (Load l : loads) { l.from.setAlpha(0); l.to.setAlpha(0); }
        way.to(1, 0, this::arrive);
        return true;
    }
    /** To the other side, or back to where it came from. */
    void turn(boolean back) { way.to(back ? 0 : 1, way.velocity, this::arrive); }

    private void move() {
        // Only over its place, to the pixel: earlier there would be two.
        boolean there = near() < THERE;
        for (Load l : loads) {
            l.to.setAlpha(there && way.target == 1 ? 1 : 0);
            l.from.setAlpha(there && way.target == 0 ? 1 : 0);
        }
        invalidate();
    }
    void arrive() {
        if (over) return;
        over = true;
        way.stop();
        for (Load l : loads) { l.from.setAlpha(1); l.to.setAlpha(1); }
        if (getParent() != null) pages.removeView(this);
    }
    boolean over() { return over; }
    private static final float THERE = .006f;
    private float near() { return Math.abs(way.target - way.value); }

    @Override protected void onDraw(Canvas c) {
        float t = way.value;
        for (int i = loads.size() - 1; i >= 0; i--) {
            Load l = loads.get(i);
            if (!place(l)) continue;
            box.set(l.a.left + (l.b.left - l.a.left) * t, l.a.top + (l.b.top - l.a.top) * t,
                    l.a.right + (l.b.right - l.a.right) * t, l.a.bottom + (l.b.bottom - l.a.bottom) * t);
            float k = Math.max(0, Math.min(1, t)), cut = l.ca + (l.cb - l.ca) * k;
            for (int j = 0; j < 8; j++) radii[j] = l.ra[j] + (l.rb[j] - l.ra[j]) * k;
            float s = Math.max(box.width() / l.picture.getWidth(), box.height() / l.picture.getHeight());
            fit.setScale(s, s);
            fit.postTranslate(box.left + (box.width() - l.picture.getWidth() * s) / 2, box.top + (box.height() - l.picture.getHeight() * s) * cut);
            l.shader.setLocalMatrix(fit);
            p.setShader(l.shader);
            p.setAlpha(Math.round(255 * Math.min(1, near() / THERE)));
            shape.rewind();
            shape.addRoundRect(box, radii, Path.Direction.CW);
            c.drawPath(shape, p);
        }
    }
}
