package io.github.hoffo1987.riva;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;

public final class TestImageQuality {
    private static int checks;

    private static void expect(boolean ok, String label) {
        checks++;
        if (!ok) throw new AssertionError(label);
    }

    private static byte[] join(byte[]... parts) {
        int length = 0;
        for (byte[] part : parts) length += part.length;
        ByteBuffer b = ByteBuffer.allocate(length);
        for (byte[] part : parts) b.put(part);
        return b.array();
    }

    private static byte[] bytes(int... values) {
        byte[] b = new byte[values.length];
        for (int i = 0; i < values.length; i++) b[i] = (byte) values[i];
        return b;
    }

    private static byte[] segment(int marker, byte[] payload) {
        int length = payload.length + 2;
        return join(bytes(255, marker, length >> 8, length), payload);
    }

    private static byte[] table(int id, int value, boolean wide) {
        ByteBuffer data = ByteBuffer.allocate(wide ? 129 : 65);
        data.put((byte) (id | (wide ? 16 : 0)));
        for (int i = 0; i < 64; i++) {
            if (wide) data.putShort((short) value);
            else data.put((byte) value);
        }
        return data.array();
    }

    private static final byte[] SOI = bytes(255, 216);
    private static final byte[] SOS = segment(218, bytes(3, 1, 0, 2, 17, 3, 17, 0, 63, 0));

    private static byte[] frame(int marker, int depth, int width, int height, int hv) {
        return segment(marker, bytes(depth, height >> 8, height, width >> 8, width, 3,
                1, hv, 2, 2, 17, 1, 3, 17, 1));
    }

    private static byte[] jpeg(int width, int height, int y, int c, int hv) {
        return join(SOI, frame(192, 8, width, height, hv), segment(219, table(2, y, false)),
                segment(219, table(1, c, false)), SOS);
    }

    private static ImageQuality photo(int y, int c, int hv, long bytes) {
        return ImageQuality.read(jpeg(2048, 1366, y, c, hv), bytes);
    }

