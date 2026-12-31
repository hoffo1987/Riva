package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * One request, large. The boat sails towards the slot at the end of the line, and the picture
 * comes ashore there. Used over other apps and in the downloads panel.
 */
@SuppressLint("ViewConstructor")
final class SharePanel extends LinearLayout {
    private static final int SLOT = 76;
    private final Ui u;
    private final Library library;
    private final TextView title, detail, figures, pace;
    private final FrameLayout slot;
    private final LinearLayout water;
    private final Tide tide;
    private final Runnable land = this::land;
    private View mark;
    private Fold photo;
    private Download shown;
    private String drawn = "";
    /** waiting: a picture is on the boat. It leaves when the boat has moored and the picture can be seen. */
    private boolean waiting, moored, ready;
    private final Swell ashore;

    SharePanel(Ui u, Library library) {
        super(u.a);
        this.u = u;
        this.library = library;
        setOrientation(VERTICAL);
        setClipChildren(false);
        setClipToPadding(false);
        LinearLayout head = u.row();
        head.setGravity(Gravity.TOP);
        head.setClipChildren(false);
        u.add(this, head);
        LinearLayout words = u.col();
        u.flex(head, words);
        title = u.title("", 22);
        title.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        u.pad(title, 0, 8, 0, 0);
        u.add(words, title);
        detail = u.text("", 14.5f, false, u.muted);
        u.pad(detail, 0, 6, 0, 0);
        u.add(words, detail);
        u.gap(head, 16);
        slot = new FrameLayout(u.a);
        slot.setClipChildren(false);
        u.add(head, slot, SLOT, SLOT);

        water = u.col();
        u.add(this, water);
        tide = new Tide(u, true);
        tide.moored = () -> { moored = true; if (ready) land(); };
        ashore = new Swell(u.fx, 1, .8, 260, .002f, this::carry);
        u.add(water, tide);
        LinearLayout row = u.row();
        u.pad(row, 2, 6, 2, 0);
        u.add(water, row);
        figures = figure();
        u.flex(row, figures);
        pace = figure();
        u.gap(row, 12);
        u.add(row, pace, Ui.W, Ui.W);
    }

    private TextView figure() {
        TextView t = u.one("", 14, false, u.muted);
        // Digits of one width: the figures change many times a second.
        t.setFontFeatureSettings("tnum");
        return t;
    }

    Download download() { return shown; }

    /** others is how many more requests are moving at the same time. */
    void bind(Download d, int others) {
        Download old = shown;
        shown = d;
        boolean fresh = old == null || old.id != d.id, turned = fresh || old.state != d.state, moving = d.state.active();
        CharSequence name = Say.title(u.a, d);
        if (!name.toString().contentEquals(title.getText())) {
            title.setText(name);
            if (!fresh) u.fx.count(title);
        }
        CharSequence text = moving && d.state != Download.State.WAITING ? who(d) : Say.detail(u.a, d);
        if (moving && d.state != Download.State.WAITING && others > 0 && text.length() > 0) text = u.a.getString(R.string.share_with, text,
                u.a.getResources().getQuantityString(R.plurals.share_others, others, others));
        if (!text.toString().contentEquals(detail.getText())) {
            detail.setText(text);
            if (!fresh) u.fx.fadeIn(detail);
        }
        detail.setVisibility(text.length() == 0 ? GONE : VISIBLE);

        boolean arriving = !fresh && d.state == Download.State.DONE && (waiting || old.state.active());
        water.setVisibility(moving || arriving || !turned && water.getVisibility() == VISIBLE ? VISIBLE : GONE);
        tide.still(!moving || d.state == Download.State.WAITING);
        if (moving) moored = false;
        tide.set(d.state == Download.State.DONE ? 1 : d.progress());
        figures(d);
        picture(d, arriving);
        Scene.explain(u, this, d);
        if (turned && !fresh && d.state == Download.State.FAILED)
            u.buzz(this, android.os.Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.LONG_PRESS);
    }

    /** Files from the phone have no author and no site: their count is below. */
    private static CharSequence who(Download d) { return !d.author.isEmpty() ? "@" + d.author : "Import".equals(d.origin) ? "" : d.origin; }

    private void figures(Download d) {
        String start = "", end = "";
        if (d.state == Download.State.SAVING || d.state == Download.State.WAITING) {
            if (d.total > 1) start = u.a.getString(R.string.share_file, Math.min(d.total, d.position + 1), d.total);
            else if (d.size > 0) start = u.a.getString(R.string.share_of, Math.round(100 * d.progress()), Formatter.formatShortFileSize(u.a, d.size));
            if (d.speed > 0 && d.state == Download.State.SAVING) end = u.a.getString(R.string.share_speed, Formatter.formatShortFileSize(u.a, d.speed));
        }
        figures.setText(start);
        pace.setText(end);
    }

    // The slot

    private void picture(Download d, boolean arriving) {
        String next = !d.files.isEmpty() ? "photo " + d.files.get(0).uri : d.state == Download.State.FAILED ? "failed" : "site " + d.origin;
        if (next.equals(drawn)) return;
        drawn = next;
        waiting = false;
        removeCallbacks(land);
        ashore.stop();
        // The scene above already says it, larger.
        slot.setVisibility("failed".equals(next) && !u.landscape() ? GONE : VISIBLE);
        if (d.files.isEmpty()) {
            slot.removeAllViews();
            photo = null;
            mark = "failed".equals(next) ? u.badge("info", Forms.Kind.BUOY, u.errorTint, u.error, 60) : mark(u, d.origin, 60);
            slot.addView(mark, u.frame(60, 60, Gravity.TOP | Gravity.END));
            // It went wrong, and that is all: the sign fades in where it is, without a bounce.
            if ("failed".equals(next)) u.fx.enter(mark, 6);
            return;
        }
        if (!arriving) { slot.removeAllViews(); mark = null; }
        Download.Saved first = d.files.get(0);
        photo = new Fold(u, 22) {
            @Override public void setImageBitmap(Bitmap b) {
                super.setImageBitmap(b);
                if (b == null) return;
                if (!waiting) { u.fx.fadeIn(this); return; }
                ready = true;
                if (moored) land();
            }
        };
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        slot.addView(photo, u.dp(SLOT), u.dp(SLOT));
        if (d.files.size() > 1) count(d.files.size());
        if (arriving) {
            waiting = true;
            ready = false;
            photo.setVisibility(INVISIBLE);
            postDelayed(land, 900);
        }
        library.load(photo, item(first), u.dp(SLOT));
    }

