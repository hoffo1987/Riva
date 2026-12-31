package io.github.hoffo1987.riva;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.zip.GZIPOutputStream;

import javax.net.ssl.HttpsURLConnection;

public final class TestInstagramAccess {
    private static int checks;
    private static final String OWNER = "528817151", HIGHLIGHT = "17891413903502821";
    private static final String JAR = "mid=Zq; ig_did=AAAA; csrftoken=tok-EN_9; ds_user_id=42; sessionid=42%3AsEcReT%3A1%3AAYf; rur=\"NHA\\05442\"";
    private static final String SENT = "csrftoken=tok-EN_9; ds_user_id=42; sessionid=42%3AsEcReT%3A1%3AAYf";
    private static final String HOME = Links.IG, PROFILE = HOME + "nasa/";
    /** The number of a story made two hours ago, and of one that expired. */
    private static final String PK = made(2), OLD = made(30), OTHER = made(3), PK2 = made(4), LAST = made(1);
    private static final String STORIES = HOME + "stories/nasa/", STORY = STORIES + PK + "/", LIT = HOME + "stories/highlights/" + HIGHLIGHT + "/";
    private static final String EMPTY = "<!DOCTYPE html><html><script type=\"application/json\">{\"DTSGInitialData\":1}</script></html>";
    private static final String STRANGER = "<!DOCTYPE html><html><script>x([\"DTSGInitialData\",[],{},258])</script></html>";

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }

    private static String made(int hours) {
        return String.valueOf((System.currentTimeMillis() - hours * 3_600_000L - 1_314_220_021_721L) << 23 | 77);
    }

    private static String around(String reel) { return HOME + "api/v1/feed/reels_media/?reel_ids=" + reel; }

    /** Several reels by their number, as the second address gives them. */
    private static String answer(JSONObject... reels) throws Exception {
        JSONObject map = new JSONObject();
        JSONArray list = new JSONArray();
        for (JSONObject reel : reels) {
            map.put(reel.getString("id"), reel);
            list.put(reel);
        }
        return new JSONObject().put("reels", map).put("reels_media", list).put("status", "ok").toString();
    }

    private static String info(String pk) { return HOME + "api/v1/media/" + pk + "/info/"; }

    private static final class Reply {
        int status = 200;
        byte[] body = {};
        IOException error;
        Runnable meanwhile;
        final Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    }

    /** Answers from memory and keeps what was asked, headers included. */
    private static final class Net extends URLStreamHandler {
        static final Map<String, Deque<Reply>> replies = new HashMap<>();
        static final List<Call> calls = Collections.synchronizedList(new ArrayList<>());
        static final AtomicInteger open = new AtomicInteger();
        static volatile int most;

        static void fresh() {
            replies.clear();
            calls.clear();
            InstagramAccess.rest(0);
        }

        static Reply on(String url, int status, String body, String... headers) {
            Reply reply = new Reply();
            reply.status = status;
            reply.body = body.getBytes(StandardCharsets.UTF_8);
            reply.headers.put("Content-Type", body.startsWith("{") ? "application/json" : "text/html; charset=utf-8");
            for (int i = 0; i < headers.length; i += 2) reply.headers.put(headers[i], headers[i + 1]);
            replies.computeIfAbsent(url, k -> new ArrayDeque<>()).add(reply);
            return reply;
        }

        static Reply to(String url, String location) { return on(url, 302, "", "Location", location); }

        @Override protected URLConnection openConnection(URL url) { return new Call(url); }
    }

    private static final class Call extends HttpsURLConnection {
        private Reply reply;
        private boolean closed;
        boolean follows = true;
        Call(URL url) { super(url); }

        String address() { return url.toString(); }

        private Reply reply() throws IOException {
            if (reply == null) {
                Net.calls.add(this);
                follows = getInstanceFollowRedirects();
                synchronized (Net.replies) {
                    Deque<Reply> all = Net.replies.get(address());
                    reply = all == null ? new Reply() : all.size() > 1 ? all.poll() : all.peek();
                    if (all == null) reply.status = 404;
                }
                Net.most = Math.max(Net.most, Net.open.incrementAndGet());
                if (reply.meanwhile != null) reply.meanwhile.run();
            }
            if (reply.error != null) throw reply.error;
            return reply;
        }
        @Override public int getResponseCode() throws IOException { return reply().status; }
        @Override public String getHeaderField(String name) { return reply == null ? null : reply.headers.get(name); }
        @Override public Map<String, List<String>> getHeaderFields() { return Collections.emptyMap(); }
        @Override public InputStream getInputStream() throws IOException {
            if (reply().status >= 400) throw new IOException("no body");
            return new ByteArrayInputStream(reply.body);
        }
        @Override public InputStream getErrorStream() { return reply == null || reply.status < 400 ? null : new ByteArrayInputStream(reply.body); }
        @Override public void connect() {}
        @Override public void disconnect() {
            if (reply != null && !closed) { closed = true; Net.open.decrementAndGet(); }
        }
        @Override public boolean usingProxy() { return false; }
        @Override public String getCipherSuite() { return ""; }
        @Override public Certificate[] getLocalCertificates() { return null; }
        @Override public Certificate[] getServerCertificates() { return null; }
    }

    private static final InstagramLookup.Notes QUIET = new InstagramLookup.Notes() {};
    private static final BooleanSupplier ON = () -> false;

    private static JSONObject item(String pk) throws Exception { return TestInstagramSeries.bare(pk, OWNER, true); }

    private static JSONObject privacy(JSONObject reel, Object value) throws Exception {
        reel.getJSONObject("user").put("is_private", value);
        return reel;
    }

    private static String page(String... numbers) throws Exception {
        JSONObject[] items = new JSONObject[numbers.length];
        for (int i = 0; i < items.length; i++) items[i] = item(numbers[i]);
        return signed(TestInstagramSeries.listed(TestInstagramSeries.reel(OWNER, "nasa", items)));
    }

    /** A page for a signed-in person holds a token where the one for a stranger holds nothing. */
    private static String signed(JSONObject data) throws Exception {
        return TestInstagramSeries.wrap(data).replace("</body>", "<script>x([\"DTSGInitialData\",[],{\"token\":\"t\"},258])</script></body>");
    }

    private static String record(String pk, String name, Object closed) throws Exception {
        JSONObject user = new JSONObject().put("pk", OWNER).put("username", name).put("is_private", closed);
        return new JSONObject().put("items", new JSONArray().put(item(pk).put("user", user))).put("num_results", 1).put("status", "ok").toString();
    }

    private static String profile(Object closed, Object latest) throws Exception {
        return TestInstagramSeries.wrap(new JSONObject().put("xig_user_by_username", new JSONObject().put("username", "nasa")
                .put("pk", OWNER).put("id", "17841401474538262").put("is_private", closed).put("latest_reel_media", latest)));
    }

    private static long now() { return System.currentTimeMillis() / 1000; }

    private static List<String> asked() {
        List<String> all = new ArrayList<>();
        for (Call call : Net.calls) all.add((call.getRequestProperty("Cookie") == null ? "" : "signed ") + call.address());
        return all;
    }

    /** Whatever happened, the session went to one host only, and nothing was followed blindly. */
    private static void faithful() {
        for (Call call : Net.calls) {
            check(!call.follows, "no automatic redirect");
            String cookie = call.getRequestProperty("Cookie");
            if (cookie == null) continue;
            check(call.address().startsWith("https://www.instagram.com/") && call.getURL().getHost().equals("www.instagram.com"),
                    "the session left Instagram: " + call.address());
            check(cookie.equals(SENT), "only the session is sent");
            check(call.getRequestProperty("User-Agent").equals(InstagramAccess.AGENT) && !InstagramAccess.AGENT.toLowerCase().contains("bot"), "agent");
        }
    }

    private static InstagramAccess.Outcome find(String page, boolean visible) throws Exception {
        InstagramAccess access = new InstagramAccess(JAR);
        JSONArray rows = access.find(page, null, visible, QUIET, ON);
        check((rows != null) == (access.outcome == InstagramAccess.Outcome.FOUND), "rows only when found");
        check(Net.calls.size() <= InstagramAccess.REQUESTS, "never more than three");
        faithful();
        return access.outcome;
    }

    private static void found() throws Exception {
        Net.fresh();
        Net.on(STORY, 200, page(OTHER, PK), "Set-Cookie", "sessionid=new; Path=/");
        InstagramAccess access = new InstagramAccess(JAR);
        check(access.open() && !access.off(), "open");
        JSONArray rows = access.find(STORY, OWNER, true, QUIET, ON);
        check(rows.length() == 2 && rows.getJSONObject(0).getString("url").contains(OTHER) && !rows.getJSONObject(0).getBoolean("visible")
                && rows.getJSONObject(1).getString("url").contains(PK) && rows.getJSONObject(1).getBoolean("visible"), "the story among the others");
        check(asked().equals(List.of("signed " + STORY)), "one request is enough");
        Call call = Net.calls.get(0);
        check("document".equals(call.getRequestProperty("Sec-Fetch-Dest")) && "navigate".equals(call.getRequestProperty("Sec-Fetch-Mode"))
                && call.getRequestProperty("Accept").startsWith("text/html") && "GET".equals(call.getRequestMethod())
                && call.getRequestProperty("X-CSRFToken") == null && !call.getUseCaches(), "as a document");
        faithful();
        // What Instagram answers never changes the session.
        access.find(STORY, OWNER, true, QUIET, ON);
        faithful();

        Net.fresh();
        Net.on(STORIES, 200, page(OTHER, PK));
        access = new InstagramAccess(JAR);
        check(access.find(STORIES, null, true, QUIET, ON).length() == 2 && Net.calls.size() == 1, "all the stories of a person");
        Net.fresh();
        Net.on(LIT, 200, signed(TestInstagramSeries.linked(privacy(TestInstagramSeries.lit(item(PK), item(OLD)), false).put("id", "highlight:" + HIGHLIGHT))));
        access = new InstagramAccess(JAR);
        check(access.find(LIT, null, false, QUIET, ON).length() == 2, "a highlight");
        access = new InstagramAccess(JAR);
        rows = access.find(LIT + "?story_media_id=" + OLD + "_" + OWNER, null, false, QUIET, ON);
        check(rows.length() == 2 && !rows.getJSONObject(0).getBoolean("visible") && rows.getJSONObject(1).getBoolean("visible"), "one of a highlight");
        check(asked().equals(List.of("signed " + LIT, "signed " + LIT)), "the page of the highlight");

        // The record has an address of its own. It is asked when the page did not help.
        for (String first : new String[]{EMPTY, page(OTHER), signed(TestInstagramSeries.listed()), "", "{\"status\":\"ok\"}"}) {
            Net.fresh();
            Net.on(STORY, 200, first);
            Net.on(info(PK), 200, record(PK, "nasa", false));
            check(find(STORY, false) == InstagramAccess.Outcome.FOUND, "by number");
            // The page of the first answer that lists the others is enough. Without it, one more request.
            check(asked().equals(List.of("signed " + STORY, "signed " + info(PK), "signed " + around(OWNER))), "page, then number, then the others");
        }
        call = Net.calls.get(1);
        check("tok-EN_9".equals(call.getRequestProperty("X-CSRFToken")) && "936619743392459".equals(call.getRequestProperty("X-IG-App-ID"))
                && "cors".equals(call.getRequestProperty("Sec-Fetch-Mode")) && "GET".equals(call.getRequestMethod()), "as the page asks");
        Net.fresh();
        Net.on(LIT, 200, EMPTY);
        Net.on(info(PK), 200, "for (;;);" + record(PK, "nasa", false));
        Net.on(around("highlight%3A" + HIGHLIGHT), 200, answer(TestInstagramSeries.lit(item(PK), item(OLD)).put("id", "highlight:" + HIGHLIGHT)));
        check(find(LIT + "?story_media_id=" + PK, false) == InstagramAccess.Outcome.FOUND, "a highlight by number");
        // An answer about something else is not an answer.
        for (String other : new String[]{record(OTHER, "nasa", false), record(PK, "esa", false), "{\"items\":[]}", "{\"items\":[null,1,{}]}",
                "{\"items\":{}}", "[]", "null", "{", "[".repeat(5000), new JSONObject().put("items", new JSONArray().put(item(PK))).toString()}) {
            Net.fresh();
            Net.on(STORY, 200, EMPTY);
            Net.on(info(PK), 200, other);
            check(find(STORY, true) == InstagramAccess.Outcome.UNKNOWN, "not this story");
        }
        // Packed, as Instagram sends it.
        Net.fresh();
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (GZIPOutputStream zip = new GZIPOutputStream(packed)) { zip.write(page(PK).getBytes(StandardCharsets.UTF_8)); }
        Net.on(STORY, 200, "", "Content-Encoding", "gzip").body = packed.toByteArray();
        check(find(STORY, true) == InstagramAccess.Outcome.FOUND && "gzip".equals(Net.calls.get(0).getRequestProperty("Accept-Encoding")), "gzip");
    }

    private static void refused() throws Exception {
        Object[][] pages = {
                {InstagramAccess.Outcome.ENDED, 302, "", "https://www.instagram.com/accounts/login/?next=/stories/nasa/"},
                {InstagramAccess.Outcome.ENDED, 302, "", "/accounts/login/"},
                {InstagramAccess.Outcome.ENDED, 200, STRANGER, null},
                {InstagramAccess.Outcome.ENDED, 403, "{\"message\":\"login_required\",\"status\":\"fail\"}", null},
                {InstagramAccess.Outcome.ENDED, 200, "{\"errors\":[{\"message\":\"Unauthorized logged out query.\",\"code\":1675002}]}", null},
                {InstagramAccess.Outcome.CHECK, 302, "", "/challenge/?next=/stories/nasa/"},
                {InstagramAccess.Outcome.CHECK, 302, "", "https://www.instagram.com/challenge/AXH/x/"},
                {InstagramAccess.Outcome.CHECK, 302, "", "/auth_platform/codeentry/?a=1"},
                {InstagramAccess.Outcome.CHECK, 302, "", "/accounts/suspended/"},
                {InstagramAccess.Outcome.CHECK, 400, "{\"message\":\"checkpoint_required\",\"checkpoint_url\":\"/x\"}", null},
                {InstagramAccess.Outcome.CHECK, 200, "<html><script>{\"name\":\"ChallengePage\"}</script></html>", null},
                {InstagramAccess.Outcome.WAIT, 429, "", null},
                {InstagramAccess.Outcome.WAIT, 302, "", "/"},
                {InstagramAccess.Outcome.WAIT, 302, "", "https://www.instagram.com"},
                {InstagramAccess.Outcome.WAIT, 401, "{\"message\":\"Please wait a few minutes before you try again.\",\"require_login\":true,\"status\":\"fail\"}", null},
                {InstagramAccess.Outcome.WAIT, 401, "{\"message\":\"Attendi qualche minuto.\",\"status\":\"fail\"}", null},
                {InstagramAccess.Outcome.WAIT, 400, "{\"message\":\"feedback_required\",\"spam\":true}", null}};
        for (Object[] page : pages) {
            Net.fresh();
            Reply reply = Net.on(STORY, (Integer) page[1], (String) page[2]);
            if (page[3] != null) reply.headers.put("Location", (String) page[3]);
            Net.on(info(PK), 200, record(PK, "nasa", false));
            check(find(STORY, true) == page[0], "page " + page[1] + " " + page[2] + page[3]);
            check(Net.calls.size() == 1, "a refusal is the end");
            // A session at rest answers without a request, whoever asks. A session that ended needs no rest.
            boolean rests = page[0] != InstagramAccess.Outcome.ENDED;
            check(InstagramAccess.resting() == rests, "rest");
            if (!rests) continue;
            check(find(HOME + "stories/esa/" + OTHER + "/", true) == InstagramAccess.Outcome.WAIT && Net.calls.size() == 1, "nothing more is sent");
            InstagramAccess.rest(0);
            check(!InstagramAccess.resting(), "the rest ends");
        }
        Net.fresh();
        Net.on(STORY, 200, page(PK), "Retry-After", "60");
        check(find(STORY, true) == InstagramAccess.Outcome.WAIT && InstagramAccess.resting(), "asked to wait");
        // The same refusals can come from the second address.
        for (Object[] page : pages) {
            if (((String) page[2]).startsWith("<html>")) continue;
            Net.fresh();
            Net.on(STORY, 200, EMPTY);
            Reply reply = Net.on(info(PK), (Integer) page[1], (String) page[2]);
            if (page[3] != null) reply.headers.put("Location", (String) page[3]);
            check(find(STORY, true) == page[0] && Net.calls.size() == 2, "number " + page[1] + " " + page[2] + page[3]);
        }

        // Expired, removed or not for this account.
        for (Object[] gone : new Object[][]{{200, signed(TestInstagramSeries.listed()), null}, {302, "", "/nasa/"}, {404, "", null},
                {200, signed(TestInstagramSeries.linked()), null}}) for (Object[] second : new Object[][]{{404, ""},
                {400, "{\"message\":\"Media not found or unavailable\",\"status\":\"fail\"}"}, {400, "{\"message\":\"Not authorized to view user\"}"}}) {
            Net.fresh();
            Reply reply = Net.on(STORY, (Integer) gone[0], (String) gone[1]);
            if (gone[2] != null) reply.headers.put("Location", (String) gone[2]);
            Net.on(info(PK), (Integer) second[0], (String) second[1]);
            check(find(STORY, true) == InstagramAccess.Outcome.ABSENT && Net.calls.size() == ("".equals(gone[1]) ? 3 : 2)
                    && !InstagramAccess.resting(), "not there");
        }
        Net.fresh();
        Net.on(STORIES, 200, signed(TestInstagramSeries.listed()));
        check(find(STORIES, true) == InstagramAccess.Outcome.ABSENT && Net.calls.size() == 1, "nothing live");
        for (Object[] odd : new Object[][]{{200, EMPTY}, {500, "oops"}, {200, ""}, {403, "{\"status_code\":\"403\",\"status\":\"fail\"}"}, {200, "<html>" + "x".repeat(100)}}) {
            Net.fresh();
            Net.on(STORY, (Integer) odd[0], (String) odd[1]);
            Net.on(info(PK), (Integer) odd[0], (String) odd[1]);
            check(find(STORY, true) == InstagramAccess.Outcome.UNKNOWN, "not understood");
        }
        Net.fresh();
        JSONObject muted = item(PK).put("copyright_blocked", true);
        Net.on(STORY, 200, signed(TestInstagramSeries.listed(TestInstagramSeries.reel(OWNER, "nasa", muted))));
        Net.on(info(PK), 200, record(PK, "nasa", false));
        Download.Problem[] cause = {Download.Problem.NONE};
        JSONArray rows = new InstagramAccess(JAR).find(STORY, null, true, new InstagramLookup.Notes() {
            public void cause(Download.Problem problem) { cause[0] = problem; }
        }, ON);
        check(rows == null && cause[0] == Download.Problem.RIGHTS && Net.calls.size() == 1, "a restriction is not tried another way");
    }

    private static JSONArray rows(String page, boolean visible) throws Exception {
        JSONArray rows = new InstagramAccess(JAR).find(page, null, visible, QUIET, ON);
        check(Net.calls.size() <= InstagramAccess.REQUESTS, "never more than three");
        faithful();
        return rows;
    }

    /** The places that hold a file, with the story of the link between brackets. */
    private static String shape(JSONArray rows) throws Exception {
        StringBuilder shape = new StringBuilder();
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String mark = row.optBoolean("unavailable") ? "-" : row.getString("kind").substring(0, 1);
            check(row.getInt("index") == i + 1 && !row.getString("story").isEmpty() && row.getLong("taken") > 0, "place, number and time");
            shape.append(row.getBoolean("visible") ? "[" + mark + "]" : mark);
        }
        return shape.toString();
    }

    /** One link shows everything that person has online. */
    private static void around() throws Exception {
        JSONObject wanted = item(PK), other = item(OTHER), photo = TestInstagramSeries.bare(OLD, OWNER, false);
        Net.fresh();
        Net.on(STORY, 200, signed(TestInstagramSeries.listed(TestInstagramSeries.reel(OWNER, "nasa", photo, wanted, other))));
        check(shape(rows(STORY, true)).equals("i[v]v") && Net.calls.size() == 1, "one request for all of them");
        // What cannot be saved leaves a hole beside the story, and never takes it away.
        for (JSONObject odd : new JSONObject[]{item(OTHER).put("audience", "besties"), item(OTHER).put("audience", "fan_club"),
                item(OTHER).put("copyright_blocked", true), item(OTHER).put("can_download", false), item(OTHER).put("video_versions", JSONObject.NULL)}) {
            Net.fresh();
            Net.on(STORY, 200, signed(TestInstagramSeries.listed(TestInstagramSeries.reel(OWNER, "nasa", wanted, odd))));
            check(shape(rows(STORY, true)).equals("[v]-") && Net.calls.size() == 1, "a neighbour that stays out");
        }
        for (JSONObject odd : new JSONObject[]{TestInstagramSeries.bare(OTHER, "999", true), new JSONObject()}) {
            Net.fresh();
            Net.on(STORY, 200, signed(TestInstagramSeries.listed(TestInstagramSeries.reel(OWNER, "nasa", wanted, odd))));
            check(shape(rows(STORY, true)).equals("[v]") && Net.calls.size() == 1, "a series that is not sure");
        }
        // Part of the list is still something to choose from, but not when all of it was asked for.
        Net.fresh();
        JSONObject part = TestInstagramSeries.reel(OWNER, "nasa", wanted, other).put("media_count", 9).put("has_more", true);
        Net.on(STORY, 200, signed(TestInstagramSeries.listed(part)));
        Net.on(STORIES, 200, signed(TestInstagramSeries.listed(part)));
        check(shape(rows(STORY, true)).equals("[v]v") && rows(STORIES, true) == null, "a part");
        // Nobody said that the profile is public: then the number does, for all of them.
        Net.fresh();
        Net.on(STORY, 200, page(OTHER, PK));
        Net.on(info(PK), 200, record(PK, "nasa", false));
        check(shape(rows(STORY, false)).equals("v[v]") && Net.calls.size() == 2, "public by number");
        Net.fresh();
        Net.on(STORY, 200, page(OTHER, PK));
        Net.on(info(PK), 200, record(PK, "nasa", true));
        check(rows(STORY, false) == null && Net.calls.size() == 2, "private by number");
        // Found by its number only: the others have an address too, and it can fail without harm.
        Net.fresh();
        Net.on(STORY, 200, EMPTY);
        Net.on(info(PK), 200, record(PK, "nasa", false));
        Net.on(around(OWNER), 200, answer(TestInstagramSeries.reel(OWNER, "nasa", photo, wanted)));
        check(shape(rows(STORY, true)).equals("i[v]") && Net.calls.size() == 3, "the others by the number of the person");
        for (Object[] odd : new Object[][]{{404, "", false}, {200, "", false}, {200, "{", false}, {200, answer(TestInstagramSeries.reel(OWNER, "nasa", other)), false},
                {200, answer(privacy(TestInstagramSeries.reel(OWNER, "nasa", wanted, other), true)), false}, {429, "", true},
                {400, "{\"message\":\"checkpoint_required\"}", true}}) {
            Net.fresh();
            Net.on(STORY, 200, EMPTY);
            Net.on(info(PK), 200, record(PK, "nasa", false));
            Net.on(around(OWNER), (Integer) odd[0], (String) odd[1]);
            check(shape(rows(STORY, true)).equals("[v]") && InstagramAccess.resting() == (Boolean) odd[2], "the story stays " + odd[1]);
        }
        Net.fresh();
        Net.on(STORY, 200, EMPTY);
        Net.on(info(PK), 200, record(PK, "nasa", false));
        Net.on(around(OWNER), 200, "").error = new SocketTimeoutException();
        check(shape(rows(STORY, true)).equals("[v]"), "the network went away afterwards");

        // The story of the link is gone. Nothing is marked, so that somebody chooses.
        Net.fresh();
        Net.on(STORY, 200, page(OTHER));
        check(shape(rows(STORY, true)).equals("v") && Net.calls.size() == 2, "what is left");
        Net.fresh();
        Net.on(STORY, 200, page(OTHER));
        check(rows(STORY, false) == null, "what is left of somebody who may be private");
        Net.fresh();
        Net.on(STORY, 200, signed(TestInstagramSeries.listed(privacy(TestInstagramSeries.reel(OWNER, "nasa", other), true))));
        check(rows(STORY, true) == null, "what is left of somebody who is private");
        Net.fresh();
        Net.to(STORY, "/nasa/");
        Net.on(STORIES, 200, page(OTHER));
        check(rows(STORY, true).length() == 1 && Net.calls.size() == 3, "led to the profile");
        // One that cannot be saved takes nothing away from the others, and is not the reason why the story is gone.
        for (JSONObject odd : new JSONObject[]{item(PK2).put("copyright_blocked", true), item(PK2).put("audience", "besties"), item(PK2).put("can_download", false)}) {
            Net.fresh();
            Net.to(STORY, "/nasa/");
            Net.on(STORIES, 200, signed(TestInstagramSeries.listed(TestInstagramSeries.reel(OWNER, "nasa", item(OTHER), odd))));
            Download.Problem[] cause = {Download.Problem.NONE};
            JSONArray some = new InstagramAccess(JAR).find(STORY, null, true, new InstagramLookup.Notes() {
                public void cause(Download.Problem problem) { cause[0] = problem; }
            }, ON);
            check(shape(some).equals("v-") && cause[0] == Download.Problem.NONE && Net.calls.size() <= InstagramAccess.REQUESTS, "led to the profile, one stays out");
        }
        Net.fresh();
        Net.to(STORY, "/nasa/");
        Net.on(STORIES, 200, signed(TestInstagramSeries.listed(privacy(TestInstagramSeries.reel(OWNER, "nasa", item(OTHER)), true))));
        check(rows(STORY, true) == null, "led to the profile of somebody who is private");
        Net.fresh();
        Net.to(STORY, "/nasa/");
        Net.on(STORIES, 429, "");
        check(rows(STORY, true) == null && InstagramAccess.resting(), "asked to wait after the profile");

        Album album = Album.of(series(photo, wanted, other), "Instagram", STORY, PublicPost.AGENT, true, null);
        check(album.safe && album.linked == 2 && !album.gone && album.slides.get(1).selected && !album.slides.get(0).selected
                && album.ids().equals(List.of(OLD, PK, OTHER)) && album.slides.get(1).taken == 1798570000000L, "album");
        check(Request.next(album, true) == Download.State.CHOOSE && Request.next(album, false) == Download.State.SAVING, "asks when wanted");
        Request request = new Request();
        request.pickAll(album);
        check(request.picks.equals(new java.util.TreeSet<>(List.of(2))), "without a question only the one of the link");
        // Between the choice and the end one story expired and another was published.
        String kinds = album.kinds();
        Album later = Album.of(series(wanted, other, item(made(1))), "Instagram", STORY, PublicPost.AGENT, true, null);
        later.settle(album.ids());
        check(later.slides.size() == 3 && later.linked == 2 && later.slides.get(0).unavailable && later.slides.get(1).id.equals(PK)
                && later.slides.get(2).id.equals(OTHER) && later.slides.get(2).index == 3 && later.kinds().equals("-vv") && kinds.equals("pvv"), "the places stay");
        // Nobody has chosen yet: what was read before is forgotten, and the new list is shown as it is.
        String key = "story:nasa:" + PK;
        request = new Request();
        request.place(Album.of(series(photo, wanted, other), "Instagram", STORY, PublicPost.AGENT, true, null), key);
        request.kinds = "pvv";
        Album fresh = Album.of(series(wanted, other, item(LAST)), "Instagram", STORY, PublicPost.AGENT, true, null);
        request.place(fresh, key);
        check(fresh.kinds().equals("vvv") && request.ids.equals(fresh.ids()) && request.same(key, "vvv") && fresh.linked == 1, "a new list before the choice");
        // From the choice on the places are fixed, however often it is read.
        request.kinds = "vvv";
        request.picks = new java.util.TreeSet<>(List.of(2, 3));
        Album evening = Album.of(series(photo, other, item(LAST)), "Instagram", STORY, PublicPost.AGENT, true, null);
        request.place(evening, key);
        check(evening.kinds().equals("-vv") && request.ids.equals(fresh.ids()) && request.same(key, "-vv") && evening.slides.get(1).id.equals(OTHER), "the same places after it");
        JSONArray left = InstagramSeries.around(page(OTHER, OLD), "story:nasa:" + PK, null, true, null);
        album = Album.of(left, "Instagram", STORY, PublicPost.AGENT, true, null);
        check(album.gone && album.linked == 0 && !album.safe && Request.next(album, false) == Download.State.CHOOSE, "a guess is never saved");
        // Chosen with an older Riva, which only knew the story of the link. That one is gone, and no other takes its place.
        Request old = new Request();
        old.kinds = "v";
        old.picks = new java.util.TreeSet<>(List.of(1));
        album = Album.of(InstagramSeries.around(page(OTHER), key, null, true, null), "Instagram", STORY, PublicPost.AGENT, true, null);
        old.place(album, key);
        check(old.same(key, album.kinds()) && album.slides.size() == 1 && album.slides.get(0).unavailable && old.ids.equals(List.of(PK)), "gone since an older Riva");
        old.ids = new ArrayList<>();
        album = Album.of(series(photo, wanted, other), "Instagram", STORY, PublicPost.AGENT, true, null);
        old.place(album, key);
        check(album.slides.size() == 1 && album.slides.get(0).id.equals(PK) && !album.slides.get(0).unavailable, "still there since an older Riva");
        album = Album.of(series(photo, wanted), "Instagram", STORIES, PublicPost.AGENT, true, null);
        check(album.linked == 0 && !album.gone, "a link to all of them names none");
    }

    private static JSONArray series(JSONObject... items) throws Exception {
        String key = "story:nasa:" + PK, page = signed(TestInstagramSeries.listed(TestInstagramSeries.reel(OWNER, "nasa", items)));
        return InstagramSeries.around(page, key, null, true, InstagramSeries.parse(page, key));
    }

    private static void privacy() throws Exception {
        JSONObject reel = TestInstagramSeries.reel(OWNER, "nasa", item(PK));
        Net.fresh();
        Net.on(STORY, 200, signed(TestInstagramSeries.listed(privacy(reel, true))));
        Net.on(info(PK), 200, record(PK, "nasa", false));
        check(find(STORY, false) == InstagramAccess.Outcome.PRIVATE && Net.calls.size() == 1, "private");
        Net.fresh();
        Net.on(STORY, 200, signed(TestInstagramSeries.listed(privacy(reel, true))));
        check(find(STORY, true) == InstagramAccess.Outcome.PRIVATE, "private since a moment ago");
        Net.fresh();
        Net.on(STORY, 200, signed(TestInstagramSeries.listed(privacy(reel, false))));
        check(find(STORY, false) == InstagramAccess.Outcome.FOUND, "the answer says public");
        // The story page also describes the person outside the reel.
        Net.fresh();
        reel.getJSONObject("user").remove("is_private");
        JSONObject both = TestInstagramSeries.listed(reel).put("person", new JSONObject().put("username", "nasa").put("is_private", false));
        Net.on(STORY, 200, signed(both));
        check(find(STORY, false) == InstagramAccess.Outcome.FOUND, "said elsewhere in the page");
        // Nobody says. The number may.
        for (Object[] told : new Object[][]{{false, InstagramAccess.Outcome.FOUND}, {true, InstagramAccess.Outcome.PRIVATE}, {null, InstagramAccess.Outcome.PRIVATE}}) {
            Net.fresh();
            Net.on(STORY, 200, page(PK));
            Net.on(info(PK), 200, record(PK, "nasa", told[0]));
            check(find(STORY, false) == told[1] && Net.calls.size() == 2, "privacy by number " + told[0]);
        }
        Net.fresh();
        Net.on(STORY, 200, page(PK));
        check(find(STORY, false) == InstagramAccess.Outcome.PRIVATE, "never said");
        Net.fresh();
        Net.on(STORIES, 200, page(PK));
        check(find(STORIES, false) == InstagramAccess.Outcome.PRIVATE && Net.calls.size() == 2, "never said about a series");
    }

    private static void places() throws Exception {
        // Wherever Instagram points, the session stays where it is.
        for (String target : new String[]{"https://evil.example/stories/nasa/" + PK + "/", "https://i.instagram.com/stories/nasa/" + PK + "/",
                "https://instagram.com/stories/nasa/" + PK + "/", "http://www.instagram.com/stories/nasa/" + PK + "/?a=1", "//evil.example/stories/nasa/",
                "https://www.instagram.com@evil.example/stories/nasa/", "https://www.instagram.com.evil.example/stories/nasa/", "https://l.instagram.com/?u=x",
                "https://www.instagram.com:8443/stories/nasa/", "javascript:alert(1)", "", "https://www.facebook.com/challenge/", "\\evil", "https://[",
                HOME + "stories/esa/" + PK + "/", HOME + "stories/nasa/" + OTHER + "/", HOME + "p/ABC/", LIT, STORY}) {
            Net.fresh();
            Net.to(STORY, target);
            find(STORY, true);
            for (Call call : Net.calls) check(call.address().startsWith(STORY) || List.of(info(PK), STORIES).contains(call.address()), "followed " + target);
        }
        // Three in all: the page, the wider page it leads to, the number.
        Net.fresh();
        Net.to(STORY, STORIES);
        Net.on(STORIES, 200, page(OTHER));
        Net.on(info(PK), 200, record(PK, "nasa", false));
        InstagramAccess access = new InstagramAccess(JAR);
        check(access.find(STORY, null, true, QUIET, ON).length() == 1, "third request");
        check(asked().equals(List.of("signed " + STORY, "signed " + STORIES, "signed " + info(PK))), "in this order");
        try { access.find(STORY, null, true, QUIET, ON); check(false, "a fourth"); }
        catch (SocketTimeoutException over) { check(Net.calls.size() == 3 && over.getMessage() == null, "no fourth request"); }
        Net.fresh();
        Net.to(STORY, STORIES);
        Net.to(STORIES, STORY);
        check(find(STORY, true) != InstagramAccess.Outcome.FOUND && Net.calls.size() == 3, "a circle ends");

        // Cookies that are not a session, or that would write a header of their own.
        for (String none : new String[]{null, "", ";", "sessionid", "sessionid=", "sessionid=;", "sessionid=\"\"", "sessionid=a b", "sessionid=a\r\nX: y",
                "sessionid=a\u00e8", "csrftoken=x; ds_user_id=42", "xsessionid=1", "SESSIONID=1", "sessionid=" + "a".repeat(5000)}) {
            Net.fresh();
            Net.on(STORY, 200, page(PK));
            access = new InstagramAccess(none);
            check(!access.open() && access.find(STORY, null, true, QUIET, ON) == null && access.outcome == InstagramAccess.Outcome.ENDED
                    && Net.calls.isEmpty(), "no session");
        }
        Net.fresh();
        Net.on(STORY, 200, page(PK));
        new InstagramAccess("sessionid=abc; csrftoken=a\nb; ds_user_id=1; sessionid=second").find(STORY, null, true, QUIET, ON);
        check("sessionid=abc; ds_user_id=1".equals(Net.calls.get(0).getRequestProperty("Cookie")), "bad pairs are left out");
        for (String page : new String[]{HOME + "p/ABC/", PROFILE, Links.TT + "@a/video/7466527368044088619", "https://evil.example/stories/nasa/1/", null, ""}) {
            Net.fresh();
            access = new InstagramAccess(JAR);
            check(access.find(page, null, true, QUIET, ON) == null && Net.calls.isEmpty(), "only stories");
        }
    }

    private static void limits() throws Exception {
        // Too large as sent, too large as announced, too large once unpacked, broken, and packed in another way.
        Net.fresh();
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (GZIPOutputStream zip = new GZIPOutputStream(packed)) {
            zip.write(page(PK).getBytes(StandardCharsets.UTF_8));
            byte[] blank = new byte[1024 * 1024];
            java.util.Arrays.fill(blank, (byte) ' ');
            for (int i = 0; i < 9; i++) zip.write(blank);
        }
        Net.on(info(PK), 200, EMPTY);
        Net.on(STORY, 200, "", "Content-Encoding", "gzip").body = packed.toByteArray();
        check(packed.size() < 100_000 && find(STORY, true) == InstagramAccess.Outcome.UNKNOWN, "unpacked size");
        Net.fresh();
        Net.on(info(PK), 200, EMPTY);
        Net.on(STORY, 200, page(PK), "Content-Length", String.valueOf(9L * 1024 * 1024));
        check(find(STORY, true) == InstagramAccess.Outcome.UNKNOWN, "announced size");
        Net.fresh();
        Net.on(info(PK), 200, EMPTY);
        Net.on(STORY, 200, page(PK) + " ".repeat(9 * 1024 * 1024));
        check(find(STORY, true) == InstagramAccess.Outcome.UNKNOWN, "sent size");
        Net.fresh();
        Net.on(info(PK), 200, EMPTY);
        Net.on(STORY, 200, page(PK), "Content-Encoding", "br");
        check(find(STORY, true) == InstagramAccess.Outcome.UNKNOWN, "unknown packing");
        Net.fresh();
        Net.on(info(PK), 200, EMPTY);
        Net.on(STORY, 200, page(PK), "Content-Encoding", "gzip");
        try { find(STORY, true); check(false, "broken"); } catch (IOException expected) { check(Net.calls.size() == 1, "broken packing"); }

        // Nothing is tried again from here, and no message says where or with what.
        for (IOException error : new IOException[]{new SocketTimeoutException(), new UnknownHostException("www.instagram.com")}) {
            Net.fresh();
            Net.on(STORY, 200, "").error = error;
            InstagramAccess access = new InstagramAccess(JAR);
            try { access.find(STORY, null, true, QUIET, ON); check(false, "network"); }
            catch (IOException failed) { check(failed == error && Net.calls.size() == 1 && !InstagramAccess.resting(), "one try"); }
            check(!access.toString().contains("sEcReT"), "nothing to print");
        }

        // Cancelled before, during and between two requests.
        Net.fresh();
        try { new InstagramAccess(JAR).find(STORY, null, true, QUIET, () -> true); check(false, "cancelled"); }
        catch (InterruptedIOException stopped) { check(Net.calls.isEmpty(), "nothing is sent"); }
        boolean[] stop = {false};
        Net.on(STORY, 200, page(OTHER)).meanwhile = () -> stop[0] = true;
        Net.on(info(PK), 200, record(PK, "nasa", false));
        try { new InstagramAccess(JAR).find(STORY, null, true, QUIET, () -> stop[0]); check(false, "cancelled"); }
        catch (InterruptedIOException stopped) { check(Net.calls.size() == 1, "nothing more is sent"); }
        // A cancelled reading leaves the session usable for the next one.
        InstagramAccess again = new InstagramAccess(JAR);
        again.cancel();
        check(again.find(STORY, null, true, QUIET, ON) != null, "used again");

        // Many shares at once: one request at a time, and the first refusal is enough for all.
        Net.fresh();
        Net.most = 0;
        for (int i = 0; i < 6; i++) Net.on(HOME + "stories/user" + i + "/" + PK + "/", 429, "").meanwhile = () -> {
            try { Thread.sleep(40); } catch (InterruptedException ignored) {}
        };
        InstagramAccess.Outcome[] all = new InstagramAccess.Outcome[6];
        Thread[] threads = new Thread[6];
        for (int i = 0; i < 6; i++) {
            int at = i;
            (threads[i] = new Thread(() -> {
                InstagramAccess access = new InstagramAccess(JAR);
                try { access.find(HOME + "stories/user" + at + "/" + PK + "/", null, true, QUIET, ON); }
                catch (IOException impossible) { return; }
                all[at] = access.outcome;
            })).start();
        }
        for (Thread thread : threads) thread.join();
        for (InstagramAccess.Outcome outcome : all) check(outcome == InstagramAccess.Outcome.WAIT, "every share is told to wait");
        check(Net.calls.size() == 1 && Net.most == 1, "one request for all of them");
        Net.fresh();
        Net.most = 0;
        for (int i = 0; i < 4; i++) {
            Net.on(HOME + "stories/nasa/" + (i + 1) + "/", 200, page(String.valueOf(i + 1))).meanwhile = () -> {
                try { Thread.sleep(20); } catch (InterruptedException ignored) {}
            };
            int at = i;
            (threads[i] = new Thread(() -> {
                InstagramAccess access = new InstagramAccess(JAR);
                try { access.find(HOME + "stories/nasa/" + (at + 1) + "/", null, true, QUIET, ON); }
                catch (IOException impossible) { return; }
                all[at] = access.outcome;
            })).start();
        }
        for (int i = 0; i < 4; i++) { threads[i].join(); check(all[i] == InstagramAccess.Outcome.FOUND, "each has its turn"); }
        check(Net.most == 1, "one at a time");
    }

    private static class Phone extends ContextWrapper {
        static Boolean allowed;
        static long pause;
        Phone() { super(null); }
        @Override public Context getApplicationContext() { return this; }
        @Override public SharedPreferences getSharedPreferences(String name, int mode) {
            check("riva".equals(name), "preferences");
            return (SharedPreferences) Proxy.newProxyInstance(TestInstagramAccess.class.getClassLoader(), new Class<?>[]{SharedPreferences.class},
                    (proxy, method, args) -> {
                        if ("edit".equals(method.getName())) return editor();
                        if ("getLong".equals(method.getName()) && "igPause".equals(args[0])) return pause;
                        check("igSession".equals(args[0]), "only this one");
                        return "contains".equals(method.getName()) ? allowed != null : allowed == null ? args[1] : allowed;
                    });
        }
        private static SharedPreferences.Editor editor() {
            return (SharedPreferences.Editor) Proxy.newProxyInstance(TestInstagramAccess.class.getClassLoader(),
                    new Class<?>[]{SharedPreferences.Editor.class}, (proxy, method, args) -> {
                        if ("putBoolean".equals(method.getName()) && "igSession".equals(args[0])) allowed = (Boolean) args[1];
                        if ("putLong".equals(method.getName()) && "igPause".equals(args[0])) pause = (Long) args[1];
                        return "apply".equals(method.getName()) ? null : proxy;
                    });
        }
    }

    private static InstagramAccess phone(Boolean allowed) throws Exception {
        Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        Phone.allowed = allowed;
        return InstagramAccess.of((Context) unsafe.getType().getMethod("allocateInstance", Class.class).invoke(unsafe.get(null), Phone.class));
    }

    private static PublicPost lookup(String link, String cookies, boolean found) throws Exception {
        PublicPost post = new PublicPost(link);
        if (cookies != null) post.access = new InstagramAccess(cookies);
        JSONArray rows = post.resolve();
        check((rows != null) == found && found == (post.problem == Download.Problem.NONE), "lookup " + post.problem + " " + post.need);
        check(post.needsAccess == (post.problem == Download.Problem.LOGIN), "needs an account");
        int signed = 0;
        for (Call call : Net.calls) if (call.getRequestProperty("Cookie") != null) signed++;
            else check(PublicPost.AGENT.equals(call.getRequestProperty("User-Agent")), "without a session Riva says who it is");
        check(signed <= 3, "signed requests");
        faithful();
        return post;
    }

    private static void ends(String link, String cookies, Download.Problem problem, PublicPost.Story need) throws Exception {
        PublicPost post = lookup(link, cookies, false);
        check(post.problem == problem && post.need == need, link + ": " + post.problem + ", " + post.need);
    }

    private static final String LOGIN_PAGE = Stranger.story("nasa", OWNER);

    private static void lookups() throws Exception {
        // Media in the public page: nothing else is asked, and no session is touched.
        Net.fresh();
        Net.on(STORY, 200, page(PK, OTHER));
        PublicPost post = lookup(STORY, JAR, true);
        check(asked().equals(List.of(STORY)) && post.need == PublicPost.Story.NONE && "nasa".equals(post.author), "public page");

        // The usual way: a page without stories, a public profile, the session.
        Net.fresh();
        Net.on(STORY, 200, LOGIN_PAGE);
        Net.on(STORY, 200, page(PK, OTHER));
        Net.on(PROFILE, 200, profile(false, now()));
        lookup(STORY, JAR, true);
        check(asked().equals(List.of(STORY, PROFILE, "signed " + STORY)), "three pages " + asked());

        // Without a session.
        Net.fresh();
        Net.on(STORY, 200, LOGIN_PAGE);
        Net.on(PROFILE, 200, profile(false, now()));
        ends(STORY, null, Download.Problem.LOGIN, PublicPost.Story.SIGN_IN);
        ends(STORY, "csrftoken=x", Download.Problem.LOGIN, PublicPost.Story.SIGN_IN);
        post = new PublicPost(STORY);
        post.access = phone(false);
        check(post.access.off() && !post.access.open() && post.resolve() == null && post.need == PublicPost.Story.OFF
                && post.problem == Download.Problem.LOGIN, "turned off in the settings");
        // Here the WebView of the phone is missing: it is the same as not being signed in.
        post = new PublicPost(STORY);
        post.access = phone(null);
        check(!post.access.off() && !post.access.open() && post.resolve() == null && post.need == PublicPost.Story.SIGN_IN, "no WebView");
        check(!post.access.untold() && !new InstagramAccess(JAR).untold(), "nothing to explain without a session");
        post.access.allow(false);
        check(post.access.off(), "the switch");
        post.access.allow(true);
        check(!post.access.off(), "and back");
        // Another person's story is told apart by its time, only to choose the words.
        String old = STORIES + OLD + "/";
        Net.on(old, 200, LOGIN_PAGE);
        ends(old, null, Download.Problem.GONE, PublicPost.Story.EXPIRED);
        Net.on(STORIES, 200, LOGIN_PAGE);
        ends(STORIES, null, Download.Problem.LOGIN, PublicPost.Story.SIGN_IN);
        Net.replies.remove(PROFILE);
        Net.on(PROFILE, 200, profile(false, 0));
        ends(STORIES, null, Download.Problem.GONE, PublicPost.Story.EXPIRED);
        String endless = STORIES + "9".repeat(23) + "/";
        Net.on(endless, 200, LOGIN_PAGE);
        ends(endless, null, Download.Problem.GONE, PublicPost.Story.EXPIRED);
        // The time never replaces the attempt.
        Net.fresh();
        Net.on(old, 200, LOGIN_PAGE);
        Net.on(old, 200, page(OLD));
        Net.on(PROFILE, 200, profile(false, 0));
        lookup(old, JAR, true);

        // A private profile stops there, whatever the session could see.
        Net.fresh();
        Net.on(STORY, 200, LOGIN_PAGE);
        Net.on(PROFILE, 200, profile(true, now()));
        ends(STORY, JAR, Download.Problem.PRIVATE, PublicPost.Story.PRIVATE);
        ends(STORY, null, Download.Problem.PRIVATE, PublicPost.Story.PRIVATE);
        check(String.join(" ", asked()).indexOf("signed") < 0, "no signed request for a private profile");
        // A profile that does not say so is private until an answer says otherwise.
        for (String unknown : new String[]{EMPTY, profile(null, now()), ""}) {
            Net.fresh();
            Net.on(STORY, 200, LOGIN_PAGE);
            Net.on(STORY, 200, page(PK));
            Net.on(PROFILE, 200, unknown);
            Net.on(info(PK), 200, record(PK, "nasa", null));
            ends(STORY, JAR, Download.Problem.PRIVATE, PublicPost.Story.PRIVATE);
            Net.replies.remove(info(PK));
            Net.on(info(PK), 200, record(PK, "nasa", false));
            lookup(STORY, JAR, true);
        }

        Object[][] ends = {{"/accounts/login/", Download.Problem.LOGIN, PublicPost.Story.ENDED}, {"/challenge/", Download.Problem.LOGIN, PublicPost.Story.CHECK},
                {"/", Download.Problem.WAIT, PublicPost.Story.WAIT}, {"/nasa/", Download.Problem.GONE, PublicPost.Story.HIDDEN}};
        for (Object[] end : ends) {
            Net.fresh();
            Net.on(STORY, 200, LOGIN_PAGE);
            Net.to(STORY, (String) end[0]);
            Net.on(PROFILE, 200, profile(false, now()));
            ends(STORY, JAR, (Download.Problem) end[1], (PublicPost.Story) end[2]);
        }
        Net.fresh();
        Net.on(old, 200, LOGIN_PAGE);
        Net.to(old, "/nasa/");
        Net.on(PROFILE, 200, profile(false, 0));
        ends(old, JAR, Download.Problem.GONE, PublicPost.Story.EXPIRED);
        Net.fresh();
        Net.on(STORY, 200, LOGIN_PAGE);
        Net.on(STORY, 200, EMPTY);
        Net.on(PROFILE, 200, profile(false, now()));
        Net.on(info(PK), 200, EMPTY);
        ends(STORY, JAR, Download.Problem.SITE, PublicPost.Story.UNREAD);
        Net.fresh();
        Net.on(STORY, 200, LOGIN_PAGE);
        Net.on(PROFILE, 200, profile(false, now()));
        Net.on(STORY, 200, signed(TestInstagramSeries.listed(TestInstagramSeries.reel(OWNER, "nasa", item(PK).put("should_mute_audio", true)))));
        ends(STORY, JAR, Download.Problem.RIGHTS, PublicPost.Story.NONE);

        // A page nobody understands is not a request for an account.
        Net.fresh();
        Net.on(STORY, 200, "<html></html>");
        Net.on(PROFILE, 200, "<html></html>");
        ends(STORY, null, Download.Problem.SITE, PublicPost.Story.UNREAD);
        // A login page in its place is.
        Net.fresh();
        Net.to(STORY, "/accounts/login/?next=/stories/nasa/");
        Net.to(PROFILE, "/accounts/login/?next=/nasa/");
        ends(STORY, null, Download.Problem.LOGIN, PublicPost.Story.SIGN_IN);
        // A limit or a check before the session stops everything too.
        for (String[] stop : new String[][]{{"429", null}, {"302", "/challenge/?next=/"}}) for (String where : new String[]{STORY, PROFILE}) {
            Net.fresh();
            if (where.equals(PROFILE)) Net.on(STORY, 200, LOGIN_PAGE);
            Reply reply = Net.on(where, Integer.parseInt(stop[0]), "");
            if (stop[1] != null) reply.headers.put("Location", stop[1]);
            PublicPost waiting = lookup(STORY, JAR, false);
            check(waiting.problem == Download.Problem.WAIT && waiting.waitRequired && Net.calls.get(Net.calls.size() - 1).address().equals(where)
                    && !String.join(" ", asked()).contains("signed"), "limit at " + where);
        }
        Net.fresh();
        Net.to(STORY, HOME + "stories/nasa/" + OTHER + "/");
        check(lookup(STORY, JAR, false).problem == Download.Problem.CHANGED && Net.calls.size() == 1, "another story");
        Net.fresh();
        Net.to(STORY, STORIES);
        Net.on(STORIES, 200, page(OTHER, PK));
        check(lookup(STORY, null, true).page.equals(STORY), "the wider page, the same story");

        // A shared link becomes the story it stands for.
        String share = HOME + "share/story/BAabc123/";
        Net.fresh();
        Net.to(share, STORY + "?igsh=abc");
        Net.on(STORY, 200, page(PK));
        check(lookup(share, null, true).page.startsWith(STORIES + PK) && Net.calls.size() == 2, "share link");
        String shared = Links.extract(HOME + "s/aGlnaGxpZ2h0OjE3ODkxNDEzOTAzNTAyODIx?story_media_id=" + OLD + "_" + OWNER + "&igsh=abc");
        String lit = Stranger.highlight(HIGHLIGHT, "nasa");
        Net.fresh();
        Net.on(LIT, 200, lit);
        Net.on(LIT, 200, signed(TestInstagramSeries.linked(TestInstagramSeries.lit(item(PK), item(OLD)).put("id", "highlight:" + HIGHLIGHT))));
        Net.on(PROFILE, 200, profile(false, 0));
        post = new PublicPost(shared);
        post.access = new InstagramAccess(JAR);
        JSONArray rows = post.resolve();
        check(shape(rows).equals("v[v]") && rows.getJSONObject(1).getString("url").contains(OLD) && post.author.equals("nasa"), "one of a highlight");
        check(asked().equals(List.of(LIT, PROFILE, "signed " + LIT)), "the person of a highlight");
        Net.fresh();
        Net.on(LIT, 200, lit);
        Net.on(PROFILE, 200, profile(false, 0));
        ends(LIT, null, Download.Problem.LOGIN, PublicPost.Story.SIGN_IN);
        ends(shared, null, Download.Problem.LOGIN, PublicPost.Story.SIGN_IN);
        Net.fresh();
        Net.on(LIT, 200, "<html><script type=\"application/json\">{\"page_logging\":{\"name\":\"httpErrorPage\"}}</script></html>");
        ends(LIT, null, Download.Problem.GONE, PublicPost.Story.HIDDEN);

        // Cancelled while the session is in use.
        Net.fresh();
        Net.on(STORY, 200, LOGIN_PAGE);
        Net.on(PROFILE, 200, profile(false, now()));
        PublicPost cancelled = new PublicPost(STORY);
        cancelled.access = new InstagramAccess(JAR);
        Net.on(STORY, 200, page(OTHER)).meanwhile = cancelled::cancel;
        try { cancelled.resolve(); check(false, "cancelled"); }
        catch (InterruptedIOException stopped) { check(Net.calls.size() == 3 && cancelled.problem == Download.Problem.NONE, "cancelled quietly"); }
    }

    /** The shape of the pages a stranger gets, as they were on 30 December 2026. */
    private static final class Stranger {
        static String story(String name, String owner) {
            return "<!DOCTYPE html><html><head><title>Watch this story</title></head><body><script type=\"application/json\" data-sjs>{\"require\":[[\"x\",[],"
                    + "{\"rootView\":{\"resource\":{\"__dr\":\"PolarisDesktopStoriesLoginPage.react\"},\"props\":{\"user\":{\"id\":\"" + owner
                    + "\",\"username\":\"" + name + "\"},\"page_logging\":{\"name\":\"StoriesPage\"},\"is_media_inactive\":null}}}]]}</script>"
                    + "<script>x([\"DTSGInitialData\",[],{},258])</script></body></html>";
        }
        static String highlight(String id, String name) throws Exception {
            JSONObject data = TestInstagramSeries.linked().put("props", new JSONObject().put("highlight_id", "highlight:" + id)
                    .put("user", new JSONObject().put("id", 787132).put("username", name)).put("page_logging", new JSONObject().put("name", "StoriesPage")));
            return TestInstagramSeries.wrap(data);
        }
    }

    /** Records and pages written out as people who read them today describe them. Nothing here is shared with the other cases. */
    private static final class Seen {
        static final String CLIP = "https:\\/\\/instagram.fmxp5-1.fna.fbcdn.net\\/o1\\/v\\/t16\\/f2\\/m78\\/", PICTURE = "https:\\/\\/instagram.fmxp5-1.fna.fbcdn.net\\/v\\/t51.71878-15\\/";

        static String item(String pk, String more) {
            return "{\"id\":\"" + pk + "_" + OWNER + "\",\"pk\":\"" + pk + "\",\"taken_at\":" + (now() - 7200) + ",\"expiring_at\":" + (now() + 79200)
                    + ",\"media_type\":2,\"product_type\":\"story\",\"original_width\":720,\"original_height\":1280,\"video_duration\":14.9,\"viewer_count\":null"
                    + ",\"video_dash_manifest\":\"<?xml version=\\\"1.0\\\"?><MPD><\\/MPD>\",\"story_music_stickers\":null,\"carousel_media\":null" + more
                    + ",\"image_versions2\":{\"candidates\":[{\"height\":1136,\"url\":\"" + PICTURE + pk + "_n.jpg?stp=dst-jpg_e15_tt6&oh=00_A&oe=6A&_nc_sid=1\",\"width\":640},"
                    + "{\"height\":640,\"url\":\"" + PICTURE + pk + "_n.jpg?stp=c0.280.720.720a_dst-jpg_e15_s640x640_tt6&oh=00_B\",\"width\":640}]}"
                    + ",\"video_versions\":[{\"type\":101,\"url\":\"" + CLIP + pk + ".mp4?_nc_cat=1&oh=00_C\"},{\"type\":102,\"url\":\"" + CLIP + pk
                    + ".mp4?_nc_cat=1&oh=00_D\"},{\"type\":103,\"url\":\"" + CLIP + pk + ".mp4?_nc_cat=1&oh=00_E\"}]}";
        }

        static String reel(String id, String user, String... items) {
            return "{\"id\":\"" + id + "\",\"user\":" + user + ",\"items\":[" + String.join(",", items) + "],\"latest_reel_media\":" + now()
                    + ",\"seen\":null,\"title\":\"One\",\"can_reply\":true,\"is_favorite\":null}";
        }

        static String list(String... reels) { return "{\"xdt_api__v1__feed__reels_media\":{\"reels_media\":[" + String.join(",", reels) + "]}}"; }

        static String connection(String... reels) {
            StringBuilder edges = new StringBuilder();
            for (String reel : reels) edges.append(edges.length() == 0 ? "" : ",").append("{\"node\":").append(reel).append(",\"cursor\":\"QVFE\"}");
            return "{\"xdt_api__v1__feed__reels_media__connection\":{\"edges\":[" + edges + "],\"page_info\":{\"end_cursor\":\"QVFE\",\"has_next_page\":true}}}";
        }

        /** For somebody who is signed in. data can be null: the page is there and its stories come later. */
        static String page(String data) {
            return "<!DOCTYPE html><html class=\"_9dls\" lang=\"en\"><head><title>Instagram</title></head><body><script type=\"application/json\" data-content-len=\"40\" data-sjs>"
                    + "{\"require\":[[\"x\",[],[]]],\"define\":[[\"DTSGInitialData\",[],{\"token\":\"NAcP0\"},258]]}</script>"
                    + (data == null ? "" : "<script type=\"application/json\" data-content-len=\"900\" data-sjs>{\"require\":[[\"ScheduledServerJS\",\"handle\",null,[{\"__bbox\":"
                    + "{\"require\":[[\"RelayPrefetchedStreamCache\",\"next\",[],[\"adp_PolarisStoriesV3ReelPageQueryRelayPreloader_69\",{\"__bbox\":{\"complete\":true,"
                    + "\"result\":{\"data\":" + data + ",\"extensions\":{\"is_final\":true}}}}]]]}}]]]}</script>") + "</body></html>";
        }

        static String info(String item, String closed) {
            return "{\"items\":[" + item.replaceFirst("\"pk\":", "\"user\":{\"pk\":" + OWNER + ",\"pk_id\":\"" + OWNER + "\",\"id\":\"" + OWNER
                    + "\",\"username\":\"nasa\",\"is_private\":" + closed + "},\"pk\":") + "],\"num_results\":1,\"more_available\":false,\"auto_load_more_enabled\":false,\"status\":\"ok\"}";
        }

        static final String USER = "{\"pk\":\"" + OWNER + "\",\"id\":\"" + OWNER + "\",\"username\":\"nasa\",\"is_verified\":true,\"interop_messaging_user_fbid\":null}";
        /** A login wall in place of the profile, as phones often meet it. */
        static void wall() { Net.to(PROFILE, "https://www.instagram.com/accounts/login/?next=https%3A%2F%2Fwww.instagram.com%2Fnasa%2F"); }
    }

    private static void reported() throws Exception {
        String empty = Seen.page(null), http = "<html><script type=\"application/json\">{\"page_logging\":{\"name\":\"httpErrorPage\"}}</script></html>";
        // The number of a story says when it was made. A profile with nothing live for strangers does not make it old.
        for (Object latest : new Object[]{0, now() - 90_000}) {
            Net.fresh();
            Net.on(STORY, 200, LOGIN_PAGE);
            Net.on(PROFILE, 200, profile(false, latest));
            ends(STORY, null, Download.Problem.LOGIN, PublicPost.Story.SIGN_IN);
            Net.on(STORY, 200, signed(TestInstagramSeries.listed()));
            ends(STORY, JAR, Download.Problem.GONE, PublicPost.Story.HIDDEN);
            // The one of the link is gone and others are not: they are offered.
            Net.fresh();
            Net.on(STORY, 200, LOGIN_PAGE);
            Net.on(STORY, 200, page(OTHER));
            Net.on(PROFILE, 200, profile(false, latest));
            PublicPost left = new PublicPost(STORY);
            left.access = new InstagramAccess(JAR);
            check(shape(left.resolve()).equals("v") && left.need == PublicPost.Story.NONE && left.problem == Download.Problem.NONE, "what is left");
        }
        // An error page in place of the story proves nothing while the profile is there.
        Net.fresh();
        Net.on(STORY, 200, http);
        Net.on(PROFILE, 200, profile(false, now()));
        ends(STORY, null, Download.Problem.LOGIN, PublicPost.Story.SIGN_IN);
        Net.on(PROFILE, 200, http);
        lookup(STORY, null, false);
        ends(STORY, null, Download.Problem.GONE, PublicPost.Story.HIDDEN);

        // Neither address can be read: the browser of Riva is still a way.
        Net.fresh();
        Net.on(STORY, 200, LOGIN_PAGE);
        Net.on(STORY, 200, empty);
        Net.on(PROFILE, 200, profile(false, now()));
        Net.on(info(PK), 200, "<!DOCTYPE html><html><title>Instagram</title></html>");
        ends(STORY, JAR, Download.Problem.SITE, PublicPost.Story.UNREAD);
        check(PublicPost.Story.UNREAD.browser() && !PublicPost.Story.NONE.browser() && !PublicPost.Story.WAIT.browser(), "a way out");
        // An empty list is not believed when the profile says that something is live.
        Net.fresh();
        Net.on(STORIES, 200, LOGIN_PAGE);
        Net.on(STORIES, 200, Seen.page(Seen.list()));
        Net.on(PROFILE, 200, profile(false, now()));
        ends(STORIES, JAR, Download.Problem.SITE, PublicPost.Story.UNREAD);
        Net.fresh();
        Net.on(STORIES, 200, LOGIN_PAGE);
        Net.on(STORIES, 200, Seen.page(Seen.list()));
        Net.on(PROFILE, 200, profile(false, 0));
        ends(STORIES, JAR, Download.Problem.GONE, PublicPost.Story.EXPIRED);

        // Not every short address is a profile.
        for (String[] to : new String[][]{{"/consent/?flow=ig_biz", "CHECK"}, {"/consent/", "CHECK"}, {"/explore/", "UNKNOWN"}, {"/esa/", "UNKNOWN"},
                {"/NASA/", "ABSENT"}, {"https://www.instagram.com/nasa/?hl=en", "ABSENT"}}) {
            Net.fresh();
            Net.to(STORY, to[0]);
            Net.on(info(PK), 200, empty);
            check(find(STORY, true) == InstagramAccess.Outcome.valueOf(to[1]), "sent to " + to[0]);
        }
        Net.fresh();
        Net.to(LIT, "/nasa/");
        check(find(LIT, true) == InstagramAccess.Outcome.ABSENT, "a highlight that is gone leads to its person");

        // The profile hides behind a login page. The first story says whether it is public, and the whole series is saved.
        for (String link : new String[]{STORIES, LIT}) for (String closed : new String[]{"false", "true", "null", null}) {
            String shown = link.equals(LIT) ? Seen.connection(Seen.reel("highlight:" + HIGHLIGHT, Seen.USER, Seen.item(OTHER, ""), Seen.item(PK, "")),
                    Seen.reel("highlight:17900000000000001", Seen.USER, Seen.item(OLD, "")))
                    : Seen.list(Seen.reel(OWNER, Seen.USER, Seen.item(OTHER, ""), Seen.item(PK, "")));
            Net.fresh();
            if (link.equals(LIT)) Net.on(LIT, 200, Stranger.highlight(HIGHLIGHT, "nasa")); else Net.to(STORIES, "/accounts/login/?next=/stories/nasa/");
            Net.on(link, 200, Seen.page(shown));
            Seen.wall();
            if (closed != null) Net.on(info(OTHER), 200, Seen.info(Seen.item(OTHER, ""), closed));
            PublicPost post = new PublicPost(link);
            post.access = new InstagramAccess(JAR);
            JSONArray rows = post.resolve();
            check(asked().equals(List.of(link, PROFILE, "signed " + link, "signed " + info(OTHER))), "one more request " + asked());
            check("false".equals(closed) ? rows != null && rows.length() == 2 && rows.getJSONObject(1).getString("url").contains(PK)
                    : rows == null && post.need == PublicPost.Story.PRIVATE, "a series behind a login page " + closed + " " + post.need);
            faithful();
        }
        Net.fresh();
        Net.on(STORIES, 200, Seen.page(Seen.list(Seen.reel(OWNER, Seen.USER, Seen.item(PK, "")))));
        Net.on(info(PK), 401, "{\"message\":\"Please wait a few minutes before you try again.\",\"require_login\":true,\"igweb_rollout\":true,\"status\":\"fail\"}");
        check(find(STORIES, false) == InstagramAccess.Outcome.WAIT && InstagramAccess.resting(), "a limit is still a limit");

        // Stories for close friends or subscribers are not for everybody, whatever the profile is.
        for (String some : new String[]{",\"audience\":\"besties\"", ",\"audience\":\"fan_club\""}) {
            Net.fresh();
            Net.on(STORY, 200, Seen.page(Seen.list(Seen.reel(OWNER, Seen.USER, Seen.item(PK, some)))));
            check(find(STORY, true) == InstagramAccess.Outcome.PRIVATE && Net.calls.size() == 1, "only for some " + some);
            Net.fresh();
            Net.on(STORY, 200, empty);
            Net.on(info(PK), 200, Seen.info(Seen.item(PK, some), "false"));
            check(find(STORY, true) == InstagramAccess.Outcome.PRIVATE, "only for some, by number");
            Net.on(STORIES, 200, Seen.page(Seen.list(Seen.reel(OWNER, Seen.USER, Seen.item(OTHER, some), Seen.item(PK, "")))));
            JSONArray rows = new InstagramAccess(JAR).find(STORIES, null, true, QUIET, ON);
            check(rows != null && rows.length() == 2 && rows.getJSONObject(0).optBoolean("unavailable") && rows.getJSONObject(1).getString("url").contains(PK),
                    "the others of the series");
            Net.fresh();
            Net.on(STORIES, 200, Seen.page(Seen.list(Seen.reel(OWNER, Seen.USER, Seen.item(OTHER, some), Seen.item(PK, some)))));
            check(find(STORIES, true) == InstagramAccess.Outcome.PRIVATE, "a whole series for some");
        }
        Net.fresh();
        Net.on(STORY, 200, Seen.page(Seen.list(Seen.reel(OWNER, Seen.USER, Seen.item(PK, ",\"audience\":null")))));
        check(find(STORY, true) == InstagramAccess.Outcome.FOUND, "for everybody");

        // Shapes of the same story. The person can have only the number that is not in the addresses, or be missing.
        String far = "{\"id\":\"17841401474538262\",\"username\":\"nasa\"}";
        for (String data : new String[]{Seen.list(Seen.reel(OWNER, far, Seen.item(OTHER, ""), Seen.item(PK, ""))),
                Seen.list(Seen.reel(OWNER, far, Seen.item(PK, ",\"user\":" + far))), Seen.list(Seen.reel(OWNER, Seen.USER, Seen.item(PK, ",\"user\":" + far))),
                Seen.list(Seen.reel(OWNER, Seen.USER, Seen.item(PK, ",\"user\":{}"))), Seen.list(Seen.reel(OWNER, Seen.USER, Seen.item(PK, ",\"user\":null"))),
                Seen.connection(Seen.reel(OWNER, Seen.USER, Seen.item(PK, "")), Seen.reel("173560420", "{\"pk\":\"173560420\",\"username\":\"esa\"}")),
                Seen.list(Seen.reel(OWNER, Seen.USER, Seen.item(PK, "").replace("\"pk\":\"" + PK + "\",", "")))}) {
            Net.fresh();
            Net.on(STORY, 200, Seen.page(data));
            check(find(STORY, true) == InstagramAccess.Outcome.FOUND && Net.calls.size() == 1, "shape " + data.substring(0, 160));
        }

        // A reel that names nobody is not used, and it does not prove that the stories are gone.
        Net.fresh();
        Net.on(STORIES, 200, Seen.page(Seen.list(Seen.reel(OWNER, "{\"id\":\"17841401474538262\"}", Seen.item(PK, "")))));
        check(find(STORIES, true) == InstagramAccess.Outcome.UNKNOWN, "a reel of nobody");
        Net.fresh();
        Net.on(STORIES, 200, Seen.page(Seen.list(Seen.reel(OWNER, "null", Seen.item(PK, "")))));
        check(new InstagramAccess(JAR).find(STORIES, OWNER, true, QUIET, ON) != null, "known by its number");
        check(new InstagramAccess(JAR).find(STORIES, "173560420", true, QUIET, ON) == null, "the reel of another number");

        // Android can end the app during a pause. The pause is written down, and it never lasts longer than it says.
        Net.fresh();
        Net.on(STORY, 429, "");
        InstagramAccess phone = lent();
        check(phone.open() && phone.find(STORY, null, true, QUIET, ON) == null && phone.outcome == InstagramAccess.Outcome.WAIT, "a limit on the phone");
        check(Phone.pause > System.currentTimeMillis() + 14 * 60_000 && Phone.pause <= System.currentTimeMillis() + 15 * 60_000, "written down");
        InstagramAccess.rest(0);
        phone = lent();
        check(phone.find(STORY, null, true, QUIET, ON) == null && phone.outcome == InstagramAccess.Outcome.WAIT && Net.calls.size() == 1, "after a restart");
        for (long until : new long[]{0, System.currentTimeMillis() - 1, System.currentTimeMillis() + 3_600_000}) {
            Phone.pause = until;
            Net.fresh();
            Net.on(STORY, 200, page(PK));
            check(lent().find(STORY, null, true, QUIET, ON) != null, "over, or a clock that was moved");
        }
        Phone.pause = 0;
    }

    /** The session of a phone, with cookies of its own: here there is no WebView to ask. */
    private static InstagramAccess lent() throws Exception {
        InstagramAccess access = phone(true);
        Field given = InstagramAccess.class.getDeclaredField("given");
        given.setAccessible(true);
        given.set(access, JAR);
        return access;
    }

    public static void main(String[] args) throws Exception {
        Net net = new Net();
        URL.setURLStreamHandlerFactory(protocol -> "https".equals(protocol) ? net : null);
        found();
        refused();
        around();
        privacy();
        places();
        limits();
        lookups();
        reported();
        System.out.println("Instagram access: " + checks + " checks passed");
    }
}
