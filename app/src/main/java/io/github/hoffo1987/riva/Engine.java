package io.github.hoffo1987.riva;

import android.app.ActivityManager;
import android.app.AlarmManager;
import android.app.Notification;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONArray;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Owns every download of the process. Screens only watch it, and the system only keeps it awake:
 * the work goes on with neither. Every request has one writer at a time.
 */
final class Engine {
    interface Watcher {
        /** Main thread. Newest first. Never null. */
        void onDownloads(List<Download> all);
    }

    /** A running job or foreground service. Main thread only. */
    interface Keeper {
        /** False while everything waits for a network: there is nothing to stay awake for. */
        void working(boolean on);
        void done();
    }

    private static final int SLOTS = 2, HISTORY = 200, NONE = 0, ASKED = 1, REFUSED = 2;
    /** Signed addresses get old. After this long an answered choice reads the post again. */
    private static final long FRESH = 10 * 60_000L;
    private static Engine one;

    private final Context app;
    private final Store store;
    private final Notices notices;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Watcher> watchers = new CopyOnWriteArrayList<>();
    private final Runnable deliver = this::deliver, rested = this::rested;
    /** The end of a pause. The processor is only sure to be awake until this returns, so time is asked for here. */
    private final AlarmManager.OnAlarmListener bell = () -> {
        rested();
        tend();
    };
    /** The system only keeps a weak reference to it. */
    private final SharedPreferences.OnSharedPreferenceChangeListener taste = this::taste;

    // Everything below is guarded by this.
    private final Map<Long, Entry> rows = new HashMap<>();
    private boolean available = true, blocked, held, urgent, later;
    /** The network counts its data, and the person wants to save on Wi-Fi only. */
    private boolean metered, saver;
    /** Sites that asked to wait. */
    private final Map<String, Pause> pauses = new HashMap<>();
    /** When the bell rings, 0 when it does not. */
    private long ring;
    private int visible, keep;
    /** The job was asked for without a network, for files of this phone only. */
    private boolean bare;
    /** The job was asked for on a network that does not count its data. */
    private boolean strict;
    private Keeper keeper;
    // Main thread.
    private long delivered, noticed;
    private boolean noticeUp, guarded;
    /** The last value of idle() that was shown. Another process may have left its own. */
    private int resting = Integer.MIN_VALUE;

    private static final class Pause {
        /** After this many a site has said no for good, until it answers, the person tries again or a while goes by. */
        static final int ALL = 4;
        static final long REST = 10 * 60_000;
        long until;
        int times;
    }

    private static final class Entry {
        final Request r;
        Task task;
        /** Held while a pass writes files. A canceled one may still be closing its last. */
        final ReentrantLock desk = new ReentrantLock();
        Album album;
        long read;
        /** First to learn which post this is. Another request for the same post waits for it. */
        boolean owner;
        /** The person said to go on without Wi-Fi. */
        boolean anyway;
        /** A question that is read again for the person who opened it. It stays one, whatever is left. */
        boolean asked;
        /** Shared with others, and the panel over the other app only says that they are in line. The answer needs a notice. */
        boolean apart;
        Download view;
        Entry(Request r) { this.r = r; }
        Download view() {
            if (view == null) view = r.d.copy();
            return view;
        }
    }

    private static final class Failure extends Exception {
        private static final long serialVersionUID = 1L;
        final Download.Problem why;
        Failure(Download.Problem why) { super(why.name(), null, false, false); this.why = why; }
    }

    static synchronized Engine get(Context c) {
        if (one == null) {
            Engine engine = new Engine(c.getApplicationContext());
            engine.begin();
            one = engine;
        }
        return one;
    }

    private Engine(Context app) {
        this.app = app;
        store = Store.get(app);
        notices = new Notices(app);
    }

    private synchronized void begin() {
        for (Request r : store.requests()) {
            boolean active = r.active();
            r.revive();
            if (active) store.put(r);
            Entry e = new Entry(r);
            files(e);
            rows.put(r.d.id, e);
        }
        listen();
        long born = System.currentTimeMillis();
        new Thread(() -> MediaStoreIO.sweep(app, born), "Riva-sweep").start();
        guard(3000);
        pump();
        if (busy()) changed(true);
    }

