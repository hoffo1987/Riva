package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

/**
 * Floating navigation. Three tabs with their names, the paste button beside them, and a strip above for what is
 * happening now. On a phone held sideways, and from 840 dp of width, it stands on the edge where reading starts.
 */
@SuppressLint("ViewConstructor")
final class Dock extends FrameLayout {
    interface Host {
        void go(int tab);
        void paste();
        void arrivals();
    }

    private static final int[] LABEL = {R.string.tab_home, R.string.tab_archive, R.string.tab_settings};
    private static final String[] SYMBOL = {"home", "folder", "settings"};
    /** In dp: between the shell and its tabs, between shell and button, from there to the system bar, the slope of the fade. */
    private static final int INNER = 4, GAP = 8, FOOT = 10, RAMP = 40;
    private static final int ICON = 24, LINE = 2, ROUND = 24;
    /** Left and right of a name together: what is wanted, what is enough, and what is asked before the names go. */
    private static final int AIR = 20, FAIR = 12, TIGHT = 8;

    private final Ui u;
    private final Host host;
    /** rail is upright with the room of a large screen around it. */
    private final boolean upright, rail;
    /** The names are all there or all hidden: one bare icon among words would look like a mistake. Hidden only on a very narrow bar. */
    private final boolean named;
    /** One tab, and how far the shell is from the edge. In pixels. */
    private final int cell, tall, edge;
    private final TextPaint calm, bold;
    private final View fade;
    private final LinearLayout column, bar;
    private final FrameLayout berth, shell;
    /** Holds the strip where there is no bar at the bottom to stand on. */
    private final FrameLayout raft;
    /** Tools for a selection. Their panel grows out of the paste button and goes back into it. */
    private final FrameLayout kit;
    private final Hull hull;
    private final Pill pill;
    final Quay paste;
    private final LinearLayout strip;
    private final TextView stripText;
    private final TextView stripAction;
    private final Tide tide;
    private View context;
    private boolean arriving;
    private final Swell sunk, tooled;

    /** From this width the dock is a rail: a bar for thumbs in the middle of a large screen is far from every hand. */
    static boolean upright(Ui u) { return u.landscape() || u.widthDp() >= 840; }

