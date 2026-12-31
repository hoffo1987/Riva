package io.github.hoffo1987.riva;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.RandomAccessFile;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/** Complete, unencrypted HTTP Live Streaming playlists of the sites in Sites. No live streams, no DRM. */
final class Hls {
    /** done and total are bytes. total is an estimate from the running time, -1 until the first part is in. */
    interface Tick { boolean at(long done, long total) throws IOException; }

    /** Nothing to gain from another attempt with the same address. */
    static final class Refused extends IOException {
        final Download.Problem problem;
        Refused(Download.Problem problem) { super(problem.name()); this.problem = problem; }
    }

    static final class Variant {
        final String url;
        /** Separate sound track, or null when the picture playlist also carries it. */
        final String sound;
        final int width, height;
        final long bandwidth;
        Variant(String url, String sound, int width, int height, long bandwidth) {
            this.url = url; this.sound = sound; this.width = width; this.height = height; this.bandwidth = bandwidth;
        }
    }

    static final class Part {
        final String url;
        final long from, length;
        final double seconds;
        Part(String url, long from, long length, double seconds) {
            this.url = url; this.from = from; this.length = length; this.seconds = seconds;
        }
    }

    static final class Media {
        /** Header of fragmented MP4 parts, null for MPEG-TS. */
        Part init;
        final List<Part> parts = new ArrayList<>();
        double seconds;
    }

    private static final int MAX_TEXT = 4 * 1024 * 1024, MAX_PARTS = 10_000, TRIES = 4;
    private static final long MAX_PART = 128L * 1024 * 1024, MAX_FILE = 1024L * 1024 * 1024;
    private static final double MAX_SECONDS = 12 * 3600;
    private static final int MAX_SAMPLE = 16 * 1024 * 1024;
    /** Sampling rates of an ADTS header, by index. */
    private static final int[] RATES = {96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350};
    private static final Pattern ATTRIBUTE = Pattern.compile("([A-Z0-9-]+)=(\"[^\"]*\"|[^\",]*)(?:,|$)");
    private static final Pattern PLAYS = Pattern.compile("(?:avc[13]|hvc1|hev1|mp4a)(?:\\..*)?");

    private Hls() {}

    /** The answer is complete and still unusable, so asking again would only repeat it. */
    private static Refused broken() { return new Refused(Download.Problem.FILE); }

    static boolean playlist(String url) {
        URI u = Sites.plain(url);
        return u != null && u.getPath() != null && u.getPath().endsWith(".m3u8");
    }

    private static Map<String, String> attributes(String line) {
        Map<String, String> found = new HashMap<>();
        Matcher m = ATTRIBUTE.matcher(line.substring(line.indexOf(':') + 1));
        while (m.find()) {
            String value = m.group(2);
            found.put(m.group(1), value.startsWith("\"") ? value.substring(1, value.length() - 1) : value);
        }
        return found;
    }

    private static String[] lines(String text) throws IOException {
        if (text.startsWith("\ufeff")) text = text.substring(1);
        if (!text.startsWith("#EXTM3U")) throw broken();
        return text.split("\r?\n");
    }

    private static String resolve(String base, String address) throws IOException {
        try { return URI.create(base).resolve(address.trim()).toString(); }
        catch (IllegalArgumentException invalid) { throw broken(); }
    }

    private static void unlocked(Map<String, String> key) throws IOException {
        if (!"NONE".equals(key.get("METHOD"))) throw new Refused(Download.Problem.RIGHTS);
    }

    static Variant best(String text, String base) throws IOException { return best(text, base, 0); }

