package io.github.hoffo1987.riva;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.SyncFailedException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;

/** Blocking operations for a worker thread. Files keep their original bytes. */
public final class MediaStoreIO {
    private MediaStoreIO() {}

    public interface Progress {
        /**
         * The total is -1 when unknown, or one of the phases below when there are no bytes to count.
         * Return false to cancel before publication.
         */
        boolean update(long bytes, long total);
    }

    /** From -2 to -5 the available versions are being compared. */
    static final long COMPARING = -2, RANKING = -4, IMPROVING = -5, MERGING = -6, CHECKING = -7;

    /** One writer seen from outside: how to stop it, when it may use the network, what it had to give up. */
    static class Line implements Progress {
        private final Set<HttpsURLConnection> open = ConcurrentHashMap.newKeySet();
        volatile boolean canceled;
        /** A smaller version, or the copy with a watermark, was all that could be saved. */
        volatile boolean reduced, marked;
        /** Longest short side the person wants for a video, 0 for the best there is. */
        volatile int limit;
        /** A version above that limit exists and was left where it is. */
        volatile boolean larger;
        /** Where the file goes. Imports stay in the main folder. */
        String folder = Folders.ROOT;

        @Override public boolean update(long bytes, long total) { return !canceled; }
        boolean online() { return true; }
        void waitOnline() throws InterruptedException {}
        /** The post may be read again for addresses that still work. */
        boolean renewable() { return false; }
        /** The same address is about to be tried again. */
        void retrying() {}
        /** The row exists from here on, still pending. */
        void created(Uri row) {}

        /** Before every connection: the network can have changed while none was open. */
        void begin(HttpsURLConnection http) throws Problem {
            open.add(http);
            if (canceled) throw new Stop();
            if (!online()) throw partial();
        }
        void end(HttpsURLConnection http) { open.remove(http); }

        /** Closes the sockets, not the request: a transfer that may go on will ask for the rest. */
        final void drop() {
            for (HttpsURLConnection http : open) {
                // disconnect() can block behind a socket read on some Android releases.
                new Thread(() -> {
                    try { http.disconnect(); } catch (RuntimeException ignored) {}
                }, "Riva-cancel").start();
            }
        }

        void cancel() {
            canceled = true;
            drop();
        }
    }

    private static final long FILE_LIMIT = 1024L * 1024 * 1024;
    private static final int MAX_VARIANTS = 8;
    static final int IG_VIDEO_LIMIT = 32;
    static int variantLimit(String kind, String origin) {
        return "video".equals(kind) && "Instagram".equals(origin) ? IG_VIDEO_LIMIT : MAX_VARIANTS;
    }
    private static final int PREVIEW_LIMIT = 6 * 1024 * 1024;
    private static final int RETRIES = 4;
    /** Comparing versions must never cost more than the wait it saves. */
    private static final long BUDGET = 3000;
    private static final long MARGIN = 32L * 1024 * 1024;
    private static final String TEMP = "riva-";
    private static final String[] INSTAGRAM = {"instagram.com", "cdninstagram.com", "fbcdn.net"};
    private static final String[] TIKTOK = {"tiktok.com", "tiktokcdn.com", "tiktokcdn-us.com",
            "tiktokcdn-eu.com", "tiktokv.com", "tiktokv.us"};
    private static final Pattern FULL_RANGE = Pattern.compile("(?i)bytes 0-([0-9]{1,18})/([0-9]{1,18})");

    /** Temporary files and pending rows of this process. Everything else with those names is an orphan. */
    private static final Set<String> FILES = ConcurrentHashMap.newKeySet();
    private static final Set<Uri> ROWS = ConcurrentHashMap.newKeySet();

    /** Network exceptions can contain signed URLs, so none of their text is ever kept. */
    static class Problem extends IOException {
        private static final long serialVersionUID = 1L;
        final Download.Problem why;
        /** Another address of the same file may still work. */
        final boolean tryNext;
        /** The address is good and the trip was not. The rest of the same file is worth asking for. */
        final boolean passing;
        /** Signed addresses stop working after a while. A new reading of the post gives new ones. */
        final boolean expired;

        Problem(Download.Problem why, String what, boolean tryNext) { this(why, what, tryNext, false, false); }
        private Problem(Download.Problem why, String what, boolean tryNext, boolean passing, boolean expired) {
            super(what);
            this.why = why;
            this.tryNext = tryNext;
            this.passing = passing;
            this.expired = expired;
        }
    }

    /** Going on with the other files would hit the same wall. */
    private static final class Stop extends Problem {
        private static final long serialVersionUID = 1L;
        final boolean canceled;
        /** Milliseconds the site asked for, 0 when it did not say. */
        final long pause;
        Stop() { super(Download.Problem.NONE, "canceled", false); canceled = true; pause = 0; }
        Stop(Download.Problem why, String what) { this(why, what, null); }
        Stop(Download.Problem why, String what, String retryAfter) {
            super(why, what, false);
            canceled = false;
            pause = retryAfter != null && retryAfter.trim().matches("[0-9]{1,6}") ? 1000 * Long.parseLong(retryAfter.trim()) : 0;
        }
    }

    private static Problem partial() {
        return new Problem(Download.Problem.TIMEOUT, "incomplete file", true, true, false);
    }
    private static Problem broken() {
        return new Problem(Download.Problem.FILE, "incomplete file", true);
    }
    private static Problem invalid() {
        return new Problem(Download.Problem.FILE, "not a supported photo or video", true);
    }
    private static Problem unavailable() {
        return new Problem(Download.Problem.SITE, "no direct file", false);
    }
    private static Stop storage() { return new Stop(Download.Problem.STORAGE, "storage"); }

    /** Do not continue a carousel when further transfers would hit the same global failure. */
    public static boolean stopBatch(Throwable error) {
        return error instanceof Stop;
    }

    static long pause(Throwable error) { return error instanceof Stop ? ((Stop) error).pause : 0; }

    static Download.Problem why(Throwable error) {
        return error instanceof Problem ? ((Problem) error).why : Download.Problem.FILE;
    }

    static boolean expired(Throwable error) {
        return error instanceof Problem && ((Problem) error).expired;
    }

    static Problem classify(IOException e) {
        if (e instanceof Problem) return (Problem) e;
        // Reject the failed TLS connection. Other supplied HTTPS mirrors are independent.
        if (e instanceof SSLHandshakeException || e instanceof SSLPeerUnverifiedException)
            return new Problem(Download.Problem.OFFLINE, "no secure connection", true);
        if (e instanceof UnknownHostException || e instanceof ConnectException || e instanceof NoRouteToHostException)
            return new Problem(Download.Problem.OFFLINE, "unreachable", true, true, false);
        return new Problem(Download.Problem.TIMEOUT, e instanceof SocketTimeoutException ? "no answer" : "interrupted",
                true, true, false);
    }

    private static boolean belongs(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }

