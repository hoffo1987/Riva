package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.view.accessibility.AccessibilityManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

/**
 * Floating navigation. Three tabs in a pill, the paste button beside it, and a strip above for what is
 * happening now. On a phone held sideways it stands on the left edge.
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

    private final Ui u;
    private final Host host;
    private final boolean upright;
    private final View fade;
    private final LinearLayout column, bar;
    private final FrameLayout berth, shell;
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
    private final Swell sunk, tooled, small;

    Dock(Ui u, Host host) {
        super(u.a);
        this.u = u;
        this.host = host;
        upright = u.landscape();
        setClipChildren(false);
        setClipToPadding(false);
        if (!upright) {
            // Content fades out behind the bar instead of colliding with it.
            fade = new View(u.a);
            fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                    new int[]{Ui.alpha(u.bg, .92f), Ui.alpha(u.bg, .5f), Ui.alpha(u.bg, 0)}));
            addView(fade, u.frame(Ui.M, 40, Gravity.BOTTOM));
        } else fade = null;
        column = u.col();
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        addView(column, u.frame(Ui.W, Ui.W, upright ? Gravity.CENTER_VERTICAL | Gravity.START : Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));

        strip = u.row();
        strip.setBackground(u.shape(raised(), 24));
        strip.setElevation(u.dp(6));
        shade(strip);
        strip.setMinimumHeight(u.dp(48));
        u.pad(strip, 18, 4, 6, 4);
        stripText = u.one("", 14, true, u.ink);
        tide = new Tide(u, false);
        tide.colors(u.accent, u.dark ? Ui.mix(raised(), u.ink, .14f) : u.high);
        // Large text gives way to the button, not the other way round.
        strip.addView(stripText, new LinearLayout.LayoutParams(Ui.W, Ui.W, 1));
        u.gap(strip, 12);
        u.add(strip, tide, 72, Ui.W);
        stripAction = u.plain("", null == host ? () -> {} : host::arrivals);
        strip.addView(stripAction, Ui.W, Ui.W);
        strip.setVisibility(GONE);
        if (!upright) {
            u.add(column, strip, Ui.W, Ui.W);
            ((LinearLayout.LayoutParams) strip.getLayoutParams()).bottomMargin = u.dp(10);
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
        shell.setBackground(u.shape(raised(), 32));
        shell.setElevation(u.dp(8));
        shade(shell);
        pill = new Pill();
        shell.addView(pill, Ui.W, Ui.W);
        paste = new Quay(u);
        paste.setContentDescription(u.a.getText(R.string.paste_and_save));
        paste.setTooltipText(u.a.getText(R.string.paste_and_save));
        paste.setAccessibilityDelegate(Ui.BUTTON);
        u.press(paste, host::paste);
        paste.setElevation(u.dp(8));
        shade(paste);
        bar.addView(shell, Ui.W, Ui.W);
        u.gap(bar, 10);
        u.add(bar, paste, 60, 60);
        kit = new FrameLayout(u.a);
        hull = new Hull();
        kit.setBackground(hull);
        kit.setElevation(u.dp(9));
        shade(kit);
        kit.setClickable(true);
        kit.setVisibility(GONE);
        berth.addView(kit, u.frame(Ui.W, Ui.W, Gravity.CENTER));

        sunk = new Swell(u.fx, 0, .84, 380, .002f, this::sink);
        tooled = new Swell(u.fx, 0, .82, 460, .002f, this::unfold);
        small = new Swell(u.fx, 0, .8, 420, .002f, this::shrink);
    }

    private int raised() { return u.dark ? u.high : u.surface; }
    private void shade(View v) {
        v.setOutlineAmbientShadowColor(u.dark ? 0xff000000 : 0xff3a3f78);
        v.setOutlineSpotShadowColor(u.dark ? 0xff000000 : 0xff3a3f78);
    }

    void insets(Rect r) {
        if (upright) setPadding(r.left + u.dp(12), r.top, 0, r.bottom);
        else {
            column.setPadding(r.left + u.dp(12), u.dp(24), r.right + u.dp(12), Math.max(r.bottom, u.dp(6)) + u.dp(10));
            fade.getLayoutParams().height = r.bottom + reach();
            fade.requestLayout();
        }
    }
    /** Space pages must leave free, without system bars. */
    int reach() { return u.dp(upright ? 64 + 12 + 8 : 64 + 10 + 14); }
    boolean upright() { return upright; }

    void select(int tab, boolean animate) {
        pill.select(tab, animate);
        full();
    }
    /** The capsule leans towards a tab while the back gesture is still undecided. */
    void lean(int tab, float amount) { pill.lean(tab, amount); }

    /** Active downloads, shown on pages that do not list them. moving is false while they all wait for a network. */
    void arriving(int count, float progress, boolean show, boolean moving) {
        arriving = count > 0;
        paste.busy(arriving, progress);
        paste.still(arriving && !moving);
        if (upright) return;
        if (!show || count == 0) { strip(false); return; }
        String text = getResources().getQuantityString(R.plurals.arriving, count, count);
        if (!text.contentEquals(stripText.getText())) stripText.setText(text);
        tide.setVisibility(u.tight() ? GONE : VISIBLE);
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
        if (upright) { paste.setActivated(show); return; }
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
            full();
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
        full();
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

    /** Between the square of the paste button, at 0, and the whole toolbar, at 1. */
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
            int side = u.dp(60);
            float l = b.left, t = b.top, r = b.right, e = b.bottom;
            if (kit != null && kit.isLaidOut()) {
                // Both are centered on the same point of the berth.
                float x = bar.getLeft() + paste.getLeft() - kit.getLeft(), y = bar.getTop() + paste.getTop() - kit.getTop();
                l = x + (l - x) * open;
                t = y + (t - y) * open;
                r = x + side + (r - x - side) * open;
                e = y + side + (e - y - side) * open;
            }
            now.set(Math.round(l), Math.round(t), Math.round(r), Math.round(e));
            radius = u.density * (22 + 10 * Math.max(0, Math.min(1, open)));
        }
        @Override public void draw(Canvas c) {
            p.setColor(u.accent);
            c.drawRoundRect(now.left, now.top, now.right, now.bottom, radius, radius, p);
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
        full();
        if (value) sunk.away(1, sunk.velocity, () -> setVisibility(GONE));
        else sunk.to(0);
    }
    private void sink(float t) {
        if (fade != null) fade.setAlpha(Math.max(0, Math.min(1, 1 - t)));
        if (upright) column.setTranslationX((getLayoutDirection() == LAYOUT_DIRECTION_RTL ? 1 : -1) * u.dp(96) * t);
        else column.setTranslationY(t * (column.getHeight() + u.dp(12)));
    }

    // Reading downwards makes room for what is read. Any way back, or the end of the page, brings the full size back.

    private float gone;
    /** dy is how far the page has just moved, positive towards its end. */
    void scrolled(int dy, boolean edge) {
        if (upright || hidden || context != null || shown || dy == 0) return;
        gone = dy > 0 == gone > 0 ? gone + dy : dy;
        if (edge || gone < -u.dp(10)) full();
        else if (gone > u.dp(26) && small.target != 1 && !explored()) small.to(1);
    }
    private void full() { gone = 0; if (small.target != 0) small.to(0); }
    /** For who finds buttons by touch they never move. */
    private boolean explored() {
        AccessibilityManager m = u.a.getSystemService(AccessibilityManager.class);
        return m != null && m.isTouchExplorationEnabled();
    }
    private void shrink(float t) {
        bar.setPivotX(bar.getWidth() / 2f);
        bar.setPivotY(bar.getHeight());
        bar.setScaleX(1 - .2f * t);
        bar.setScaleY(1 - .2f * t);
        bar.setTranslationY(u.dp(5) * t);
    }

    /**
     * Widths, drawings and labels move on one spring. The two ends of the capsule have their own: the one in front
     * is quick and the one behind is lazy, so it stretches like a drop, thins in the middle and pulls itself together.
     */
    @SuppressLint("ViewConstructor")
    private final class Pill extends ViewGroup {
        private final Symbol[] icons = new Symbol[3];
        private final TextView[] words = new TextView[3];
        private final float[] weight = new float[3];
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path capsule = new Path(), wave = new Path();
        private final Matrix turn = new Matrix();
        private final RectF body = new RectF();
        /** The capsule is a plain pill now: cheap to fill and to cut with. */
        private boolean whole;
        private final Surf surf = new Surf(u.dp(92), u.dp(46));
        private final Swell[] slide = new Swell[3];
        private final Swell head, tail, slosh;
        private int selected = -1, cell, word;
        private float roll, last;

        Pill() {
            super(u.a);
            setWillNotDraw(false);
            u.pad(this, 6, 6, 6, 6);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            turn.setValues(new float[]{0, 1, 0, 1, 0, 0, 0, 0, 1});
            for (int i = 0; i < 3; i++) {
                int index = i;
                slide[i] = new Swell(u.fx, 0, .82, 560, .002f, v -> {
                    weight[index] = v;
                    tint(index);
                    place();
                });
            }
            head = new Swell(u.fx, 0, .7, 760, .3f, v -> wet());
            tail = new Swell(u.fx, 0, .86, 330, .3f, v -> flow());
            slosh = new Swell(u.fx, 0, .24, 260, .03f, v -> invalidate());
            for (int i = 0; i < 3; i++) {
                int index = i;
                LinearLayout tab = u.row();
                tab.setGravity(Gravity.CENTER_VERTICAL);
                CharSequence name = u.a.getText(LABEL[i]);
                tab.setContentDescription(name);
                tab.setTooltipText(name);
                tab.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
                icons[i] = new Symbol(i);
                u.add(tab, icons[i], 54, 52);
                words[i] = u.one(name, 14.5f, true, u.onAccent);
                words[i].setEllipsize(null);
                words[i].setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                tab.addView(words[i], Ui.W, Ui.W);
                tab.setBackground(u.shape(0, 26));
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

        // The widest label sets the width once, so moving between tabs never measures the page again.
        @Override protected void onMeasure(int ws, int hs) {
            cell = u.dp(54);
            word = 0;
            for (TextView w : words) word = Math.max(word, (int) Math.ceil(w.getPaint().measureText(w.getText().toString())) + u.dp(16));
            int pads = getPaddingLeft() + getPaddingRight(), tall = u.dp(52);
            int room = Math.min(getResources().getDisplayMetrics().widthPixels, u.dp(560)) - u.dp(24 + 70 + 4) - pads;
            if (upright || cell * 3 + word > room) word = 0;
            for (int i = 0; i < 3; i++) {
                words[i].setVisibility(word == 0 ? GONE : VISIBLE);
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cell + word, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(tall, MeasureSpec.EXACTLY));
            }
            if (upright) setMeasuredDimension(cell + pads, tall * 3 + pads);
            else setMeasuredDimension(cell * 3 + word + pads, tall + pads);
        }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            if (changed && selected >= 0) {
                head.jump(edge(selected, true));
                tail.jump(edge(selected, false));
            }
            place();
        }

        private void place() {
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            float at = upright ? getPaddingTop() : getPaddingLeft();
            for (int i = 0; i < 3; i++) {
                float w = weight[i], size = upright ? u.dp(52) : cell + word * w;
                View tab = getChildAt(i);
                int x = upright ? getPaddingLeft() : Math.round(rtl ? getWidth() - at - size : at);
                int y = upright ? Math.round(at) : getPaddingTop();
                tab.layout(x, y, x + (upright ? cell : Math.round(size)), y + u.dp(52));
                words[i].setAlpha(Math.max(0, w * 1.6f - .6f));
                at += size;
            }
            invalidate();
        }
        /** Where the capsule ends when this tab is chosen and everything is at rest. */
        private float edge(int tab, boolean end) {
            if (upright) return getPaddingTop() + u.dp(52) * (tab + (end ? 1 : 0));
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            float at = getPaddingLeft() + cell * tab, size = cell + word;
            return rtl ? getWidth() - at - (end ? 0 : size) : at + (end ? size : 0);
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
            for (int i = 0; i < 3; i++) getChildAt(i).setSelected(i == next);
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
            slosh.to(0, slosh.velocity + (goal - from) / u.dp(54) * -5, null);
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
            for (Symbol i : icons) i.invalidate();
        }
        private void tint(int i) {
            float w = Math.max(0, Math.min(1, weight[i]));
            icons[i].mark.selection(w, Ui.mix(u.muted, u.accent, w), u.tint);
            icons[i].setTranslationY(-u.density * 6 * w * (1 - w));
        }

        /** Along the axis of the bar. The middle of a stretched drop gives its water to the front. */
        private void drop(float a, float b, float across, float r) {
            // Against the end of the bar it stops, as water would.
            a = Math.max(a, u.dp(3));
            b = Math.min(b, (upright ? getHeight() : getWidth()) - u.dp(3));
            float rest = upright ? u.dp(52) : cell + word, length = Math.max(2 * r * .8f, b - a), s = Math.max(0, length / rest - 1);
            if (b - a < length) { float m = (a + b) / 2; a = m - length / 2; b = m + length / 2; }
            whole = s < .012f;
            if (whole) {
                capsule.rewind();
                if (upright) capsule.addRoundRect(across - r, a, across + r, b, r, r, Path.Direction.CW);
                else capsule.addRoundRect(a, across - r, b, across + r, r, r, Path.Direction.CW);
                capsule.computeBounds(body, true);
                return;
            }
            float lead = r * (1 - Math.min(.06f, s * .1f)), lag = r * (1 - Math.min(.42f, s * .62f)), neck = r * (1 - Math.min(.56f, s * .95f));
            float ra = forward ? lag : lead, rb = forward ? lead : lag, xa = a + ra, xb = b - rb, m = xa + (xb - xa) * (forward ? .42f : .58f);
            capsule.rewind();
            capsule.moveTo(xa, across - ra);
            capsule.cubicTo(xa + (m - xa) * .5f, across - ra, m - (m - xa) * .45f, across - neck, m, across - neck);
            capsule.cubicTo(m + (xb - m) * .45f, across - neck, xb - (xb - m) * .5f, across - rb, xb, across - rb);
            capsule.arcTo(xb - rb, across - rb, xb + rb, across + rb, -90, 180, false);
            capsule.cubicTo(xb - (xb - m) * .5f, across + rb, m + (xb - m) * .45f, across + neck, m, across + neck);
            capsule.cubicTo(m - (m - xa) * .45f, across + neck, xa + (m - xa) * .5f, across + ra, xa, across + ra);
            capsule.arcTo(xa - ra, across - ra, xa + ra, across + ra, 90, 180, false);
            capsule.close();
            if (upright) capsule.transform(turn);
            capsule.computeBounds(body, true);
        }

        @Override protected void onDraw(Canvas c) {
            float r = u.dp(26), x0 = start(), x1 = end(), axis = upright ? getPaddingLeft() + cell / 2f : getPaddingTop() + r;
            drop(x0, x1, axis, r);
            paint.setColor(u.accent);
            c.drawPath(capsule, paint);
            int save = c.save();
            c.clipPath(capsule);
            float left = upright ? getPaddingLeft() : Math.min(x0, x1) - r, right = upright ? left + cell : Math.max(x0, x1) + r;
            float middle = upright ? (x0 + x1) / 2 : axis, tilt = Math.max(-1, Math.min(1, slosh.value)) * r * .7f;
            paint.setColor(u.onAccent);
            for (int i = 0; i < 2; i++) {
                float base = middle + r * (.34f + .3f * i), side = tilt * (i == 0 ? 1 : .6f);
                wave.rewind();
                surf.trace(wave, left, right, 0, roll * (i == 0 ? 1 : 1.4f) + 2.2f + i * 3, r * .16f, 4 * u.density, 0);
                wave.lineTo(right, r * 3);
                wave.lineTo(left, r * 3);
                wave.close();
                paint.setAlpha(28);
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

        /** Only the part of a drawing that the moving capsule covers changes color. */
        @SuppressLint("ViewConstructor")
        private final class Symbol extends ImageView {
            final RivaIcon mark;
            private final Path local = new Path();
            Symbol(int index) {
                super(u.a);
                mark = u.pict(SYMBOL[index], u.muted, 25);
                setImageDrawable(mark);
                setScaleType(ScaleType.CENTER);
                setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            }
            @Override protected void onDraw(Canvas c) {
                View tab = (View) getParent();
                // Cutting along a curve is dear, and most of the time the capsule covers all of a drawing or nothing.
                float half = u.dp(14), at = upright ? tab.getY() + getY() + getHeight() / 2f : tab.getX() + getX() + getWidth() / 2f;
                float a = upright ? body.top : body.left, b = upright ? body.bottom : body.right;
                if (at + half < a || at - half > b) { super.onDraw(c); return; }
                if (whole && at - half > a && at + half < b) {
                    int plain = c.save();
                    c.concat(getImageMatrix());
                    mark.drawOnSurface(c, u.onAccent, u.accent);
                    c.restoreToCount(plain);
                    return;
                }
                capsule.offset(-tab.getX() - getX(), -tab.getY() - getY(), local);
                int save = c.save();
                c.clipOutPath(local);
                super.onDraw(c);
                c.restoreToCount(save);
                c.save();
                c.clipPath(local);
                c.concat(getImageMatrix());
                mark.drawOnSurface(c, u.onAccent, u.accent);
                c.restoreToCount(save);
            }
        }
    }
}
