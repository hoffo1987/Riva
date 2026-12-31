package io.github.hoffo1987.riva;

import android.content.Context;
import android.content.SharedPreferences;
import android.webkit.CookieManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import javax.net.ssl.HttpsURLConnection;

/**
 * The Instagram session that is already open in Riva's browser, lent to one shared story at a time. It is
 * sent to https://www.instagram.com and to nobody else, it is never written down or changed, and it stops
 * at the first refusal: a limit or a check of Instagram is not something to go around.
 */
final class InstagramAccess {
    /** Missing until the person has read story_note. Without a yes the session stays in Riva's browser. */
    static final String PREFERENCE = "igSession";
    /** When the pause that Instagram asked for ends. Android can close the app before that. */
    private static final String PAUSE = "igPause";
    /**
     * A browser for computers, because every report of a story page that carries its stories comes from one.
     * This one and not Chrome, which would also send headers that this connection does not have.
     */
    static final String AGENT = "Mozilla/5.0 (X11; Linux x86_64; rv:157.0) Gecko/20100101 Firefox/157.0";
    /** For one request of the person, repeated readings of the same story included. */
    static final int REQUESTS = 3;
    private static final String HOST = "www.instagram.com", HOME = "https://" + HOST;
    private static final int LARGEST = 8 * 1024 * 1024;
    private static final long TIME_LIMIT = 30_000_000_000L;
    /** The words of story_check and story_wait say how long this is. */
    private static final long REST = 15 * 60_000_000_000L;
    private static final Pattern SENT = Pattern.compile("(sessionid|csrftoken|ds_user_id)=([\\x21\\x23-\\x2B\\x2D-\\x3A\\x3C-\\x5B\\x5D-\\x7E]{1,1024})");
    private static final Pattern SIGNED_OUT = Pattern.compile("\"DTSGInitialData\"\\s*,\\s*\\[\\s*\\]\\s*,\\s*\\{\\s*\\}");

    enum Outcome {
        FOUND,
        /** The session has ended: Instagram treats it as a stranger. */
        ENDED,
        /** Instagram wants the person to confirm something first. */
        CHECK,
        WAIT,
        PRIVATE,
        /** Instagram answered, and the story is not there for this account. Most have expired. */
        ABSENT,
        /** An answer that Riva cannot read. */
        UNKNOWN
    }

    private static final ReentrantLock TURN = new ReentrantLock(true);
    // Shared by the whole process: after a refusal every other story in the queue has to wait as well.
    private static volatile long rested = System.nanoTime();

    private final Context app;
    private final String given;
    private int spent;
    private volatile HttpsURLConnection active;
    /** What the last find() ended with. */
    Outcome outcome = Outcome.UNKNOWN;

    /** For the tests. In the app the session is read when it is needed, see of(). */
    InstagramAccess(String cookies) {
        app = null;
        given = cookies;
    }

    private InstagramAccess(Context app) {
        this.app = app;
        given = null;
    }

    /** Costs nothing until a story needs it. Keep one for each request of the person: it counts what it spends. */
    static InstagramAccess of(Context context) { return new InstagramAccess(context.getApplicationContext()); }

    private SharedPreferences preferences() { return app.getSharedPreferences("riva", Context.MODE_PRIVATE); }

    /** The person has said yes, to story_note or with the switch in the settings. */
    boolean allowed() { return app == null || preferences().getBoolean(PREFERENCE, false); }

    /** The person has said no. */
    boolean off() { return app != null && preferences().contains(PREFERENCE) && !allowed(); }

    /** Whether somebody has signed in to Instagram in Riva's browser and lets Riva use it. */
    boolean open() { return allowed() && cookie() != null; }

    /** Somebody has signed in to Instagram in Riva's browser, whatever they said about using it. */
    boolean session() { return cookie() != null; }