    private void count(int n) {
        TextView t = u.text(String.valueOf(n), 12.5f, true, 0xffffffff);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(u.dp(24));
        t.setBackground(u.shape(0xb3101022, 12));
        u.pad(t, 7, 3, 7, 3);
        FrameLayout.LayoutParams p = u.frame(Ui.W, Ui.W, Gravity.TOP | Gravity.END);
        p.setMargins(u.dp(6), u.dp(6), u.dp(6), 0);
        slot.addView(t, p);
    }

    /** The picture leaves the boat folded, opens on the way up and gets its tick when it is in its place. */
    private void land() {
        if (!waiting || photo == null) return;
        waiting = false;
        removeCallbacks(land);
        photo.setVisibility(VISIBLE);
        View old = mark;
        mark = null;
        u.buzzDone(this);
        if (!u.fx.enabled()) { slot.removeView(old); tick(); return; }
        stamped = false;
        ashore.jump(0);
        ashore.to(1);
        if (old != null) u.fx.move(old, Motion.EFFECT).alpha(0).scaleX(.6f).scaleY(.6f)
                .setListener(u.fx.once(old, () -> slot.removeView(old))).start();
    }
    private boolean stamped;
    private void carry(float t) {
        if (photo == null) return;
        float left = 1 - t, down = water.getTop() + tide.getBottom() - tide.deck() - slot.getHeight() / 2f, size = .26f + .74f * t;
        photo.setTranslationY(down * left);
        photo.setTranslationX((slot.getLayoutDirection() == LAYOUT_DIRECTION_RTL ? 1 : -1) * u.dp(30) * 4 * t * left);
        photo.setScaleX(size);
        photo.setScaleY(size);
        photo.setRotation((slot.getLayoutDirection() == LAYOUT_DIRECTION_RTL ? 12 : -12) * left);
        // Still folded while it leaves the boat, open before it lands.
        photo.open((t - .18f) / .7f);
        if (t < .9f || stamped) return;
        stamped = true;
        tick();
    }
    private void tick() {
        if (shown == null || shown.files.isEmpty()) return;
        FrameLayout seal = new FrameLayout(u.a);
        seal.setBackground(new Forms.Fill(Forms.Kind.SHELL, u.low));
        ImageView t = u.badge("tick", Forms.Kind.SHELL, u.sun, u.dark ? 0xff2a1408 : 0xffffffff, 30);
        seal.addView(t, u.frame(30, 30, Gravity.CENTER));
        FrameLayout.LayoutParams p = u.frame(37, 37, Gravity.BOTTOM | Gravity.START);
        p.setMarginStart(-u.dp(11));
        p.bottomMargin = -u.dp(9);
        slot.addView(seal, p);
        u.fx.land(seal);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(land);
        ashore.stop();
        super.onDetachedFromWindow();
    }

    // Shared with the picker and the downloads panel

    /** Site initials, or our own sign for files that come from the phone. */
    static View mark(Ui u, String origin, int size) {
        return origin == null || origin.isEmpty() || "Import".equals(origin)
                ? u.badge("download", Forms.Kind.SHELL, u.tint, u.onTint, size) : u.site(origin, size);
    }

    static Library.Item item(Download.Saved f) {
        Library.Item item = new Library.Item();
        item.uri = f.uri;
        item.mime = f.mime;
        item.video = f.video();
        item.width = f.width;
        item.height = f.height;
        item.duration = f.duration;
        return item;
    }

    /** The same two places in every state: a quiet way out at the start, the main action at the end. */
    static void foot(Ui u, LinearLayout box, View quiet, View main) {
        boolean stacked = u.tight() && quiet != null && main != null;
        box.removeAllViews();
        box.setOrientation(stacked ? VERTICAL : HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        if (stacked) {
            u.add(box, main);
            u.gap(box, 4);
            u.add(box, quiet);
            return;
        }
        if (quiet != null) {
            quiet.setMinimumHeight(u.dp(56));
            u.add(box, quiet, Ui.W, Ui.W);
            u.gap(box, 8);
        }
        if (main != null) u.flex(box, main);
    }

    /** Title and explanation with a mark at the end, for panels that only ask or tell something. */
    static LinearLayout words(Ui u, CharSequence title, CharSequence text, View mark, int width, int height) {
        LinearLayout head = u.row();
        head.setGravity(Gravity.TOP);
        LinearLayout words = u.col();
        TextView t = u.title(title, 22);
        t.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        u.pad(t, 0, 8, 0, 0);
        u.add(words, t);
        if (text != null && text.length() > 0) {
            TextView b = u.text(text, 14.5f, false, u.muted);
            u.pad(b, 0, 6, 0, 0);
            u.add(words, b);
        }
        u.flex(head, words);
        if (mark == null) return head;
        u.gap(head, 16);
        u.add(head, mark, width, height);
        return head;
    }
}
