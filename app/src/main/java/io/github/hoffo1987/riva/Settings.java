package io.github.hoffo1987.riva;

import android.Manifest;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.NotificationManager;
import android.app.StatusBarManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import androidx.annotation.RequiresApi;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Preferences. The look comes first, because it is the part people play with. */
final class Settings extends Screen {
    private static final int[] MODES = {R.string.settings_mode_system, R.string.settings_mode_light, R.string.settings_mode_dark};
    /** Baia first. The numbers are stored on phones, so only the order on the page changes. */
    private static final int[] PALETTES = {Ui.BAY, 0, 1, 2, Ui.DYNAMIC};
    /** What the dot of each palette becomes when it is chosen: Iris, Laguna, Corallo, Baia. The shell belongs to what has been saved. */
    private static final Forms.Kind[] MARKS = {Forms.Kind.SUN, Forms.Kind.PEBBLE, Forms.Kind.STARFISH, Forms.Kind.HELM, Forms.Kind.BUOY};
    private static final String NOTICES = "android.permission.POST_NOTIFICATIONS";
    /** Home in small, by mood, palette and size. A change of theme shows them again at once. */
    private static final LruCache<String, Bitmap> SCENES = new LruCache<>(4);
    /** The last picture of each side of the day. After a change of color it stays until the new one is ready. */
    private static final Bitmap[] LAST = new Bitmap[2];

    private final List<Mini> minis = new ArrayList<>();
    /** Miniatures on their way, and who waits for them. */
    private final java.util.Map<String, List<java.util.function.Consumer<Bitmap>>> painting = new java.util.HashMap<>();
    private final List<Swatch> swatches = new ArrayList<>();
    private ScrollView scroll;
    private View veil;
    private LinearLayout page, downloads, files, space, copies;
    private boolean notices, asks;
    private String spaceKey;
    /** The choice before the last one, and when it changed: the shapes keep moving across a rebuild. */
    private int wasMode, wasPalette;
    private long since;
    /** The place to go back to, and how far the page let it go. Sideways the page is shorter, and a phone turned back still finds its place. */
    private int wanted, reached;

    Settings(MainActivity a) {
        super(a);
        wasMode = u.mode;
        wasPalette = u.palette;
    }

    @Override View build() {
        FrameLayout stage = new FrameLayout(a) {
            // Permissions change in system pages and dialogs, and this is how we hear about it.
            @Override public void onWindowFocusChanged(boolean focused) {
                super.onWindowFocusChanged(focused);
                if (focused) notices();
            }
            /** While it slides away, already invisible, a tap belongs to the page that comes in. */
            @Override public boolean dispatchTouchEvent(MotionEvent e) {
                return (e.getActionMasked() != MotionEvent.ACTION_DOWN || a.tab == 2) && super.dispatchTouchEvent(e);
            }
        };
        scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        page = u.col();
        scroll.addView(page, Ui.M, Ui.W);
        stage.addView(scroll);
        // Rows go under the clock and are not seen there. insets() says how tall it is.
        veil = new View(a);
        veil.setBackground(new Dock.Haze(u.bg, u.dp(8)));
        stage.addView(veil, u.frame(Ui.M, 0, Gravity.TOP));

        u.add(page, u.page(R.string.tab_settings));
        u.gap(page, 24);
        // On a large screen two columns, and each part whole in one of them.
        boolean two = u.widthDp() / u.fontScale >= 760;
        LinearLayout first = u.col(), second = two ? u.col() : first;
        u.add(page, two ? pair(first, second) : first);
        look(first);
        downloads(second);
        space(first);
        backup(first);
        sites(second);
        shortcuts(second);
        help(first);
        return view = stage;
    }
    private LinearLayout pair(View left, View right) {
        LinearLayout both = u.row();
        both.setGravity(Gravity.TOP);
        u.flex(both, left);
        u.gap(both, 32);
        u.flex(both, right);
        return both;
    }

    private void section(LinearLayout in, int title) {
        if (in.getChildCount() > 0) u.gap(in, 32);
        u.add(in, u.section(title));
        u.gap(in, 12);
    }

    // Look

    private void look(LinearLayout in) {
        section(in, R.string.settings_look);
        LinearLayout row = u.row();
        row.setGravity(Gravity.TOP);
        for (int i = 0; i < 3; i++) {
            if (i > 0) u.gap(row, 4);
            u.flex(row, theme(i));
        }
        u.add(in, row);
        u.gap(in, 12);
        LinearLayout language = Build.VERSION.SDK_INT < 33 ? null : u.setting("language", null,
                a.getText(R.string.settings_language), a.getText(R.string.settings_language_name), leaves(),
                () -> system(new Intent(android.provider.Settings.ACTION_APP_LOCALE_SETTINGS, self())));
        boolean allowed = ValueAnimator.areAnimatorsEnabled();
        Ui.Toggle motion = u.new Toggle(a.prefs().getBoolean("motion", true) && allowed);
        LinearLayout moving = u.setting("motion", null, a.getText(R.string.settings_motion),
                a.getText(allowed ? R.string.settings_motion_more : R.string.settings_motion_off), motion, () -> {
                    if (!allowed) { system(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); return; }
                    boolean on = !motion.on;
                    a.prefs().edit().putBoolean("motion", on).apply();
                    u.motion = true;
                    motion.set(on);
                    // The switch finishes its move, then every control is rebuilt with or without springs.
                    view.postDelayed(() -> { if (view.isAttachedToWindow()) a.rebuild(); }, Motion.QUICK.millis);
                });
        u.add(in, u.group(palette(), language, moving, toggle("haptic", R.string.settings_haptic, 0, "haptic", on -> u.haptic = on)));
    }

    private View theme(int mode) {
        LinearLayout cell = u.col();
        boolean on = u.mode == mode;
        Mini mini = new Mini(mode);
        mini.on = on ? 1 : 0;
        minis.add(mini);
        u.add(cell, mini, Ui.M, u.landscape() ? 140 : u.wide() ? 176 : 158);
        TextView name = u.text(MODES[mode], 14, on, on ? u.ink : u.muted);
        name.setGravity(Gravity.CENTER);
        u.pad(name, 2, 8, 2, 8);
        u.add(cell, name);
        cell.setBackground(u.shape(0, 28));
        cell.setScreenReaderFocusable(true);
        cell.setContentDescription(a.getText(MODES[mode]));
        u.press(cell, () -> pick("mode", mode, on));
        cell.setAccessibilityDelegate(radio(on));
        return cell;
    }

