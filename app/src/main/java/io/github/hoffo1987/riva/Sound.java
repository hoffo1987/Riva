package io.github.hoffo1987.riva;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** The sound of a saved video as a file of its own, with the same samples. Never the music a site only lends to a post. */
final class Sound {
    interface Said {
        /** Main thread. sound is null when there is no file. */
        void done(int text, Uri sound);
    }

    /** Sites without a music library: a sound can only have come with the video. The others do not always say. */
    private static final Set<String> OPEN = Set.of("Import", "X", "Bluesky", "Twitch", "Imgur", "LinkedIn", "Tumblr",
            "Dailymotion", "Mastodon");
    private static final int LARGEST = 4 * 1024 * 1024;
    private static final long MARGIN = 16L * 1024 * 1024;
    private static final AtomicBoolean BUSY = new AtomicBoolean();

    private Sound() {}

    /** While the post is at hand: whether the site says that this sound is the author's. */
    static boolean own(Album post, Album.Slide s) {
        return s.video && !s.silent && (s.original != null || s.own || OPEN.contains(post.origin));
    }

    static boolean may(Library.Item item) {
        return item.video && !item.name.contains("_senza_audio") && (item.sound || OPEN.contains(item.origin));
    }

    /** One at a time: a second tap while the first works does nothing. */
    static void save(MainActivity a, Library.Item item, Said said) {
        if (!may(item) || !BUSY.compareAndSet(false, true)) return;
        Context app = a.getApplicationContext();
        new Thread(() -> {
            Uri found = null;
            int text;
            try {
                found = known(app, name(item.name));
                text = found != null ? R.string.motore_sound_known : R.string.motore_sound_saved;
                if (found == null) found = copy(app, item.uri, name(item.name), item.folder + "/");
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                text = app.getCacheDir().getUsableSpace() < MARGIN ? R.string.motore_sound_full : R.string.motore_sound_none;
            } finally { BUSY.set(false); }
            Uri sound = found;
            int words = text;
            a.root.post(() -> { if (!a.isDestroyed()) said.done(words, sound); });
        }, "Riva-sound").start();
    }

    static String name(String video) {
        int dot = video.lastIndexOf('.');
        return (dot > 0 ? video.substring(0, dot) : video) + ".m4a";
    }

    private static Uri known(Context c, String name) {
        try (Cursor rows = c.getContentResolver().query(Library.DOWNLOADS, new String[]{"_id"},
                Folders.INSIDE + " AND _display_name = ? AND is_pending = 0 AND _size > 0", new String[]{name}, null)) {
            return rows != null && rows.moveToFirst() ? ContentUris.withAppendedId(Library.DOWNLOADS, rows.getLong(0)) : null;
        }
    }

    private static Uri copy(Context c, Uri video, String name, String folder) throws IOException {
        ContentResolver resolver = c.getContentResolver();
        MediaExtractor source = new MediaExtractor();
        Uri row = null;
        boolean whole = false;
        try (ParcelFileDescriptor in = resolver.openFileDescriptor(video, "r")) {
            if (in == null) throw new IOException("gone");
            source.setDataSource(in.getFileDescriptor());
            MediaFormat track = track(source);
            ContentValues fields = new ContentValues();
            fields.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            fields.put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4");
            fields.put(MediaStore.MediaColumns.RELATIVE_PATH, folder);
            fields.put(MediaStore.MediaColumns.IS_PENDING, 1);
            row = resolver.insert(Library.DOWNLOADS, fields);
            if (row == null) throw new IOException("no row");
            long[] wrote;
            try (ParcelFileDescriptor out = resolver.openFileDescriptor(row, "rw")) {
                if (out == null) throw new IOException("no file");
                wrote = mux(source, track, out);
                MediaStoreIO.settle(out.getFileDescriptor());
            }
            try (ParcelFileDescriptor out = resolver.openFileDescriptor(row, "r")) {
                if (out == null || !same(out, wrote)) throw new IOException("incomplete");
            }
            fields.clear();
            fields.put(MediaStore.MediaColumns.IS_PENDING, 0);
            whole = resolver.update(row, fields, null, null) == 1;
            if (!whole) throw new IOException("not published");
            return row;
        } finally {
            source.release();
            if (row != null && !whole) try { resolver.delete(row, null, null); } catch (RuntimeException ignored) {}
        }
    }

    /** Selects the sound track. An M4A holds AAC, and nothing here turns another kind into it. */
    private static MediaFormat track(MediaExtractor source) throws IOException {
        if (source.getDrmInitData() != null) throw new IOException("protected");
        for (int i = 0; i < source.getTrackCount(); i++) {
            MediaFormat f = source.getTrackFormat(i);
            if (!MediaFormat.MIMETYPE_AUDIO_AAC.equals(f.getString(MediaFormat.KEY_MIME))) continue;
            source.selectTrack(i);
            return f;
        }
        throw new IOException("no sound");
    }

    /** Samples written, and their bytes. */
    private static long[] mux(MediaExtractor source, MediaFormat track, ParcelFileDescriptor out) throws IOException {
        MediaMuxer mux = new MediaMuxer(out.getFileDescriptor(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        long samples = 0, bytes = 0, start = source.getSampleTime();
        boolean started = false;
        try {
            int index = mux.addTrack(track);
            mux.start();
            started = true;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            ByteBuffer buffer = ByteBuffer.allocateDirect(256 * 1024);
            for (; source.getSampleTrackIndex() >= 0; source.advance()) {
                long size = source.getSampleSize();
                if (size <= 0 || size > LARGEST) throw new IOException("sample");
                if (size > buffer.capacity()) buffer = ByteBuffer.allocateDirect((int) size);
                buffer.clear();
                if (source.readSampleData(buffer, 0) != size) throw new IOException("sample");
                info.set(0, (int) size, source.getSampleTime() - start, MediaCodec.BUFFER_FLAG_KEY_FRAME);
                mux.writeSampleData(index, buffer, info);
                samples++;
                bytes += size;
            }
            started = false;
            mux.stop();
        } finally {
            try { if (started) mux.stop(); } catch (RuntimeException unfinished) { /* The row is deleted. */ }
            mux.release();
        }
        if (samples == 0) throw new IOException("no sound");
        return new long[]{samples, bytes};
    }

    private static boolean same(ParcelFileDescriptor file, long[] wrote) throws IOException {
        MediaExtractor copy = new MediaExtractor();
        try {
            copy.setDataSource(file.getFileDescriptor());
            track(copy);
            long samples = 0, bytes = 0;
            do {
                samples++;
                bytes += Math.max(0, copy.getSampleSize());
            } while (copy.advance());
            return copy.getTrackCount() == 1 && samples == wrote[0] && bytes == wrote[1];
        } finally { copy.release(); }
    }
}