    private static byte[] webp(String type, byte[] data) {
        return ByteBuffer.allocate(20 + data.length).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0x46464952).putInt(data.length + 12).putInt(0x50424557)
                .put(type.getBytes(StandardCharsets.US_ASCII)).putInt(data.length).put(data).array();
    }

    private static void dimensions(byte[] data, int width, int height) {
        ImageQuality q = ImageQuality.read(data, 500000);
        expect(q != null && q.width == width && q.height == height, "size " + width + "x" + height);
        for (int i = 0; i < data.length; i++) {
            expect(ImageQuality.read(Arrays.copyOf(data, i), 500000) == null, "truncated " + i);
        }
    }

    private static ImageQuality readFile(Path path) throws IOException {
        try (InputStream input = Files.newInputStream(path)) {
            return ImageQuality.read(input.readNBytes(65536), Files.size(path));
        }
    }

    public static void main(String[] args) throws IOException {
        byte[] example = jpeg(2048, 1366, 9, 14, 34);
        dimensions(example, 2048, 1366);
        ImageQuality best = photo(9, 14, 34, 400000);
        expect(best.compareTo(photo(23, 35, 34, 800000)) > 0, "quantization before bytes");
        expect(best.compareTo(photo(10, 14, 34, 500000)) > 0, "luma table");
        expect(best.compareTo(photo(9, 15, 34, 500000)) > 0, "chroma table");
        expect(best.compareTo(photo(9, 14, 33, 300000)) < 0, "4:2:2 over 4:2:0");
        expect(photo(9, 14, 33, 400000).compareTo(photo(9, 14, 17, 300000)) < 0, "4:4:4");
        expect(best.compareTo(photo(9, 14, 34, 399999)) > 0, "bytes last");
        expect(best.compareTo(photo(9, 14, 34, 400000)) == 0, "same score");
        expect(best.compareTo(ImageQuality.read(jpeg(640, 480, 1, 1, 17), 900000)) > 0, "pixels first");
        byte[] dqt = segment(219, join(table(0, 1, false), table(1, 14, true), table(2, 9, true)));
        byte[] app = segment(225, join(SOI, frame(192, 8, 8, 8, 17), SOS));
        byte[] progressive = join(SOI, app, bytes(255), dqt, frame(194, 8, 2048, 1366, 34),
                segment(218, bytes(1, 1, 0, 0, 0, 0)));
        expect(best.compareTo(ImageQuality.read(progressive, 400000)) == 0, "combined wide DQT before SOF");
        byte[] wide = join(SOI, frame(193, 12, 2048, 1366, 34),
                segment(219, join(table(2, 9 * 16, true), table(1, 14 * 16, true))), SOS);
        expect(best.compareTo(ImageQuality.read(wide, 400000)) == 0, "sample depth normalization");
        byte[] coarse = join(SOI, frame(193, 8, 2048, 1366, 34),
                segment(219, join(table(2, 257, true), table(1, 257, true))), SOS);
        expect(best.compareTo(ImageQuality.read(coarse, 900000)) > 0, "16-bit high byte");
        expect(ImageQuality.read(join(SOI, frame(192, 8, 100, 100, 34), SOS), -1) == null, "no DQT");
        expect(ImageQuality.read(jpeg(1, 0, 9, 14, 34), -1) == null, "zero height");
        expect(photo(0, 14, 34, -1) == null, "zero quantization value");
        expect(photo(9, 14, 0x50, -1) == null, "invalid samples");
        expect(ImageQuality.read(join(SOI, segment(219, table(4, 1, false)), example), -1) == null,
                "unknown table");
        expect(ImageQuality.read(null, -1) == null, "null");
        expect(ImageQuality.read(example, 12) == null, "invalid total");
        expect(ImageQuality.read(join(SOI, bytes(255, 219, 255, 255)), -1) == null, "huge marker");
        expect(ImageQuality.read(join(SOI, bytes(255, 219, 0, 0)), -1) == null, "empty marker");
        expect(ImageQuality.read(new byte[100], -1) == null, "unsupported type");

        byte[] png = bytes(137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13, 73, 72, 68, 82,
                0, 0, 8, 0, 0, 0, 5, 86);
        dimensions(png, 2048, 1366);
        dimensions(webp("VP8 ", bytes(0, 0, 0, 157, 1, 42, 0, 200, 86, 69)), 2048, 1366);
        dimensions(webp("VP8X", bytes(0, 0, 0, 0, 255, 7, 0, 85, 5, 0)), 2048, 1366);
        byte[] lossless = webp("VP8L", ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)
                .put((byte) 47).putInt(2047 | (1365 << 14)).array());
        dimensions(lossless, 2048, 1366);
        expect(best.compareTo(ImageQuality.read(lossless, 250000)) < 0, "known lossless");
        expect(ImageQuality.read(webp("VP8L", bytes(47, 0, 0, 0, 224)), -1) == null, "VP8L version");

        Random random = new Random(11);
        for (int i = 0; i < 5000; i++) {
            byte[] mutation = progressive.clone();
            int position = random.nextInt(mutation.length - 3);
            ByteBuffer.wrap(mutation).putInt(position, random.nextInt());
            ImageQuality.read(mutation, -1);
        }
        System.out.println("ImageQuality: " + checks + " checks, 5000 header mutations");
        // Optional local fixtures, supplied in pairs (preferred file first).
        for (int i = 0; i < args.length; i += 2) {
            Path preferred = Path.of(args[i]), other = Path.of(args[i + 1]);
            ImageQuality a = readFile(preferred), b = readFile(other);
            expect(a != null && b != null && a.width == b.width && a.height == b.height, "fixture size");
            expect(a.compareTo(b) > 0 && b.compareTo(a) < 0, "fixture rank");
            expect(ImageQuality.read(Files.readAllBytes(preferred), -1)
                    .compareTo(ImageQuality.read(Files.readAllBytes(other), -1)) > 0, "without size");
            System.out.println(preferred.getFileName() + " > " + other.getFileName()
                    + " (" + a.width + "x" + a.height + ")");
        }
    }
}
