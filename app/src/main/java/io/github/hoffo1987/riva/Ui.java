package io.github.hoffo1987.riva;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.text.Layout;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

import java.util.function.IntUnaryOperator;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Theme, type and the small set of controls every screen is made of. One instance per theme. */
final class Ui {
    static final int M = MATCH_PARENT, W = WRAP_CONTENT;
    /** Iris, Laguna, Corallo, Baia. The places are stored on phones: a palette can change its colors, not its number. */
    static final int[] DAY = {0xff5047c6, 0xff086e67, 0xffac414c, 0xff254683};
    static final int[] NIGHT = {0xffc2baff, 0xff79ded2, 0xffffb3b8, 0xffb1c8f6};
    /** The navy of the hull, for whoever never chose a color. */
    static final int BAY = 3;
    /** Follows the wallpaper. Offered from Android 12. */
    static final int DYNAMIC = 4;
    static final int[] NAMES = {R.string.palette_iris, R.string.palette_laguna,
            R.string.palette_corallo, R.string.palette_oceano, R.string.palette_dynamic};

    final Activity a;
    final Motion fx;
    final Typeface regular, heavy;
    /** bg is the page, low a quiet block on it, surface a card, high a raised or pressed block. */
    final int bg, low, surface, high, ink, muted, accent, tint, onAccent, onTint, line, outline, subtle, error, errorTint;
    /** Sail orange, only for things that move or have just arrived. sail is a fill and never a word; sun is its reading for text. */
    final int sail, onSail, sun, sunTint, onSunTint;
    /** The one thin edge a floating part has. It is translucent, so it works on any ground. */
    final int hairline;
    final Tones tones;
    final boolean dark;
    boolean motion, haptic;
    final float density, fontScale;
    final int mode, palette;

    private static Typeface dm, dmBold;