    /** There is a session and nobody has read story_note yet. The screen that starts a story shows it first. */
    boolean untold() { return app != null && !preferences().contains(PREFERENCE) && cookie() != null; }

    /** The answer to story_note, and the switch in the settings. */
    void allow(boolean use) { preferences().edit().putBoolean(PREFERENCE, use).apply(); }

    /** Instagram has asked for a pause and it is not over. */
    static boolean resting() { return System.nanoTime() - rested < 0; }

    static void rest(long nanos) { rested = System.nanoTime() + nanos; }

    boolean paused() {
        // The clock of resting() stops while the phone sleeps, and the pause would last longer than Riva says.
        if (app == null) return resting();
        long left = preferences().getLong(PAUSE, 0) - System.currentTimeMillis();
        // A longer one comes from a clock that was moved.
        return left > 0 && left <= REST / 1_000_000;
    }

    void pause() {
        rest(REST);
        if (app != null) preferences().edit().putLong(PAUSE, System.currentTimeMillis() + REST / 1_000_000).apply();
    }

    /** Only the three cookies that make the session, or null without one. */
    private String cookie() {
        String all = given;
        if (given == null && app != null) {
            // A phone can have no WebView, or be updating it.
            try { all = CookieManager.getInstance().getCookie(HOME); }
            catch (RuntimeException | LinkageError missing) { return null; }
        }
        Map<String, String> sent = new LinkedHashMap<>();
        for (String part : all == null ? new String[0] : all.split(";")) {
            Matcher pair = SENT.matcher(part.trim());
            if (pair.matches()) sent.putIfAbsent(pair.group(1), pair.group());
        }
        return sent.containsKey("sessionid") ? String.join("; ", sent.values()) : null;
    }

    private static String token(String cookie) {
        for (String part : cookie.split("; ")) if (part.startsWith("csrftoken=")) return part.substring(10);
        return "";
    }

    private static boolean has(String text, String... words) {
        for (String word : words) if (text.contains(word)) return true;
        return false;
    }

    void cancel() {
        HttpsURLConnection open = active;
        if (open == null) return;
        new Thread(() -> {
            try { open.disconnect(); } catch (RuntimeException ignored) {}
        }, "Riva-cancel").start();
    }

    /**
     * The files of the story, the stories or the highlight of a page, or null with the reason in outcome.
     * visible says that the public profile was read and is not private. Otherwise only an answer that says so
     * itself is used. A network failure is thrown and never tried again from here.
     */
    JSONArray find(String page, String owner, boolean visible, InstagramLookup.Notes notes, BooleanSupplier halted)
            throws IOException {
        outcome = Outcome.UNKNOWN;
        String key = Links.mediaKey(page);
        if (!Links.igSeries(key)) return null;
        try {
            while (!TURN.tryLock(250, TimeUnit.MILLISECONDS)) if (halted.getAsBoolean()) throw new InterruptedIOException();
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        }
        try {
            String cookie = off() ? null : cookie();
            if (cookie == null) {
                outcome = Outcome.ENDED;
                return null;
            }
            if (paused()) {
                outcome = Outcome.WAIT;
                return null;
            }
            Turn turn = new Turn(key, owner, visible, notes, halted, cookie);
            JSONArray rows = turn.page();
            String[] parts = key.split(":", -1);
            // The page did not have it, or did not say that the profile is public. The number has its own address.
            boolean untold = outcome == Outcome.PRIVATE && turn.closed == null;
            if (parts.length == 3 && !turn.reserved && (untold || outcome == Outcome.ABSENT || outcome == Outcome.UNKNOWN))
                rows = turn.number(parts[2], key);
            // One story of a series says it for all of them: they belong to the same person.
            else if (parts.length == 2 && untold && turn.series.ids != null) {
                JSONArray all = turn.series.rows;
                String first = turn.series.ids.iterator().next();
                if (turn.number(first, (parts[0].equals("highlight") ? key : "story:" + parts[1]) + ":" + first) != null) rows = all;
            }
            if (untold && (outcome == Outcome.ABSENT || outcome == Outcome.UNKNOWN)) outcome = Outcome.PRIVATE;
            if (parts.length == 3 && (outcome == Outcome.FOUND || outcome == Outcome.ABSENT)) rows = turn.around(rows);
            if (outcome == Outcome.WAIT || outcome == Outcome.CHECK) pause();
            return rows;
        } finally {
            TURN.unlock();
        }
    }

