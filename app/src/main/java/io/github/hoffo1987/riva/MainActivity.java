package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.UiModeManager;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.database.ContentObserver;
import android.text.format.DateUtils;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityManager;
import android.view.textclassifier.TextClassifier;
import android.widget.FrameLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Holds the three screens, the dock and whatever covers them. Downloads live in the Engine, not here. */
public final class MainActivity extends Activity implements Dock.Host, Engine.Watcher {
    /** Opened from a notification or from the share panel, with the long extra "download". */
    static final String SHOW = "io.github.hoffo1987.riva.SHOW";
    private static final int IMPORT = 5;

    Ui ui;
    Back back;
    /** Everything is inside. Panels and the viewer are added on top of it. */
    FrameLayout root;
    Dock dock;
    Library library;
    /** Newest first. Null until the first query has answered. */
    List<Library.Item> items;
    int tab;
    /** System bars and display cutout, in pixels, without the dock. */
    final Rect bars = new Rect();
    /** Space under the keyboard, 0 while it is closed. */
    int keyboard;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Screen[] screens = new Screen[3];
    private final List<Sheet> sheets = new ArrayList<>();
    /** Pages and dock of one theme. After a change the old one stays over the new one until it has gone. */
    private Wash world;
    private FrameLayout pages;
    private List<Download> downloads = new ArrayList<>();
    private Engine engine;
    private ContentObserver observer;
    private boolean queried, again, dead;
    private long offered = -1;
    /** What the pages still to be built will restore. */
    private Bundle later;
    /** Last sent to the pages with insets(). */
    private final Rect room = new Rect();
    private final Runnable others = this::others;
    /** When a finger last left the screen: a change of color starts from there. */
    private long tapped;
    /** The page can be pushed aside to see Home under it before deciding. */
    private final Back.Step home = new Back.Step() {
        @Override public void back() { go(0); }
        @Override public void progress(float amount, boolean left) { peek(amount, left); }
        @Override public void cancel() { unpeek(); }
    };
    /** Where each page stands: 0 in front, 1 and -1 out of the way on the side of its tab. */
    private final Swell[] stand = new Swell[3];
    private Swell card;
    /** The page a back gesture is holding, or -1. */
    private int held = -1;
    private float tip;
    private Ferry ferry;
    /** The viewer in front, if any. */
    private Stage viewer;

    SharedPreferences prefs() { return getSharedPreferences("riva", 0); }

    // Life

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        shape = new Configuration(getResources().getConfiguration());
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
        if (state != null) {
            tab = state.getInt("tab");
            if (tab != 0) back.push(home);
        }
        make(state);
        if (Build.VERSION.SDK_INT >= 31) Launch.handOver(this, ui);
        observer = new ContentObserver(main) {
            @Override public void onChange(boolean self) { refresh(); }
        };
        getContentResolver().registerContentObserver(MediaStore.Downloads.EXTERNAL_CONTENT_URI, true, observer);
        engine.watch(this);
        // A screen that Android rebuilds, or that is reopened from the recent apps, brings back a request already answered.
        if (state == null && (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) accept(getIntent());
    }

