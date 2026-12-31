package io.github.hoffo1987.riva;

import android.app.ActivityManager;
import android.content.ComponentCallbacks2;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteException;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Downloads visible under scoped storage. Never walks the user's entire gallery. */
public final class Library implements AutoCloseable {
    /** Favorites point at files by their number on this phone, so they live in a file that does not move to another one. */
    static SharedPreferences marks(Context c) { return c.getSharedPreferences("riva_files", 0); }

    public static final class Item {
        public Uri uri;
        public String name, origin, mime;
        public long bytes, date, duration;
        public int width, height;
        public boolean video;
        Sequence sequence;
        /** MediaStore id. */
        long id;
        /** From the notes. Empty or null for a file Riva knows nothing about. */
        String author = "", caption = "", page, key;
        /** When a file picked on the phone was taken, 0 when unknown. */
        long taken;
        /** The sound can be saved on its own. See Sound. */
        boolean sound;
        String folder = Folders.shown(null);
    }

    static final Uri DOWNLOADS =
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
    private static final String[] BASIC = {"_id", "_display_name", "mime_type", "_size", "date_added", "relative_path"};
    private static final String[] FULL = {"_id", "_display_name", "mime_type", "_size",
            "date_added", "relative_path", "width", "height", "duration"};

    /** Call on a worker thread. Zero indicates unavailable optional metadata. */
    public static List<Item> query(Context context) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        Map<Long, Store.Note> notes = Store.get(context).notes();
        List<Item> all;
        try { all = read(resolver, FULL, notes); }
        catch (IllegalArgumentException | SQLiteException | IOException unsupported) {
            // Some Android 10 providers only expose a subset of MediaColumns for Downloads.
            all = read(resolver, BASIC, notes);
        }
        Copies.meet(context, all);
        return all;
    }

    private static List<Item> read(ContentResolver resolver, String[] projection, Map<Long, Store.Note> notes)
            throws IOException {
        List<Item> result = new ArrayList<>();
        try (Cursor rows = resolver.query(DOWNLOADS, projection,
                Folders.INSIDE + " AND is_pending = 0", null,
                "date_added DESC, _id DESC")) {
            if (rows == null) throw new IOException("no archive");
            int width = rows.getColumnIndex("width");
            int height = rows.getColumnIndex("height");
            int duration = rows.getColumnIndex("duration");
            while (rows.moveToNext()) {
                String type = rows.getString(2);
                if (type == null || !(type.startsWith("image/") || type.startsWith("video/"))) continue;
                Item item = new Item();
                item.id = rows.getLong(0);
                item.uri = ContentUris.withAppendedId(DOWNLOADS, item.id);
                item.mime = type;
                item.video = type.startsWith("video/");
                item.name = rows.getString(1);
                if (item.name == null) item.name = "";
                item.sequence = Sequence.parse(item.name);
                item.origin = origin(item.name);
                item.bytes = Math.max(0, rows.getLong(3));
                item.date = rows.getLong(4) * 1000L;
                item.folder = Folders.shown(rows.getString(5));
                if (width >= 0) item.width = rows.getInt(width);
                if (height >= 0) item.height = rows.getInt(height);
                if (duration >= 0 && item.video) item.duration = rows.getLong(duration);
                Store.Note note = notes.get(item.id);
                if (note != null && note.fits(item.name)) {
                    item.author = note.author;
                    item.caption = note.caption;
                    item.page = note.page;
                    item.key = note.key;
                    item.taken = note.taken;
                    item.sound = note.sound;
                    if (!note.origin.isEmpty()) item.origin = note.origin;
                }
                result.add(item);
            }
        }
        Sequence.arrange(result, item -> item.sequence, false);
        return result;
    }

    /** The site is the first word of the name Riva gives. Everything else came from the phone. */
    static String origin(String name) {
        for (String site : new String[]{"Instagram", "TikTok"}) if (name.startsWith(site + "_")) return site;
        for (Sites.Site site : Sites.ALL) if (name.startsWith(site.name + "_")) return site.name;
        return "Import";
    }

    /** The same files as a request that has just ended, before the archive is read again. */
    static List<Item> of(Context context, List<Download.Saved> files) {
        Map<Long, Item> known = new HashMap<>();
        try { for (Item item : query(context)) known.put(item.id, item); }
        catch (IOException | RuntimeException unavailable) {}
        List<Item> all = new ArrayList<>();
        for (Download.Saved file : files) {
            Item item = known.get(ContentUris.parseId(file.uri));
            if (item != null) all.add(item);
        }
        return all;
    }

    /**
     * Worker thread. Deletes files that belong to this installation and forgets their story.
     * Returns how many are gone. Android keeps the ones saved by a previous installation.
     */
    static int delete(Context context, Collection<Item> items) {
        List<Long> ids = new ArrayList<>();
        List<String> uris = new ArrayList<>();
        for (Item item : items) {
            try {
                if (context.getContentResolver().delete(item.uri, null, null) < 1) continue;
                ids.add(item.id);
                uris.add(item.uri.toString());
            } catch (RuntimeException notOurs) {}
        }
        if (!ids.isEmpty()) {
            Store.get(context).forget(ids);
            Engine.get(context).deleted(uris);
        }
        return ids.size();
    }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final WeakHashMap<ImageView, CancellationSignal> jobs = new WeakHashMap<>();
    /** A handful of large pictures would push a whole grid of small ones out, so they live apart. */
    private static final int LARGE = 600;
    private final LruCache<String, Bitmap> small, large;
    private volatile boolean closed;

    public Library(Context context) {
        app = context.getApplicationContext();
        int memory = app.getSystemService(ActivityManager.class).getMemoryClass() * 1024 * 1024;
        small = cache(memory / 8);
        large = cache(memory / 12);
    }

    private static LruCache<String, Bitmap> cache(int bytes) {
        return new LruCache<String, Bitmap>(bytes) {
            @Override protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
        };
    }

    /** From onTrimMemory. */
    void trim(int level) {
        large.evictAll();
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) small.evictAll();
        else small.trimToSize(small.maxSize() / 2);
    }

    void cancel(ImageView target) {
        CancellationSignal previous = jobs.remove(target);
        if (previous != null) previous.cancel();
    }

    /** Bind on the UI thread, including when a cell is reused for a different file. */
    public void load(ImageView target, Item item, int pixels) {
        cancel(target);
        int side = Math.max(48, Math.min(1024, pixels));
        LruCache<String, Bitmap> cache = side > LARGE ? large : small;
        String key = item.uri + ":" + item.bytes + ":" + side;
        Bitmap cached = cache.get(key);
        target.setImageBitmap(cached);
        if (cached != null || closed) return;

        CancellationSignal token = new CancellationSignal();
        WeakReference<ImageView> ref = new WeakReference<>(target);
        jobs.put(target, token);
        pool.execute(() -> {
            if (closed || token.isCanceled() || ref.get() == null) return;
            Bitmap thumb = cache.get(key);
            if (thumb == null) thumb = thumbnail(item, side, token);
            if (closed || token.isCanceled()) return;
            final Bitmap result = thumb;
            main.post(() -> {
                ImageView view = ref.get();
                if (closed || view == null || jobs.get(view) != token) return;
                jobs.remove(view);
                if (result != null) {
                    cache.put(key, result);
                    view.setImageBitmap(result);
                }
            });
        });
    }

    private Bitmap thumbnail(Item item, int side, CancellationSignal token) {
        try {
            Bitmap result = app.getContentResolver().loadThumbnail(item.uri, new Size(side, side), token);
            if (result != null) return result;
        } catch (IOException | RuntimeException ignored) {
            // A Downloads URI may not support openTypedAssetFile, even for a valid local file.
        }
        if (token.isCanceled() || closed) return null;
        try {
            if (!item.video) return decode(app, item.uri, side * 2, side * side * 2);
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(app, item.uri);
                return retriever.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, side, side);
            } finally {
                retriever.release();
            }
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    /** Bound both texture size and decoded memory, preserving aspect ratio and EXIF orientation. */
    static Bitmap decode(Context context, Uri uri, int maxSide, int pixelBudget) throws IOException {
        ImageDecoder.Source source = ImageDecoder.createSource(context.getContentResolver(), uri);
        return ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
            double scale = Math.min(maxSide / (double) Math.max(w, h),
                    Math.sqrt(pixelBudget / ((double) w * h)));
            if (scale < 1) decoder.setTargetSize(Math.max(1, (int) (w * scale)), Math.max(1, (int) (h * scale)));
        });
    }

    @Override public void close() {
        closed = true;
        for (CancellationSignal job : jobs.values()) job.cancel();
        jobs.clear();
        pool.shutdownNow();
        main.removeCallbacksAndMessages(null);
        small.evictAll();
        large.evictAll();
    }
}