    private static final class Answer {
        int status;
        String body = "", target;
        boolean wait;
    }

    /** One story while it holds the session. */
    private final class Turn {
        final String key, owner, cookie;
        final boolean visible;
        final InstagramLookup.Notes notes;
        final BooleanSupplier halted;
        final long started = System.nanoTime();
        /** What was read last. */
        InstagramSeries series;
        /** The page that was read, or null when Instagram led somewhere else. */
        String body;
        Boolean closed;
        boolean reserved;
        /** The story was found by its number. */
        private boolean numbered;

        Turn(String key, String owner, boolean visible, InstagramLookup.Notes notes, BooleanSupplier halted, String cookie) {
            this.key = key;
            this.owner = owner;
            this.visible = visible;
            this.notes = notes;
            this.halted = halted;
            this.cookie = cookie;
        }

        /** The page of the story as a browser opens it. Its scripts carry the stories. */
        JSONArray page() throws IOException {
            String[] parts = key.split(":", -1);
            String address = Links.IG + "stories/" + (parts[0].equals("highlight") ? "highlights/" + parts[1]
                    : parts[1] + (parts.length == 3 ? "/" + parts[2] : "")) + "/";
            for (int hop = 0; hop < 2; hop++) {
                Answer answer = ask(address, true);
                if (answer == null) return null;
                if (answer.target != null) {
                    String target = Links.follow(URI.create(address), answer.target);
                    // Only to another page of the same stories, and only on the same host.
                    if (refused(address, answer.target)) return null;
                    if (target == null || !HOST.equalsIgnoreCase(URI.create(target).getHost()) || target.equals(address) ||
                            !Links.within(target, address) && !Links.within(address, target)) return null;
                    address = target;
                    continue;
                }
                if (refused(answer)) return null;
                body = answer.body;
                InstagramSeries series = InstagramSeries.read(body, key, owner, notes);
                if (series.rows == null && SIGNED_OUT.matcher(answer.body).find()) outcome = Outcome.ENDED;
                else if (series.rows == null && !series.absent() && answer.body.contains("\"ChallengePage\"")) outcome = Outcome.CHECK;
                else return judge(series, answer);
                return null;
            }
            return null;
        }

        /** The same record by its number. The answer is judged by what it says, not by its status. */
        JSONArray number(String pk, String key) throws IOException {
            Answer answer = ask(Links.IG + "api/v1/media/" + pk + "/info/", false);
            if (answer == null || answer.target != null && refused(Links.IG, answer.target)) return null;
            Object value = InstagramSeries.json(answer.body.startsWith("for (;;);") ? answer.body.substring(9) : answer.body);
            JSONArray items = value instanceof JSONObject ? ((JSONObject) value).optJSONArray("items") : null;
            for (int i = 0; items != null && i < Math.min(items.length(), 10); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null || item.optJSONObject("user") == null) continue;
                InstagramSeries series = InstagramSeries.one(item, key, owner, notes);
                numbered = true;
                if (series.rows != null || series.reserved) return judge(series, answer);
            }
            boolean listed = items != null && items.length() > 0;
            if (!listed && !refused(answer) && SIGNED_OUT.matcher(answer.body).find()) outcome = Outcome.ENDED;
            return null;
        }