    /** What a bar can share between its cells and the paste button. */
    private static int free(Ui u) { return u.dp(u.widthDp()) - u.dp(2 * 12 + 2 * INNER + GAP); }
    private static float widest(TextPaint p, Ui u) {
        float widest = 0;
        for (int name : LABEL) widest = Math.max(widest, p.measureText(u.a.getString(name)));
        return widest;
    }
    /**
     * Size of the words in the dock, in pixels. They follow the size of text up to 1.3, and in a bar they come back towards
     * 12 as long as they do not fit: a small name says more than none.
     */
    static float type(Ui u) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(u.heavy);
        float size = 12 * u.density * Math.min(1.3f, u.fontScale);
        for (; ; size -= u.density / 4) {
            p.setTextSize(size);
            if (upright(u) || size <= 12 * u.density) return size;
            float word = p.measureText(u.a.getString(R.string.paste)) + u.dp(FAIR);
            if (3 * (widest(p, u) + u.dp(FAIR)) + Math.max(u.dp(56 + 2 * INNER), word) <= free(u)) return size;
        }
    }

    Dock(Ui u, Host host) {
        super(u.a);
        this.u = u;
        this.host = host;
        upright = upright(u);
        rail = upright && !u.landscape();
        edge = u.dp(rail ? 24 : 12);
        calm = pen(u.regular, u.muted);
        bold = pen(u.heavy, u.onTint);
        float widest = widest(bold, u);
        String word = u.a.getString(R.string.paste);
        // Every tab is as wide as the others, whatever is chosen: the thumb learns where they are. A bar shares the width
        // of the screen between four words and the air around them, a rail has all it asks for.
        int least = u.dp(56 + 2 * INNER), free = free(u);
        float air = Math.max(u.dp(TIGHT), Math.min(u.dp(AIR), (free - 3 * widest - bold.measureText(word)) / 4));
        int asked = Math.max(least, (int) Math.ceil(bold.measureText(word) + air)), line = (int) Math.ceil(bold.getFontSpacing());
        named = upright || 3 * (widest + u.dp(TIGHT)) + asked <= free;
        int button = named && !upright ? asked : least;
        cell = upright ? Math.max(u.dp(64), (int) Math.ceil(widest) + u.dp(AIR)) : named ? Math.min(Math.max(u.dp(88), (int) Math.ceil(widest) + u.dp(AIR)), (free - button) / 3)
                : Math.max(u.dp(48), Math.min(u.dp(72), (free - button) / 3));
        tall = named ? Math.max(u.dp(56), u.dp(ICON + LINE + 12) + line) : u.dp(56);

        setClipChildren(false);
        setClipToPadding(false);
        if (!upright) {
            // The page ends halfway up the bar: under it there is only its color, and above it a slope.
            fade = new View(u.a);
            addView(fade, u.frame(Ui.M, 0, Gravity.BOTTOM));
        } else fade = null;
        column = u.col();
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        addView(column, u.frame(Ui.W, Ui.W, upright ? Gravity.CENTER_VERTICAL | Gravity.START : Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));

        strip = u.row();
        strip.setBackground(u.shape(u.surface, 24));
        u.raise(strip);
        strip.setMinimumHeight(u.dp(48));
        u.pad(strip, 20, 0, 6, 0);
        stripText = u.one("", 14, true, u.ink);
        tide = new Tide(u, false);
        tide.colors(u.accent, u.high);
        // Large text gives way to the button, not the other way round.
        strip.addView(stripText, new LinearLayout.LayoutParams(Ui.W, Ui.W, 1));
        u.gap(strip, 12);
        u.add(strip, tide, 72, Ui.W);
        stripAction = u.plain("", null == host ? () -> {} : host::arrivals);
        strip.addView(stripAction, Ui.W, Ui.W);
        strip.setVisibility(GONE);
        if (rail) {
            raft = new FrameLayout(u.a);
            raft.setClipChildren(false);
            raft.setClipToPadding(false);
            raft.addView(strip, u.frame(Ui.W, Ui.W, Gravity.CENTER_HORIZONTAL));
            addView(raft, u.frame(Ui.M, Ui.W, Gravity.BOTTOM));
        } else raft = null;
        if (!upright) {
            u.add(column, strip, Ui.W, Ui.W);
            ((LinearLayout.LayoutParams) strip.getLayoutParams()).bottomMargin = u.dp(GAP);
        }

        berth = new FrameLayout(u.a);
        berth.setClipChildren(false);
        berth.setClipToPadding(false);
        column.addView(berth, Ui.W, Ui.W);
        bar = upright ? u.col() : u.row();
        bar.setGravity(Gravity.CENTER);
        bar.setClipChildren(false);
        bar.setClipToPadding(false);
        berth.addView(bar, u.frame(Ui.W, Ui.W, Gravity.CENTER));
        shell = new FrameLayout(u.a);
        shell.setBackground(u.shape(u.surface, ROUND + INNER));
        u.raise(shell);
        pill = new Pill();
        shell.addView(pill, Ui.W, Ui.W);
        paste = new Quay(u, named ? word : null, ICON, LINE);
        paste.setContentDescription(u.a.getText(R.string.paste_and_save));
        paste.setTooltipText(u.a.getText(R.string.paste_and_save));
        paste.setAccessibilityDelegate(Ui.BUTTON);
        u.press(paste, host::paste);
        u.raise(paste);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(upright ? cell + u.dp(2 * INNER) : button, upright ? button : tall + u.dp(2 * INNER));
        // On a large screen the button comes first, where the eye starts. On a phone it stays near the thumb.
        if (rail) {
            bar.addView(paste, at);
            u.gap(bar, GAP);
            bar.addView(shell, Ui.W, Ui.W);
        } else {
            bar.addView(shell, Ui.W, Ui.W);
            u.gap(bar, GAP);
            bar.addView(paste, at);
        }
        kit = new FrameLayout(u.a);
        hull = new Hull();
        kit.setBackground(hull);
        u.raise(kit);
        kit.setClickable(true);
        kit.setVisibility(GONE);
        berth.addView(kit, u.frame(Ui.W, Ui.W, Gravity.CENTER));

        sunk = new Swell(u.fx, 0, .84, 380, .002f, this::sink);
        tooled = new Swell(u.fx, 0, .86, 460, .002f, this::unfold);
    }
    private TextPaint pen(android.graphics.Typeface face, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(face);
        p.setTextSize(type(u));
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(color);
        return p;
    }

    /** Where it goes over the pages. */
    LayoutParams seat() { return u.frame(upright && !rail ? Ui.W : Ui.M, upright ? Ui.M : Ui.W, upright ? Gravity.START : Gravity.BOTTOM); }

    void insets(Rect r) {
        boolean rtl = u.a.getResources().getConfiguration().getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        if (upright) {
            column.setPadding(rtl ? 0 : r.left + edge, r.top, rtl ? r.right + edge : 0, r.bottom);
            if (raft != null) raft.setPadding(r.left + (rtl ? 0 : reach()) + edge, u.dp(24), r.right + (rtl ? reach() : 0) + edge, r.bottom + u.dp(16));
            return;
        }
        int foot = Math.max(r.bottom, u.dp(6)) + u.dp(FOOT), solid = foot + u.dp(INNER) + tall / 2;
        column.setPadding(r.left + edge, u.dp(24), r.right + edge, foot);
        fade.setBackground(new Haze(u.bg, solid, u.dp(RAMP), true));
        fade.getLayoutParams().height = solid + u.dp(RAMP);
        fade.requestLayout();
    }
    /** Space pages must leave free, without system bars: below them, or beside them when upright. */
    int reach() { return upright ? edge + cell + u.dp(2 * INNER) : tall + u.dp(2 * INNER + FOOT + 14); }
    boolean upright() { return upright; }
    /** How far above the system bar something can float without covering the dock. */
    int over() {
        int strips = shown ? u.dp(48 + GAP) : 0;
        return getVisibility() != VISIBLE || hidden ? u.dp(16) : upright ? u.dp(16) + strips : reach() + strips;
    }

    /** The page color that hides what passes under a bar, whole for a stretch and then thinning out without a visible edge. */
    static final class Haze extends Drawable {
        private final Paint p = new Paint(Paint.DITHER_FLAG);
        private final int solid, ramp;
        private final boolean up;
        Haze(int color, int solid, int ramp, boolean up) {
            this.solid = solid;
            this.ramp = ramp;
            this.up = up;
            p.setColor(color);
            p.setShader(slope(color, ramp));
        }
        /** Under the clock: whole down to the last ramp pixels, however tall the view becomes. */
        Haze(int color, int ramp) { this(color, -1, ramp, false); }
        /** The page color thinning out downwards from the first line. */
        static Shader slope(int color, int ramp) {
            int n = 9;
            int[] tints = new int[n];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f);
                tints[i] = Ui.alpha(color, 1 - t * t * (3 - 2 * t));
            }
            return new LinearGradient(0, 0, 0, ramp, tints, null, Shader.TileMode.CLAMP);
        }
        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            int solid = this.solid < 0 ? b.height() - ramp : this.solid, save = c.save();
            // Above its first line the slope is the full color, so one fill does for both.
            if (up) { c.translate(b.left, b.bottom - solid); c.scale(1, -1); }
            else c.translate(b.left, b.top + solid);
            c.drawRect(0, -solid, b.width(), ramp, p);
            c.restoreToCount(save);
        }
        @Override public void setAlpha(int alpha) { p.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    void select(int tab, boolean animate) {
        pill.select(tab, animate);
    }
    /** The capsule leans towards a tab while the back gesture is still undecided. */
    void lean(int tab, float amount) { pill.lean(tab, amount); }

    /** Active downloads, shown on pages that do not list them. moving is false while they all wait, and reason says for what. */
    void arriving(int count, float progress, boolean show, boolean moving, CharSequence reason) {
        arriving = count > 0;
        paste.busy(arriving, progress);
        paste.still(arriving && !moving);
        if (upright && !rail) return;
        if (!show || count == 0) { strip(false); return; }
        String text = reason != null ? reason.toString() : getResources().getQuantityString(R.plurals.arriving, count, count);
        if (!text.contentEquals(stripText.getText())) stripText.setText(text);
        // A level says nothing while nothing can arrive.
        tide.setVisibility(u.tight() || reason != null ? GONE : VISIBLE);
        tide.still(!moving);
        tide.set(progress);
        stripAction.setText(R.string.see);
        u.press(stripAction, host::arrivals);
        strip(true);
    }
    /** The tick, when nothing moves any more and something that was moving is now saved. */
    void landed(List<Download> before, List<Download> now) {
        boolean one = false;
        for (Download d : now) {
            if (d.state.active()) return;
            if (d.state == Download.State.DONE) for (Download b : before) one |= b.id == d.id && b.state.active();
        }
        if (one) paste.landed();
    }

    /** A link is probably waiting in the clipboard. Its text has not been read. */
    void offer(boolean show) {
        if (arriving) return;
        if (upright && !rail) { paste.setActivated(show); return; }
        if (show) {
            stripText.setText(R.string.link_copied);
            tide.setVisibility(GONE);
            stripAction.setText(R.string.save);
            u.press(stripAction, host::paste);
        }
        strip(show);
    }

    private boolean wanted, shown;
    /** Out of the way while things are selected: invisible and still there, it would take the taps meant for the grid. */
    private void strip(boolean show) {
        wanted = show;
        show &= context == null;
        if (show == shown) return;
        shown = show;
        if (show) {
            boolean back = strip.getVisibility() == VISIBLE;
            strip.setVisibility(VISIBLE);
            if (!u.fx.enabled()) { rest(strip); return; }
            if (!back) {
                strip.setAlpha(0);
                strip.setTranslationY(u.dp(34));
                strip.setScaleX(.82f);
                strip.setScaleY(.82f);
            }
            u.fx.move(strip, Motion.QUICK).alpha(1).translationY(0).scaleX(1).scaleY(1).start();
        } else if (!u.fx.enabled() || !isLaidOut()) strip.setVisibility(GONE);
        else u.fx.move(strip, Motion.EFFECT).alpha(0).translationY(u.dp(26)).scaleX(.86f).scaleY(.86f)
                    .setListener(u.fx.once(strip, () -> { if (!shown) strip.setVisibility(GONE); })).start();
    }
    private static void rest(View v) {
        v.animate().cancel();
        v.setAlpha(1);
        v.setTranslationY(0);
        v.setScaleX(1);
        v.setScaleY(1);
    }

    /** Puts a toolbar in place of the tabs while things are selected. null brings the tabs back. */
    void context(View tools) {
        if (tools == context) return;
        context = tools;
        strip(wanted);
        if (tools != null) {
            kit.removeAllViews();
            kit.addView(tools, u.frame(Ui.W, Ui.W, Gravity.CENTER));
            kit.setVisibility(VISIBLE);
            unfold(tooled.value);
            tooled.to(1, tooled.velocity, () -> bar.setVisibility(INVISIBLE));
        } else {
            bar.setVisibility(VISIBLE);
            tooled.to(0, tooled.velocity, () -> {
                kit.setVisibility(GONE);
                kit.removeAllViews();
            });
        }
    }
    private void unfold(float t) {
        float on = Math.max(0, Math.min(1, t));
        shell.setAlpha(Math.max(0, 1 - 1.8f * on));
        shell.setScaleX(1 - .1f * on);
        shell.setScaleY(1 - .1f * on);
        // The panel covers the button before the button goes.
        paste.setAlpha(on > .12f ? 0 : 1);
        for (int i = 0; i < kit.getChildCount(); i++) kit.getChildAt(i).setAlpha(Math.max(0, on * 1.9f - .9f));
        kit.setAlpha(Math.min(1, on * 9));
        hull.open(t);
        kit.invalidateOutline();
    }

    /** Between the paste button, at 0, and the whole toolbar, at 1. The color of one becomes the color of the other. */
    private final class Hull extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect now = new Rect();
        private float open, radius;
        void open(float t) {
            open = t;
            onBoundsChange(getBounds());
            invalidateSelf();
        }
        @Override protected void onBoundsChange(Rect b) {
            float l = b.left, t = b.top, r = b.right, e = b.bottom;
            if (kit != null && kit.isLaidOut()) {
                // Both are centered on the same point of the berth.
                float x = bar.getLeft() + paste.getLeft() - kit.getLeft(), y = bar.getTop() + paste.getTop() - kit.getTop();
                l = x + (l - x) * open;
                t = y + (t - y) * open;
                r = x + paste.getWidth() + (r - x - paste.getWidth()) * open;
                e = y + paste.getHeight() + (e - y - paste.getHeight()) * open;
            }
            now.set(Math.round(l), Math.round(t), Math.round(r), Math.round(e));
            radius = u.density * (Quay.SQUARE + (ROUND + INNER - Quay.SQUARE) * Math.max(0, Math.min(1, open)));
        }
        @Override public void draw(Canvas c) {
            float in = Math.max(0, Math.min(1, open * 1.7f - .2f));
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.mix(u.accent, u.surface, in));
            c.drawRoundRect(now.left, now.top, now.right, now.bottom, radius, radius, p);
            float half = Math.max(1, u.density) / 2;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(half * 2);
            p.setColor(u.hairline);
            c.drawRoundRect(now.left + half, now.top + half, now.right - half, now.bottom - half, radius - half, radius - half, p);
        }
        @Override public void getOutline(Outline o) { o.setRoundRect(now, radius); }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private boolean hidden;
    /** Slides away under the keyboard, the viewer or a full screen page. */
    void hide(boolean value) {
        if (value == hidden) return;
        hidden = value;
        setVisibility(VISIBLE);
        if (value) sunk.away(1, sunk.velocity, () -> setVisibility(GONE));
        else sunk.to(0);
    }
    private void sink(float t) {
        if (fade != null) fade.setAlpha(Math.max(0, Math.min(1, 1 - t)));
        if (!upright) { column.setTranslationY(t * (column.getHeight() + u.dp(12))); return; }
        column.setTranslationX((getLayoutDirection() == LAYOUT_DIRECTION_RTL ? 1 : -1) * (column.getWidth() + u.dp(12)) * t);
        if (raft != null) raft.setTranslationY(t * (raft.getHeight() + u.dp(12)));
    }

    /**
     * Three tabs that never change size, and a capsule of water that goes from one to the other. Its two ends have a
     * spring each: the one in front is quick and the one behind is lazy, so it stretches like a drop, thins in the
     * middle and pulls itself together.
     */
    @SuppressLint("ViewConstructor")
    private final class Pill extends ViewGroup {
        private final Symbol[] tabs = new Symbol[3];
        private final float[] weight = new float[3];
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path capsule = new Path(), wave = new Path();
        private final Matrix turn = new Matrix();
        private final RectF body = new RectF(), arc = new RectF();
        /** The capsule is a plain rounded block now: cheap to fill and to cut with. */
        private boolean whole;
        private final Surf surf = new Surf(u.dp(92), u.dp(46));
        private final Swell[] slide = new Swell[3];
        private final Swell head, tail, slosh;
        private int selected = -1;
        private float roll, last;
        private final int pad = u.dp(INNER);

        Pill() {
            super(u.a);
            setWillNotDraw(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            turn.setValues(new float[]{0, 1, 0, 1, 0, 0, 0, 0, 1});
            for (int i = 0; i < 3; i++) {
                int index = i;
                slide[i] = new Swell(u.fx, 0, .9, 520, .002f, v -> {
                    weight[index] = v;
                    tint(index);
                });
            }
            head = new Swell(u.fx, 0, .84, 720, .3f, v -> wet());
            tail = new Swell(u.fx, 0, .9, 340, .3f, v -> flow());
            slosh = new Swell(u.fx, 0, .6, 260, .03f, v -> invalidate());
            for (int i = 0; i < 3; i++) {
                int index = i;
                Symbol tab = tabs[i] = new Symbol(i);
                CharSequence name = u.a.getText(LABEL[i]);
                tab.setContentDescription(name);
                tab.setTooltipText(name);
                tab.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
                tab.setBackground(u.shape(0, ROUND));
                u.press(tab, () -> host.go(index));
                tab.setAccessibilityDelegate(new AccessibilityDelegate() {
                    @Override public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo n) {
                        super.onInitializeAccessibilityNodeInfo(v, n);
                        n.setClassName(Button.class.getName());
                        n.setCollectionItemInfo(AccessibilityNodeInfo.CollectionItemInfo.obtain(
                                upright ? index : 0, 1, upright ? 0 : index, 1, false, v.isSelected()));
                    }
                });
                addView(tab);
            }
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
            super.onInitializeAccessibilityNodeInfo(n);
            n.setCollectionInfo(AccessibilityNodeInfo.CollectionInfo.obtain(upright ? 3 : 1, upright ? 1 : 3, false,
                    AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_SINGLE));
        }

        @Override protected void onMeasure(int ws, int hs) {
            for (Symbol tab : tabs) tab.measure(MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(tall, MeasureSpec.EXACTLY));
            setMeasuredDimension(cell * (upright ? 1 : 3) + 2 * pad, tall * (upright ? 3 : 1) + 2 * pad);
        }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            for (int i = 0; i < 3; i++) {
                int x = pad + (upright ? 0 : cell * (rtl ? 2 - i : i)), y = pad + (upright ? tall * i : 0);
                tabs[i].layout(x, y, x + cell, y + tall);
            }
            if (changed && selected >= 0) {
                head.jump(edge(selected, true));
                tail.jump(edge(selected, false));
            }
        }
        /** Where the capsule ends when this tab is chosen and everything is at rest. */
        private float edge(int tab, boolean end) {
            if (upright) return pad + tall * (tab + (end ? 1 : 0));
            return pad + cell * ((getLayoutDirection() == LAYOUT_DIRECTION_RTL ? 2 - tab : tab) + (end ? 1 : 0));
        }
        private boolean forward = true;
        private float start() { return forward ? tail.value : head.value; }
        private float end() { return forward ? head.value : tail.value; }
        /** head always leads. When the way changes they trade places, with the speed each end has. */
        private void face(boolean ahead) {
            if (ahead == forward) return;
            float a = head.value, va = head.velocity, b = tail.value, vb = tail.velocity;
            forward = ahead;
            head.jump(b);
            tail.jump(a);
            head.velocity = vb;
            tail.velocity = va;
        }

        void select(int next, boolean animate) {
            if (selected == next) return;
            boolean run = animate && selected != -1 && u.fx.enabled() && isLaidOut() && isAttachedToWindow();
            selected = next;
            for (int i = 0; i < 3; i++) tabs[i].setSelected(i == next);
            if (!run) {
                for (int i = 0; i < 3; i++) slide[i].jump(i == next ? 1 : 0);
                if (!isLaidOut()) return;
                forward = true;
                head.jump(edge(next, true));
                tail.jump(edge(next, false));
                return;
            }
            float goal = (edge(next, true) + edge(next, false)) / 2, from = (head.value + tail.value) / 2;
            face(goal >= from);
            for (int i = 0; i < 3; i++) slide[i].to(i == next ? 1 : 0);
            head.to(edge(next, forward));
            tail.to(edge(next, !forward));
            slosh.to(0, slosh.velocity + (goal - from) / (upright ? tall : cell) * -8, null);
        }
        void lean(int next, float amount) {
            if (!isLaidOut() || !u.fx.enabled() || selected < 0) return;
            float goal = (edge(next, true) + edge(next, false)) / 2, from = (edge(selected, true) + edge(selected, false)) / 2;
            if (amount <= 0) { head.to(edge(selected, forward)); tail.to(edge(selected, !forward)); return; }
            face(goal >= from);
            head.jump(edge(selected, forward) + (edge(next, forward) - edge(selected, forward)) * .42f * amount);
        }
        private void flow() {
            // The water inside only runs when the capsule does.
            roll += Math.min(.05f, Math.abs(tail.value - last) / u.dp(90));
            last = tail.value;
            wet();
        }
        /** The drawings change color where the capsule passes, so they are drawn again with it. */
        private void wet() {
            invalidate();
            for (Symbol i : tabs) i.invalidate();
        }
        private void tint(int i) {
            float w = Math.max(0, Math.min(1, weight[i]));
            tabs[i].mark.selection(w, Ui.mix(u.muted, u.onTint, w), u.surface);
        }

        /** Along the axis of the bar, half as wide as across. The middle of a stretched drop gives its water to the front. */
        private void drop(float a, float b, float across, float half, float r) {
            // Against the end of the bar it stops, as water would.
            a = Math.max(a, pad * .5f);
            b = Math.min(b, (upright ? getHeight() : getWidth()) - pad * .5f);
            float rest = upright ? tall : cell, length = Math.max(2 * r, b - a), s = Math.max(0, length / rest - 1);
            if (b - a < length) { float m = (a + b) / 2; a = m - length / 2; b = m + length / 2; }
            whole = s < .012f;
            capsule.rewind();
            if (whole) {
                if (upright) capsule.addRoundRect(across - half, a, across + half, b, r, r, Path.Direction.CW);
                else capsule.addRoundRect(a, across - half, b, across + half, r, r, Path.Direction.CW);
                capsule.computeBounds(body, true);
                return;
            }
            float lead = half * (1 - Math.min(.05f, s * .08f)), lag = half * (1 - Math.min(.24f, s * .34f)), neck = half * (1 - Math.min(.42f, s * .62f));
            float ha = forward ? lag : lead, hb = forward ? lead : lag, ra = Math.min(r, ha), rb = Math.min(r, hb);
            float xa = a + ra, xb = b - rb, m = xa + (xb - xa) * (forward ? .42f : .58f);
            capsule.moveTo(xa, across - ha);
            capsule.cubicTo(xa + (m - xa) * .5f, across - ha, m - (m - xa) * .45f, across - neck, m, across - neck);
            capsule.cubicTo(m + (xb - m) * .45f, across - neck, xb - (xb - m) * .5f, across - hb, xb, across - hb);
            corner(b - 2 * rb, across - hb, rb, -90);
            corner(b - 2 * rb, across + hb - 2 * rb, rb, 0);
            capsule.cubicTo(xb - (xb - m) * .5f, across + hb, m + (xb - m) * .45f, across + neck, m, across + neck);
            capsule.cubicTo(m - (m - xa) * .45f, across + neck, xa + (m - xa) * .5f, across + ha, xa, across + ha);
            corner(a, across + ha - 2 * ra, ra, 90);
            corner(a, across - ha, ra, 180);
            capsule.close();
            if (upright) capsule.transform(turn);
            capsule.computeBounds(body, true);
        }
        private void corner(float x, float y, float r, float from) {
            arc.set(x, y, x + 2 * r, y + 2 * r);
            capsule.arcTo(arc, from, 90, false);
        }

        @Override protected void onDraw(Canvas c) {
            float x0 = start(), x1 = end(), across = pad + (upright ? cell : tall) / 2f, half = tall / 2f;
            drop(x0, x1, across, (upright ? cell : tall) / 2f, u.dp(ROUND));
            paint.setColor(u.tint);
            c.drawPath(capsule, paint);
            int save = c.save();
            c.clipPath(capsule);
            float left = upright ? pad : Math.min(x0, x1) - half, right = upright ? left + cell : Math.max(x0, x1) + half;
            float middle = upright ? (x0 + x1) / 2 : across, tilt = Math.max(-1, Math.min(1, slosh.value)) * half * .7f;
            paint.setColor(u.accent);
            for (int i = 0; i < 2; i++) {
                float base = middle + half * (.12f + .34f * i), side = tilt * (i == 0 ? 1 : .6f);
                wave.rewind();
                surf.trace(wave, left, right, 0, roll * (i == 0 ? 1 : 1.4f) + 2.2f + i * 3, half * .15f, 4 * u.density, 0);
                wave.lineTo(right, half * 3);
                wave.lineTo(left, half * 3);
                wave.close();
                paint.setAlpha(u.dark ? 30 : 22);
                c.save();
                c.translate(0, base);
                c.skew(0, side / Math.max(1, (right - left) / 2));
                c.translate(0, -side * (left + right) / Math.max(1, right - left));
                c.drawPath(wave, paint);
                c.restore();
            }
            c.restoreToCount(save);
        }
        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            for (int i = 0; i < 3; i++) slide[i].jump(i == selected ? 1 : 0);
            head.stop();
            tail.stop();
            slosh.stop();
        }

        /** A tab: its drawing with the name below. Only the part that the moving capsule covers changes color. */
        @SuppressLint("ViewConstructor")
        private final class Symbol extends ImageView {
            final RivaIcon mark;
            private final String name;
            private final Path local = new Path();
            private final float base;
            Symbol(int index) {
                super(u.a);
                name = u.a.getString(LABEL[index]);
                mark = u.pict(SYMBOL[index], u.muted, ICON);
                setImageDrawable(mark);
                setScaleType(ScaleType.CENTER);
                int top = named ? (tall - u.dp(ICON + LINE) - Math.round(bold.descent() - bold.ascent())) / 2 : 0;
                if (named) setPadding(0, top, 0, tall - top - u.dp(ICON));
                base = top + u.dp(ICON + LINE) - bold.ascent();
            }
            private void dry(Canvas c) {
                super.onDraw(c);
                if (named) c.drawText(name, getWidth() / 2f, base, calm);
            }
            private void drowned(Canvas c) {
                int save = c.save();
                c.translate(getPaddingLeft(), getPaddingTop());
                c.concat(getImageMatrix());
                mark.drawOnSurface(c, u.onTint, u.tint);
                c.restoreToCount(save);
                if (named) c.drawText(name, getWidth() / 2f, base, bold);
            }
            @Override protected void onDraw(Canvas c) {
                // Cutting along a curve is dear, and most of the time the capsule covers all of a tab or nothing.
                float from = upright ? getTop() : getLeft(), to = upright ? getBottom() : getRight(), a = upright ? body.top : body.left, b = upright ? body.bottom : body.right;
                if (to <= a + 1 || from >= b - 1) { dry(c); return; }
                if (whole && from >= a - 1 && to <= b + 1) { drowned(c); return; }
                capsule.offset(-getLeft(), -getTop(), local);
                int save = c.save();
                c.clipOutPath(local);
                dry(c);
                c.restoreToCount(save);
                c.save();
                c.clipPath(local);
                drowned(c);
                c.restoreToCount(save);
            }
        }
    }
}