    /** Builds everything for the current theme, size and language. */
    private void make(Bundle state) {
        ui = new Ui(this);
        // The system draws the launch screen before we exist. This tells it which theme to use.
        if (Build.VERSION.SDK_INT >= 31) getSystemService(UiModeManager.class).setApplicationNightMode(
                ui.mode == 1 ? UiModeManager.MODE_NIGHT_NO : ui.mode == 2 ? UiModeManager.MODE_NIGHT_YES : UiModeManager.MODE_NIGHT_AUTO);
        // And whether its picture may move: the preference can change while the app is open.
        if (Build.VERSION.SDK_INT >= 31) getSplashScreen().setSplashScreenTheme(ui.motion ? android.content.res.Resources.ID_NULL : R.style.Riva_Still);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(ui.bg));
        root.setBackgroundColor(ui.bg);
        world = new Wash(ui);
        root.addView(world, 0, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        pages = new FrameLayout(this);
        world.addView(pages, Ui.M, Ui.M);
        screens[0] = new Home(this);
        screens[1] = new Archive(this);
        screens[2] = new Settings(this);
        later = state;
        if (ferry != null) ferry.arrive();
        ferry = null;
        held = -1;
        for (int i = 0; i < 3; i++) {
            int which = i;
            if (stand[i] != null) stand[i].stop();
            stand[i] = new Swell(ui.fx, i == tab ? 0 : Integer.signum(i - tab), .88, 330, .003f, v -> seat(which));
        }
        if (card != null) card.stop();
        card = new Swell(ui.fx, 0, .86, 420, .003f, v -> { if (held >= 0) seat(held); });
        page(tab);
        dock = new Dock(ui, this);
        world.addView(dock, dock.seat());
        dock.select(tab, false);
        paint();
        spread();
        arrivalsStrip();
        screens[tab].shown();
        main.removeCallbacks(others);
        main.postDelayed(others, 600);
    }
    /** Only the page in front delays the first frame. The other two follow, or come as soon as they are needed. */
    private Screen page(int i) {
        Screen s = screens[i];
        if (s.view != null) return s;
        View v = s.build();
        v.setVisibility(i == tab ? View.VISIBLE : View.GONE);
        // Without the bay nothing on a page lies over anything that matters: it can fade without a second screen to draw on.
        if (i > 0) v.forceHasOverlappingRendering(false);
        // It gets its insets before it is in the window, when a view does not know yet which way it reads.
        v.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        pages.addView(v, Ui.M, Ui.M);
        if (later != null) s.restore(later);
        s.insets(room);
        s.downloads(downloads);
        return s;
    }
    private void others() {
        if (dead) return;
        for (int i = 0; i < 3; i++) if (screens[i].view == null) {
            page(i);
            main.postDelayed(others, 120);
            return;
        }
        later = null;
        warm();
    }
    /** One layout out of sight, so the archive opens with its tiles in place and their pictures on them. */
    private void warm() {
        View v = screens[1].view;
        if (tab == 1 || v.getVisibility() != View.GONE) return;
        v.setVisibility(View.INVISIBLE);
        main.postDelayed(() -> { if (v.getVisibility() == View.INVISIBLE) v.setVisibility(View.GONE); }, 400);
    }

    /** After a change of palette, theme, motion or language. The old pages go away over the new ones. */
    void rebuild() {
        Bundle state = new Bundle();
        onSaveInstanceState(state);
        Wash old = world;
        Ui was = ui;
        for (Sheet s : new ArrayList<>(sheets)) s.drop();
        // One that is only fading looks like the one under it. One that is still opening goes on: nothing jumps.
        for (int i = root.getChildCount() - 1, open = 0; i >= 0; i--) if (root.getChildAt(i) instanceof Wash) {
            Wash w = (Wash) root.getChildAt(i);
            if (w != old && (w.fading() || ++open > 1)) w.end();
        }
        make(state);
        ui.fx.fingerX = was.fx.fingerX;
        ui.fx.fingerY = was.fx.fingerY;
        AccessibilityManager m = getSystemService(AccessibilityManager.class);
        boolean seen = ui.fx.enabled() && old.isLaidOut(), touched = SystemClock.uptimeMillis() - tapped < 1600 && !m.isTouchExplorationEnabled() && !covered();
        if (!seen) root.removeView(old);
        else if (touched && (was.dark != ui.dark || was.palette != ui.palette)) {
            // The clock is read on the old page until the water has passed it. The other pages are built after.
            if (was.dark != ui.dark) light(!was.dark);
            main.removeCallbacks(others);
            old.open(ui, was.bg, was.fx.fingerX, was.fx.fingerY, bars.top / 2f, () -> { if (!dead && viewer == null) paint(); }, () -> {
                main.removeCallbacks(others);
                main.postDelayed(others, 80);
            });
        } else old.fade(was.bg);
        reach();
    }