    private static URI address(String url) {
        if (url == null || url.length() > 32768 || url.indexOf('\\') >= 0) return null;
        try {
            URI uri = new URI(url);
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || host.length() > 253 ||
                    uri.getRawUserInfo() != null || !(host.equalsIgnoreCase(uri.getRawAuthority()) ||
                    (host + ":443").equalsIgnoreCase(uri.getRawAuthority()))) return null;
            return uri;
        } catch (URISyntaxException ignored) { return null; }
    }

    /** Lower case host of a plain https address, or null. */
    static String host(String url) {
        URI uri = address(url);
        return uri == null ? null : uri.getHost().toLowerCase(Locale.ROOT);
    }

    private static URI checked(String url, String origin) {
        URI uri = address(url);
        if (uri == null || origin == null) return null;
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String[] domains = "Instagram".equals(origin) ? INSTAGRAM : "TikTok".equals(origin) ? TIKTOK : null;
        if (domains == null) return !"Import".equals(origin) && Sites.media(host, origin) ? uri : null;
        for (String domain : domains) if (belongs(host, domain)) return uri;
        return null;
    }

    /** Only for remote media URLs. A social page may never supply a content URI. */
    public static boolean allowed(String url, String origin) {
        return checked(url, origin) != null;
    }

    private static void report(Progress progress, long n, long total) throws Problem {
        if (Thread.currentThread().isInterrupted() || (progress != null && !progress.update(n, total)))
            throw new Stop();
    }

    private static void rest(long millis) throws Stop {
        try { Thread.sleep(millis); }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Stop();
        }
    }

    static long backoff(int attempt) { return Math.min(8000, 1000L << Math.max(0, attempt - 1)); }

    private static File temp(Context c, String name, String extension) throws Stop {
        try {
            File file = File.createTempFile(TEMP + name + "-", extension, c.getCacheDir());
            FILES.add(file.getName());
            return file;
        } catch (IOException e) { throw storage(); }
    }

    private static void discard(File file) {
        if (file == null) return;
        if (!file.delete()) file.deleteOnExit();
        FILES.remove(file.getName());
    }

    /**
     * One slide of a verified post, in its best version that can really be read. Each URL stays
     * intact, including signed query parameters. Never synthesize a rendition or convert a
     * video poster to a successful video download. What had to be given up is left on the line.
     */
    static Uri save(Context context, Album post, Album.Slide slide, String suffix,
                    InstagramLookup.Formats engine, OriginalPicture.Vp9Factory vp9, Line line) throws IOException {
        boolean instagram = "Instagram".equals(post.origin) && post.visit == null;
        if (slide.original != null && (slide.silent || !slide.video || !instagram)) throw unavailable();
        if (slide.silent && !(slide.video && instagram)) throw unavailable();
        String kind = slide.video ? "video" : "image", name = post.origin + "_" + suffix;
        Map<String,VideoQuality> measured = new HashMap<>();
        List<String> ranked = distinct(slide.urls, kind, post.origin);
        if (!slide.video && slide.compare > 1 && ranked.size() > 1)
            ranked = compare(ranked, Math.min(MAX_VARIANTS, slide.compare), post, line);
        if (slide.video && !slide.silent && (ranked.size() > 1 || slide.original != null))
            ranked = measure(ranked, post, slide.original, engine, measured, line);
        if (slide.video && line.limit > 0) {
            // The order of a picture track is already right. Only its size is missing.
            if (slide.silent && ranked.size() > 1) measure(ranked, post, null, null, measured, line);
            Map<String,Integer> sides = new HashMap<>(SitePost.sides(slide));
            for (Map.Entry<String,VideoQuality> m : measured.entrySet())
                sides.put(m.getKey(), Math.min(m.getValue().width, m.getValue().height));
            for (String url : ranked) line.larger |= over(sides.getOrDefault(url, 0), line.limit);
            ranked = within(ranked, sides, line.limit);
        }
        List<String> order = ranked;
        try {
            if (!order.isEmpty()) {
                int[] n = {0};
                Uri saved = firstAvailable(order, kind, post.origin, line, url ->
                        bring(context, post, slide, url, name, measured.get(url), vp9, line, n[0]++ == 0 ? RETRIES : 2, () -> {
                            if (lower(url, order, measured)) line.reduced = true;
                        }));
                return saved;
            }
        } catch (Problem e) {
            if (!e.tryNext || slide.fallback.isEmpty()) throw e;
            // New addresses of the clean copy come before the one with a watermark.
            if (e.expired && line.renewable()) throw e;
        }
        if (slide.fallback.isEmpty()) throw unavailable();
        return firstAvailable(slide.fallback, kind, post.origin, line, url ->
                bring(context, post, slide, url, name, null, vp9, line, 2, () -> line.marked = true));
    }

    /** Coded pictures are padded to blocks of 16 lines, so a 1080p video can say 1088. */
    static boolean over(int side, int limit) { return limit > 0 && side > limit + 8; }

    /** Best version within the limit first, then the rest of those, then the ones above it from the smallest. An unknown size is the last resort. */
    static List<String> within(List<String> ranked, Map<String,Integer> sides, int limit) {
        List<String> order = new ArrayList<>(), above = new ArrayList<>(), unknown = new ArrayList<>();
        for (String url : ranked) {
            int side = sides.getOrDefault(url, 0);
            (side <= 0 ? unknown : over(side, limit) ? above : order).add(url);
        }
        // Nothing is known, so nothing can be chosen better than the site did.
        if (order.isEmpty() && above.isEmpty()) return ranked;
        above.sort(Comparator.comparingInt(sides::get));
        order.addAll(above);
        order.addAll(unknown);
        return order;
    }

    /** What to say about the limit: above zero a larger version was left, below zero nothing was small enough. */
    static int fit(int width, int height, int limit, boolean larger) {
        int side = Math.min(width, height);
        return limit <= 0 || side <= 0 ? 0 : over(side, limit) ? -limit : larger ? limit : 0;
    }

    private static List<String> distinct(List<String> urls, String kind, String origin) {
        List<String> result = new ArrayList<>();
        for (String url : urls) {
            if (result.size() >= variantLimit(kind, origin)) break;
            if (allowed(url, origin) && !result.contains(url)) result.add(url);
        }
        return result;
    }

    /** Whether using this address means giving up a better one. Mirrors of the same file do not count. */
    static boolean lower(String used, List<String> ranked, Map<String,VideoQuality> measured) {
        String best = ranked.get(0);
        if (used.equals(best) || rendition(used).equals(rendition(best))) return false;
        VideoQuality a = measured.get(used), b = measured.get(best);
        return a == null || b == null || a.compareTo(b) < 0;
    }

    /** The part of an address that names the file. Hosts, signatures and expiry dates change between mirrors. */
    static String rendition(String url) {
        URI uri = URI.create(url);
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        int video = path.indexOf("/video/tos/");
        if (video >= 0) return path.substring(video);
        // This TikTok address is one door for every version. The file is named by its query.
        if (path.startsWith("/aweme/v1/play")) {
            StringBuilder key = new StringBuilder(path);
            String query = uri.getRawQuery();
            if (query != null) for (String part : query.split("&"))
                if (part.startsWith("video_id=") || part.startsWith("file_id=") || part.startsWith("ratio=") ||
                        part.startsWith("line=") || part.startsWith("item_id=")) key.append('&').append(part);
            return key.toString();
        }
        return path;
    }

    private static Uri bring(Context context, Album post, Album.Slide slide, String url, String name,
                             VideoQuality score, OriginalPicture.Vp9Factory vp9, Line line, int retries,
                             Runnable accepted) throws IOException {
        String kind = slide.video ? "video" : "image";
        boolean join = slide.video && !slide.sound.isEmpty() && !(score != null && score.audio);
        File sound = null, file = null, better = null;
        try {
            // The small track first: without it the large one would be useless.
            if (join) sound = firstAvailable(slide.sound, "video", post.origin, line, track ->
                    stage(context, track, null, post, line, RETRIES, 0));
            file = stage(context, url, kind, post, line, retries, 0);
            if (join) {
                report(line, 0, MERGING);
                File both = better = temp(context, "movie", ".mp4");
                try { Merge.join(file, sound, both, vp9, line); }
                catch (IOException unsupported) {
                    report(line, 0, MERGING);
                    if (free(context) < MARGIN) throw storage();
                    throw invalid();
                }
                discard(file);
                file = both;
                better = null;
            } else if (slide.original != null) {
                better = upgrade(context, file, url, post, slide.original, score, vp9, line);
                if (better != null) {
                    try {
                        Uri saved = publish(context, better, kind, name, false, true, line);
                        accepted.run();
                        return saved;
                    } catch (Problem e) {
                        if (!e.tryNext) throw e;
                    }
                }
            }
            Uri saved = publish(context, file, kind, name, slide.silent, join || slide.original != null, line);
            accepted.run();
            return saved;
        } finally {
            discard(sound);
            discard(file);
            discard(better);
        }
    }

    /** A private file that may still be missing its end. */
    private static final class Part {
        final File file;
        long total = -1;
        String tag;
        Part(File file) { this.file = file; }

        void restart() throws Stop {
            total = -1;
            tag = null;
            try { new FileOutputStream(file).close(); } catch (IOException e) { throw storage(); }
        }
    }

    /**
     * Brings one address to a private file. A dropped connection resumes where it stopped, and a
     * missing network is waited for, before anyone thinks about a smaller version.
     */
    private static File stage(Context context, String url, String kind, Album post, Line line,
                              int retries, long phase) throws IOException {
        Part part = new Part(temp(context, "clip", ".mp4"));
        Progress show = phase == 0 ? line : (n, total) -> line.update(0, phase);
        boolean keep = false;
        long high = 0;
        int tries = 0;
        try {
            while (true) {
                try {
                    if (playlist(url)) stream(context, url, kind, post, part, show, line);
                    else body(context, url, kind, post, part, show, line);
                    keep = true;
                    return part.file;
                } catch (Problem e) {
                    if (!e.passing) throw e;
                    report(line, 0, phase == 0 ? -1 : phase);
                    // A long file over a poor network is fine as long as each try brings a new piece.
                    long have = part.file.length();
                    if (have >= high + 262144) {
                        high = have;
                        tries = 0;
                    }
                    if (!line.online()) {
                        try { line.waitOnline(); }
                        catch (InterruptedException stop) {
                            Thread.currentThread().interrupt();
                            throw new Stop();
                        }
                        continue;
                    }
                    // Every fragment of a playlist has already had its own retries.
                    if (++tries > (playlist(url) ? Math.min(1, retries) : retries)) throw e;
                    line.retrying();
                    rest(backoff(tries));
                }
            }
        } finally {
            if (!keep) discard(part.file);
        }
    }

    static long needed(long length, long have) { return length - have + length + MARGIN; }

    // The free space of the shared volume and of the cache is the same on every supported phone.
    @android.annotation.SuppressLint("UsableSpace")
    private static long free(Context context) { return context.getCacheDir().getUsableSpace(); }

    private static void body(Context context, String url, String kind, Album post, Part part, Progress show,
                             Line line) throws IOException {
        fetch(url, post, FILE_LIMIT, show, line, -1, 0, part, (in, length, from) -> {
            // The file exists twice for a moment: once here, once in Download/Riva.
            if (length > 0 && free(context) < needed(length, from)) throw storage();
            try (FileOutputStream out = new FileOutputStream(part.file, from > 0)) {
                long done = from;
                if (from == 0 && kind != null) {
                    byte[] header = new byte[32];
                    readFormat(in, header, kind);
                    out.write(header);
                    done = header.length;
                }
                return copy(in, out, done, length, FILE_LIMIT, show);
            } catch (Problem e) {
                throw e;
            } catch (IOException e) { throw storage(); }
        });
    }

    static boolean playlist(String url) {
        String path = URI.create(url).getPath();
        return path != null && path.toLowerCase(Locale.ROOT).endsWith(".m3u8");
    }

    static Problem refused(Download.Problem why) {
        if (why == Download.Problem.STORAGE) return storage();
        if (why == Download.Problem.WAIT) return new Stop(why, "asked to wait");
        if (why == Download.Problem.GONE || why == Download.Problem.SITE)
            return new Problem(Download.Problem.SITE, "expired or refused", true, false, true);
        return new Problem(why, "unusable playlist", true);
    }

    /** Playlists give a chain of fragments. Repack them, so galleries see an ordinary file. */
    private static void stream(Context context, String url, String kind, Album post, Part part, Progress show,
                               Line line) throws IOException {
        part.restart();
        try {
            Hls.fetch(url, post.origin, part.file, line, (done, total) -> {
                // Once the parts are deleted there is room again, so it is measured while they are here.
                if (free(context) < MARGIN) throw new Hls.Refused(Download.Problem.STORAGE);
                return show.update(done, total);
            });
        } catch (Hls.Refused e) {
            throw refused(e.problem);
        } catch (IOException e) {
            if (Thread.currentThread().isInterrupted() || !show.update(0, -1)) throw new Stop();
            throw classify(e);
        }
        if (kind == null) return;
        // Repacking writes the film a second time, and so does the copy into Download/Riva.
        if (free(context) < part.file.length() + MARGIN) throw storage();
        File plain = temp(context, "movie", ".mp4");
        try {
            Merge.join(part.file, part.file, plain, null, (n, total) -> show.update(0, total));
            if (!part.file.delete() || !plain.renameTo(part.file)) throw storage();
        } catch (Problem e) {
            throw e;
        } catch (IOException unsupported) {
            report(show, 0, MERGING);
            if (free(context) < MARGIN) throw storage();
            // Fragmented MP4 is already readable. Anything else must be a file this phone understands.
            try (FileInputStream in = new FileInputStream(part.file)) { readFormat(in, new byte[32], kind); }
        } finally { discard(plain); }
    }

    // Normal path keeps the best complete MP4 unchanged. Only a higher
    // picture rendition of the same positively identified original can upgrade it.
    // An optional upgrade never asks Android to evict the user's other caches,
    // and never costs the person the complete file that is already here.
    private static File upgrade(Context context, File base, String url, Album post, InstagramLookup.Original original,
                                VideoQuality score, OriginalPicture.Vp9Factory vp9, Line line) throws IOException {
        List<String> alternatives = original.higherPictures(url, score, line.limit);
        line.larger |= original.higherPictures(url, score).size() > alternatives.size();
        boolean inspect = score == null || score.fps <= 0 || score.bitrate <= 0;
        if ((!inspect && alternatives.isEmpty()) || free(context) < 4 * base.length()) return null;
        try (FileInputStream in = new FileInputStream(base)) { checkBoxes(in.getChannel(), base.length()); }
        long[] phase = {IMPROVING};
        Progress working = (done, total) -> line.update(0, phase[0]);
        if (inspect) {
            VideoQuality actual = OriginalPicture.measure(base, working);
            if (actual != null) score = actual;
            alternatives = original.higherPictures(url, score, line.limit);
            line.larger |= original.higherPictures(url, score).size() > alternatives.size();
        }
        VideoQuality highest = score;
        List<String> lost = new ArrayList<>();
        File best = null;
        boolean keep = false;
        try {
            for (String picture : alternatives) {
                if (best != null && !original.higherPictures(url, highest).contains(picture)) continue;
                File extra = null, result = null;
                try {
                    phase[0] = IMPROVING;
                    extra = stage(context, picture, "video", post, line, 2, IMPROVING);
                    try (FileInputStream in = new FileInputStream(extra)) { checkBoxes(in.getChannel(), extra.length()); }
                    phase[0] = MERGING;
                    result = temp(context, "movie", ".mp4");
                    VideoQuality actual = OriginalPicture.improve(base, extra, result, score, vp9, working);
                    if (actual != null && actual.compareTo(highest) > 0) {
                        discard(best);
                        best = result;
                        highest = actual;
                        result = null;
                    }
                } catch (IOException | RuntimeException unsupported) {
                    report(line, 0, IMPROVING);
                    // Asked to wait, or no room: the complete file that is already here is enough.
                    boolean stop = stopBatch(unsupported);
                    if (extra == null || stop) lost.add(picture);
                    if (stop) break;
                } finally {
                    discard(extra);
                    discard(result);
                }
            }
            lost.retainAll(original.higherPictures(url, highest, line.limit));
            if (!lost.isEmpty()) line.reduced = true;
            keep = true;
            return best;
        } finally {
            if (!keep) discard(best);
        }
    }

    private static final int PREFIX = 64 * 1024;
    private static final int METADATA_LIMIT = 2 * 1024 * 1024;
    private static final Pattern PROBE_RANGE = Pattern.compile("(?i)bytes ([0-9]{1,18})-([0-9]{1,18})/([0-9]{1,18})");

    private static long probeSize(String header, long offset, long end, long length) throws IOException {
        Matcher m = PROBE_RANGE.matcher(header == null ? "" : header.trim());
        if (!m.matches()) throw broken();
        long first = Long.parseLong(m.group(1)), last = Long.parseLong(m.group(2)), total = Long.parseLong(m.group(3));
        if (first != offset || last < first || last >= total || last > end ||
                (length >= 0 && length != last - first + 1)) throw broken();
        return total;
    }

    /**
     * Where the body belongs in a file that already has some bytes: after them, or at 0 when the
     * server sent everything again. -1 when it cannot be joined to what is here.
     */
    static long resume(int status, String range, long have, long total) {
        if (status != 206) return status == 200 ? 0 : -1;
        Matcher m = PROBE_RANGE.matcher(range == null ? "" : range.trim());
        if (!m.matches()) return -1;
        long first = Long.parseLong(m.group(1)), last = Long.parseLong(m.group(2)), size = Long.parseLong(m.group(3));
        return first == have && last == size - 1 && (total < 0 || size == total) ? have : -1;
    }

    /** The mark that proves the file did not change in between. A weak tag cannot be used with If-Range. */
    static String validator(String tag, String modified) {
        if (tag != null && tag.startsWith("\"") && tag.length() > 2) return tag;
        return modified != null && !modified.isEmpty() ? modified : null;
    }

    private static byte[] readBlock(InputStream in, int capacity) throws IOException {
        byte[] data = new byte[capacity];
        int used = 0;
        while (used < capacity) {
            int n = read(in, data, used, capacity - used);
            if (n <= 0) break;
            used += n;
        }
        return used == capacity ? data : java.util.Arrays.copyOf(data, used);
    }

    private static VideoQuality probe(String url, Album post, Line line) throws IOException {
        Progress show = (n, total) -> line.update(0, COMPARING);
        long[] movie = {-1, -1};
        VideoQuality result = fetch(url, post, FILE_LIMIT, show, line, 0, PREFIX, null, (in, size, from) -> {
            byte[] data = readBlock(in, size > 0 ? (int)Math.min(PREFIX, size) : PREFIX);
            VideoQuality meta = VideoQuality.read(data, size);
            if (meta == null) {
                movie[0] = VideoQuality.metadataOffset(data, size);
                movie[1] = size;
            }
            return meta;
        });
        if (result != null || movie[0] < 0) return result;
        int cap = (int)Math.min(METADATA_LIMIT, movie[1] - movie[0]);
        return fetch(url, post, FILE_LIMIT, show, line, movie[0], cap, null, (in, size, from) -> {
            if (size != movie[1]) return null;
            return VideoQuality.read(readBlock(in, cap), size);
        });
    }

    private static ImageQuality probeImage(String url, Album post, Line line) throws IOException {
        Progress show = (n, total) -> line.update(0, COMPARING);
        // A long profile or a camera note can push the interesting part past the first block.
        for (int block : new int[]{PREFIX, 4 * PREFIX}) {
            long[] total = {-1};
            ImageQuality score = fetch(url, post, FILE_LIMIT, show, line, 0, block, null, (in, size, from) -> {
                total[0] = size;
                return ImageQuality.read(readBlock(in, size > 0 ? (int)Math.min(block, size) : block), size);
            });
            if (score != null || total[0] <= block) return score;
        }
        return null;
    }

    /** Runs a few small reads side by side. Whatever has not answered in time stays null. */
    private static <T> List<T> sample(List<Callable<T>> work, Line line) throws Stop {
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(4, work.size()));
        List<T> result = new ArrayList<>();
        try {
            for (Future<T> f : pool.invokeAll(work, BUDGET, TimeUnit.MILLISECONDS)) {
                T value = null;
                if (!f.isCancelled()) try { value = f.get(); }
                catch (ExecutionException e) {
                    // Some hosts do not implement Range. A rate limit is an answer for all of them.
                    if (e.getCause() instanceof Stop && !((Stop) e.getCause()).canceled) throw (Stop) e.getCause();
                }
                result.add(value);
            }
            if (line.canceled) throw new Stop();
            if (line.online()) return result;
            // The network left in the middle. Those silences say nothing about the versions.
            line.waitOnline();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Stop();
        } finally {
            pool.shutdownNow();
            // Only late probes can be open here: a line has one writer.
            line.drop();
        }
        return sample(work, line);
    }

    /**
     * Only reorder known entries. A valid yet unmeasurable original is not demoted in favour of a
     * lower-quality preview merely because its description could not be read.
     */
    static <Q> List<String> rank(List<String> urls, Map<String,Q> measured, Comparator<Q> better) {
        List<String> known = new ArrayList<>(), ranked = new ArrayList<>(urls);
        for (String url : ranked) if (measured.containsKey(url)) known.add(url);
        known.sort((a, b) -> better.compare(measured.get(a), measured.get(b)));
        int index = 0;
        for (int i = 0; i < ranked.size(); i++)
            if (measured.containsKey(ranked.get(i))) ranked.set(i, known.get(index++));
        return ranked;
    }

    // Different TikTok hosts can serve the same frame at the same resolution
    // with different JPEG quantization. Compare what each one really sends.
    private static List<String> compare(List<String> urls, int count, Album post, Line line) throws IOException {
        report(line, 0, COMPARING);
        List<String> first = urls.subList(0, Math.min(count, urls.size()));
        List<Callable<ImageQuality>> work = new ArrayList<>();
        for (String url : first) work.add(() -> probeImage(url, post, line));
        List<ImageQuality> scores = sample(work, line);
        Map<String,ImageQuality> measured = new HashMap<>();
        for (int i = 0; i < first.size(); i++) if (scores.get(i) != null) measured.put(first.get(i), scores.get(i));
        return rank(urls, measured, Comparator.reverseOrder());
    }

    // On social sites the headline dimensions often refer to the upload. Rank
    // actual muxed MP4 variants by their own metadata before committing any bytes.
    private static List<String> measure(List<String> urls, Album post, InstagramLookup.Original original,
                                        InstagramLookup.Formats engine, Map<String,VideoQuality> measured,
                                        Line line) throws IOException {
        Map<String,List<String>> groups = new LinkedHashMap<>();
        for (String url : urls)
            if (!playlist(url)) groups.computeIfAbsent(rendition(url), k -> new ArrayList<>()).add(url);
        if (original == null && groups.size() < 2) return urls;
        report(line, 0, COMPARING);
        List<Callable<VideoQuality>> work = new ArrayList<>();
        for (List<String> mirrors : groups.values()) work.add(() -> {
            for (String url : mirrors) {
                try {
                    VideoQuality meta = probe(url, post, line);
                    if (meta != null) return meta;
                } catch (Stop stop) {
                    throw stop;
                } catch (IOException next) {
                    // The declared order is kept for a version that cannot be measured.
                }
            }
            return null;
        });
        List<VideoQuality> found = sample(work, line);
        int n = 0;
        for (List<String> mirrors : groups.values()) {
            VideoQuality meta = found.get(n++);
            if (meta != null) for (String url : mirrors) measured.put(url, meta);
        }
        List<String> ranked = new ArrayList<>(urls);
        if (original != null) {
            report(line, 0, RANKING);
            original.order(ranked, measured, engine);
            report(line, 0, COMPARING);
            // Do not accept a video-only fallback when the post promises original audio.
            ranked.removeIf(url -> measured.containsKey(url) && !measured.get(url).audio);
            if (ranked.isEmpty()) throw new Problem(Download.Problem.SITE, "no version with sound", false);
        }
        return rank(ranked, measured, (a, b) -> a.audio != b.audio ? (a.audio ? -1 : 1) : b.compareTo(a));
    }

    interface Attempt<T> { T run(String url) throws IOException; }

    static <T> T firstAvailable(List<String> urls, String kind, String origin, Progress progress,
                                Attempt<T> attempt) throws IOException {
        if (urls == null || !("video".equals(kind) || "image".equals(kind))) throw unavailable();
        Set<String> seen = new HashSet<>();
        Problem last = null;
        for (String url : urls) {
            if (seen.size() >= variantLimit(kind, origin)) break;
            if (!allowed(url, origin)) continue;
            int fragment = url.indexOf('#');
            if (!seen.add(fragment < 0 ? url : url.substring(0, fragment))) continue;
            report(progress, 0, -1);
            try {
                return attempt.run(url);
            } catch (Problem e) {
                if (Thread.currentThread().isInterrupted()) throw new Stop();
                if (!e.tryNext) throw e;
                // An expired address asks for a new reading, whatever the other mirrors say.
                if (last == null || !last.expired) last = e;
            }
        }
        throw last == null ? unavailable() : last;
    }

    /** What the source knows about a file picked on the phone. */
    static final class Source {
        String name;
        long taken;
        /** What the other app declares, 0 when it does not. Good for the progress, never as a proof. */
        long size;
    }

    static Source describe(ContentResolver resolver, Uri uri) {
        Source source = new Source();
        try (Cursor c = resolver.query(uri, null, null, null, null)) {
            if (c == null || !c.moveToFirst()) return source;
            int name = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
            if (name >= 0) source.name = c.getString(name);
            int size = c.getColumnIndex(MediaStore.MediaColumns.SIZE);
            if (size >= 0) source.size = Math.max(0, c.getLong(size));
            for (String column : new String[]{"datetaken", "last_modified"}) {
                int n = c.getColumnIndex(column);
                if (n >= 0 && source.taken <= 0) source.taken = Math.max(0, c.getLong(n));
            }
        } catch (RuntimeException ignored) {}
        return source;
    }

    static Uri bringIn(Context context, String address, Source source, Line line) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        report(line, 0, -1);
        Uri uri = address == null ? Uri.EMPTY : Uri.parse(address);
        if (!"content".equals(uri.getScheme()) || uri.getAuthority() == null || uri.getAuthority().isEmpty())
            throw new Problem(Download.Problem.FILE, "not a file of this phone", false);
        try (AssetFileDescriptor file = resolver.openAssetFileDescriptor(uri, "r")) {
            if (file == null) throw new Problem(Download.Problem.FILE, "cannot open", false);
            long length = file.getLength();
            if (length > 0 && free(context) < length + MARGIN) throw storage();
            // Some apps send the file through a pipe, which has no length of its own.
            Progress show = length > 0 || source.size <= 0 ? line :
                    (done, total) -> line.update(done, total == -1 && done <= source.size ? source.size : total);
            try (InputStream in = file.createInputStream()) {
                return write(resolver, in, length > 0 ? length : -1, source.name, "Import_" + Sequence.stamp(),
                        source.taken, null, false, false, show, line);
            }
        } catch (Problem e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // The permission is gone, or the app that owns the file no longer has it.
            throw new Problem(Download.Problem.FILE, "cannot read", false);
        }
    }

    private static Album album(String origin, String page, String agent) {
        Album post = new Album();
        post.origin = origin;
        post.page = page;
        post.agent = agent;
        return post;
    }

    /** Display-only, bounded bitmap for the manual picker. Never used as the saved media. */
    public static Bitmap preview(String source, String origin, String referrer, String userAgent,
                                 int maxPx) throws IOException {
        return fetch(source, album(origin, referrer, userAgent), PREVIEW_LIMIT, null, new Line(), -1, 0, null,
                (in, size, from) -> {
            ByteArrayOutputStream out = new ByteArrayOutputStream(size > 0 ? (int) size : 32768);
            copy(in, out, 0, size, PREVIEW_LIMIT, null);
            return decode(ImageDecoder.createSource(ByteBuffer.wrap(out.toByteArray())),
                    Math.max(64, Math.min(1024, maxPx)));
        });
    }

    private interface Reader<T> {
        /** length is the size of the whole file, or -1. from is where this body begins. */
        T read(InputStream stream, long length, long from) throws IOException;
    }

    /** The home of the site the person shared from. Never the post, never its query. */
    private static String referer(Album post) {
        URI page = address(post.page);
        if (page == null) return null;
        String host = page.getHost().toLowerCase(Locale.ROOT);
        for (String domain : new String[]{"instagram.com", "tiktok.com"})
            if (belongs(host, domain))
                return post.origin.equals(domain.startsWith("i") ? "Instagram" : "TikTok") ? "https://www." + domain + "/" : null;
        return post.origin.equals(Sites.origin(host)) ? "https://" + host + "/" : null;
    }

    /**
     * No WebView cookies or page path/query are transferred to file servers.
     * With offset and block it reads one bounded piece. With a part it goes on from what is already there.
     */
    private static <T> T fetch(String source, Album post, long limit, Progress show, Line line,
                               long offset, int block, Part part, Reader<T> reader) throws IOException {
        boolean probe = offset >= 0;
        long end = offset + block - 1;
        long have = part == null ? 0 : part.file.length();
        String origin = post.origin, referer = referer(post), url = source;
        try {
            for (int hop = 0; hop <= 5; hop++) {
                report(show, have, part == null ? -1 : part.total);
                URI current = checked(url, origin);
                if (current == null) throw new Problem(Download.Problem.SITE, "unsupported host", true);
                HttpsURLConnection http = (HttpsURLConnection) current.toURL().openConnection();
                try {
                    line.begin(http);
                    http.setInstanceFollowRedirects(false);
                    http.setUseCaches(false);
                    http.setConnectTimeout(probe ? 3500 : 12000);
                    http.setReadTimeout(probe ? 4000 : 15000);
                    if (probe) http.setRequestProperty("Range", "bytes=" + offset + "-" + end);
                    else if (have > 0) {
                        http.setRequestProperty("Range", "bytes=" + have + "-");
                        if (part.tag != null) http.setRequestProperty("If-Range", part.tag);
                    }
                    http.setRequestProperty("Accept-Encoding", "identity");
                    if (referer != null) http.setRequestProperty("Referer", referer);
                    if (post.agent != null && post.agent.matches("[ -~]{1,1024}"))
                        http.setRequestProperty("User-Agent", post.agent);
                    if (post.visit != null) post.visit.apply(current, http);
                    int status = http.getResponseCode();
                    if (post.visit != null) post.visit.accept(current, http.getHeaderFields());
                    if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                        if (http.getHeaderField("Retry-After") != null)
                            throw new Stop(Download.Problem.WAIT, "asked to wait", http.getHeaderField("Retry-After"));
                        String location = http.getHeaderField("Location");
                        if (location == null || location.length() > 32768) throw broken();
                        url = current.resolve(location).toString();
                        continue;
                    }
                    String range = http.getHeaderField("Content-Range");
                    long length, from = 0;
                    if (have > 0 && (status == 200 || status == 206 || status == 416)) {
                        from = resume(status, range, have, part.total);
                        if (from < 0) {
                            part.restart();
                            throw partial();
                        }
                    }
                    checkStatus(status, http.getHeaderField("Retry-After"));
                    if (from > 0) {
                        length = Long.parseLong(range.trim().substring(range.trim().indexOf('/') + 1));
                    } else if (probe && status == 206) {
                        length = probeSize(range, offset, end, http.getContentLengthLong());
                    } else if (offset > 0) {
                        throw broken();
                    } else {
                        length = responseSize(status, http.getContentLengthLong(), range);
                    }
                    checkSize(length, limit);
                    if (part != null) {
                        part.total = length;
                        part.tag = validator(http.getHeaderField("ETag"), http.getHeaderField("Last-Modified"));
                    }
                    report(show, from, length);
                    InputStream in = http.getInputStream();
                    try {
                        return reader.read(in, length, from);
                    } finally {
                        // The reader has done its work already. A socket teardown error
                        // must never turn a complete file into a failure.
                        try { in.close(); } catch (IOException | RuntimeException ignored) {}
                    }
                } finally {
                    line.end(http);
                    try { http.disconnect(); } catch (RuntimeException ignored) {}
                }
            }
            throw new Problem(Download.Problem.SITE, "too many redirects", true);
        } catch (IOException e) {
            if (!(e instanceof Problem) && (Thread.currentThread().isInterrupted() || line.canceled)) throw new Stop();
            throw classify(e);
        } catch (RuntimeException e) {
            // HttpsURLConnection reports some broken answers this way.
            if (line.canceled) throw new Stop();
            throw new Problem(Download.Problem.SITE, "unreadable answer", true);
        }
    }

    private static void checkStatus(int status, String retryAfter) throws Problem {
        if (status == 200 || status == 206) return;
        if (status == 429 || retryAfter != null) throw new Stop(Download.Problem.WAIT, "asked to wait", retryAfter);
        if (status == 401 || status == 407) throw new Stop(Download.Problem.LOGIN, "sign-in required");
        if (status == 451) throw new Problem(Download.Problem.RIGHTS, "not allowed here", false);
        if (status == 403 || status == 404 || status == 410)
            throw new Problem(Download.Problem.SITE, "expired or refused", true, false, true);
        boolean passing = status == 408 || status == 500 || status == 502 || status == 503 || status == 504;
        boolean another = passing || status == 400 || status == 415 || status == 416;
        throw new Problem(Download.Problem.SITE, "HTTP " + status, another, passing, false);
    }

    private static long responseSize(int status, long length, String range) throws Problem {
        if (status == 200 && range == null) return length;
        Matcher m = FULL_RANGE.matcher(range == null ? "" : range.trim());
        if (m.matches()) {
            long total = Long.parseLong(m.group(2));
            if (Long.parseLong(m.group(1)) + 1 == total && (length < 0 || total == length))
                return total;
        }
        throw new Problem(Download.Problem.SITE, "only a fragment", true);
    }

    private static void checkSize(long size, long limit) throws Problem {
        if (size > limit) throw new Problem(limit == FILE_LIMIT ? Download.Problem.UNSUPPORTED : Download.Problem.SITE,
                "too large", true);
    }

    /** Distinguish an interrupted source from a failed destination write. */
    private static int read(InputStream in, byte[] buffer, int start, int count) throws Problem {
        if (Thread.currentThread().isInterrupted()) throw new Stop();
        try {
            return in.read(buffer, start, count);
        } catch (IOException e) {
            if (Thread.currentThread().isInterrupted()) throw new Stop();
            if (e instanceof SSLException || e instanceof SocketTimeoutException) throw classify(e);
            throw partial();
        }
    }

    private static long copy(InputStream in, OutputStream out, long done, long total,
                             long limit, Progress progress) throws IOException {
        byte[] buffer = new byte[65536];
        long start = System.nanoTime();
        for (int n; (n = read(in, buffer, 0, buffer.length)) != -1; ) {
            if (n == 0) throw partial();
            done += n;
            checkSize(done, limit);
            if (total >= 0 && done > total) throw broken();
            if (Thread.currentThread().isInterrupted()) throw new Stop();
            out.write(buffer, 0, n);
            long now = System.nanoTime();
            if (now - start >= 50_000_000L) {
                report(progress, done, total);
                start = now;
            }
        }
        if (total >= 0 && done != total) throw partial();
        report(progress, done, total);
        return done;
    }

    private static Format readFormat(InputStream in, byte[] header, String kind) throws Problem {
        int used = 0;
        while (used < header.length) {
            int n = read(in, header, used, header.length - used);
            if (n <= 0) throw invalid();
            used += n;
        }
        Format format = detect(header);
        if (kind != null && !format.mime.startsWith(kind + "/"))
            throw new Problem(Download.Problem.FILE, "video".equals(kind) ? "a cover instead of the video" : "not a photo", true);
        return format;
    }

    /** The name the file had, without anything a file system or another app could misread. */
    static String fileName(String display, String fallback, String extension) {
        String name = display == null ? "" : display.replaceAll("[\\p{Cntrl}\\\\/:*?\"<>|]", " ").trim();
        while (name.startsWith(".")) name = name.substring(1).trim();
        int dot = name.lastIndexOf('.');
        String end = dot < 0 ? "" : name.substring(dot + 1);
        boolean tail = end.matches("[A-Za-z0-9]{1,5}");
        String base = tail ? name.substring(0, dot).trim() : name;
        if (base.isEmpty()) return fallback + "." + extension;
        if (base.length() > 100) base = base.substring(0, Character.isHighSurrogate(base.charAt(99)) ? 99 : 100).trim();
        String pair = extension + "=" + end.toLowerCase(Locale.ROOT);
        boolean right = tail && (end.equalsIgnoreCase(extension) || pair.equals("jpg=jpeg") || pair.equals("heic=heif") ||
                pair.equals("mp4=m4v") || pair.equals("3gp=3gpp"));
        return base + "." + (right ? end : extension);
    }

    private static Uri publish(Context context, File file, String kind, String name, boolean silent,
                               boolean sound, Line line) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            return write(context.getContentResolver(), in, file.length(), null, name, 0, kind, silent, sound,
                    (n, total) -> line.update(0, CHECKING), line);
        } catch (java.io.FileNotFoundException e) {
            // Android emptied the cache to make room.
            throw storage();
        }
    }

    private static Uri write(ContentResolver resolver, InputStream in, long size, String display, String name,
                             long taken, String kind, boolean silent, boolean sound, Progress show, Line line)
            throws IOException {
        // An import comes from this phone, and its room has already been checked.
        long limit = kind == null ? Long.MAX_VALUE : FILE_LIMIT;
        checkSize(size, limit);
        report(show, 0, size);
        byte[] header = new byte[32];
        Format format = readFormat(in, header, kind);
        if (silent && format != Format.MP4) throw invalid();
        if (size >= 0 && size < header.length) throw broken();
        report(show, header.length, size);
        ContentValues fields = new ContentValues();
        fields.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName(display, name, format.extension));
        fields.put(MediaStore.MediaColumns.MIME_TYPE, format.mime);
        fields.put(MediaStore.MediaColumns.RELATIVE_PATH, line.folder);
        fields.put(MediaStore.MediaColumns.IS_PENDING, 1);
        if (taken > 0) fields.put(MediaStore.MediaColumns.DATE_TAKEN, taken);
        Uri downloads = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri item;
        try { item = resolver.insert(downloads, fields); }
        catch (RuntimeException e) { throw storage(); }
        if (item == null) throw storage();
        ROWS.add(item);
        boolean published = false;
        try {
            line.created(item);
            long bytes;
            try (OutputStream out = resolver.openOutputStream(item, "w")) {
                if (out == null) throw storage();
                out.write(header);
                bytes = copy(in, out, header.length, size, limit, show);
                if (out instanceof FileOutputStream) settle(((FileOutputStream) out).getFD());
            }
            verify(resolver, item, format, bytes, silent, sound);
            report(show, bytes, bytes);
            fields.clear();
            fields.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (resolver.update(item, fields, null, null) != 1) throw storage();
            published = true;
            return item;
        } catch (Problem e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // Source reads have already been classified. Retrying another CDN here
            // would waste data and cannot repair a missing permission or a full disk.
            throw storage();
        } finally {
            if (!published) {
                try { resolver.delete(item, null, null); } catch (RuntimeException ignored) {}
            }
            ROWS.remove(item);
        }
    }

    /** Out of the memory of the system and onto the storage: a phone that goes off a moment later must not keep an empty file. */
    static void settle(FileDescriptor file) {
        try { file.sync(); } catch (SyncFailedException unsupported) { /* What was written is read back anyway. */ }
    }

    /** A name without its file, left by a phone that went off right after a download. */
    private static boolean hollow(ContentResolver resolver, Uri uri) {
        try (ParcelFileDescriptor file = resolver.openFileDescriptor(uri, "r")) {
            return file != null && file.getStatSize() == 0;
        } catch (IOException | RuntimeException unreadable) { return false; }
    }

    private static final String[] BASIC = {"_display_name", "mime_type", "_size", "is_pending"};
    private static final String[] FULL = {"_display_name", "mime_type", "_size", "is_pending", "width", "height", "duration"};

    /**
     * A published file of this app, or null when it is gone or empty. With measure, dimensions the
     * provider does not know are read from the file. They never decide whether it was saved.
     */
    static Request.Piece piece(Context context, Uri uri, boolean measure) {
        ContentResolver resolver = context.getContentResolver();
        Request.Piece p = new Request.Piece();
        p.uri = uri.toString();
        boolean found = false;
        for (String[] columns : new String[][]{FULL, BASIC}) {
            try (Cursor c = resolver.query(uri, columns, null, null, null)) {
                if (c == null || !c.moveToFirst() || c.getInt(3) != 0) return null;
                if (c.getString(0) != null) p.name = c.getString(0);
                if (c.getString(1) != null) p.mime = c.getString(1);
                p.bytes = Math.max(0, c.getLong(2));
                if (columns == FULL) {
                    p.width = c.getInt(4);
                    p.height = c.getInt(5);
                    p.duration = Math.max(0, c.getLong(6));
                }
                found = true;
                break;
            } catch (RuntimeException unsupported) {
                // Some Android 10 providers only expose a subset of MediaColumns for Downloads.
            }
        }
        if (!found || p.bytes == 0 && hollow(resolver, uri)) return null;
        boolean video = p.mime.startsWith("video/");
        if (!measure || p.width > 0 && p.height > 0 && (!video || p.duration > 0)) return p;
        try {
            if (!video) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri), (decoder, info, source) -> {
                    p.width = info.getSize().getWidth();
                    p.height = info.getSize().getHeight();
                    decoder.setTargetSize(8, 8);
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                }).recycle();
                return p;
            }
            MediaMetadataRetriever file = new MediaMetadataRetriever();
            try {
                file.setDataSource(context, uri);
                int w = number(file, MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
                int h = number(file, MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
                boolean turned = number(file, MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0;
                p.width = turned ? h : w;
                p.height = turned ? w : h;
                p.duration = number(file, MediaMetadataRetriever.METADATA_KEY_DURATION);
            } finally { file.release(); }
        } catch (IOException | RuntimeException ignored) {}
        return p;
    }

    private static int number(MediaMetadataRetriever file, int key) {
        String value = file.extractMetadata(key);
        return value == null ? 0 : Integer.parseInt(value);
    }

    /** Removes what a killed process left behind. before is the start of this one. */
    static void sweep(Context context, long before) {
        File[] files = context.getCacheDir().listFiles((dir, name) -> name.startsWith(TEMP));
        if (files != null) for (File file : files)
            if (file.isFile() && !FILES.contains(file.getName()) && file.lastModified() < before && !file.delete())
                file.deleteOnExit();
        ContentResolver resolver = context.getContentResolver();
        Uri downloads = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        String[] columns = {"_id", "date_added"};
        String own = Folders.INSIDE + " AND is_pending = 1 AND owner_package_name = ?";
        String[] values = {context.getPackageName()};
        List<Uri> orphans = new ArrayList<>();
        try (Cursor c = Build.VERSION.SDK_INT >= 30 ? pending(resolver, downloads, columns, own, values)
                : resolver.query(MediaStore.setIncludePending(downloads), columns, own, values, null)) {
            while (c != null && c.moveToNext()) {
                Uri row = ContentUris.withAppendedId(downloads, c.getLong(0));
                if (c.getLong(1) * 1000 < before - 1000 && !ROWS.contains(row)) orphans.add(row);
            }
        } catch (RuntimeException ignored) {}
        for (Uri row : orphans) try { resolver.delete(row, null, null); } catch (RuntimeException ignored) {}
    }

    @android.annotation.TargetApi(30)
    private static Cursor pending(ContentResolver resolver, Uri from, String[] columns, String where, String[] values) {
        Bundle query = new Bundle();
        query.putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY);
        query.putString(ContentResolver.QUERY_ARG_SQL_SELECTION, where);
        query.putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, values);
        return resolver.query(from, columns, query, null);
    }

    private enum Format {
        JPEG("image/jpeg", "jpg"), PNG("image/png", "png"), GIF("image/gif", "gif"),
        WEBP("image/webp", "webp"), HEIC("image/heic", "heic"), AVIF("image/avif", "avif"),
        WEBM("video/webm", "webm"), MOV("video/quicktime", "mov"), GPP("video/3gpp", "3gp"),
        MP4("video/mp4", "mp4");
        final String mime, extension;
        Format(String mime, String extension) { this.mime = mime; this.extension = extension; }
    }

    /** Headers supplied by apps and websites are hints, never trusted file types or names. */
    private static Format detect(byte[] data) throws Problem {
        String s = new String(data, StandardCharsets.ISO_8859_1);
        if (s.startsWith("\u00ff\u00d8\u00ff")) return Format.JPEG;
        if (s.startsWith("\u0089PNG\r\n\032\n")) return Format.PNG;
        if (s.startsWith("GIF89a") || s.startsWith("GIF87a")) return Format.GIF;
        if (s.startsWith("RIFF") && s.startsWith("WEBP", 8)) return Format.WEBP;
        if (s.startsWith("\032E\u00df\u00a3")) return Format.WEBM;
        if (s.startsWith("ftyp", 4)) {
            String brand = s.substring(8, 12);
            if (brand.equals("avif") || brand.equals("avis") ||
                    (brand.equals("mif1") && s.substring(16).contains("avif"))) return Format.AVIF;
            if (brand.equals("mif1") || brand.equals("msf1") || brand.startsWith("hei") ||
                    brand.startsWith("hev")) return Format.HEIC;
            if (brand.equals("qt  ")) return Format.MOV;
            if (brand.startsWith("3gp")) return Format.GPP;
            return Format.MP4;
        }
        throw invalid();
    }

    private static Bitmap decode(ImageDecoder.Source input, int maxPx) throws IOException {
        return ImageDecoder.decodeBitmap(input, (decoder, info, source) -> {
            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
            double scale = Math.min(1.0, (double) maxPx / Math.max(w, h));
            decoder.setTargetSize(Math.max(1, (int) (w * scale)), Math.max(1, (int) (h * scale)));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setOnPartialImageListener(error -> false);
        });
    }

    private static void verify(ContentResolver resolver, Uri item, Format format, long size, boolean silent, boolean sound) throws IOException {
        boolean image = format.mime.startsWith("image/");
        try (ParcelFileDescriptor file = resolver.openFileDescriptor(item, "r")) {
            if (file == null || (file.getStatSize() >= 0 && file.getStatSize() != size)) throw storage();
            if (image) {
                Bitmap test = decode(ImageDecoder.createSource(resolver, item), 96);
                test.recycle();
                return;
            }
            if (format != Format.WEBM) {
                try (ParcelFileDescriptor.AutoCloseInputStream input =
                             new ParcelFileDescriptor.AutoCloseInputStream(file.dup())) {
                    checkBoxes(input.getChannel(), size);
                }
            }
            MediaExtractor extractor = new MediaExtractor();
            try {
                extractor.setDataSource(file.getFileDescriptor(), 0, size);
                // For the picture-only path, require exactly one readable video track.
                if (silent && extractor.getTrackCount() != 1) throw invalid();
                boolean video = false, audio = false;
                for (int i = 0; i < extractor.getTrackCount(); i++) {
                    String mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
                    if (mime == null || !(mime.startsWith("video/") || (sound && mime.startsWith("audio/"))))
                        continue;
                    extractor.selectTrack(i);
                    long sample = extractor.getSampleSize();
                    if (sample > 0 && sample <= size) {
                        if (mime.startsWith("video/")) video = true;
                        else audio = true;
                    }
                    extractor.unselectTrack(i);
                    if (video && (!sound || audio)) return;
                }
                throw invalid();
            } finally {
                extractor.release();
            }
        } catch (Problem e) {
            throw e;
        } catch (java.io.FileNotFoundException | SecurityException e) {
            throw storage();
        } catch (IOException | RuntimeException e) {
            throw broken();
        }
    }

    /** A playable first frame alone does not establish that the last MP4 box was received. */
    private static void checkBoxes(FileChannel channel, long size) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(16);
        boolean movie = false, media = false;
        int count = 0;
        for (long offset = 0; offset < size; ) {
            long remaining = size - offset;
            if (remaining < 8 || ++count > 65536) throw broken();
            b.clear();
            b.limit((int) Math.min(remaining, 16));
            while (b.hasRemaining())
                if (channel.read(b, offset + b.position()) <= 0) throw broken();
            b.flip();
            long length = b.getInt() & 0xFFFFFFFFL;
            int type = b.getInt();
            int header = length == 1 ? 16 : 8;
            if (length == 1) {
                if (remaining < 16) throw broken();
                length = b.getLong();
            } else if (length == 0) length = remaining;
            if (length < header || length > remaining) throw broken();
            if (length > header && type == 0x6D6F6F76) movie = true; // moov
            if (length > header && type == 0x6D646174) media = true; // mdat
            offset += length;
        }
        if (!movie || !media) throw broken();
    }
}
