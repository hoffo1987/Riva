package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

/** One request, updated in place while it moves. Used on Home, in the downloads panel and over other apps. */
@SuppressLint("ViewConstructor")
final class DownloadRow extends LinearLayout {
    interface Host {
        /** Saved files, a choice to make, or a post already in the archive. */
        void open(Download d);
    }

    private final Ui u;
    private final Host host;
    private final Library library;
    private final FrameLayout mark;
    /** On Home a failure is one line and the site, the way out is a tap away. */
    private final boolean brief;
    private final TextView title, detail;
    private final Tide tide;
    private final ImageView action;
    private Download shown;
    private String verb = "";

    DownloadRow(Ui u, Library library, Host host, boolean brief) {
        super(u.a);
        this.brief = brief;
        this.u = u;
        this.library = library;
        this.host = host;
        setGravity(Gravity.CENTER_VERTICAL);
        setBaselineAligned(false);
        setBackground(u.shape(u.surface, 28));
        setMinimumHeight(u.dp(72));
        u.pad(this, 16, 12, 4, 12);
        mark = new FrameLayout(u.a);
        mark.setClipChildren(false);
        // The seal hangs out of the picture, over the space around it.
        setClipChildren(false);
        setClipToPadding(false);
        u.add(this, mark, 48, 48);
        u.gap(this, 16);
        LinearLayout words = u.col();
        u.flex(this, words);
        title = u.one("", 16, true, u.ink);
        title.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
        title.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
        u.add(words, title);
        detail = u.text("", 14, false, u.muted);
        detail.setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
        detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
        u.pad(detail, 0, 4, 0, 0);
        u.add(words, detail);
        tide = new Tide(u, false);
        u.add(words, tide);
        ((LayoutParams) tide.getLayoutParams()).topMargin = u.dp(4);
        u.gap(this, 4);
        action = u.action("close", "", u.muted, 0, 48, () -> {});
        u.add(this, action, 48, 48);
        action.setVisibility(GONE);
        u.press(this, () -> { if (shown != null) host.open(shown); });
        setAccessibilityDelegate(Ui.BUTTON);
    }

    Download download() { return shown; }

    void bind(Download d) {
        Download old = shown;
        shown = d;
        boolean failed = d.state == Download.State.FAILED;
        int line = failed && brief ? Scene.brief(d) : 0;
        set(title, line != 0 ? u.a.getText(line) : Say.title(u.a, d));
        CharSequence text = Say.row(u.a, d, brief);
        if (d.state == Download.State.SAVING && d.speed > 0 && d.bytes > 0 && !u.tight() && detail.getWidth() > 0 &&
                detail.getPaint().measureText(text.toString()) > detail.getWidth()) text = Say.brief(u.a, d);
        set(detail, text);
        detail.setVisibility(text.length() == 0 ? GONE : VISIBLE);
        boolean moving = d.state.active();
        // Figures change many times a second: they must never move the row below.
        int lines = moving && d.state != Download.State.WAITING ? u.tight() ? 2 : 1 : 0;
        title.setSingleLine(moving && !u.tight());
        title.setMaxLines(u.tight() ? 3 : moving ? 1 : 2);
        detail.setMinLines(lines);
        detail.setMaxLines(lines == 0 ? u.tight() ? 9 : 4 : lines);
        tide.setVisibility(moving ? VISIBLE : GONE);
        if (moving) {
            tide.still(d.state == Download.State.WAITING);
            tide.set(d.progress());
        }
        boolean fresh = old == null || old.id != d.id;
        if (fresh || old.files.isEmpty() != d.files.isEmpty() || !old.origin.equals(d.origin) || (old.state == Download.State.FAILED) != failed)
            picture(d, failed);
        // Asking again for a post that is gone brings nothing: that row can only leave.
        boolean lost = failed && !d.canRetry() && !d.need.browser();
        String next = moving ? "close" : lost ? "leave" : failed && d.need.browser() || d.state.asks() ? "next" : failed || d.state == Download.State.PARTIAL ? "refresh" : d.state == Download.State.DONE ? "over" : "";
        if (!next.equals(verb)) {
            verb = next;
            action.setVisibility(next.isEmpty() ? GONE : VISIBLE);
            boolean arrow = next.equals("next") || next.equals("over");
            action.setImportantForAccessibility(arrow ? IMPORTANT_FOR_ACCESSIBILITY_NO : IMPORTANT_FOR_ACCESSIBILITY_YES);
            if (arrow) {
                // It says that the row opens: the row itself is the button.
                u.swap(action, "next", next.equals("next") ? u.accent : u.muted, 20);
                action.setOnClickListener(null);
                action.setClickable(false);
                action.setFocusable(false);
                action.setForeground(null);
                action.setTooltipText(null);
                action.setContentDescription(null);
            } else if (!next.isEmpty()) {
                u.swap(action, lost ? "close" : next, next.equals("refresh") ? u.accent : u.muted, 22);
                CharSequence label = u.a.getText(lost ? R.string.arrivals_remove : moving ? R.string.cancel : R.string.retry);
                action.setContentDescription(label);
                action.setTooltipText(label);
                u.press(action, this::act);
                if (!fresh) u.fx.icon(action, true);
            }
        }
        if (!fresh && old.state != d.state && d.state == Download.State.DONE) {
            saved();
            u.buzzDone(this);
        }
        // Who listens gets the reason and the way out at once.
        CharSequence all = failed ? Say.row(u.a, d, false) : text;
        setContentDescription(all.length() == 0 ? title.getText() : title.getText() + ". " + all);
        // Spoken once per change of state, never for every percent.
        if (!fresh && old.state != d.state) announceForAccessibility(getContentDescription());
    }

