package io.github.hoffo1987.riva;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;

public final class TestVideoQuality {
    private static int checks;

    private static void expect(boolean ok, String label) {
        checks++;
        if (!ok) throw new AssertionError(label);
    }

    private static byte[] join(byte[]... parts) {
        int size = 0;
        for (byte[] part : parts) size += part.length;
        ByteBuffer data = ByteBuffer.allocate(size);
        for (byte[] part : parts) data.put(part);
        return data.array();
    }

    private static byte[] words(int... values) {
        ByteBuffer data = ByteBuffer.allocate(values.length * 4);
        for (int value : values) data.putInt(value);
        return data.array();
    }

    private static byte[] name(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] box(String name, byte[]... children) {
        byte[] body = join(children);
        return join(words(body.length + 8), name(name), body);
    }

    private static byte[] large(String name, byte[]... children) {
        byte[] body = join(children);
        return join(words(1), name(name), words(0, body.length + 16), body);
    }

    private static byte[] handler(String type) {
        return box("hdlr", words(0, 0), name(type), new byte[13]);
    }

    private static byte[] tkhd(int w, int h, boolean wide) {
        return box("tkhd", words(wide ? 0x01000003 : 3), new byte[wide ? 84 : 72],
                words(w << 16, h << 16));
    }

    private static byte[] video(int w, int h, int ticksPerSample, int bytesPerSample) {
        return box("trak", tkhd(w, h, false), box("mdia", handler("vide"),
                box("mdhd", words(0, 0, 0, 30000, 300 * ticksPerSample)),
                box("minf", box("stbl",
                        box("stts", words(0, 1, 300, ticksPerSample)),
                        box("stsz", words(0, bytesPerSample, 300))))));
    }

    private static final byte[] AUDIO = box("trak", box("mdia", handler("soun")));
    private static final byte[] FTYP = box("ftyp", name("isom"), words(0), name("iso2"));

    private static VideoQuality quality(int width, int height, int period, int sampleSize) {
        return VideoQuality.read(box("moov", video(width, height, period, sampleSize)), 50000000);
    }

    static VideoQuality original() {
        return VideoQuality.read(box("moov", video(1080,1920,1000,6000), AUDIO), 5000000);
    }

