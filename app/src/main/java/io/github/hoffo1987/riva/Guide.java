package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** How Riva works, and what it does with data, each step next to the control it talks about. */
final class Guide {
    private final MainActivity a;
    private final Ui u;
    /** The demonstration that is running. */
    private final Scene[] turn = {null};

    private Guide(MainActivity a) {
        this.a = a;
        u = a.ui;
    }

    static void open(MainActivity a) { new Page(a, R.string.guide_title, into -> new Guide(a).steps(into)).open(); }
    static void privacy(MainActivity a) { new Page(a, R.string.privacy_title, into -> new Guide(a).promises(into)).open(); }

    // Steps

    private void steps(LinearLayout into) {
        LinearLayout first = u.col(), second = first;
        if (u.widthDp() / u.fontScale < 700) u.add(into, first);
        else {
            second = u.col();
            LinearLayout both = u.row();
            both.setGravity(Gravity.TOP);
            u.flex(both, first);
            u.gap(both, 24);
            u.flex(both, second);
            u.add(into, both);
        }
        step(first, Lesson.share(u, app()), R.string.guide_share, R.string.guide_share_more, null);
        step(second, Lesson.paste(u, app()), R.string.guide_paste, R.string.guide_paste_more, null);
        step(first, Lesson.slides(u, app()), R.string.guide_slides, R.string.guide_slides_more, null);
        step(second, Lesson.files(u, app()), R.string.guide_files, R.string.guide_files_more, null);
        if (first.getChildCount() > 0) u.gap(first, 34);
        u.add(first, u.title(R.string.guide_cannot, 22));
        u.gap(first, 14);
        u.add(first, u.group(line(Scene.Kind.CLOSED, R.string.guide_private, R.string.guide_private_more),
                line(Scene.Kind.GONE, R.string.guide_expired, R.string.guide_expired_more),
                line(Scene.Kind.RIGHTS, R.string.guide_music, R.string.guide_music_more)));
        u.gap(first, 16);
        PowerManager power = a.getSystemService(PowerManager.class);
        boolean free = power.isIgnoringBatteryOptimizations(a.getPackageName());
        boolean held = a.getSystemService(ActivityManager.class).isBackgroundRestricted();
        TextView open = u.button(R.string.guide_battery_open, false, () -> {
            try {
                a.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", a.getPackageName(), null)));
            } catch (RuntimeException none) { a.snack(R.string.settings_no_page); }
        });
        step(second, Lesson.battery(u, app(), a.getString(R.string.guide_battery_free_name), a.getString(R.string.guide_battery_saver_name)), R.string.guide_battery, held ? R.string.guide_battery_held
                : free ? R.string.guide_battery_free : R.string.guide_battery_more, free ? null : open);
        step(second, Coast.of(u, Scene.Kind.HARBOR), R.string.privacy_title, R.string.privacy_lead,
                u.button(R.string.scene_privacy_open, false, () -> privacy(a)));
    }

    private Drawable app() { return a.getApplicationInfo().loadIcon(a.getPackageManager()); }

    /** The demonstration above, the words below, as two pieces of one thing. */
    private void step(LinearLayout into, Vista art, int title, int more, View action) {
        if (into.getChildCount() > 0) u.gap(into, 18);
        Scene scene = new Scene(u, art, 0).turns(turn);
        LinearLayout words = u.col();
        words.setBackground(u.shape(u.surface, 28));
        u.pad(words, 20, 17, 20, 19);
        u.add(words, u.text(title, 16, true, u.ink));
        u.gap(words, 5);
        u.add(words, u.text(more, 14.5f, false, u.muted));
        if (action != null) {
            u.gap(words, 14);
            u.add(words, action);
        } else words.setScreenReaderFocusable(true);
        u.add(into, u.group(scene, words));
        scene.corners(28, 6);
    }
    private View line(Scene.Kind kind, int title, int more) { return line(Scene.small(u, kind, 64), 64, title, more); }
    private View line(String icon, Forms.Kind form, int title, int more) {
        return line(u.badge(icon, form, u.tint, u.onTint, 44), 44, title, more);
    }
    private View line(View art, int size, int title, int more) {
        LinearLayout r = u.row();
        r.setBackground(u.shape(u.surface, 28));
        u.pad(r, 16, 16, 18, 16);
        if (!u.tight()) {
            r.setGravity(Gravity.TOP);
            u.add(r, art, size, size);
            u.gap(r, 15);
        }
        LinearLayout w = u.col();
        u.add(w, u.text(title, 16, true, u.ink));
        u.gap(w, 4);
        u.add(w, u.text(more, 14, false, u.muted));
        u.flex(r, w);
        r.setScreenReaderFocusable(true);
        return r;
    }