    private void paint() {
        // Home has the sky behind the status bar, in the same light or dark mood as the theme.
        light(!ui.dark);
    }
    /** Dark icons in the system bars. The viewer asks for light ones and gives them back. */
    void light(boolean darkIcons) {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c == null) return;
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            c.setSystemBarsAppearance(darkIcons ? mask : 0, mask);
        } else {
            View d = getWindow().getDecorView();
            int mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            d.setSystemUiVisibility(darkIcons ? d.getSystemUiVisibility() | mask : d.getSystemUiVisibility() & ~mask);
        }
    }

    @SuppressWarnings("deprecation")
    private void insets(WindowInsets i) {
        Rect next = new Rect();
        int ime = 0;
        if (Build.VERSION.SDK_INT >= 30) {
            // The viewer hides the bars, and the page under it must not move for that.
            Insets b = Insets.max(i.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()), i.getInsets(WindowInsets.Type.displayCutout()));
            next.set(b.left, b.top, b.right, b.bottom);
            ime = i.isVisible(WindowInsets.Type.ime()) ? i.getInsets(WindowInsets.Type.ime()).bottom : 0;
        } else {
            next.set(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getStableInsetBottom());
            if (i.getSystemWindowInsetBottom() > i.getStableInsetBottom() + ui.dp(80)) ime = i.getSystemWindowInsetBottom();
        }
        if (next.equals(bars) && ime == keyboard) return;
        boolean typing = ime > 0;
        bars.set(next);
        keyboard = ime;
        dock.hide(typing || covered());
        spread();
    }
    private void spread() {
        if (dock == null) return;
        dock.insets(bars);
        Rect page = new Rect(bars);
        // The dock stands where reading starts, and a Rect knows only left and right.
        if (dock.upright()) { if (rtl()) page.right += dock.reach(); else page.left += dock.reach(); }
        else page.bottom += dock.reach();
        if (keyboard > 0) page.bottom = keyboard;
        room.set(page);
        for (Screen s : screens) if (s.view != null) s.insets(page);
        Rect sheet = new Rect(bars);
        sheet.bottom = Math.max(bars.bottom, keyboard);
        for (Sheet s : sheets) s.insets(sheet);
    }

    boolean rtl() { return getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL; }

    private Configuration shape;
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        int what = shape == null ? ~0 : shape.diff(c);
        shape = new Configuration(c);
        // Choosing a theme here makes Android announce it too, a moment later: by then the pages already have it.
        if (what == ActivityInfo.CONFIG_UI_MODE && new Ui(this).dark == ui.dark) return;
        rebuild();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        for (Screen s : screens) if (s != null) {
            if (s.view != null) s.save(out);
            else if (later != null) {
                // Not built yet: what it would have restored goes on to the next time.
                Bundle kept = new Bundle(later);
                kept.putAll(out);
                out.putAll(kept);
            }
        }
        out.putInt("tab", tab);
    }
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        accept(i);
    }
    @Override protected void onStart() {
        super.onStart();
        engine.foreground(true);
        refresh();
    }
    @Override protected void onStop() {
        engine.foreground(false);
        ((Home) screens[0]).calm();
        for (int i = root.getChildCount() - 1; i >= 0; i--) if (root.getChildAt(i) != world && root.getChildAt(i) instanceof Wash) ((Wash) root.getChildAt(i)).end();
        super.onStop();
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) offer();
    }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        ui.fx.finger(e);
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) tapped = SystemClock.uptimeMillis();
        return super.dispatchTouchEvent(e);
    }
    /** Up to Android 12. Later the system asks Back itself. */
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { if (!back.pop()) super.onBackPressed(); }
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        library.trim(level);
    }
    @Override protected void onDestroy() {
        dead = true;
        engine.unwatch(this);
        getContentResolver().unregisterContentObserver(observer);
        worker.shutdownNow();
        library.close();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void accept(Intent i) {
        if (Doors.enter(this, i) || i == null || !SHOW.equals(i.getAction())) return;
        i.setAction(Intent.ACTION_MAIN);
        String page = i.getStringExtra("page");
        if (page != null) {
            // A story that only the person can open, from the panel over another app.
            if (!"Instagram".equals(Links.origin(page)) || Links.mediaKey(page) == null) return;
            clear();
            Browser.open(this, "Instagram", page);
            return;
        }
        Download d = engine.find(i.getLongExtra("download", -1));
        if (d == null) arrivals();
        else if (i.getBooleanExtra("files", false) && !d.files.isEmpty()) files(d);
        else open(d);
    }

    // Places

    @Override public void go(int next) {
        if (next == tab) { screens[tab].top(); return; }
        int old = tab;
        tab = next;
        dock.select(next, true);
        View from = screens[old].view, to = page(next).view;
        screens[old].hidden();
        boolean seen = to.getVisibility() == View.VISIBLE;
        to.setVisibility(View.VISIBLE);
        screens[next].shown();
        if (!ui.fx.enabled()) {
            for (int i = 0; i < 3; i++) stand[i].jump(Integer.signum(i - next));
            from.setVisibility(View.GONE);
        } else {
            // A page still on its way out turns round from where it is.
            if (!seen) stand[next].jump(next > old ? 1 : -1);
            stand[next].to(0);
            for (int i = 0; i < 3; i++) if (i != next && screens[i].view != null && screens[i].view.getVisibility() == View.VISIBLE) aside(i, next);
            if (held < 0) share(old, next);
            else card.to(0, card.velocity, this::drop);
        }
        if (tab == 0) back.remove(home); else back.push(home);
        arrivalsStrip();
    }
    private void aside(int i, int front) {
        stand[i].away(Integer.signum(i - front), stand[i].velocity, () -> {
            if (tab != i && held != i) screens[i].view.setVisibility(View.GONE);
        });
    }
    /** Follows its springs. Pages cross each other in the middle, where neither is quite there. */
    private void seat(int i) {
        View v = screens[i].view;
        if (v == null) return;
        float x = stand[i].value, away = Math.abs(x), lift = i == held ? card.value : 0;
        int way = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1 : 1;
        float aside = x * way * Math.min(ui.dp(220), root.getWidth() * .34f) + lift * tip * ui.dp(26);
        if (i == 0) ((Home) screens[0]).drift(aside); else v.setTranslationX(aside);
        v.setAlpha(Math.max(0, Math.min(1, (.66f - away) / .5f)));
        v.setScaleX(1 - .07f * lift);
        v.setScaleY(1 - .07f * lift);
    }

    /** The files on the shelf of Home are the first ones of the archive: the same pictures go from one to the other. */
    private void share(int from, int to) {
        if (ferry != null && !ferry.over()) {
            if (from + to == 1) { ferry.turn(ferry.home == to); return; }
            ferry.arrive();
        }
        ferry = null;
        if (from + to != 1 || items == null || items.isEmpty()) return;
        View page = screens[to].view;
        page.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                pages.getViewTreeObserver().removeOnPreDrawListener(this);
                if (dead || tab != to || page.getParent() != pages) return true;
                Ferry f = new Ferry(ui, pages, from);
                for (int i = 0; i < Math.min(8, items.size()); i++) {
                    View shelf = ((Home) screens[0]).shelved(i), cell = ((Archive) screens[1]).seen(items.get(i));
                    f.take(from == 0 ? shelf : cell, from == 0 ? cell : shelf);
                }
                if (f.leave()) ferry = f;
                if (to == 1) ((Archive) screens[1]).wave();
                return true;
            }
        });
    }

    // The back gesture from Archive and Settings

    private void peek(float amount, boolean left) {
        if (!ui.fx.enabled()) return;
        if (held < 0) {
            held = tab;
            View over = screens[tab].view, under = page(0).view;
            if (ferry != null) ferry.arrive();
            under.setVisibility(View.VISIBLE);
            // On its own the page has no background: the root paints it.
            over.setBackgroundColor(ui.bg);
            over.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), ui.dp(34) * Math.max(0, Math.min(1, card.value * 3)));
                }
            });
            over.setClipToOutline(true);
            over.setTranslationZ(ui.dp(12));
        }
        tip = left ? 1 : -1;
        stand[0].jump(-.15f * (1 - amount));
        card.jump(amount);
        screens[held].view.invalidateOutline();
        dock.lean(0, amount);
    }
    private void unpeek() {
        if (held < 0) return;
        dock.lean(0, 0);
        stand[0].to(-.15f);
        card.to(0, card.velocity, () -> {
            drop();
            if (tab != 0) { stand[0].jump(-1); screens[0].view.setVisibility(View.GONE); }
        });
    }
    private void drop() {
        if (held < 0) return;
        View v = screens[held].view;
        v.setBackground(null);
        v.setClipToOutline(false);
        v.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        v.setTranslationZ(0);
        int was = held;
        held = -1;
        seat(was);
        if (was != tab && !stand[was].running()) v.setVisibility(View.GONE);
    }

    /** A viewer or a browser hides the pages. Panels do not count: the dock stays under them. */
    boolean covered() {
        for (int i = 0; i < root.getChildCount(); i++) if (root.getChildAt(i) instanceof Cover && !((Cover) root.getChildAt(i)).leaving()) return true;
        return false;
    }
    /** Marks a full-screen view added to root. */
    interface Cover { default boolean leaving() { return false; } }
    /** Everything under a picture steps back while it is in front: 0 in its place, 1 far. */
    void recede(float amount) {
        pages.setPivotX(pages.getWidth() / 2f);
        pages.setPivotY(pages.getHeight() * .46f);
        pages.setScaleX(1 - .07f * amount);
        pages.setScaleY(1 - .07f * amount);
    }
    void cover(View v) {
        root.addView(v, Ui.M, Ui.M);
        reach();
        root.requestApplyInsets();
    }
    /** Now, while v still flies away: a panel that opens meanwhile notes how the pages are, and leaves them so. */
    void reveal(View v) {
        Guide.below(this, v, true);
        reach();
    }
    void uncover(View v) {
        Guide.below(this, v, true);
        root.removeView(v);
        reach();
        dock.hide(covered() || keyboard > 0);
        paint();
        if (!covered()) viewer = null;
    }
    /** Takes away whatever is over the pages. One step back would not do: a browser has pages, a viewer its details. */
    void clear() {
        for (int i = root.getChildCount() - 1; i >= 0; i--) {
            View v = root.getChildAt(i);
            if (v instanceof Sheet) ((Sheet) v).close();
            else if (v instanceof Browser) ((Browser) v).leave();
            else if (v instanceof Guide.Page) ((Guide.Page) v).back();
            else if (v instanceof Cover && viewer != null) viewer.close(0);
        }
    }
    /** Screen readers and the keyboard only find what is on top. */
    private void reach() {
        boolean free = true;
        for (int i = root.getChildCount() - 1; i >= 0; i--) {
            View v = root.getChildAt(i);
            Guide.reach(v, free && !(v instanceof Wash && v != world));
            // What is leaving hides nothing: a panel that opens meanwhile would take note of it, and put it back at the end.
            if (v instanceof Cover ? !((Cover) v).leaving() : v instanceof Sheet && ((Sheet) v).open()) free = false;
        }
        if (covered()) dock.hide(true);
    }

    Sheet sheet(CharSequence title, View content, View footer, Runnable closed) {
        Sheet[] s = new Sheet[1];
        s[0] = new Sheet(ui, back);
        sheets.add(s[0]);
        Rect r = new Rect(bars);
        r.bottom = Math.max(bars.bottom, keyboard);
        s[0].insets(r);
        s[0].revealed = this::reach;
        s[0].show(root, title, content, footer, () -> {
            sheets.remove(s[0]);
            if (closed != null) closed.run();
        });
        return s[0];
    }
    void snack(CharSequence text, CharSequence action, Runnable act, Runnable expired) {
        Snack.show(ui, root, text, action, act, expired, bars.bottom + dock.over());
    }
    void snack(int text) { snack(getText(text), null, null, null); }

    // Downloads

    /** True when the text holds a link Riva can save. Nothing else is done with the text. */
    boolean save(String text, boolean shared) {
        List<String> links = Links.all(text);
        if (links.isEmpty()) return false;
        ((Home) page(0)).calm();
        for (String url : links) if (Consent.due(this, url)) {
            // Without an answer the link goes back to its field.
            Consent.show(this, () -> save(links, shared), () -> main.post(() -> {
                if (dead) return;
                if (tab != 0) go(0);
                ((Home) page(0)).put(String.join(" ", links));
            }));
            return true;
        }
        save(links, shared);
        if (tab != 0) go(0);
        else page(0).top();
        return true;
    }
    private void save(List<String> links, boolean shared) {
        engine.add(links, shared);
        int n = links.size();
        if (n > 1) snack(getResources().getQuantityString(R.plurals.motore_links, n, n), null, null, null);
    }

    @Override public void onDownloads(List<Download> all) {
        if (dead) return;
        dock.landed(downloads, all);
        downloads = all;
        for (Screen s : screens) if (s.view != null) s.downloads(all);
        arrivalsStrip();
        Doors.follow(this, all);
    }
    private void arrivalsStrip() {
        int count = 0;
        float sum = 0;
        boolean known = true, moving = false;
        CharSequence reason = null;
        for (Download d : downloads) if (d.state.active()) {
            count++;
            float p = d.progress();
            known &= p >= 0;
            sum += Math.max(0, p);
            moving |= d.state != Download.State.WAITING;
            if (reason == null) reason = getText(d.problem == Download.Problem.METERED ? R.string.motore_wifi_title : d.problem == Download.Problem.WAIT
                    ? R.string.motore_rest : d.problem == Download.Problem.INTERRUPTED ? R.string.engine_paused : R.string.engine_waiting);
        }
        dock.arriving(count, count > 0 && known ? sum / count : -1, tab != 0, moving, moving || count == 0 ? null : reason);
    }

    Home home() { return (Home) screens[0]; }
    Archive archive() { return (Archive) page(1); }
    Settings settings() { return (Settings) page(2); }

    /** The panel with name and profiles again, with what was being written before the screen was built anew. */
    void mine(String name, String ig, String tt) { ((Settings) page(2)).edit(name, ig, tt); }

    @Override public void arrivals() { new Arrivals(this).show(); }

    /** Whatever the person can do with this request now. */
    void open(Download d) {
        if (d.state == Download.State.CHOOSE) new Picker(ui, engine, d.id).show(this);
        else if (d.state == Download.State.KNOWN || d.files.isEmpty()) new Arrivals(this).show(d.id);
        else files(d);
    }
    private void files(Download d) {
        worker.execute(() -> {
            List<Library.Item> found = Library.of(this, d.files);
            main.post(() -> {
                if (dead) return;
                if (found.isEmpty()) { snack(R.string.viewer_gone); return; }
                view(found, 0, null);
                // "You already have it" was a question, and this was the answer.
                if (d.state == Download.State.KNOWN) engine.remove(d.id);
            });
        });
    }

    @Override public void paste() {
        offered = stamp();
        dock.offer(false);
        ClipboardManager m = getSystemService(ClipboardManager.class);
        ClipData clip = null;
        try { clip = m.getPrimaryClip(); } catch (RuntimeException unavailable) { /* Another app owns it badly. */ }
        StringBuilder text = new StringBuilder();
        for (int i = 0; clip != null && i < Math.min(20, clip.getItemCount()); i++) {
            CharSequence raw = clip.getItemAt(i).getText();
            if (raw == null && clip.getItemAt(i).getUri() != null) raw = clip.getItemAt(i).getUri().toString();
            if (raw != null) text.append(raw).append('\n');
        }
        if (save(text.toString(), false)) return;
        if (tab != 0) go(0);
        ((Home) page(0)).type(clip == null ? R.string.clip_empty : R.string.clip_no_link);
    }
    private long stamp() {
        try {
            ClipDescription d = getSystemService(ClipboardManager.class).getPrimaryClipDescription();
            return d == null ? 0 : d.getTimestamp();
        } catch (RuntimeException unavailable) { return 0; }
    }
    /** Android itself says whether the clipboard holds a link, without giving away the text. */
    private void offer() {
        if (Build.VERSION.SDK_INT < 31 || !prefs().getBoolean("clipboardOnOpen", true)) return;
        ClipDescription d;
        try { d = getSystemService(ClipboardManager.class).getPrimaryClipDescription(); }
        catch (RuntimeException unavailable) { return; }
        // What Riva itself copied is not news.
        if (d == null || getString(R.string.app_name).contentEquals(d.getLabel() == null ? "" : d.getLabel())) return;
        if (d.getTimestamp() == offered || d.getTimestamp() < System.currentTimeMillis() - 10 * DateUtils.MINUTE_IN_MILLIS) return;
        if (d.getClassificationStatus() != ClipDescription.CLASSIFICATION_COMPLETE ||
                d.getConfidenceScore(TextClassifier.TYPE_URL) < .6f) return;
        dock.offer(true);
    }

    // Archive

    void refresh() {
        if (queried) { again = true; return; }
        queried = true;
        worker.execute(() -> {
            List<Library.Item> result = null;
            try { result = Library.query(this); }
            catch (Exception unavailable) { /* Keep what is on screen. */ }
            List<Library.Item> found = result;
            // The first relative date loads the tables of the language, which takes a while.
            if (items == null && found != null && !found.isEmpty()) describe(found.get(0));
            main.post(() -> {
                queried = false;
                if (dead) return;
                if (found != null) {
                    boolean changed = !same(items, found);
                    if (changed) items = found;
                    if (changed) for (Screen s : screens) if (s.view != null) s.library();
                } else if (items == null) {
                    items = new ArrayList<>();
                    for (Screen s : screens) if (s.view != null) s.library();
                }
                if (again) { again = false; refresh(); }
            });
        });
    }

    private static boolean same(List<Library.Item> a, List<Library.Item> b) {
        if (a == null || a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            Library.Item x = a.get(i), y = b.get(i);
            if (!x.uri.equals(y.uri) || x.bytes != y.bytes || x.date != y.date || !x.name.equals(y.name) ||
                    !x.author.equals(y.author) || !x.caption.equals(y.caption) || !x.origin.equals(y.origin) ||
                    !java.util.Objects.equals(x.page, y.page)) return false;
        }
        return true;
    }

    /** from is the tile the picture grows out of, or null. */
    void view(List<Library.Item> among, int index, View from) {
        if (ferry != null) ferry.arrive();
        Stage next = new Stage(this, among, index, from);
        next.open();
        // After the old one, if any, has left its place.
        viewer = next;
    }

    String describe(Library.Item item) {
        String kind = getString(item.video ? R.string.video_from : R.string.photo_from,
                "Import".equals(item.origin) ? getString(R.string.imported) : item.origin);
        return kind + ", " + DateUtils.getRelativeTimeSpanString(item.date, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS);
    }

    /** The site in its own app when there is one, otherwise in the browser. */
    void site(String origin) {
        Doors.last(this, origin);
        Browser.open(this, origin);
    }

    void pickFiles() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"}).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(i, IMPORT); }
        catch (android.content.ActivityNotFoundException none) { snack(R.string.no_file_picker); }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (Copies.answer(this, request, result == RESULT_OK, data)) return;
        if (request != IMPORT || result != RESULT_OK || data == null) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) for (int i = 0; i < Math.min(100, data.getClipData().getItemCount()); i++)
            uris.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) uris.add(data.getData());
        if (uris.isEmpty()) return;
        engine.addFiles(uris, false);
        if (tab != 0) go(0);
    }
}