    public static void main(String[] args) {
        byte[] video = video(1080, 1920, 1000, 6000);
        byte[] movie = join(FTYP, box("free", words(123)), box("moov", video, AUDIO));
        byte[] prefix = join(movie, words(9000000), name("mdat"), new byte[5]);
        VideoQuality q = VideoQuality.read(prefix, 9000000L + movie.length);
        byte[] late = join(FTYP,words(8000000),name("mdat"), movie);
        long end = FTYP.length + 8000000L;
        expect(VideoQuality.metadataOffset(late, end + movie.length) == end, "follow end of mdat");
        expect(VideoQuality.metadataOffset(late, end) == -1, "no room for moov");
        expect(VideoQuality.metadataOffset(join(FTYP,words(0),name("mdat"),movie), end) == -1, "never scan samples");
        expect(VideoQuality.metadataOffset(join(FTYP,words(1),name("mdat"),words(0,8000000)),end+3000) == end, "wide mdat");
        expect(VideoQuality.metadataOffset(join(FTYP,words(1),name("mdat"),words(-1,-1)),end) == -1, "invalid wide");
        expect(VideoQuality.metadataOffset(join(FTYP,words(500000),name("moov")),end) == FTYP.length, "oversized movie atom");
        expect(VideoQuality.metadataOffset(join(FTYP,words(5),name("moov")),end) == -1, "bad length");
        expect(quality(2160,3840,1000,6000).compareTo(quality(1080,1920,500,8000)) > 0,"4K over 1080");
        expect(q != null && q.width == 1080 && q.height == 1920, "portrait");
        expect(q.audio && q.fps == 30 && q.bitrate == 1440000, "timing and exact stsz rate");
        for (int i = 0; i < movie.length; i++) {
            expect(VideoQuality.read(Arrays.copyOf(movie, i), 9000000) == null, "truncated " + i);
        }
        expect(VideoQuality.read(join(FTYP, large("moov", AUDIO, video)), -1).audio, "64-bit moov");
        expect(!VideoQuality.read(box("moov", video), -1).audio, "silent");
        expect(VideoQuality.read(box("moov", AUDIO), 8000000) == null, "audio only");
        expect(VideoQuality.read(box("mdat", movie), 8000000) == null, "no scan inside mdat");
        expect(VideoQuality.read(join(words(0), name("mdat"), movie), 9000000) == null, "EOF mdat");
        expect(VideoQuality.read(movie, movie.length - 1) == null, "contradictory total");
        expect(VideoQuality.read(null, -1) == null, "null");
        expect(VideoQuality.read(new byte[64], 2000) == null, "zeros");

        byte[] movieHeader = box("mvhd", words(0, 0, 0, 1000, 5000));
        byte[] wide = large("trak", tkhd(640, 480, true), box("mdia", handler("vide")));
        q = VideoQuality.read(box("moov", movieHeader, wide), 800000);
        expect(q.width == 640 && q.height == 480 && q.fps == 0, "tkhd v1");
        expect(q.bitrate == 0, "container bytes are not a video bitrate");
        expect(VideoQuality.rateClass(24) < VideoQuality.rateClass(25), "separate cinema and PAL");
        expect(VideoQuality.rateClass(59.94) == VideoQuality.rateClass(60), "NTSC and integer rate");
        VideoQuality sampled = VideoQuality.sampled(1080,1920,450,6827623,15000000);
        expect(sampled.audio && sampled.fps == 30 && sampled.bitrate == 3641399, "video bytes only");
        expect(VideoQuality.sampled(1080,1920,0,1,1)==null, "empty sample timeline");
        byte[] vpc = words(0x01000000,0x00288201,0x01010000);
        byte[] vp = box("moov",box("trak",box("mdia",box("minf",box("stbl",
                box("stsd",words(0,1),box("vp09",new byte[78],box("vpcC",vpc))))))));
        expect(Arrays.equals(VideoQuality.vp9Config(vp),vpc),"preserve VP9 configuration");
        expect(VideoQuality.vp9Config(Arrays.copyOf(vp,vp.length-1))==null,"truncated configuration");
        vp[vp.length-1]=1;
        expect(VideoQuality.vp9Config(vp)==null,"contradictory private data length");
        q = VideoQuality.read(box("moov", movieHeader, wide), -1);
        expect(q.bitrate == 0, "unknown total");

        byte[] sample = box("avc1", new byte[24], words(720 << 16 | 1280), new byte[50],
                box("avcC", words(0)), box("btrt", words(0, 5000000, 2420000)));
        byte[] desc = box("stsd", words(0, 1), sample);
        byte[] mediaHeader = box("mdhd", words(0x01000000, 0, 0, 0, 0, 1000, 0, 200));
        byte[] timing = box("stts", words(0, 2, 2, 20, 4, 40));
        byte[] sizes = box("stsz", words(0, 0, 6, 100, 200, 300, 400, 500, 600));
        byte[] track = box("trak", tkhd(1080, 1920, false), box("mdia", mediaHeader,
                handler("vide"), box("minf", box("stbl", desc, timing, sizes))));
        q = VideoQuality.read(box("moov", track), 50000);
        expect(q.width == 720 && q.height == 1280, "coded size over scaled tkhd");
        expect(q.fps == 30 && q.bitrate == 84000, "variable timing and sizes");
        byte[] described = box("trak", box("mdia", handler("vide"), box("minf", box("stbl", desc))));
        q = VideoQuality.read(box("moov", described), -1);
        expect(q.width == 720 && q.bitrate == 2420000, "average btrt without timing");
        byte[] padded = box("avc1", new byte[24], words(640 << 16 | 480), new byte[50],
                box("avcC", words(0)), words(0));
        byte[] paddedTrack = box("trak", box("mdia", handler("vide"),
                box("minf", box("stbl", box("stsd", words(0, 1), padded)))));
        expect(VideoQuality.read(box("moov", paddedTrack), -1).width == 640, "padded description");
        expect(VideoQuality.read(box("moov", described, AUDIO, video), -1).width == 1080, "main track");
        byte[] eof = join(words(0), name("moov"), described);
        expect(VideoQuality.read(eof, eof.length) != null, "complete EOF moov");
        expect(VideoQuality.read(eof, eof.length + 1) == null, "incomplete EOF moov");
        expect(VideoQuality.read(box("moov", described, words(7), name("junk")), -1) == null, "invalid box size");
        expect(VideoQuality.read(join(words(1), name("moov"), words(-1, -1)), -1) == null, "size overflow");
        byte[] broken = box("trak", tkhd(800, 600, false), box("mdia", mediaHeader, handler("vide"),
                box("minf", box("stbl", box("stsz", words(0, 0, -1))))));
        expect(VideoQuality.read(box("moov", broken), -1) == null, "corrupt sample count");

        q = quality(1920, 1080, 1000, 6000);
        expect(q.compareTo(quality(720, 1280, 500, 20000)) > 0, "pixels first");
        expect(q.compareTo(quality(1080, 1920, 500, 2000)) < 0, "60 beats 30");
        expect(q.compareTo(quality(1080, 1920, 1001, 6100)) < 0, "29.97 and 30 equivalent");
        expect(q.compareTo(quality(1080, 1920, 1000, 6000)) == 0, "orientation independent");
        expect(q.compareTo(VideoQuality.read(movie, -1)) == 0, "audio selected by caller");

        Random random = new Random(7);
        byte[] valid = box("moov", track, AUDIO);
        for (int i = 0; i < 5000; i++) {
            byte[] mutation = valid.clone();
            int position = random.nextInt(mutation.length - 3);
            ByteBuffer.wrap(mutation).putInt(position, random.nextInt());
            VideoQuality.read(mutation, -1);
            VideoQuality.vp9Config(mutation);
        }
        System.out.println("VideoQuality: " + checks + " checks, 5000 metadata mutations");
    }
}
