package io.github.hoffo1987.riva;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Every request in one panel. A tap opens one of them in place, with whatever can be done about it. */
final class Arrivals implements Engine.Watcher, Back.Step {
    private static final int[] NAMES = {R.string.arrivals_now, R.string.arrivals_ask, R.string.arrivals_today, R.string.arrivals_older};
    private final MainActivity a;
    private final Ui u;
    private final Engine engine;
    private Sheet sheet;

    private final LinearLayout list, listFoot;
    private final LinearLayout[] boxes = new LinearLayout[NAMES.length];
    private final TextView[] names = new TextView[NAMES.length];
    private final View empty, clear;

    /** The request shown alone, or -1 while the list is on screen. */
    private long one = -1;
    /** Opened on that request from outside: closing it closes the panel. */
    private boolean direct;
    private SharePanel panel;
    private LinearLayout deeds, foot;
    private Picker picker;
    private Download.State drawn;
    private Download.Problem waits;

    Arrivals(MainActivity a) {
        this.a = a;
        u = a.ui;
        engine = Engine.get(a);
        list = u.col();
        TextView title = u.title(R.string.arrivals_title, 22);
        u.pad(title, 0, 4, 0, 0);
        u.add(list, title);
        for (int i = 0; i < NAMES.length; i++) {
            names[i] = u.text(NAMES[i], 14.5f, true, u.muted);
            names[i].setAccessibilityHeading(true);
            u.pad(names[i], 0, i == 0 ? 16 : 22, 0, 10);
            u.add(list, names[i]);
            boxes[i] = u.col();
            u.add(list, boxes[i]);
        }
        empty = nothing();
        u.add(list, empty);
        listFoot = u.col();
        clear = u.button(R.string.arrivals_clear, false, engine::clearFinished);
        u.add(listFoot, clear);
    }

    void show() { start(a.getText(R.string.arrivals_title), list, listFoot); }

    /** Opens on one request, for example a post that is already in the archive. */
    void show(long id) {
        Download d = engine.find(id);
        if (d == null) { show(); return; }
        direct = true;
        one = id;
        LinearLayout content = page(d);
        start(Say.title(a, d), content, foot);
    }

    private void start(CharSequence title, View content, View footer) {
        sync(engine.all());
        sheet = a.sheet(title, content, footer, () -> {
            engine.unwatch(this);
            a.back.remove(this);
            a.root.post(() -> {
                // The page was built again with a new theme or size: come back where we were.
                if (a.ui == u || a.isDestroyed()) return;
                if (one >= 0 && engine.find(one) != null) new Arrivals(a).show(one); else new Arrivals(a).show();
            });
        });
        engine.watch(this);
    }

    @Override public void onDownloads(List<Download> all) {
        if (sheet == null || !sheet.open()) return;
        sync(all);
        if (one < 0) return;
        Download d = engine.find(one);
        if (d == null) { leave(); return; }
        if (picker != null) {
            if (!picker.answered && (d.state == Download.State.CHOOSE || d.state.active())) return;
            picker = null;
            if (!direct) { leave(); return; }
            sheet.swap(Say.title(a, d), page(d), foot);
            return;
        }
        panel.bind(d, 0);
        if (d.state != drawn || (d.patient() ? d.problem : null) != waits) answers(d);
    }

    // The list

    private static int section(Download d, long midnight) {
        return d.state.active() ? 0 : d.state.asks() ? 1 : d.updated >= midnight ? 2 : 3;
    }

