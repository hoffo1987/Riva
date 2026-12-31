package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.ProtocolException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipException;
import javax.net.ssl.HttpsURLConnection;

/**
 * Only first-party public documents, read without an account, WebView data or external services. The one
 * exception is a story: Instagram shows it to signed-in people only, and access can lend it their session.
 */
final class PublicPost implements InstagramLookup.Reader {
    /** What an Instagram story still needs. It chooses the words, and the one way out. */
    enum Story {
        NONE,
        /** Nobody has signed in in Riva's browser. */
        SIGN_IN,
        /** The settings say not to use that sign-in. */
        OFF,
        ENDED, CHECK, WAIT, PRIVATE,
        /** Its 24 hours are over, or the profile has nothing live. */
        EXPIRED,
        /** Removed, or not shown to this account. */
        HIDDEN,
        /** Nothing that Riva can read by itself. The page on screen is read in another way. */
        UNREAD;

        /** The way out is Riva's browser, open on the story. For the others there is only time, or nothing. */
        boolean browser() {
            return this == SIGN_IN || this == OFF || this == ENDED || this == CHECK || this == PRIVATE || this == UNREAD;
        }
    }

    static final String AGENT = "Riva/3.2.0 (Android)";
    private static final int MAX_HTML = 4 * 1024 * 1024;
    private static final int MAX_HOPS = 5;
    private static final long TIME_LIMIT = 20_000_000_000L;
    private static final long IG_LIMIT = 30_000_000_000L;
    /** A story lasts a day. The margin covers a clock that is a little wrong. */
    private static final long LIFE = 25 * 3_600_000L;
    private static final Pattern CONTINUE = Pattern.compile("[?&](?:next|redirect_url)=([^&#]+)");

    private final long started = System.nanoTime();
    private final String origin;
    final Visit visit;
    InstagramLookup.Original original;
    String page;
    /** Handle without @ and beginning of the text. Empty when the site does not say. */
    String author = "", caption = "";
    /** Why resolve() found nothing. NONE when it did, or when it was cancelled. */
    Download.Problem problem = Download.Problem.NONE;
    /** More about that reason when the link is an Instagram story. */
    Story need = Story.NONE;
    /** The session open in Riva's browser. Without it stories are only looked for in public pages. */
    InstagramAccess access;
    boolean waitRequired, changed, needsAccess, series, photo, failed, rights;
    // Hints from single pages. They only explain a lookup that ends with no media at all.
    private Download.Problem stated = Download.Problem.NONE, network = Download.Problem.NONE;
    private int logins;
    private boolean gone, lost, retried;
    private volatile boolean cancelled;
    private volatile HttpsURLConnection active;

    PublicPost(String shared) {
        origin = Links.origin(shared);
        visit = "TikTok".equals(origin) ? new Visit() : null;
        page = shared;
        recordType(shared);
    }

    private void recordType(String url) {
        if (Links.mediaKey(url) == null) return;
        series |= Links.isStory(url);
        photo |= "TikTok".equals(origin) && URI.create(url).getPath().contains("/photo/");
    }

    void cancel() {
        cancelled = true;
        InstagramAccess lent = access;
        if (lent != null) lent.cancel();
        HttpsURLConnection open = active;
        if (open != null) {
            // disconnect() can block behind a socket read on some Android releases.
            new Thread(() -> {
                try { open.disconnect(); } catch (RuntimeException ignored) {}
            }, "Riva-cancel").start();
        }
    }

    private boolean halted() { return cancelled || Thread.currentThread().isInterrupted(); }

    @Override public void about(String handle, String text) {
        if (author.isEmpty() && handle != null) {
            String name = handle.startsWith("@") ? handle.substring(1) : handle;
            if (name.matches("[\\p{L}\\p{N}._-]{1,64}")) author = name;
        }
        if (caption.isEmpty() && text != null) caption = brief(text);
    }

    @Override public void cause(Download.Problem problem) {
        if (stated == Download.Problem.NONE) stated = problem;
    }

    static String brief(String text) {
        String line = text.substring(0, Math.min(4000, text.length()))
                .replaceAll("[\\s\\u0085\\u2028\\u2029]+", " ").trim();
        if (line.length() <= 300) return line;
        return line.substring(0, Character.isHighSurrogate(line.charAt(299)) ? 299 : 300);
    }

