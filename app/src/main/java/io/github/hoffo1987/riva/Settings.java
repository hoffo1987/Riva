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
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Shader;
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
import android.text.format.Formatter;
import android.util.LruCache;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.RequiresApi;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Preferences. The look comes first, because it is the part people play with. */
final class Settings extends Screen {
    private static final int[] MODES = {R.string.settings_mode_system, R.string.settings_mode_light, R.string.settings_mode_dark};
    /** What the dot of each palette becomes when it is chosen. */
    private static final Forms.Kind[] MARKS = {Forms.Kind.SHELL, Forms.Kind.PEBBLE, Forms.Kind.STARFISH, Forms.Kind.HELM, Forms.Kind.SUN};
    private static final String NOTICES = "android.permission.POST_NOTIFICATIONS";
    /** Home in small, by mood, palette and size. A change of theme shows them again at once. */
    private static final LruCache<String, Bitmap> SCENES = new LruCache<>(4);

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
        // Rows pass under the clock without touching it.
        veil = new View(a);
        veil.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{u.bg, u.bg, Ui.alpha(u.bg, .9f), Ui.alpha(u.bg, 0)}));
        veil.setAlpha(0);
        stage.addView(veil, u.frame(Ui.M, 0, Gravity.TOP));
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> veil.setAlpha(Math.min(1, y / (float) u.dp(24))));

        u.add(page, u.title(R.string.tab_settings, 34));
        u.gap(page, 22);
        // The end of the page is as wide as the rest of it, whichever column is longer. On a large screen the last two parts stand side by side.
        boolean two = u.widthDp() / u.fontScale >= 760, broad = two && u.widthDp() >= 1000;
        LinearLayout first = u.col(), second = two ? u.col() : first, last = two ? u.col() : first, beside = broad ? u.col() : first;
        u.add(page, two ? pair(first, second) : first);
        if (two) {
            u.gap(page, 34);
            u.add(page, broad ? pair(beside, last) : last);
        }
        look(first);
        downloads(second);
        space(first);
        backup(first);
        reader(beside);
        shortcuts(second);
        help(last, broad ? beside : null, two && !broad);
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
        if (in.getChildCount() > 0) u.gap(in, 34);
        u.add(in, u.title(title, 22));
        u.gap(in, 14);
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
        u.gap(in, 16);
        LinearLayout language = Build.VERSION.SDK_INT < 33 ? null : u.setting("language", Forms.Kind.BUOY,
                a.getText(R.string.settings_language), a.getText(R.string.settings_language_name), null,
                () -> system(new Intent(android.provider.Settings.ACTION_APP_LOCALE_SETTINGS, self())));
        boolean allowed = ValueAnimator.areAnimatorsEnabled();
        Ui.Toggle motion = u.new Toggle(a.prefs().getBoolean("motion", true) && allowed);
        LinearLayout moving = u.setting("motion", Forms.Kind.KITE, a.getText(R.string.settings_motion),
                a.getText(allowed ? R.string.settings_motion_more : R.string.settings_motion_off), motion, () -> {
                    if (!allowed) { system(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); return; }
                    boolean on = !motion.on;
                    a.prefs().edit().putBoolean("motion", on).apply();
                    u.motion = true;
                    motion.set(on);
                    // The switch finishes its move, then every control is rebuilt with or without springs.
                    view.postDelayed(() -> { if (view.isAttachedToWindow()) a.rebuild(); }, Motion.QUICK.millis);
                });
        u.add(in, u.group(palette(), language, moving, toggle("phone", Forms.Kind.SHELL, R.string.settings_haptic,
                R.string.settings_haptic_more, "haptic", on -> u.haptic = on)));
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
        u.pad(name, 2, 9, 2, 9);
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
        u.pad(card, 20, 17, 20, 12);
        LinearLayout top = u.row();
        u.flex(top, u.text(R.string.settings_color, 16, true, u.ink));
        TextView name = u.text(Ui.NAMES[u.palette], 14.5f, false, u.muted);
        u.gap(top, 12);
        u.add(top, name, Ui.W, Ui.W);
        u.add(card, top);
        u.gap(card, 6);
        LinearLayout dots = u.row();
        int count = Build.VERSION.SDK_INT >= 31 ? Ui.DYNAMIC + 1 : Ui.DYNAMIC;
        for (int i = 0; i < count; i++) {
            int index = i;
            boolean on = u.palette == i;
            Swatch dot = new Swatch(i);
            dot.on = on ? 1 : 0;
            swatches.add(dot);
            dot.setBackground(u.shape(0, 28));
            dot.setContentDescription(a.getText(Ui.NAMES[i]));
            dot.setTooltipText(a.getText(Ui.NAMES[i]));
            u.press(dot, () -> pick("palette", index, on));
            dot.setAccessibilityDelegate(radio(on));
            FrameLayout cell = new FrameLayout(a);
            cell.addView(dot, u.frame(56, 56, Gravity.CENTER));
            if (u.wide() && (u.widthDp() / u.fontScale < 760 || u.widthDp() >= 1000)) u.add(dots, cell, 72, Ui.W); else u.flex(dots, cell);
        }
        // The first dot lines up with the words above it.
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.M, Ui.W);
        p.setMarginStart(u.dp(-8));
        p.setMarginEnd(u.dp(-8));
        card.addView(dots, p);
        return card;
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
        if (!u.fx.enabled() || elapsed >= Motion.LIVELY.millis) return;
        ValueAnimator run = ValueAnimator.ofFloat(0, 1);
        run.setDuration(Motion.LIVELY.millis);
        run.setInterpolator(Motion.LIVELY);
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
        private final RivaIcon tick = new RivaIcon("tick", u.onAccent, u.dp(15));
        private Shader light, dark;
        /** Until the picture is there. */
        private final int sky;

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
                if (night) dark = s; else light = s;
                invalidate();
            });
        }

        @Override protected void onDraw(Canvas c) {
            float t = Math.max(0, Math.min(1, on)), d = u.density, w = getWidth(), h = getHeight(), in = 5 * d * t;
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            boolean left = mode == (rtl ? 2 : 0), right = mode == (rtl ? 0 : 2);
            // Three tiles of one row until one is chosen: then it stands alone.
            float l = d * (left ? 28 : 8 + 20 * t) - in, r = d * (right ? 28 : 8 + 20 * t) - in;
            corners[0] = corners[1] = corners[6] = corners[7] = l;
            corners[2] = corners[3] = corners[4] = corners[5] = r;
            shape.rewind();
            shape.addRoundRect(in, in, w - in, h - in, corners, Path.Direction.CW);
            fit.setScale((w - 2 * in) / w, (h - 2 * in) / h);
            fit.postTranslate(in, in);
            if (light != null) light.setLocalMatrix(fit);
            if (dark != null) dark.setLocalMatrix(fit);
            p.setStyle(Paint.Style.FILL);
            p.setColor(light == null && dark == null ? sky : u.bg);
            p.setShader(light != null ? light : dark);
            c.drawPath(shape, p);
            if (light != null && dark != null) {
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
                p.setColor(Ui.alpha(u.outline, .7f * (1 - t)));
                c.drawPath(shape, p);
            }
            if (t == 0) return;
            p.setStrokeWidth(3 * d * t);
            p.setColor(u.accent);
            float half = 1.5f * d * t;
            c.drawRoundRect(half, half, w - half, h - half, 28 * d - half, 28 * d - half, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(u.bg);
            float x = rtl ? w - 26 * d : 26 * d, y = 26 * d, size = Math.max(0, on);
            // The accent can be close to the color of the sky: a rim of page keeps them apart.
            Forms.trace(shape, Forms.Kind.BUOY, Forms.Kind.SHELL, t, x, y, 15.5f * d * size, 40 * (1 - t));
            c.drawPath(shape, p);
            p.setColor(u.accent);
            Forms.trace(shape, Forms.Kind.BUOY, Forms.Kind.SHELL, t, x, y, 13 * d * size, 40 * (1 - t));
            c.drawPath(shape, p);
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
        int accent = u.palette == Ui.DYNAMIC && Build.VERSION.SDK_INT >= 31
                ? a.getColor(night ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600)
                : (night ? Ui.NIGHT : Ui.DAY)[Math.min(u.palette, Ui.DAY.length - 1)];
        String key = light + " " + night + " " + accent + " " + w + " " + h;
        Bitmap old = SCENES.get(key);
        if (old != null) { ready.accept(old); return; }
        List<java.util.function.Consumer<Bitmap>> all = painting.get(key);
        if (all != null) { all.add(ready); return; }
        painting.put(key, all = new ArrayList<>());
        all.add(ready);
        // Drawn at the size of a phone and reduced, so it is Home and not something that resembles it.
        int tall = u.dp(560), sea = u.dp(356), shore = u.dp(34);
        float k = h / (float) tall;
        int wide = Math.round(w / k);
        int bg = night == u.dark ? u.bg : night ? Ui.mix(0xff0d1020, accent, .032f) : Ui.mix(0xfff2f3fa, accent, .05f);
        int raised = night ? Ui.mix(0xff262c47, accent, .075f) : 0xffffffff;
        // A view belongs to this thread until it has its size.
        Bay.Shore edge = new Bay.Shore(u, bg);
        edge.layout(0, 0, wide, shore);
        RivaBay.HANDS.execute(() -> {
            Bitmap made = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(made);
            c.scale(k, k);
            c.drawColor(bg);
            miniature(c, light, edge, wide, tall, sea, shore, raised, accent);
            a.root.post(() -> {
                SCENES.put(key, made);
                for (java.util.function.Consumer<Bitmap> one : painting.remove(key)) one.accept(made);
            });
        });
    }
    private void miniature(Canvas c, BayLight light, Bay.Shore edge, int wide, int tall, int sea, int shore, int raised, int accent) {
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
        float mid = wide / 2f, half = Math.min(mid - 20 * d, 230 * d), top = sea + 6 * d;
        p.setColor(raised);
        c.drawRoundRect(mid - half, top, mid + half, top + 66 * d, 33 * d, 33 * d, p);
        p.setColor(accent);
        c.drawCircle(mid - half + 34 * d, top + 33 * d, 12 * d, p);
        float base = tall - 28 * d, bar = base - 64 * d, from = mid - 165 * d;
        p.setColor(raised);
        c.drawRoundRect(from, bar, from + 260 * d, base, 32 * d, 32 * d, p);
        p.setColor(accent);
        c.drawRoundRect(from + 6 * d, bar + 6 * d, from + 130 * d, base - 6 * d, 26 * d, 26 * d, p);
        c.drawRoundRect(from + 270 * d, bar + 2 * d, from + 330 * d, base - 2 * d, 22 * d, 22 * d, p);
        p.setColor(Ui.mix(raised, accent, .4f));
        c.drawCircle(from + 164 * d, bar + 32 * d, 11 * d, p);
        c.drawCircle(from + 218 * d, bar + 32 * d, 11 * d, p);
    }

    /** A drop of the real accent. Chosen, it turns into one of the shapes of the beach. */
    @SuppressLint("ViewConstructor")
    private final class Swatch extends View {
        final int index;
        float on;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RivaIcon tick = new RivaIcon("tick", u.onAccent, u.dp(20)), photo = new RivaIcon("photo", u.onAccent, u.dp(18));

        Swatch(int index) {
            super(u.a);
            this.index = index;
        }
        void on(float value) { on = value; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float t = Math.max(0, Math.min(1, on)), d = u.density, x = getWidth() / 2f, y = getHeight() / 2f;
            p.setColor(u.color(index));
            Forms.trace(path, Forms.Kind.BUOY, MARKS[index], t, x, y, (17 + 7 * on) * d, 50 * (1 - t));
            c.drawPath(path, p);
            if (index == Ui.DYNAMIC && t < 1) glyph(c, photo, x, y, 1 - t);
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
    private LinearLayout toggle(String icon, Forms.Kind form, int label, int more, String key, Change change) {
        return toggle(icon, form, label, more, key, true, change);
    }
    private LinearLayout toggle(String icon, Forms.Kind form, int label, int more, String key, boolean usual, Change change) {
        Ui.Toggle t = u.new Toggle(a.prefs().getBoolean(key, usual));
        return u.setting(icon, form, a.getText(label), a.getText(more), t, () -> {
            t.set(!t.on);
            a.prefs().edit().putBoolean(key, t.on).apply();
            if (change != null) change.to(t.on);
        });
    }

    private void downloads(LinearLayout in) {
        section(in, R.string.settings_downloads);
        notices = allowed();
        downloads = u.group(toggle("bolt", Forms.Kind.SUN, R.string.settings_quick, R.string.settings_quick_more, "autoIG", null),
                toggle("grid", Forms.Kind.PEBBLE, R.string.settings_album, R.string.settings_album_more, "chooseAlbum", null),
                notice(notices, notices),
                // Before Android 12 the text would have to be read to know what it is.
                Build.VERSION.SDK_INT < 31 ? null : toggle("paste", Forms.Kind.HELM, R.string.settings_clip, R.string.settings_clip_more, "clipboardOnOpen", null));
        u.add(in, downloads);
        u.gap(in, 14);
        // How they start above, what is saved and where below.
        files = u.group(quality(),
                toggle("wifi", Forms.Kind.BUOY, R.string.exp_wifi, R.string.exp_wifi_more, "wifiOnly", false, null),
                toggle("folder", Forms.Kind.SHELL, R.string.exp_folders, R.string.exp_folders_more, Folders.PREFERENCE, false, null));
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
        return u.setting("video", Forms.Kind.KITE, a.getText(R.string.exp_quality),
                a.getText(SIZE_MORE[now]), null, this::sizes);
    }
    private void sizes() {
        LinearLayout box = u.col(), rows = u.col();
        u.add(box, u.title(R.string.exp_quality, 22));
        u.gap(box, 7);
        u.add(box, u.text(R.string.exp_quality_why, 14.5f, false, u.muted));
        u.gap(box, 16);
        Sheet[] sheet = new Sheet[1];
        int now = size();
        for (int i = 0; i < SIZES.length; i++) {
            int which = i;
            View mark = u.icon("tick", u.accent, 22);
            mark.setVisibility(i == now ? View.VISIBLE : View.INVISIBLE);
            LinearLayout row = u.setting(null, null, a.getText(SIZE[i]), a.getText(SIZE_MORE[i]), mark, () -> {
                a.prefs().edit().putInt("videoSize", SIZES[which]).apply();
                files.removeViewAt(0);
                files.addView(quality(), 0, new LinearLayout.LayoutParams(Ui.M, Ui.W));
                u.regroup(files);
                sheet[0].close();
            });
            if (i == now) row.setBackground(u.shape(u.tint, 28));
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
        return u.setting("bell", Forms.Kind.STARFISH, a.getText(R.string.settings_notice),
                a.getText(on || asks ? R.string.settings_notice_more : R.string.settings_notice_blocked), u.new Toggle(shown), this::askNotice);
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
        u.pad(card, 20, 18, 20, 20);
        int files = photo + video;
        if (files == 0) {
            u.add(card, u.text(R.string.settings_space_none, 14.5f, false, u.muted));
            u.add(space, card);
            return;
        }
        u.add(card, u.text(Formatter.formatShortFileSize(a, photos + videos), 22, true, u.ink));
        u.gap(card, 4);
        long free = new StatFs(Environment.getDataDirectory().getPath()).getAvailableBytes();
        u.add(card, u.text(a.getResources().getQuantityString(R.plurals.settings_space_more, files, files,
                Formatter.formatShortFileSize(a, free)), 14, false, u.muted));
        u.gap(card, 18);
        long all = photos + videos;
        int second = Ui.mix(u.surface, u.accent, u.dark ? .42f : .4f);
        LinearLayout bar = u.row();
        if (videos > 0) part(bar, u.accent, videos, photos == 0, true);
        if (photos > 0) part(bar, second, photos, true, videos == 0);
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        u.add(card, bar, Ui.M, 18);
        u.gap(card, 16);
        Flow keys = new Flow(u, 12);
        if (video > 0) keys.addView(key(u.accent, a.getResources().getQuantityString(R.plurals.settings_videos, video, video), videos));
        if (photo > 0) keys.addView(key(second, a.getResources().getQuantityString(R.plurals.settings_photos, photo, photo), photos));
        u.add(card, keys);
        List<String> names = new ArrayList<>(sites.keySet());
        names.sort((x, y) -> Long.compare(sites.get(y)[0], sites.get(x)[0]));
        LinearLayout by = null;
        if (names.size() > 1) by = u.setting("grid", Forms.Kind.PEBBLE, a.getText(R.string.exp_sites),
                a.getString(R.string.exp_pair, weight(names.get(0), sites), weight(names.get(1), sites)), null, () -> sites(names, sites, all));
        u.add(space, u.group(card, by, u.setting("sort", Forms.Kind.SHELL, a.getText(R.string.exp_largest), a.getText(R.string.exp_largest_more), null, () -> heaviest(""))));
    }
    private String site(String origin) { return "Import".equals(origin) ? a.getString(R.string.exp_phone) : origin; }
    private String weight(String origin, Map<String, long[]> sites) { return site(origin) + " " + Formatter.formatShortFileSize(a, sites.get(origin)[0]); }
    private void heaviest(String site) {
        a.go(1);
        a.archive().heaviest(site);
    }
    /** Every site with its share of the room, the heaviest first. */
    private void sites(List<String> names, Map<String, long[]> sites, long all) {
        LinearLayout box = u.col(), rows = u.col();
        u.add(box, u.title(R.string.exp_sites, 22));
        u.gap(box, 7);
        u.add(box, u.text(R.string.exp_sites_more, 14.5f, false, u.muted));
        u.gap(box, 16);
        Sheet[] sheet = new Sheet[1];
        for (String name : names) {
            long[] sum = sites.get(name);
            LinearLayout row = u.row(), words = u.col(), top = u.row();
            row.setBackground(u.shape(u.surface, 28));
            u.pad(row, 16, 13, 18, 15);
            if (!u.tight()) {
                u.add(row, "Import".equals(name) ? u.badge("phone", Forms.Kind.PEBBLE, u.tint, u.onTint, 44) : u.site(name, 44), 44, 44);
                u.gap(row, 15);
            }
            u.flex(row, words);
            u.flex(top, u.text(site(name), 16, true, u.ink));
            u.gap(top, 10);
            u.add(top, u.text(Formatter.formatShortFileSize(a, sum[0]), 14.5f, true, u.ink), Ui.W, Ui.W);
            u.add(words, top);
            u.gap(words, 3);
            String count = a.getResources().getQuantityString(R.plurals.exp_files, (int) sum[1], (int) sum[1]);
            u.add(words, u.text(count, 13.5f, false, u.muted));
            u.gap(words, 9);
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
    private void part(LinearLayout bar, int color, long bytes, boolean last, boolean first) {
        View v = new View(a);
        GradientDrawable d = u.shape(color, 9);
        float round = u.dp(9), tight = u.dp(3);
        boolean rtl = a.root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        float l = (rtl ? last : first) ? round : tight, r = (rtl ? first : last) ? round : tight;
        d.setCornerRadii(new float[]{l, l, r, r, r, r, l, l});
        v.setBackground(d);
        v.setMinimumWidth(u.dp(12));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(u.dp(12), Ui.M, Math.max(1, bytes / 1024f));
        if (!first) p.setMarginStart(u.dp(3));
        bar.addView(v, p);
    }
    private View key(int color, String name, long bytes) {
        LinearLayout row = u.row();
        View mark = new View(a);
        mark.setBackground(new Forms.Fill(Forms.Kind.PEBBLE, color));
        u.add(row, mark, 14, 14);
        u.gap(row, 8);
        u.add(row, u.text(name, 14, true, u.ink), Ui.W, Ui.W);
        u.gap(row, 6);
        u.add(row, u.text(Formatter.formatShortFileSize(a, bytes), 14, false, u.muted), Ui.W, Ui.W);
        u.pad(row, 0, 0, 10, 0);
        return row;
    }

    // What the archive knows, in a file

    private void backup(LinearLayout in) {
        u.gap(in, 14);
        copies = u.group(u.setting("download", Forms.Kind.PEBBLE, a.getText(R.string.exp_export), a.getText(R.string.exp_export_more), null, () -> Copies.save(a)),
                u.setting("refresh", Forms.Kind.HELM, a.getText(R.string.exp_import), a.getText(R.string.exp_import_more), null, () -> Copies.open(a)));
        u.add(in, copies);
        copies();
    }
    /** What a restored copy still knows and this phone does not have. Most people never see this row. */
    void copies() {
        if (copies == null) return;
        int posts = Copies.posts().size();
        while (copies.getChildCount() > 2) copies.removeViewAt(2);
        if (posts > 0) copies.addView(u.setting("list", Forms.Kind.STARFISH, a.getText(R.string.exp_away),
                a.getResources().getQuantityString(R.plurals.exp_away_more, posts, posts), null, () -> Copies.missing(a)), new LinearLayout.LayoutParams(Ui.M, Ui.W));
        u.regroup(copies);
    }

    // Reader

    private void reader(LinearLayout in) {
        String version;
        // Instagram and TikTok have their own readers: Riva still works without this part.
        try { version = Core.version(a); } catch (RuntimeException absent) { return; }
        section(in, R.string.settings_reader);
        LinearLayout card = u.col();
        card.setBackground(u.shape(u.surface, 28));
        u.pad(card, 16, 16, 16, 16);
        LinearLayout top = u.row();
        if (!u.tight()) {
            u.add(top, u.badge("refresh", Forms.Kind.HELM, u.tint, u.onTint, 44), 44, 44);
            u.gap(top, 15);
        }
        LinearLayout words = u.col();
        u.add(words, u.text(a.getString(R.string.settings_reader_name, version), 16, true, u.ink));
        u.gap(words, 3);
        TextView state = u.text(Core.updated(a) ? R.string.settings_reader_updated : R.string.settings_reader_inside, 13.5f, false, u.muted);
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        u.add(words, state);
        if (u.tight()) u.pad(words, 4, 0, 0, 0);
        u.flex(top, words);
        Loader wait = new Loader(u, 30);
        wait.setVisibility(View.GONE);
        u.gap(top, 8);
        u.add(top, wait, 30, 30);
        u.add(card, top);
        u.gap(card, 14);
        TextView why = u.text(R.string.settings_reader_why, 14, false, u.muted);
        u.pad(why, 4, 0, 4, 0);
        u.add(card, why);
        u.gap(card, 14);
        Flow actions = new Flow(u, 6);
        TextView update = u.button(R.string.settings_reader_update, false, () -> {});
        update.setMinHeight(u.dp(48));
        u.pad(update, 22, 10, 22, 10);
        TextView reset = u.plain(R.string.settings_reader_reset, () -> {});
        reset.setVisibility(Core.updated(a) ? View.VISIBLE : View.GONE);
        u.press(update, () -> {
            update.setEnabled(false);
            update.setAlpha(.45f);
            reset.setVisibility(View.GONE);
            wait.setVisibility(View.VISIBLE);
            state.setText(R.string.settings_reader_wait);
            state.setTextColor(u.muted);
            Core.update(a, (result, found) -> {
                update.setEnabled(true);
                update.setAlpha(1);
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
        ((LinearLayout.LayoutParams) actions.getLayoutParams()).setMarginStart(u.dp(4));
        u.add(in, card);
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
        u.add(in, u.group(u.setting("person", Forms.Kind.SHELL, name.isEmpty() ? a.getText(R.string.settings_mine_row) : name, more, null, this::edit),
                stories(),
                Build.VERSION.SDK_INT < 33 ? null : u.setting("bolt", Forms.Kind.HELM, a.getText(R.string.exp_tile_row), a.getText(R.string.exp_tile_more), u.icon("plus", u.muted, 18), this::tile),
                u.setting("lock", Forms.Kind.KITE, a.getText(R.string.settings_web), a.getText(R.string.settings_web_more), null, this::clearWeb)));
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
    /** The sign-in made in the browser, lent to the stories that are shared. Off until someone says yes. */
    private View stories() {
        InstagramAccess access = InstagramAccess.of(a);
        Ui.Toggle t = lent = u.new Toggle(access.allowed());
        a.prefs().registerOnSharedPreferenceChangeListener(answered);
        return u.setting("clock", Forms.Kind.SUN, a.getText(R.string.story_setting), a.getText(R.string.story_setting_detail), t, () -> {
            t.set(!t.on);
            access.allow(t.on);
        });
    }

    private void edit() {
        SharedPreferences p = a.prefs();
        edit(p.getString("name", ""), p.getString("ig", ""), p.getString("tt", ""));
    }
    void edit(String n, String i, String t) {
        SharedPreferences p = a.prefs();
        LinearLayout box = u.col();
        u.add(box, u.title(R.string.settings_mine_title, 22));
        u.gap(box, 7);
        u.add(box, u.text(R.string.settings_mine_why, 14.5f, false, u.muted));
        Field name = new Field(R.string.settings_field_name, n, false);
        Field ig = new Field("Instagram", i, true), tt = new Field("TikTok", t, true);
        for (Field f : new Field[]{name, ig, tt}) {
            u.gap(box, 18);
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
        sheet[0] = a.sheet(a.getText(R.string.settings_mine_title), box, u.button(R.string.save, true, save), () -> {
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
        private final TextView problem = u.text("", 13.5f, false, u.error);
        private final boolean handle;

        Field(int label, String value, boolean handle) { this(a.getString(label), value, handle); }
        Field(String label, String value, boolean handle) {
            this.handle = handle;
            TextView name = u.text(label, 14, true, u.ink);
            u.add(box, name);
            u.gap(box, 7);
            u.pad(shell, 18, 0, 14, 0);
            if (handle) {
                TextView at = u.text("@", 16, false, u.muted);
                at.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                u.add(shell, at, Ui.W, Ui.W);
                u.gap(shell, 3);
            }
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
            edit.setMinHeight(u.dp(54));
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
            u.pad(problem, 18, 7, 0, 0);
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
        u.add(box, u.title(R.string.settings_web_ask, 22));
        u.gap(box, 7);
        u.add(box, u.text(R.string.settings_web_ask_more, 14.5f, false, u.muted));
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

    /** note is where the last line goes when it is not below. */
    private void help(LinearLayout in, LinearLayout note, boolean two) {
        section(in, R.string.settings_help);
        String source = a.getString(R.string.source_url);
        LinearLayout code = null;
        if (!"https://github.com/".equals(source))
            code = u.setting("open", Forms.Kind.KITE, a.getText(R.string.settings_source), a.getText(R.string.settings_source_more),
                    u.icon("open", u.muted, 18), () -> system(new Intent(Intent.ACTION_VIEW, Uri.parse(source))));
        LinearLayout more = two ? u.col() : note != null ? note : in;
        View[] rows = {u.setting("help", Forms.Kind.SUN, a.getText(R.string.settings_guide), a.getText(R.string.settings_guide_more), null, () -> Guide.open(a)),
                u.setting("shield", Forms.Kind.PEBBLE, a.getText(R.string.settings_privacy), a.getText(R.string.settings_privacy_more), null, () -> Guide.privacy(a)),
                u.setting("list", Forms.Kind.HELM, a.getText(R.string.settings_licenses), a.getText(R.string.settings_licenses_more), null, () -> Licenses.open(a)), code, version()};
        if (!two) u.add(in, u.group(rows));
        else {
            u.add(more, u.group(rows[3], rows[4]));
            u.add(in, pair(u.group(rows[0], rows[1], rows[2]), more));
        }
        u.gap(more, 22);
        TextView end = u.text(R.string.exp_independent, 13.5f, false, u.muted);
        end.setTextIsSelectable(false);
        u.add(more, end);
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
        LinearLayout row = u.setting("phone", Forms.Kind.BUOY, a.getString(R.string.exp_version, Updates.installed(a)),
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
        page.setPadding(r.left + side + spare, r.top + u.dp(22), r.right + side + spare, r.bottom + u.dp(26));
        veil.getLayoutParams().height = r.top + u.dp(14);
        veil.requestLayout();
    }
    @Override void top() { scroll.smoothScrollTo(0, 0); }
    @Override void save(Bundle to) {
        boolean moving = SystemClock.uptimeMillis() - since < Motion.LIVELY.millis;
        to.putInt("settings_y", scroll.getScrollY());
        to.putInt("settings_mode", moving ? wasMode : u.mode);
        to.putInt("settings_palette", moving ? wasPalette : u.palette);
        to.putLong("settings_since", moving ? since : 0);
    }
    @Override void restore(Bundle from) {
        int y = from.getInt("settings_y");
        // Before the first frame, so the page does not jump under the one that fades away.
        if (y > 0) scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                v.removeOnLayoutChangeListener(this);
                v.scrollTo(0, y);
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
