package io.github.hoffo1987.riva;

import java.nio.ByteBuffer;

/** Reads only complete ISO BMFF metadata boxes in a bounded file prefix. */
final class VideoQuality implements Comparable<VideoQuality> {
    final int width, height;
    final long bitrate;
    final boolean audio;
    final double fps;

    private VideoQuality(int width, int height, long bitrate, boolean audio, double fps) {
        this.width = width;
        this.height = height;
        this.bitrate = bitrate;
        this.audio = audio;
        this.fps = fps;
    }

    @Override public int compareTo(VideoQuality other) {
        int pixels = Long.compare((long) width * height, (long) other.width * other.height);
        if (pixels != 0) return pixels;
        // Keep 29.97 and 30 in the same class. Unknown timing gets no high-fps bonus.
        int rate = Long.compare(rateClass(fps), rateClass(other.fps));
        return rate != 0 ? rate : Long.compare(bitrate, other.bitrate);
    }

    boolean betterPicture(int w, int h, double frameRate, long bandwidth) {
        if (w <= 0 || h <= 0 || w > 65535 || h > 65535 || !Double.isFinite(frameRate) || frameRate <= 0 ||
                bandwidth <= 0 || !audio) return false;
        long pixels = (long) w * h, current = (long) width * height;
        if (pixels != current) return pixels > current;
        if (rateClass(frameRate) != rateClass(fps)) return rateClass(frameRate) > rateClass(fps);
        // An MPD's total includes container overhead. Confirm the samples on disk.
        return bitrate > 0 && bandwidth > bitrate;
    }

    static long rateClass(double fps) {
        return fps > 0 ? Math.round(fps) : 30;
    }

    static VideoQuality sampled(int width, int height, long frames, long bytes, long durationUs) {
        if (width <= 0 || height <= 0 || frames <= 0 || bytes <= 0 || durationUs <= 0) return null;
        return new VideoQuality(width, height, Math.round(bytes * 8_000_000.0 / durationUs),
                true, frames * 1_000_000.0 / durationUs);
    }

    // MediaExtractor doesn't always expose VP9's decoder configuration. Keep
    // the exact configuration box from the sole video sample description.
    static byte[] vp9Config(byte[] prefix) {
        if (prefix == null) return null;
        try {
            Box box = new Box(ByteBuffer.wrap(prefix), 0, 0, prefix.length);
            for (String name : new String[]{"moov","trak","mdia","minf","stbl","stsd"}) {
                box = box.find(name);
                if (box == null) return null;
            }
            if (box.u32(4) != 1) return null;
            Box entry = box.at(box.start + 8);
            if (!entry.is("vp09")) return null;
            for (int p = entry.start + 78; p <= entry.end - 8;) {
                Box child = entry.at(p);
                if (child.is("vpcC") && child.length() >= 12 && child.length() <= 4096 &&
                        child.u32(0) == 0x01000000 && child.u16(10) == child.length() - 12)
                    return java.util.Arrays.copyOfRange(prefix, child.start, child.end);
                p = child.end;
            }
        } catch (IllegalArgumentException malformed) { return null; }
        return null;
    }

    // A movie atom can follow a multi-megabyte mdat. Only follow offsets
    // calculated from complete top-level headers, never search inside samples.
    static long metadataOffset(byte[] first, long total) {
        if (first == null || total <= first.length || first.length < 8) return -1;
        ByteBuffer bytes = ByteBuffer.wrap(first);
        int p = 0;
        while (p <= first.length - 8) {
            long length = Integer.toUnsignedLong(bytes.getInt(p));
            int type = bytes.getInt(p + 4);
            boolean extended = length == 1;
            if (extended) {
                if (p > first.length - 16) return -1;
                length = bytes.getLong(p + 8);
            }
            if (length < (extended ? 16 : 8) || length > total - p) return -1;
            long next = p + length;
            if (type == 0x6d6f6f76) return next > first.length ? p : -1; // moov
            if (next > first.length - 8) return total - next >= 8 ? next : -1;
            p = (int)next;
        }
        return -1;
    }

