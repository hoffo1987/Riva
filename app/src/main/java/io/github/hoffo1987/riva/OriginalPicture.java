package io.github.hoffo1987.riva;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/** A higher video rendition of a verified original-sound post, with no encoder. */
final class OriginalPicture {
    private static final long TOLERANCE_US = 250_000;
    private OriginalPicture() {}

    interface Output extends AutoCloseable {
        int addTrack(MediaFormat track) throws IOException;
        void start();
        void writeSampleData(int index, ByteBuffer buffer, MediaCodec.BufferInfo info) throws IOException;
        @Override void close() throws IOException;
    }

    interface Vp9Factory {
        Output open(File picture, File dest) throws IOException;
    }

    private static final class NativeOutput implements Output {
        final MediaMuxer mux;
        boolean started;
        NativeOutput(File dest, int rotation) throws IOException {
            mux = new MediaMuxer(dest.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            if (rotation != 0) mux.setOrientationHint(rotation);
        }
        public int addTrack(MediaFormat track) { return mux.addTrack(track); }
        public void start() { mux.start(); started = true; }
        public void writeSampleData(int index, ByteBuffer buffer, MediaCodec.BufferInfo info) {
            mux.writeSampleData(index, buffer, info);
        }
        public void close() {
            try { if (started) mux.stop(); } finally { mux.release(); }
        }
    }

    private static final class Track implements AutoCloseable {
        final MediaExtractor source = new MediaExtractor();
        final MediaFormat format;
        final long duration;
        final int width, height, rotation;

        Track(File file, boolean image, boolean standalone) throws IOException {
            try {
                source.setDataSource(file.getAbsolutePath());
                if (source.getTrackCount() != (standalone ? 1 : 2) || source.getDrmInitData() != null)
                    throw new IOException();
                int index = -1;
                for (int i = 0; i < source.getTrackCount(); i++) {
                    String mime = source.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
                    if (mime != null && mime.startsWith(image ? "video/" : "audio/")) {
                        if (index >= 0) throw new IOException();
                        index = i;
                    }
                }
                if (index < 0) throw new IOException();
                format = source.getTrackFormat(index);
                duration = format.getLong(MediaFormat.KEY_DURATION);
                width = image ? format.getInteger(MediaFormat.KEY_WIDTH) : 0;
                height = image ? format.getInteger(MediaFormat.KEY_HEIGHT) : 0;
                rotation = image && format.containsKey(MediaFormat.KEY_ROTATION)
                        ? format.getInteger(MediaFormat.KEY_ROTATION) : 0;
                if (duration <= 0 || duration > 24L*3600*1_000_000) throw new IOException();
                source.selectTrack(index);
                // An edit list can offset several AAC priming packets before time
                // zero. Use the track index to distinguish negative PTS from EOF.
                if (source.getSampleTrackIndex() < 0 || source.getSampleSize() <= 0 ||
                        source.getSampleTime() < (image ? 0 : -TOLERANCE_US) || source.getSampleTime() > TOLERANCE_US ||
                        (image && (source.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) == 0))
                    throw new IOException();
            } catch (IOException | RuntimeException e) {
                source.release();
                throw e;
            }
        }
        public void close() { source.release(); }
    }