        /**
         * Everything that is online around the story of the link, or what is left when that one is gone. The page has
         * it. Only without that page one more request is made, and a story that was found stays found whatever it says.
         */
        JSONArray around(JSONArray rows) throws IOException {
            boolean open = visible || Boolean.FALSE.equals(closed), lit = key.startsWith("highlight:");
            String[] parts = key.split(":", -1);
            JSONArray all = body == null ? rows : InstagramSeries.around(body, key, owner, open, rows);
            if (all == rows && spent < REQUESTS && (rows == null ? body == null && !lit : numbered)) {
                Outcome first = outcome;
                try {
                    if (rows == null) {
                        // Read like the page of the story: one that cannot be saved takes nothing away from the others.
                        Turn turn = new Turn("stories:" + parts[1], owner, visible, new InstagramLookup.Notes() {}, halted, cookie);
                        turn.page();
                        if (turn.body != null && !Boolean.TRUE.equals(turn.closed))
                            all = InstagramSeries.around(turn.body, key, owner, open || Boolean.FALSE.equals(turn.closed), null);
                    } else {
                        Answer answer = ask(Links.IG + "api/v1/feed/reels_media/?reel_ids=" +
                                (lit ? "highlight%3A" + parts[1] : series.keeper), false);
                        if (answer != null && (answer.target == null ? !refused(answer) : !refused(Links.IG, answer.target)))
                            all = InstagramSeries.around(answer.body, key, owner, open, rows);
                    }
                } catch (IOException lost) { if (halted.getAsBoolean()) throw lost; }
                if (outcome == Outcome.WAIT || outcome == Outcome.CHECK) pause();
                outcome = first;
            }
            if (all != null) outcome = Outcome.FOUND;
            return all;
        }

        private JSONArray judge(InstagramSeries series, Answer answer) {
            this.series = series;
            reserved = series.reserved;
            closed = series.closed;
            if (closed == null && !key.startsWith("highlight:")) {
                InstagramSeries.Profile person = InstagramSeries.profile(answer.body, key.split(":", -1)[1]);
                if (person != null) closed = person.closed;
            }
            if (Boolean.TRUE.equals(closed)) outcome = Outcome.PRIVATE;
            else if (series.rows == null) outcome = series.absent() ? Outcome.ABSENT : Outcome.UNKNOWN;
            else outcome = visible || closed != null ? Outcome.FOUND : Outcome.PRIVATE;
            return outcome == Outcome.FOUND ? series.rows : null;
        }

        /** Where Instagram sends the session instead of answering. */
        private boolean refused(String from, String location) {
            String path;
            try {
                URI to = URI.create(from).resolve(location);
                path = HOST.equalsIgnoreCase(to.getHost()) && to.getPath() != null ? to.getPath() : null;
            } catch (IllegalArgumentException malformed) { path = null; }
            if (path == null) return false;
            if (path.startsWith("/accounts/login")) outcome = Outcome.ENDED;
            else if (path.matches("/(?:challenge|checkpoint|auth_platform|consent|accounts/suspended)(?:/.*)?")) outcome = Outcome.CHECK;
            else if (path.length() < 2) outcome = Outcome.WAIT;
            else {
                // An expired story leads to its profile. A highlight does not say which one that is.
                String[] to = path.split("/");
                if (to.length == 2 && (key.startsWith("highlight:") ? Links.validUser(to[1]) : to[1].equalsIgnoreCase(key.split(":", -1)[1])))
                    outcome = Outcome.ABSENT;
                return false;
            }
            return true;
        }

        private boolean refused(Answer answer) {
            String text = answer.body.startsWith("<") ? "" : answer.body.substring(0, Math.min(20_000, answer.body.length()))
                    .toLowerCase(Locale.ROOT);
            if (has(text, "checkpoint_required", "challenge_required", "checkpoint_url", "consent_required")) outcome = Outcome.CHECK;
            else if (answer.wait || answer.status == 429 || has(text, "wait a few minutes", "rate limit", "feedback_required",
                    "1675004", "\"spam\":true")) outcome = Outcome.WAIT;
            else if (has(text, "login_required", "1675002")) outcome = Outcome.ENDED;
            // The same words in another language. With a session that Instagram knows it means: slow down.
            else if (answer.status == 401) outcome = Outcome.WAIT;
            else if (answer.status == 404 || answer.status == 410 || has(text, "media not found", "media_not_found", "not authorized to view"))
                outcome = Outcome.ABSENT;
            else return answer.status != 200;
            return true;
        }

