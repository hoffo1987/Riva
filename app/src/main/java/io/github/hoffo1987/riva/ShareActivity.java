package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.storage.StorageManager;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The panel over the app a post is shared from. It starts the work, shows it, and gives the app back. */
public final class ShareActivity extends Activity implements Engine.Watcher {
    /** Files in one share. Same limit as the file picker. */
    private static final int MOST = 100;
    /** How long the panel stays when nothing needs an answer: work under way, a line to read, a slow lookup. */
    private static final int STAY = 2500, READ = 4200, SLOW = 9000, DONE = 3400;

    private Ui ui;
    private Back back;
    private FrameLayout root;
    private Library library;
    private Engine engine;
    private Sheet sheet;
    private SharePanel panel;
    private LinearLayout foot;
    private Ebb ebb;
    private Picker picker;
    private final Rect bars = new Rect();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable leave = this::leave;

    private String link;
    /** All the posts of the text, link included. */
    private ArrayList<String> links = new ArrayList<>();
    /** How many of them this share has put in line, when they are more than one. */
    private int queued;
    private final ArrayList<Uri> files = new ArrayList<>();
    /** The link leads to a known site but not to a post. Or there are more files than one share may hold. */
    private boolean page, many;
    private long id = -1, deadline;
    private Download shown;
    private boolean held, gone, stopped;

    // Life

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        if (ui != null) ui.fx.finger(e);
        return super.dispatchTouchEvent(e);
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        back = new Back(this);
        library = new Library(this);
        engine = Engine.get(this);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
        root = new FrameLayout(this);
        root.setOnApplyWindowInsetsListener((v, i) -> { insets(i); return i; });
        setContentView(root);
        dress();
        if (state != null) {
            // A share is a single request: a rebuilt panel follows it and never asks for it again.
            id = state.getLong("id", -1);
            held = state.getBoolean("held");
            link = state.getString("link");
            links = state.getStringArrayList("links");
            queued = state.getInt("queued");
            if (links == null) links = new ArrayList<>();
            if (id < 0 && link == null) { quit(); return; }
        } else if ((getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) { quit(); return; }
        else read(getIntent());
        if (id >= 0) show(engine.find(id));
        else accept();
        engine.watch(this);
    }