    private void listen() {
        SharedPreferences prefs = app.getSharedPreferences("riva", Context.MODE_PRIVATE);
        saver = prefs.getBoolean("wifiOnly", false);
        prefs.registerOnSharedPreferenceChangeListener(taste);
        ConnectivityManager net = app.getSystemService(ConnectivityManager.class);
        try {
            available = net.getActiveNetwork() != null;
            metered = net.isActiveNetworkMetered();
            Network first = net.getActiveNetwork();
            net.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                private Network last = first;
                // What kind of network it is comes right after. Until then a new one counts as the expensive kind.
                @Override public void onAvailable(Network network) {
                    boolean known = network.equals(last);
                    last = network;
                    network(true, blocked, metered || !known);
                }
                @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities can) { network(available, blocked, counts(can)); }
                @Override public void onLost(Network network) { network(false, blocked, metered); }
                @Override public void onBlockedStatusChanged(Network network, boolean now) { network(available, now, metered); }
            }, main);
        } catch (RuntimeException unknown) { available = true; }
    }

    private static boolean counts(NetworkCapabilities can) {
        return !can.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) && !(Build.VERSION.SDK_INT >= 30 &&
                can.hasCapability(NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED));
    }

    private synchronized void network(boolean available, boolean blocked, boolean metered) {
        boolean open = usable(), limited = limited();
        this.available = available;
        this.blocked = blocked;
        this.metered = metered;
        if (open != usable() || limited != limited()) turned();
    }

    private synchronized void taste(SharedPreferences prefs, String key) {
        if (!"wifiOnly".equals(key)) return;
        boolean limited = limited();
        saver = prefs.getBoolean(key, false);
        if (limited != limited()) turned();
        changed(true);
    }

    /** No answer comes from a network that is gone. Close now instead of waiting for a timeout. */
    private void turned() {
        for (Entry e : rows.values()) if (e.task != null && !usable(e)) e.task.unplug();
        wake();
        pump();
    }

    /** Whoever was waiting counts again before anybody new is let in. */
    private void wake() {
        for (Entry e : rows.values())
            if (e.task != null && (usable(e) || e.r.d.state != Download.State.WAITING)) e.task.parked = false;
        notifyAll();
    }

    private boolean usable() { return available && !blocked && !held; }
    private boolean limited() { return saver && metered; }
    private boolean usable(Entry e) { return usable() && (e.anyway || !limited()); }

    private boolean busy() {
        for (Entry e : rows.values()) if (e.r.active()) return true;
        return false;
    }
    /** Active work that needs a network. */
    private boolean remote() {
        for (Entry e : rows.values()) if (e.r.active() && !e.r.d.local()) return true;
        return false;
    }

    /** Whether all the work left for the network waits for Wi-Fi, or would. */
    private boolean wifi() {
        boolean any = false;
        for (Entry e : rows.values()) if (saver && e.r.active() && !e.r.d.local()) {
            if (e.anyway) return false;
            any = true;
        }
        return any;
    }

    // ---- What the screens ask for ----

    /** Lookup, optional choice, save. The row is on disk before this returns. */
    long add(String link, boolean shared) { return soon(ask(link, shared, false)); }
    /** Several links at once, saved in this order. Returns the first. */
    long add(List<String> links, boolean shared) {
        long first = 0;
        synchronized (this) {
            for (String link : links) {
                long id = ask(link, shared, false);
                if (first == 0) first = id;
                Entry e = rows.get(id);
                if (e == null || !shared || links.size() < 2) continue;
                e.apart = true;
                // This question was already open, so nothing new will happen to it.
                Download open = e.view();
                if (open.state == Download.State.CHOOSE) new Thread(() -> tell(open), "Riva-news").start();
            }
        }
        return soon(first);
    }
    /** Same, but skips the "already in the archive" question. */
    long again(String link, boolean shared) { return soon(ask(link, shared, true)); }

    /** The system only grants time to an app that is in front, and a shared link can close its screen at once. */
    private long soon(long id) {
        if (Looper.myLooper() == main.getLooper()) tend();
        return id;
    }

    private synchronized long ask(String link, boolean shared, boolean again) {
        requested();
        String key = Links.mediaKey(link);
        Entry found = null;
        List<Entry> useless = new ArrayList<>();
        for (Entry e : rows.values()) {
            Download d = e.r.d;
            if (d.local() || !(link != null && link.equals(e.r.link) || key != null && key.equals(d.key))) continue;
            if (d.state.active() || d.state.asks()) {
                if (found == null || d.state.active()) found = e;
            } else if (e.r.saved.isEmpty() && d.state.over()) useless.add(e);
        }
        if (found != null) {
            Download d = found.r.d;
            found.apart = found.asked = false;
            d.shared |= shared;
            d.created = System.currentTimeMillis();
            if (d.state == Download.State.CHOOSE) {
                found.r.again |= again;
                if (found.album == null || dated(found)) queue(found);
            } else if (d.state == Download.State.KNOWN) restart(found, again);
            touch(found, true);
            pump();
            return d.id;
        }
        // A new try takes the place of one that left nothing.
        for (Entry e : useless) drop(e);
        Request r = new Request();
        r.link = link == null ? "" : link;
        r.again = again;
        r.d.shared = shared;
        r.d.page = Request.clean(r.link);
        r.d.key = key;
        String origin = Links.origin(link);
        if (origin != null) r.d.origin = origin;
        if (origin == null || !Links.canAuto(link)) {
            r.d.state = Download.State.FAILED;
            r.d.problem = Download.Problem.UNSUPPORTED;
        }
        enter(new Entry(r));
        return r.d.id;
    }

    long addFiles(List<Uri> uris, boolean shared) {
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        if (uris != null) for (Uri uri : uris)
            if (uri != null && "content".equals(uri.getScheme()) && unique.size() < 100) unique.add(uri.toString());
        for (String uri : unique) {
            // The permission normally ends with the screen that received it. This keeps it for the engine.
            try { app.grantUriPermission(app.getPackageName(), Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (RuntimeException temporary) { /* It still works while that screen is alive. */ }
        }
        Request r = new Request();
        r.d.origin = "Import";
        r.d.shared = shared;
        r.uris.addAll(unique);
        r.picks = new TreeSet<>();
        for (int i = 1; i <= unique.size(); i++) r.picks.add(i);
        r.d.total = unique.size();
        if (unique.isEmpty()) {
            r.d.state = Download.State.FAILED;
            r.d.problem = Download.Problem.FILE;
        }
        synchronized (this) {
            requested();
            enter(new Entry(r));
        }
        return soon(r.d.id);
    }

    /**
     * Media found by the in-app browser on a page the person opened. cookies are those of the page: only the
     * anonymous token of a TikTok visit is taken from them. author is null when the page does not say.
     */
    long addFound(JSONArray media, String origin, String page, String agent, boolean auto, String cookies, String author) {
        Album album = Album.of(media, origin, page, agent, auto, null);
        if (album != null && "TikTok".equals(origin)) album.visit = Visit.from(cookies);
        if (album != null && author != null) album.author = author;
        Request r = new Request();
        r.link = page == null ? "" : page;
        r.browser = true;
        r.d.page = Request.clean(r.link);
        r.d.key = Links.mediaKey(page);
        if (origin != null) r.d.origin = origin;
        Entry e = new Entry(r);
        if (album == null) {
            r.d.state = Download.State.FAILED;
            r.d.problem = Download.Problem.SITE;
        } else {
            e.album = album;
            e.read = SystemClock.elapsedRealtime();
        }
        synchronized (this) {
            requested();
            for (Entry other : new ArrayList<>(rows.values())) {
                Download d = other.r.d;
                if (r.d.key == null || !r.d.key.equals(d.key)) continue;
                if (auto && d.state.active()) return d.id;
                // The page in front of the person is newer than any question about it.
                if (d.state.asks() || d.state.over() && other.r.saved.isEmpty()) drop(other);
            }
            enter(e);
        }
        return soon(r.d.id);
    }

    /** The slides behind a CHOOSE request, or null if they must be looked up again with retry(). */
    synchronized Album album(long id) {
        Entry e = rows.get(id);
        return e == null || e.r.d.state != Download.State.CHOOSE ? null : e.album;
    }

    /** A question about stories that is about to be shown again. Reads them once more when it was left open for long. */
    synchronized void renew(long id) {
        Entry e = rows.get(id);
        if (e == null || e.album == null || e.r.d.state != Download.State.CHOOSE || !dated(e) || !usable(e)) return;
        e.asked = true;
        queue(e);
        pump();
    }
    /** Other stories may be online now. What was found in the browser cannot be read again in the same way. */
    private static boolean dated(Entry e) {
        return !e.r.browser && Links.igSeries(e.r.d.key) && SystemClock.elapsedRealtime() - e.read > FRESH;
    }

    /** Slide.index values, in any order. */
    synchronized void choose(long id, Collection<Integer> slides) {
        Entry e = rows.get(id);
        if (e == null || e.r.d.state != Download.State.CHOOSE) return;
        TreeSet<Integer> picks = new TreeSet<>();
        for (Integer index : slides)
            if (index != null && index > 0 && index <= e.r.kinds.length() && e.r.kinds.charAt(index - 1) != '-') picks.add(index);
        if (picks.isEmpty()) return;
        requested();
        if (SystemClock.elapsedRealtime() - e.read > FRESH) e.album = null;
        Album album = e.album;
        e.r.picks = picks;
        // It can have waited for hours. Now it is the latest thing asked for, and goes first in the lists.
        e.r.d.created = System.currentTimeMillis();
        e.r.d.position = 0;
        e.r.d.total = picks.size();
        queue(e);
        e.album = album;
        pump();
    }

    synchronized void cancel(long id) {
        Entry e = rows.get(id);
        if (e == null || !(e.r.active() || e.r.d.state == Download.State.CHOOSE)) return;
        stop(e);
        settle(e, Download.State.CANCELED, Download.Problem.NONE);
        pump();
    }

    synchronized void cancelAll() {
        for (Entry e : new ArrayList<>(rows.values())) if (e.r.active()) {
            stop(e);
            settle(e, Download.State.CANCELED, Download.Problem.NONE);
        }
        pump();
    }

    /** Fresh lookup, then only the missing slides. On a CHOOSE request it brings the slides back. */
    synchronized void retry(long id) {
        Entry e = rows.get(id);
        if (e == null || e.r.active() || e.r.d.state == Download.State.DONE) return;
        requested();
        Pause p = pauses.get(e.r.d.origin);
        if (p != null && p.times >= Pause.ALL) pauses.remove(e.r.d.origin);
        e.asked = e.r.d.state == Download.State.CHOOSE;
        if (e.r.d.state == Download.State.KNOWN) restart(e, true);
        else queue(e);
        pump();
    }

    /** The person does not want to wait for Wi-Fi, or for the end of a pause. 0 is everything that waits for Wi-Fi. */
    synchronized void anyway(long id) {
        for (Entry e : rows.values()) if (e.r.d.patient() && (id == 0 || id == e.r.d.id)) {
            if (e.r.d.problem == Download.Problem.METERED) e.anyway = true;
            else if (id != 0) pauses.remove(e.r.d.origin);
        }
        requested();
        turned();
    }

    synchronized void remove(long id) {
        Entry e = rows.get(id);
        if (e == null) return;
        drop(e);
        changed(true);
        pump();
    }

    /** The files stay. Only the list forgets how they arrived. */
    synchronized void clearFinished() {
        for (Entry e : new ArrayList<>(rows.values()))
            if (e.r.d.state.over() || e.r.d.state == Download.State.KNOWN) drop(e);
        changed(true);
    }

    synchronized List<Download> all() {
        List<Download> list = new ArrayList<>(rows.size());
        for (Entry e : rows.values()) list.add(e.view());
        list.sort((a, b) -> a.created != b.created ? Long.compare(b.created, a.created) : Long.compare(b.id, a.id));
        return Collections.unmodifiableList(list);
    }

    synchronized Download find(long id) {
        Entry e = rows.get(id);
        return e == null ? null : e.view();
    }

    /** From the main thread the first list arrives before this returns. */
    void watch(Watcher w) {
        if (!watchers.contains(w)) watchers.add(w);
        if (Looper.myLooper() == main.getLooper()) w.onDownloads(all());
        else synchronized (this) { changed(true); }
    }

    void unwatch(Watcher w) { watchers.remove(w); }

    /** True from onStart, false from onStop, for every screen that shows downloads. */
    synchronized void foreground(boolean on) {
        visible = Math.max(0, visible + (on ? 1 : -1));
        // The panel of the share has left, or a screen with every download has come up.
        if (!on || visible > 1) for (Entry e : rows.values()) e.apart = false;
        if (!on) {
            changed(true);
            return;
        }
        requested();
        pump();
    }

    /** Worker thread only. Bounded decode of a remote preview, null when it cannot be read. */
    Bitmap preview(Album album, Album.Slide slide, int side) {
        if (slide.preview.isEmpty()) return null;
        try { return MediaStoreIO.preview(slide.preview, album.origin, album.page, album.agent, side); }
        catch (IOException | RuntimeException | OutOfMemoryError unreadable) { return null; }
    }

    /** Files that were just deleted from the archive. */
    synchronized void deleted(Collection<String> uris) {
        for (Entry e : new ArrayList<>(rows.values())) {
            if (!e.r.drop(uris)) continue;
            if (e.r.saved.isEmpty() && (e.r.d.state == Download.State.KNOWN || e.r.d.state.over() && e.r.missing().isEmpty())) {
                drop(e);
                changed(true);
                continue;
            }
            files(e);
            touch(e, true);
        }
    }

    // ---- What the system does to us ----

    /** The phone has just started again, or Riva was updated. Main thread, with nobody in front. */
    void resume() { tend(); }

    /** The receiver of a restart is only awake while something is in line. A download of a moment does not need it. */
    private void guard(long delay) {
        main.postDelayed(() -> new Thread(() -> Resume.watch(app, this), "Riva-guard").start(), delay);
    }
    synchronized boolean waits() { return busy(); }

    /** Called by the job or the service once it runs. tight: it lives on Wi-Fi only. False when there is nothing left to do. */
    boolean keep(Keeper k, boolean tight) {
        Keeper old;
        synchronized (this) {
            if (!busy()) return false;
            old = keeper;
            keeper = k;
            keep = ASKED;
            strict = tight;
            held = false;
            wake();
            pump();
            changed(true);
        }
        if (old != null && old != k) old.done();
        return true;
    }

    /**
     * That job or service is over. Returns whether there is still work for the next one.
     * hold means that the system took the network with it, and nobody is looking.
     */
    synchronized boolean stopped(Keeper k, boolean hold, boolean comesBack) {
        if (keeper != k) return false;
        keeper = null;
        boolean more = busy();
        if (more && comesBack && (!remote() || strict && !wifi())) {
            // That job would wait for a network. The files of this phone do not need one, others can do with less.
            keep = NONE;
            bare = !remote();
            changed(true);
            return false;
        }
        keep = more && comesBack ? ASKED : NONE;
        // Its own notification goes with it. What still waits is written again.
        changed(true);
        if (more && hold && visible == 0 && !held) {
            held = true;
            turned();
        }
        return more && comesBack;
    }

    /** Somebody asked for something or came back: nothing stays on hold. */
    private void requested() {
        if (keep == REFUSED) keep = NONE;
        if (held) {
            held = false;
            turned();
        }
        changed(true);
    }

    Notification notice() { return notices.ongoing(running(), true); }

    private synchronized List<Download> running() {
        List<Download> list = new ArrayList<>();
        for (Download d : all()) if (d.state.active()) list.add(d);
        return list;
    }

    /** Main thread. Asks the system for time while there is work, gives it back when there is none. */
    private void tend() {
        Keeper over = null, now;
        boolean start = false, pending = false, working = false, network = true, tight;
        synchronized (this) {
            for (Entry e : rows.values()) working |= e.task != null && !e.task.parked;
            boolean wifi = Build.VERSION.SDK_INT >= 34 && wifi();
            if (busy() && keeper != null && wifi && !strict && limited() && !working) {
                // This job has nothing to do until Wi-Fi is back. The next one lets the system wait for it.
                over = keeper;
                keeper = null;
                keep = NONE;
                changed(true);
            } else if (busy()) {
                if (keep == ASKED && (bare && remote() || strict && !wifi && keeper == null)) keep = NONE;
                if (keep == NONE && !held) {
                    keep = ASKED;
                    start = true;
                    network = remote() || !bare && available && !blocked;
                    bare = !network;
                    strict = wifi && network;
                }
            } else {
                over = keeper;
                pending = keep == ASKED && keeper == null;
                keeper = null;
                keep = NONE;
                bare = strict = false;
            }
            now = keeper;
            tight = strict;
        }
        if (now != null) now.working(working);
        if (over != null) over.done();
        if (pending && Build.VERSION.SDK_INT >= 34) EngineJob.cancel(app);
        if (!start) return;
        boolean started;
        try { started = Build.VERSION.SDK_INT >= 34 ? EngineJob.start(app, network, tight) : EngineService.start(app); }
        catch (RuntimeException refused) { started = false; }
        // Without the system's help the work simply goes on in this process.
        if (!started) synchronized (this) { if (keep == ASKED && keeper == null) keep = REFUSED; }
    }

    /** A change of state is shown at once. Progress is shown about ten times a second. */
    private void changed(boolean now) {
        if (now) {
            if (urgent) return;
            urgent = true;
            main.removeCallbacks(deliver);
            main.post(deliver);
        } else if (!urgent && !later) {
            later = true;
            main.postDelayed(deliver, Math.max(0, 100 - (SystemClock.uptimeMillis() - delivered)));
        }
    }

    private void deliver() {
        List<Download> list;
        boolean now, show, busy;
        int rest;
        synchronized (this) {
            now = urgent;
            urgent = later = false;
            delivered = SystemClock.uptimeMillis();
            list = all();
        }
        for (Watcher w : watchers) w.onDownloads(list);
        tend();
        boolean kept;
        synchronized (this) {
            kept = keeper != null;
            busy = busy();
            rest = kept || visible > 0 || keep == NONE ? 0 : idle();
            show = busy && rest == 0 && (kept || keep == REFUSED);
        }
        if (busy != guarded) {
            guarded = busy;
            guard(busy ? 3000 : 0);
        }
        if (rest != resting) {
            resting = rest;
            notices.rest(rest);
        }
        if (show && (now || SystemClock.uptimeMillis() - noticed >= 1000)) {
            noticed = SystemClock.uptimeMillis();
            noticeUp = true;
            notices.show(notices.ongoing(running(), kept));
        } else if (!show && noticeUp) {
            noticeUp = false;
            notices.gone();
        }
    }

    /**
     * What must stay written when nobody looks and nothing keeps the process alive. Above zero, how many wait
     * for Wi-Fi. Below zero, how many cannot go on before Riva is opened. The rest comes back by itself.
     */
    private int idle() {
        int all = 0, wifi = 0;
        for (Entry e : rows.values()) if (e.r.active()) {
            all++;
            if (e.r.d.problem == Download.Problem.METERED) wifi++;
        }
        return all > 0 && (keep == REFUSED || app.getSystemService(ActivityManager.class).isBackgroundRestricted()) ? -all : wifi;
    }

    private synchronized void rested() { pump(); }

    // ---- The queue. Every method here runs with the lock. ----

    private void enter(Entry e) {
        Download d = e.r.d;
        d.created = d.updated = System.currentTimeMillis();
        e.r.stamp = stamp();
        store.put(e.r);
        rows.put(d.id, e);
        List<Entry> old = new ArrayList<>();
        for (Entry x : rows.values()) if (x.r.d.state.over() || x.r.d.state == Download.State.KNOWN) old.add(x);
        old.sort((a, b) -> Long.compare(a.r.d.created, b.r.d.created));
        for (int i = 0; i < old.size() - HISTORY; i++) drop(old.get(i));
        changed(true);
        pump();
    }

    /** Two posts asked for in the same instant must not look like one album. */
    private String stamp() {
        while (true) {
            String next = Sequence.stamp();
            boolean taken = false;
            for (Entry e : rows.values()) taken |= next.equals(e.r.stamp);
            if (!taken) return next;
            SystemClock.sleep(1);
        }
    }

    private void touch(Entry e, boolean now) {
        e.view = null;
        if (now) {
            e.r.d.updated = System.currentTimeMillis();
            store.put(e.r);
        }
        changed(now);
    }

    private void state(Entry e, Download.State state, Download.Problem problem) {
        Download d = e.r.d;
        if (d.state == state && d.problem == problem) return;
        d.state = state;
        d.problem = problem;
        d.step = Download.Step.NONE;
        d.speed = 0;
        touch(e, true);
    }

    private void queue(Entry e) {
        // What its notice says is over.
        notices.clear(e.r.d.id);
        e.album = null;
        e.r.falls = 0;
        e.r.d.need = PublicPost.Story.NONE;
        e.r.d.bytes = 0;
        e.r.d.size = -1;
        state(e, Download.State.QUEUED, Download.Problem.NONE);
    }

    private void restart(Entry e, boolean again) {
        Request r = e.r;
        r.again = again;
        r.picks = null;
        r.kinds = "";
        r.ids = new ArrayList<>();
        r.saved.clear();
        r.openUri = null;
        r.stamp = stamp();
        r.d.reduced = r.d.marked = r.d.silent = false;
        r.d.fit = 0;
        r.d.position = r.d.total = 0;
        files(e);
        queue(e);
    }

    /** The final word on a request, or a question for the person. */
    private void settle(Entry e, Download.State state, Download.Problem problem) {
        e.task = null;
        e.owner = false;
        if (state != Download.State.CHOOSE) e.album = null;
        if (state == Download.State.DONE) release(e.r);
        state(e, state, problem);
        wake();
    }

    private void stop(Entry e) {
        Task task = e.task;
        if (task == null) return;
        e.task = null;
        task.quit();
        wake();
    }

    private void drop(Entry e) {
        stop(e);
        release(e.r);
        rows.remove(e.r.d.id);
        store.remove(e.r.d.id);
        notices.clear(e.r.d.id);
    }

    private void release(Request r) {
        for (String uri : r.uris)
            try { app.revokeUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (RuntimeException ignored) {}
    }

    private void files(Entry e) {
        List<Download.Saved> list = new ArrayList<>();
        for (Request.Piece p : e.r.saved.values())
            list.add(new Download.Saved(Uri.parse(p.uri), p.mime, p.width, p.height, p.bytes, p.duration));
        e.r.d.files = Collections.unmodifiableList(list);
        e.view = null;
    }

    private void pump() {
        int remote = 0;
        long rest = 0;
        boolean local = false;
        List<Entry> line = new ArrayList<>();
        for (Entry e : rows.values()) {
            if (e.task == null) { if (e.r.active()) line.add(e); }
            else if (e.r.d.local()) local = true;
            else if (!e.task.parked) remote++;
        }
        line.sort((a, b) -> a.r.d.created != b.r.d.created ? Long.compare(a.r.d.created, b.r.d.created)
                : Long.compare(a.r.d.id, b.r.d.id));
        for (Entry e : line) {
            if (e.r.d.local()) {
                if (!local) start(e);
                local = true;
            } else if (!usable(e)) {
                state(e, Download.State.WAITING, absent(e));
            } else if (left(e) > 0) {
                state(e, Download.State.WAITING, Download.Problem.WAIT);
                rest = rest == 0 ? left(e) : Math.min(rest, left(e));
            } else {
                state(e, Download.State.QUEUED, Download.Problem.NONE);
                Entry twin = twin(e);
                if ((twin == null || !usable(twin)) && remote++ < SLOTS) start(e);
            }
        }
        main.removeCallbacks(rested);
        if (rest > 0) main.postDelayed(rested, rest + 100);
        ring(rest);
    }

    /** Before Android 14 the phone may sleep during a pause, and the clock of a handler with it. A job keeps it awake. */
    private void ring(long rest) {
        if (Build.VERSION.SDK_INT >= 34) return;
        long at = rest == 0 ? 0 : SystemClock.elapsedRealtime() + rest + 100;
        if (at == 0 ? ring == 0 : Math.abs(at - ring) < 1000) return;
        ring = at;
        AlarmManager clock = app.getSystemService(AlarmManager.class);
        if (at == 0) clock.cancel(bell);
        else clock.setWindow(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, 60_000, "riva", bell, main);
    }

    /** Another request that already knows what to save of the same post. What was found in the browser does not wait for it. */
    private Entry twin(Entry e) {
        if (e.r.browser || e.r.picks != null || e.r.d.key == null) return null;
        for (Entry x : rows.values()) if (x != e && x.r.picks != null && x.r.active() && e.r.d.key.equals(x.r.d.key)) return x;
        return null;
    }

    private Download.Problem absent(Entry e) {
        return available && !blocked && limited() && !e.anyway ? Download.Problem.METERED
                : held ? Download.Problem.INTERRUPTED : Download.Problem.OFFLINE;
    }

    /** What is left of the pause this site asked for. */
    private long left(Entry e) {
        Pause p = obeys(e) ? pauses.get(e.r.d.origin) : null;
        return p == null ? 0 : Math.max(0, p.until - SystemClock.elapsedRealtime());
    }

    /** Stories can be read with the sign-in of the person, and a page of the browser by its own rules: neither is repeated here. */
    private static boolean obeys(Entry e) { return !e.r.d.local() && !e.r.browser && !Links.isStory(e.r.link) && !Links.isStory(e.r.d.page); }

    /** How long to leave a site alone, or -1 when it has said no often enough. asked is what it wants, 0 when it does not say. */
    static long pause(int times, long asked) {
        long own = times == 0 ? 2 : times == 1 ? 5 : 15;
        return times > 2 || asked > 60 * 60_000L ? -1 : Math.max(own * 60_000, asked);
    }

    /** The site asked to wait. Without this every other link to it would ask once more, and lose its turn. */
    private boolean pause(Entry e, long asked) {
        if (!obeys(e) || e.r.d.need != PublicPost.Story.NONE) return false;
        Pause p = pauses.get(e.r.d.origin);
        long now = SystemClock.elapsedRealtime();
        if (p == null || p.times >= Pause.ALL && now - p.until > Pause.REST) pauses.put(e.r.d.origin, p = new Pause());
        if (p.until <= now) {
            long wait = pause(p.times++, asked);
            if (wait < 0) {
                // It is kept: whoever is asking at this moment ends with the others, not after a round of its own.
                p.times = Pause.ALL;
                p.until = now;
                List<Download> ended = new ArrayList<>();
                // Those in line too. The end of the pause has just put them there, behind this one.
                for (Entry x : new ArrayList<>(rows.values()))
                    if (x != e && x.task == null && obeys(x) && x.r.d.origin.equals(e.r.d.origin) && (x.r.d.state == Download.State.QUEUED ||
                            x.r.d.state == Download.State.WAITING && x.r.d.problem == Download.Problem.WAIT)) {
                        settle(x, x.r.ending(), Download.Problem.WAIT);
                        if (visible == 0 || x.apart) ended.add(x.view());
                    }
                if (!ended.isEmpty()) new Thread(() -> { for (Download d : ended) tell(d); }, "Riva-news").start();
                return false;
            }
            p.until = now + wait;
        }
        e.r.falls = 0;
        settle(e, Download.State.WAITING, Download.Problem.WAIT);
        pump();
        return true;
    }

    private void start(Entry e) {
        e.task = new Task(e);
        e.task.thread.start();
    }

    /** One pass over one request, from its first unanswered question to its last file. */
    private final class Task extends MediaStoreIO.Line implements Runnable {
        final Entry entry;
        final Request r;
        final Thread thread = new Thread(this, "Riva-download");
        volatile PublicPost reader;
        private volatile boolean unplugged;
        /** Waiting, so another request can use the slot. Guarded by the engine. */
        boolean parked;
        private int current;
        private long clock, count, fresh;
        private int renewals;
        /** Why the post could not be read again. */
        private Download.Problem refusal;
        /** How long the site asked to be left alone. */
        private long asked;
        /** Files of this post that were already on the phone, and one of their notes. */
        private final TreeMap<Integer, Request.Piece> here = new TreeMap<>();
        private Store.Note about;
        /** The sound of the current file belongs to the post. */
        private boolean own;
        /** One for the whole pass: it counts the signed-in requests of this tap, repeated readings included. */
        private final InstagramAccess access = InstagramAccess.of(app);

        Task(Entry entry) {
            this.entry = entry;
            r = entry.r;
        }

        private boolean mine() { return entry.task == this && !canceled; }

        void quit() {
            cancel();
            PublicPost post = reader;
            if (post != null) post.cancel();
            thread.interrupt();
        }

        void unplug() {
            unplugged = true;
            drop();
            PublicPost post = reader;
            if (post != null) post.cancel();
        }

        @Override public void run() {
            Download.Problem broken = Download.Problem.NONE;
            try {
                // The same request must never have two writers, not even for the last block of a file.
                entry.desk.lockInterruptibly();
                recover();
                entry.desk.unlock();
                if (r.d.local()) collect();
                else fetch();
            } catch (InterruptedException stop) {
                // Whoever stopped this pass has already said what happens to the request.
            } catch (Failure e) {
                broken = e.why;
            } catch (RuntimeException | LinkageError | OutOfMemoryError e) {
                broken = r.d.local() ? Download.Problem.FILE : Download.Problem.SITE;
            } finally {
                // Does nothing when the pass has already given its answer.
                conclude(broken == Download.Problem.NONE ? Download.Problem.INTERRUPTED : broken);
                if (entry.desk.isHeldByCurrentThread()) entry.desk.unlock();
                synchronized (Engine.this) { pump(); }
            }
        }

        // -- The line: what the writer sees of the engine --

        @Override public boolean update(long bytes, long total) {
            if (canceled) return false;
            synchronized (Engine.this) {
                if (entry.task != this) return false;
                Download d = r.d;
                if (d.state != Download.State.SAVING || total == -1 && bytes == 0) return true;
                Download.Step step = total == MediaStoreIO.MERGING ? Download.Step.MERGING
                        : total == MediaStoreIO.CHECKING ? Download.Step.CHECKING
                        : total <= MediaStoreIO.COMPARING ? Download.Step.COMPARING : Download.Step.SAVING;
                boolean turn = step != d.step;
                d.step = step;
                if (step == Download.Step.SAVING) {
                    long now = SystemClock.elapsedRealtime();
                    if (turn || bytes < count) {
                        clock = now;
                        count = bytes;
                    } else if (now - clock >= 250) {
                        d.speed = Request.speed(d.speed, bytes - count, now - clock);
                        clock = now;
                        count = bytes;
                    }
                    d.bytes = bytes;
                    d.size = total > 0 ? total : -1;
                } else d.speed = 0;
                entry.view = null;
                changed(turn);
            }
            return true;
        }

        @Override boolean online() {
            synchronized (Engine.this) { return usable(entry); }
        }

        @Override void waitOnline() throws InterruptedException {
            synchronized (Engine.this) {
                Download.State was = r.d.state;
                while (mine() && !usable(entry)) {
                    say(Download.State.WAITING, absent(entry));
                    parked = true;
                    pump();
                    Engine.this.wait();
                }
                parked = false;
                if (!mine()) throw new InterruptedException();
                if (r.d.state == Download.State.WAITING)
                    say(was == Download.State.SAVING ? was : Download.State.LOOKING, Download.Problem.NONE);
            }
        }

        /** Another link of the same post may be waiting behind this one, and shows the same. */
        private void say(Download.State state, Download.Problem problem) {
            if (r.d.state == state && r.d.problem == problem) return;
            state(entry, state, problem);
            Engine.this.notifyAll();
        }

        /** Once at first, then only when the addresses are old. A refused reading is the last one. */
        @Override boolean renewable() {
            return refusal == null && renewals < 5 && (renewals == 0 || SystemClock.elapsedRealtime() - fresh > 120_000);
        }

        @Override void retrying() { step(Download.Step.RETRYING); }

        @Override void created(Uri row) {
            synchronized (Engine.this) {
                if (!mine()) return;
                r.openIndex = current;
                r.openUri = row.toString();
                store.put(r);
            }
        }

        private void step(Download.Step step) {
            synchronized (Engine.this) {
                if (!mine()) return;
                r.d.step = step;
                r.d.speed = 0;
                entry.view = null;
                changed(true);
            }
        }

        /** A file published just before the process ended, and never written down. */
        private void recover() {
            String open;
            int index;
            synchronized (Engine.this) {
                open = r.openUri;
                index = r.openIndex;
            }
            if (open == null) return;
            Request.Piece p = MediaStoreIO.piece(app, Uri.parse(open), true);
            synchronized (Engine.this) {
                r.openUri = null;
                if (p != null && r.picks != null && r.picks.contains(index)) record(index, p, 0);
                else if (mine()) store.put(r);
            }
        }

        // -- Remote posts --

        private void fetch() throws InterruptedException, Failure {
            Album post;
            boolean first;
            synchronized (Engine.this) {
                if (!mine()) return;
                first = r.picks == null;
                if (!first && r.missing().isEmpty()) {
                    settle(entry, Download.State.DONE, Download.Problem.NONE);
                    return;
                }
                entry.owner = !first;
                post = entry.album;
                entry.album = null;
            }
            if (post == null) {
                if (first && known(null)) return;
                post = read();
            } else if (first) learn(post);
            if (first) {
                alone();
                if (post.safe && known(post)) return;
                if (ask(post)) return;
            } else if (post.safe && join(post)) return;
            save(post);
        }

        /** The same post through two different links is one download. */
        private void alone() throws InterruptedException {
            synchronized (Engine.this) {
                Download.State was = r.d.state;
                while (mine() && r.d.key != null) {
                    Entry other = twin(entry);
                    for (Entry e : rows.values())
                        if (e != entry && e.owner && r.d.key.equals(e.r.d.key)) other = e;
                    if (other == null) break;
                    if (entry.anyway && !other.anyway) {
                        // Going on without Wi-Fi is said about the post, whichever of the two saves it.
                        other.anyway = true;
                        wake();
                    }
                    if (other.task == null) {
                        // It is in line, or the site asked it to wait. This one goes back behind it and leaves its slot.
                        entry.task = null;
                        state(entry, Download.State.QUEUED, Download.Problem.NONE);
                        pump();
                        throw new InterruptedException();
                    }
                    // Whoever looks at this one also has to see that it is the network, and the way to go on without.
                    if (other.r.d.state == Download.State.WAITING) state(entry, other.r.d.state, other.r.d.problem);
                    else if (r.d.state == Download.State.WAITING) state(entry, was, Download.Problem.NONE);
                    parked = true;
                    pump();
                    Engine.this.wait();
                }
                parked = false;
                if (!mine()) throw new InterruptedException();
                if (r.d.state == Download.State.WAITING) state(entry, was, Download.Problem.NONE);
                entry.owner = true;
                for (Entry e : new ArrayList<>(rows.values()))
                    if (e != entry && r.d.key != null && r.d.key.equals(e.r.d.key) && (e.r.d.state.asks() ||
                            e.r.d.state.over() && e.r.saved.isEmpty())) Engine.this.drop(e);
            }
        }

        /** Whether every file of the post is already on the phone. Without the post, only when the notes are enough. */
        private boolean known(Album post) {
            int count = look(post);
            if (!(post == null ? Request.holds(count, here.keySet()) : Request.holds(post.kinds(), here.keySet()))) {
                // A post with another number of items was changed, and the old places say nothing.
                if (post == null || count != post.slides.size()) here.clear();
                return false;
            }
            synchronized (Engine.this) {
                if (!mine()) return true;
                r.saved.clear();
                r.saved.putAll(here);
                if (r.d.author.isEmpty()) r.d.author = about.author;
                if (r.d.caption.isEmpty()) r.d.caption = about.caption;
                r.d.position = r.d.total = here.size();
                files(entry);
            }
            finish(Download.State.KNOWN, Download.Problem.NONE);
            return true;
        }

        /** Finds the newest file on the phone for each place of the post, and says how many places it had. */
        private int look(Album post) {
            here.clear();
            String key = r.d.key;
            if (r.again || !Request.lasting(key) || Links.isStory(post == null ? r.link : post.page)) return 0;
            TreeMap<Integer, Long> newest = new TreeMap<>();
            int count = 0;
            for (Map.Entry<Long, Store.Note> row : store.notes(key).entrySet()) {
                Store.Note n = row.getValue();
                Long other = newest.get(n.index);
                if (other != null && other > row.getKey()) continue;
                Request.Piece p = MediaStoreIO.piece(app, ContentUris.withAppendedId(Library.DOWNLOADS, row.getKey()), false);
                if (p == null || !n.fits(p.name)) continue;
                here.put(n.index, p);
                newest.put(n.index, row.getKey());
                count = Math.max(count, n.count);
                about = n;
            }
            return count;
        }

        /** What was chosen goes with the files of the post that are already here. True when there is nothing left to bring. */
        private boolean join(Album post) {
            synchronized (Engine.this) {
                if (!mine()) return true;
                // A pass after the first already did, or began an album of its own.
                if (!r.saved.isEmpty()) return false;
            }
            if (look(post) != post.slides.size()) return false;
            synchronized (Engine.this) {
                if (!mine()) return true;
                unite(post);
                if (!r.missing().isEmpty()) return false;
            }
            finish(Download.State.KNOWN, Download.Problem.NONE);
            return true;
        }
        private void unite(Album post) {
            // It belongs to the files that are here, and the archive knows an album by the stamp in its names.
            String stamp = Request.stamp(here.values());
            if (stamp != null) r.stamp = post.stamp = stamp;
            // Only what is not here yet is brought.
            here.keySet().retainAll(r.picks);
            r.saved.putAll(here);
            files(entry);
        }

        private boolean ask(Album post) {
            boolean always = app.getSharedPreferences("riva", Context.MODE_PRIVATE).getBoolean("chooseAlbum", true);
            synchronized (Engine.this) {
                if (!mine()) return true;
                Download d = r.d;
                if (!entry.asked && Request.next(post, always) == Download.State.SAVING) {
                    r.pickAll(post);
                    d.total = r.picks.size();
                    unite(post);
                    return false;
                }
                d.total = post.slides.size();
                d.position = post.usable();
                d.silent = post.silent();
                d.video = post.kinds().indexOf('v') >= 0;
                post.saved.addAll(here.keySet());
            }
            finish(Download.State.CHOOSE, Download.Problem.NONE, post);
            return true;
        }

        /** Reads the post, however many times the network makes it necessary. */
        private Album read() throws InterruptedException, Failure {
            for (int tries = 0; ; ) {
                if (!online()) waitOnline();
                synchronized (Engine.this) {
                    if (!mine()) throw new InterruptedException();
                    if (r.d.state != Download.State.SAVING) state(entry, Download.State.LOOKING, Download.Problem.NONE);
                }
                step(tries == 0 ? Download.Step.READING : Download.Step.RETRYING);
                unplugged = false;
                try {
                    Album post = resolve(r.kinds.isEmpty() ? r.link : r.d.page);
                    learn(post);
                    return post;
                } catch (Failure e) {
                    if (canceled) throw new InterruptedException();
                    if (unplugged || !online()) continue;
                    if (e.why != Download.Problem.OFFLINE && e.why != Download.Problem.TIMEOUT || ++tries > 2) throw e;
                    step(Download.Step.RETRYING);
                    Thread.sleep(MediaStoreIO.backoff(tries));
                }
            }
        }

        private Album resolve(String link) throws Failure {
            String origin = Links.origin(link);
            if (origin == null || !Links.canAuto(link)) throw new Failure(Download.Problem.UNSUPPORTED);
            Album album;
            if (origin.equals("Instagram") || origin.equals("TikTok")) {
                PublicPost post = new PublicPost(link);
                post.access = access;
                reader = post;
                if (canceled) post.cancel();
                else if (!online()) unplug();
                JSONArray media = null;
                try { media = post.resolve(); }
                catch (Exception stopped) { /* The reader keeps the reason. */ }
                finally { reader = null; }
                synchronized (Engine.this) {
                    if (mine()) {
                        r.d.need = post.need;
                        // A short link does not open in Riva's browser: the way out needs the story it stands for.
                        if (post.need != PublicPost.Story.NONE && Links.mediaKey(post.page) != null) r.d.page = Request.clean(post.page);
                    }
                }
                if (media == null || media.length() == 0)
                    throw new Failure(post.problem == Download.Problem.NONE ? Download.Problem.SITE : post.problem);
                album = Album.of(media, origin, post.page, PublicPost.AGENT, true, post.original);
                if (album == null) throw new Failure(Download.Problem.SITE);
                album.visit = post.visit;
                album.author = post.author;
                album.caption = post.caption;
            } else {
                try { album = SitePost.resolve(app, link); }
                catch (SitePost.Failure e) { throw new Failure(e.problem == null ? Download.Problem.SITE : e.problem); }
                if (album == null || !album.vet(origin)) throw new Failure(Download.Problem.SITE);
            }
            if (!Links.matches(link, album.page)) throw new Failure(Download.Problem.CHANGED);
            return album;
        }

        /** Writes down what the answer says, and refuses one that is about something else. */
        private void learn(Album post) throws InterruptedException, Failure {
            String key = Links.mediaKey(post.page);
            synchronized (Engine.this) {
                if (!mine()) throw new InterruptedException();
                r.place(post, key);
                String kinds = post.kinds();
                if (!r.same(key, kinds)) throw new Failure(Download.Problem.CHANGED);
                r.kinds = kinds;
                post.stamp = r.stamp;
                Download d = r.d;
                d.origin = post.origin;
                d.page = Request.clean(post.page);
                d.key = key;
                if (post.author != null && !post.author.isEmpty()) d.author = Request.brief(post.author, 100);
                if (post.caption != null && !post.caption.isEmpty()) d.caption = Request.brief(post.caption, 300);
                touch(entry, true);
            }
        }

        private void save(Album post) throws InterruptedException {
            entry.desk.lockInterruptibly();
            folder = Folders.of(app, post.author);
            fresh = SystemClock.elapsedRealtime();
            Download.Problem why = Download.Problem.NONE;
            YtFormats formats = null;
            limit = app.getSharedPreferences("riva", Context.MODE_PRIVATE).getInt("videoSize", 0);
            for (int index : left()) {
                while (true) {
                    Album.Slide s = post.slide(index);
                    if (s == null || s.unavailable) {
                        why = Download.Problem.GONE;
                        break;
                    }
                    present(index, s.video, s.silent);
                    reduced = SitePost.reduced(s);
                    own = Sound.own(post, s);
                    if (s.original != null && formats == null) formats = new YtFormats(app);
                    try {
                        Uri uri = MediaStoreIO.save(app, post, s, Sequence.suffix(r.stamp, index, post.slides.size()) +
                                (s.silent ? "_senza_audio" : ""), s.original == null ? null : formats, Vp9Output::new, this);
                        keep(index, uri, s.video, 0);
                        break;
                    } catch (IOException | RuntimeException e) {
                        if (canceled) throw new InterruptedException();
                        boolean expired = MediaStoreIO.expired(e);
                        why = expired && refusal != null ? refusal : MediaStoreIO.why(e);
                        if (MediaStoreIO.stopBatch(e)) {
                            asked = MediaStoreIO.pause(e);
                            conclude(why);
                            return;
                        }
                        // A long album outlives its signed addresses. New ones, then the same slide again.
                        if (!expired || !renewable()) break;
                        renewals++;
                        try {
                            post = read();
                            fresh = SystemClock.elapsedRealtime();
                        } catch (Failure refused) {
                            // Some pages of the browser cannot be read again. That says nothing about their files.
                            if (refused.why != Download.Problem.UNSUPPORTED) why = refused.why;
                            refusal = why;
                            if (why == Download.Problem.WAIT) {
                                conclude(why);
                                return;
                            }
                            // Only the reading failed, so the marked copy it offered before is still good.
                            if (s.fallback.isEmpty() || why != Download.Problem.SITE && why != Download.Problem.TIMEOUT &&
                                    why != Download.Problem.OFFLINE) break;
                        }
                    }
                }
            }
            conclude(why);
        }

        // -- Files of this phone --

        private void collect() throws InterruptedException {
            entry.desk.lockInterruptibly();
            Download.Problem why = Download.Problem.NONE;
            for (int index : left()) {
                String uri = r.uris.get(index - 1);
                String type = null;
                try { type = app.getContentResolver().getType(Uri.parse(uri)); } catch (RuntimeException unknown) {}
                boolean video = type != null && type.startsWith("video/");
                present(index, video, false);
                try {
                    MediaStoreIO.Source source = MediaStoreIO.describe(app.getContentResolver(), Uri.parse(uri));
                    keep(index, MediaStoreIO.bringIn(app, uri, source, this), video, source.taken);
                } catch (IOException e) {
                    if (canceled) throw new InterruptedException();
                    why = MediaStoreIO.why(e);
                    if (MediaStoreIO.stopBatch(e)) break;
                }
            }
            conclude(why);
        }

        // -- Common steps --

        private List<Integer> left() {
            synchronized (Engine.this) { return r.missing(); }
        }

        private void present(int index, boolean video, boolean silent) throws InterruptedException {
            synchronized (Engine.this) {
                if (!mine()) throw new InterruptedException();
                current = index;
                reduced = marked = larger = own = false;
                Download d = r.d;
                d.position = r.picks.headSet(index).size();
                d.total = r.picks.size();
                d.video = video;
                d.silent = silent;
                d.bytes = d.speed = 0;
                d.size = -1;
                d.state = Download.State.SAVING;
                d.step = Download.Step.SAVING;
                d.problem = Download.Problem.NONE;
                touch(entry, true);
            }
        }

        /** Even after a cancel: the file is in the archive, so the request has to know it. */
        private void keep(int index, Uri uri, boolean video, long taken) {
            Request.Piece p = MediaStoreIO.piece(app, uri, true);
            if (p == null) {
                p = new Request.Piece();
                p.uri = uri.toString();
                p.mime = video ? "video/mp4" : "image/jpeg";
            }
            synchronized (Engine.this) { record(index, p, taken); }
        }

        private void record(int index, Request.Piece p, long taken) {
            Download d = r.d;
            Store.Note n = new Store.Note();
            n.key = d.key;
            n.page = d.page;
            n.author = d.author;
            n.caption = d.caption;
            n.origin = d.origin;
            n.index = index;
            n.count = d.local() ? r.uris.size() : r.kinds.length();
            n.name = p.name.isEmpty() ? null : p.name;
            n.taken = taken;
            n.sound = own;
            try { store.note(ContentUris.parseId(Uri.parse(p.uri)), n); } catch (RuntimeException ignored) {}
            r.saved.put(index, p);
            r.openUri = null;
            r.falls = 0;
            d.reduced |= reduced;
            d.marked |= marked;
            int fit = p.mime.startsWith("video/") ? MediaStoreIO.fit(p.width, p.height, limit, larger) : 0;
            if (fit != 0 && d.fit >= 0) d.fit = fit;
            Pause calm = pauses.get(d.origin);
            if (calm != null && calm.until <= SystemClock.elapsedRealtime()) pauses.remove(d.origin);
            files(entry);
            if (rows.get(d.id) == entry) touch(entry, true);
        }

        private void conclude(Download.Problem why) {
            Download.State end;
            synchronized (Engine.this) {
                end = r.ending();
                if (end != Download.State.DONE && why == Download.Problem.WAIT && mine() && pause(entry, asked)) return;
            }
            finish(end, end == Download.State.DONE ? Download.Problem.NONE
                    : why == Download.Problem.NONE ? Download.Problem.FILE : why);
        }

        private void finish(Download.State end, Download.Problem why) { finish(end, why, null); }

        private void finish(Download.State end, Download.Problem why, Album question) {
            Download news;
            synchronized (Engine.this) {
                if (!mine()) return;
                entry.album = question;
                entry.read = SystemClock.elapsedRealtime();
                r.falls = 0;
                settle(entry, end, why);
                pump();
                news = visible == 0 || entry.apart ? entry.view() : null;
            }
            if (news != null) tell(news);
        }
    }

    /** Worker thread. A notice of what became of a request. */
    private void tell(Download news) {
        notices.result(news);
        // Reading its picture takes a moment. By now it may be answered or removed.
        synchronized (this) {
            Entry e = rows.get(news.id);
            if (e == null || e.r.d.state != news.state) notices.clear(news.id);
        }
    }
}