    /** A slide the site lists but does not offer. It keeps its place, so the others keep their number. */
    static JSONObject missing(boolean video) throws JSONException {
        return new JSONObject().put("unavailable", true).put("kind", video ? "video" : "image");
    }

    /** Numbers the slides from 1 and marks the first usable one. Null when none is. */
    static JSONArray album(JSONArray slides) throws JSONException {
        boolean usable = false;
        for (int i = 0; i < slides.length(); i++) {
            JSONObject slide = slides.getJSONObject(i).put("index", i + 1);
            slide.put("visible", !usable && !slide.optBoolean("unavailable"));
            usable |= slide.getBoolean("visible");
        }
        return usable ? slides : null;
    }

    private int remaining(int limit) throws IOException {
        if (halted()) throw new InterruptedIOException();
        long left = (("Instagram".equals(origin) ? IG_LIMIT : TIME_LIMIT) - (System.nanoTime() - started)) / 1_000_000L;
        if (left <= 0) throw new SocketTimeoutException();
        return (int)Math.min(left, limit);
    }

    private String read(HttpsURLConnection http) throws IOException {
        if (http.getContentLengthLong() > MAX_HTML) return null;
        String encoding = http.getContentEncoding();
        if (encoding != null && !"gzip".equalsIgnoreCase(encoding) &&
                !"identity".equalsIgnoreCase(encoding)) return null;
        try (InputStream stream = http.getInputStream();
             InputStream in = "gzip".equalsIgnoreCase(encoding) ? new GZIPInputStream(stream) : stream) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(131072);
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) != -1;) {
                remaining(6000);
                if (bytes.size() + n > MAX_HTML) return null;
                bytes.write(buf, 0, n);
            }
            return bytes.toString(StandardCharsets.UTF_8.name());
        }
    }

    static String document(String page) {
        String key = Links.mediaKey(page);
        if (key == null) return Links.canAuto(page) ? page : null;
        if (key.startsWith("post:")) return Links.IG + "p/" + key.substring(5) + "/embed/";
        if (key.startsWith("highlight:")) return Links.IG + "stories/highlights/" + key.split(":", -1)[1] + "/";
        URI uri = URI.create(page);
        String path = uri.getRawPath();
        if (Links.igSeries(key)) return "https://www.instagram.com" + path;
        if (!key.startsWith("tt:")) return null;
        if (Links.isStory(page)) return page;
        // The mobile public post page uses /video/ for both image posts and clips.
        // Keep the original kind: a photo URL must yield explicit imagePost.images.
        if (path.startsWith("/@") || path.startsWith("/%40")) {
            if (path.startsWith("/@/") || isSharedPhoto(uri)) return page;
            return "https://www.tiktok.com" + path.replaceFirst("^/%40", "/@").replace("/photo/", "/video/");
        }
        if (path.startsWith("/share/") || path.startsWith("/player/") ||
                path.startsWith("/embed/") || path.startsWith("/v/"))
            return Links.TT + "@/video/" + key.substring(3);
        return page;
    }

    private static boolean isSharedPhoto(URI uri) {
        String q = uri.getRawQuery();
        return uri.getRawPath().contains("/photo/") && q != null &&
                (q.contains("share_item_id=") || q.contains("ug_photo_idx=") || q.contains("pic_cnt="));
    }

    /** One reply of the site: a page, a new address, or neither. */
    private static final class Answer {
        String html, target;
    }

    /** One timeout or dropped connection per lookup is worth a second try: phones change network. */
    private Answer get(URI address) throws IOException {
        try { return request(address); }
        catch (SocketTimeoutException | SocketException ex) {
            if (retried || halted()) throw ex;
            retried = true;
            return request(address);
        }
    }

    private Answer request(URI address) throws IOException {
        HttpsURLConnection http = (HttpsURLConnection) address.toURL().openConnection();
        active = http;
        try {
            http.setInstanceFollowRedirects(false);
            http.setUseCaches(false);
            http.setRequestProperty("User-Agent", AGENT);
            http.setRequestProperty("Accept", "text/html,application/xhtml+xml");
            http.setRequestProperty("Accept-Encoding", "gzip");
            http.setConnectTimeout(remaining(6500));
            http.setReadTimeout(remaining(8500));
            if (visit != null) visit.apply(address, http);
            int status = http.getResponseCode();
            if (visit != null) visit.accept(address, http.getHeaderFields());
            if (status == 429 || http.getHeaderField("Retry-After") != null) {
                waitRequired = true;
                throw new InterruptedIOException();
            }
            Answer answer = new Answer();
            if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                answer.target = Links.follow(address, http.getHeaderField("Location"));
                return answer;
            }
            if (status == 401 || status == 403) logins++;
            gone |= status == 404 || status == 410;
            failed |= status >= 500;
            String type = http.getContentType();
            if (status != 200 || type == null || !type.toLowerCase(Locale.ROOT).contains("html")) return answer;
            answer.html = read(http);
            if (answer.html != null && "Instagram".equals(origin)) {
                if (answer.html.contains("\"LoginAndSignupPage\"") || answer.html.contains("\"LoginPage\"") ||
                        answer.html.contains("\"ChallengePage\"") || answer.html.contains("StoriesLoginPage")) logins++;
                gone |= answer.html.contains("EmbedBrokenMedia");
            }
            return answer;
        } finally {
            active = null;
            http.disconnect();
        }
    }

    private void trouble(IOException ex) {
        failed = true;
        lost |= ex instanceof UnknownHostException;
        if (ex instanceof SocketTimeoutException) network = Download.Problem.TIMEOUT;
        else if (!(ex instanceof ZipException || ex instanceof ProtocolException)) network = Download.Problem.OFFLINE;
    }

    private static boolean loginPage(String url) {
        String path = URI.create(url).getPath();
        return path != null && (path.startsWith("/accounts/login") || path.startsWith("/challenge/") ||
                path.startsWith("/login"));
    }

    // Follow at most two redirects within the very same Instagram post. A login page only
    // means that this address says nothing: the public embed can still answer. A different
    // post and a rate limit stop the lookup, including its alternatives.
    @Override public String read(String address) throws IOException {
        address = Links.publicAddress(address);
        for (int hop = 0; hop < 3 && address != null; hop++) {
            if (!Links.matches(page, address) || !"Instagram".equals(Links.origin(address))) {
                if (Links.mediaKey(address) == null) return null;
                changed = true;
                throw new InterruptedIOException();
            }
            // Two pages asking for an account are an answer. Do not insist on the others.
            if (logins > 1 || lost) return null;
            Answer answer;
            try { answer = get(URI.create(address)); }
            catch (IOException ex) {
                if (waitRequired || halted()) throw ex;
                // An unavailable variant must not invalidate a previously verified MP4.
                trouble(ex);
                return null;
            }
            if (answer.target == null) return answer.html;
            if (Links.origin(answer.target) != null && loginPage(answer.target)) { logins++; return null; }
            address = Links.publicAddress(answer.target);
        }
        return null;
    }

    // Same logged-out player query as yt-dlp's Instagram extractor. Only a
    // previously validated public video can supply the numeric media ID. The answer
    // can only improve a file that is already known, so every refusal is just null.
    @Override public String player(String code, String pk) throws IOException {
        if (!"Instagram".equals(origin) || !("post:" + code).equals(Links.mediaKey(page)) ||
                !code.matches("[A-Za-z0-9_-]{1,28}") || !pk.matches("[1-9][0-9]{0,22}")) return null;
        String query = "PolarisLoggedOutDesktopWWWPostRootContentQuery";
        byte[] body = ("fb_api_caller_class=RelayModern&fb_api_req_friendly_name=" + query +
                "&server_timestamps=true&variables=%7B%22media_id%22%3A%22" + pk +
                "%22%7D&doc_id=27130156389949648").getBytes(StandardCharsets.US_ASCII);
        HttpsURLConnection http = null;
        try {
            http = (HttpsURLConnection) URI.create(Links.IG + "api/graphql").toURL().openConnection();
            active = http;
            http.setInstanceFollowRedirects(false);
            http.setUseCaches(false);
            http.setRequestMethod("POST");
            http.setDoOutput(true);
            http.setFixedLengthStreamingMode(body.length);
            http.setRequestProperty("User-Agent", AGENT);
            http.setRequestProperty("Referer", Links.IG + "reel/" + code + "/");
            http.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            http.setRequestProperty("X-FB-Friendly-Name", query);
            http.setRequestProperty("Accept", "application/json");
            http.setRequestProperty("Accept-Encoding", "gzip");
            http.setConnectTimeout(remaining(4000));
            http.setReadTimeout(remaining(5500));
            try (OutputStream out = http.getOutputStream()) { out.write(body); }
            String type = http.getResponseCode() == 200 ? http.getContentType() : null;
            if (type == null || !type.split(";",2)[0].trim().toLowerCase(Locale.ROOT)
                    .matches("(?:application|text)/(?:json|javascript)")) return null;
            return read(http);
        } catch (IOException ex) {
            if (halted()) throw ex;
            return null;
        } finally {
            active = null;
            if (http != null) http.disconnect();
        }
    }

    /** Media of the post, or null with the reason in problem. Throws only when it was cancelled. */
    JSONArray resolve() throws Exception {
        JSONArray found = null;
        try { found = look(); }
        catch (InstagramLookup.Rights restricted) { stated = Download.Problem.RIGHTS; }
        catch (InstagramLookup.Unavailable refused) { stated = refused.problem; }
        catch (IOException ex) { if (!waitRequired && !changed && !halted()) trouble(ex); }
        catch (JSONException | RuntimeException malformed) { /* The page is no longer the one Riva knows. */ }
        if (halted()) throw new InterruptedIOException();
        if (changed) found = null;
        if (found != null) {
            waitRequired = needsAccess = failed = false;
            return found;
        }
        problem = changed ? Download.Problem.CHANGED
                : stated != Download.Problem.NONE ? stated
                : waitRequired ? Download.Problem.WAIT
                : network != Download.Problem.NONE ? network
                : logins > 0 ? Download.Problem.LOGIN
                : gone ? Download.Problem.GONE : Download.Problem.SITE;
        rights = problem == Download.Problem.RIGHTS;
        needsAccess = problem == Download.Problem.LOGIN;
        return null;
    }

    private JSONArray look() throws Exception {
        if (!("Instagram".equals(origin) || "TikTok".equals(origin)) || !Links.canAuto(page)) {
            stated = Download.Problem.UNSUPPORTED;
            return null;
        }
        HashSet<String> seen = new HashSet<>();
        String next = document(page);
        for (int hop = 0; hop <= MAX_HOPS && next != null; hop++) {
            if (!origin.equals(Links.origin(next)) || !seen.add(next)) return null;
            String key = Links.mediaKey(page);
            if (key != null && key.startsWith("post:"))
                return InstagramLookup.find(page, this, verified -> original = verified);
            if (Links.igSeries(key)) return story(key.split(":", -1));
            URI current = URI.create(next);
            Answer answer = get(current);
            if (answer.target != null) {
                String target = answer.target;
                if (!origin.equals(Links.origin(target))) return null;
                if (loginPage(target)) {
                    logins++;
                    // The login page of a short link names the public post it stands for.
                    Matcher post = CONTINUE.matcher(target);
                    if (!post.find()) return null;
                    target = Links.follow(current, Links.decoded(post.group(1)));
                    if (Links.mediaKey(target) == null || !Links.matches(page, target)) return null;
                }
                if (!Links.canAuto(target)) {
                    // A dead link lands on the home page, a live one on a profile or a sound.
                    if (key != null || URI.create(target).getPath().length() < 2) gone = true;
                    else stated = Download.Problem.UNSUPPORTED;
                    return null;
                }
                if (Links.mediaKey(target) == null) {
                    if (key != null) return null;
                    next = target;
                } else {
                    if (!Links.matches(page, target)) { changed = true; return null; }
                    page = target;  // Pin the first concrete ID even if a later read fails.
                    recordType(page);
                    // Preserve the site's own signed mobile share URI and slide count.
                    next = "TikTok".equals(origin) && URI.create(page).getPath().startsWith("/@")
                            ? page : document(page);
                }
                continue;
            }
            String html = answer.html;
            if (html == null || html.isEmpty()) return null;
            if (key == null) {
                String permalink = InstagramLookup.sharedTarget(page, html);
                if (permalink == null) return null;
                page = permalink;
                recordType(page);
                next = document(page);
                continue;
            }
            return key.startsWith("tt:") ? TikTokPost.parse(html, key.substring(3), photo, series, this) : null;
        }
        return null;
    }

    /**
     * The public page of a story, then the public profile, then the session. A private profile never gets that
     * far: those stories are saved one by one from the browser, where the person has them in front.
     */
    private JSONArray story(String[] key) throws Exception {
        String html = open(document(page));
        JSONArray found = InstagramSeries.parse(html, String.join(":", key), this);
        if (found != null) return InstagramSeries.around(html, String.join(":", key), null, true, found);
        if (stated != Download.Problem.NONE) return null;
        String user = key[0].equals("highlight") ? InstagramSeries.owner(html, key[1]) : key[1];
        if (user != null) about(user, null);
        InstagramSeries.Profile person = user == null ? null : InstagramSeries.profile(open(Links.IG + user + "/"), user);
        if (person != null && Boolean.TRUE.equals(person.closed)) return needs(Story.PRIVATE, Download.Problem.PRIVATE);
        boolean visible = person != null && person.closed != null, over = over(key, person);
        if (access == null || !access.open()) {
            if (over) return needs(Story.EXPIRED, Download.Problem.GONE);
            // Instagram also gives its error page to requests that it does not like.
            if (!visible && html != null && html.contains("\"httpErrorPage\"")) return needs(Story.HIDDEN, Download.Problem.GONE);
            // A page that is no longer the one Riva knows does not prove that an account would help.
            if (!visible && logins == 0 && (html == null || !html.contains("\"StoriesPage\"")))
                return gone ? null : needs(Story.UNREAD, Download.Problem.SITE);
            return needs(access != null && (access.off() || access.untold()) ? Story.OFF : Story.SIGN_IN, Download.Problem.LOGIN);
        }
        found = access.find(page, person == null ? null : person.pk, visible, this, this::halted);
        switch (access.outcome) {
            case FOUND: return found;
            case ENDED: return needs(Story.ENDED, Download.Problem.LOGIN);
            case CHECK: return needs(Story.CHECK, Download.Problem.LOGIN);
            case WAIT: return needs(Story.WAIT, Download.Problem.WAIT);
            case PRIVATE: return needs(Story.PRIVATE, Download.Problem.PRIVATE);
            case ABSENT:
                if (over) return needs(Story.EXPIRED, Download.Problem.GONE);
                // The profile says that something is live: the empty answer is not the whole truth.
                if (key[0].equals("stories") && person != null && person.latest > 0) return needs(Story.UNREAD, Download.Problem.SITE);
                return needs(Story.HIDDEN, Download.Problem.GONE);
            default: return stated == Download.Problem.NONE ? needs(Story.UNREAD, Download.Problem.SITE) : null;
        }
    }

    private JSONArray needs(Story what, Download.Problem why) {
        need = what;
        cause(why);
        return null;
    }

    /**
     * Only words depend on this. The number of a story holds the time when it was made. The profile knows
     * the newest one that strangers may see, which says nothing about the others.
     */
    private static boolean over(String[] key, InstagramSeries.Profile person) {
        if (key[0].equals("highlight")) return false;
        long now = System.currentTimeMillis();
        try { if (key.length == 3) return now - (Long.parseLong(key[2]) >> 23) - 1_314_220_021_721L > LIFE; }
        catch (NumberFormatException longer) { /* It says nothing about time. */ }
        return person != null && person.latest >= 0 && now - person.latest * 1000 > LIFE;
    }

    /** A public page of Instagram, or null when it leads somewhere else. A limit or a security check ends everything. */
    private String open(String address) throws IOException {
        for (int hop = 0; hop < 3; hop++) {
            Answer answer = get(URI.create(address));
            String target = answer.target;
            if (target == null) return answer.html;
            if (!origin.equals(Links.origin(target)) || target.equals(address)) return null;
            String path = URI.create(target).getPath(), key = Links.mediaKey(target);
            if (path.matches("/(?:challenge|checkpoint|auth_platform)(?:/.*)?")) {
                waitRequired = true;
                throw new InterruptedIOException();
            }
            if (loginPage(target)) logins++;
            boolean same = key == null ? path.equalsIgnoreCase(URI.create(address).getPath())
                    : Links.within(address, target) || Links.within(target, address);
            if (key != null && !same) {
                changed = true;
                throw new InterruptedIOException();
            }
            if (!same) return null;
            address = target;
        }
        return null;
    }
}