    private static final class Samples {
        final Track track;
        final int output;
        long bytes, frames, last = -1;
        Samples(Track track, Output mux) throws IOException {
            this.track = track;
            output = mux.addTrack(track.format);
        }
        long next() {
            return track.source.getSampleTrackIndex() < 0 ? Long.MAX_VALUE : track.source.getSampleTime();
        }
        void copy(Output mux, ByteBuffer buffer, MediaCodec.BufferInfo info) throws IOException {
            MediaExtractor src = track.source;
            long time = src.getSampleTime(), length = src.getSampleSize();
            int flags = src.getSampleFlags();
            if (length <= 0 || length > buffer.capacity() || time < -TOLERANCE_US ||
                    (flags & ~MediaExtractor.SAMPLE_FLAG_SYNC) != 0) throw new IOException();
            buffer.clear();
            int read = src.readSampleData(buffer, 0);
            if (read != length) throw new IOException();
            info.set(0, read, time, (flags & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
            mux.writeSampleData(output, buffer, info);
            last = Math.max(last, time);
            frames++;
            bytes += read;
            src.advance();
        }
        void check() throws IOException {
            if (frames == 0 || Math.abs(last - track.duration) > TOLERANCE_US) throw new IOException();
        }
    }

    static VideoQuality measure(File complete, MediaStoreIO.Progress progress) {
        try (Track video = new Track(complete, true, false);
             Track audio = new Track(complete, false, false)) {
            if (audio.source.getSampleSize() <= 0) return null;
            long total = 0, count = 0;
            while (video.source.getSampleTime() >= 0) {
                long length = video.source.getSampleSize();
                if (length <= 0 || length > complete.length() - total || count > 2_000_000) return null;
                if ((count & 63) == 0 && (Thread.currentThread().isInterrupted() ||
                        (progress != null && !progress.update(0, -5)))) return null;
                total += length;
                count++;
                if (!video.source.advance()) break;
            }
            return VideoQuality.sampled(video.width, video.height, count, total, video.duration);
        } catch (IOException | RuntimeException unsupported) { return null; }
    }

    static VideoQuality improve(File complete, File picture, File dest, VideoQuality current,
                                Vp9Factory vp9, MediaStoreIO.Progress progress) throws IOException {
        if (current == null || !current.audio) return null;
        try (Track base = new Track(complete, true, false);
             Track pixels = new Track(picture, true, true);
             Track sound = new Track(complete, false, false)) {
            if (base.width != current.width || base.height != current.height ||
                    base.rotation != pixels.rotation ||
                    Math.abs((double) pixels.width * base.height / ((double) pixels.height * base.width) - 1) > .02 ||
                    Math.abs(base.duration - pixels.duration) > TOLERANCE_US ||
                    Math.abs(sound.duration - pixels.duration) > TOLERANCE_US) return null;
            boolean isVp9 = MediaFormat.MIMETYPE_VIDEO_VP9.equals(pixels.format.getString(MediaFormat.KEY_MIME));
            // Media3 preserves negative AAC timestamps in an edit list. The
            // platform muxer requires nonnegative input, so skip priming only there.
            if (!isVp9) {
                for (int i = 0; sound.source.getSampleTime() < 0; i++) {
                    if (i >= 32 || !sound.source.advance()) return null;
                }
            }
            VideoQuality measured;
            try (Output mux = isVp9 ? vp9.open(picture, dest) : new NativeOutput(dest, pixels.rotation)) {
                Samples video = new Samples(pixels, mux), audio = new Samples(sound, mux);
                mux.start();
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                ByteBuffer buffer = ByteBuffer.allocateDirect(512 * 1024);
                while (video.next() != Long.MAX_VALUE || audio.next() != Long.MAX_VALUE) {
                    if (Thread.currentThread().isInterrupted() ||
                            ((video.frames + audio.frames) % 64 == 0 && progress != null && !progress.update(0, -5)))
                        throw new IOException();
                    Samples part = video.next() <= audio.next() ? video : audio;
                    long size = part.track.source.getSampleSize();
                    if (size > 16L * 1024 * 1024) return null;
                    if (size > buffer.capacity()) buffer = ByteBuffer.allocateDirect((int)size);
                    part.copy(mux, buffer, info);
                }
                video.check();
                audio.check();
                measured = VideoQuality.sampled(pixels.width, pixels.height, video.frames, video.bytes, pixels.duration);
                if (measured == null || measured.compareTo(current) <= 0) return null;
            }
            try (Track saved = new Track(dest, true, false); Track audio = new Track(dest, false, false)) {
                return saved.width == pixels.width && saved.height == pixels.height &&
                        Math.abs(saved.duration - pixels.duration) < TOLERANCE_US &&
                        Math.abs(audio.duration - sound.duration) < TOLERANCE_US ? measured : null;
            }
        }
    }
}