    /** Zero bitrate/fps means unavailable. A missing or incomplete moov yields null. */
    static VideoQuality read(byte[] prefix, long totalBytes) {
        if (prefix == null || prefix.length < 8 || (totalBytes > 0 && totalBytes < prefix.length))
            return null;
        try {
            Box file = new Box(ByteBuffer.wrap(prefix), 0, 0, prefix.length);
            Box movie = file.find("moov");
            if (movie == null) return null;
            // A top-level size of zero extends to EOF, which may be outside the prefix.
            if (file.u32(movie.offset) == 0 && totalBytes != prefix.length) return null;
            double duration = seconds(movie.find("mvhd"));
            boolean audio = false;
            VideoQuality best = null;
            for (int p = movie.start; p < movie.end;) {
                Box track = movie.at(p);
                p = track.end;
                if (!track.is("trak")) continue;
                Box media = track.find("mdia");
                if (media == null) continue;
                Box handler = media.find("hdlr");
                if (handler == null) continue;
                if (handler.type(8, "soun")) audio = true;
                if (!handler.type(8, "vide")) continue;
                VideoQuality candidate = video(track, media, duration, totalBytes);
                if (candidate != null && (best == null || candidate.compareTo(best) > 0))
                    best = candidate;
            }
            if (best == null) return null;
            return new VideoQuality(best.width, best.height, best.bitrate, audio, best.fps);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }

    private static VideoQuality video(Box track, Box media, double movieSeconds, long total) {
        int width = 0, height = 0;
        Box minf = media.find("minf");
        Box stbl = minf == null ? null : minf.find("stbl");
        Box stsd = stbl == null ? null : stbl.find("stsd");
        long bitrate = 0;
        if (stsd != null && stsd.u32(4) > 0) {
            // The visual sample entry holds the coded resolution. tkhd can be scaled.
            Box sample = stsd.at(stsd.start + 8);
            width = sample.u16(24);
            height = sample.u16(26);
            // Some visual descriptions end in four padding bytes after their extensions.
            for (int p = sample.start + 78; p <= sample.end - 8;) {
                Box child = sample.at(p);
                if (child.is("btrt")) {
                    bitrate = child.u32(8);
                    break;
                }
                p = child.end;
            }
        }
        if (width == 0 || height == 0) {
            Box header = track.find("tkhd");
            if (header == null) return null;
            int offset = header.version() == 1 ? 88 : 76;
            header.check(offset, 8);
            width = header.u16(offset);
            height = header.u16(offset + 4);
            if (width == 0 || height == 0) return null;
        }

        Box mdhd = media.find("mdhd");
        double duration = seconds(mdhd);
        long samples = 0;
        Box stts = stbl == null ? null : stbl.find("stts");
        if (stts != null && mdhd != null) {
            long entries = stts.u32(4);
            if (entries > (stts.length() - 8) / 8) throw new IllegalArgumentException();
            double ticks = 0;
            for (int i = 0; i < entries; i++) {
                long count = stts.u32(8 + i * 8);
                samples += count;
                ticks += (double) count * stts.u32(12 + i * 8);
            }
            long scale = timescale(mdhd);
            if (ticks > 0 && scale > 0) duration = ticks / scale;
        }
        if (duration <= 0) duration = movieSeconds;
        // stsz excludes other tracks and container overhead from the measured bit rate.
        Box sizes = stbl == null ? null : stbl.find("stsz");
        if (sizes != null) {
            long uniform = sizes.u32(4), count = sizes.u32(8);
            if (samples == 0) samples = count;
            double bytes = (double) uniform * count;
            if (uniform == 0) {
                if (count > (sizes.length() - 12) / 4) throw new IllegalArgumentException();
                for (int i = 0; i < count; i++) bytes += sizes.u32(12 + i * 4);
            }
            if (total > 0 && bytes > total) throw new IllegalArgumentException();
            if (bytes > 0 && duration > 0) bitrate = Math.round(bytes * 8 / duration);
        }
        // Never credit audio, attached artwork or container padding to this track.
        double fps = duration > 0 ? samples / duration : 0;
        return new VideoQuality(width, height, bitrate, false, fps);
    }

    private static long timescale(Box header) {
        return header.u32(header.version() == 1 ? 20 : 12);
    }

    private static double seconds(Box header) {
        if (header == null) return 0;
        long scale = timescale(header);
        if (scale == 0) return 0;
        boolean wide = header.version() == 1;
        long ticks = wide ? header.i64(24) : header.u32(16);
        if (ticks <= 0 || (!wide && ticks == 0xffffffffL)) return 0;
        return (double) ticks / scale;
    }

    /** Absolute offsets, no byte copies. Every read is bounded by its parent box. */
    private static final class Box {
        final ByteBuffer data;
        final int offset, start, end;

        Box(ByteBuffer data, int offset, int start, int end) {
            this.data = data;
            this.offset = offset;
            this.start = start;
            this.end = end;
        }

        int length() { return end - start; }

        void check(int offset, int count) {
            if (offset < 0 || offset > length() - count) throw new IllegalArgumentException();
        }

        int version() {
            check(0, 1);
            int version = data.get(start) & 255;
            if (version > 1) throw new IllegalArgumentException();
            return version;
        }

        int u16(int offset) {
            check(offset, 2);
            return data.getShort(start + offset) & 0xffff;
        }

        long u32(int offset) {
            check(offset, 4);
            return data.getInt(start + offset) & 0xffffffffL;
        }

        long i64(int offset) {
            check(offset, 8);
            return data.getLong(start + offset);
        }

        boolean type(int offset, String name) {
            check(offset, 4);
            return matches(start + offset, name);
        }

        private boolean matches(int p, String name) {
            for (int i = 0; i < 4; i++) if (data.get(p + i) != name.charAt(i)) return false;
            return true;
        }

        Box at(int p) {
            int offset = p - start;
            check(offset, 8);
            long size = u32(offset);
            int header = size == 1 ? 16 : 8;
            if (size == 1) size = i64(offset + 8);
            else if (size == 0) size = end - p;
            if (size < header || size > end - p) throw new IllegalArgumentException();
            return new Box(data, p, p + header, p + (int) size);
        }

        Box find(String name) {
            for (int p = start; p < end;) {
                Box child = at(p);
                if (child.is(name)) return child;
                p = child.end;
            }
            return null;
        }

        boolean is(String name) { return matches(offset + 4, name); }
    }
}
