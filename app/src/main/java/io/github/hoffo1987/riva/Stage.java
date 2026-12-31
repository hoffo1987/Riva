package io.github.hoffo1987.riva;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.DisplayCutout;
import android.view.FocusFinder;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Full-screen viewer. The picture grows out of its tile, follows the finger, and goes back where it came from. */
final class Stage implements Back.Step, StagePage.Host, StageVideo.Host {
    /** Outlives the viewer: a file may still be waiting for its undo to expire. */
    private static final ThreadPoolExecutor FILES = new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
    static { FILES.allowCoreThreadTimeOut(true); }

    final MainActivity a;
    StageTone tone;
    final StageVideo video;
    private Ui u;
    private final List<Library.Item> items;
    private int index;
    private final View from;
    private final Library.Item first;
    private final Root root;
    private final Deck deck;
    private StagePanel panel;
    private final Answer answer;
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Map<Library.Item, StagePage> pages = new IdentityHashMap<>();
    private final Rect safe = new Rect();

    private boolean opened, closing, over, controls = true, barsGone, left, resume, changed, empty, asleep;
    /** Tile whose picture is away. It stays empty while the picture is visible elsewhere. */
    private View hole;

    /** 1 on the tile, 0 on the stage. */
    private final Swell fly;
    /** 1 when there is no tile to go to: the picture sinks and fades. */
    private final Swell sink;
    private final Swell shade;
    /** Multiplies the distance made by the finger. */
    private final Swell drop;
    private float dropX, dropY, dropped, gripX, gripY;
    /** Seconds of the speed the finger left behind: a thrown picture first goes on, then turns towards its tile. */
    private final Swell toss;
    private float tossX, tossY;
    /** Drawer: 0 closed, 1 open. The picture makes room for it. */
    final Swell rise;
    /** Horizontal distance of the current page from its place, in pixels. */
    private final Swell slide;

    private final RectF base = new RectF(), now = new RectF(), goal = new RectF(), room = new RectF();
    private final float[] goalRadii = new float[8], radii = new float[8];
    private final Matrix map = new Matrix();
    /** What a tall picture loses at the top when a tile crops it, as part of all it loses. */
    private float goalLeft, goalRight, goalCut;
    private Gone last;
    private final Runnable fade = this::fade;
    private final Application.ActivityLifecycleCallbacks life = new Life();

    Stage(MainActivity a, List<Library.Item> among, int index, View from) {
        this.a = a;
        u = a.ui;
        tone = new StageTone(u);
        items = new ArrayList<>(among);
        this.index = Math.max(0, Math.min(items.size() - 1, index));
        this.from = from;
        first = items.isEmpty() ? null : items.get(this.index);
        video = new StageVideo(a, this);
        fly = new Swell(a.ui.fx, 0, .86, 400, .0008f, v -> place());
        sink = new Swell(a.ui.fx, 0, .98, 420, .002f, v -> place());
        shade = new Swell(a.ui.fx, 0, .98, 500, .002f, v -> place());
        drop = new Swell(a.ui.fx, 0, .8, 460, .001f, v -> place());
        toss = new Swell(a.ui.fx, 0, .98, 340, .0002f, v -> place());
        rise = new Swell(a.ui.fx, 0, .9, 460, .002f, v -> { panel.rise(v); place(); });
        slide = new Swell(a.ui.fx, 0, .98, 480, .5f, v -> shift());
        root = new Root();
        deck = new Deck();
        root.addView(deck, Ui.M, Ui.M);
        answer = new Answer();
        root.addView(answer, Ui.M, Ui.M);
        panel = new StagePanel(this);
        root.addView(panel, Ui.M, Ui.M);
    }

    Library.Item item() { return items.get(index); }
    StagePage page() { return pages.get(item()); }

    // Coming and going

