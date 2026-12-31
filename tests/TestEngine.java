package io.github.hoffo1987.riva;

import android.content.Context;
import android.content.ContextWrapper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.security.cert.Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLHandshakeException;

/** The decisions of the queue and the behavior of one transfer against a server that misbehaves. */
class TestEngine {
    static int n;
    static void expect(boolean b) { n++; if (!b) throw new AssertionError("case " + n); }

    static final String IG = "https://www.instagram.com/p/ABCDEF12345/";

    static JSONObject media(int i, boolean video) throws Exception {
        return new JSONObject().put("url", "https://scontent.cdninstagram.com/v/" + i + (video ? ".mp4" : ".jpg") + "?oe=1")
                .put("kind", video ? "video" : "image").put("visible", i == 1);
    }
    static JSONArray post(String kinds) throws Exception {
        JSONArray all = new JSONArray();
        for (int i = 0; i < kinds.length(); i++)
            all.put(kinds.charAt(i) == '-' ? new JSONObject().put("unavailable", true).put("kind", "image")
                    : media(i + 1, kinds.charAt(i) == 'v'));
        return all;
    }
    static Album album(String kinds) throws Exception {
        return Album.of(post(kinds), "Instagram", IG, PublicPost.AGENT, true, null);
    }

    static void albums() throws Exception {
        Album one = album("v"), three = album("pvp"), holed = album("p-v");
        expect(one.safe && one.usable() == 1 && one.kinds().equals("v") && one.slides.get(0).selected);
        expect(Request.next(one, true) == Download.State.SAVING);
        expect(Request.next(three, true) == Download.State.CHOOSE);
        expect(Request.next(three, false) == Download.State.SAVING);
        // A hole in the post is always shown, and never moves the numbers of the others.
        expect(holed.kinds().equals("p-v") && holed.usable() == 2 && holed.slide(3).video && holed.slide(2).unavailable);
        expect(Request.next(holed, false) == Download.State.CHOOSE);
        Request all = new Request();
        all.pickAll(holed);
        expect(all.missing().equals(Arrays.asList(1, 3)));

        // Without a sound track the person decides, even for a single file.
        JSONArray silent = post("v");
        silent.getJSONObject(0).put("silent", true);
        Album quiet = Album.of(silent, "Instagram", IG, PublicPost.AGENT, true, null);
        expect(quiet.silent() && Request.next(quiet, false) == Download.State.CHOOSE);
        // The browser cannot claim that a video has no sound.
        expect(!Album.of(silent, "Instagram", IG, "Mozilla/5.0", true, null).silent());

        // A list from the browser that nobody confirmed never starts by itself.
        expect(Request.next(Album.of(post("v"), "Instagram", IG, "Mozilla/5.0", false, null), false) == Download.State.CHOOSE);
        JSONArray unsure = post("pp");
        unsure.getJSONObject(1).put("visible", true);
        expect(!Album.of(unsure, "Instagram", IG, PublicPost.AGENT, true, null).safe);

        // One bad address refuses the whole list, so positions never shift.
        for (String bad : new String[]{"https://example.com/a.jpg", "http://cdninstagram.com/a.jpg", "content://media/1"}) {
            JSONArray wrong = post("ppp");
            wrong.getJSONObject(1).put("url", bad);
            expect(Album.of(wrong, "Instagram", IG, PublicPost.AGENT, true, null) == null);
        }
        JSONArray twice = post("pp");
        twice.getJSONObject(1).put("url", twice.getJSONObject(0).getString("url"));
        expect(Album.of(twice, "Instagram", IG, PublicPost.AGENT, true, null) == null);
        expect(Album.of(post("---"), "Instagram", IG, PublicPost.AGENT, true, null) == null);
        expect(Album.of(new JSONArray(), "Instagram", IG, PublicPost.AGENT, true, null) == null);
        expect(Album.of(post("p"), "TikTok", IG, PublicPost.AGENT, true, null) == null);
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 36; i++) many.append('p');
        expect(album(many.toString()) == null && album(many.substring(1)) != null);

        // Copies with a watermark stay apart from the clean ones.
        JSONArray copies = post("v");
        copies.getJSONObject(0).put("urls", new JSONArray(Arrays.asList("https://cdninstagram.com/b.mp4", "https://evil.example/c.mp4")))
                .put("fallback", new JSONArray(Arrays.asList("https://cdninstagram.com/b.mp4", "https://cdninstagram.com/mark.mp4")));
        Album.Slide s = Album.of(copies, "Instagram", IG, PublicPost.AGENT, true, null).slides.get(0);
        expect(s.urls.size() == 2 && s.fallback.equals(Collections.singletonList("https://cdninstagram.com/mark.mp4")));