    /** Largest variant this app can put into an MP4, or null when the text is not a master playlist. */
    static Variant best(String text, String base, int limit) throws IOException {
        String[] lines = lines(text);
        Map<String, String> sounds = new HashMap<>();
        for (String line : lines) if (line.startsWith("#EXT-X-MEDIA:")) {
            Map<String, String> a = attributes(line);
            if ("AUDIO".equals(a.get("TYPE")) && a.get("GROUP-ID") != null &&
                    (!sounds.containsKey(a.get("GROUP-ID")) || "YES".equals(a.get("DEFAULT"))))
                sounds.put(a.get("GROUP-ID"), a.get("URI"));
        }
        Variant best = null;
        boolean master = false;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].startsWith("#EXT-X-SESSION-KEY:")) unlocked(attributes(lines[i]));
            if (!lines[i].startsWith("#EXT-X-STREAM-INF:")) continue;
            master = true;
            Map<String, String> a = attributes(lines[i]);
            while (++i < lines.length && (lines[i].isEmpty() || lines[i].startsWith("#")));
            if (i == lines.length) break;
            boolean plays = true;
            if (a.get("CODECS") != null) for (String codec : a.get("CODECS").split(","))
                plays &= PLAYS.matcher(codec.trim()).matches();
            if (!plays) continue;
            Matcher size = Pattern.compile("(\\d{1,5})x(\\d{1,5})").matcher(a.getOrDefault("RESOLUTION", ""));
            int width = size.matches() ? Integer.parseInt(size.group(1)) : 0;
            int height = width > 0 ? Integer.parseInt(size.group(2)) : 0;
            long bandwidth = number(a.getOrDefault("BANDWIDTH", "0"));
            String sound = a.get("AUDIO") == null ? null : sounds.get(a.get("AUDIO"));
            if (better(width, height, bandwidth, best, limit))
                best = new Variant(resolve(base, lines[i]), sound == null ? null : resolve(base, sound), width, height, bandwidth);
        }
        if (master && best == null) throw new Refused(Download.Problem.UNSUPPORTED);
        return best;
    }

    private static boolean better(int width, int height, long bandwidth, Variant best, int limit) {
        if (best == null) return true;
        boolean over = MediaStoreIO.over(Math.min(width, height), limit);
        if (over != MediaStoreIO.over(Math.min(best.width, best.height), limit)) return !over;
        long gain = (long) width * height - (long) best.width * best.height;
        // Above the limit the smallest is the nearest to what was asked for.
        return gain == 0 ? bandwidth > best.bandwidth : over ? gain < 0 : gain > 0;
    }

    private static long number(String text) throws IOException {
        try { return Long.parseLong(text.trim()); }
        catch (NumberFormatException invalid) { throw broken(); }
    }

    private static Part part(String url, String range, Part before, double seconds) throws IOException {
        if (range == null) return new Part(url, 0, -1, seconds);
        String[] sides = range.split("@", 2);
        long length = number(sides[0]), from;
        if (sides.length == 2) from = number(sides[1]);
        else if (before != null && before.length > 0 && before.url.equals(url)) from = before.from + before.length;
        else throw broken();
        if (length <= 0 || length > MAX_PART || from < 0 || from > Long.MAX_VALUE / 2) throw broken();
        return new Part(url, from, length, seconds);
    }

    static Media media(String text, String base) throws IOException {
        Media media = new Media();
        boolean ended = false;
        double seconds = 0;
        String range = null;
        Part before = null;
        for (String line : lines(text)) {
            line = line.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#EXTINF:")) {
                try { seconds = Double.parseDouble(line.substring(8).split(",", 2)[0].trim()); }
                catch (NumberFormatException invalid) { throw broken(); }
                if (!(seconds >= 0 && seconds < 3600)) throw broken();
            } else if (line.startsWith("#EXT-X-KEY:")) unlocked(attributes(line));
            else if (line.startsWith("#EXT-X-BYTERANGE:")) range = line.substring(17);
            else if (line.startsWith("#EXT-X-MAP:")) {
                Map<String, String> a = attributes(line);
                if (a.get("URI") == null) throw broken();
                Part init = part(resolve(base, a.get("URI")), a.get("BYTERANGE"), null, 0);
                if (!media.parts.isEmpty() && (media.init == null || !media.init.url.equals(init.url) ||
                        media.init.from != init.from)) throw new Refused(Download.Problem.UNSUPPORTED);
                media.init = init;
            } else if (line.equals("#EXT-X-ENDLIST")) ended = true;
            // The clock restarts at a discontinuity, and a joined file would play wrong.
            else if (line.equals("#EXT-X-DISCONTINUITY") ? !media.parts.isEmpty() :
                    line.equals("#EXT-X-GAP") || line.equals("#EXT-X-I-FRAMES-ONLY"))
                throw new Refused(Download.Problem.UNSUPPORTED);
            else if (!line.startsWith("#")) {
                before = part(resolve(base, line), range, before, seconds);
                media.parts.add(before);
                media.seconds += seconds;
                seconds = 0;
                range = null;
                if (media.parts.size() > MAX_PARTS || media.seconds > MAX_SECONDS) throw new Refused(Download.Problem.FILE);
            }
        }
        if (media.parts.isEmpty()) throw broken();
        if (!ended) throw new Refused(Download.Problem.UNSUPPORTED);
        return media;
    }

    /** Leaves a file in out only when every part arrived. The result still needs remux. */
    static void fetch(String url, String origin, File out, MediaStoreIO.Line line, Tick tick) throws IOException {
        String text = text(url, origin, line);
        Variant variant = best(text, url, line.limit);
        if (variant != null) {
            Variant top = best(text, url);
            line.larger |= MediaStoreIO.over(Math.min(top.width, top.height), line.limit);
            // Its picture alone would look complete and be silent: the caller has to ask for both tracks.
            if (variant.sound != null) throw new Refused(Download.Problem.UNSUPPORTED);
            url = variant.url;
            text = text(url, origin, line);
        }
        Media media = media(text, url);
        File part = new File(out.getPath() + ".part");
        boolean whole = false;
        try {
            long done = 0;
            double seconds = 0;
            try (RandomAccessFile file = new RandomAccessFile(part, "rw")) {
                if (media.init != null) {
                    done = load(media.init, origin, line, MAX_TEXT, new Tail(file, 0, null));
                    if (!box(file, 0, "ftyp", "moov")) throw broken();
                }
                for (Part next : media.parts) {
                    long start = done, estimate = seconds > 0 ? (long) (done / seconds * media.seconds) : -1;
                    done += load(next, origin, line, MAX_PART, new Tail(file, start,
                            n -> tick(tick, start + n, estimate < 0 ? -1 : Math.max(estimate, start + n))));
                    if (media.init == null ? !transport(file, start) : !box(file, start, "styp", "moof", "sidx", "emsg", "prft"))
                        throw broken();
                    if (done > MAX_FILE) throw new Refused(Download.Problem.FILE);
                    seconds += next.seconds;
                }
                file.getFD().sync();
            }
            tick(tick, done, done);
            whole = part.renameTo(out);
            if (!whole) throw new IOException("rename");
        } finally { if (!whole) part.delete(); }
    }

    private static boolean transport(RandomAccessFile file, long at) throws IOException {
        file.seek(at);
        return file.read() == 0x47;
    }

    private static boolean box(RandomAccessFile file, long at, String... names) throws IOException {
        if (file.length() - at < 8) return false;
        byte[] head = new byte[8];
        file.seek(at);
        file.readFully(head);
        String name = new String(head, 4, 4, StandardCharsets.ISO_8859_1);
        for (String known : names) if (known.equals(name)) return true;
        return false;
    }

    private static void tick(Tick tick, long done, long total) throws IOException {
        if (Thread.currentThread().isInterrupted() || (tick != null && !tick.at(done, total))) throw new InterruptedIOException();
    }

    private interface Count { void at(long bytes) throws IOException; }

    private interface Target {
        /** Before every attempt: whatever the previous one left is dropped. */
        void restart() throws IOException;
        void write(byte[] data, int length, long total) throws IOException;
    }

    private static final class Tail implements Target {
        final RandomAccessFile file;
        final long start;
        final Count count;
        Tail(RandomAccessFile file, long start, Count count) { this.file = file; this.start = start; this.count = count; }
        @Override public void restart() throws IOException { file.setLength(start); file.seek(start); }
        @Override public void write(byte[] data, int length, long total) throws IOException {
            file.write(data, 0, length);
            if (count != null) count.at(total);
        }
    }

    private static String text(String url, String origin, MediaStoreIO.Line line) throws IOException {
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        load(new Part(url, 0, -1, 0), origin, line, MAX_TEXT, new Target() {
            @Override public void restart() { text.reset(); }
            @Override public void write(byte[] data, int length, long total) { text.write(data, 0, length); }
        });
        return text.toString(StandardCharsets.UTF_8.name());
    }

    private static long load(Part part, String origin, MediaStoreIO.Line line, long limit, Target target) throws IOException {
        for (int attempt = 1; ; attempt++) {
            try { return once(part, origin, line, limit, target); }
            catch (Refused refused) { throw refused; }
            catch (IOException failed) {
                // A read timeout is also an InterruptedIOException, but the download is still wanted.
                boolean canceled = failed instanceof InterruptedIOException && !(failed instanceof SocketTimeoutException);
                // A closed socket looks like any other failure.
                if (canceled || line.canceled) throw failed;
                // Only this part is asked for again: the ones before it stay.
                if (!line.online()) {
                    try { line.waitOnline(); }
                    catch (InterruptedException stop) {
                        Thread.currentThread().interrupt();
                        throw new InterruptedIOException();
                    }
                    attempt = 0;
                    continue;
                }
                if (attempt == TRIES) throw failed;
                try { Thread.sleep(400L << attempt); }
                catch (InterruptedException stop) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException();
                }
            }
        }
    }

    private static long once(Part part, String origin, MediaStoreIO.Line line, long limit, Target target) throws IOException {
        String url = part.url;
        for (int hop = 0; hop < 4; hop++) {
            if (Sites.address(url, origin) == null) throw new Refused(Download.Problem.UNSUPPORTED);
            URI address = URI.create(url);
            HttpsURLConnection http = (HttpsURLConnection) address.toURL().openConnection();
            try {
                line.begin(http);
                http.setInstanceFollowRedirects(false);
                http.setUseCaches(false);
                http.setConnectTimeout(12000);
                http.setReadTimeout(15000);
                http.setRequestProperty("User-Agent", PublicPost.AGENT);
                http.setRequestProperty("Accept", "*/*");
                http.setRequestProperty("Accept-Encoding", "identity");
                if (part.length > 0) http.setRequestProperty("Range", "bytes=" + part.from + "-" + (part.from + part.length - 1));
                int status;
                // HttpsURLConnection reports some broken answers with unchecked exceptions.
                try { status = http.getResponseCode(); } catch (RuntimeException invalid) { throw new IOException("answer"); }
                if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                    if (http.getHeaderField("Location") == null) throw new Refused(Download.Problem.SITE);
                    url = resolve(url, http.getHeaderField("Location"));
                    continue;
                }
                if (status == 429 || (status >= 400 && http.getHeaderField("Retry-After") != null)) throw new Refused(Download.Problem.WAIT);
                if (status == 404 || status == 410) throw new Refused(Download.Problem.GONE);
                if (status >= 400 && status < 500) throw new Refused(Download.Problem.SITE);
                if (status != (part.length > 0 ? 206 : 200)) throw new IOException("status");
                long size = http.getContentLengthLong(), expected = part.length > 0 ? part.length : size;
                if (size > limit) throw new Refused(Download.Problem.FILE);
                String encoding = http.getContentEncoding();
                if (encoding != null && !encoding.toLowerCase(Locale.ROOT).equals("identity")) throw new IOException("encoding");
                target.restart();
                long done = 0;
                try (InputStream in = http.getInputStream()) {
                    byte[] buffer = new byte[65536];
                    for (int n; (n = in.read(buffer)) != -1; ) {
                        if ((done += n) > limit) throw new Refused(Download.Problem.FILE);
                        tick(null, 0, 0);
                        target.write(buffer, n, done);
                    }
                }
                if (done == 0 || (expected >= 0 && done != expected)) throw new IOException("length");
                return done;
            } finally {
                line.end(http);
                http.disconnect();
            }
        }
        throw new IOException("redirects");
    }

    /** Copies the tracks of a transport stream or of a fragmented MP4 into a plain MP4, without encoding. */
    static void remux(File in, File out) throws IOException { copy(out, null, in); }

    /** One MP4 from a picture and a separate sound track, without encoding. */
    static void merge(File picture, File sound, File out, Tick tick) throws IOException { copy(out, tick, picture, sound); }

    private static final class Track {
        final MediaExtractor source = new MediaExtractor();
        MediaFormat format;
        boolean video;
        int output;
        long frames, first, last;

        void write(MediaMuxer mux, ByteBuffer data, MediaCodec.BufferInfo info, int offset, int size, long time, int flags) {
            // Frames that got their time by counting may meet the measured time of the next sample.
            if (frames++ == 0) first = time; else if (!video) time = Math.max(time, last + 1);
            info.set(offset, size, time, flags);
            mux.writeSampleData(output, data, info);
            last = Math.max(last, time);
        }
    }

    /**
     * Start and length of every raw AAC frame in a sample, one after the other, or null when it is one already.
     * From a transport stream Android gives a few frames at once, each with its ADTS header. MediaMuxer copies
     * them as they are, and an MP4 with those headers inside plays without sound.
     */
    static int[] frames(ByteBuffer data, int size) throws IOException {
        // No raw frame begins like this: it would be the mark that ends one.
        if (size < 7 || !synced(data, 0)) return null;
        int[] found = new int[16];
        int n = 0;
        for (int at = 0; at < size; ) {
            if (size - at < 7 || !synced(data, at)) throw new IOException("adts");
            int head = (data.get(at + 1) & 1) != 0 ? 7 : 9;
            int length = (data.get(at + 3) & 3) << 11 | (data.get(at + 4) & 255) << 3 | (data.get(at + 5) & 255) >> 5;
            if (length <= head || length > size - at || (data.get(at + 6) & 3) != 0) throw new IOException("adts");
            if (n == found.length) found = Arrays.copyOf(found, 2 * n);
            found[n++] = at + head;
            found[n++] = length - head;
            at += length;
        }
        return Arrays.copyOf(found, n);
    }

    private static boolean synced(ByteBuffer data, int at) {
        return (data.get(at) & 255) == 255 && (data.get(at + 1) & 0xf6) == 0xf0;
    }

    private static int rate(ByteBuffer data) throws IOException {
        int index = (data.get(2) & 255) >> 2 & 15;
        if (index >= RATES.length) throw new IOException("adts");
        return RATES[index];
    }

    private static Track track(File file, String kind) throws IOException {
        Track track = new Track();
        try {
            track.source.setDataSource(file.getAbsolutePath());
            for (int i = 0; i < track.source.getTrackCount(); i++) {
                MediaFormat format = track.source.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime == null || !mime.startsWith(kind)) continue;
                track.source.selectTrack(i);
                track.format = format;
                track.video = kind.equals("video/");
                if (track.source.getSampleTrackIndex() < 0) throw new IOException("empty");
                return track;
            }
        } catch (IOException | RuntimeException invalid) {
            track.source.release();
            throw invalid instanceof IOException ? (IOException) invalid : new IOException("tracks");
        }
        track.source.release();
        return null;
    }

    private static void copy(File out, Tick tick, File... inputs) throws IOException {
        List<Track> tracks = new ArrayList<>();
        boolean whole = false;
        long total = 0, done = 0;
        MediaMuxer mux = null;
        try {
            Track picture = track(inputs[0], "video/"), sound = track(inputs[inputs.length - 1], "audio/");
            if (picture != null) tracks.add(picture);
            if (sound != null) tracks.add(sound);
            if (picture == null || (inputs.length == 2 && sound == null)) throw new IOException("tracks");
            for (File input : inputs) total += input.length();
            mux = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            if (picture.format.containsKey(MediaFormat.KEY_ROTATION))
                mux.setOrientationHint(picture.format.getInteger(MediaFormat.KEY_ROTATION));
            // A transport stream starts at any time. Both tracks move by the same amount, so they stay in step.
            // Two separate files start their own clocks at zero, except for the priming samples of the sound.
            long start = Long.MAX_VALUE;
            for (Track t : tracks) {
                t.output = mux.addTrack(t.format);
                start = Math.min(start, t.source.getSampleTime());
            }
            if (inputs.length == 2 || start < 0) start = 0;
            if (sound != null) for (int i = 0; sound.source.getSampleTrackIndex() >= 0 && sound.source.getSampleTime() < 0; i++)
                if (i >= 32 || !sound.source.advance()) throw new IOException("priming");
            mux.start();
            ByteBuffer buffer = ByteBuffer.allocateDirect(1024 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            for (long count = 0; ; count++) {
                Track next = null;
                for (Track t : tracks) if (t.source.getSampleTrackIndex() >= 0 &&
                        (next == null || t.source.getSampleTime() < next.source.getSampleTime())) next = t;
                if (next == null) break;
                long size = next.source.getSampleSize(), time = next.source.getSampleTime() - start;
                int flags = next.source.getSampleFlags();
                if (size <= 0 || size > MAX_SAMPLE || time < 0 || (flags & ~MediaExtractor.SAMPLE_FLAG_SYNC) != 0)
                    throw new IOException("sample");
                if (size > buffer.capacity()) buffer = ByteBuffer.allocateDirect((int) size);
                buffer.clear();
                if (next.source.readSampleData(buffer, 0) != size) throw new IOException("sample");
                flags = (flags & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                int[] frames = next.video ? null : frames(buffer, (int) size);
                if (frames == null) next.write(mux, buffer, info, 0, (int) size, time, flags);
                else for (int i = 0; i < frames.length; i += 2)
                    next.write(mux, buffer, info, frames[i], frames[i + 1], time + i / 2 * 1_024_000_000L / rate(buffer), flags);
                done += size;
                if (count % 64 == 0) tick(tick, Math.min(done, total), total);
                next.source.advance();
            }
            for (Track t : tracks) if (t.frames == 0) throw new IOException("empty");
            mux.stop();
            mux.release();
            mux = null;
            verify(out, tracks);
            whole = true;
        } catch (RuntimeException codec) {
            // MediaMuxer and MediaExtractor report bad input with unchecked exceptions.
            throw new IOException("muxer");
        } finally {
            for (Track t : tracks) t.source.release();
            if (mux != null) try { mux.release(); } catch (RuntimeException ignored) {}
            if (!whole) out.delete();
        }
    }

    private static void verify(File file, List<Track> written) throws IOException {
        for (Track t : written) {
            Track saved = track(file, t.video ? "video/" : "audio/");
            if (saved == null) throw new IOException("saved");
            try {
                if (Math.abs(saved.format.getLong(MediaFormat.KEY_DURATION) - (t.last - t.first)) > 1_000_000) throw new IOException("saved");
            } finally { saved.source.release(); }
        }
    }
}
