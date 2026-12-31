package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.OverScroller;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

/** One file on the stage. It knows how to fit, zoom and move its picture, and nothing about gestures. */
@SuppressLint("ViewConstructor")
final class StagePage extends ViewGroup {
    interface Host {
        /** The picture is as good as it gets for now. */
        void ready(StagePage p);
        void failed(StagePage p, boolean gone);
    }

    /** Clips, frames and photos are all drawn inside this many pixels before anyone zooms. */
    private static final long SHARP = 16_000_000, MOVING = 2_000_000;

    final MainActivity a;
    final Library.Item item;
    private final Host host;
    private final Picture picture;
    private TextureView screen;
    private Bitmap still;
    private View trouble;
    boolean failed;
    /** Pixels of the file itself, 0 until it has been read. */
    int sourceWidth, sourceHeight;
    private int decodedWidth;
    private boolean sharp, asked;
    private float naturalWidth, naturalHeight;
    private Future<?> job;

    float zoom = 1;
    private float dx, dy;
    private final Swell settle;
    private float zoomFrom, zoomTo, moveX, moveY, toX, toY;
    private final OverScroller scroller;
    private int flungX, flungY;

    // Where the picture is drawn when it is not simply fitted to the screen.
    private final RectF frame = new RectF(), whole = new RectF(), outer = new RectF();
    private final Path clip = new Path();
    private boolean framed;
    private final float[] radii = new float[8];
    private float cut;

    StagePage(MainActivity a, Library.Item item, Host host) {
        super(a);
        this.a = a;
        this.item = item;
        this.host = host;
        picture = new Picture();
        addView(picture);
        scroller = new OverScroller(a);
        settle = new Swell(a.ui.fx, 1, .92, 420, .0008f, f -> {
            zoom = (float) Math.exp(Math.log(zoomFrom) + (Math.log(zoomTo) - Math.log(zoomFrom)) * f);
            dx = moveX + (toX - moveX) * f;
            dy = moveY + (toY - moveY) * f;
            apply();
        });
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (item.video && item.width > 0 && item.height > 0) natural(item.width, item.height);
    }

    // Content

    /** start is what the tile was already showing, so the first frame is never empty. */
    void load(ExecutorService pool, Drawable start) {
        if (start != null) picture.setImageDrawable(start);
        a.library.load(picture, item, item.video ? 800 : 320);
        if (!item.video) decode(pool, false);
    }