    // Privacy

    private void promises(LinearLayout into) {
        u.add(into, Scene.of(u, Scene.Kind.HARBOR), u.wide() ? 560 : Ui.M, Ui.W);
        u.gap(into, 22);
        TextView lead = u.text(R.string.privacy_lead, 22, true, u.ink);
        lead.setLineSpacing(0, 1.12f);
        u.add(into, lead);
        part(into, R.string.privacy_phone, line("folder", Forms.Kind.PEBBLE, R.string.privacy_files, R.string.privacy_files_more),
                line("bookmark", Forms.Kind.SHELL, R.string.privacy_memory, R.string.privacy_memory_more),
                line("paste", Forms.Kind.HELM, R.string.privacy_clip, R.string.privacy_clip_more));
        part(into, R.string.privacy_net, line("link", Forms.Kind.SUN, R.string.privacy_sites, R.string.privacy_sites_more),
                line("language", Forms.Kind.BUOY, R.string.privacy_browser, R.string.privacy_browser_more),
                line("refresh", Forms.Kind.HELM, R.string.privacy_reader, R.string.privacy_reader_more));
        part(into, R.string.privacy_never, line("person", Forms.Kind.SHELL, R.string.privacy_account, R.string.privacy_account_more),
                line("photo", Forms.Kind.PEBBLE, R.string.privacy_gallery, R.string.privacy_gallery_more));
    }
    private void part(LinearLayout into, int title, View... lines) {
        u.gap(into, 34);
        u.add(into, u.title(title, 22));
        u.gap(into, 14);
        u.add(into, u.group(lines));
    }

    /** A full-screen page over the tabs: back, a large title, content that scrolls. */
    @SuppressLint("ViewConstructor")
    static final class Page extends FrameLayout implements MainActivity.Cover, Back.Step {
        interface Content { void fill(LinearLayout into); }

        private final MainActivity a;
        private final int title;
        private final Content content;
        private Ui u;
        private ScrollView scroll;
        private LinearLayout body;
        private FrameLayout bar;
        private float round;
        private boolean closing;

