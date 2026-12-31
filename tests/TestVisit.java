package io.github.hoffo1987.riva;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

public final class TestVisit {
    static int n;

    /** Answers https requests from memory, so the real reader runs without a network. */
    static final class Web extends URLStreamHandler {
        private static Web installed;
        final Map<String,Deque<Object[]>> replies = new HashMap<>();
        final List<String> seen = new ArrayList<>();

        /** The JVM accepts one factory. Every test starts from an empty web. */
        static Web fresh() {
            if (installed == null) {
                installed = new Web();
                URL.setURLStreamHandlerFactory(protocol -> "https".equals(protocol) ? installed : null);
            }
            installed.replies.clear();
            installed.seen.clear();
            return installed;
        }

        /** The last answer for an address repeats. */
        Web on(String url, int status, String body, String... headers) {
            replies.computeIfAbsent(url, k -> new ArrayDeque<>()).add(new Object[]{status, body, headers});
            return this;
        }
        Web fails(String url, IOException error) {
            replies.computeIfAbsent(url, k -> new ArrayDeque<>()).add(new Object[]{error});
            return this;
        }

        @Override protected URLConnection openConnection(URL url) {
            return new HttpsURLConnection(url) {
                private Object[] reply;
                private final ByteArrayOutputStream sent = new ByteArrayOutputStream();
                private Object[] answer() throws IOException {
                    if (reply == null) {
                        seen.add(url.toString());
                        Deque<Object[]> all = replies.get(url.toString());
                        reply = all == null ? new Object[]{404, "", new String[0]} : all.size() > 1 ? all.poll() : all.peek();
                    }
                    if (reply[0] instanceof IOException) throw (IOException) reply[0];
                    return reply;
                }
                @Override public int getResponseCode() throws IOException { return (Integer) answer()[0]; }
                @Override public String getHeaderField(String name) {
                    if (reply == null || reply.length < 3) return null;
                    String[] headers = (String[]) reply[2];
                    for (int i = 0; i + 1 < headers.length; i += 2) if (headers[i].equalsIgnoreCase(name)) return headers[i + 1];
                    return "Content-Type".equalsIgnoreCase(name) ? "text/html; charset=utf-8" : null;
                }
                @Override public Map<String,List<String>> getHeaderFields() { return Collections.emptyMap(); }
                @Override public InputStream getInputStream() throws IOException {
                    return new ByteArrayInputStream(((String) answer()[1]).getBytes(StandardCharsets.UTF_8));
                }
                @Override public OutputStream getOutputStream() { return sent; }
                @Override public void connect() {}
                @Override public void disconnect() {}
                @Override public boolean usingProxy() { return false; }
                @Override public String getCipherSuite() { return ""; }
                @Override public Certificate[] getLocalCertificates() { return null; }
                @Override public Certificate[] getServerCertificates() { return null; }
            };
        }
    }

    private static final String CODE = "Cvk_-eXObCN", MAIN = Links.IG + "reel/" + CODE + "/";
    private static final String EMBED = Links.IG + "p/" + CODE + "/embed/", CAPTIONED = Links.IG + "reel/" + CODE + "/embed/captioned/";
    private static final String THIRD = Links.IG + "reel/" + CODE + "/embed/", LOGIN = Links.IG + "accounts/login/?next=%2Freel%2F" + CODE + "%2F";

    static PublicPost lookup(String link) throws Exception {
        PublicPost post = new PublicPost(link);
        expect(post.resolve() == null);
        return post;
    }