    Ui(Activity activity) {
        a = activity;
        SharedPreferences p = a.getSharedPreferences("riva", 0);
        Configuration cfg = a.getResources().getConfiguration();
        mode = p.getInt("mode", 0);
        int wanted = Math.max(0, Math.min(DYNAMIC, p.getInt("palette", BAY)));
        palette = wanted == DYNAMIC && Build.VERSION.SDK_INT < 31 ? BAY : wanted;
        dark = mode == 2 || mode == 0 &&
                (cfg.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        motion = p.getBoolean("motion", true) && ValueAnimator.areAnimatorsEnabled();
        haptic = p.getBoolean("haptic", true);
        density = a.getResources().getDisplayMetrics().density;
        fontScale = cfg.fontScale;
        if (dm == null) {
            dm = Typeface.createFromAsset(a.getAssets(), "DMSans_400Regular.ttf");
            dmBold = Typeface.createFromAsset(a.getAssets(), "DMSans_600.ttf");
        }
        regular = dm;
        heavy = dmBold;
        tones = neutrals(a, palette, dark);
        bg = tones.bg;
        low = tones.low;
        surface = tones.surface;
        high = tones.high;
        ink = tones.ink;
        muted = tones.muted;
        outline = tones.outline;
        tint = tones.tint;
        onTint = tones.onTint;
        accent = tones.accent;
        onAccent = tones.onAccent;
        sail = tones.sail;
        onSail = tones.onSail;
        sun = tones.sun;
        sunTint = tones.sunTint;
        onSunTint = tones.onSunTint;
        error = tones.error;
        errorTint = tones.errorTint;
        hairline = tones.hairline;
        line = mix(surface, ink, dark ? .10f : .08f);
        subtle = mix(surface, ink, dark ? .07f : .055f);
        fx = new Motion(this);
    }

    /** Every color of a palette, by day or by night. The only place where neutrals are written.
     * TestTones reads every pair that may meet. Two may not: words in accent on high (4.34 in Corallo by day, a mark is
     * fine) and an outline on tint (2.9 by night). There, write in ink, muted or onTint and draw the edge in accent. */
    static final class Tones {
        /** bg, low, surface, high, ink, muted, outline, tint, onTint, accent, onAccent. Iris, Laguna, Corallo, Baia. */
        private static final int[][] LIGHT = {
                {0xecedf7, 0xf6f7fc, 0xffffff, 0xdddfec, 0x181a2c, 0x56596f, 0x777989, 0xe3e7ff, 0x343375, 0x5047c6, 0xffffff},
                {0xe9f0ef, 0xf4f8f7, 0xffffff, 0xd8e3e1, 0x04211e, 0x44615e, 0x6c817e, 0xcff1ec, 0x004e47, 0x086e67, 0xffffff},
                {0xf4eded, 0xfbf7f7, 0xffffff, 0xe8dcdc, 0x2a1516, 0x6d5354, 0x877373, 0xffe0e0, 0x6b1d27, 0xac414c, 0xffffff},
                {0xebeef2, 0xf5f7f9, 0xffffff, 0xdde2e9, 0x131c2c, 0x515b6d, 0x727b8a, 0xcfe3ee, 0x193a76, 0x254683, 0xffffff}};
        private static final int[][] DARK = {
                {0x151321, 0x1d1b2c, 0x262337, 0x36334c, 0xf3f3f9, 0xbdbccb, 0x858495, 0x3e395a, 0xdcd9fe, 0xc2baff, 0x1a1630},
                {0x041917, 0x08221f, 0x0d2c29, 0x183e3a, 0xeef5f4, 0xafc3c0, 0x758c88, 0x134842, 0xbae9e3, 0x79ded2, 0x00221e},
                {0x201011, 0x2b1719, 0x361f21, 0x4b2d2f, 0xf9f1f2, 0xccb8b9, 0x958081, 0x583235, 0xfed1d3, 0xffb3b8, 0x2e0f13},
                {0x0f1522, 0x161d2d, 0x1d2639, 0x2b364e, 0xf1f3f9, 0xb7becc, 0x7e8696, 0x303e5c, 0xcddeff, 0xb1c8f6, 0x0e1a32}};

        final int bg, low, surface, high, ink, muted, outline, tint, onTint, accent, onAccent;
        final int sail, onSail, sun, sunTint, onSunTint, error, errorTint, hairline;

        private Tones(boolean dark, int... c) {
            bg = solid(c[0]);
            low = solid(c[1]);
            surface = solid(c[2]);
            high = solid(c[3]);
            ink = solid(c[4]);
            muted = solid(c[5]);
            outline = solid(c[6]);
            tint = solid(c[7]);
            onTint = solid(c[8]);
            accent = solid(c[9]);
            onAccent = solid(c[10]);
            sail = dark ? 0xffffa165 : 0xfffa7945;
            onSail = dark ? 0xff2a1408 : 0xff131c2c;
            sun = dark ? 0xffffa165 : 0xffa83f17;
            sunTint = dark ? 0xff533525 : 0xffffe4ce;
            onSunTint = dark ? 0xffffd3b2 : 0xff7a2e12;
            error = dark ? 0xffffb2ab : 0xffae2f3a;
            errorTint = blend(surface, error, dark ? .18f : .1f);
            hairline = ink & 0xffffff | (dark ? 26 : 20) << 24;
        }
        /** A palette of our own. The one of the phone needs the phone. */
        static Tones of(int palette, boolean dark) { return new Tones(dark, (dark ? DARK : LIGHT)[palette < 0 || palette > BAY ? BAY : palette]); }
        /** The colors of the phone. Each scale takes a step from 50 to 900 and gives the color. */
        static Tones phone(IntUnaryOperator plain, IntUnaryOperator quiet, IntUnaryOperator accent, boolean dark) {
            int page = plain.applyAsInt(dark ? 900 : 50), top = plain.applyAsInt(dark ? 800 : 100);
            int tint = accent.applyAsInt(dark ? 700 : 100), card = dark ? blend(page, top, .5f) : 0xffffffff;
            return new Tones(dark, page, blend(page, card, .5f), card, top, plain.applyAsInt(dark ? 50 : 900),
                    reach(quiet, dark ? 200 : 700, dark, 4.5f, top, tint), reach(quiet, dark ? 400 : 500, dark, 3, top),
                    tint, accent.applyAsInt(dark ? 100 : 900),
                    accent.applyAsInt(dark ? 200 : 600), dark ? accent.applyAsInt(900) : 0xffffffff);
        }
        /** Wallpapers are not ours: a step further from the ground until it can be read there. */
        private static int reach(IntUnaryOperator scale, int from, boolean dark, float least, int... grounds) {
            for (int step = from; ; step = dark ? step == 100 ? 50 : step - 100 : step + 100) {
                int color = scale.applyAsInt(step);
                boolean read = true;
                for (int ground : grounds) read &= contrast(color, ground) >= least;
                if (read || step == (dark ? 50 : 900)) return color;
            }
        }

        // Without the classes of Android, so that the tests can read the same numbers.

        private static int solid(int c) { return c | 0xff000000; }
        private static int blend(int a, int b, float t) {
            int out = 0xff;
            for (int s = 16; s >= 0; s -= 8) out = out << 8 | Math.round((a >> s & 255) * (1 - t) + (b >> s & 255) * t);
            return out;
        }
        static double contrast(int a, int b) {
            double one = light(a) + .05, two = light(b) + .05;
            return Math.max(one, two) / Math.min(one, two);
        }
        private static double light(int c) { return .2126 * linear(c >> 16 & 255) + .7152 * linear(c >> 8 & 255) + .0722 * linear(c & 255); }
        private static double linear(int v) {
            double x = v / 255.0;
            return x <= .04045 ? x / 12.92 : Math.pow((x + .055) / 1.055, 2.4);
        }
    }
    /** For our own palettes. The phone's colors need a context: without one this is Baia. */
    static Tones neutrals(int palette, boolean dark) { return Tones.of(palette, dark); }
    static Tones neutrals(Context c, int palette, boolean dark) {
        if (palette != DYNAMIC || Build.VERSION.SDK_INT < 31) return Tones.of(palette, dark);
        return Tones.phone(s -> c.getColor(PLAIN[place(s)]), s -> c.getColor(QUIET[place(s)]), s -> c.getColor(VIVID[place(s)]), dark);
    }
    private static int place(int step) { return step < 100 ? 0 : step / 100; }
    private static final int[] PLAIN = {android.R.color.system_neutral1_50, android.R.color.system_neutral1_100, android.R.color.system_neutral1_200, android.R.color.system_neutral1_300,
            android.R.color.system_neutral1_400, android.R.color.system_neutral1_500, android.R.color.system_neutral1_600, android.R.color.system_neutral1_700, android.R.color.system_neutral1_800, android.R.color.system_neutral1_900};
    private static final int[] QUIET = {android.R.color.system_neutral2_50, android.R.color.system_neutral2_100, android.R.color.system_neutral2_200, android.R.color.system_neutral2_300,
            android.R.color.system_neutral2_400, android.R.color.system_neutral2_500, android.R.color.system_neutral2_600, android.R.color.system_neutral2_700, android.R.color.system_neutral2_800, android.R.color.system_neutral2_900};
    private static final int[] VIVID = {android.R.color.system_accent1_50, android.R.color.system_accent1_100, android.R.color.system_accent1_200, android.R.color.system_accent1_300,
            android.R.color.system_accent1_400, android.R.color.system_accent1_500, android.R.color.system_accent1_600, android.R.color.system_accent1_700, android.R.color.system_accent1_800, android.R.color.system_accent1_900};

    /** Accent of a palette in the current light or dark mode. */
    int color(int which) { return neutrals(a, which, dark).accent; }

    static int mix(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) * (1 - t) + Color.red(b) * t),
                (int) (Color.green(a) * (1 - t) + Color.green(b) * t),
                (int) (Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }
    static int alpha(int color, float amount) {
        return color & 0xffffff | Math.round(255 * Math.max(0, Math.min(1, amount))) << 24;
    }