        Page(MainActivity a, int title, Content content) {
            super(a);
            this.a = a;
            this.title = title;
            this.content = content;
            setClickable(true);
            setAccessibilityPaneTitle(a.getText(title));
            setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), round); }
            });
            make();
        }

        private void make() {
            int y = scroll == null ? 0 : scroll.getScrollY();
            u = a.ui;
            removeAllViews();
            setBackgroundColor(u.bg);
            scroll = new ScrollView(a);
            scroll.setVerticalScrollBarEnabled(false);
            body = u.col();
            scroll.addView(body, Ui.M, Ui.W);
            addView(scroll);
            TextView large = u.title(title, 34);
            u.add(body, large);
            u.gap(body, 20);
            content.fill(body);
            bar = new FrameLayout(a);
            bar.setBackgroundColor(Ui.alpha(u.bg, 0));
            TextView small = u.one(a.getText(title), 16, true, u.ink);
            small.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            small.setAlpha(0);
            LayoutParams p = u.frame(Ui.M, Ui.W, Gravity.CENTER_VERTICAL);
            p.setMarginStart(u.dp(u.margin() + 44));
            p.setMarginEnd(u.dp(u.margin()));
            bar.addView(small, p);
            ImageView back = u.action("back", R.string.guide_back, this::back);
            p = u.frame(48, 48, Gravity.CENTER_VERTICAL | Gravity.START);
            // The arrow, not its touch area, lines up with the title.
            p.setMarginStart(u.dp(u.margin() - 12));
            bar.addView(back, p);
            addView(bar, u.frame(Ui.M, Ui.W, Gravity.TOP));
            scroll.setOnScrollChangeListener((v, x, now, ox, oy) -> {
                float f = Math.max(0, Math.min(1, (now - u.dp(18)) / (float) u.dp(30)));
                small.setAlpha(f);
                bar.setBackgroundColor(Ui.alpha(u.bg, f));
            });
            place();
            if (y > 0) scroll.post(() -> scroll.scrollTo(0, y));
        }
        private void place() {
            int side = u.dp(u.margin()), room = u.dp(u.widthDp()) - a.bars.left - a.bars.right - side * 2;
            int spare = Math.max(0, (room - u.dp(960)) / 2);
            bar.setPadding(a.bars.left + spare, a.bars.top + u.dp(4), a.bars.right + spare, u.dp(4));
            body.setPadding(a.bars.left + side + spare, a.bars.top + u.dp(62), a.bars.right + side + spare, a.bars.bottom + u.dp(28));
        }
        @Override public WindowInsets onApplyWindowInsets(WindowInsets insets) {
            // The activity has measured the bars just before handing this down.
            place();
            return super.onApplyWindowInsets(insets);
        }
        @Override protected void onConfigurationChanged(Configuration c) {
            super.onConfigurationChanged(c);
            // By then the activity has the new theme.
            post(() -> {
                if (closing || a.ui == u) return;
                make();
                below(a, this, false);
            });
        }

        private int toEnd() { return getLayoutDirection() == LAYOUT_DIRECTION_RTL ? -1 : 1; }

        void open() {
            a.cover(this);
            a.back.push(this);
            below(a, this, false);
            if (!u.fx.enabled()) return;
            setAlpha(0);
            setTranslationX(u.dp(64) * toEnd());
            u.fx.move(this, Motion.SOFT).translationX(0).alpha(1).start();
        }
        @Override public void back() {
            if (closing) return;
            closing = true;
            a.back.remove(this);
            below(a, this, true);
            u.fx.leave(this, getTranslationX() + u.dp(72) * toEnd(), 0, () -> a.uncover(this));
        }
        @Override public void progress(float amount, boolean left) {
            if (closing || !u.fx.enabled()) return;
            animate().cancel();
            setAlpha(1);
            round(u.dp(32) * Math.min(1, amount * 3));
            setScaleX(1 - .1f * amount);
            setScaleY(1 - .1f * amount);
            setTranslationX((left ? 1 : -1) * u.dp(20) * amount);
        }
        @Override public void cancel() {
            u.fx.move(this, Motion.QUICK).translationX(0).scaleX(1).scaleY(1)
                    .setListener(u.fx.once(this, () -> round(0))).start();
        }
        private void round(float value) {
            round = value;
            setClipToOutline(value > 0);
            invalidateOutline();
        }
    }

    /** Screen readers and the keyboard must not reach the pages under a full-screen view. */
    static void below(MainActivity a, View cover, boolean reachable) {
        // A change of theme makes a new dock, which does not know it is covered.
        if (!reachable) a.dock.hide(true);
        // Otherwise the focus of the page that closes would fall on the link field of Home.
        View focus = reachable ? cover.findFocus() : null;
        if (focus != null) focus.clearFocus();
        for (int i = 0; i < a.root.getChildCount(); i++) {
            View v = a.root.getChildAt(i);
            if (v == cover) break;
            reach(v, reachable);
        }
    }
    static void reach(View v, boolean free) {
        v.setImportantForAccessibility(free ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if (v instanceof ViewGroup) ((ViewGroup) v).setDescendantFocusability(free ? ViewGroup.FOCUS_BEFORE_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    }
}