        // A post that only offers the marked copy is still a whole post. TikTokPost gives it without a url.
        Album.Slide only = tiktok(null, "https://v16.tiktokcdn.com/marked.mp4").slides.get(0);
        expect(only.urls.isEmpty() && only.fallback.size() == 1 && only.selected && !only.unavailable);
        expect(tiktok(null, "https://evil.example/marked.mp4") == null && tiktok(null, null) == null);
    }

    static Album tiktok(String clean, String marked) throws Exception {
        JSONObject clip = new JSONObject().put("url", clean).put("urls", new JSONArray(clean == null ? List.of() : List.of(clean)))
                .put("kind", "video").put("visible", true);
        if (marked != null) clip.put("fallback", new JSONArray(List.of(marked)));
        return Album.of(new JSONArray().put(clip), "TikTok", "https://www.tiktok.com/@a/video/7466527368044088619",
                PublicPost.AGENT, true, null);
    }

    static Request.Piece piece(String uri) {
        Request.Piece p = new Request.Piece();
        p.uri = uri;
        p.mime = "image/jpeg";
        p.bytes = 10;
        return p;
    }

    static void requests() throws Exception {
        Request r = new Request();
        r.link = IG + "?igsh=abc";
        r.d.origin = "Instagram";
        r.d.key = "post:ABCDEF12345";
        r.kinds = "ppvp";
        r.picks = new TreeSet<>(Arrays.asList(4, 1, 3));
        expect(r.ending() == Download.State.FAILED && r.missing().equals(Arrays.asList(1, 3, 4)));
        r.saved.put(3, piece("content://media/3"));
        expect(r.missing().equals(Arrays.asList(1, 4)) && r.ending() == Download.State.PARTIAL);

        // A retry keeps the numbers only while it is still the same post.
        expect(r.same("post:ABCDEF12345", "ppvp") && r.same("post:ABCDEF12345", "p-vp"));
        expect(!r.same("post:OTHER123456", "ppvp") && !r.same("post:ABCDEF12345", "ppv") && !r.same("post:ABCDEF12345", "pppp"));
        expect(!r.same(null, "ppvp"));

        // Files brought to complete an album take the stamp of those that are already here, and only when they agree on one.
        Request.Piece one = piece("content://media/1"), two = piece("content://media/2");
        one.name = "Instagram_20260101_101112_123_001of003.jpg";
        two.name = "Instagram_20260101_101112_123_003of003.mp4";
        expect("20260101_101112_123".equals(Request.stamp(Arrays.asList(one, two))) && Request.stamp(new ArrayList<>()) == null);
        for (String odd : new String[]{"Instagram_20260101_101112_124_003of003.jpg", "Instagram_20260101_101112_123_003of004.jpg", "mare.jpg", "", null}) {
            two.name = odd;
            expect(Request.stamp(Arrays.asList(one, two)) == null && Request.stamp(Arrays.asList(two, one)) == null);
        }

        // Everything needed to go on survives the process.
        r.d.state = Download.State.SAVING;
        r.d.author = "à \"b\"";
        r.openIndex = 4;
        r.openUri = "content://media/9";
        r.d.fit = -720;
        r.uris.add("content://x/1");
        Request back = Request.unpack(7, r.pack());
        expect(back.d.id == 7 && back.d.state == Download.State.SAVING && back.stamp.equals(r.stamp) && back.kinds.equals("ppvp"));
        expect(back.missing().equals(r.missing()) && back.saved.get(3).uri.equals("content://media/3") && back.link.equals(r.link));
        expect(back.d.author.equals(r.d.author) && back.openIndex == 4 && back.openUri.equals(r.openUri) && back.uris.equals(r.uris));
        expect(back.d.fit == -720 && back.d.copy().fit == -720);
        expect(back.d.page == null && back.d.problem == Download.Problem.NONE);
        for (String bad : new String[]{"", "{}", "[]", "{\"state\":\"DONE\"}", r.pack().replace("SAVING", "FLYING"),
                r.pack().replace("\"index\":3", "\"index\":\"x\""), r.pack().substring(0, 90)}) {
            try { Request.unpack(1, bad); throw new AssertionError("accepted"); }
            catch (org.json.JSONException expected) { n++; }
        }

        // Interrupted work goes back in line, but not forever.
        back.revive();
        expect(back.d.state == Download.State.QUEUED && back.falls == 1);
        for (int i = 0; i < 5; i++) back.revive();
        expect(back.falls == 1);
        back.d.state = Download.State.WAITING;
        back.revive();
        expect(back.falls == 1 && back.d.state == Download.State.QUEUED);
        for (int i = 0; i < 2; i++) {
            back.d.state = Download.State.SAVING;
            back.revive();
        }
        expect(back.d.state == Download.State.PARTIAL && back.d.problem == Download.Problem.INTERRUPTED && back.d.canRetry());
        for (Download.State rest : new Download.State[]{Download.State.CHOOSE, Download.State.KNOWN, Download.State.DONE, Download.State.CANCELED}) {
            Request quiet = new Request();
            quiet.d.state = rest;
            quiet.revive();
            expect(quiet.d.state == rest && quiet.falls == 0);
        }

        // A file deleted from the archive is neither saved nor missing.
        expect(r.drop(Collections.singleton("content://media/3")) && r.missing().equals(Arrays.asList(1, 4)) && r.saved.isEmpty());
        expect(!r.drop(Collections.singleton("content://media/3")));

        expect(Request.holds("pvp", new TreeSet<>(Arrays.asList(1, 2, 3))) && !Request.holds("pvp", new TreeSet<>(Arrays.asList(1, 3))));
        expect(Request.holds("p-p", new TreeSet<>(Arrays.asList(1, 3))) && !Request.holds("--", new TreeSet<>()) && !Request.holds("", new TreeSet<>()));
        expect(Request.holds(2, new TreeSet<>(Arrays.asList(1, 2))) && !Request.holds(3, new TreeSet<>(Arrays.asList(1, 2))) && !Request.holds(0, new TreeSet<>()));
        expect(Request.lasting("post:a") && Request.lasting("tt:1") && !Request.lasting(null));
        for (String moving : new String[]{"stories:a", "highlight:1", "story:a:1"}) expect(!Request.lasting(moving));

        expect(Request.clean(IG + "?igsh=x#y").equals(IG) && Request.clean("https://example.com/?a=1").equals("https://example.com/?a=1"));
        expect(Request.brief("  a  ", 5).equals("a") && Request.brief(null, 5).isEmpty() && Request.brief("abcd\uD83D\uDE00", 5).equals("abcd"));
    }

    static void figures() {
        expect(Request.speed(0, 1000, 500) == 2000 && Request.speed(700, 10, 0) == 700);
        long speed = 1_000_000;
        speed = Request.speed(speed, 0, 250);
        expect(speed > 800_000 && speed < 1_000_000);
        for (int i = 0; i < 80; i++) speed = Request.speed(speed, 500_000, 250);
        expect(Math.abs(speed - 2_000_000) < 1000);
        Download d = new Download();
        d.state = Download.State.SAVING;
        d.total = 4;
        d.position = 2;
        d.bytes = 50;
        d.size = 100;
        expect(d.progress() == .625f && d.copy().progress() == .625f);
        d.state = Download.State.FAILED;
        for (Download.Problem p : Download.Problem.values()) {
            d.problem = p;
            boolean final_ = p == Download.Problem.PRIVATE || p == Download.Problem.GONE || p == Download.Problem.RIGHTS ||
                    p == Download.Problem.UNSUPPORTED || p == Download.Problem.CHANGED;
            expect(d.canRetry() == !final_);
        }
        expect(MediaStoreIO.backoff(1) == 1000 && MediaStoreIO.backoff(3) == 4000 && MediaStoreIO.backoff(9) == 8000);
        expect(MediaStoreIO.needed(100, 40) > 160);
    }

    /** The limit on the size of a video, and what is said about it. */
    static void limits() throws Exception {
        Map<String,Integer> sides = Map.of("2160", 2160, "1080", 1088, "720", 720, "480", 480, "1440", 1440);
        List<String> best = Arrays.asList("2160", "?", "1440", "1080", "720", "480");
        expect(MediaStoreIO.within(best, sides, 1080).equals(Arrays.asList("1080", "720", "480", "1440", "2160", "?")));
        expect(MediaStoreIO.within(best, sides, 720).equals(Arrays.asList("720", "480", "1080", "1440", "2160", "?")));
        // Nothing is small enough: the nearest one, never the largest.
        expect(MediaStoreIO.within(Arrays.asList("2160", "1440"), sides, 720).equals(Arrays.asList("1440", "2160")));
        expect(MediaStoreIO.within(Arrays.asList("a", "b"), sides, 720).equals(Arrays.asList("a", "b")));
        expect(!MediaStoreIO.over(4000, 0) && !MediaStoreIO.over(1088, 1080) && MediaStoreIO.over(1090, 1080) && !MediaStoreIO.over(0, 720));
        expect(MediaStoreIO.fit(1080, 1920, 1080, true) == 1080 && MediaStoreIO.fit(1920, 1080, 1080, false) == 0);
        expect(MediaStoreIO.fit(1080, 1920, 720, true) == -720 && MediaStoreIO.fit(0, 0, 720, true) == 0 && MediaStoreIO.fit(1080, 1920, 0, true) == 0);
        // Giving up what the person did not want is not a loss. Falling below the chosen one is.
        List<String> urls = Arrays.asList("https://cdninstagram.com/720.mp4", "https://cdninstagram.com/480.mp4", "https://cdninstagram.com/1080.mp4");
        java.lang.reflect.Constructor<?> quality = VideoQuality.class.getDeclaredConstructors()[0];
        quality.setAccessible(true);
        Map<String,VideoQuality> measured = new HashMap<>();
        int[] side = {720, 480, 1080};
        for (int i = 0; i < 3; i++) measured.put(urls.get(i), (VideoQuality) quality.newInstance(side[i], side[i] * 2, 1000L, true, 30.0));
        expect(!MediaStoreIO.lower(urls.get(0), urls, measured) && MediaStoreIO.lower(urls.get(1), urls, measured) && !MediaStoreIO.lower(urls.get(2), urls, measured));
    }

    /** A site that asked to wait is left alone, longer each time, and then the person is told. */
    static void pauses() {
        long minute = 60_000;
        expect(Engine.pause(0, 0) == 2 * minute && Engine.pause(1, 0) == 5 * minute && Engine.pause(2, 0) == 15 * minute && Engine.pause(3, 0) == -1);
        expect(Engine.pause(0, 10 * minute) == 10 * minute && Engine.pause(1, 1000) == 5 * minute && Engine.pause(0, 61 * minute) == -1);
        Download d = new Download();
        for (Download.State s : Download.State.values()) for (Download.Problem p : Download.Problem.values()) {
            d.state = s;
            d.problem = p;
            expect(d.patient() == (s == Download.State.WAITING && (p == Download.Problem.METERED || p == Download.Problem.WAIT)));
        }
    }

    /** Only a sound that came with the post can be saved on its own. */
    static void sounds() throws Exception {
        Album post = album("v");
        expect(!Sound.own(post, post.slides.get(0)));
        post.slides.get(0).own = true;
        expect(Sound.own(post, post.slides.get(0)));
        post.slides.get(0).silent = true;
        expect(!Sound.own(post, post.slides.get(0)));
        for (String site : new String[]{"X", "Bluesky", "Twitch", "Imgur", "LinkedIn", "Tumblr", "Dailymotion", "Mastodon", "Import",
                "Facebook", "Threads", "Pinterest", "Snapchat", "Instagram", "TikTok"}) {
            Album other = album("vp");
            other.origin = site;
            boolean open = !Arrays.asList("Facebook", "Threads", "Pinterest", "Snapchat", "Instagram", "TikTok").contains(site);
            expect(Sound.own(other, other.slides.get(0)) == open && !Sound.own(other, other.slides.get(1)));
            Library.Item item = new Library.Item();
            item.origin = site;
            item.name = site + "_1.mp4";
            expect(!Sound.may(item));
            item.video = true;
            expect(Sound.may(item) == open);
            item.sound = true;
            expect(Sound.may(item));
            item.name = site + "_1_senza_audio.mp4";
            expect(!Sound.may(item));
        }
        expect(Sound.name("X_2026.mp4").equals("X_2026.m4a") && Sound.name("a.b.webm").equals("a.b.m4a") && Sound.name("a").equals("a.m4a"));
    }

    static void headers() {
        expect(MediaStoreIO.resume(206, "bytes 500-999/1000", 500, 1000) == 500);
        expect(MediaStoreIO.resume(206, "bytes 500-999/1000", 500, -1) == 500);
        // The file changed, so the server sent all of it.
        expect(MediaStoreIO.resume(200, null, 500, 1000) == 0);
        for (String bad : new String[]{"bytes 400-999/1000", "bytes 500-900/1000", "bytes 500-1999/2000", "bytes */1000", "", null})
            expect(MediaStoreIO.resume(206, bad, 500, 1000) == -1);
        expect(MediaStoreIO.resume(416, "bytes */1000", 1000, 1000) == -1);
        expect("\"a\"".equals(MediaStoreIO.validator("\"a\"", "Mon")) && "Mon".equals(MediaStoreIO.validator("W/\"a\"", "Mon")));
        expect(MediaStoreIO.validator(null, null) == null && MediaStoreIO.validator("", "") == null);

        expect(MediaStoreIO.classify(new UnknownHostException()).passing && MediaStoreIO.classify(new SocketTimeoutException()).passing);
        expect(MediaStoreIO.why(MediaStoreIO.classify(new UnknownHostException())) == Download.Problem.OFFLINE);
        expect(MediaStoreIO.why(MediaStoreIO.classify(new SocketTimeoutException("https://secret"))) == Download.Problem.TIMEOUT);
        expect(!MediaStoreIO.classify(new SocketException("https://secret")).getMessage().contains("secret"));
        MediaStoreIO.Problem tls = MediaStoreIO.classify(new SSLHandshakeException("x"));
        expect(!tls.passing && tls.tryNext && !MediaStoreIO.stopBatch(tls));
        MediaStoreIO.Problem gone = MediaStoreIO.refused(Download.Problem.GONE);
        expect(gone.expired && gone.tryNext && !gone.passing && !MediaStoreIO.stopBatch(gone));
        expect(MediaStoreIO.stopBatch(MediaStoreIO.refused(Download.Problem.WAIT)));
        MediaStoreIO.Problem locked = MediaStoreIO.refused(Download.Problem.RIGHTS);
        expect(locked.why == Download.Problem.RIGHTS && !locked.expired && !locked.passing);

        String a = "https://v16.tiktokcdn.com/abc/video/tos/useast/file1/?a=1", b = "https://v19.tiktokcdn-us.com/xyz/video/tos/useast/file1/?a=2";
        expect(MediaStoreIO.rendition(a).equals(MediaStoreIO.rendition(b)));
        expect(!MediaStoreIO.rendition(a).equals(MediaStoreIO.rendition(a.replace("file1", "file2"))));
        String play = "https://api.tiktokv.com/aweme/v1/play/?video_id=v1&ratio=1080p&x=";
        expect(MediaStoreIO.rendition(play + 1).equals(MediaStoreIO.rendition(play + 2)));
        expect(!MediaStoreIO.rendition(play + 1).equals(MediaStoreIO.rendition(play.replace("1080p", "540p") + 1)));
        // Another door to the same file is not a smaller file.
        expect(!MediaStoreIO.lower(b, Arrays.asList(a, b), new HashMap<>()) && !MediaStoreIO.lower(a, Arrays.asList(a, b), new HashMap<>()));
        expect(MediaStoreIO.lower(play, Arrays.asList(a, b, play), new HashMap<>()));

        expect(MediaStoreIO.rank(Arrays.asList("a", "b", "c", "d"), Map.of("b", 1, "d", 5), (x, y) -> y - x).equals(Arrays.asList("a", "d", "c", "b")));
        expect(MediaStoreIO.playlist("https://a.b/x/MASTER.M3U8?z=.mp4") && !MediaStoreIO.playlist("https://a.b/x.mp4?z=.m3u8"));

        expect(MediaStoreIO.fileName(null, "TikTok_1", "mp4").equals("TikTok_1.mp4"));
        expect(MediaStoreIO.fileName("IMG_1.JPG", "x", "jpg").equals("IMG_1.JPG") && MediaStoreIO.fileName("a.jpeg", "x", "jpg").equals("a.jpeg"));
        expect(MediaStoreIO.fileName("clip.mov", "x", "mp4").equals("clip.mp4") && MediaStoreIO.fileName("Mare 3.5 km", "x", "jpg").equals("Mare 3.5 km.jpg"));
        expect(MediaStoreIO.fileName("../../a/b.png", "x", "png").equals("a b.png") && MediaStoreIO.fileName(" .. ", "x", "png").equals("x.png"));
        expect(MediaStoreIO.fileName("foto" + "o".repeat(300) + ".png", "x", "png").length() == 104);

        expect(MediaStoreIO.host("https://A.example:443/x").equals("a.example") && MediaStoreIO.host("http://a.example") == null);
    }

    // ---- One transfer, from the socket to the private file ----

    interface Server { Answer to(FakeHttp request) throws IOException; }
    static final class Answer {
        int status = 200;
        final Map<String, String> headers = new HashMap<>();
        InputStream body = new ByteArrayInputStream(new byte[0]);
    }
    static Server server;
    static final List<FakeHttp> asked = Collections.synchronizedList(new ArrayList<>());

    static final class FakeHttp extends HttpsURLConnection {
        Answer answer;
        volatile boolean closed;
        FakeHttp(URL url) { super(url); }
        @Override public void connect() {}
        @Override public void disconnect() { closed = true; }
        @Override public boolean usingProxy() { return false; }
        @Override public String getCipherSuite() { return ""; }
        @Override public Certificate[] getLocalCertificates() { return null; }
        @Override public Certificate[] getServerCertificates() { return null; }
        @Override public int getResponseCode() throws IOException {
            if (answer == null) {
                asked.add(this);
                answer = server.to(this);
            }
            return answer.status;
        }
        @Override public String getHeaderField(String name) { return answer.headers.get(name); }
        @Override public long getContentLengthLong() { return Long.parseLong(answer.headers.getOrDefault("Content-Length", "-1")); }
        @Override public InputStream getInputStream() { return answer.body; }
        long from() {
            String range = getRequestProperty("Range");
            return range == null ? 0 : Long.parseLong(range.replaceAll("bytes=(\\d+)-.*", "$1"));
        }
    }

    /** The stubs of android.jar cannot be constructed, and only the cache folder is needed. */
    static class Phone extends ContextWrapper {
        static File cache;
        Phone() { super(null); }
        @Override public File getCacheDir() { return cache; }
    }

    static byte[] file;
    /** Sends the file from the requested byte, and drops the connection after limit bytes. */
    static Answer serve(FakeHttp request, String tag, int limit) {
        Answer a = new Answer();
        int from = (int) request.from();
        String known = request.getRequestProperty("If-Range");
        if (from > 0 && (known == null || known.equals(tag))) {
            a.status = 206;
            a.headers.put("Content-Range", "bytes " + from + "-" + (file.length - 1) + "/" + file.length);
        } else from = 0;
        a.headers.put("ETag", tag);
        a.headers.put("Content-Length", String.valueOf(file.length - from));
        int start = from;
        a.body = new InputStream() {
            int at = start;
            @Override public int read() { throw new AssertionError(); }
            @Override public int read(byte[] b, int off, int len) throws IOException {
                if (at == file.length) return -1;
                if (at - start >= limit) throw new SocketException("reset, https://secret");
                int count = Math.min(Math.min(len, 8192), Math.min(limit - (at - start), file.length - at));
                System.arraycopy(file, at, b, off, count);
                at += count;
                return count;
            }
        };
        return a;
    }

    static class Wire extends MediaStoreIO.Line {
        final AtomicInteger retries = new AtomicInteger(), waits = new AtomicInteger();
        volatile boolean up = true;
        volatile long last;
        @Override public boolean update(long bytes, long total) { last = bytes; return super.update(bytes, total); }
        @Override boolean online() { return up; }
        @Override void waitOnline() throws InterruptedException { waits.incrementAndGet(); up = true; }
        @Override void retrying() { retries.incrementAndGet(); }
    }

    static Method method(String name) {
        for (Method m : MediaStoreIO.class.getDeclaredMethods()) if (m.getName().equals(name)) {
            m.setAccessible(true);
            return m;
        }
        throw new AssertionError(name);
    }

    static void set(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    static File stage(Context phone, MediaStoreIO.Line line, int retries) throws Exception {
        Album post = album("v");
        try { return (File) method("stage").invoke(null, phone, "https://cdninstagram.com/clip.mp4?sig=secret", "video", post, line, retries, 0L); }
        catch (InvocationTargetException e) { throw (Exception) e.getCause(); }
    }

    static void transfers() throws Exception {
        URL.setURLStreamHandlerFactory(protocol -> !protocol.equals("https") ? null : new URLStreamHandler() {
            @Override protected URLConnection openConnection(URL url) { return new FakeHttp(url); }
        });
        Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        Context phone = (Context) unsafe.getType().getMethod("allocateInstance", Class.class).invoke(unsafe.get(null), Phone.class);
        Phone.cache = Files.createTempDirectory("riva-test").toFile();
        file = new byte[900_000];
        new Random(3).nextBytes(file);
        System.arraycopy("\0\0\0\30ftypisom".getBytes("ISO-8859-1"), 0, file, 0, 12);

        // The connection drops twice, and only the missing bytes are asked again.
        server = request -> serve(request, "\"v1\"", asked.size() < 3 ? 350_000 : file.length);
        Wire wire = new Wire();
        File done = stage(phone, wire, 4);
        expect(Arrays.equals(Files.readAllBytes(done.toPath()), file) && wire.retries.get() == 2 && asked.size() == 3);
        expect(asked.get(0).getRequestProperty("Range") == null && asked.get(1).from() == 350_000 && asked.get(2).from() == 700_000);
        expect(asked.get(1).getRequestProperty("If-Range").equals("\"v1\"") && wire.last == file.length);
        expect(asked.get(0).getRequestProperty("Referer").equals("https://www.instagram.com/"));
        expect(done.delete());

        // The file changed between two tries. The old half is thrown away.
        asked.clear();
        server = request -> serve(request, asked.size() == 1 ? "\"old\"" : "\"new\"", asked.size() == 1 ? 300_000 : file.length);
        done = stage(phone, new Wire(), 4);
        expect(Arrays.equals(Files.readAllBytes(done.toPath()), file) && asked.size() == 2 && done.delete());

        // Without a network it waits instead of using up its tries.
        asked.clear();
        Wire off = new Wire();
        server = request -> {
            if (asked.size() > 1) return serve(request, "\"v1\"", file.length);
            off.up = false;
            throw new UnknownHostException("secret");
        };
        done = stage(phone, off, 0);
        expect(off.waits.get() == 1 && off.retries.get() == 0 && done.delete());

        // The network left while no connection was open: the next one waits, instead of going out on mobile data.
        asked.clear();
        Wire left = new Wire();
        left.up = false;
        server = request -> {
            expect(left.up);
            return serve(request, "\"v1\"", file.length);
        };
        done = stage(phone, left, 0);
        expect(left.waits.get() == 1 && left.retries.get() == 0 && asked.size() == 1 && done.delete());
        // And a wait can be given up.
        asked.clear();
        Wire given = new Wire() {
            @Override void waitOnline() throws InterruptedException { throw new InterruptedException(); }
        };
        given.up = false;
        try { stage(phone, given, 4); throw new AssertionError(); }
        catch (IOException e) { expect(Thread.interrupted() && MediaStoreIO.stopBatch(e) && asked.isEmpty()); }
        expect(Phone.cache.list().length == 0);

        // A refused address is not worth a second try, and says that a new reading may help.
        asked.clear();
        server = request -> { Answer a = new Answer(); a.status = 403; return a; };
        try { stage(phone, new Wire(), 4); throw new AssertionError(); }
        catch (IOException e) { expect(MediaStoreIO.expired(e) && !MediaStoreIO.stopBatch(e) && asked.size() == 1); }
        // The marked copy comes after a new reading of the post, not instead of it.
        String clean = "https://v16.tiktokcdn.com/clean.mp4", marked = "https://v16.tiktokcdn.com/marked.mp4";
        for (String order : new String[]{"read again", "clean, marked", "marked"}) {
            asked.clear();
            Album post = tiktok(order.equals("marked") ? null : clean, marked);
            Wire line = new Wire() {
                @Override boolean renewable() { return order.equals("read again"); }
            };
            try { MediaStoreIO.save(phone, post, post.slides.get(0), "1", null, null, line); throw new AssertionError(); }
            catch (IOException e) { expect(MediaStoreIO.expired(e)); }
            List<String> paths = new ArrayList<>();
            for (FakeHttp http : asked) paths.add(http.getURL().toString());
            expect(paths.equals(order.equals("read again") ? List.of(clean) : order.equals("marked") ? List.of(marked) : List.of(clean, marked)));
        }
        // The site asked to slow down. Nobody insists.
        asked.clear();
        server = request -> { Answer a = new Answer(); a.status = 503; a.headers.put("Retry-After", "60"); return a; };
        try { stage(phone, new Wire(), 4); throw new AssertionError(); }
        catch (IOException e) { expect(MediaStoreIO.pause(e) == 60_000 && MediaStoreIO.stopBatch(e) && MediaStoreIO.why(e) == Download.Problem.WAIT && asked.size() == 1); }
        // Not even for a better picture of a video that is already here.
        asked.clear();
        InstagramLookup.Original original = (InstagramLookup.Original) unsafe.getType().getMethod("allocateInstance", Class.class)
                .invoke(unsafe.get(null), InstagramLookup.Original.class);
        String whole = "https://cdninstagram.com/whole.mp4";
        JSONArray pictures = new JSONArray();
        for (int i = 1; i < 4; i++)
            pictures.put(new JSONObject().put("url", "https://cdninstagram.com/p" + i + ".mp4").put("width", 2160).put("height", 3840)
                    .put("fps", 30).put("bandwidth", 20_000_000));
        set(original, "pictures", pictures);
        set(original, "versions", Map.of(whole, new JSONObject()));
        java.lang.reflect.Constructor<?> quality = VideoQuality.class.getDeclaredConstructors()[0];
        quality.setAccessible(true);
        File base = new File(Phone.cache, "base.mp4");
        Files.write(base.toPath(), ByteBuffer.allocate(24).putInt(12).putInt(0x6d6f6f76).putInt(88).putInt(12).putInt(0x6d646174).putInt(55).array());
        Wire picky = new Wire();
        expect(method("upgrade").invoke(null, phone, base, whole, album("v"), original,
                quality.newInstance(720, 1280, 1_000_000L, true, 30.0), null, picky) == null);
        expect(asked.size() == 1 && picky.reduced && !picky.larger);
        // Within a limit the larger pictures are not even asked for, and nothing was lost.
        asked.clear();
        Wire modest = new Wire();
        modest.limit = 1080;
        expect(method("upgrade").invoke(null, phone, base, whole, album("v"), original,
                quality.newInstance(720, 1280, 1_000_000L, true, 30.0), null, modest) == null);
        expect(asked.isEmpty() && modest.larger && !modest.reduced && base.delete());
        // A redirect outside the site ends there.
        asked.clear();
        server = request -> { Answer a = new Answer(); a.status = 302; a.headers.put("Location", "https://example.com/clip.mp4"); return a; };
        try { stage(phone, new Wire(), 4); throw new AssertionError(); }
        catch (IOException e) { expect(asked.size() == 1 && !e.getMessage().contains("example")); }

        // A cancel closes the live connection, and leaves nothing behind.
        asked.clear();
        Wire gone = new Wire();
        server = request -> {
            Answer a = serve(request, "\"v1\"", file.length);
            InputStream body = a.body;
            a.body = new InputStream() {
                int reads;
                @Override public int read() { throw new AssertionError(); }
                @Override public int read(byte[] b, int off, int len) throws IOException {
                    if (++reads == 20) gone.cancel();
                    if (reads < 20) return body.read(b, off, len);
                    while (!request.closed) Thread.onSpinWait();
                    throw new SocketException("closed");
                }
            };
            return a;
        };
        try { stage(phone, gone, 4); throw new AssertionError(); }
        catch (IOException e) { expect(MediaStoreIO.stopBatch(e) && asked.size() == 1 && asked.get(0).closed); }
        expect(Phone.cache.list().length == 0);

        playlists();

        // Versions are compared side by side, and a silent mirror costs at most the budget.
        asked.clear();
        List<String> urls = Arrays.asList("https://cdninstagram.com/1.png", "https://cdninstagram.com/2.png", "https://cdninstagram.com/3.png");
        server = request -> {
            String path = request.getURL().getPath();
            if (path.equals("/2.png")) try { Thread.sleep(20_000); } catch (InterruptedException e) { throw new SocketException(); }
            ByteBuffer png = ByteBuffer.allocate(64).put("\211PNG\r\n\032\n".getBytes("ISO-8859-1")).putInt(13).put("IHDR".getBytes("US-ASCII"))
                    .putInt(path.equals("/3.png") ? 2000 : 1000).putInt(1000);
            Answer a = new Answer();
            a.status = 206;
            a.headers.put("Content-Range", "bytes 0-63/64");
            a.body = new ByteArrayInputStream(png.array());
            return a;
        };
        long start = System.nanoTime();
        Object ranked = method("compare").invoke(null, urls, 3, album("p"), new Wire());
        long millis = (System.nanoTime() - start) / 1_000_000;
        expect(ranked.equals(Arrays.asList(urls.get(2), urls.get(1), urls.get(0))) && millis >= 2900 && millis < 4500);
        expect(Phone.cache.delete());
    }

    /** Five parts of one video. The network goes away in the middle of the third. */
    static void playlists() throws Exception {
        String base = "https://video.bsky.app/watch/a/720p/";
        StringBuilder list = new StringBuilder("#EXTM3U\n#EXT-X-TARGETDURATION:4\n");
        java.io.ByteArrayOutputStream whole = new java.io.ByteArrayOutputStream();
        Map<String, byte[]> parts = new HashMap<>();
        for (int i = 0; i < 5; i++) {
            byte[] part = new byte[188 * 400];
            new Random(i).nextBytes(part);
            part[0] = 0x47;
            list.append("#EXTINF:4,\nv").append(i).append(".ts\n");
            parts.put(base + "v" + i + ".ts", part);
            whole.write(part);
        }
        parts.put(base + "video.m3u8", list.append("#EXT-X-ENDLIST\n").toString().getBytes("UTF-8"));
        for (String way : new String[]{"offline", "reset", "gone", "cancel"}) {
            asked.clear();
            Wire line = new Wire();
            server = request -> {
                String name = request.getURL().toString();
                byte[] data = parts.get(name);
                boolean third = name.endsWith("v2.ts");
                int turn = 0;
                for (FakeHttp http : asked) if (http.getURL().toString().equals(name)) turn++;
                Answer a = new Answer();
                a.headers.put("Content-Length", String.valueOf(data.length));
                if (third && way.equals("gone")) a.status = 404;
                boolean cut = third && turn == 1;
                a.body = new ByteArrayInputStream(data) {
                    @Override public synchronized int read(byte[] b, int off, int len) {
                        // The answer ends early, as it does when the phone changes network.
                        if (cut && pos > 30_000) {
                            if (way.equals("offline")) line.up = false;
                            if (way.equals("cancel")) line.cancel();
                            return -1;
                        }
                        return super.read(b, off, Math.min(len, 8192));
                    }
                };
                return a;
            };
            File out = new File(Phone.cache, "video.ts");
            long[] last = {0};
            try {
                Hls.fetch(base + "video.m3u8", "Bluesky", out, line, (done, total) -> { last[0] = done; return true; });
                expect(way.equals("offline") || way.equals("reset"));
                expect(Arrays.equals(Files.readAllBytes(out.toPath()), whole.toByteArray()) && last[0] == whole.size());
                // One list and five parts, and only the broken part is asked again.
                expect(asked.size() == 7 && line.waits.get() == (way.equals("offline") ? 1 : 0));
                expect(out.delete());
            } catch (IOException e) {
                expect(way.equals("gone") || way.equals("cancel"));
                expect(asked.size() == 4 && (!way.equals("gone") || ((Hls.Refused) e).problem == Download.Problem.GONE));
            }
            expect(Phone.cache.list().length == 0);
        }
    }

    public static void main(String[] args) throws Exception {
        albums();
        requests();
        figures();
        limits();
        pauses();
        sounds();
        headers();
        transfers();
        System.out.println("OK " + n + " engine checks");
    }
}