    // Measures

    int dp(float v) { return Math.round(v * density); }
    private int px(int v) { return v < 0 ? v : dp(v); }
    int widthDp() { return a.getResources().getConfiguration().screenWidthDp; }
    int heightDp() { return a.getResources().getConfiguration().screenHeightDp; }
    /** A phone on its side: the dock moves to the edge and the scene to the left. */
    boolean landscape() { return heightDp() < 480 && widthDp() > heightDp(); }
    boolean wide() { return widthDp() >= 600; }
    /** Large text or a very narrow window. Rows drop decorations and stack. */
    boolean tight() { return widthDp() / fontScale < 330; }
    int margin() { return widthDp() < 360 ? 16 : wide() ? 28 : 20; }

    // Layout

    void pad(View v, int l, int t, int r, int b) { v.setPaddingRelative(dp(l), dp(t), dp(r), dp(b)); }
    LinearLayout col() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    LinearLayout row() {
        LinearLayout l = new LinearLayout(a);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setBaselineAligned(false);
        return l;
    }
    void add(LinearLayout p, View v, int w, int h) { p.addView(v, px(w), px(h)); }
    void add(LinearLayout p, View v) { add(p, v, M, W); }
    void flex(LinearLayout p, View v) { p.addView(v, new LinearLayout.LayoutParams(0, W, 1)); }
    void gap(LinearLayout p, int size) {
        if (p.getOrientation() == LinearLayout.VERTICAL) add(p, new Space(a), 1, size);
        else add(p, new Space(a), size, 1);
    }
    FrameLayout.LayoutParams frame(int w, int h, int g) { return new FrameLayout.LayoutParams(px(w), px(h), g); }