    private static void reasons() throws Exception {
        Web web = Web.fresh();
        // A login page on the main address says nothing about the public embed.
        web.on(MAIN, 302, "", "Location", LOGIN).on(EMBED, 200, "<html></html>").on(CAPTIONED, 200, "<html></html>")
                .on(THIRD, 200, "<html></html>");
        PublicPost post = lookup(MAIN);
        expect(web.seen.contains(EMBED) && web.seen.contains(CAPTIONED));
        expect(post.problem == Download.Problem.LOGIN && post.needsAccess);
        // Two of them are an answer: no third request.
        web = Web.fresh().on(MAIN, 302, "", "Location", LOGIN).on(EMBED, 302, "", "Location", LOGIN);
        expect(lookup(MAIN).problem == Download.Problem.LOGIN && web.seen.size() == 2);
        // A rate limit is a hard stop.
        web = Web.fresh().on(MAIN, 429, "");
        post = lookup(MAIN);
        expect(post.problem == Download.Problem.WAIT && post.waitRequired && web.seen.size() == 1);
        web = Web.fresh().on(MAIN, 503, "", "Retry-After", "30");
        expect(lookup(MAIN).problem == Download.Problem.WAIT && web.seen.size() == 1);
        web = Web.fresh().on(MAIN, 404, "").on(EMBED, 200, "<div class='EmbedBrokenMedia'></div>");
        post = lookup(MAIN);
        expect(post.problem == Download.Problem.GONE && !post.needsAccess);
        Web.fresh().on(MAIN, 200, "<html></html>").on(EMBED, 500, "").on(CAPTIONED, 500, "").on(THIRD, 500, "");
        expect(lookup(MAIN).problem == Download.Problem.SITE);
        Web.fresh().on(MAIN, 302, "", "Location", Links.IG + "reel/Another/");
        post = lookup(MAIN);
        expect(post.problem == Download.Problem.CHANGED && post.changed);
        // The home page is not another post.
        Web.fresh().on(MAIN, 302, "", "Location", Links.IG);
        expect(!lookup(MAIN).changed);
        // Without a name server there is no point in asking for the other pages.
        web = Web.fresh().fails(MAIN, new UnknownHostException("www.instagram.com"));
        post = lookup(MAIN);
        expect(post.problem == Download.Problem.OFFLINE && post.failed && web.seen.size() == 1);
        // One second try for the whole lookup.
        web = Web.fresh().fails(MAIN, new SocketTimeoutException()).fails(EMBED, new SocketTimeoutException());
        expect(lookup(MAIN).problem == Download.Problem.TIMEOUT);
        expect(Collections.frequency(web.seen, MAIN) == 2 && Collections.frequency(web.seen, EMBED) == 1);
        PublicPost cancelled = new PublicPost(MAIN);
        cancelled.cancel();
        try { cancelled.resolve(); throw new AssertionError("cancelled"); } catch (InterruptedIOException expected) { n++; }
        expect(cancelled.problem == Download.Problem.NONE);
        for (String other : new String[]{"https://www.instagram.com/nasa/", "https://example.com/p/ABC/", "https://youtu.be/dQw4w9WgXcQ"})
            expect(lookup(other).problem == Download.Problem.UNSUPPORTED);
    }

    private static void sharedLinks() throws Exception {
        // The login page of a share link names the post. It is used only if it is one, and of the shared kind.
        String share = Links.IG + "share/reel/BAabc123/";
        Web web = Web.fresh().on(share, 302, "", "Location", LOGIN);
        PublicPost post = lookup(share);
        expect(post.page.equals(MAIN) && web.seen.contains(MAIN) && web.seen.contains(EMBED));
        web = Web.fresh().on(share, 302, "", "Location", "/accounts/login/?next=https%3A%2F%2Fevil.net%2Freel%2FAAA%2F");
        post = lookup(share);
        expect(post.page.equals(share) && web.seen.size() == 1 && post.problem == Download.Problem.LOGIN);
        web = Web.fresh().on(share, 302, "", "Location", "/accounts/login/?next=%2Fstories%2Fnasa%2F123%2F");
        expect(lookup(share).page.equals(share) && web.seen.size() == 1);
        // A location with characters java.net.URI refuses is still followed.
        Web.fresh().on(share, 302, "", "Location", "/reel/" + CODE + "/?from=a|b");
        expect(Links.matches(MAIN, lookup(share).page));
        String shortLink = "https://vm.tiktok.com/ZMabcd12/", id = "7466527368044088619";
        Web.fresh().on(shortLink, 301, "", "Location", "https://www.tiktok.com/?_r=1");
        expect(lookup(shortLink).problem == Download.Problem.GONE);
        Web.fresh().on(shortLink, 301, "", "Location", "https://www.tiktok.com/@natgeo?_r=1");
        expect(lookup(shortLink).problem == Download.Problem.UNSUPPORTED);
        String video = Links.TT + "@natgeo/video/" + id;
        web = Web.fresh().fails(shortLink, new SocketTimeoutException()).on(shortLink, 301, "", "Location", video)
                .on(video, 200, "<html></html>");
        post = lookup(shortLink);
        expect(post.page.equals(video) && web.seen.equals(Arrays.asList(shortLink, shortLink, video)));
        expect(post.problem == Download.Problem.SITE);
        // Stories are for signed-in people when the page says so. A page that says nothing is only not understood.
        String shared = Links.IG + "s/aGlnaGxpZ2h0OjE3ODkxNDEzOTAzNTAyODIx";
        Web.fresh().on(Links.IG + "stories/highlights/17891413903502821/", 200, "<html>\"StoriesLoginPage\"</html>");
        post = lookup(shared);
        expect(post.problem == Download.Problem.LOGIN && post.need == PublicPost.Story.SIGN_IN && post.series);
        Web.fresh().on(Links.IG + "stories/highlights/17891413903502821/", 200, "<html></html>");
        post = lookup(shared);
        expect(post.problem == Download.Problem.SITE && post.need == PublicPost.Story.UNREAD);
    }