    private void dress() {
        ui = new Ui(this);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            // What is behind the clock belongs to another app and is dimmed: light icons always read.
            int bottom = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (c != null) c.setSystemBarsAppearance(ui.dark ? 0 : bottom, bottom | WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
        } else {
            View d = getWindow().getDecorView();
            int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            d.setSystemUiVisibility(d.getSystemUiVisibility() & ~light | (ui.dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        }
    }

    @SuppressWarnings("deprecation")
    private void insets(WindowInsets i) {
        if (Build.VERSION.SDK_INT >= 30) {
            Insets b = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            bars.set(b.left, b.top, b.right, b.bottom);
        } else bars.set(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getStableInsetBottom());
        if (sheet != null) sheet.insets(bars);
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (gone) return;
        drop();
        dress();
        // The panel was already here: only its shape is new.
        boolean motion = ui.motion;
        ui.motion = false;
        if (id >= 0) show(engine.find(id)); else accept();
        main.post(() -> ui.motion = motion);
    }
    private void drop() {
        if (sheet != null) back.remove(sheet);
        root.removeAllViews();
        sheet = null;
        panel = null;
        picker = null;
        shown = null;
        main.removeCallbacks(leave);
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (isFinishing()) {
            // It arrived while the last panel was leaving. Only a new screen can show it, and pass on its right to read files.
            try {
                startActivity(i.setClass(this, ShareActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
                return;
            } catch (RuntimeException refused) { /* It is still accepted below, without a panel. */ }
        }
        setIntent(i);
        // The previous request goes on by itself. The panel now speaks of the new one, unless it is already on its way out.
        forget();
        if (gone || sheet != null && !sheet.open()) drop();
        picker = null;
        shown = null;
        gone = held = false;
        id = -1;
        queued = 0;
        read(i);
        accept();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong("id", id);
        out.putBoolean("held", held);
        if (id < 0) out.putString("link", link);
        if (id < 0) out.putStringArrayList("links", links);
        out.putInt("queued", queued);
    }
    @Override protected void onStart() {
        super.onStart();
        stopped = false;
        engine.foreground(true);
    }
    @Override protected void onStop() {
        super.onStop();
        stopped = true;
        engine.foreground(false);
        // Nothing of Riva may wait on top of the other app, except an open choice.
        if (picker == null) quit();
    }
    @Override protected void onDestroy() {
        gone = true;
        engine.unwatch(this);
        main.removeCallbacksAndMessages(null);
        library.close();
        super.onDestroy();
    }
    /** Up to Android 12. Later the system asks Back itself. */
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { if (!back.pop()) quit(); }

    /** A finger or a key on the panel means the person is reading it. */
    @Override public void onUserInteraction() {
        super.onUserInteraction();
        held = true;
        stay();
    }

    // What was shared. The sender is another app: any field can be missing, wrong or hostile.

    private void read(Intent i) {
        link = null;
        links.clear();
        page = many = false;
        files.clear();
        try {
            String type = i.getType() == null ? "" : i.getType().toLowerCase(Locale.ROOT);
            boolean media = type.startsWith("image/") || type.startsWith("video/");
            ClipData clip = i.getClipData();
            offer(i.getCharSequenceExtra(Intent.EXTRA_TEXT));
            for (int n = 0; clip != null && n < Math.min(20, clip.getItemCount()); n++) {
                offer(clip.getItemAt(n).getText());
                Uri uri = clip.getItemAt(n).getUri();
                if (uri != null && "https".equals(uri.getScheme())) offer(uri.toString());
            }
            if (i.getData() != null) offer(i.getData().toString());
            offer(i.getCharSequenceExtra(Intent.EXTRA_SUBJECT));
            String html = i.getStringExtra(Intent.EXTRA_HTML_TEXT);
            if (html != null) offer(html.replace("&amp;", "&"));
            // A picture next to a post link is its cover. A video next to a link is the thing itself.
            if (link != null && !type.startsWith("video/")) return;
            Set<Uri> found = new LinkedHashSet<>();
            Bundle extras = i.getExtras();
            Object stream = extras == null ? null : extras.get(Intent.EXTRA_STREAM);
            if (stream instanceof Uri) keep(found, (Uri) stream);
            else if (stream instanceof List) for (Object o : (List<?>) stream) if (o instanceof Uri) keep(found, (Uri) o);
            // With text, the clip only holds the thumbnail of the share sheet.
            if (found.isEmpty() && media && clip != null)
                for (int n = 0; n < clip.getItemCount(); n++) keep(found, clip.getItemAt(n).getUri());
            many = found.size() > MOST;
            if (found.isEmpty() || many) return;
            files.addAll(found);
            link = null;
        } catch (RuntimeException hostile) { /* What was read before it still counts. */ }
    }
    private void offer(CharSequence text) {
        if (text == null || link != null) return;
        links.addAll(Links.all(text));
        link = links.isEmpty() ? null : links.get(0);
        page |= link == null && Links.extract(text.subSequence(0, Math.min(16384, text.length())).toString()) != null;
    }
    /** A file path could name something private of ours, so only what another app hands over is read. */
    private void keep(Set<Uri> all, Uri uri) {
        if (uri == null || !"content".equals(uri.getScheme()) || uri.getAuthority() == null) return;
        if (uri.getAuthority().startsWith(getPackageName()) || all.size() > MOST) return;
        all.add(uri);
    }

    private void accept() {
        boolean due = false;
        for (String one : links) due |= link != null && Consent.due(this, one);
        if (queued > 0) queued();
        else if (link == null && files.isEmpty()) wrong();
        else if (due) {
            panel = null;
            picker = null;
            foot = ui.col();
            ui.add(foot, Consent.choices(ui, this::accept));
            place(getText(R.string.story_note), Consent.words(ui), foot);
        }
        else if (getSharedPreferences("riva", 0).getBoolean("autoIG", true)) start();
        else ask();
    }
    private void start() {
        held = false;
        if (link != null && links.size() > 1) {
            queued = links.size();
            engine.add(links, true);
            queued();
            return;
        }
        id = link != null ? engine.add(link, true) : engine.addFiles(new ArrayList<>(files), true);
        show(engine.find(id));
    }

    // Faces of the panel

    private void place(CharSequence title, View content, View footer) {
        if (sheet != null && sheet.open()) { sheet.swap(title, content, footer); return; }
        Sheet s = sheet = new Sheet(ui, back);
        s.insets(bars);
        s.show(root, title, content, footer, () -> { if (sheet == s) closed(); });
    }

    private void ask() {
        int n = files.size();
        CharSequence title = link != null ? links.size() < 2 ? getText(R.string.share_ask) :
                getResources().getQuantityString(R.plurals.motore_links_ask, links.size(), links.size()) : getResources().getQuantityString(R.plurals.share_ask_files, n, n);
        String origin = link != null ? site() : "Import";
        tell(title, link != null ? origin : null, link != null ? several() : SharePanel.mark(ui, origin, 60),
                ui.plain(R.string.cancel, leave), ui.button(R.string.save, true, this::start));
    }
    /** The site of all the links, or null when they come from more than one. */
    private String site() {
        String site = Links.origin(link);
        for (String one : links) if (!site.equals(Links.origin(one))) return null;
        return site;
    }
    /** Each of them goes on by itself and has its own row in Riva. This panel only says that they are in line. */
    private void queued() {
        TextView go = ui.button(R.string.share_background, false, leave);
        go.setBackground(ebb = new Ebb());
        tell(getResources().getQuantityString(R.plurals.motore_links, queued, queued), getText(R.string.motore_links_detail), several(),
                ui.plain(R.string.open, () -> go(new Intent(this, MainActivity.class).setAction(MainActivity.SHOW))), go);
        clock(READ);
    }
    private View several() {
        String site = site();
        return site == null ? ui.badge("download", Forms.Kind.SHELL, ui.tint, ui.onTint, 60) : SharePanel.mark(ui, site, 60);
    }
    private void wrong() {
        CharSequence title = getText(many ? R.string.share_many_title : page ? R.string.share_page_title : R.string.share_none_title);
        CharSequence text = many ? getString(R.string.share_many, MOST) : getText(page ? R.string.share_page : R.string.share_none);
        tell(title, text, ui.badge("info", Forms.Kind.BUOY, ui.tint, ui.onTint, 60), null, ui.button(R.string.share_close, false, leave));
    }
    private void tell(CharSequence title, CharSequence text, View mark, View quiet, View act) {
        panel = null;
        picker = null;
        foot = ui.col();
        SharePanel.foot(ui, foot, quiet, act);
        place(title, SharePanel.words(ui, title, text, mark, 60, 60), foot);
    }

    @Override public void onDownloads(List<Download> all) {
        if (id < 0 || gone) return;
        Download d = null;
        int others = 0;
        for (Download x : all) if (x.id == id) d = x; else if (x.state.active()) others++;
        show(d, others);
    }
    private void show(Download d) {
        int others = 0;
        for (Download x : engine.all()) if (x.id != id && x.state.active()) others++;
        show(d, others);
    }
    private void show(Download d, int others) {
        if (gone) return;
        if (d == null || d.state == Download.State.CANCELED) { leave(); return; }
        Download old = shown;
        shown = d;
        if (stopped && d.state != Download.State.CHOOSE) { quit(); return; }
        if (d.state == Download.State.CHOOSE && (picker == null || picker.answered)) {
            stay();
            panel = null;
            picker = new Picker(ui, engine, id).then(() -> held = false, this::cancel);
            place(getText(R.string.pick_title), picker.content(), picker.footer());
            picker.turn = () -> place(null, picker.content(), picker.footer());
            return;
        }
        // While an old answer is read again the choice stays where it is.
        if (picker != null && !picker.answered && (d.state == Download.State.CHOOSE || d.state.active())) return;
        picker = null;
        boolean first = panel == null;
        if (first) {
            panel = new SharePanel(ui, library);
            foot = ui.col();
        }
        panel.bind(d, others);
        if (first || old == null || old.id != d.id || old.state != d.state || old.problem != d.problem) {
            // The same buttons serve every step of the work, so focus and a finger on them survive.
            boolean same = !first && old != null && old.id == d.id && old.state.active() && d.state.active() &&
                    !old.patient() && !d.patient();
            if (!same) answers(d);
            if (!same && !first) for (int i = 0; i < foot.getChildCount(); i++) ui.fx.count(foot.getChildAt(i));
            if (first) place(Say.title(this, d), panel, foot);
            else if (!same && d.state != Download.State.DONE) sheet.swap(Say.title(this, d), panel, foot);
            clock(d);
        }
    }

    private void answers(Download d) {
        TextView quiet = null, act;
        switch (d.state) {
            case DONE:
                quiet = ui.plain(R.string.share_send, () -> send(d));
                act = ui.button(R.string.open, true, () -> open(d));
                break;
            case KNOWN:
                quiet = ui.plain(R.string.share_again, this::retry);
                act = ui.button(R.string.open, true, () -> open(d));
                break;
            case PARTIAL:
                quiet = ui.plain(R.string.open, () -> open(d));
                act = ui.button(R.string.retry, true, this::retry);
                break;
            case FAILED:
                quiet = ui.plain(R.string.share_close, leave);
                act = lost(d) ? null : wayOut(d);
                if (act == null) {
                    // What Riva has just said is not there cannot be the main thing to open. Whoever doubts it can look.
                    quiet = lost(d) && d.page != null ? ui.plain(R.string.share_check, () -> go(post(d.page))) : null;
                    act = ui.button(R.string.share_close, false, leave);
                }
                break;
            default:
                quiet = ui.plain(R.string.cancel, this::cancel);
                if (d.patient()) {
                    act = ui.button(d.problem == Download.Problem.METERED ? R.string.motore_now : R.string.motore_try, true, () -> {
                        held = false;
                        engine.anyway(id);
                    });
                    break;
                }
                act = ui.button(R.string.share_background, false, leave);
                act.setBackground(ebb = new Ebb());
        }
        SharePanel.foot(ui, foot, quiet, act);
    }

    /** The post was removed, or it is no longer the one of the link. */
    private static boolean lost(Download d) {
        return !d.need.browser() && (d.problem == Download.Problem.GONE || d.problem == Download.Problem.CHANGED);
    }
    /** One thing that can help. Null when the only answer is to wait. */
    private TextView wayOut(Download d) {
        if (d.need.browser()) return ui.button(R.string.story_open, true, () -> go(new Intent(this, MainActivity.class)
                .setAction(MainActivity.SHOW).putExtra("page", d.page)));
        switch (d.problem) {
            case WAIT: return null;
            case STORAGE: return ui.button(R.string.share_space, true, () -> go(new Intent(StorageManager.ACTION_MANAGE_STORAGE)));
            case LOGIN: case PRIVATE: case RIGHTS: case UNSUPPORTED:
                return d.page == null ? null : ui.button(R.string.share_post, true, () -> go(post(d.page)));
            default: return ui.button(R.string.retry, true, this::retry);
        }
    }
    static Intent post(String page) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse(page)).addCategory(Intent.CATEGORY_BROWSABLE);
    }
    private void go(Intent i) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (ActivityNotFoundException none) {
            Snack.show(ui, root, getText(R.string.share_no_app), null, null, null, bars.bottom + ui.dp(16));
            return;
        }
        quit();
    }

    private void cancel() {
        long now = id;
        id = -1;
        engine.cancel(now);
        leave();
    }
    /** For a post that is already here it means a new copy. Either way the answer is given and the panel may leave again. */
    private void retry() {
        held = false;
        engine.retry(id);
    }
    private void open(Download d) {
        startActivity(new Intent(this, MainActivity.class).setAction(MainActivity.SHOW).putExtra("download", d.id)
                .putExtra("files", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        quit();
    }
    private void send(Download d) {
        if (d.files.isEmpty()) return;
        // In a task of its own, because ours ends here.
        startActivity(send(this, d.files).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        quit();
    }
    static Intent send(Context c, List<Download.Saved> files) {
        ArrayList<Uri> uris = new ArrayList<>();
        boolean video = false, photo = false;
        for (Download.Saved f : files) {
            uris.add(f.uri);
            video |= f.video();
            photo |= !f.video();
        }
        ClipData clip = ClipData.newRawUri(null, uris.get(0));
        for (int i = 1; i < uris.size(); i++) clip.addItem(new ClipData.Item(uris.get(i)));
        Intent send = new Intent(uris.size() > 1 ? Intent.ACTION_SEND_MULTIPLE : Intent.ACTION_SEND)
                .setType(uris.size() == 1 && files.get(0).mime != null ? files.get(0).mime : video && photo ? "*/*" : video ? "video/*" : "image/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(clip);
        if (uris.size() > 1) send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        else send.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        return Intent.createChooser(send, null)
                .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, new ComponentName[]{new ComponentName(c, ShareActivity.class)});
    }

    // Leaving

    private void clock(Download d) {
        // One that waits has a reason to give, and it takes a while to read.
        clock(d.state == Download.State.LOOKING || d.state == Download.State.WAITING || d.patient() ? SLOW : d.state == Download.State.DONE ? DONE : d.state.active() ? STAY : 0);
    }
    private void clock(int wait) {
        stay();
        if (wait == 0 || held) return;
        AccessibilityManager am = getSystemService(AccessibilityManager.class);
        if (am != null) {
            // A panel that goes away while it is being read aloud is worse than one that waits.
            if (am.isTouchExplorationEnabled()) return;
            wait = am.getRecommendedTimeoutMillis(wait, AccessibilityManager.FLAG_CONTENT_TEXT | AccessibilityManager.FLAG_CONTENT_CONTROLS);
        }
        deadline = SystemClock.uptimeMillis() + wait;
        main.postDelayed(leave, wait);
        if (ebb != null) ebb.invalidateSelf();
    }
    private void stay() {
        main.removeCallbacks(leave);
        deadline = 0;
    }

    private void leave() {
        if (gone) return;
        gone = true;
        stay();
        if (sheet != null && sheet.open()) sheet.close(); else quit();
    }
    private void closed() {
        forget();
        if (shown != null && shown.id == id) Doors.follow(this, shown);
        quit();
    }
    /** The answer to "you already have it" was to go away. The request has nothing else to say. */
    private void forget() {
        if (shown != null && shown.id == id && shown.state == Download.State.KNOWN) engine.remove(id);
    }
    @SuppressWarnings("deprecation")
    private void quit() {
        gone = true;
        stay();
        if (isFinishing()) return;
        if (isTaskRoot()) finishAndRemoveTask(); else finish();
        overridePendingTransition(0, 0);
    }

    /** The button that leaves by itself: its water goes down, and comes back when the panel is touched. Sideways, or going up,
     * it would be taken for the download, which fills the sea above it. */
    private final class Ebb extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path(), front = new Path();
        private float level = 1;
        private long last;

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            long now = SystemClock.uptimeMillis();
            float goal = deadline == 0 || !ui.fx.enabled() ? 1 : Math.max(0, Math.min(1, (deadline - now) / (float) STAY));
            float dt = last == 0 || now - last > 100 ? .016f : (now - last) * .001f;
            last = now;
            boolean rising = goal > level;
            level = rising ? Math.min(goal, level + dt * 5) : goal;
            p.setColor(level < 1 ? Ui.mix(ui.tint, ui.low, .6f) : ui.tint);
            c.drawPath(shape, p);
            if (level > 0 && level < 1) {
                c.save();
                c.clipPath(shape);
                float d = ui.density, y = b.bottom - b.height() * level, crest = 2 * d * Math.min(1, 4 * level * (1.02f - level));
                front.rewind();
                front.moveTo(b.left, b.bottom);
                for (float x = b.left; x <= b.right + 4 * d; x += 4 * d)
                    front.lineTo(x, y + crest * (float) Math.sin(x / (64 * d) * 2 * Math.PI + now * .0045));
                front.lineTo(b.right + 4 * d, b.bottom);
                p.setColor(ui.tint);
                c.drawPath(front, p);
                c.restore();
            }
            if (deadline > 0 && ui.fx.enabled() || rising) invalidateSelf();
        }
        @Override protected void onBoundsChange(Rect b) {
            shape.rewind();
            float r = Math.min(ui.dp(28), b.height() / 2f);
            shape.addRoundRect(b.left, b.top, b.right, b.bottom, r, r, Path.Direction.CW);
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