    // Surfaces

    GradientDrawable shape(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }
    /** Different corners above and below, for rows that belong to one group. */
    GradientDrawable shape(int color, float topDp, float bottomDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        float t = dp(topDp), b = dp(bottomDp);
        d.setCornerRadii(new float[]{t, t, t, t, b, b, b, b});
        return d;
    }
    void clip(View v, int color, int r) { v.setBackground(shape(color, r)); v.setClipToOutline(true); }
    /** A shape smaller than the place that can be touched. */
    static final class Inset extends InsetDrawable {
        final GradientDrawable shape;
        final int across, down;
        Inset(GradientDrawable shape, int across, int down) {
            super(shape, across, down, across, down);
            this.shape = shape;
            this.across = across;
            this.down = down;
        }
        /** The view keeps its own padding. */
        @Override public boolean getPadding(Rect r) { r.setEmpty(); return false; }
    }
    private static GradientDrawable solid(Drawable d) {
        return d instanceof Inset ? ((Inset) d).shape : d instanceof GradientDrawable ? (GradientDrawable) d : null;
    }
    /** What floats over the page: the dock, the selection strip and the snack, nothing else. In the dark a shadow says nothing, the edge does. */
    void raise(View v) {
        GradientDrawable back = solid(v.getBackground());
        // As opaque as the fill: a shape with a translucent edge says it is see-through, and Android gives it no shadow.
        if (back != null) back.setStroke(Math.max(1, dp(1)), mix(back.getColor() == null ? surface : back.getColor().getDefaultColor(), ink, dark ? .10f : .08f));
        v.setElevation(dark ? 0 : dp(4));
        if (Build.VERSION.SDK_INT < 28) return;
        // The platform multiplies these by .039 and .19: together they give a soft .16 below the shape.
        v.setOutlineAmbientShadowColor(0xff000000);
        v.setOutlineSpotShadowColor(0xd6000000);
    }

    // Type. One family in two weights, 400 and 600, and five sizes: 34 page, 22 section or panel, 16 row, button and field, 14 body, 12 label.

    /** Sizes that are almost one of the five become that one. */
    static float size(float sp) { return sp > 14.6f && sp < 17 ? 16 : sp > 12.9f && sp <= 14.6f ? 14 : sp > 11.5f && sp <= 12.9f ? 12 : sp; }

