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
    /** On Home a failure is one line and the site, the reason is a tap away. */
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
        setMinimumHeight(u.dp(84));
        u.pad(this, 16, 14, 8, 14);
        mark = new FrameLayout(u.a);
        u.add(this, mark, 52, 52);
        u.gap(this, 14);
        LinearLayout words = u.col();
        u.flex(this, words);
        title = u.one("", 16, true, u.ink);
        u.add(words, title);
        detail = u.text("", 13.5f, false, u.muted);
        detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
        u.pad(detail, 0, 3, 0, 0);
        u.add(words, detail);
        tide = new Tide(u, false);
        u.add(words, tide);
        ((LayoutParams) tide.getLayoutParams()).topMargin = u.dp(3);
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
        boolean failed = d.state == Download.State.FAILED, small = failed && brief;
        int line = small ? Scene.brief(d) : 0;
        set(title, line != 0 ? u.a.getText(line) : Say.title(u.a, d));
        CharSequence text = Say.detail(u.a, d);
        if (d.state == Download.State.SAVING && d.speed > 0 && d.bytes > 0 && !u.tight() && detail.getWidth() > 0 &&
                detail.getPaint().measureText(text.toString()) > detail.getWidth()) text = Say.brief(u.a, d);
        CharSequence below = small ? d.local() ? u.a.getText(R.string.archive_phone) : d.author.isEmpty() ? d.origin : "@" + d.author : text;
        set(detail, below);
        detail.setVisibility(below.length() == 0 ? GONE : VISIBLE);
        setMinimumHeight(u.dp(small ? 70 : 84));
        u.pad(this, 16, small ? 9 : 14, 8, small ? 9 : 14);
        boolean moving = d.state.active();
        // Figures change many times a second: they must never move the row below.
        int lines = moving && d.state != Download.State.WAITING ? u.tight() ? 2 : 1 : 0;
        title.setSingleLine(moving);
        title.setMaxLines(moving ? 1 : 2);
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
        String next = moving ? "close" : lost ? "leave" : failed && d.need.browser() || d.state.asks() ? "next" : failed || d.state == Download.State.PARTIAL ? "refresh" : "";
        if (!next.equals(verb)) {
            verb = next;
            action.setVisibility(next.isEmpty() ? GONE : VISIBLE);
            if (!next.isEmpty()) {
                u.swap(action, lost ? "close" : next, moving || lost ? u.muted : u.accent, 22);
                CharSequence label = u.a.getText(lost ? R.string.arrivals_remove : moving ? R.string.cancel : next.equals("refresh") ? R.string.retry : R.string.open);
                action.setContentDescription(label);
                action.setTooltipText(label);
                u.press(action, this::act);
                if (!fresh) u.fx.icon(action, true);
            }
        }
        if (!fresh && old.state != d.state && d.state == Download.State.DONE) {
            u.fx.land(mark);
            u.buzzDone(this);
        }
        setContentDescription(title.getText() + ". " + (small && below.length() > 0 ? below + ". " : "") + text);
        // Spoken once per change of state, never for every percent.
        if (!fresh && old.state != d.state) announceForAccessibility(getContentDescription());
    }

    private void act() {
        if (shown == null) return;
        Engine e = Engine.get(u.a);
        if (shown.state.active()) e.cancel(shown.id);
        else if (verb.equals("next")) host.open(shown);
        else if (verb.equals("leave")) e.remove(shown.id);
        else e.retry(shown.id);
    }

    private static void set(TextView v, CharSequence s) {
        if (!s.toString().contentEquals(v.getText())) v.setText(s);
    }

    private void picture(Download d, boolean failed) {
        mark.removeAllViews();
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
            u.clip(photo, u.high, 16);
            mark.addView(photo, u.dp(52), u.dp(52));
            library.load(photo, item, u.dp(52));
            return;
        }
        if (failed) {
            Scene why = Scene.small(u, Scene.of(d), 52);
            mark.addView(why, u.frame(52, 52, Gravity.CENTER));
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
                if (box.isLaidOut() && u.fx.enabled()) {
                    // The others make room first.
                    row.setAlpha(0);
                    row.setTranslationY(u.dp(16));
                    u.fx.move(row, Motion.SOFT).setStartDelay(70).alpha(1).translationY(0).start();
                }
            }
            row.bind(d);
        }
        if (changed) u.regroup(box);
        return changed;
    }
}