        /** Null when the budget is over or the answer is too large. */
        private Answer ask(String address, boolean document) throws IOException {
            if (spent >= REQUESTS) {
                if (outcome == Outcome.UNKNOWN) throw new SocketTimeoutException();
                return null;
            }
            spent++;
            HttpsURLConnection http = (HttpsURLConnection) URI.create(address).toURL().openConnection();
            active = http;
            try {
                http.setInstanceFollowRedirects(false);
                http.setUseCaches(false);
                http.setConnectTimeout(Math.min(6500, left()));
                http.setReadTimeout(Math.min(10_000, left()));
                http.setRequestProperty("User-Agent", AGENT);
                http.setRequestProperty("Accept", document ? "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8" : "*/*");
                // Refusals are told apart by their words.
                http.setRequestProperty("Accept-Language", "en-US,en;q=0.5");
                http.setRequestProperty("Accept-Encoding", "gzip");
                http.setRequestProperty("Sec-Fetch-Dest", document ? "document" : "empty");
                http.setRequestProperty("Sec-Fetch-Mode", document ? "navigate" : "cors");
                http.setRequestProperty("Sec-Fetch-Site", document ? "none" : "same-origin");
                if (document) http.setRequestProperty("Upgrade-Insecure-Requests", "1");
                else {
                    http.setRequestProperty("Referer", Links.IG);
                    http.setRequestProperty("X-IG-App-ID", "936619743392459");
                    http.setRequestProperty("X-ASBD-ID", "359341");
                    http.setRequestProperty("X-CSRFToken", token(cookie));
                    http.setRequestProperty("X-Requested-With", "XMLHttpRequest");
                }
                if (!"https".equals(http.getURL().getProtocol()) || !HOST.equals(http.getURL().getHost())) throw new IOException();
                http.setRequestProperty("Cookie", cookie);
                Answer answer = new Answer();
                answer.status = http.getResponseCode();
                answer.wait = http.getHeaderField("Retry-After") != null;
                if (answer.status >= 300 && answer.status < 400) answer.target = http.getHeaderField("Location");
                if (answer.target == null) answer.body = read(http, answer.status);
                return answer.body == null ? null : answer;
            } finally {
                active = null;
                http.disconnect();
            }
        }

        private String read(HttpsURLConnection http, int status) throws IOException {
            String encoding = http.getContentEncoding();
            if (http.getContentLengthLong() > LARGEST ||
                    encoding != null && !encoding.matches("(?i)gzip|identity")) return null;
            try (InputStream stream = status >= 400 ? http.getErrorStream() : http.getInputStream()) {
                if (stream == null) return "";
                InputStream in = "gzip".equalsIgnoreCase(encoding) ? new GZIPInputStream(stream) : stream;
                ByteArrayOutputStream bytes = new ByteArrayOutputStream(131072);
                byte[] buf = new byte[16384];
                for (int n; (n = in.read(buf)) != -1;) {
                    left();
                    if (bytes.size() + n > LARGEST) return null;
                    bytes.write(buf, 0, n);
                }
                return bytes.toString(StandardCharsets.UTF_8.name()).trim();
            }
        }

        private int left() throws IOException {
            if (halted.getAsBoolean()) throw new InterruptedIOException();
            long left = (TIME_LIMIT - (System.nanoTime() - started)) / 1_000_000L;
            if (left <= 0) throw new SocketTimeoutException();
            return (int) Math.min(left, 30_000);
        }
    }
}