    TextView text(CharSequence s, float sp, boolean bold, int color) {
        TextView t = new Digits(this);
        t.setText(s);
        t.setTextSize(size(sp));
        t.setTypeface(bold ? heavy : regular);
        t.setLetterSpacing(sp >= 30 ? -.025f : sp >= 20 ? -.015f : 0f);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        // From the third line on, small text needs more air: Digits gives it when it knows how many there are.
        t.setLineSpacing(0, sp >= 30 ? 1.04f : sp >= 20 ? 1.1f : Digits.CLOSE);
        if (sp >= 20) t.setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    TextView text(int res, float sp, boolean bold, int color) { return text(a.getText(res), sp, bold, color); }
    TextView title(CharSequence s, float size) {
        TextView t = text(s, size, true, ink);
        t.setAccessibilityHeading(true);
        return t;
    }
    TextView title(int res, float size) { return title(a.getText(res), size); }
    /** The name of the app, once, over the bay. */
    TextView name(CharSequence s) { return title(s, landscape() ? 30 : 38); }
    TextView page(CharSequence s) { return title(s, 34); }
    TextView page(int res) { return page(a.getText(res)); }
    TextView section(CharSequence s) { return title(s, 22); }
    TextView section(int res) { return section(a.getText(res)); }
    TextView row(CharSequence s) { return text(s, 16, true, ink); }
    TextView row(int res) { return row(a.getText(res)); }
    TextView body(CharSequence s) { return text(s, 14, false, muted); }
    TextView body(int res) { return body(a.getText(res)); }
    TextView label(CharSequence s) { return text(s, 12, false, muted); }
    TextView label(int res) { return label(a.getText(res)); }
    TextView one(CharSequence s, float sp, boolean bold, int c) {
        TextView t = text(s, sp, bold, c);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    // Icons

    RivaIcon pict(String name, int color, int size) { return new RivaIcon(name, color, dp(size)).sea(sea(color)); }
    /** The water inside an icon: the accent under a neutral line, the line's own color under any other. */
    private int sea(int line) {
        if (line == ink || line == muted || line == onTint) return accent;
        // The viewer is dark in both themes and has its own light ink.
        boolean pale = Color.red(line) > 0xb0 && Color.blue(line) - Color.red(line) < 0x20 && Color.red(line) - Color.blue(line) < 8;
        if (!pale || line == Color.WHITE) return line;
        if (night == 0) night = dark ? accent : neutrals(a, palette, true).accent;
        return night;
    }
    private int night;
    /** The icon a view shows becomes another one, with a passage when the person has not turned motion off. */
    void swap(ImageView v, String name, int color, int size) {
        if (fx.enabled() && v.isShown() && v.getDrawable() instanceof RivaIcon) ((RivaIcon) v.getDrawable()).turn(name, color, sea(color));
        else v.setImageDrawable(pict(name, color, size));
    }
    ImageView icon(String name, int color, int dpSize) {
        ImageView v = new ImageView(a);
        v.setImageDrawable(pict(name, color, dpSize));
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setMinimumWidth(dp(dpSize));
        v.setMinimumHeight(dp(dpSize));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }
    /** An icon on a shape. Under 60 dp it is always the same flat pebble: a shape that changes from row to row says
     * something it does not mean. The shell is left for what has just been saved. */
    ImageView badge(String name, Forms.Kind form, int fill, int color, int size) {
        ImageView v = icon(name, color, Math.round(size * .5f));
        boolean large = size >= 60, seal = form == Forms.Kind.SHELL && name.equals("tick");
        v.setBackground(new Forms.Fill(seal || large && form != Forms.Kind.SHELL ? form : Forms.Kind.PEBBLE, fill));
        if (large) ((RivaIcon) v.getDrawable()).full();
        v.setMinimumWidth(dp(size));
        v.setMinimumHeight(dp(size));
        return v;
    }
    /** The picture of a site, drawn for Riva. No third-party logo is ever shown. The caller says the name aloud. */
    ImageView site(String origin, int size) {
        SiteMark mark = new SiteMark(this, origin == null ? "" : origin, dp(size * .64f));
        ImageView v = new ImageView(a);
        v.setImageDrawable(mark);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setBackground(new Forms.Fill(Forms.Kind.PEBBLE, mark.ground));
        v.setMinimumWidth(dp(size));
        v.setMinimumHeight(dp(size));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }
    void leading(TextView v, String name, int color, int size) {
        v.setCompoundDrawablesRelative(pict(name, color, size), null, null, null);
        v.setCompoundDrawablePadding(dp(9));
        if ((v.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK) != Gravity.CENTER_HORIZONTAL) return;
        int min = Math.min(v.getPaddingLeft(), v.getPaddingRight());
        v.addOnLayoutChangeListener((t, l, top, r, b, ol, ot, or, ob) -> {
            int group = Math.round(v.getPaint().measureText(v.getText().toString())) + dp(size) + v.getCompoundDrawablePadding();
            int extra = Math.max(min, (r - l - group) / 2 - dp(2));
            if (v.getPaddingLeft() != extra) v.setPadding(extra, v.getPaddingTop(), extra, v.getPaddingBottom());
        });
    }

    // Controls

    ImageView action(String iconName, CharSequence description, Runnable click) {
        return action(iconName, description, ink, Color.TRANSPARENT, 48, click);
    }
    ImageView action(String iconName, int description, Runnable click) {
        return action(iconName, a.getText(description), click);
    }
    ImageView action(String iconName, CharSequence description, int color, int fill, int size, Runnable click) {
        ImageView v = icon(iconName, color, 24);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        v.setContentDescription(description);
        v.setTooltipText(description);
        v.setAccessibilityDelegate(BUTTON);
        v.setMinimumHeight(dp(size));
        v.setMinimumWidth(dp(size));
        v.setBackground(shape(fill, size / 2f));
        press(v, click);
        return v;
    }
    TextView button(CharSequence label, boolean primary, Runnable click) {
        return button(label, primary ? onAccent : onTint, primary ? accent : tint, click);
    }
    /** Off is a color of its own, never the same button made transparent. */
    private static ColorStateList unless(int off, int on) {
        return new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}}, new int[]{off, on});
    }
    TextView button(int label, boolean primary, Runnable click) { return button(a.getText(label), primary, click); }
    TextView button(CharSequence label, int color, int fill, Runnable click) {
        TextView v = text(label, 16, true, color);
        v.setTextColor(unless(muted, color));
        v.setAccessibilityDelegate(BUTTON);
        GradientDrawable back = shape(fill, 28);
        if (Color.alpha(fill) > 0) back.setColor(unless(high, fill));
        v.setBackground(back);
        pad(v, 20, 14, 20, 14);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(56));
        press(v, click);
        return v;
    }
    TextView plain(CharSequence label, Runnable click) {
        TextView t = text(label, 14, true, accent);
        t.setAccessibilityDelegate(BUTTON);
        t.setBackground(shape(0, 24));
        t.setMinHeight(dp(48));
        pad(t, 14, 2, 14, 2);
        t.setGravity(Gravity.CENTER);
        press(t, click);
        return t;
    }
    TextView plain(int label, Runnable click) { return plain(a.getText(label), click); }
    /** Cursor, handles and marked text of a field, in the color the person chose and not in the one of the theme file. */
    void caret(EditText v) {
        GradientDrawable line = shape(accent, 1);
        line.setSize(dp(2), 0);
        v.setTextCursorDrawable(line);
        for (Drawable d : new Drawable[]{v.getTextSelectHandle(), v.getTextSelectHandleLeft(), v.getTextSelectHandleRight()}) if (d != null) d.mutate().setTint(accent);
        v.setHighlightColor(alpha(accent, .3f));
    }

    /** The one way a choice looks chosen: tint, 600 and a tick. The tint alone is too close to the page. */
    void chosen(View v, boolean on) { chosen(v, on, surface); }
    /** off is the fill of the same thing when it is not chosen. The corners stay as they are. A group has its tick from the caller. */
    void chosen(View v, boolean on, int off) {
        GradientDrawable back = solid(v.getBackground());
        if (back != null) back.setColor(on ? tint : off);
        else v.setBackground(shape(on ? tint : off, 20));
        v.setSelected(on);
        words(v, on, v instanceof TextView);
        if (!(v instanceof TextView)) return;
        TextView t = (TextView) v;
        Drawable[] d = t.getCompoundDrawablesRelative();
        // An icon that is already there does the work of the tick.
        if (d[0] != null && !(d[0] instanceof RivaIcon && ((RivaIcon) d[0]).is("tick"))) return;
        t.setCompoundDrawablesRelative(on ? pict("tick", onTint, 16) : null, d[1], d[2], d[3]);
        t.setCompoundDrawablePadding(dp(6));
    }
    private void words(View v, boolean on, boolean weigh) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            int now = t.getCurrentTextColor();
            if (weigh) t.setTypeface(on ? heavy : regular);
            if (weigh || now == ink || now == onTint) t.setTextColor(on ? onTint : ink);
        } else if (v instanceof ViewGroup)
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) words(((ViewGroup) v).getChildAt(i), on, false);
    }

    void press(View v, Runnable click) { press(v, null, click); }
    private void press(View v, Toggle toggle, Runnable click) {
        Drawable back = v.getBackground();
        fx.feedback(v, back, toggle);
        v.setFocusable(true);
        v.setOnClickListener(t -> {
            int effect = HapticFeedbackConstants.VIRTUAL_KEY;
            if (toggle != null && Build.VERSION.SDK_INT >= 34)
                effect = toggle.on ? HapticFeedbackConstants.TOGGLE_OFF : HapticFeedbackConstants.TOGGLE_ON;
            buzz(t, effect);
            click.run();
        });
    }
    void buzz(View v, int effect) { if (haptic) v.performHapticFeedback(effect); }
    /** The file has landed. */
    void buzzDone(View v) {
        buzz(v, Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.LONG_PRESS);
    }

    static final View.AccessibilityDelegate BUTTON = new View.AccessibilityDelegate() {
        @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo node) {
            super.onInitializeAccessibilityNodeInfo(host, node);
            node.setClassName(Button.class.getName());
        }
    };

    /** Rows of one subject. Large corners outside, small ones between neighbours. */
    LinearLayout group(View... rows) {
        LinearLayout box = col();
        for (View row : rows) if (row != null) box.addView(row, M, W);
        regroup(box);
        return box;
    }
    /** Call again after adding, hiding or removing rows. */
    void regroup(LinearLayout box) {
        int first = -1, last = -1;
        for (int i = 0; i < box.getChildCount(); i++) if (box.getChildAt(i).getVisibility() != View.GONE) {
            if (first < 0) first = i;
            last = i;
        }
        for (int i = 0; i < box.getChildCount(); i++) {
            View row = box.getChildAt(i);
            Drawable old = row.getBackground();
            int fill = old instanceof GradientDrawable && ((GradientDrawable) old).getColor() != null
                    ? ((GradientDrawable) old).getColor().getDefaultColor() : surface;
            Drawable next = shape(fill, i == first ? 28 : 4, i == last ? 28 : 4);
            row.setBackground(next);
            row.setClipToOutline(true);
            if (row.isClickable()) fx.feedback(row, next, null);
            ((LinearLayout.LayoutParams) row.getLayoutParams()).topMargin = i == first || first < 0 ? 0 : dp(4);
        }
    }

    /** trailing null draws an arrow, a Toggle turns the whole row into a switch. The words are always three children:
     * title, space, detail. Without a detail the last two are hidden, and a page can still fill them in. form is no longer drawn. */
    LinearLayout setting(String icon, Forms.Kind form, CharSequence label, CharSequence desc, View trailing, Runnable click) {
        LinearLayout box = row();
        box.setBackground(shape(surface, 28));
        pad(box, 16, 12, 16, 12);
        boolean more = desc != null && desc.length() > 0;
        box.setMinimumHeight(dp(more ? 72 : 56));
        if (icon != null && !tight()) {
            add(box, icon(icon, ink, 24), 40, 40);
            gap(box, 12);
        }
        LinearLayout words = col();
        flex(box, words);
        add(words, row(label));
        gap(words, 4);
        TextView detail = body(more ? desc : "");
        add(words, detail);
        if (!more) for (int i = 1; i < 3; i++) words.getChildAt(i).setVisibility(View.GONE);
        gap(box, 12);
        if (trailing != null) add(box, trailing, W, W);
        else add(box, icon("next", muted, 18), 18, 18);
        box.setScreenReaderFocusable(true);
        if (trailing instanceof Toggle) bindSwitch(box, (Toggle) trailing, click);
        else {
            box.setAccessibilityDelegate(BUTTON);
            press(box, click);
        }
        return box;
    }

    void bindSwitch(View v, Toggle t, Runnable click) {
        v.setScreenReaderFocusable(true);
        press(v, t, click);
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo node) {
                super.onInitializeAccessibilityNodeInfo(host, node);
                node.setClassName("android.widget.Switch");
                node.setCheckable(true);
                node.setChecked(t.on);
            }
        });
    }

    final class Toggle extends View {
        boolean on;
        private float progress, pressure;
        private ValueAnimator anim;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path check = new Path();

        Toggle(boolean value) {
            super(a);
            on = value;
            progress = on ? 1 : 0;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(dp(54), dp(34)); }
        void set(boolean value) {
            on = value;
            if (anim != null) anim.cancel();
            float start = progress, delta = (on ? 1 : 0) - start;
            if (!fx.enabled() || delta == 0) { progress = on ? 1 : 0; invalidate(); return; }
            anim = ValueAnimator.ofFloat(0, 1);
            anim.addUpdateListener(v -> { progress = start + delta * (float) v.getAnimatedValue(); invalidate(); });
            anim.setInterpolator(Motion.QUICK);
            anim.setDuration(Motion.QUICK.millis);
            anim.start();
        }
        void pressure(float value) { pressure = value; invalidate(); }
        @Override protected void onDetachedFromWindow() {
            if (anim != null) anim.cancel();
            pressure = 0;
            progress = on ? 1 : 0;
            super.onDetachedFromWindow();
        }
        @Override protected void onDraw(Canvas c) {
            c.scale(density, density);
            c.translate(1, 1);
            float t = Math.max(0, Math.min(1, progress));
            p.setStyle(Paint.Style.FILL);
            p.setColor(mix(high, accent, t));
            c.drawRoundRect(0, 0, 52, 32, 16, 16, p);
            if (t < 1) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2);
                p.setColor(mix(outline, accent, t));
                c.drawRoundRect(1, 1, 51, 31, 15, 15, p);
                p.setStyle(Paint.Style.FILL);
            }
            p.setColor(mix(outline, onAccent, t));
            float travel = getLayoutDirection() == LAYOUT_DIRECTION_RTL ? 1 - progress : progress;
            // The thumb leads, stretches in the middle and overshoots slightly at the far end.
            float arc = 4 * t * (1 - t);
            float x = 16 + 20 * travel, radius = 8 + 4 * t + pressure * 1.6f, stretch = 3.4f * arc;
            c.drawRoundRect(x - radius - stretch, 16 - radius, x + radius + stretch, 16 + radius, radius, radius, p);
            if (t <= .4f) return;
            float f = (t - .4f) / .6f, one = Math.min(1, f / .36f), two = Math.max(0, (f - .36f) / .64f);
            p.setColor(accent);
            p.setAlpha(Math.round(255 * one));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.2f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            check.rewind();
            check.moveTo(x - 4.6f, 16.1f);
            check.lineTo(x - 4.6f + 3.2f * one, 16.1f + 3.2f * one);
            if (two > 0) check.lineTo(x - 1.4f + 6.2f * two, 19.3f - 6.8f * two);
            c.drawPath(check, p);
        }
    }
}