    private View palette() {
        LinearLayout card = u.col();
        card.setBackground(u.shape(u.surface, 28));
        u.pad(card, 16, 16, 16, 8);
        u.add(card, u.row(R.string.settings_color));
        u.gap(card, 8);
        Choices all = new Choices();
        for (int which : PALETTES) {
            if (which == Ui.DYNAMIC && Build.VERSION.SDK_INT < 31) continue;
            boolean on = u.palette == which;
            LinearLayout cell = u.col();
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            Swatch dot = new Swatch(which);
            dot.on = on ? 1 : 0;
            swatches.add(dot);
            u.add(cell, dot, 52, 52);
            TextView name = u.text(Ui.NAMES[which], 12, on, on ? u.ink : u.muted);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine();
            u.pad(name, 4, 0, 4, 8);
            u.add(cell, name, Ui.W, Ui.W);
            cell.setBackground(u.shape(0, 20));
            cell.setScreenReaderFocusable(true);
            cell.setContentDescription(a.getText(Ui.NAMES[which]));
            u.press(cell, () -> pick("palette", which, on));
            cell.setAccessibilityDelegate(radio(on));
            all.addView(cell);
        }
        // The dots have air of their own on both sides.
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.M, Ui.W);
        p.setMarginStart(u.dp(-8));
        p.setMarginEnd(u.dp(-8));
        card.addView(all, p);
        return card;
    }
    /** Equal places in a line. When a name does not fit in its place there are two lines, then more. */
    @SuppressLint("ViewConstructor")
    private final class Choices extends ViewGroup {
        private int columns = 1, wide, tall;
        Choices() { super(u.a); }
        @Override protected void onMeasure(int ws, int hs) {
            int width = MeasureSpec.getSize(ws), n = getChildCount(), need = u.dp(56), any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            for (int i = 0; i < n; i++) {
                getChildAt(i).measure(any, any);
                need = Math.max(need, getChildAt(i).getMeasuredWidth());
            }
            columns = n * need <= width ? n : (n + 1) / 2 * need <= width ? (n + 1) / 2 : Math.max(1, width / need);
            wide = columns < n ? width / columns : Math.min(width / n, Math.max(need, u.dp(84)));
            tall = 0;
            for (int i = 0; i < n; i++) {
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(wide, MeasureSpec.EXACTLY), any);
                tall = Math.max(tall, getChildAt(i).getMeasuredHeight());
            }
            setMeasuredDimension(width, tall * ((n + columns - 1) / columns));
        }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            for (int i = 0; i < getChildCount(); i++) {
                int x = i % columns * wide, y = i / columns * tall, left = rtl ? r - l - x - wide : x;
                getChildAt(i).layout(left, y, left + wide, y + tall);
            }
        }
    }

    private static View.AccessibilityDelegate radio(boolean on) {
        return new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo node) {
                super.onInitializeAccessibilityNodeInfo(host, node);
                node.setClassName(RadioButton.class.getName());
                node.setCheckable(true);
                node.setChecked(on);
            }
        };
    }

    private void pick(String key, int value, boolean already) {
        if (already) return;
        a.prefs().edit().putInt(key, value).apply();
        a.rebuild();
    }

    /** The old choice lets go and the new one takes its shape. */
    private void morph() {
        long elapsed = SystemClock.uptimeMillis() - since;
        if (!u.fx.enabled() || elapsed >= Motion.SOFT.millis) return;
        ValueAnimator run = ValueAnimator.ofFloat(0, 1);
        run.setDuration(Motion.SOFT.millis);
        run.setInterpolator(Motion.SOFT);
        run.addUpdateListener(v -> {
            float f = (float) v.getAnimatedValue();
            for (Mini m : minis) m.on(blend(m.mode, wasMode, u.mode, f));
            for (Swatch s : swatches) s.on(blend(s.index, wasPalette, u.palette, f));
        });
        run.start();
        run.setCurrentPlayTime(elapsed);
    }
    private static float blend(int index, int from, int to, float f) {
        return (index == from ? 1 : 0) * (1 - f) + (index == to ? f : 0);
    }

    /** Home as it would look right now. Following the phone shows both sides of the day. */
    @SuppressLint("ViewConstructor")
    private final class Mini extends View {
        final int mode;
        float on;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Path shape = new Path(), night = new Path();
        private final float[] corners = new float[8];
        private final Matrix fit = new Matrix();
        private final RivaIcon tick = new RivaIcon("tick", u.onAccent, u.dp(16));
        private Shader light, dark;
        /** Until the picture is there. Then the picture comes over it, in this many milliseconds. */
        private final int sky;
        private static final int APPEAR = 120;
        private boolean drawn;
        /** When a picture came that was not there at the first frame, or 0. */
        private long came;

        Mini(int mode) {
            super(u.a);
            this.mode = mode;
            sky = BayLight.now(mode == 2 || mode == 0 && u.dark).sky[1];
        }
        void on(float value) { on = value; invalidate(); }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            light = dark = null;
            if (w == 0 || h == 0) return;
            if (mode != 2) paint(false, w, h);
            if (mode != 1) paint(true, w, h);
        }
        private void paint(boolean night, int w, int h) {
            // Thirds of a row can differ by a pixel: one picture is enough for all of them.
            scene(night, w + (w & 1), h, b -> {
                if (getWidth() != w || getHeight() != h) return;
                Shader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                boolean before = ready();
                if (night) dark = s; else light = s;
                if (!before && ready() && drawn && u.fx.enabled()) came = SystemClock.uptimeMillis();
                invalidate();
            });
        }

        private boolean ready() { return (mode == 2 || light != null) && (mode == 1 || dark != null); }

        @Override protected void onDraw(Canvas c) {
            drawn = true;
            float seen = !ready() ? 0 : came == 0 ? 1 : Math.min(1, (SystemClock.uptimeMillis() - came) / (float) APPEAR);
            // Also at 0: the first frame can fall in the same millisecond.
            if (ready() && seen < 1) postInvalidateOnAnimation();
            float t = Math.max(0, Math.min(1, on)), d = u.density, w = getWidth(), h = getHeight(), in = 4 * d * t;
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            boolean left = mode == (rtl ? 2 : 0), right = mode == (rtl ? 0 : 2);
            // Three tiles of one row until one is chosen: then it stands alone.
            float l = d * (left ? 28 : 4 + 24 * t) - in, r = d * (right ? 28 : 4 + 24 * t) - in;
            corners[0] = corners[1] = corners[6] = corners[7] = l;
            corners[2] = corners[3] = corners[4] = corners[5] = r;
            shape.rewind();
            shape.addRoundRect(in, in, w - in, h - in, corners, Path.Direction.CW);
            fit.setScale((w - 2 * in) / w, (h - 2 * in) / h);
            fit.postTranslate(in, in);
            if (light != null) light.setLocalMatrix(fit);
            if (dark != null) dark.setLocalMatrix(fit);
            p.setStyle(Paint.Style.FILL);
            p.setColor(sky);
            if (seen < 1) c.drawPath(shape, p);
            p.setAlpha(Math.round(255 * seen));
            p.setShader(light != null ? light : dark);
            if (seen > 0) c.drawPath(shape, p);
            if (seen > 0 && mode == 0) {
                night.rewind();
                float mid = w * .5f, sway = w * .09f;
                night.moveTo(mid + sway, 0);
                night.cubicTo(mid - sway * 2.2f, h * .33f, mid + sway * 2.2f, h * .66f, mid - sway, h);
                night.lineTo(rtl ? 0 : w, h);
                night.lineTo(rtl ? 0 : w, 0);
                night.close();
                night.op(shape, Path.Op.INTERSECT);
                p.setShader(dark);
                c.drawPath(night, p);
            }
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            if (t < 1) {
                // One of the two themes has the same color as the page.
                p.setStrokeWidth(d);
                p.setColor(Ui.alpha(u.outline, .5f * (1 - t)));
                c.drawPath(shape, p);
            }
            if (t == 0) return;
            p.setStrokeWidth(2 * d * t);
            p.setColor(u.accent);
            float half = d * t;
            c.drawRoundRect(half, half, w - half, h - half, 28 * d - half, 28 * d - half, p);
            p.setStyle(Paint.Style.FILL);
            float x = rtl ? w - 24 * d : 24 * d, y = 24 * d, size = Math.max(0, on);
            // The accent can be close to the color of the sky: a white rim keeps them apart, as on every picture.
            p.setColor(0xffffffff);
            c.drawCircle(x, y, 14 * d * size, p);
            p.setColor(u.accent);
            c.drawCircle(x, y, 12 * d * size, p);
            c.save();
            c.translate(x, y);
            c.scale(size, size);
            c.translate(-tick.getIntrinsicWidth() / 2f, -tick.getIntrinsicHeight() / 2f);
            tick.reveal(t);
            tick.draw(c);
            c.restore();
        }
    }

    /** At once when it was painted before. Otherwise another thread paints it: two bays would hold up the page that opens. */
    private void scene(boolean night, int w, int h, java.util.function.Consumer<Bitmap> ready) {
        BayLight light = BayLight.now(night);
        Ui.Tones tones = Ui.neutrals(a, u.palette, night);
        String key = light + " " + night + " " + tones.accent + " " + tones.bg + " " + w + " " + h + " " + mirrored();
        Bitmap old = SCENES.get(key);
        if (old != null) { ready.accept(old); return; }
        Bitmap last = LAST[night ? 1 : 0];
        if (last != null && last.getWidth() == w && last.getHeight() == h) ready.accept(last);
        List<java.util.function.Consumer<Bitmap>> all = painting.get(key);
        if (all != null) { all.add(ready); return; }
        painting.put(key, all = new ArrayList<>());
        all.add(ready);
        // Drawn at the size of a phone and reduced, so it is Home and not something that resembles it.
        int tall = u.dp(560), sea = u.dp(356), shore = u.dp(Bay.SHORE);
        float k = h / (float) tall;
        int wide = Math.round(w / k);
        boolean mirrored = mirrored();
        // A view belongs to this thread until it has its size.
        Bay.Shore edge = new Bay.Shore(u, tones.bg);
        edge.layout(0, 0, wide, shore);
        RivaBay.HANDS.execute(() -> {
            Bitmap made = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(made);
            c.scale(k, k);
            c.drawColor(tones.bg);
            miniature(c, light, edge, wide, tall, sea, shore, tones, mirrored);
            a.root.post(() -> {
                SCENES.put(key, made);
                LAST[night ? 1 : 0] = made;
                for (java.util.function.Consumer<Bitmap> one : painting.remove(key)) one.accept(made);
            });
        });
    }
    private boolean mirrored() { return a.root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL; }
    private void miniature(Canvas c, BayLight light, Bay.Shore edge, int wide, int tall, int sea, int shore, Ui.Tones tones, boolean mirrored) {
        float d = u.density;
        c.save();
        c.clipRect(0, 0, wide, sea);
        RivaBay bay = new RivaBay(u, light);
        bay.size(wide, sea, 22);
        bay.draw(c, 1, Bay.STILL);
        bay.release();
        c.restore();
        c.save();
        c.translate(0, sea - shore);
        edge.draw(c);
        c.restore();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (mirrored) c.scale(-1, 1, wide / 2f, 0);
        // The field with its sign, then the dock: three tabs with their names, and the button with its own.
        float mid = wide / 2f, half = Math.min(mid - 20 * d, 230 * d), top = sea + 16 * d;
        block(c, p, tones.surface, mid - half, top, 2 * half, 64 * d, 32 * d);
        block(c, p, tones.muted, mid - half + 22 * d, top + 22 * d, 20 * d, 20 * d, 8 * d);
        block(c, p, Ui.alpha(tones.muted, .45f), mid - half + 56 * d, top + 27 * d, 96 * d, 10 * d, 5 * d);
        block(c, p, tones.accent, mid + half - 42 * d, top + 21 * d, 20 * d, 22 * d, 6 * d);
        float cell = Math.min(88 * d, (wide - 104 * d) / 3), from = mid - (3 * cell + 80 * d) / 2, bar = tall - 92 * d;
        block(c, p, tones.surface, from, bar, 3 * cell + 8 * d, 64 * d, 28 * d);
        block(c, p, tones.tint, from + 4 * d, bar + 4 * d, cell, 56 * d, 24 * d);
        for (int i = 0; i < 3; i++) {
            int tone = i == 0 ? tones.onTint : tones.muted;
            tab(c, p, tone, i == 0 ? tone : Ui.alpha(tone, .6f), from + 4 * d + cell * (i + .5f), bar, d);
        }
        from += 3 * cell + 16 * d;
        block(c, p, tones.accent, from, bar, 64 * d, 64 * d, Quay.SQUARE * d);
        tab(c, p, tones.onAccent, tones.onAccent, from + 32 * d, bar, d);
    }
    /** A sign and the name below it. */
    private static void tab(Canvas c, Paint p, int sign, int name, float x, float bar, float d) {
        block(c, p, sign, x - 11 * d, bar + 11 * d, 22 * d, 22 * d, 7 * d);
        block(c, p, name, x - 20 * d, bar + 42 * d, 40 * d, 8 * d, 4 * d);
    }
    private static void block(Canvas c, Paint p, int color, float x, float y, float w, float h, float round) {
        p.setColor(color);
        c.drawRoundRect(x, y, x + w, y + h, round, round, p);
    }

    @RequiresApi(31) private static final int[] PHONE = {android.R.color.system_accent1_600, android.R.color.system_accent2_400, android.R.color.system_accent3_400,
            android.R.color.system_accent1_200, android.R.color.system_accent2_400, android.R.color.system_accent3_300};
    /** A drop of the real accent. Chosen, it turns into one of the shapes of the beach. */
    @SuppressLint("ViewConstructor")
    private final class Swatch extends View {
        final int index;
        float on;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RivaIcon tick = new RivaIcon("tick", u.onAccent, u.dp(20));

        Swatch(int index) {
            super(u.a);
            this.index = index;
        }
        void on(float value) { on = value; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float t = Math.max(0, Math.min(1, on)), d = u.density, x = getWidth() / 2f, y = getHeight() / 2f, r = (18 + 6 * on) * d;
            if (index == Ui.DYNAMIC && Build.VERSION.SDK_INT >= 31) {
                // Three colors, because these are the phone's and not one of ours.
                for (int i = 0; i < 3; i++) {
                    p.setColor(a.getColor(PHONE[i + (u.dark ? 3 : 0)]));
                    c.drawArc(x - r, y - r, x + r, y + r, -90 + 120 * i, 120.5f, true, p);
                }
                if (t > 0) {
                    p.setColor(u.surface);
                    c.drawCircle(x, y, 15 * d * t, p);
                    p.setColor(u.accent);
                    c.drawCircle(x, y, 13 * d * t, p);
                }
            } else {
                p.setColor(u.color(index));
                Forms.trace(path, Forms.Kind.BUOY, MARKS[index], t, x, y, r, 50 * (1 - t));
                c.drawPath(path, p);
            }
            if (t > 0) {
                tick.reveal(t);
                glyph(c, tick, x, y, t);
            }
        }
        private void glyph(Canvas c, RivaIcon icon, float x, float y, float amount) {
            c.save();
            c.translate(x - icon.getIntrinsicWidth() / 2f, y - icon.getIntrinsicHeight() / 2f);
            icon.setAlpha(Math.round(255 * amount));
            icon.draw(c);
            c.restore();
        }
    }

    // Downloads

    /** Place of the notification row, the one that can change while the page is open. */
    private static final int NOTICE = 2;

    private interface Change { void to(boolean on); }
    /** At the end of a row: an arrow that leaves Riva, or nothing for what happens at once. A page inside Riva has the arrow of setting(). */
    private View leaves() { return u.icon("open", u.muted, 18); }
    private View atOnce() { return new Space(a); }
    /** more is what changes when it is off, or 0 when the name says it all. */
    private LinearLayout toggle(String icon, int label, int more, String key, Change change) {
        return toggle(icon, label, more, key, true, change);
    }
    private LinearLayout toggle(String icon, int label, int more, String key, boolean usual, Change change) {
        Ui.Toggle t = u.new Toggle(a.prefs().getBoolean(key, usual));
        return u.setting(icon, null, a.getText(label), more == 0 ? null : a.getText(more), t, () -> {
            t.set(!t.on);
            a.prefs().edit().putBoolean(key, t.on).apply();
            if (change != null) change.to(t.on);
        });
    }

    private void downloads(LinearLayout in) {
        section(in, R.string.settings_downloads);
        notices = allowed();
        downloads = u.group(toggle("bolt", R.string.settings_quick, R.string.settings_quick_more, "autoIG", null),
                toggle("select", R.string.settings_album, R.string.settings_album_more, "chooseAlbum", null),
                notice(notices, notices),
                // Before Android 12 the text would have to be read to know what it is.
                Build.VERSION.SDK_INT < 31 ? null : toggle("paste", R.string.settings_clip, R.string.settings_clip_more, "clipboardOnOpen", null));
        u.add(in, downloads);
        u.gap(in, 16);
        // How they start above, what is saved and where below.
        files = u.group(quality(),
                toggle("wifi", R.string.exp_wifi, R.string.exp_wifi_more, "wifiOnly", false, null),
                toggle("folder", R.string.exp_folders, R.string.exp_folders_more, Folders.PREFERENCE, false, null));
        u.add(in, files);
    }

    /** Shorter side in pixels, 0 for the best there is. */
    private static final int[] SIZES = {0, 1080, 720},
            SIZE = {R.string.exp_quality_best, R.string.exp_quality_full, R.string.exp_quality_hd},
            SIZE_MORE = {R.string.exp_quality_best_more, R.string.exp_quality_full_more, R.string.exp_quality_hd_more};
    private int size() {
        int now = a.prefs().getInt("videoSize", 0);
        return now == 1080 ? 1 : now == 720 ? 2 : 0;
    }
    private LinearLayout quality() {
        int now = size();
        return u.setting("video", null, a.getText(R.string.exp_quality),
                a.getText(SIZE_MORE[now]), null, this::sizes);
    }
    private void sizes() {
        LinearLayout box = u.col(), rows = u.col();
        u.add(box, u.section(R.string.exp_quality));
        u.gap(box, 8);
        u.add(box, u.body(R.string.exp_quality_why));
        u.gap(box, 16);
        Sheet[] sheet = new Sheet[1];
        int now = size();
        for (int i = 0; i < SIZES.length; i++) {
            int which = i;
            View mark = u.icon("tick", u.onTint, 20);
            mark.setVisibility(i == now ? View.VISIBLE : View.INVISIBLE);
            LinearLayout row = u.setting(null, null, a.getText(SIZE[i]), a.getText(SIZE_MORE[i]), mark, () -> {
                a.prefs().edit().putInt("videoSize", SIZES[which]).apply();
                files.removeViewAt(0);
                files.addView(quality(), 0, new LinearLayout.LayoutParams(Ui.M, Ui.W));
                u.regroup(files);
                sheet[0].close();
            });
            u.chosen(row, i == now);
            row.setAccessibilityDelegate(radio(i == now));
            rows.addView(row, Ui.M, Ui.W);
        }
        u.regroup(rows);
        u.add(box, rows);
        sheet[0] = a.sheet(a.getText(R.string.exp_quality), box, null, null);
    }

    private boolean allowed() { return a.getSystemService(NotificationManager.class).areNotificationsEnabled(); }
    private LinearLayout notice(boolean on, boolean shown) {
        asks = mayAsk();
        return u.setting("bell", null, a.getText(R.string.settings_notice),
                on || asks ? null : a.getText(R.string.settings_notice_blocked), u.new Toggle(shown), this::askNotice);
    }
    /** After a second refusal Android answers for the person, and only its own page can change it. */
    private boolean mayAsk() {
        return Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(NOTICES) != PackageManager.PERMISSION_GRANTED &&
                (!a.prefs().getBoolean("notice_requested", false) || a.shouldShowRequestPermissionRationale(NOTICES));
    }
    private void askNotice() {
        if (!allowed() && mayAsk()) {
            a.prefs().edit().putBoolean("notice_requested", true).putBoolean("asked_notice", true).apply();
            a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 8);
        } else system(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, a.getPackageName()));
    }
    private void notices() {
        boolean now = allowed();
        if (now == notices && mayAsk() == asks) return;
        LinearLayout row = notice(now, notices);
        downloads.removeViewAt(NOTICE);
        downloads.addView(row, NOTICE, new LinearLayout.LayoutParams(Ui.M, Ui.W));
        u.regroup(downloads);
        if (now != notices) ((Ui.Toggle) row.getChildAt(row.getChildCount() - 1)).set(now);
        notices = now;
    }

    // Archive

    private void space(LinearLayout in) {
        section(in, R.string.tab_archive);
        space = u.col();
        u.add(in, space);
        library();
    }

    @Override void library() {
        if (space == null || a.items == null) return;
        long photos = 0, videos = 0;
        int photo = 0, video = 0;
        Map<String, long[]> sites = new HashMap<>();
        for (Library.Item i : a.items) {
            long[] sum = sites.computeIfAbsent(i.origin, k -> new long[2]);
            sum[0] += i.bytes;
            sum[1]++;
            if (i.video) { video++; videos += i.bytes; }
            else { photo++; photos += i.bytes; }
        }
        copies();
        StringBuilder sum = new StringBuilder().append(photos).append(' ').append(photo).append(' ').append(videos).append(' ').append(video);
        for (Map.Entry<String, long[]> s : sites.entrySet()) sum.append(' ').append(s.getKey()).append(s.getValue()[0]);
        String key = sum.toString();
        if (key.equals(spaceKey)) return;
        spaceKey = key;
        space.removeAllViews();
        LinearLayout card = u.col();
        card.setBackground(u.shape(u.surface, 28));
        u.pad(card, 16, 16, 16, 16);
        int files = photo + video;
        if (files == 0) {
            u.add(card, u.body(R.string.settings_space_none));
            u.add(space, card);
            return;
        }
        u.add(card, u.text(Say.size(a, photos + videos), 34, true, u.ink));
        u.gap(card, 4);
        long free = new StatFs(Environment.getDataDirectory().getPath()).getAvailableBytes();
        u.add(card, u.body(a.getResources().getQuantityString(R.plurals.settings_space_more, files, files, Say.size(a, free))));
        u.gap(card, 16);
        long all = photos + videos;
        LinearLayout bar = u.row();
        if (videos > 0) part(bar, false, videos, photos == 0, true);
        if (photos > 0) part(bar, true, photos, true, videos == 0);
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        u.add(card, bar, Ui.M, 20);
        u.gap(card, 12);
        Flow keys = new Flow(u, 8);
        if (video > 0) keys.addView(key(false, a.getResources().getQuantityString(R.plurals.settings_videos, video, video), videos));
        if (photo > 0) keys.addView(key(true, a.getResources().getQuantityString(R.plurals.settings_photos, photo, photo), photos));
        u.add(card, keys);
        List<String> names = new ArrayList<>(sites.keySet());
        names.sort((x, y) -> Long.compare(sites.get(y)[0], sites.get(x)[0]));
        LinearLayout by = null;
        if (names.size() > 1) by = u.setting("portion", null, a.getText(R.string.exp_sites),
                a.getString(R.string.exp_pair, weight(names.get(0), sites), weight(names.get(1), sites)), null, () -> sites(names, sites, all));
        u.add(space, u.group(card, by, u.setting("sort", null, a.getText(R.string.exp_largest), null, null, () -> heaviest(""))));
    }
    private String site(String origin) { return "Import".equals(origin) ? a.getString(R.string.exp_phone) : origin; }
    private String weight(String origin, Map<String, long[]> sites) { return site(origin) + " " + Say.size(a, sites.get(origin)[0]); }
    private void heaviest(String site) {
        a.go(1);
        a.archive().heaviest(site);
    }
    /** Every site with its share of the room, the heaviest first. */
    private void sites(List<String> names, Map<String, long[]> sites, long all) {
        LinearLayout box = u.col(), rows = u.col();
        u.add(box, u.section(R.string.exp_sites));
        u.gap(box, 8);
        u.add(box, u.body(R.string.exp_sites_more));
        u.gap(box, 16);
        Sheet[] sheet = new Sheet[1];
        for (String name : names) {
            long[] sum = sites.get(name);
            LinearLayout row = u.row(), words = u.col(), top = u.row();
            row.setBackground(u.shape(u.surface, 28));
            u.pad(row, 16, 12, 16, 16);
            if (!u.tight()) {
                u.add(row, "Import".equals(name) ? u.badge("phone", Forms.Kind.PEBBLE, u.tint, u.onTint, 44) : u.site(name, 44), 44, 44);
                u.gap(row, 12);
            }
            u.flex(row, words);
            u.flex(top, u.row(site(name)));
            u.gap(top, 12);
            u.add(top, u.text(Say.size(a, sum[0]), 14, true, u.ink), Ui.W, Ui.W);
            u.add(words, top);
            u.gap(words, 4);
            String count = a.getResources().getQuantityString(R.plurals.exp_files, (int) sum[1], (int) sum[1]);
            u.add(words, u.body(count));
            u.gap(words, 8);
            LinearLayout bar = u.row();
            bar.setBackground(u.shape(u.high, 4));
            float share = Math.max(.02f, all == 0 ? 0 : sum[0] / (float) all);
            View part = new View(a);
            part.setBackground(u.shape(u.accent, 4));
            bar.addView(part, new LinearLayout.LayoutParams(0, Ui.M, share));
            if (share < 1) bar.addView(new View(a), new LinearLayout.LayoutParams(0, Ui.M, 1 - share));
            u.add(words, bar, Ui.M, 8);
            row.setScreenReaderFocusable(true);
            row.setContentDescription(a.getString(R.string.exp_pair, weight(name, sites), count));
            row.setAccessibilityDelegate(Ui.BUTTON);
            u.press(row, () -> {
                sheet[0].close();
                heaviest(name);
            });
            rows.addView(row, Ui.M, Ui.W);
        }
        u.regroup(rows);
        u.add(box, rows);
        sheet[0] = a.sheet(a.getText(R.string.exp_sites), box, null, null);
    }
    /** One of the two parts of the bar. Photos have stripes too, for whoever does not tell the two colors apart. */
    private void part(LinearLayout bar, boolean photos, long bytes, boolean last, boolean first) {
        View v = new View(a);
        boolean rtl = a.root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        float round = u.dp(10), tight = u.dp(4);
        v.setBackground(weave(photos, (rtl ? last : first) ? round : tight, (rtl ? first : last) ? round : tight));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(u.dp(20), Ui.M, Math.max(1, bytes / 1024f));
        if (!first) p.setMarginStart(u.dp(4));
        bar.addView(v, p);
    }
    private Weave weave(boolean photos, float left, float right) {
        return new Weave(photos ? Ui.mix(u.surface, u.accent, u.dark ? .26f : .2f) : u.accent, photos ? Ui.mix(u.surface, u.accent, .72f) : 0, left, right, u.density);
    }
    /** A block of color, plain or with stripes that stop exactly at its edge. */
    private static final class Weave extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path block = new Path(), stripes = new Path();
        private final int fill, thread;
        private final float left, right, d;
        Weave(int fill, int thread, float left, float right, float density) {
            this.fill = fill;
            this.thread = thread;
            this.left = left;
            this.right = right;
            d = density;
        }
        @Override protected void onBoundsChange(Rect b) {
            block.rewind();
            block.addRoundRect(b.left, b.top, b.right, b.bottom, new float[]{left, left, right, right, right, right, left, left}, Path.Direction.CW);
            stripes.rewind();
            if (thread == 0) return;
            float high = b.height(), thick = 2.4f * d;
            for (float x = b.left - high; x < b.right; x += 6.4f * d) {
                stripes.moveTo(x, b.bottom);
                stripes.lineTo(x + high, b.top);
                stripes.lineTo(x + high + thick, b.top);
                stripes.lineTo(x + thick, b.bottom);
                stripes.close();
            }
            stripes.op(block, Path.Op.INTERSECT);
        }
        @Override public void draw(Canvas c) {
            p.setColor(fill);
            c.drawPath(block, p);
            if (thread == 0) return;
            p.setColor(thread);
            c.drawPath(stripes, p);
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
    private View key(boolean photos, String name, long bytes) {
        LinearLayout row = u.row();
        View mark = new View(a);
        mark.setBackground(weave(photos, u.dp(5), u.dp(5)));
        u.add(row, mark, 16, 16);
        u.gap(row, 8);
        u.add(row, u.text(name, 14, true, u.ink), Ui.W, Ui.W);
        u.gap(row, 6);
        u.add(row, u.text(Say.size(a, bytes), 14, false, u.muted), Ui.W, Ui.W);
        u.pad(row, 0, 0, 12, 0);
        return row;
    }

    // What the archive knows, in a file

    private void backup(LinearLayout in) {
        u.gap(in, 16);
        copies = u.group(u.setting("keep", null, a.getText(R.string.exp_export), a.getText(R.string.exp_export_more), atOnce(), () -> Copies.save(a)),
                u.setting("restore", null, a.getText(R.string.exp_import), a.getText(R.string.exp_import_more), atOnce(), () -> Copies.open(a)));
        u.add(in, copies);
        copies();
    }
    /** What a restored copy still knows and this phone does not have. Most people never see this row. */
    void copies() {
        if (copies == null) return;
        int posts = Copies.posts().size();
        while (copies.getChildCount() > 2) copies.removeViewAt(2);
        if (posts > 0) copies.addView(u.setting("phone", null, a.getText(R.string.exp_away),
                a.getResources().getQuantityString(R.plurals.exp_away_more, posts, posts), null, () -> Copies.missing(a)), new LinearLayout.LayoutParams(Ui.M, Ui.W));
        u.regroup(copies);
    }

    // Sites and sign-in

    private void sites(LinearLayout in) {
        section(in, R.string.settings_sites);
        u.add(in, u.group(stories(), reader(), u.setting("trash", null, a.getText(R.string.settings_web), a.getText(R.string.settings_web_more), null, this::clearWeb)));
    }
    /** Where the words of a row begin, for what stands below them. */
    private int inner() { return u.tight() ? 0 : 52; }

    private View reader() {
        String version;
        // Instagram and TikTok have their own readers: Riva still works without this part.
        try { version = Core.version(a); } catch (RuntimeException absent) { return null; }
        LinearLayout card = u.col();
        card.setBackground(u.shape(u.surface, 28));
        u.pad(card, 16, 12, 16, 16);
        LinearLayout top = u.row();
        if (!u.tight()) {
            u.add(top, u.icon("refresh", u.ink, 24), 40, 40);
            u.gap(top, 12);
        }
        LinearLayout words = u.col();
        u.add(words, u.row(R.string.settings_reader));
        u.gap(words, 4);
        TextView state = u.body(a.getString(Core.updated(a) ? R.string.settings_reader_new : R.string.settings_reader_own, version));
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        u.add(words, state);
        u.flex(top, words);
        Loader wait = new Loader(u, 30);
        wait.setVisibility(View.GONE);
        u.gap(top, 8);
        u.add(top, wait, 30, 30);
        u.add(card, top);
        u.gap(card, 8);
        TextView why = u.body(R.string.settings_reader_why);
        u.pad(why, inner(), 0, 0, 0);
        u.add(card, why);
        u.gap(card, 12);
        Flow actions = new Flow(u, 6);
        TextView update = u.button(R.string.settings_reader_update, false, () -> {});
        update.setMinHeight(u.dp(48));
        u.pad(update, 20, 8, 20, 8);
        TextView reset = u.plain(R.string.settings_reader_reset, () -> {});
        reset.setVisibility(Core.updated(a) ? View.VISIBLE : View.GONE);
        u.press(update, () -> {
            update.setEnabled(false);
            reset.setVisibility(View.GONE);
            wait.setVisibility(View.VISIBLE);
            state.setText(R.string.settings_reader_wait);
            state.setTextColor(u.muted);
            Core.update(a, (result, found) -> {
                update.setEnabled(true);
                wait.setVisibility(View.GONE);
                reset.setVisibility(Core.updated(a) ? View.VISIBLE : View.GONE);
                boolean good = result == Core.Result.CURRENT || result == Core.Result.READY;
                state.setText(result == Core.Result.CURRENT ? a.getString(R.string.settings_reader_current)
                        : result == Core.Result.READY ? a.getString(R.string.settings_reader_ready, found)
                        : a.getString(result == Core.Result.OFFLINE ? R.string.settings_reader_offline : R.string.settings_reader_refused));
                state.setTextColor(good ? u.accent : u.error);
                u.fx.count(state);
                if (good) u.buzzDone(state);
            });
        });
        u.press(reset, () -> {
            Core.reset(a);
            reset.setVisibility(View.GONE);
            state.setText(R.string.settings_reader_back);
            state.setTextColor(u.accent);
            u.fx.count(state);
        });
        actions.addView(update);
        actions.addView(reset);
        u.add(card, actions);
        ((LinearLayout.LayoutParams) actions.getLayoutParams()).setMarginStart(u.dp(inner()));
        return card;
    }

    // Shortcuts

    private void shortcuts(LinearLayout in) {
        section(in, R.string.settings_mine);
        SharedPreferences p = a.prefs();
        String name = p.getString("name", ""), ig = p.getString("ig", ""), tt = p.getString("tt", "");
        CharSequence more = ig.isEmpty() && tt.isEmpty() ? a.getText(R.string.settings_mine_more)
                : ig.isEmpty() ? a.getString(R.string.settings_mine_one, tt, "TikTok")
                : tt.isEmpty() ? a.getString(R.string.settings_mine_one, ig, "Instagram")
                : a.getString(R.string.settings_mine_both, ig, "Instagram", tt, "TikTok");
        u.add(in, u.group(u.setting("person", null, name.isEmpty() ? a.getText(R.string.settings_mine_row) : name, more, null, this::edit),
                Build.VERSION.SDK_INT < 33 ? null : u.setting("tile", null, a.getText(R.string.exp_tile_row), a.getText(R.string.exp_tile_more), atOnce(), this::tile)));
    }
    /** Android asks the person, and says what was answered. */
    @RequiresApi(33) private void tile() {
        a.getSystemService(StatusBarManager.class).requestAddTileService(new ComponentName(a, PasteTile.class), a.getText(R.string.exp_tile),
                Icon.createWithResource(a, R.drawable.exp_tile), a.getMainExecutor(), answer -> {
                    if (a.isDestroyed()) return;
                    if (answer == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) a.snack(R.string.exp_tile_there);
                    else if (answer == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) a.snack(R.string.exp_tile_added);
                });
    }
    private Ui.Toggle lent;
    /** The answer can come from the note of the browser or of the share panel while this page already exists. Held weakly there. */
    private final SharedPreferences.OnSharedPreferenceChangeListener answered = (p, key) -> {
        if (InstagramAccess.PREFERENCE.equals(key) && lent != null && lent.on != p.getBoolean(key, false)) lent.set(!lent.on);
    };
    /** The sign-in made in the browser, lent to the stories that are shared. Off until someone says yes to the note, and every
     * time it is turned on the note comes first: the switch moves with the answer. Off asks nothing. */
    private View stories() {
        InstagramAccess access = InstagramAccess.of(a);
        Ui.Toggle t = lent = u.new Toggle(access.allowed());
        a.prefs().registerOnSharedPreferenceChangeListener(answered);
        LinearLayout card = u.col(), row = u.setting("clock", null, a.getText(R.string.story_setting), a.getText(R.string.story_setting_detail), t, () -> {
            if (t.on) access.allow(false);
            else Consent.show(a, () -> {}, () -> {});
        });
        card.setBackground(u.shape(u.surface, 28));
        // The row is a switch and the words below it are not: two places to touch on one card.
        GradientDrawable top = u.shape(0, 28, 4);
        row.setBackground(top);
        u.fx.feedback(row, top, t);
        u.pad(row, 16, 12, 16, 4);
        u.add(card, row);
        TextView how = u.plain(R.string.how_it_works, this::explain);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.W, Ui.W);
        // The words, not the place to touch, line up with those above.
        p.setMarginStart(u.dp(16 + inner() - 14));
        p.bottomMargin = u.dp(4);
        card.addView(how, p);
        return card;
    }
    /** Everything Riva does with the sign-in, in full. */
    private void explain() {
        LinearLayout box = u.col();
        u.add(box, u.section(R.string.story_setting));
        for (String one : a.getString(R.string.story_setting_full).split("\n\n")) {
            u.gap(box, box.getChildCount() == 1 ? 8 : 12);
            u.add(box, u.text(one, 14, false, u.ink));
        }
        Sheet[] sheet = new Sheet[1];
        sheet[0] = a.sheet(a.getText(R.string.story_setting), box, u.button(R.string.exp_done, false, () -> sheet[0].close()), null);
    }

    private void edit() {
        SharedPreferences p = a.prefs();
        edit(p.getString("name", ""), p.getString("ig", ""), p.getString("tt", ""));
    }
    void edit(String n, String i, String t) {
        SharedPreferences p = a.prefs();
        LinearLayout box = u.col();
        u.add(box, u.section(R.string.settings_mine_row));
        u.gap(box, 8);
        u.add(box, u.body(R.string.settings_mine_why));
        Field name = new Field(R.string.settings_field_name, n, false);
        Field ig = new Field("Instagram", i, true), tt = new Field("TikTok", t, true);
        for (Field f : new Field[]{name, ig, tt}) {
            u.gap(box, 16);
            u.add(box, f.box);
        }
        Sheet[] sheet = new Sheet[1];
        boolean[] saved = new boolean[1];
        Runnable save = () -> {
            boolean good = true;
            for (Field f : new Field[]{tt, ig}) good &= f.valid();
            if (!good) {
                u.buzz(box, Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.LONG_PRESS);
                return;
            }
            p.edit().putString("name", name.value()).putString("ig", ig.value()).putString("tt", tt.value()).apply();
            a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(box.getWindowToken(), 0);
            saved[0] = true;
            sheet[0].close();
            a.rebuild();
        };
        tt.edit.setImeOptions(EditorInfo.IME_ACTION_DONE | Field.QUIET);
        tt.edit.setOnEditorActionListener((v, id, e) -> { save.run(); return true; });
        sheet[0] = a.sheet(a.getText(R.string.settings_mine_row), box, u.button(R.string.save, true, save), () -> {
            String x = name.edit.getText().toString(), y = ig.edit.getText().toString(), z = tt.edit.getText().toString();
            // Closed because the phone was turned or the theme changed, not by the person.
            a.root.post(() -> { if (!saved[0] && a.ui != u && !a.isDestroyed()) a.mine(x, y, z); });
        });
    }

    /** One line of text with its label above and, when needed, what is wrong below. */
    private final class Field {
        static final int QUIET = EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
        final LinearLayout box = u.col();
        final EditText edit = new EditText(a);
        private final LinearLayout shell = u.row();
        private final TextView problem = u.text("", 14, false, u.error);
        private final boolean handle;

        Field(int label, String value, boolean handle) { this(a.getString(label), value, handle); }
        Field(String label, String value, boolean handle) {
            this.handle = handle;
            TextView name = u.text(label, 14, true, u.ink);
            u.add(box, name);
            u.gap(box, 8);
            u.pad(shell, 16, 0, 16, 0);
            if (handle) {
                TextView at = u.text("@", 16, false, u.muted);
                at.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                u.add(shell, at, Ui.W, Ui.W);
                u.gap(shell, 4);
            }
            u.caret(edit);
            edit.setId(View.generateViewId());
            name.setLabelFor(edit.getId());
            edit.setBackground(null);
            edit.setPadding(0, 0, 0, 0);
            edit.setTypeface(u.regular);
            edit.setTextSize(16);
            edit.setTextColor(u.ink);
            edit.setHintTextColor(u.muted);
            edit.setHint(handle ? R.string.settings_field_handle : R.string.settings_field_optional);
            edit.setSingleLine();
            edit.setMinHeight(u.dp(56));
            edit.setText(value);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | (handle ? InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    : InputType.TYPE_TEXT_VARIATION_PERSON_NAME | InputType.TYPE_TEXT_FLAG_CAP_WORDS));
            edit.setImeOptions(EditorInfo.IME_ACTION_NEXT | QUIET);
            edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            edit.setOnFocusChangeListener((v, focused) -> outline());
            edit.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int b, int c, int d) {}
                @Override public void onTextChanged(CharSequence s, int b, int c, int d) {}
                @Override public void afterTextChanged(Editable s) {
                    if (problem.getVisibility() != View.VISIBLE) return;
                    problem.setVisibility(View.GONE);
                    outline();
                }
            });
            u.flex(shell, edit);
            u.add(box, shell);
            u.pad(problem, 16, 8, 0, 0);
            problem.setVisibility(View.GONE);
            problem.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            u.add(box, problem);
            outline();
        }
        private void outline() {
            boolean bad = problem.getVisibility() == View.VISIBLE, on = edit.isFocused();
            GradientDrawable d = u.shape(u.surface, 20);
            d.setStroke(u.dp(bad || on ? 2 : 1), bad ? u.error : on ? u.accent : u.outline);
            shell.setBackground(d);
        }
        /** A handle can be typed, or pasted as the address of the profile. */
        String value() {
            String s = edit.getText().toString().trim();
            if (!handle) return s.substring(0, Math.min(40, s.length()));
            if (Links.origin(s) != null) {
                List<String> path = Uri.parse(s).getPathSegments();
                s = path.isEmpty() ? "" : path.get(0);
            }
            return s.startsWith("@") ? s.substring(1) : s;
        }
        boolean valid() {
            String s = value();
            if (s.isEmpty() || Links.validUser(s)) return true;
            problem.setText(R.string.settings_field_wrong);
            problem.setVisibility(View.VISIBLE);
            edit.requestFocus();
            outline();
            return false;
        }
    }

    private void clearWeb() {
        LinearLayout box = u.col(), choices = u.col();
        u.add(box, u.section(R.string.settings_web_ask));
        u.gap(box, 8);
        u.add(box, u.body(R.string.settings_web_ask_more));
        Sheet[] sheet = new Sheet[1];
        u.add(choices, u.button(R.string.settings_web_yes, true, () -> {
            sheet[0].close();
            Browser.clear(a, () -> a.snack(R.string.settings_web_done));
        }));
        u.gap(choices, 8);
        u.add(choices, u.button(R.string.cancel, false, () -> sheet[0].close()));
        sheet[0] = a.sheet(a.getText(R.string.settings_web_ask), box, choices, null);
    }

    // Help

    private void help(LinearLayout in) {
        section(in, R.string.settings_help);
        String source = a.getString(R.string.source_url);
        LinearLayout code = null;
        if (!"https://github.com/".equals(source))
            code = u.setting("code", null, a.getText(R.string.settings_source), null, leaves(), () -> system(new Intent(Intent.ACTION_VIEW, Uri.parse(source))));
        u.add(in, u.group(u.setting("help", null, a.getText(R.string.settings_guide), a.getText(R.string.settings_guide_more), null, () -> Guide.open(a)),
                u.setting("shield", null, a.getText(R.string.settings_privacy), a.getText(R.string.settings_privacy_more), null, () -> Guide.privacy(a)),
                u.setting("list", null, a.getText(R.string.settings_licenses), null, null, () -> Licenses.open(a)), code, version()));
        u.gap(in, 16);
        TextView end = u.body(R.string.exp_independent);
        end.setTextIsSelectable(false);
        u.add(in, end);
    }
    /** The installed version. A tap asks GitHub for the latest one, and nothing else ever does. */
    private LinearLayout version() {
        FrameLayout trail = new FrameLayout(a);
        View arrow = u.icon("refresh", u.muted, 18);
        Loader wait = new Loader(u, 26);
        wait.setVisibility(View.GONE);
        trail.addView(arrow, u.frame(18, 18, Gravity.CENTER));
        trail.addView(wait, u.frame(26, 26, Gravity.CENTER));
        String[] page = new String[1];
        boolean[] busy = new boolean[1];
        TextView[] state = new TextView[1];
        LinearLayout row = u.setting("boat", null, a.getString(R.string.exp_version, Updates.installed(a)),
                a.getText(R.string.exp_version_more), trail, () -> {
                    if (page[0] != null) { system(new Intent(Intent.ACTION_VIEW, Uri.parse(page[0]))); return; }
                    if (busy[0]) return;
                    busy[0] = true;
                    arrow.setVisibility(View.GONE);
                    wait.setVisibility(View.VISIBLE);
                    state[0].setText(R.string.exp_version_wait);
                    state[0].setTextColor(u.muted);
                    Updates.ask(a, a.getString(R.string.source_url), (result, latest, found) -> {
                        busy[0] = false;
                        wait.setVisibility(View.GONE);
                        arrow.setVisibility(View.VISIBLE);
                        boolean fresh = result == Updates.Result.NEWER, good = fresh || result == Updates.Result.SAME;
                        if (fresh) {
                            page[0] = found;
                            ((ImageView) arrow).setImageDrawable(u.pict("open", u.accent, 18));
                        }
                        state[0].setText(fresh ? a.getString(R.string.exp_version_new, latest) : a.getText(
                                result == Updates.Result.SAME ? R.string.exp_version_same : result == Updates.Result.NONE ? R.string.exp_version_none :
                                result == Updates.Result.OFFLINE ? R.string.exp_version_offline : R.string.exp_version_busy));
                        state[0].setTextColor(good ? u.accent : u.muted);
                        u.fx.count(state[0]);
                    });
                });
        for (int i = 0; i < row.getChildCount(); i++) if (row.getChildAt(i) instanceof LinearLayout)
            state[0] = (TextView) ((LinearLayout) row.getChildAt(i)).getChildAt(2);
        state[0].setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        return row;
    }

    // Shell

    private Uri self() { return Uri.fromParts("package", a.getPackageName(), null); }
    private void system(Intent i) {
        try { a.startActivity(i); }
        catch (ActivityNotFoundException | SecurityException none) { a.snack(R.string.settings_no_page); }
    }

    @Override void insets(Rect r) {
        int side = u.dp(u.margin()), room = u.dp(u.widthDp()) - r.left - r.right - side * 2;
        // Long lines are tiring, so a large screen keeps its spare width outside.
        int spare = Math.max(0, (room - u.dp(1040)) / 2);
        page.setPadding(r.left + side + spare, r.top + u.dp(u.landscape() ? 16 : 18), r.right + side + spare, r.bottom + u.dp(24));
        veil.getLayoutParams().height = r.top + u.dp(8);
        veil.requestLayout();
    }
    @Override void top() { scroll.smoothScrollTo(0, 0); }
    @Override void save(Bundle to) {
        boolean moving = SystemClock.uptimeMillis() - since < Motion.SOFT.millis;
        int y = scroll.getScrollY();
        to.putInt("settings_y", y == reached ? wanted : y);
        to.putInt("settings_mode", moving ? wasMode : u.mode);
        to.putInt("settings_palette", moving ? wasPalette : u.palette);
        to.putLong("settings_since", moving ? since : 0);
    }
    @Override void restore(Bundle from) {
        int y = wanted = from.getInt("settings_y");
        // Before the first frame, so the page does not jump under the one that fades away.
        if (y > 0) scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                v.removeOnLayoutChangeListener(this);
                v.scrollTo(0, y);
                reached = v.getScrollY();
            }
        });
        wasMode = from.getInt("settings_mode", u.mode);
        wasPalette = from.getInt("settings_palette", u.palette);
        if (wasMode == u.mode && wasPalette == u.palette) return;
        since = from.getLong("settings_since");
        if (since == 0) since = SystemClock.uptimeMillis();
        morph();
    }
}