    private void act() {
        if (shown == null) return;
        Engine e = Engine.get(u.a);
        if (shown.state.active()) e.cancel(shown.id);
        else if (verb.equals("leave")) e.remove(shown.id);
        else e.retry(shown.id);
    }

    private static void set(TextView v, CharSequence s) {
        if (!s.toString().contentEquals(v.getText())) v.setText(s);
    }

    /** The one thing on this page that bounces: the seal of a file that is home. Then the picture is enough. */
    private void saved() {
        u.fx.land(mark);
        ImageView seal = u.badge("tick", Forms.Kind.SHELL, u.sail, u.onSail, 24);
        FrameLayout.LayoutParams p = u.frame(24, 24, Gravity.BOTTOM | Gravity.END);
        p.setMargins(0, 0, -u.dp(6), -u.dp(6));
        p.setMarginEnd(-u.dp(6));
        mark.addView(seal, p);
        u.fx.seal(seal);
        seal.postDelayed(() -> {
            if (!u.fx.enabled()) { mark.removeView(seal); return; }
            u.fx.move(seal, Motion.EFFECT).alpha(0).scaleX(.7f).scaleY(.7f).setListener(u.fx.once(seal, () -> mark.removeView(seal))).start();
        }, 2600);
    }

    private void picture(Download d, boolean failed) {
        mark.removeAllViews();
        // With very large words only a real picture keeps its place.
        boolean bare = u.tight() && d.files.isEmpty();
        mark.setVisibility(bare ? GONE : VISIBLE);
        getChildAt(1).setVisibility(bare ? GONE : VISIBLE);
        if (bare) return;
        if (!d.files.isEmpty() && library != null) {
            Library.Item item = new Library.Item();
            Download.Saved first = d.files.get(0);
            item.uri = first.uri;
            item.mime = first.mime;
            item.video = first.video();
            item.width = first.width;
            item.height = first.height;
            item.duration = first.duration;
            ImageView photo = new ImageView(u.a);
            photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            u.clip(photo, u.high, 12);
            mark.addView(photo, u.dp(48), u.dp(48));
            library.load(photo, item, u.dp(48));
            return;
        }
        if (failed) {
            Scene why = Scene.small(u, Scene.of(d), 48).corner(12);
            mark.addView(why, u.frame(48, 48, Gravity.CENTER));
            if (mark.isLaidOut()) u.fx.fadeIn(why);
        }
        else if ("Import".equals(d.origin) || d.origin.isEmpty())
            mark.addView(u.badge("download", Forms.Kind.SHELL, u.tint, u.onTint, 48), u.frame(48, 48, Gravity.CENTER));
        else mark.addView(u.site(d.origin, 48), u.frame(48, 48, Gravity.CENTER));
    }

    /**
     * Fills box with rows for these requests, reusing the ones already there. Returns true when rows
     * were added, removed or moved.
     */
    static boolean sync(Ui u, LinearLayout box, List<Download> wanted, Library library, Host host, boolean brief) {
        boolean changed = false;
        Wake.ease(u, box);
        for (int i = box.getChildCount() - 1; i >= 0; i--) {
            DownloadRow row = (DownloadRow) box.getChildAt(i);
            boolean keep = false;
            for (Download d : wanted) keep |= row.shown != null && row.shown.id == d.id;
            if (!keep) { Wake.remove(u, box, row); changed = true; }
        }
        for (int i = 0; i < wanted.size(); i++) {
            Download d = wanted.get(i);
            DownloadRow row = null;
            for (int j = i; j < box.getChildCount(); j++) {
                DownloadRow r = (DownloadRow) box.getChildAt(j);
                if (r.shown.id != d.id) continue;
                row = r;
                if (j != i) { box.removeViewAt(j); box.addView(r, i); changed = true; }
                break;
            }
            if (row == null) {
                row = new DownloadRow(u, library, host, brief);
                box.addView(row, i, new LayoutParams(Ui.M, Ui.W));
                changed = true;
            }
            row.bind(d);
        }
        if (changed) u.regroup(box);
        return changed;
    }
}
