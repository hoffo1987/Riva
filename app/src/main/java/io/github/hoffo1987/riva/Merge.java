package io.github.hoffo1987.riva;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Puts one picture track and one sound track in a single file, sample by sample. There is no encoder. */
final class Merge {
    private static final int LARGEST = 16 * 1024 * 1024;
    private Merge() {}

    private static final class Track implements AutoCloseable {
        final MediaExtractor source = new MediaExtractor();
        MediaFormat format;
        String mime = "";
        int output, samples;
        long last = -1;

        Track(File file, String kind) throws IOException {
            try {
                source.setDataSource(file.getAbsolutePath());
                if (source.getDrmInitData() != null) throw new IOException("protected");
                for (int i = 0; i < source.getTrackCount() && format == null; i++) {
                    MediaFormat f = source.getTrackFormat(i);
                    String type = f.getString(MediaFormat.KEY_MIME);
                    if (type == null || !type.startsWith(kind)) continue;
                    source.selectTrack(i);
                    format = f;
                    mime = type;
                }
            } catch (IOException | RuntimeException e) {
                source.release();
                throw e;
            }
        }

        boolean ended() { return format == null || source.getSampleTrackIndex() < 0; }
        long time() { return ended() ? Long.MAX_VALUE : source.getSampleTime(); }
        void write(OriginalPicture.Output mux, ByteBuffer buffer, MediaCodec.BufferInfo info, int from, int size,
                   long time) throws IOException {
            info.set(from, size, time, (source.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                    ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
            mux.writeSampleData(output, buffer, info);
            last = time;
            samples++;
        }
        @Override public void close() { source.release(); }
    }

    private static final class Native implements OriginalPicture.Output {
        final MediaMuxer mux;
        boolean started;
        Native(File out, int container, int rotation) throws IOException {
            mux = new MediaMuxer(out.getAbsolutePath(), container);
            if (rotation != 0) mux.setOrientationHint(rotation);
        }
        @Override public int addTrack(MediaFormat track) { return mux.addTrack(track); }
        @Override public void start() { mux.start(); started = true; }
        @Override public void writeSampleData(int index, ByteBuffer buffer, MediaCodec.BufferInfo info) {
            mux.writeSampleData(index, buffer, info);
        }
        @Override public void close() {
            try { if (started) mux.stop(); } finally { mux.release(); }
        }
    }

    /**
     * sound may be the same file as picture, for a stream that only needs a normal container.
     * Every failure is an IOException, so the caller can go on with another version.
     */
    static void join(File picture, File sound, File out, OriginalPicture.Vp9Factory vp9,
                     MediaStoreIO.Progress progress) throws IOException {
        try (Track video = new Track(picture, "video/"); Track audio = new Track(sound, "audio/")) {
            if (video.ended()) throw new IOException("no picture");
            boolean silent = audio.ended();
            if (silent && sound != picture) throw new IOException("no sound");
            boolean vp = video.mime.startsWith("video/x-vnd.on2.vp");
            boolean opus = MediaFormat.MIMETYPE_AUDIO_OPUS.equals(audio.mime) ||
                    MediaFormat.MIMETYPE_AUDIO_VORBIS.equals(audio.mime);
            int rotation = video.format.containsKey(MediaFormat.KEY_ROTATION)
                    ? video.format.getInteger(MediaFormat.KEY_ROTATION) : 0;
            // A live playlist can start at any clock. One shift for both tracks keeps them together.
            long base = Math.min(video.time(), audio.time());
            try (OriginalPicture.Output mux = vp && (opus || silent)
                    ? new Native(out, MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM, rotation)
                    : vp && vp9 != null ? vp9.open(picture, out)
                    : new Native(out, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4, rotation)) {
                video.output = mux.addTrack(video.format);
                if (!silent) audio.output = mux.addTrack(audio.format);
                mux.start();
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                ByteBuffer buffer = ByteBuffer.allocateDirect(1024 * 1024);
                for (int n = 0; !video.ended() || !audio.ended(); n++) {
                    if (Thread.currentThread().isInterrupted() ||
                            (n & 63) == 0 && progress != null && !progress.update(0, MediaStoreIO.MERGING))
                        throw new IOException("stopped");
                    Track part = video.time() <= audio.time() ? video : audio;
                    long size = part.source.getSampleSize();
                    int flags = part.source.getSampleFlags();
                    if (size <= 0 || size > LARGEST || (flags & ~MediaExtractor.SAMPLE_FLAG_SYNC) != 0)
                        throw new IOException("sample");
                    if (size > buffer.capacity()) buffer = ByteBuffer.allocateDirect((int) size);
                    buffer.clear();
                    int read = part.source.readSampleData(buffer, 0);
                    if (read != size) throw new IOException("sample");
                    long time = part.source.getSampleTime() - base;
                    // A transport stream gives a few sound frames at once, each with a header that would mute an MP4.
                    int[] frames = part == audio && MediaFormat.MIMETYPE_AUDIO_AAC.equals(audio.mime)
                            ? Hls.frames(buffer, read) : null;
                    if (frames == null) part.write(mux, buffer, info, 0, read, time);
                    else for (int i = 0; i < frames.length; i += 2)
                        // A frame lasts 1024 samples. Counted times can pass the next measured one, and sound cannot go back.
                        part.write(mux, buffer, info, frames[i], frames[i + 1], Math.max(part.last + 1,
                                time + i / 2 * 1_024_000_000L / audio.format.getInteger(MediaFormat.KEY_SAMPLE_RATE)));
                    part.source.advance();
                }
            }
            if (video.samples == 0 || !silent && audio.samples == 0) throw new IOException("empty track");
        } catch (RuntimeException unsupported) {
            throw new IOException("unsupported tracks");
        }
        try (Track video = new Track(out, "video/"); Track audio = new Track(out, "audio/")) {
            if (video.ended() || sound != picture && audio.ended()) throw new IOException("unreadable");
        } catch (RuntimeException unreadable) {
            throw new IOException("unreadable");
        }
    }
}