    private void decode(ExecutorService pool, boolean zoomed) {
        int w = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
        int h = getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels;
        long most = a.getSystemService(ActivityManager.class).isLowRamDevice() ? SHARP / 2 : SHARP;
        if (job != null) job.cancel(true);
        job = pool.submit(() -> {
            int[] size = new int[3];
            try {
                Drawable d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(a.getContentResolver(), item.uri), (decoder, info, src) -> {
                    int sw = info.getSize().getWidth(), sh = info.getSize().getHeight();
                    size[0] = sw;
                    size[1] = sh;
                    double fit = Math.min(w / (double) sw, h / (double) sh);
                    double scale = zoomed || fit > .6 ? 1 : fit;
                    scale = Math.min(scale, Math.sqrt((info.isAnimated() ? MOVING : most) / ((double) sw * sh)));
                    scale = Math.min(scale, 8192. / Math.max(sw, sh));
                    int wide = size[2] = Math.max(1, (int) (sw * scale));
                    if (scale < 1) decoder.setTargetSize(wide, Math.max(1, (int) (sh * scale)));
                });
                post(() -> {
                    if (job == null) return;
                    a.library.cancel(picture);
                    sharp = true;
                    sourceWidth = size[0];
                    sourceHeight = size[1];
                    decodedWidth = size[2];
                    picture.setImageDrawable(d);
                    natural(size[0], size[1]);
                    play(a.ui.fx.enabled());
                    host.ready(this);
                });
            } catch (IOException | RuntimeException | OutOfMemoryError broken) {
                boolean gone = broken instanceof FileNotFoundException;
                // A sharper copy that does not fit in memory is not a failure: the first one is still there.
                post(() -> { if (job != null && !sharp) host.failed(this, gone); });
            }
        });
    }

    /** Once the finger asks for detail the screen-sized copy is not enough. */
    void sharpen(ExecutorService pool) {
        if (asked || !sharp || item.video || zoom < 1.15f || decodedWidth >= sourceWidth || moving() != null) return;
        asked = true;
        decode(pool, true);
    }

    AnimatedImageDrawable moving() {
        Drawable d = picture.getDrawable();
        return d instanceof AnimatedImageDrawable ? (AnimatedImageDrawable) d : null;
    }
    void play(boolean value) {
        AnimatedImageDrawable d = moving();
        if (d == null) return;
        if (value) d.start(); else d.stop();
    }

    /** Surface for the player, under the poster. It keeps the last frame when the player leaves. */
    TextureView screen() {
        if (screen == null) {
            screen = new TextureView(a);
            screen.setOpaque(false);
            screen.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(screen, 0);
        }
        return screen;
    }
    /** The first frame is on screen. */
    void lift() {
        a.library.cancel(picture);
        if (a.ui.fx.enabled()) picture.animate().alpha(0).setDuration(140).start();
        else picture.setAlpha(0);
    }
    /** Copies the current frame. Once the app is stopped it is too late, the surface is gone before anyone is told. */
    void copy() {
        if (screen == null || !screen.isAvailable() || picture.getAlpha() > .5f) return;
        try { still = screen.getBitmap(); } catch (RuntimeException | OutOfMemoryError tight) { /* The first poster is fine. */ }
    }
    /** Covers a surface that is about to go, or already gone, with that copy or with the first poster. */
    void hold() {
        if (screen == null || picture.getAlpha() > .5f) return;
        copy();
        picture.animate().cancel();
        if (still != null) picture.setImageDrawable(new android.graphics.drawable.BitmapDrawable(getResources(), still));
        still = null;
        picture.setAlpha(1);
    }

    /** Takes the place of the picture. null removes it. */
    void trouble(View v) {
        if (trouble != null) removeView(trouble);
        trouble = v;
        failed = v != null;
        picture.setVisibility(failed ? GONE : VISIBLE);
        if (screen != null) screen.setVisibility(failed ? GONE : VISIBLE);
        if (v != null) addView(v);
    }

    void natural(float w, float h) {
        if (w <= 0 || h <= 0 || w == naturalWidth && h == naturalHeight) return;
        naturalWidth = w;
        naturalHeight = h;
        apply();
        requestLayout();
    }

    void recycle() {
        Future<?> old = job;
        job = null;
        if (old != null) old.cancel(true);
        settle.stop();
        scroller.forceFinished(true);
        a.library.cancel(picture);
        play(false);
        still = null;
        picture.setImageDrawable(null);
    }

    // Geometry

    private float fit() { return Math.min(getWidth() / naturalWidth, getHeight() / naturalHeight); }

    /** Rectangle of the picture as it is now, zoom included. False while its shape is unknown. */
    boolean content(RectF out) {
        if (failed || naturalWidth <= 0 || getWidth() == 0) {
            out.set(0, 0, getWidth(), getHeight());
            return false;
        }
        float w = naturalWidth * fit() * zoom / 2, h = naturalHeight * fit() * zoom / 2;
        float x = getWidth() / 2f + dx, y = getHeight() / 2f + dy;
        out.set(x - w, y - h, x + w, y + h);
        return true;
    }

    /** Draws the picture inside r, cropped like a tile when the shape differs. above is the part of the crop taken from the top. */
    void frame(RectF r, float[] corners, float extraLeft, float extraRight, float above) {
        frame.set(r);
        outer.set(r.left - extraLeft, r.top, r.right + extraRight, r.bottom);
        System.arraycopy(corners, 0, radii, 0, 8);
        cut = above;
        framed = true;
        invalidate();
    }
    void unframe() {
        if (!framed) return;
        framed = false;
        invalidate();
    }

    @Override protected void dispatchDraw(Canvas c) {
        if (!framed) { super.dispatchDraw(c); return; }
        content(whole);
        float s = Math.max(frame.width() / whole.width(), frame.height() / whole.height());
        int save = c.save();
        c.clipRect(frame);
        if (radii[0] > .5f || radii[2] > .5f || radii[4] > .5f || radii[6] > .5f) {
            clip.rewind();
            clip.addRoundRect(outer, radii, Path.Direction.CW);
            c.clipPath(clip);
        }
        c.translate(frame.centerX(), frame.top + frame.height() * cut + whole.height() * s * (.5f - cut));
        c.scale(s, s);
        c.translate(-whole.centerX(), -whole.centerY());
        super.dispatchDraw(c);
        c.restoreToCount(save);
    }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        setMeasuredDimension(w, h);
        picture.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        if (screen != null) {
            float s = naturalWidth <= 0 ? 0 : Math.min(w / naturalWidth, h / naturalHeight);
            screen.measure(MeasureSpec.makeMeasureSpec(s == 0 ? w : Math.round(naturalWidth * s), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(s == 0 ? h : Math.round(naturalHeight * s), MeasureSpec.EXACTLY));
        }
        if (trouble != null) trouble.measure(MeasureSpec.makeMeasureSpec(Math.min(w - a.ui.dp(48), a.ui.dp(360)), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.AT_MOST));
    }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            int x = (r - l - v.getMeasuredWidth()) / 2, y = (b - t - v.getMeasuredHeight()) / 2;
            v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
        }
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        settle.stop();
        scroller.forceFinished(true);
        zoom = 1;
        dx = dy = 0;
        apply();
    }

    private void apply() {
        if (framed) invalidate();
        picture.place();
    }

    // Zoom and movement

    private float limitX() { return Math.max(0, (naturalWidth * fit() * zoom - getWidth()) / 2); }
    private float limitY() { return Math.max(0, (naturalHeight * fit() * zoom - getHeight()) / 2); }
    private static float clamp(float v, float limit) { return Math.max(-limit, Math.min(limit, v)); }

    boolean zoomable() { return !failed && !item.video && naturalWidth > 0; }
    private float most() {
        float pixels = sourceWidth > 0 ? 2.5f * sourceWidth / (naturalWidth * fit()) : 4;
        return Math.max(4, Math.min(16, pixels));
    }

    void grab() {
        settle.stop();
        scroller.forceFinished(true);
    }
    /** The point between the fingers stays between the fingers. */
    void pinch(float factor, float x, float y) {
        float next = Math.max(.5f, Math.min(most() * 1.25f, zoom * factor));
        // Past the ends the picture resists instead of stopping dead.
        if (next < 1 && factor < 1 || next > most() && factor > 1) next = zoom * (1 + (factor - 1) * .45f);
        scale(Math.max(.5f, next), x, y);
        if (zoom > 1) { dx = clamp(dx, limitX()); dy = clamp(dy, limitY()); }
        apply();
    }
    private void scale(float next, float x, float y) {
        float ratio = next / zoom;
        dx = dx * ratio + (x - getWidth() / 2f) * (1 - ratio);
        dy = dy * ratio + (y - getHeight() / 2f) * (1 - ratio);
        zoom = next;
    }
    void pan(float x, float y) {
        dx = zoom < 1 ? dx + x : clamp(dx + x, limitX());
        dy = zoom < 1 ? dy + y : clamp(dy + y, limitY());
        apply();
    }
    /** Whether the picture still has something to show on the side the finger uncovers. */
    boolean canMove(float x) { return x > 0 ? dx < limitX() - 1 : dx > -limitX() + 1; }

    void doubleTap(float x, float y) {
        if (!zoomable()) return;
        // Enough to fill the screen, so a wide photo on a tall phone opens up in one gesture.
        float fill = Math.max(getWidth() / (naturalWidth * fit()), getHeight() / (naturalHeight * fit()));
        aim(zoom > 1.05f ? 1 : Math.max(2.4f, Math.min(4, fill)), x, y);
    }
    void zoomBy(float factor) { if (zoomable()) aim(Math.max(1, Math.min(most(), zoom * factor)), getWidth() / 2f, getHeight() / 2f); }
    /** Out of sight, it goes back to fit the screen without anyone seeing it. */
    void reset() {
        grab();
        zoom = 1;
        dx = dy = 0;
        apply();
    }
    /** Back inside the limits after a pinch. */
    void rest() {
        if (zoom < 1) aim(1, getWidth() / 2f, getHeight() / 2f);
        else if (zoom > most()) aim(most(), getWidth() / 2f, getHeight() / 2f);
    }
    private void aim(float target, float x, float y) {
        grab();
        float oldZoom = zoom, oldX = dx, oldY = dy;
        scale(target, x, y);
        toX = clamp(dx, limitX());
        toY = clamp(dy, limitY());
        zoom = oldZoom;
        dx = oldX;
        dy = oldY;
        zoomFrom = zoom;
        zoomTo = target;
        moveX = dx;
        moveY = dy;
        settle.value = 0;
        settle.to(1);
    }
    void fling(float vx, float vy) {
        if (!a.ui.fx.enabled()) return;
        int x = Math.round(limitX()), y = Math.round(limitY());
        flungX = Math.round(dx);
        flungY = Math.round(dy);
        scroller.fling(flungX, flungY, Math.round(vx), Math.round(vy), -x, x, -y, y);
        postInvalidateOnAnimation();
        postOnAnimation(this::glide);
    }
    private void glide() {
        if (!scroller.computeScrollOffset()) return;
        dx = clamp(dx + scroller.getCurrX() - flungX, limitX());
        dy = clamp(dy + scroller.getCurrY() - flungY, limitY());
        flungX = scroller.getCurrX();
        flungY = scroller.getCurrY();
        apply();
        postOnAnimation(this::glide);
    }

    private final class Picture extends ImageView {
        private final Matrix m = new Matrix();
        private final RectF from = new RectF(), to = new RectF();

        Picture() {
            super(StagePage.this.a);
            setScaleType(ScaleType.MATRIX);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        /** Library clears its target first. Here that would be a flash of black. */
        @Override public void setImageBitmap(Bitmap b) {
            if (b == null || sharp) return;
            super.setImageBitmap(b);
        }
        @Override public void setImageDrawable(Drawable d) {
            super.setImageDrawable(d);
            // Also called by the constructor of ImageView, before our fields exist.
            if (d == null || m == null) return;
            if (naturalWidth <= 0 || !sharp && !item.video) natural(d.getIntrinsicWidth(), d.getIntrinsicHeight());
            // MediaStore keeps the stored size of a video, not the one after its rotation. The thumbnail knows.
            else if (item.video && screen == null && (naturalWidth > naturalHeight) != (d.getIntrinsicWidth() > d.getIntrinsicHeight()))
                natural(d.getIntrinsicWidth(), d.getIntrinsicHeight());
            place();
        }
        void place() {
            Drawable d = getDrawable();
            if (d == null || !content(to)) return;
            from.set(0, 0, Math.max(1, d.getIntrinsicWidth()), Math.max(1, d.getIntrinsicHeight()));
            m.setRectToRect(from, to, Matrix.ScaleToFit.FILL);
            setImageMatrix(m);
            invalidate();
        }
    }
}