    void open() {
        if (items.isEmpty()) return;
        // A notification can ask for a file while another one is on screen.
        for (int i = a.root.getChildCount() - 1; i >= 0; i--) if (a.root.getChildAt(i) instanceof Root) ((Root) a.root.getChildAt(i)).stage().finish();
        if (Build.VERSION.SDK_INT < 35) cutout(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES);
        a.setVolumeControlStream(AudioManager.STREAM_MUSIC);
        a.cover(root);
        a.light(false);
        a.back.push(this);
        a.registerActivityLifecycleCallbacks(life);
        panel.show(false, false);
        controls = true;
        sync(picture(from));
        panel.bind(item(), index, items.size(), false);
        shade.value = 0;
        if (tile(goal)) fly.value = 1; else sink.value = 1;
        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                enter();
                return true;
            }
        });
    }
    private void enter() {
        if (over) return;
        place();
        if (fly.value > 0) {
            hole = from;
            fly.to(0, 0, this::arrived);
        } else sink.to(0, 0, this::arrived);
        shade.to(1);
        root.postDelayed(() -> { if (!closing && controls) panel.show(true, true); }, u.fx.enabled() ? 90 : 0);
        deck.requestFocus();
        name();
    }
    private void arrived() {
        opened = true;
        // Caught by a finger before it was there: release() does the same when it is let go.
        if (drop.value == 0) { dig(null); still(true); }
        // Decoders and neighbors wait until the flight is over: they would cost it a few frames.
        begin();
        sync(null);
    }

    void close(float speed) { close(0, speed); }
    /** The speed of the finger, in pixels per second. */
    private void close(float across, float speed) {
        if (closing || over) return;
        closing = true;
        still(false);
        root.removeCallbacks(fade);
        a.back.remove(this);
        if (last != null && last.open) last.move();
        else Snack.dismiss(root);
        panel.show(false, true);
        bars(true);
        a.light(!u.dark);
        a.reveal(root);
        // The bar of the page comes back together with the picture, not after it.
        a.dock.hide(a.covered());
        video.pause();
        StagePage p = page();
        shade.to(0);
        if (p != null && !p.failed && p.content(base) && tile(goal)) {
            slide.jump(0);
            if (hole == null) hole = tile(item());
            tossX = across;
            tossY = speed;
            if (across != 0 || speed != 0) toss.to(0, 1, null);
            fly.to(1, this::finish);
        } else sink.to(1, Math.max(0, Math.min(6, speed / Math.max(1, root.getHeight() * .3f))), this::finish);
    }

    private void finish() {
        if (over) return;
        over = closing = true;
        dig(null);
        a.back.remove(this);
        root.removeCallbacks(fade);
        for (Swell s : new Swell[]{fly, sink, shade, drop, toss, rise, slide}) s.stop();
        a.unregisterActivityLifecycleCallbacks(life);
        video.release(false);
        for (StagePage p : pages.values()) p.recycle();
        pages.clear();
        pool.shutdownNow();
        if (a.isDestroyed()) return;
        still(false);
        a.recede(0);
        bars(true);
        if (Build.VERSION.SDK_INT < 35) cutout(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT);
        a.setVolumeControlStream(AudioManager.USE_DEFAULT_STREAM_TYPE);
        a.uncover(root);
        if (changed) a.refresh();
        View tile = tile(items.isEmpty() ? first : item());
        if (tile != null && tile.isShown() && tile.isFocusable()) tile.requestFocus();
    }

    private void cutout(int mode) {
        WindowManager.LayoutParams p = a.getWindow().getAttributes();
        p.layoutInDisplayCutoutMode = mode;
        a.getWindow().setAttributes(p);
    }
    /** Behind an opaque picture the page has nothing to draw, animate or read aloud. It wakes up when something lets it through. */
    private void still(boolean value) {
        if (value == asleep) return;
        asleep = value;
        for (int i = 0; i < a.root.getChildCount(); i++) {
            View v = a.root.getChildAt(i);
            if (v != root && v != a.dock && !(v instanceof Snack) && !(v instanceof Sheet)) v.setVisibility(value ? View.INVISIBLE : View.VISIBLE);
        }
    }

    // The tile

    private View tile(Library.Item item) {
        if (empty) return null;
        // The archive reuses its tiles: after a while the one that was tapped may show another file.
        if (opened && a.tab == 1) return Archive.tile(item);
        if (opened && a.tab == 0) return Home.tile(a, item);
        return item == first ? from : null;
    }

    /** Rectangle of the current tile inside this window. False when it is not on screen. */
    private boolean tile(RectF out) {
        View v = hole != null ? hole : items.isEmpty() ? null : tile(item());
        if (v == null || !v.isAttachedToWindow() || !v.isShown() || v.getWidth() == 0 || !v.getGlobalVisibleRect(new Rect())) return false;
        // Through every parent: the page behind is a little smaller while it is far.
        map.reset();
        v.transformMatrixToGlobal(map);
        root.transformMatrixToLocal(map);
        out.set(0, 0, v.getWidth(), v.getHeight());
        map.mapRect(out);
        goalLeft = goalRight = 0;
        goalCut = .5f;
        // Tiles that draw their own corners do not tell which: inner ones are the most common.
        Arrays.fill(goalRadii, u.dp(6));
        if (v instanceof ArchiveGrid.Tile) {
            System.arraycopy(((ArchiveGrid.Tile) v).radii(), 0, goalRadii, 0, 8);
            goalCut = .42f;
        } else if (v.getClipToOutline() && v.getOutlineProvider() != null) {
            Outline o = new Outline();
            Rect r = new Rect();
            v.getOutlineProvider().getOutline(v, o);
            Arrays.fill(goalRadii, Math.max(0, o.getRadius()));
            // A tile that is round on one side only has an outline larger than itself.
            if (o.getRect(r)) {
                goalLeft = Math.max(0, -r.left);
                goalRight = Math.max(0, r.right - v.getWidth());
            }
        }
        return true;
    }
    private void dig(View tile) {
        if (hole != null) hole.setAlpha(1);
        hole = tile;
        if (tile != null) tile.setAlpha(0);
    }
    /** What the tile is showing, to start from the same picture. */
    private static Drawable picture(View v) {
        if (v instanceof ImageView) {
            Drawable d = ((ImageView) v).getDrawable();
            return d instanceof RivaIcon || d == null || d.getConstantState() == null ? null : d.getConstantState().newDrawable();
        }
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            Drawable d = picture(((ViewGroup) v).getChildAt(i));
            if (d != null) return d;
        }
        return null;
    }

    /** Puts the picture where all the movements in progress want it. */
    private void place() {
        if (over || root.getWidth() == 0 || items.isEmpty()) return;
        StagePage p = page();
        if (p == null) return;
        p.content(base);
        now.set(base);
        float corner = 0, left = 0, right = 0, lift = rise.value;
        if (lift > 0) {
            panel.room(room);
            float s = Math.min(1, Math.min(room.width() / base.width(), room.height() / base.height()));
            float w = base.width() * s / 2, h = base.height() * s / 2;
            goalRoom.set(room.centerX() - w, room.centerY() - h, room.centerX() + w, room.centerY() + h);
            blend(now, goalRoom, lift);
            corner = u.dp(18) * Math.min(1, lift * 1.6f);
        }
        float k = drop.value, away = Math.max(0, dropped * k);
        if (k != 0) {
            float s = 1 - .42f * away;
            now.set(gripX + (now.left - gripX) * s + dropX * k, gripY + (now.top - gripY) * s + dropY * k,
                    gripX + (now.right - gripX) * s + dropX * k, gripY + (now.bottom - gripY) * s + dropY * k);
            corner = Math.max(corner, u.dp(26) * Math.min(1, away * 5));
        }
        float low = sink.value;
        if (low != 0) {
            float s = 1 - .12f * low, y = closing ? low * u.dp(48) + (dropY > 0 ? low * root.getHeight() * .16f : 0) : 0, cx = now.centerX(), cy = now.centerY();
            now.set(cx + (now.left - cx) * s, cy + (now.top - cy) * s + y, cx + (now.right - cx) * s, cy + (now.bottom - cy) * s + y);
            corner = Math.max(corner, u.dp(26) * Math.min(1, low * 3));
        }
        if (toss.value != 0) now.offset(tossX * toss.value, tossY * toss.value);
        Arrays.fill(radii, corner);
        float f = fly.value, solid = 1, cut = .5f, clear = Math.max(0, Math.min(1, away)), dark = Math.max(0, Math.min(1, shade.value)) * (1 - .85f * clear);
        a.recede(dark);
        if (f != 0) {
            // The page behind can move while the bars come back, so its tile is asked every time.
            tile(goal);
            blend(now, goal, f);
            float in = Math.max(0, Math.min(1, f));
            for (int i = 0; i < 8; i++) radii[i] = corner + (goalRadii[i] - corner) * in;
            left = goalLeft * in;
            right = goalRight * in;
            cut += (goalCut - .5f) * in;
            // Over its tile it is the same picture. What is written on the tile fades in and out around it.
            solid = Math.max(0, Math.min(1, (1 - f) / .012f));
        }
        if (hole != null) hole.setAlpha(solid < 1 ? 1 : 0);
        p.setAlpha(Math.max(0, Math.min(1, 1 - low)) * solid);
        if (f == 0 && corner == 0 && now.equals(base)) p.unframe(); else p.frame(now, radii, left, right, cut);
        root.shade(dark);
        if (!closing) panel.veil(Math.min(1, clear * 4));
    }
    private final RectF goalRoom = new RectF();
    private static void blend(RectF r, RectF to, float f) {
        r.set(r.left + (to.left - r.left) * f, r.top + (to.top - r.top) * f, r.right + (to.right - r.right) * f, r.bottom + (to.bottom - r.bottom) * f);
    }

    // Pages

    private float step() { return root.getWidth() + u.dp(16); }
    private int side() { return root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1 : 1; }

    /** Keeps the current page and its neighbors. start is a picture already at hand for the current one. */
    private void sync(Drawable start) {
        Set<Library.Item> wanted = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int i = index - 1; i <= index + 1; i++) if (i == index || opened && i >= 0 && i < items.size()) wanted.add(items.get(i));
        for (Library.Item i : new ArrayList<>(pages.keySet())) if (!wanted.contains(i)) discard(pages.remove(i));
        // The one being looked at is read first.
        if (!pages.containsKey(item())) add(item(), start);
        for (Library.Item i : wanted) if (!pages.containsKey(i)) add(i, null);
        shift();
    }
    private void add(Library.Item i, Drawable start) {
        StagePage p = new StagePage(a, i, this);
        pages.put(i, p);
        deck.addView(p, 0, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        p.load(pool, start);
    }
    private void discard(StagePage p) {
        p.recycle();
        deck.removeView(p);
    }
    private void shift() {
        for (int i = Math.max(0, index - 1); i <= Math.min(items.size() - 1, index + 1); i++) {
            StagePage p = pages.get(items.get(i));
            if (p != null) p.setTranslationX(slide.value + (i - index) * step() * side());
        }
    }

    boolean go(int way, float speed) {
        int next = index + way;
        if (next < 0 || next >= items.size() || closing || !opened) return false;
        if (rise.target > 0) drawer(StagePanel.Drawer.NONE);
        StagePage old = page();
        index = next;
        if (video.open()) video.leave();
        if (old.moving() != null) old.play(false);
        slide.value += way * step() * side();
        // Everything beside the current page is out of sight, so the old one goes back to its size there.
        sync(null);
        panel.bind(item(), index, items.size(), true);
        name();
        slide.to(0, speed, () -> { if (old != page()) old.reset(); });
        StagePage p = page();
        begin();
        if (p.failed) controls(true);
        return true;
    }

    /** Starts the video of this page. With a screen reader speaking, only a deliberate tap may make noise. */
    private void begin() {
        StagePage p = page();
        root.setKeepScreenOn(false);
        if (item().video && !p.failed) video.open(p, !reader());
        p.play(u.fx.enabled());
        panel.video();
        awake();
    }

    @Override public void ready(StagePage p) { if (p == page()) place(); else p.play(false); }
    @Override public void failed(StagePage p, boolean gone) {
        if (over) return;
        LinearLayout box = u.col();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(u.badge(p.item.video ? "video" : "photo", Forms.Kind.SHELL, tone.raised, tone.muted, 72), u.dp(72), u.dp(72));
        u.gap(box, 18);
        TextView title = u.text(gone ? R.string.viewer_gone : R.string.viewer_unreadable, 22, true, tone.ink);
        title.setGravity(Gravity.CENTER);
        title.setAccessibilityHeading(true);
        u.add(box, title);
        u.gap(box, 8);
        TextView more = u.text(gone ? R.string.viewer_gone_more : R.string.viewer_unreadable_more, 14.5f, false, tone.muted);
        more.setGravity(Gravity.CENTER);
        u.add(box, more);
        if (!gone) {
            u.gap(box, 20);
            u.add(box, tone.button(a.getText(R.string.viewer_elsewhere), true, this::elsewhere), Ui.W, Ui.W);
        }
        p.trouble(box);
        if (p != page()) return;
        if (rise.target > 0) settle(false, 0);
        panel.bind(item(), index, items.size(), true);
        controls(true);
        place();
        root.setAccessibilityPaneTitle(title.getText());
    }

    /** Spoken when the file changes. */
    private void name() {
        String s = a.describe(item());
        if (items.size() > 1) s += ", " + a.getString(R.string.viewer_place, index + 1, items.size());
        deck.setContentDescription(s);
        root.setAccessibilityPaneTitle(s);
    }

    // Controls

    void moved() { place(); }
    private boolean reader() {
        AccessibilityManager m = a.getSystemService(AccessibilityManager.class);
        return m != null && m.isTouchExplorationEnabled();
    }
    private void controls(boolean value) {
        if (closing) return;
        if (value != controls) {
            controls = value;
            panel.show(value, true);
            bars(value);
        }
        if (value) awake();
    }
    /** The person is doing something: the controls stay a while longer. */
    void awake() {
        root.removeCallbacks(fade);
        if (closing || over || !controls || !item().video) return;
        AccessibilityManager m = a.getSystemService(AccessibilityManager.class);
        root.postDelayed(fade, m == null ? 3200 : m.getRecommendedTimeoutMillis(3200, AccessibilityManager.FLAG_CONTENT_CONTROLS));
    }
    private void fade() {
        if (!video.moving() || rise.target > 0 || panel.held() || reader() || panel.hasFocus() || !a.hasWindowFocus()) return;
        controls(false);
    }

    @SuppressWarnings("deprecation")
    private void bars(boolean show) {
        barsGone = false;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = root.getWindowInsetsController();
            if (c == null) return;
            // From Android 12 this one still lets the back gesture work at the first swipe.
            c.setSystemBarsBehavior(Build.VERSION.SDK_INT >= 31 ? WindowInsetsController.BEHAVIOR_DEFAULT
                    : WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            if (show) c.show(WindowInsets.Type.systemBars()); else c.hide(WindowInsets.Type.systemBars());
        } else {
            View d = a.getWindow().getDecorView();
            int mask = View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            d.setSystemUiVisibility(show ? d.getSystemUiVisibility() & ~mask : d.getSystemUiVisibility() | mask);
        }
    }

    void drawer(StagePanel.Drawer which) {
        if (closing) return;
        if (which == panel.open) which = StagePanel.Drawer.NONE;
        if (which == StagePanel.Drawer.NONE) { settle(false, 0); return; }
        controls(true);
        boolean change = panel.open != StagePanel.Drawer.NONE;
        int before = change ? panel.trayHeight() : 0;
        panel.drawer(which);
        StagePage p = page();
        if (p.zoom > 1) p.zoomBy(0);
        deck.post(() -> {
            if (over || panel.open == StagePanel.Drawer.NONE) return;
            if (change) rise.jump(Math.min(1.15f, rise.value * before / panel.trayHeight()));
            rise.to(1);
        });
    }
    /** End of a movement of the drawer, wherever it was. */
    void settle(boolean up, float speed) {
        if (up) { rise.to(1, speed, null); return; }
        panel.drawer(StagePanel.Drawer.NONE);
        rise.to(0, speed, () -> {
            panel.rise(0);
            // The keyboard goes back to the picture when what it was on is gone.
            if (root.findFocus() == null) deck.requestFocus();
        });
        awake();
    }

    void toggle() {
        if (page().failed || !item().video) return;
        video.toggle();
        awake();
    }
    void mute() {
        video.mute(!StageVideo.muted);
        awake();
    }
    @Override public void video() {
        if (over || closing) return;
        panel.video();
        root.setKeepScreenOn(video.moving());
        if (video.ended()) controls(true);
        else if (video.moving() && !root.getHandler().hasCallbacks(fade)) awake();
    }
    private void skip(int way, float x, float y) {
        if (!video.open() || video.duration() <= 0) return;
        video.seek(video.position() + way * StageVideo.SKIP);
        answer.show(way, x, y);
        u.buzz(deck, HapticFeedbackConstants.CLOCK_TICK);
        awake();
    }

    // Actions

    void share() {
        if (page().failed) { say(R.string.viewer_nothing); return; }
        Intent i = new Intent(Intent.ACTION_SEND).setType(item().mime).putExtra(Intent.EXTRA_STREAM, item().uri);
        send(i, R.string.viewer_share);
    }
    void elsewhere() { send(new Intent(Intent.ACTION_VIEW).setDataAndType(item().uri, item().mime), R.string.viewer_elsewhere); }
    private void send(Intent i, int title) {
        i.setClipData(ClipData.newRawUri(item().name, item().uri));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        resume = video.playing();
        if (resume) video.pause();
        try { a.startActivity(Intent.createChooser(i, a.getText(title))); }
        catch (RuntimeException unavailable) { say(R.string.viewer_no_app); }
    }

    /** Address of the post, only when it is a plain web page. */
    String link() {
        String page = item().page;
        return page != null && page.startsWith("https://") ? page : null;
    }
    void post() {
        if (link() == null) return;
        video.pause();
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link())).addCategory(Intent.CATEGORY_BROWSABLE)); }
        catch (ActivityNotFoundException none) { say(R.string.viewer_no_app); }
    }
    void copy() {
        if (link() == null) return;
        a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Riva", link()));
        drawer(StagePanel.Drawer.NONE);
        // Android 13 and later show what has been copied.
        if (Build.VERSION.SDK_INT < 33) say(R.string.viewer_copied);
    }
    private void say(int text) { Snack.show(u, root, a.getText(text), null, null, null, panel.floor()); }

    void sound() {
        drawer(StagePanel.Drawer.NONE);
        Sound.save(a, item(), (text, sound) -> {
            CharSequence share = sound == null ? null : a.getText(R.string.motore_sound_share);
            Runnable send = sound == null ? null : () -> a.startActivity(ShareActivity.send(a,
                    Collections.singletonList(new Download.Saved(sound, "audio/mp4", 0, 0, 0, 0))));
            if (closing) a.snack(a.getText(text), share, send, null);
            else Snack.show(u, root, a.getText(text), share, send, null, panel.floor());
        });
    }

    boolean liked() { return Library.marks(a).getStringSet("likes", Collections.emptySet()).contains(item().uri.toString()); }
    void like() {
        boolean on = !liked();
        likes(item(), on);
        changed = true;
        panel.like(on, true);
        awake();
    }
    private static void likes(SharedPreferences p, Library.Item i, boolean on) {
        Set<String> all = new HashSet<>(p.getStringSet("likes", Collections.emptySet()));
        if (on ? all.add(i.uri.toString()) : all.remove(i.uri.toString())) p.edit().putStringSet("likes", all).apply();
    }
    private void likes(Library.Item i, boolean on) { likes(Library.marks(a), i, on); }

    /** The file goes to the trash of Android at once, and away for good when the line that offers to undo is gone. */
    void delete() {
        if (closing || !opened) return;
        if (rise.target > 0) settle(false, 0);
        Snack.dismiss(root);
        Library.Item item = item();
        if (video.open()) video.leave();
        StagePage old = pages.remove(item);
        last = new Gone(item, index, old.failed);
        changed = true;
        if (items.size() == 1) {
            // Nothing left to show. The line goes on in the page behind, with its undo.
            empty = true;
            pages.put(item, old);
            close(0);
            return;
        }
        items.remove(index);
        boolean forward = index < items.size();
        if (!forward) index--;
        away(old);
        slide.value = (forward ? 1 : -1) * step() * side();
        sync(null);
        panel.bind(item(), index, items.size(), true);
        name();
        slide.to(0);
        begin();
        controls(true);
        Snack.show(u, root, last.said, a.getText(R.string.viewer_undo), last::undo, last::expire, panel.floor());
    }

    /** A deleted file that can still come back. */
    private final class Gone {
        final Library.Item item;
        final int at;
        final boolean lost;
        final CharSequence said;
        final ContentResolver files = a.getContentResolver();
        boolean open = true;

        Gone(Library.Item item, int at, boolean lost) {
            this.item = item;
            this.at = at;
            this.lost = lost;
            said = a.getText(item.video ? R.string.viewer_deleted_video : R.string.viewer_deleted_photo);
            FILES.execute(() -> trash(files, item.uri, true));
        }
        void undo() {
            open = false;
            // The picture can be read again only once the file is out of the trash.
            FILES.execute(() -> {
                trash(files, item.uri, false);
                a.runOnUiThread(() -> {
                    if (a.isDestroyed()) return;
                    if (over || closing) a.refresh(); else back(item, at);
                });
            });
        }
        void expire() {
            if (!open) return;
            open = false;
            Context app = a.getApplicationContext();
            FILES.execute(() -> {
                int n = 0;
                try { n = Library.delete(app, Collections.singletonList(item)); } catch (RuntimeException refused) { /* Said below. */ }
                boolean kept = n == 0 && !lost;
                if (kept) trash(files, item.uri, false);
                else Engine.get(app).deleted(Collections.singletonList(item.uri.toString()));
                a.runOnUiThread(() -> {
                    if (a.isDestroyed()) return;
                    if (kept) a.snack(R.string.viewer_kept); else likes(item, false);
                    a.refresh();
                });
            });
        }
        /** The viewer closes, the choice stays open on the page behind. */
        void move() {
            open = false;
            Snack.dismiss(root);
            open = true;
            root.post(() -> a.snack(said, a.getText(R.string.viewer_undo), this::undo, this::expire));
        }
    }
    /** The deleted picture shrinks into the button that was pressed. */
    private void away(StagePage p) {
        p.bringToFront();
        if (!u.fx.enabled()) { discard(p); return; }
        float[] bin = new float[2];
        panel.bin(bin);
        p.setPivotX(bin[0]);
        p.setPivotY(bin[1]);
        u.fx.move(p, Motion.EFFECT).setDuration(300).scaleX(.04f).scaleY(.04f).alpha(0).setListener(u.fx.once(p, () -> discard(p))).start();
    }
    private void back(Library.Item i, int at) {
        if (video.open()) video.leave();
        int to = Math.min(at, items.size());
        items.add(to, i);
        // It comes back from the side it had left free.
        slide.value = (to <= index ? -1 : 1) * step() * side();
        index = to;
        sync(null);
        panel.bind(i, index, items.size(), true);
        name();
        slide.to(0);
        begin();
    }
    private static void trash(ContentResolver files, Uri uri, boolean value) {
        if (Build.VERSION.SDK_INT < 30) return;
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.IS_TRASHED, value ? 1 : 0);
        try { files.update(uri, v, null, null); }
        catch (RuntimeException refused) { /* The file waits where it is. */ }
    }

    // Back

    @Override public void back() {
        if (rise.target > 0) settle(false, 0);
        else close(0);
    }
    @Override public void progress(float amount, boolean fromLeft) {
        if (closing || !u.fx.enabled()) return;
        if (rise.target > 0) { rise.jump(1 - .2f * amount); rise.target = 1; return; }
        still(false);
        if (hole == null) hole = tile(item());
        gripX = root.getWidth() / 2f;
        gripY = root.getHeight() / 2f;
        dropX = (fromLeft ? 1 : -1) * amount * u.dp(26);
        dropY = amount * u.dp(30);
        dropped = amount * .62f;
        drop.jump(1);
    }
    @Override public void cancel() {
        if (rise.target > 0) rise.to(1);
        else release(0);
    }
    /** Not far enough: the picture goes back to its place. */
    private void release(float speed) {
        float pace = Math.abs(dropY) < u.dp(8) ? 0 : speed / dropY;
        drop.to(0, Math.max(-8, Math.min(8, pace)), () -> { dropped = dropX = dropY = 0; if (opened) { dig(null); still(true); } place(); });
    }

    // The app around

    private final class Life implements Application.ActivityLifecycleCallbacks {
        @Override public void onActivityStopped(Activity x) {
            left = true;
            resume = false;
            video.pause();
            video.release(true);
            for (StagePage each : pages.values()) each.hold();
            StagePage p = page();
            if (p != null) p.play(false);
        }
        @Override public void onActivityStarted(Activity x) {
            if (!left || over || closing) return;
            left = false;
            StagePage p = page();
            if (p == null) return;
            if (!p.failed) {
                // Someone may have deleted it in the meantime.
                pool.execute(() -> {
                    try (android.os.ParcelFileDescriptor f = a.getContentResolver().openFileDescriptor(p.item.uri, "r")) { /* Still there. */ }
                    catch (FileNotFoundException missing) { root.post(() -> { if (!over && !p.failed) { if (p == page()) video.leave(); failed(p, true); } }); }
                    catch (java.io.IOException | RuntimeException unclear) { /* The picture on screen is good enough. */ }
                });
                if (p.item.video) video.open(p, false);
                p.play(u.fx.enabled());
            }
            controls(true);
        }
        @Override public void onActivityResumed(Activity x) {
            // Back from the share panel, which never hides the whole viewer.
            if (resume && !over && !closing) video.play();
            resume = false;
        }
        @Override public void onActivityDestroyed(Activity x) { finish(); }
        @Override public void onActivityCreated(Activity x, Bundle b) {}
        @Override public void onActivityPaused(Activity x) {
            StagePage p = page();
            if (p != null) p.copy();
        }
        @Override public void onActivitySaveInstanceState(Activity x, Bundle b) {}
    }

    @SuppressLint("ViewConstructor")
    private final class Root extends FrameLayout implements MainActivity.Cover {
        private int backdrop;
        Root() {
            super(a);
            setWillNotDraw(false);
            setClickable(true);
        }
        Stage stage() { return Stage.this; }
        @Override public boolean leaving() { return closing; }
        void shade(float amount) {
            int next = Ui.alpha(StageTone.BACKDROP, amount);
            if (next == backdrop) return;
            backdrop = next;
            invalidate();
        }
        @Override protected void onDraw(Canvas c) { c.drawColor(backdrop); }

        @SuppressWarnings("deprecation")
        @Override public WindowInsets onApplyWindowInsets(WindowInsets i) {
            Rect r = new Rect();
            if (Build.VERSION.SDK_INT >= 30) {
                // Controls keep their place while the bars come and go.
                Insets s = Insets.max(i.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()), i.getInsets(WindowInsets.Type.displayCutout()));
                r.set(s.left, s.top, s.right, s.bottom);
                boolean seen = i.isVisible(WindowInsets.Type.statusBars());
                if (!seen && !controls) barsGone = true;
                // A swipe from the edge has called them back.
                if (seen && barsGone && !controls && !closing) post(() -> controls(true));
            } else {
                r.set(i.getStableInsetLeft(), i.getStableInsetTop(), i.getStableInsetRight(), i.getStableInsetBottom());
                DisplayCutout c = i.getDisplayCutout();
                if (c != null) r.set(Math.max(r.left, c.getSafeInsetLeft()), Math.max(r.top, c.getSafeInsetTop()),
                        Math.max(r.right, c.getSafeInsetRight()), Math.max(r.bottom, c.getSafeInsetBottom()));
            }
            safe.set(r);
            if (panel != null) panel.insets(r);
            return i;
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            shift();
            post(Stage.this::place);
        }
        /** Text size, language, theme or shape have changed: new controls around the same picture. */
        @Override protected void onConfigurationChanged(Configuration c) {
            super.onConfigurationChanged(c);
            post(() -> {
                if (over || closing) return;
                u = a.ui;
                tone = new StageTone(u);
                rise.jump(0);
                removeView(panel);
                panel = new StagePanel(Stage.this);
                addView(panel, Ui.M, Ui.M);
                panel.insets(safe);
                panel.bind(item(), index, items.size(), false);
                panel.video();
                panel.show(controls, false);
                a.dock.hide(true);
                a.light(false);
                asleep = false;
                still(opened);
                if (!controls) bars(false);
            });
        }

        @Override public View focusSearch(View focused, int direction) {
            View next = FocusFinder.getInstance().findNextFocus(this, focused, direction);
            return next != null ? next : focused;
        }
        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            // On its way back it is only a picture in flight: the page below can already be used.
            if (closing) return false;
            awake();
            return super.dispatchTouchEvent(e);
        }
        @Override public boolean dispatchKeyEvent(KeyEvent e) {
            if (closing) return true;
            boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
            int way = layout(e.getKeyCode());
            View on = findFocus();
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_ESCAPE:
                    if (down && e.getRepeatCount() == 0) back();
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    // On the wave the arrows move the video, inside the drawer they move the focus.
                    if (on instanceof StageWave || panel.open != StagePanel.Drawer.NONE) break;
                    if (down) go(way, 0);
                    return true;
                case KeyEvent.KEYCODE_SPACE:
                    if (on != null && on != deck && on != this || !item().video) break;
                    if (down && e.getRepeatCount() == 0) toggle();
                    return true;
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                    if (down && e.getRepeatCount() == 0) toggle();
                    return true;
                case KeyEvent.KEYCODE_FORWARD_DEL:
                    if (down && e.getRepeatCount() == 0) delete();
                    return true;
                case KeyEvent.KEYCODE_VOLUME_UP:
                    // Asking for more volume means wanting to hear it.
                    if (down && StageVideo.muted && video.sound) mute();
                    break;
                case KeyEvent.KEYCODE_TAB:
                    controls(true);
            }
            awake();
            return super.dispatchKeyEvent(e);
        }
        private int layout(int key) { return (key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1) * side(); }
    }

    private enum Mode { NONE, PAGE, PAN, DROP, RISE, DRAWER }

    /** The pages and every gesture on them. */
    @SuppressLint("ViewConstructor")
    private final class Deck extends FrameLayout {
        private final int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        private final GestureDetector taps;
        private final ScaleGestureDetector pinch;
        private VelocityTracker speed;
        private Mode mode = Mode.NONE;
        private float downX, downY, lastX, lastY, start;
        private boolean many;
        private long eaten;

        Deck() {
            super(a);
            setFocusableInTouchMode(true);
            setDefaultFocusHighlightEnabled(false);
            setClickable(true);
            pinch = new ScaleGestureDetector(a, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScaleBegin(ScaleGestureDetector d) {
                    return page().zoomable() && rise.target == 0 && (mode == Mode.NONE || mode == Mode.PAN);
                }
                @Override public boolean onScale(ScaleGestureDetector d) {
                    page().pinch(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                    return true;
                }
            });
            pinch.setQuickScaleEnabled(false);
            taps = new GestureDetector(a, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }
                // After a jump every further tap on the same side adds ten seconds.
                @Override public boolean onSingleTapUp(MotionEvent e) {
                    int way = third(e.getX());
                    if (!item().video || way == 0 || !answer.busy(way)) return false;
                    eaten = SystemClock.uptimeMillis();
                    skip(way, e.getX(), e.getY());
                    return true;
                }
                @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                    return SystemClock.uptimeMillis() - eaten < 700 || performClick();
                }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    if (rise.target > 0 || page().failed) return false;
                    if (!item().video) { page().doubleTap(e.getX(), e.getY()); sharpenSoon(); return true; }
                    int way = third(e.getX());
                    if (way == 0) toggle(); else skip(way, e.getX(), e.getY());
                    return true;
                }
            });
        }
        private int third(float x) { return x < getWidth() * .38f ? -1 : x > getWidth() * .62f ? 1 : 0; }
        private void sharpenSoon() { StagePage p = page(); postDelayed(() -> { if (!over) p.sharpen(pool); }, 220); }

        @Override public boolean performClick() {
            super.performClick();
            if (closing) return false;
            if (rise.target > 0) settle(false, 0);
            else controls(!controls);
            return true;
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
            super.onInitializeAccessibilityNodeInfo(n);
            n.setClassName(item().video ? "android.widget.VideoView" : ImageView.class.getName());
            n.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK,
                    a.getText(controls ? R.string.viewer_hide : R.string.viewer_show)));
            // Swiping with two fingers and the menu of actions both change file.
            if (index + 1 < items.size()) {
                n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
                n.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.viewer_next, a.getText(R.string.viewer_next)));
            }
            if (index > 0) {
                n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
                n.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.viewer_previous, a.getText(R.string.viewer_previous)));
            }
            n.setScrollable(items.size() > 1);
            if (!video.open()) return;
            n.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.viewer_forward, a.getText(R.string.viewer_forward)));
            n.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.viewer_rewind, a.getText(R.string.viewer_rewind)));
        }
        @Override public boolean performAccessibilityAction(int action, Bundle args) {
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action == R.id.viewer_next) return go(1, 0);
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD || action == R.id.viewer_previous) return go(-1, 0);
            if (action == R.id.viewer_forward) { skip(1, getWidth() * .8f, getHeight() / 2f); return true; }
            if (action == R.id.viewer_rewind) { skip(-1, getWidth() * .2f, getHeight() / 2f); return true; }
            return super.performAccessibilityAction(action, args);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            // Only the message of a broken file has something to press.
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { begin(e); return false; }
            return e.getActionMasked() == MotionEvent.ACTION_MOVE && Math.hypot(e.getX() - downX, e.getY() - downY) > slop;
        }
        private void begin(MotionEvent e) {
            downX = lastX = e.getX();
            downY = lastY = e.getY();
            many = false;
            mode = Mode.NONE;
            if (speed != null) speed.recycle();
            speed = VelocityTracker.obtain();
            if (page() != null) page().grab();
            if (slide.running() && Math.abs(slide.value) > slop) {
                // Caught while it was still moving.
                slide.stop();
                start = slide.value;
                mode = Mode.PAGE;
            }
        }

        // Single taps arrive through performClick from the detector, never on ACTION_UP.
        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (closing || page() == null) return true;
            int action = e.getActionMasked();
            if (speed == null) begin(e);
            speed.addMovement(e);
            // The second tap of a hurried double tap lands here while the picture is still growing: it asks for nothing.
            if (opened) {
                taps.onTouchEvent(e);
                pinch.onTouchEvent(e);
            }
            float x = 0, y = 0;
            int gone = action == MotionEvent.ACTION_POINTER_UP ? e.getActionIndex() : -1, n = e.getPointerCount() - (gone < 0 ? 0 : 1);
            for (int i = 0; i < e.getPointerCount(); i++) if (i != gone) { x += e.getX(i) / n; y += e.getY(i) / n; }
            switch (action) {
                case MotionEvent.ACTION_POINTER_DOWN:
                    many = true;
                    if (mode == Mode.NONE && rise.target == 0) mode = Mode.PAN;
                case MotionEvent.ACTION_POINTER_UP:
                    lastX = x;
                    lastY = y;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (mode == Mode.NONE) choose(x, y);
                    move(x, y);
                    lastX = x;
                    lastY = y;
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    speed.computeCurrentVelocity(1000, u.dp(5000));
                    end(action == MotionEvent.ACTION_CANCEL, speed.getXVelocity(), speed.getYVelocity());
                    speed.recycle();
                    speed = null;
                    mode = Mode.NONE;
                    return true;
            }
            return true;
        }

        private void choose(float x, float y) {
            float dx = x - downX, dy = y - downY, ax = Math.abs(dx), ay = Math.abs(dy);
            if (Math.max(ax, ay) < slop) return;
            StagePage p = page();
            if (!opened) {
                if (dy <= ax) return;
                mode = Mode.DROP;
            }
            else if (rise.target > 0) mode = Mode.DRAWER;
            else if (p.zoom > 1.01f && !(ax > ay * 1.4f && !p.canMove(dx) && items.size() > 1)) mode = Mode.PAN;
            else if (ax > ay) mode = Mode.PAGE;
            else mode = dy > 0 ? Mode.DROP : Mode.RISE;
            // Only the distance spent deciding is given back: a fast flick can arrive in a single event.
            downX = lastX = x - Math.copySign(Math.min(ax, slop), dx);
            downY = lastY = y - Math.copySign(Math.min(ay, slop), dy);
            start = slide.value;
            if (mode == Mode.DROP) {
                still(false);
                if (hole == null) hole = tile(item());
                gripX = x;
                gripY = y;
                dropX = dropY = dropped = 0;
                drop.jump(1);
            }
        }
        private void move(float x, float y) {
            switch (mode) {
                case PAGE:
                    float to = start + x - downX;
                    boolean next = to * side() < 0;
                    if (next ? index + 1 >= items.size() : index == 0) to = to / (1 + Math.abs(to) / (getWidth() * .22f));
                    slide.jump(to);
                    break;
                case PAN: page().pan(x - lastX, y - lastY); break;
                case DROP:
                    dropX = x - downX;
                    // Upwards it only yields a little.
                    boolean was = dropY > u.dp(120);
                    dropY = y > downY ? y - downY : (y - downY) / (1 + (downY - y) / u.dp(60));
                    // From here on letting go closes it.
                    if (was != dropY > u.dp(120)) u.buzz(deck, HapticFeedbackConstants.CLOCK_TICK);
                    dropped = Math.max(0, Math.min(1, dropY / (getHeight() * .55f)));
                    place();
                    break;
                default:
            }
        }
        private void end(boolean canceled, float vx, float vy) {
            StagePage p = page();
            switch (mode) {
                case PAGE:
                    float at = slide.value;
                    boolean flick = Math.abs(vx) > u.dp(320) && vx * at > 0, far = Math.abs(at) > getWidth() * .42f && vx * at >= -u.dp(200) * Math.abs(at);
                    if (canceled || !(flick || far) || !go(at * side() < 0 ? 1 : -1, vx)) slide.to(0, vx, null);
                    break;
                case PAN:
                    if (p.zoom < .78f) { close(0); return; }
                    if (p.zoom < 1 || many) p.rest();
                    if (p.zoom > 1 && !canceled) p.fling(vx, vy);
                    p.sharpen(pool);
                    break;
                case DROP:
                    if (!canceled && (vy > u.dp(850) || dropY > u.dp(120) && vy > -u.dp(250))) close(vx, vy);
                    else release(vy);
                    break;
                case RISE:
                    if (!canceled && downY - lastY > u.dp(36) && !page().failed) drawer(StagePanel.Drawer.DETAILS);
                    break;
                case DRAWER:
                    if (!canceled && lastY - downY > u.dp(36)) settle(false, 0);
                    break;
                default:
            }
        }
    }

    /** Rings on the water where the finger has tapped twice, with how far the video has jumped. */
    @SuppressLint("ViewConstructor")
    private final class Answer extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float x, y;
        private int way, jumps;
        private long since;

        Answer() {
            super(a);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        boolean busy(int side) { return side == way && SystemClock.uptimeMillis() - since < 720; }
        void show(int side, float atX, float atY) {
            jumps = busy(side) ? jumps + 1 : 1;
            way = side;
            x = atX;
            y = atY;
            since = SystemClock.uptimeMillis();
            invalidate();
        }
        @Override protected void onDraw(Canvas c) {
            float t = (SystemClock.uptimeMillis() - since) / 900f, d = u.density;
            if (jumps == 0 || t >= 1) return;
            if (u.fx.enabled()) {
                p.setStyle(Paint.Style.STROKE);
                p.setColor(0xffffffff);
                for (int i = 0; i < 3; i++) {
                    float q = (t * 1.25f - i * .16f) / .8f;
                    if (q <= 0 || q >= 1) continue;
                    float e = 1 - (1 - q) * (1 - q);
                    p.setAlpha(Math.round(150 * (1 - q)));
                    p.setStrokeWidth((3.4f - 2.4f * q) * d);
                    c.drawCircle(x, y, (18 + 120 * e) * d, p);
                }
            }
            String text = a.getString(way < 0 ? R.string.viewer_skip_back : R.string.viewer_skip_on, jumps * 10);
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(u.heavy);
            p.setTextSize(u.dp(20) * Math.min(1.5f, u.fontScale));
            float alpha = Math.min(1, Math.min(t * 9, (1 - t) * 4)), w = p.measureText(text) / 2 + 20 * d, h = p.getTextSize() * .62f + 9 * d;
            float cx = Math.max(safe.left + w + 14 * d, Math.min(getWidth() - safe.right - w - 14 * d, x)), cy = getHeight() * .44f;
            p.setColor(tone.panel);
            p.setAlpha(Math.round(238 * alpha));
            c.drawRoundRect(cx - w, cy - h, cx + w, cy + h, h, h, p);
            p.setColor(tone.ink);
            p.setAlpha(Math.round(255 * alpha));
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(text, cx, cy - (p.ascent() + p.descent()) / 2, p);
            postInvalidateOnAnimation();
        }
    }
}
