package io.github.hoffo1987.riva;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.view.View;
import android.widget.LinearLayout;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Saves the story of the archive in a file the person keeps, and brings it back. The system picker gives the file. */
final class Copies {
    static final int SAVE = 21, OPEN = 22;
    private static final int LIMIT = 24 * 1024 * 1024, SHOWN = 40;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Files of a restored copy that this phone does not have yet. Null until it is read from disk. */
    private static volatile List<Backup.Entry> away;
    /** Those that can be saved again, one for each post. Worked out off the main thread, which only shows them. */
    private static volatile List<Backup.Entry> posts = Collections.emptyList();

    private Copies() {}

    // Asked from the preferences

    static void save(MainActivity a) {
        if (a.items == null || a.items.isEmpty() && posts().isEmpty()) { a.snack(R.string.exp_export_none); return; }
        ask(a, new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, a.getString(R.string.exp_file_name, LocalDate.now().toString())), SAVE);
    }
    static void open(MainActivity a) {
        // Many apps do not know what a JSON file is and call it something else.
        ask(a, new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "application/octet-stream", "text/*"}), OPEN);
    }
    private static void ask(MainActivity a, Intent i, int code) {
        try { a.startActivityForResult(i.addCategory(Intent.CATEGORY_OPENABLE), code); }
        catch (ActivityNotFoundException none) { a.snack(R.string.no_file_picker); }
    }

    /** From onActivityResult. True when the answer was for this class. */
    static boolean answer(MainActivity a, int request, boolean good, Intent data) {
        if (request != SAVE && request != OPEN) return false;
        Uri uri = good && data != null ? data.getData() : null;
        if (uri != null) new Thread(() -> { if (request == SAVE) write(a, uri); else read(a, uri); }, "Riva-copy").start();
        return true;
    }

    private static void then(MainActivity a, Runnable show) { MAIN.post(() -> { if (!a.isDestroyed()) show.run(); }); }

    // Out

    private static void write(MainActivity a, Uri uri) {
        int[] count = {-1};
        try {
            List<Backup.Entry> all = new ArrayList<>();
            Set<String> likes = Library.marks(a).getStringSet("likes", Collections.emptySet());
            for (Library.Item i : Library.query(a)) all.add(entry(i, likes.contains(i.uri.toString())));
            // Whatever is still waiting for its file goes on to the next phone too.
            all.addAll(away(a));
            byte[] text = Backup.write(all, System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = a.getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("no file");
                out.write(text);
            }
            count[0] = all.size();
        } catch (IOException | JSONException | RuntimeException refused) { /* Said below. */ }
        then(a, () -> a.snack(count[0] < 0 ? a.getText(R.string.exp_export_failed)
                : a.getResources().getQuantityString(R.plurals.exp_export_done, count[0], count[0]), null, null, null));
    }

    private static Backup.Entry entry(Library.Item i, boolean liked) {
        Backup.Entry e = new Backup.Entry();
        e.name = i.name;
        e.origin = i.origin;
        e.author = i.author;
        e.caption = i.caption;
        e.page = i.page;
        if (i.sequence != null) { e.index = i.sequence.index; e.count = i.sequence.count; }
        else if (i.key != null) e.index = e.count = 1;
        e.bytes = i.bytes;
        e.saved = i.date;
        e.taken = i.taken;
        e.liked = liked;
        return e;
    }

    // Back in

    /** What came back: stories, favorites, and files that are not here. */
    private static final class Tally { int found, liked, away; }

    private static void read(MainActivity a, Uri uri) {
        // Only a copy that takes its time, as from a cloud, needs a word while it is read.
        Runnable wait = () -> { if (!a.isDestroyed()) a.snack(R.string.exp_import_wait); };
        MAIN.postDelayed(wait, 500);
        try {
            List<Backup.Entry> all = Backup.read(text(a, uri));
            // The archive as it is now, before anything new is added to what is waiting.
            List<Library.Item> items = Library.query(a);
            Tally t = new Tally();
            synchronized (Copies.class) {
                List<Backup.Entry> left = join(a, all, items, t);
                Set<String> names = new HashSet<>();
                for (Backup.Entry e : left) names.add(e.name);
                t.away = left.size();
                for (Backup.Entry e : away(a)) if (names.add(e.name)) left.add(e);
                keep(a, left);
            }
            then(a, () -> { a.refresh(); a.settings().copies(); told(a, t); });
        } catch (Backup.Unreadable wrong) {
            then(a, () -> tell(a, wrong.newer ? R.string.exp_import_newer : R.string.exp_import_wrong,
                    a.getText(wrong.newer ? R.string.exp_import_newer_more : R.string.exp_import_wrong_more), null));
        } catch (IOException | RuntimeException | OutOfMemoryError | StackOverflowError refused) {
            then(a, () -> tell(a, R.string.exp_import_wrong, a.getText(R.string.exp_import_wrong_more), null));
        } finally { MAIN.removeCallbacks(wait); }
    }
    private static String text(Context c, Uri uri) throws IOException {
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("no file");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) != -1; ) {
                if (out.size() + n > LIMIT) throw new IOException("size");
                out.write(buffer, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    /**
     * Gives files their story back and returns the entries no file answers to. Only what is empty gets filled: a caption
     * already on this phone is never replaced, and nothing is taken away. Worker thread.
     */
    private static List<Backup.Entry> join(Context c, List<Backup.Entry> all, List<Library.Item> items, Tally t) {
        Map<String, List<Library.Item>> names = new HashMap<>(), posts = new HashMap<>();
        for (Library.Item i : items) {
            names.computeIfAbsent(Backup.plain(i.name), k -> new ArrayList<>(1)).add(i);
            if (i.key != null) posts.computeIfAbsent(i.key, k -> new ArrayList<>(1)).add(i);
        }
        Set<String> likes = new HashSet<>();
        Set<String> known = Library.marks(c).getStringSet("likes", Collections.emptySet());
        List<Backup.Entry> left = new ArrayList<>();
        for (Backup.Entry e : all) {
            boolean met = false;
            List<Library.Item> near = new ArrayList<>(names.getOrDefault(Backup.plain(e.name), Collections.emptyList()));
            String key = e.key();
            if (key != null) for (Library.Item i : posts.getOrDefault(key, Collections.emptyList())) if (!near.contains(i)) near.add(i);
            // The same post can be here twice: the heart goes to the file that had it, and to the others only without that one.
            boolean here = false;
            for (Library.Item i : near) here |= Backup.named(e, i.name, i.bytes);
            for (Library.Item i : near) {
                if (!Backup.same(e, i.name, i.bytes, i.key, i.sequence == null ? 1 : i.sequence.index)) continue;
                met = true;
                if (fill(c, i, e)) t.found++;
                String uri = i.uri.toString();
                if (e.liked && (!here || Backup.named(e, i.name, i.bytes)) && !known.contains(uri) && likes.add(uri)) t.liked++;
            }
            if (!met) left.add(e);
        }
        if (!likes.isEmpty()) MAIN.post(() -> {
            // On the main thread, like every heart that is tapped.
            SharedPreferences marks = Library.marks(c);
            Set<String> now = new HashSet<>(marks.getStringSet("likes", Collections.emptySet()));
            now.addAll(likes);
            marks.edit().putStringSet("likes", now).apply();
        });
        return left;
    }
    private static boolean fill(Context c, Library.Item i, Backup.Entry e) {
        String key = e.key();
        boolean site = "Import".equals(i.origin) && !"Import".equals(e.origin), page = i.page == null && e.page != null;
        boolean author = i.author.isEmpty() && !e.author.isEmpty(), caption = i.caption.isEmpty() && !e.caption.isEmpty();
        boolean taken = i.taken == 0 && e.taken > 0;
        if (!site && !page && !author && !caption && !taken) return false;
        if (site) i.origin = e.origin;
        if (page) { i.page = e.page; if (i.key == null) i.key = key; }
        if (author) i.author = e.author;
        if (caption) i.caption = e.caption;
        if (taken) i.taken = e.taken;
        Store.Note n = new Store.Note();
        n.name = i.name;
        n.key = i.key;
        n.page = i.page;
        n.author = i.author;
        n.caption = i.caption;
        n.origin = i.origin;
        n.taken = i.taken;
        n.sound = i.sound;
        n.index = i.sequence != null ? i.sequence.index : e.index;
        n.count = i.sequence != null ? i.sequence.count : e.count;
        Store.get(c).note(i.id, n);
        return site || page || author || caption;
    }

    // What is still waiting for its file

    /** After every reading of the archive: a file that was imported or saved again gets its story and its heart. Worker thread. */
    static void meet(Context c, List<Library.Item> items) {
        List<Backup.Entry> waiting = away(c);
        if (waiting.isEmpty() || items.isEmpty()) return;
        synchronized (Copies.class) {
            List<Backup.Entry> left = join(c, away(c), items, new Tally());
            if (left.size() < waiting.size()) keep(c, left);
        }
    }

    private static AtomicFile file(Context c) { return new AtomicFile(new File(c.getFilesDir(), "away.json")); }
    private static synchronized List<Backup.Entry> away(Context c) {
        if (away == null) {
            hold(Collections.emptyList());
            AtomicFile file = file(c);
            if (file.getBaseFile().exists()) try { hold(Backup.read(new String(file.readFully(), StandardCharsets.UTF_8))); }
            catch (IOException | Backup.Unreadable lost) { /* The copy itself is still where the person put it. */ }
        }
        return away;
    }
    private static void hold(List<Backup.Entry> all) {
        Map<String, Backup.Entry> one = new LinkedHashMap<>();
        for (Backup.Entry e : all) if (e.lasting()) one.putIfAbsent(e.key(), e);
        posts = new ArrayList<>(one.values());
        away = all;
    }
    private static synchronized void keep(Context c, List<Backup.Entry> left) {
        hold(left);
        AtomicFile file = file(c);
        if (left.isEmpty()) { file.delete(); return; }
        FileOutputStream out = null;
        try {
            out = file.startWrite();
            out.write(Backup.write(left, System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        } catch (IOException | JSONException full) { if (out != null) file.failWrite(out); }
    }
    /** Posts of a restored copy that can be saved again, one entry for each. Nothing until the archive has been read once. */
    static List<Backup.Entry> posts() { return posts; }

    // Panels

    private static void told(MainActivity a, Tally t) {
        List<String> lines = new ArrayList<>();
        if (t.found > 0) lines.add(a.getResources().getQuantityString(R.plurals.exp_import_found, t.found, t.found));
        if (t.liked > 0) lines.add(a.getResources().getQuantityString(R.plurals.exp_import_liked, t.liked, t.liked));
        String back = String.join(" ", lines), away = t.away == 0 ? "" : a.getResources().getQuantityString(R.plurals.exp_import_away, t.away, t.away);
        tell(a, R.string.exp_import_done, back.isEmpty() && away.isEmpty() ? a.getText(R.string.exp_import_same)
                : back + (back.isEmpty() || away.isEmpty() ? "" : "\n\n") + away, t.away > 0 ? a::pickFiles : null);
    }
    private static void tell(MainActivity a, int title, CharSequence text, Runnable files) {
        Snack.dismiss(a.root);
        Ui u = a.ui;
        Sheet[] sheet = new Sheet[1];
        View mark = u.badge(title == R.string.exp_import_done ? "tick" : "info", title == R.string.exp_import_done ? Forms.Kind.SHELL : Forms.Kind.BUOY, u.tint, u.onTint, 56);
        LinearLayout foot = u.row();
        View done = files == null ? u.button(R.string.exp_done, true, () -> sheet[0].close()) : u.plain(R.string.exp_done, () -> sheet[0].close());
        if (files == null) SharePanel.foot(u, foot, null, done);
        else SharePanel.foot(u, foot, done, u.button(R.string.exp_import_files, true, () -> { sheet[0].close(); files.run(); }));
        sheet[0] = a.sheet(a.getText(title), SharePanel.words(u, a.getText(title), text, mark, 56, 56), foot, null);
    }

    /** The posts that are missing here. A tap saves one again, like any link: nothing starts by itself. */
    static void missing(MainActivity a) {
        Ui u = a.ui;
        List<Backup.Entry> posts = posts();
        LinearLayout box = u.col();
        Sheet[] sheet = new Sheet[1];
        u.add(box, u.section(R.string.exp_away));
        u.gap(box, 8);
        u.add(box, u.body(R.string.exp_away_why));
        u.gap(box, 16);
        LinearLayout rows = u.col();
        for (Backup.Entry e : posts.subList(0, Math.min(SHOWN, posts.size()))) {
            String line = e.caption.trim().replaceAll("\\s+", " ");
            CharSequence who = e.author.isEmpty() ? e.origin : Say.who(e.author);
            LinearLayout row = u.setting(null, null, who, line.isEmpty() ? e.origin : Request.brief(line, 90),
                    u.icon("download", u.accent, 24), () -> {
                        sheet[0].close();
                        a.save(e.page, false);
                    });
            if (!u.tight()) {
                row.addView(u.site(e.origin, 44), 0, new LinearLayout.LayoutParams(u.dp(44), u.dp(44)));
                ((LinearLayout.LayoutParams) row.getChildAt(1).getLayoutParams()).setMarginStart(u.dp(12));
            }
            rows.addView(row, Ui.M, Ui.W);
        }
        u.regroup(rows);
        u.add(box, rows);
        int rest = posts.size() - SHOWN;
        if (rest > 0) {
            u.gap(box, 12);
            u.add(box, u.body(a.getResources().getQuantityString(R.plurals.exp_away_rest, rest, rest)));
        }
        LinearLayout foot = u.row();
        SharePanel.foot(u, foot, u.plain(R.string.exp_away_forget, () -> {
            sheet[0].close();
            keep(a, Collections.emptyList());
            a.settings().copies();
            a.snack(R.string.exp_away_forgotten);
        }), u.button(R.string.exp_import_files, true, () -> { sheet[0].close(); a.pickFiles(); }));
        sheet[0] = a.sheet(a.getText(R.string.exp_away), box, foot, null);
    }
}
