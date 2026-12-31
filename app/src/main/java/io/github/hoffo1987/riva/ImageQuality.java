package io.github.hoffo1987.riva;

/** Compares encodings of the same photograph using only the file headers. */
final class ImageQuality implements Comparable<ImageQuality> {
    final int width, height;
    private final double quantization, sampling;
    private final long bytes;

    private ImageQuality(int width, int height, double quantization, double sampling, long bytes) {
        this.width = width;
        this.height = height;
        this.quantization = quantization;
        this.sampling = sampling;
        this.bytes = Math.max(bytes, 0);
    }

    @Override public int compareTo(ImageQuality other) {
        int pixels = Long.compare((long) width * height, (long) other.width * other.height);
        if (pixels != 0) return pixels;
        int steps = Double.compare(other.quantization, quantization);
        if (steps != 0) return steps;
        int samples = Double.compare(sampling, other.sampling);
        return samples != 0 ? samples : Long.compare(bytes, other.bytes);
    }

    static ImageQuality read(byte[] prefix, long totalBytes) {
        if (prefix == null || prefix.length < 2 || (totalBytes > 0 && totalBytes < prefix.length))
            return null;
        if (be16(prefix, 0) == 0xffd8) return jpeg(prefix, totalBytes);
        if (prefix.length >= 24 && tag(prefix, 0, "\211PNG") && tag(prefix, 4, "\r\n\032\n")
                && be32(prefix, 8) == 13 && tag(prefix, 12, "IHDR")) {
            int width = be32(prefix, 16), height = be32(prefix, 20);
            if (width > 0 && height > 0) return new ImageQuality(width, height, 0, 1, totalBytes);
        }
        if (prefix.length >= 20 && tag(prefix, 0, "RIFF") && tag(prefix, 8, "WEBP"))
            return webp(prefix, totalBytes);
        return null;
    }

    private static ImageQuality jpeg(byte[] b, long total) {
        int[] tables = new int[4];
        int frame = -1;
        for (int p = 2; p < b.length;) {
            if (u8(b, p) != 0xff) return null;
            while (p < b.length && u8(b, p) == 0xff) p++;
            if (p == b.length) return null;
            int marker = u8(b, p++);
            if (marker == 1) continue;
            if (marker < 0xc0 || (marker >= 0xd0 && marker <= 0xd9) || b.length - p < 2)
                return null;
            int length = be16(b, p);
            if (length < 2 || length > b.length - p) return null;
            int end = p + length;
            p += 2;
            if (marker == 0xdb) {
                // One DQT marker can define several tables, including 16-bit steps.
                if (p == end) return null;
                while (p < end) {
                    int spec = u8(b, p++), id = spec & 15, bytes = 1 + (spec >> 4);
                    if (id > 3 || bytes > 2 || end - p < 64 * bytes) return null;
                    int sum = 0;
                    for (int i = 0; i < 64; i++, p += bytes) {
                        int value = bytes == 1 ? u8(b, p) : be16(b, p);
                        if (value == 0) return null;
                        sum += value;
                    }
                    tables[id] = sum;
                }
            } else if (marker == 0xc0 || marker == 0xc1 || marker == 0xc2) {
                if (frame >= 0 || end - p < 6) return null;
                int count = u8(b, p + 5);
                if (count < 1 || count > 4 || end - p != 6 + 3 * count) return null;
                frame = p;
            } else if (marker == 0xda) {
                // TikTok can put DQT *after* SOF. Stop before any encoded image data.
                if (frame < 0 || p == end) return null;
                int count = u8(b, p);
                if (count < 1 || count > u8(b, frame + 5) || length != 6 + 2 * count)
                    return null;
                return frameQuality(b, frame, tables, total);
            }
            p = end;
        }
        return null;
    }

    private static ImageQuality frameQuality(byte[] b, int p, int[] tables, long total) {
        int depth = u8(b, p), width = be16(b, p + 3), height = be16(b, p + 1);
        if (width == 0 || height == 0 || (depth != 8 && depth != 12)) return null;
        int count = u8(b, p + 5), maxH = 0, maxV = 0, blocks = 0, sum = 0;
        for (int i = 0; i < count; i++) {
            int hv = u8(b, p + 7 + 3 * i), id = u8(b, p + 8 + 3 * i);
            int h = hv >> 4, v = hv & 15;
            if (h < 1 || h > 4 || v < 1 || v > 4 || id > 3 || tables[id] == 0) return null;
            maxH = Math.max(maxH, h);
            maxV = Math.max(maxV, v);
            blocks += h * v;
            // Give luminance and the two chroma components together equal weight.
            sum += tables[id] * (count == 3 && i == 0 ? 2 : 1);
        }
        double steps = (double) sum / (count == 3 ? 4 : count) / (1 << (depth - 8));
        double sampling = (double) blocks / (count * maxH * maxV);
        return new ImageQuality(width, height, steps, sampling, total);
    }

    private static ImageQuality webp(byte[] b, long total) {
        long end = le32(b, 4) + 8, size = le32(b, 16);
        if ((total > 0 && end > total) || end < 20 + size) return null;
        int width, height;
        boolean lossless = false;
        if (tag(b, 12, "VP8L") && b.length >= 25 && size >= 5 && u8(b, 20) == 0x2f) {
            long bits = le32(b, 21);
            if ((bits >> 29) != 0) return null;
            width = 1 + (int) (bits & 0x3fff);
            height = 1 + (int) ((bits >> 14) & 0x3fff);
            lossless = true;
        } else if (tag(b, 12, "VP8 ") && b.length >= 30 && size >= 10 && (b[20] & 1) == 0
                && le24(b, 23) == 0x2a019d) {
            width = (u8(b, 26) | u8(b, 27) << 8) & 0x3fff;
            height = (u8(b, 28) | u8(b, 29) << 8) & 0x3fff;
            if (width == 0 || height == 0) return null;
        } else if (tag(b, 12, "VP8X") && b.length >= 30 && size == 10) {
            width = 1 + le24(b, 24);
            height = 1 + le24(b, 27);
        } else return null;
        // Only a known lossless encoding has no quantization. No JPEG scale for VP8.
        return new ImageQuality(width, height, lossless ? 0 : Double.POSITIVE_INFINITY, 1, total);
    }

    private static boolean tag(byte[] b, int p, String name) {
        for (int i = 0; i < 4; i++) if (u8(b, p + i) != name.charAt(i)) return false;
        return true;
    }

    private static int u8(byte[] b, int p) { return b[p] & 255; }
    private static int be16(byte[] b, int p) { return u8(b, p) << 8 | u8(b, p + 1); }
    private static int be32(byte[] b, int p) { return be16(b, p) << 16 | be16(b, p + 2); }
    private static int le24(byte[] b, int p) {
        return u8(b, p) | u8(b, p + 1) << 8 | u8(b, p + 2) << 16;
    }
    private static long le32(byte[] b, int p) { return le24(b, p) | (long) u8(b, p + 3) << 24; }
}
