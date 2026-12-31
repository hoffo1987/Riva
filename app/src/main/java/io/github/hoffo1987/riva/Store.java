package io.github.hoffo1987.riva;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What MediaStore cannot remember: where a file came from and who made it. */
final class Store {
    static final class Note {
        String key, page, author = "", caption = "", origin = "";
        int index, count;
        /** MediaStore can number its rows again. The name tells whether this is still the same file. */
        String name;
        /** When a file picked on the phone was taken, 0 when unknown. */
        long taken;
        /** The sound belongs to the post. False when the site says otherwise, or nothing. */
        boolean sound;

        boolean fits(String file) { return name == null || name.equals(file); }
    }

    private static final class Base extends SQLiteOpenHelper {
        Base(Context c) {
            super(c, "riva.db", null, 2);
            // A screen that adds a request must not wait for the disk.
            setWriteAheadLoggingEnabled(true);
        }
        @Override public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE request (id INTEGER PRIMARY KEY AUTOINCREMENT, data TEXT NOT NULL)");
            db.execSQL("CREATE TABLE note (media INTEGER PRIMARY KEY, name TEXT, key TEXT, page TEXT, author TEXT, " +
                    "caption TEXT, origin TEXT, place INTEGER, count INTEGER, taken INTEGER, sound INTEGER NOT NULL DEFAULT 0)");
            db.execSQL("CREATE INDEX note_key ON note (key)");
        }
        @Override public void onUpgrade(SQLiteDatabase db, int from, int to) {
            if (from < 2) db.execSQL("ALTER TABLE note ADD COLUMN sound INTEGER NOT NULL DEFAULT 0");
        }
    }

    private static Store one;
    private final Base base;
    private long spare = -1;

    private Store(Context c) { base = new Base(c.getApplicationContext()); }

    static synchronized Store get(Context c) {
        if (one == null) one = new Store(c);
        return one;
    }

    /** Every known file by MediaStore id. Worker thread. */
    synchronized Map<Long, Note> notes() { return read(null); }

    /** The files of one post that were saved before. Some may be gone by now. */
    synchronized Map<Long, Note> notes(String key) {
        return key == null ? Collections.emptyMap() : read(key);
    }

    private Map<Long, Note> read(String key) {
        Map<Long, Note> all = new HashMap<>();
        try (Cursor c = base.getReadableDatabase().rawQuery("SELECT media, name, key, page, author, caption, origin, " +
                        "place, count, taken, sound FROM note" + (key == null ? "" : " WHERE key = ?"),
                key == null ? null : new String[]{key})) {
            while (c.moveToNext()) {
                Note n = new Note();
                n.name = c.getString(1);
                n.key = c.getString(2);
                n.page = c.getString(3);
                n.author = c.isNull(4) ? "" : c.getString(4);
                n.caption = c.isNull(5) ? "" : c.getString(5);
                n.origin = c.isNull(6) ? "" : c.getString(6);
                n.index = c.getInt(7);
                n.count = c.getInt(8);
                n.taken = c.getLong(9);
                n.sound = c.getInt(10) != 0;
                all.put(c.getLong(0), n);
            }
        } catch (SQLiteException unreadable) { /* The files are still there, only their story is lost. */ }
        return all;
    }

    synchronized void note(long media, Note n) {
        ContentValues v = new ContentValues();
        v.put("media", media);
        v.put("name", n.name);
        v.put("key", n.key);
        v.put("page", n.page);
        v.put("author", n.author);
        v.put("caption", n.caption);
        v.put("origin", n.origin);
        v.put("place", n.index);
        v.put("count", n.count);
        v.put("taken", n.taken);
        v.put("sound", n.sound ? 1 : 0);
        try { base.getWritableDatabase().replace("note", null, v); }
        catch (SQLiteException full) { /* The file itself is safe in Download/Riva. */ }
    }

    synchronized void forget(Collection<Long> mediaIds) {
        try {
            SQLiteDatabase db = base.getWritableDatabase();
            db.beginTransaction();
            try {
                for (Long id : mediaIds) db.delete("note", "media = ?", new String[]{String.valueOf(id)});
                db.setTransactionSuccessful();
            } finally { db.endTransaction(); }
        } catch (SQLiteException ignored) {}
    }

    /** Oldest first. A row that cannot be read is dropped, it must never stop the others. */
    synchronized List<Request> requests() {
        List<Request> all = new ArrayList<>();
        List<Long> broken = new ArrayList<>();
        try (Cursor c = base.getReadableDatabase().rawQuery("SELECT id, data FROM request ORDER BY id", null)) {
            while (c.moveToNext()) {
                try { all.add(Request.unpack(c.getLong(0), c.getString(1))); }
                catch (JSONException | RuntimeException unreadable) { broken.add(c.getLong(0)); }
            }
        } catch (SQLiteException ignored) {}
        for (Long id : broken) remove(id);
        return all;
    }

    /** A new row gets its id here. With a full disk the request still runs, it only cannot survive the process. */
    synchronized void put(Request r) {
        if (r.d.id < 0) return;
        try {
            ContentValues v = new ContentValues();
            v.put("data", r.pack());
            SQLiteDatabase db = base.getWritableDatabase();
            if (r.d.id > 0) db.update("request", v, "id = ?", new String[]{String.valueOf(r.d.id)});
            else r.d.id = db.insertOrThrow("request", null, v);
        } catch (SQLiteException | JSONException full) {
            if (r.d.id == 0) r.d.id = spare--;
        }
    }

    synchronized void remove(long id) {
        try { base.getWritableDatabase().delete("request", "id = ?", new String[]{String.valueOf(id)}); }
        catch (SQLiteException ignored) {}
    }
}