    private void sync(List<Download> all) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        boolean finished = false;
        Wake.ease(u, list);
        for (int i = 0; i < NAMES.length; i++) {
            List<Download> some = new ArrayList<>();
            for (Download d : all) if (section(d, c.getTimeInMillis()) == i) some.add(d);
            DownloadRow.sync(u, boxes[i], some, a.library, d -> open(d.id), false);
            int visible = some.isEmpty() ? View.GONE : View.VISIBLE;
            names[i].setVisibility(visible);
            boxes[i].setVisibility(visible);
            finished |= i > 1 && !some.isEmpty();
        }
        empty.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        clear.setVisibility(finished ? View.VISIBLE : View.GONE);
    }

    private View nothing() {
        LinearLayout box = u.col();
        u.pad(box, 0, 10, 0, 10);
        u.add(box, Scene.of(u, Scene.Kind.HARBOR));
        u.gap(box, 20);
        u.add(box, u.text(R.string.arrivals_empty_title, 16, true, u.ink));
        u.gap(box, 4);
        u.add(box, u.text(R.string.arrivals_empty, 14.5f, false, u.muted));
        return box;
    }

    // One request

    private void open(long id) {
        Download d = engine.find(id);
        if (d == null) return;
        one = id;
        a.back.push(this);
        if (d.state == Download.State.CHOOSE) choose(); else sheet.swap(Say.title(a, d), page(d), foot);
    }
    @Override public void back() { leave(); }

    private void leave() {
        if (direct) { sheet.close(); return; }
        a.back.remove(this);
        one = -1;
        picker = null;
        sheet.swap(a.getText(R.string.arrivals_title), list, listFoot);
    }

    private void choose() {
        picker = new Picker(u, engine, one).then(() -> {}, () -> engine.cancel(one));
        Picker p = picker;
        p.turn = () -> sheet.swap(p.content(), p.footer());
        sheet.swap(a.getText(R.string.pick_title), p.content(), p.footer());
    }

    private LinearLayout page(Download d) {
        LinearLayout box = u.col();
        if (!direct) {
            ImageView up = u.action("back", R.string.arrivals_back, this::leave);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(u.dp(48), u.dp(48));
            p.setMarginStart(-u.dp(12));
            p.bottomMargin = u.dp(2);
            box.addView(up, p);
        }
        panel = new SharePanel(u, a.library);
        u.add(box, panel);
        panel.bind(d, 0);
        if (!d.caption.isEmpty()) {
            TextView words = u.text(d.caption, 14.5f, false, u.ink);
            words.setMaxLines(3);
            words.setEllipsize(TextUtils.TruncateAt.END);
            u.pad(words, 0, 14, 0, 0);
            u.add(box, words);
        }
        deeds = u.col();
        u.add(box, deeds);
        foot = u.col();
        answers(d);
        return box;
    }

    private void answers(Download d) {
        drawn = d.state;
        waits = d.patient() ? d.problem : null;
        boolean files = !d.files.isEmpty();
        deeds.removeAllViews();
        if (d.files.size() > 1) u.add(deeds, strip(d));
        List<View> rows = new ArrayList<>();
        boolean over = d.state.over(), fails = d.state == Download.State.FAILED || d.state == Download.State.CANCELED;
        if (d.page != null) {
            rows.add(deed("open", R.string.share_post, 0, () -> post(d)));
            rows.add(deed("link", R.string.arrivals_copy, 0, () -> copy(d)));
            if (d.state == Download.State.DONE) rows.add(deed("download", R.string.share_again, 0, () -> again(d)));
        }
        if (over) rows.add(deed("close", R.string.arrivals_remove, files ? R.string.arrivals_stay : 0, () -> engine.remove(d.id)));
        if (!rows.isEmpty()) {
            u.gap(deeds, 18);
            u.add(deeds, u.group(rows.toArray(new View[0])));
        }

        View quiet = null, act;
        if (waits != null) {
            act = u.button(waits == Download.Problem.METERED ? R.string.motore_now : R.string.motore_try, true, () -> engine.anyway(d.id));
            quiet = u.plain(R.string.arrivals_stop, () -> engine.cancel(d.id));
        } else if (d.state.active()) act = u.button(R.string.arrivals_stop, false, () -> engine.cancel(d.id));
        else if (d.state == Download.State.CHOOSE) act = u.button(R.string.arrivals_choose, true, this::choose);
        else if (files) {
            act = u.button(R.string.open, true, () -> view(d, 0));
            if (d.state == Download.State.KNOWN) quiet = u.plain(R.string.share_again, () -> again(d));
            else if (d.state == Download.State.PARTIAL) quiet = u.plain(R.string.retry, () -> engine.retry(d.id));
        } else act = fails && d.need.browser() ? u.button(R.string.story_open, true, () -> { sheet.close(); Browser.open(a, "Instagram", d.page); })
                : fails && helps(d) ? u.button(R.string.retry, true, () -> engine.retry(d.id)) : u.button(R.string.share_close, false, () -> sheet.close());
        SharePanel.foot(u, foot, quiet, act);
    }
    /** Whether asking again can change the answer. */
    private static boolean helps(Download d) {
        switch (d.problem) {
            case PRIVATE: case GONE: case RIGHTS: case CHANGED: case UNSUPPORTED: return false;
            default: return true;
        }
    }

    /** What this request has brought, in the order of the post. The last picture speaks for the ones that do not fit. */
    private View strip(Download d) {
        LinearLayout row = u.row();
        row.setPadding(0, u.dp(18), 0, 0);
        int n = d.files.size(), shown = Math.min(n, u.tight() ? 3 : 4);
        boolean rtl = a.root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < shown; i++) {
            Library.Item item = SharePanel.item(d.files.get(i));
            FrameLayout cell = new FrameLayout(a);
            ImageView v = new ImageView(a);
            v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cell.addView(v, Ui.M, Ui.M);
            if (i == shown - 1 && n > shown) {
                TextView more = u.text("+" + (n - shown), 16, true, 0xffffffff);
                more.setGravity(Gravity.CENTER);
                more.setBackgroundColor(0x9a101022);
                cell.addView(more, Ui.M, Ui.M);
            }
            float s = u.dp(i == 0 ? 28 : 6), e = u.dp(i == shown - 1 ? 28 : 6), l = rtl ? e : s, r = rtl ? s : e;
            GradientDrawable shape = u.shape(u.high, 0);
            shape.setCornerRadii(new float[]{l, l, r, r, r, r, l, l});
            cell.setBackground(shape);
            cell.setClipToOutline(true);
            cell.setContentDescription(a.getString(item.video ? R.string.pick_video : R.string.pick_photo, i + 1, n));
            cell.setAccessibilityDelegate(Ui.BUTTON);
            int at = i;
            u.press(cell, () -> view(d, at));
            if (i > 0) u.gap(row, 3);
            row.addView(cell, new LinearLayout.LayoutParams(0, u.dp(112), 1));
            a.library.load(v, item, u.dp(140));
        }
        return row;
    }

    private View deed(String icon, int label, int note, Runnable act) {
        LinearLayout row = u.row();
        row.setBackground(u.shape(u.surface, 28));
        row.setMinimumHeight(u.dp(60));
        u.pad(row, 18, 10, 18, 10);
        u.add(row, u.icon(icon, u.onTint, 22), 24, 24);
        u.gap(row, 16);
        LinearLayout words = u.col();
        words.setGravity(Gravity.CENTER_VERTICAL);
        u.add(words, u.text(label, 16, true, u.ink));
        if (note != 0) {
            u.gap(words, 2);
            u.add(words, u.text(note, 13.5f, false, u.muted));
        }
        u.flex(row, words);
        row.setScreenReaderFocusable(true);
        row.setAccessibilityDelegate(Ui.BUTTON);
        u.press(row, act);
        return row;
    }

    private void view(Download d, int index) {
        sheet.close();
        new Thread(() -> {
            List<Library.Item> found = Library.of(a, d.files);
            a.root.post(() -> {
                if (a.isDestroyed()) return;
                if (found.isEmpty()) { a.snack(R.string.viewer_gone); return; }
                a.view(found, Math.min(index, found.size() - 1), null);
                // "Already in the archive" was a question, and this was the answer.
                if (d.state == Download.State.KNOWN) engine.remove(d.id);
            });
        }, "Riva files").start();
    }
    private void again(Download d) {
        if (d.state == Download.State.KNOWN) { engine.retry(d.id); return; }
        one = engine.again(d.page, false);
        Download fresh = engine.find(one);
        if (fresh == null) { leave(); return; }
        sheet.swap(Say.title(a, fresh), page(fresh), foot);
    }
    private void post(Download d) {
        try { a.startActivity(ShareActivity.post(d.page)); }
        catch (ActivityNotFoundException none) { a.snack(R.string.share_no_app); }
    }
    private void copy(Download d) {
        try {
            a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(a.getText(R.string.app_name), d.page));
            // From Android 13 the system itself confirms every copy.
            if (Build.VERSION.SDK_INT < 33) a.snack(R.string.arrivals_copied);
        } catch (RuntimeException unavailable) { /* Another app holds the clipboard badly. */ }
    }
}
