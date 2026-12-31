package io.github.hoffo1987.riva;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Theme, type and the small set of controls every screen is made of. One instance per theme. */
final class Ui {
    static final int M = MATCH_PARENT, W = WRAP_CONTENT;
    static final int[] DAY = {0xff5047c6, 0xff086e67, 0xffac414c, 0xff3d60b4};
    static final int[] NIGHT = {0xffc2baff, 0xff79ded2, 0xffffb3b8, 0xffadc7ff};
    /** Follows the wallpaper. Offered from Android 12. */
    static final int DYNAMIC = 4;
    static final int[] NAMES = {R.string.palette_iris, R.string.palette_laguna,
            R.string.palette_corallo, R.string.palette_oceano, R.string.palette_dynamic};

    final Activity a;
    final Motion fx;
    final Typeface regular, heavy;
    /** bg is the page, low a quiet block on it, surface a card, high a raised or pressed block. */
    final int bg, low, surface, high, ink, muted, accent, tint, onAccent, onTint, line, outline, subtle, error, errorTint;
    /** Sail orange, only for things that move or have just arrived. */
    final int sun, sunTint;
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
        int wanted = Math.max(0, Math.min(DYNAMIC, p.getInt("palette", 0)));
        palette = wanted == DYNAMIC && Build.VERSION.SDK_INT < 31 ? 0 : wanted;
        dark = mode == 2 || mode == 0 &&
                (cfg.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        motion = p.getBoolean("motion", true) && ValueAnimator.areAnimatorsEnabled();
        haptic = p.getBoolean("haptic", true);
        density = a.getResources().getDisplayMetrics().density;
        fontScale = cfg.fontScale;
        if (dm == null) {
            dm = Typeface.createFromAsset(a.getAssets(), "DMSans_400Regular.ttf");
            dmBold = Typeface.createFromAsset(a.getAssets(), "DMSans_700Bold.ttf");
        }
        regular = dm;
        heavy = dmBold;
        accent = color(palette);
        // The selected color runs through every neutral, so a palette changes the room and not just the buttons.
        bg = dark ? mix(0xff0d1020, accent, .032f) : mix(0xfff2f3fa, accent, .05f);
        low = dark ? mix(0xff13172a, accent, .045f) : mix(0xfff9f9fd, accent, .028f);
        surface = dark ? mix(0xff1a1f35, accent, .05f) : Color.WHITE;
        high = dark ? mix(0xff262c47, accent, .075f) : mix(0xffe6e8f4, accent, .085f);
        ink = mix(dark ? 0xfff8f8ff : 0xff13162a, accent, .05f);
        muted = mix(dark ? 0xffbbc0d3 : 0xff565c72, accent, .06f);
        line = mix(surface, ink, dark ? .14f : .12f);
        outline = mix(surface, ink, dark ? .46f : .52f);
        subtle = mix(surface, ink, dark ? .07f : .055f);
        tint = mix(surface, accent, dark ? .19f : .13f);
        onAccent = dark ? 0xff161a33 : Color.WHITE;
        onTint = dark ? mix(accent, Color.WHITE, .35f) : mix(accent, 0xff0c1030, .38f);
        error = dark ? 0xffffb2ab : 0xffae3436;
        errorTint = mix(surface, error, dark ? .18f : .1f);
        sun = dark ? 0xffffb27c : 0xffd4572a;
        sunTint = mix(surface, dark ? 0xffff9a5c : 0xffff8a4c, dark ? .2f : .17f);
        fx = new Motion(this);
    }

    /** Accent of a palette in the current light or dark mode. */
    int color(int which) {
        if (which == DYNAMIC && Build.VERSION.SDK_INT >= 31)
            return a.getColor(dark ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600);
        return (dark ? NIGHT : DAY)[Math.min(which, DAY.length - 1)];
    }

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

    // Type. One family, five sizes: 34 page, 22 section or panel, 16 row, 14 body, 12.5 label.

    TextView text(CharSequence s, float sp, boolean bold, int color) {
        TextView t = new Digits(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTypeface(bold ? heavy : regular);
        t.setLetterSpacing(sp >= 30 ? -.045f : sp >= 20 ? -.034f : bold ? -.012f : 0f);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, sp >= 20 ? 1.04f : 1.14f);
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
        return !pale || line == Color.WHITE ? line : dark || palette == DYNAMIC ? accent : NIGHT[palette];
    }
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
    /** An icon on one of the sea shapes. */
    ImageView badge(String name, Forms.Kind form, int fill, int color, int size) {
        ImageView v = icon(name, color, Math.round(size * .5f));
        v.setBackground(new Forms.Fill(form, fill, true));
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
        v.setBackground(new Forms.Fill(mark.form, mark.ground, true));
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
        ImageView v = icon(iconName, color, 23);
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
    TextView button(int label, boolean primary, Runnable click) { return button(a.getText(label), primary, click); }
    TextView button(CharSequence label, int color, int fill, Runnable click) {
        TextView v = text(label, 15.5f, true, color);
        v.setAccessibilityDelegate(BUTTON);
        v.setBackground(shape(fill, 28));
        pad(v, 20, 14, 20, 14);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(56));
        press(v, click);
        return v;
    }
    TextView plain(CharSequence label, Runnable click) {
        TextView t = text(label, 14.5f, true, accent);
        t.setAccessibilityDelegate(BUTTON);
        t.setBackground(shape(0, 24));
        t.setMinHeight(dp(48));
        pad(t, 14, 2, 14, 2);
        t.setGravity(Gravity.CENTER);
        press(t, click);
        return t;
    }
    TextView plain(int label, Runnable click) { return plain(a.getText(label), click); }
    /** A filter. The chosen one fills up and squares its corners. */
    TextView chip(CharSequence label, boolean on, Runnable click) {
        TextView t = one(label, 14, true, on ? onAccent : ink);
        t.setBackground(shape(on ? accent : surface, on ? 14 : 22));
        t.setMinHeight(dp(44));
        pad(t, 16, 4, 16, 4);
        t.setGravity(Gravity.CENTER);
        t.setSelected(on);
        t.setAccessibilityDelegate(BUTTON);
        press(t, click);
        return t;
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
            Drawable next = shape(fill, i == first ? 28 : 6, i == last ? 28 : 6);
            row.setBackground(next);
            row.setClipToOutline(true);
            if (row.isClickable()) fx.feedback(row, next, null);
            ((LinearLayout.LayoutParams) row.getLayoutParams()).topMargin = i == first || first < 0 ? 0 : dp(3);
        }
    }

    /** trailing null draws an arrow, a Toggle turns the whole row into a switch. */
    LinearLayout setting(String icon, Forms.Kind form, CharSequence label, CharSequence desc, View trailing, Runnable click) {
        LinearLayout box = row();
        box.setBackground(shape(surface, 28));
        pad(box, 16, 14, 16, 14);
        box.setMinimumHeight(dp(72));
        if (icon != null && !tight()) {
            add(box, badge(icon, form, tint, onTint, 44), 44, 44);
            gap(box, 15);
        }
        LinearLayout words = col();
        flex(box, words);
        add(words, text(label, 16, true, ink));
        if (desc != null && desc.length() > 0) {
            gap(words, 3);
            add(words, text(desc, 13.5f, false, muted));
        }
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