    static void expect(boolean b) { if (!b) throw new AssertionError("case "+n); n++; }
    public static void main(String[] args) throws Exception {
        Visit visit = new Visit();
        URI page = URI.create("https://www.tiktok.com/@name/video/12345678901234");
        URI file = URI.create("https://v16-webapp-prime.tiktok.com/video/item");
        visit.accept(page, Collections.singletonMap("Set-Cookie", Arrays.asList(
                "sample=demo; Path=/; Domain=.tiktok.com; Secure",
                "limited=demo; Path=/user; Domain=.tiktok.com; Secure",
                "elsewhere=demo; Path=/; Domain=.example.com")));
        expect(visit.header(file).contains("sample=demo"));
        expect(!visit.header(file).contains("limited"));
        expect(!visit.header(file).contains("elsewhere"));
        expect(new Visit().header(file).isEmpty());
        for (String invalid : new String[]{"http://www.tiktok.com/video", "https://cdninstagram.com/x",
                "https://tiktok.com.evil.com/x", "https://tiktokcdn.com/video", "https://user@www.tiktok.com/x"})
            expect(visit.header(URI.create(invalid)).isEmpty());
        expect(PublicPost.document(page+"?utm=abc").equals(page.toString()));
        expect(PublicPost.document("https://instagram.com/reel/Cvk_-eXObCN/?a=b")
                .equals("https://www.instagram.com/p/Cvk_-eXObCN/embed/"));
        expect(PublicPost.document("https://www.instagram.com/stories/name/1234/").equals(Links.IG+"stories/name/1234/"));
        String album = "https://www.tiktok.com/@natgeo/photo/7466527368044088619";
        expect(PublicPost.document(album).equals("https://www.tiktok.com/@natgeo/video/7466527368044088619"));
        String slide = album + "?share_item_id=7466527368044088619&pic_cnt=4&ug_photo_idx=2";
        expect(PublicPost.document(slide).equals(slide));
        expect(PublicPost.document("https://www.tiktok.com/login")==null);
        expect(PublicPost.document("https://www.tiktok.com.evil.test/")==null);
        expect(PublicPost.document("https://www.tiktok.com/%40natgeo/photo/7466527368044088619")
                .equals("https://www.tiktok.com/@natgeo/video/7466527368044088619"));
        expect(PublicPost.document("https://www.tiktok.com/embed/7466527368044088619")
                .equals("https://www.tiktok.com/@/video/7466527368044088619"));
        // Only the anonymous token of the in-app browser follows a file, never an account.
        Visit browser = Visit.from("sessionid=secret; tt_chain_token=abc+/12==; sid_tt=secret; tt_chain_token2=no");
        expect(browser.header(file).equals("tt_chain_token=abc+/12=="));
        expect(browser.header(URI.create("https://p16.tiktokcdn.com/x")).isEmpty());
        for (String none : new String[]{null, "", "sessionid=secret", "tt_chain_token=", "tt_chain_token=a\r\nX: y"})
            expect(Visit.from(none).header(file).isEmpty());
        expect(PublicPost.brief("  one\r\n\n two\u2028three ").equals("one two three"));
        String face = "\uD83D\uDE0D", longText = "a".repeat(299) + face + "b";
        expect(PublicPost.brief(longText).equals("a".repeat(299)) && PublicPost.brief("a".repeat(400)).length() == 300);
        PublicPost named = new PublicPost(page.toString());
        named.about("@name.one", "first");
        named.about("other", "second");
        expect(named.author.equals("name.one") && named.caption.equals("first"));
        named = new PublicPost(page.toString());
        named.about("not a handle", null);
        expect(named.author.isEmpty() && named.caption.isEmpty());
        reasons();
        sharedLinks();
        System.out.println("OK "+n+" session and target checks");
    }
}
