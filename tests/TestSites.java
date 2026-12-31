package io.github.hoffo1987.riva;

import java.io.IOException;

public class TestSites {
    static int count;
    static void check(boolean ok) { if (!ok) throw new AssertionError("case " + count); count++; }
    static void key(String url, String expected) {
        String actual = Sites.key(url);
        if (expected == null ? actual != null : !expected.equals(actual)) throw new AssertionError(url + " -> " + actual);
        count++;
    }
    interface Call { Object run() throws IOException; }
    static void refused(Call call, Download.Problem problem) {
        try { call.run(); }
        catch (Hls.Refused e) { check(e.problem == problem); return; }
        catch (IOException e) { check(problem == null); return; }
        throw new AssertionError("case " + count);
    }

    static void addresses() {
        key("https://x.com/NASA/status/1600649710662213632", "x:1600649710662213632");
        key("https://twitter.com/NASA/status/1600649710662213632/photo/2?s=20&t=abc#x", "x:1600649710662213632");
        key("https://mobile.twitter.com/i/web/status/1600649710662213632/", "x:1600649710662213632");
        key("https://X.com:443/i/status/20", "x:20");
        key("https://www.facebook.com/reel/1235695737051006/?mibextid=abc", "facebook:1235695737051006");
        key("https://m.facebook.com/watch/?ref=saved&v=647537299265662", "facebook:647537299265662");
        key("https://www.facebook.com/video.php?v=274175099429670", "facebook:274175099429670");
        key("https://mbasic.facebook.com/watch/live/?v=274175099429670", "facebook:274175099429670");
        key("https://www.facebook.com/watch/?v=647537299265662&v=274175099429670", "facebook:274175099429670");
        key("https://www.facebook.com/NASA/videos/this-week-at-nasa/1235695737051006/", "facebook:1235695737051006");
        key("https://www.facebook.com/NASA/videos/1235695737051006", "facebook:1235695737051006");
        key("https://www.facebook.com/share/r/1DvXJbgAPq/", "share:facebook");
        key("https://fb.watch/wx6IVNMKpy/", "share:facebook");
        key("https://www.threads.com/@abc7la/post/DTqKZvZDv8s?xmt=abc", "threads:DTqKZvZDv8s");
        key("https://www.threads.net/@abc7la/post/DTqKZvZDv8s/a-slug", "threads:DTqKZvZDv8s");
        key("https://www.threads.com/t/DTqKZvZDv8s", "threads:DTqKZvZDv8s");
        key("https://it.pinterest.com/pin/664281013778109217/", "pinterest:664281013778109217");
        key("https://www.pinterest.co.uk/pin/un-bel-titolo--664281013778109217/sent/?sender=1", "pinterest:664281013778109217");
        key("https://pin.it/Hvt8hgT", "share:pinterest");
        key("https://bsky.app/profile/bsky.app/post/3l3vgf77uco2g", "bluesky:bsky.app/3l3vgf77uco2g");
        key("https://bsky.app/profile/did:plc:z72i7hdynmk6r22z27h6tvur/post/3l3vgf77uco2g", "bluesky:did:plc:z72i7hdynmk6r22z27h6tvur/3l3vgf77uco2g");
        key("https://clips.twitch.tv/FaintLightGullWholeWheat", "twitch:FaintLightGullWholeWheat");
        key("https://www.twitch.tv/xqc/clip/CulturedAmazing-UniK_iZxsm4M?filter=clips", "twitch:CulturedAmazing-UniK_iZxsm4M");
        key("https://imgur.com/a/j6Orj", "imgur:j6Orj");
        key("https://imgur.com/gallery/some-long-title-iX265HX", "imgur:iX265HX");
        key("https://i.imgur.com/A61SaA1.gifv", "imgur:A61SaA1");
        key("https://i.imgur.com/A61SaA1h.jpg", "imgur:A61SaA1");
        key("https://www.linkedin.com/posts/mathworks_2-what-is-robotics-activity-7151241570371948544-7-d_?utm_source=share", "linkedin:7151241570371948544");
        key("https://it.linkedin.com/posts/someone_ugcPost-6850898786781339649-mM20/", "linkedin:6850898786781339649");
        key("https://www.linkedin.com/feed/update/urn:li:activity:7539091194685865985/", "linkedin:7539091194685865985");
        key("https://www.linkedin.com/feed/update/urn%3Ali%3Ashare%3A7539091194685865985", "linkedin:7539091194685865985");
        key("https://www.linkedin.com/embed/feed/update/urn:li:share:7539091194685865985?compact=1", "linkedin:7539091194685865985");
        key("https://www.tumblr.com/nasa/834726497019379712/a-slug?source=share", "tumblr:834726497019379712");
        key("https://www.tumblr.com/blog/view/nasa/834726497019379712", "tumblr:834726497019379712");
        key("https://nasa.tumblr.com/post/834726497019379712/a-slug", "tumblr:834726497019379712");
        key("https://tmblr.co/ZE5FbyjzhTn_8y00", "share:tumblr");
        key("https://www.dailymotion.com/video/x5kesuj_a-title_shortfilms?start=3", "dailymotion:x5kesuj");
        key("https://www.dailymotion.com/embed/video/x5kesuj", "dailymotion:x5kesuj");
        key("https://dai.ly/x94cnnk", "dailymotion:x94cnnk");
        key("https://www.snapchat.com/spotlight/W7_ExampleSpotlightabcdefghijklmnopqrstuvwxyz0123456789abcd?share_id=a", "snapchat:W7_ExampleSpotlightabcdefghijklmnopqrstuvwxyz0123456789abcd");
        key("https://www.snapchat.com/@someone_2022/spotlight/W7_ExampleSpotlightabcdefghijklmnopqrstuvwxyz0123456789abcd", "snapchat:W7_ExampleSpotlightabcdefghijklmnopqrstuvwxyz0123456789abcd");
        key("https://mastodon.social/@Mastodon/117746010667745733", "mastodon:mastodon.social/117746010667745733");
        key("https://mastodon.uno/@Mastodon@mastodon.social/117874807147058488", "mastodon:mastodon.uno/117874807147058488");
        key("https://mstdn.social/users/stux/statuses/117872819431669392", "mastodon:mstdn.social/117872819431669392");
        for (String page : new String[]{null, "", "https://", "https://x.com/", "https://x.com/NASA", "https://x.com/i/bookmarks",
                "https://x.com/NASA/status/", "https://x.com/NASA/status/abc", "https://x.com/NASA/status/0123", "https://x.com/NASA/status/12/analytics",
                "https://t.co/abcdef", "https://www.facebook.com/", "https://www.facebook.com/watch/", "https://www.facebook.com/watch/?v=",
                "https://www.facebook.com/watch/?v=12a3456", "https://www.facebook.com/watch/?list=9&vv=647537299265662", "https://www.facebook.com/NASA",
                "https://www.facebook.com/login/?next=/reel/1235695737051006", "https://fb.watch/", "https://fb.watch/abc/",
                "https://www.threads.com/@abc7la", "https://www.pinterest.com/nasa/space/", "https://www.pinterest.com/pin/create/button/",
                "https://pin.it/", "https://bsky.app/profile/bsky.app", "https://bsky.app/profile/bsky.app/feed/3l3vgf77uco2g", "https://www.twitch.tv/xqc",
                "https://www.twitch.tv/videos/123456789", "https://clips.twitch.tv/", "https://imgur.com/", "https://imgur.com/privacy", "https://imgur.com/user/someone",
                "https://www.linkedin.com/feed/", "https://www.linkedin.com/in/someone/", "https://www.linkedin.com/posts/someone_a-title", "https://www.linkedin.com/pulse/a-title-activity-7151241570371948544-aBcD/",
                "https://www.linkedin.com/feed/update/urn:li:groupPost:7151241570371948544", "https://lnkd.in/p/giK8qjhX", "https://www.linkedin.com/authwall?trk=a",
                "https://www.tumblr.com/", "https://www.tumblr.com/nasa", "https://nasa.tumblr.com/", "https://nasa.tumblr.com/834726497019379712", "https://www.tumblr.com/post/834726497019379712/a/b", "https://64.media.tumblr.com/post/834726497019379712",
                "https://www.dailymotion.com/playlist/x7bkpk", "https://www.dailymotion.com/video/k5kesujabcd", "https://dai.ly/", "https://www.dailymotion.com/deadline",
                "https://www.snapchat.com/add/someone", "https://www.snapchat.com/@someone", "https://www.snapchat.com/spotlight/", "https://www.snapchat.com/t/hQ3xYz8K",
                "https://mastodon.social/@Mastodon", "https://mastodon.social/explore", "https://mastodon.social/@Mastodon/117746010667745733/embed", "https://mastodon.example/@Mastodon/117746010667745733",
                "https://streamable.com/t28hu6", "https://www.reddit.com/r/pics/comments/hrrh23/",
                "https://vimeo.com/76979871", "https://www.youtube.com/watch?v=BaW_jenozKc", "https://youtu.be/BaW_jenozKc", "https://www.instagram.com/p/ABC/",
                "https://www.tiktok.com/@a/video/7000000000000000000"}) key(page, null);
        String path = "/NASA/status/1600649710662213632";
        for (String host : new String[]{"http://x.com", "https://x.com.evil.example", "https://evil-x.com", "https://xx.com", "https://a@x.com", "https://@x.com",
                "https://x.com@evil.example", "https://x.com:8443", "https://x.com:0443", "https://x.com:", "https://x.com.", "https://х.com", "https://x%2ecom",
                "https://x.com\\@evil.example", "https://evil.example/?u=https://x.com", "file:///x.com", "https://api.x.com", "https://x.com\n"})
            key(host + path, null);
        key("https://x.com" + path + "?q=" + "z".repeat(8200), null);

        check(Links.matches("https://x.com" + path, "https://twitter.com/i/status/1600649710662213632"));
        check(!Links.matches("https://x.com" + path, "https://x.com/NASA/status/1600649710662213633"));
        check(Links.matches("https://fb.watch/wx6IVNMKpy/", "https://www.facebook.com/reel/1235695737051006"));
        check(!Links.matches("https://fb.watch/wx6IVNMKpy/", "https://www.facebook.com/share/r/1DvXJbgAPq/"));
        check(!Links.matches("https://fb.watch/wx6IVNMKpy/", "https://x.com" + path));
        check(Links.matches("https://tmblr.co/ZE5FbyjzhTn_8y00", "https://www.tumblr.com/nasa/834726497019379712"));
        check(!Links.matches("https://mas.to/@a/117746010667745733", "https://mastodon.social/@a/117746010667745733"));
        check(!Links.matches(null, null));
        check("Pinterest".equals(Sites.origin("br.pinterest.com")) && "Pinterest".equals(Sites.origin("pin.it")));
        check(Sites.origin("www.youtube.com") == null && Sites.origin("www.instagram.com") == null && Sites.origin(null) == null);
        for (Sites.Site site : Sites.ALL) check(site.name.equals(Sites.origin(Sites.plain(site.home).getHost())));
    }

    static void media() {
        String[][] good = {{"video.twimg.com", "X"}, {"video.xx.fna.fbcdn.net", "Facebook"}, {"scontent.cdninstagram.com", "Threads"},
                {"instagram.xx.fna.fbcdn.net", "Threads"}, {"v1.pinimg.com", "Pinterest"}, {"puffball.us-east.host.bsky.network", "Bluesky"},
                {"d1ndex63qxojbr.cloudfront.net", "Twitch"}, {"oyster-us-east-host-bsky-network-public.8443bac20f1f475b04c034a0d98c7ed9.r2.cloudflarestorage.com", "Bluesky"}, {"i.imgur.com", "Imgur"},
                {"dms.licdn.com", "LinkedIn"}, {"64.media.tumblr.com", "Tumblr"}, {"vod3.cf.dmcdn.net", "Dailymotion"}, {"cf-st.sc-cdn.net", "Snapchat"}, {"files.mastodon.social", "Mastodon"}, {"cdn.masto.host", "Mastodon"}};
        for (String[] pair : good) for (Sites.Site site : Sites.ALL) {
            boolean shared = pair[0].endsWith(".fbcdn.net") && (site.name.equals("Facebook") || site.name.equals("Threads"));
            check(Sites.media(pair[0], site.name) == (shared || pair[1].equals(site.name)));
        }
        for (String host : new String[]{null, "", "fbcdn.net", ".fbcdn.net", "evilfbcdn.net", "a.fbcdn.net.evil.example"}) check(!Sites.media(host, "Facebook"));
        for (String host : new String[]{"cloudfront.net", "abc.cloudfront.net", "a.d1ndex63qxojbr.cloudfront.net"}) check(!Sites.media(host, "Twitch"));
        for (String host : new String[]{"host.bsky.network", "bsky.network", "relay.bsky.network", "my-own-server.example", "r2.cloudflarestorage.com", "a.b.r2.cloudflarestorage.com"}) check(!Sites.media(host, "Bluesky"));
        check(!Sites.media("video.twimg.com", null) && !Sites.media("video.twimg.com", "YouTube"));
        String file = "https://video.twimg.com/a.mp4?tag=12";
        check(file.equals(Sites.address(file, "X")));
        for (String url : new String[]{null, "", "http://video.twimg.com/a.mp4", "https://u:p@video.twimg.com/a.mp4", "https://video.twimg.com:444/a.mp4",
                "https://video.twimg.com\\a.mp4", "https://video.twimg.com.evil.example/a.mp4", "//video.twimg.com/a.mp4"}) check(Sites.address(url, "X") == null);
    }

    static final String BASE = "https://video.example/v/list.m3u8?key=1";

    static void playlists() throws IOException {
        Hls.Variant v = Hls.best("#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"a\",NAME=\"x, y\",DEFAULT=YES,URI=\"/a/128.m3u8\"\n" +
                "#EXT-X-STREAM-INF:BANDWIDTH=500000,RESOLUTION=640x360,CODECS=\"mp4a.40.2,avc1.4d001e\",AUDIO=\"a\"\nlow.m3u8\n" +
                "#EXT-X-STREAM-INF:AUDIO=\"a\",CODECS=\"avc1.640028,mp4a.40.2\",RESOLUTION=1920x1080,BANDWIDTH=5000000\n#note\n\nhigh.m3u8?s=2\n" +
                "#EXT-X-STREAM-INF:BANDWIDTH=9000000,RESOLUTION=3840x2160,CODECS=\"av01.0.12M.08,mp4a.40.2\",AUDIO=\"a\"\nav1.m3u8\n" +
                "#EXT-X-I-FRAME-STREAM-INF:BANDWIDTH=99,URI=\"i.m3u8\"\n", BASE);
        check(v.url.equals("https://video.example/v/high.m3u8?s=2") && v.sound.equals("https://video.example/a/128.m3u8") && v.width == 1920 && v.height == 1080);
        v = Hls.best("\ufeff#EXTM3U\r\n#EXT-X-STREAM-INF:BANDWIDTH=1\r\na.m3u8\r\n#EXT-X-STREAM-INF:BANDWIDTH=3\r\nb.m3u8\r\n#EXT-X-STREAM-INF:BANDWIDTH=2\r\nc.m3u8", BASE);
        check(v.url.endsWith("/v/b.m3u8") && v.sound == null);
        String ts = "#EXTM3U\n#EXT-X-TARGETDURATION:11\n#EXTINF:10.2,\nv0.ts?d=1\n#EXTINF:4,title\n../w/v1.ts\n#EXT-X-ENDLIST\n";
        check(Hls.best(ts, BASE) == null);
        StringBuilder sizes = new StringBuilder("#EXTM3U");
        for (int side : new int[]{480, 1080, 720, 1440}) sizes.append("\n#EXT-X-STREAM-INF:BANDWIDTH=").append(side)
                .append(",RESOLUTION=").append(side).append('x').append(side * 2).append('\n').append(side).append(".m3u8");
        for (int[] pair : new int[][]{{0, 1440}, {1080, 1080}, {720, 720}, {1000, 720}, {360, 480}})
            check(Hls.best(sizes.toString(), BASE, pair[0]).width == pair[1]);
        Hls.Media m = Hls.media(ts, BASE);
        check(m.init == null && m.parts.size() == 2 && Math.abs(m.seconds - 14.2) < 1e-6);
        check(m.parts.get(0).url.equals("https://video.example/v/v0.ts?d=1") && m.parts.get(1).url.equals("https://video.example/w/v1.ts") && m.parts.get(1).length == -1);
        m = Hls.media("#EXTM3U\n#EXT-X-MAP:URI=\"f.mp4\",BYTERANGE=\"700@0\"\n#EXTINF:2,\n#EXT-X-BYTERANGE:1000@700\nf.mp4\n#EXTINF:2,\n#EXT-X-BYTERANGE:500\nf.mp4\n#EXT-X-ENDLIST", BASE);
        check(m.init.length == 700 && m.parts.get(0).from == 700 && m.parts.get(1).from == 1700 && m.parts.get(1).length == 500);
        check(Hls.media(ts.replace("#EXTINF:10.2", "#EXT-X-KEY:METHOD=NONE\n#EXT-X-DISCONTINUITY\n#EXTINF:10.2"), BASE).parts.size() == 2);

        for (String key : new String[]{"METHOD=AES-128,URI=\"k\"", "METHOD=SAMPLE-AES,URI=\"skd://drm\",KEYFORMAT=\"com.apple.streamingkeydelivery\"", "URI=\"k\"", ""})
            refused(() -> Hls.media(ts.replace("#EXTINF:4", "#EXT-X-KEY:" + key + "\n#EXTINF:4"), BASE), Download.Problem.RIGHTS);
        refused(() -> Hls.best("#EXTM3U\n#EXT-X-SESSION-KEY:METHOD=SAMPLE-AES\n#EXT-X-STREAM-INF:BANDWIDTH=1\na.m3u8", BASE), Download.Problem.RIGHTS);
        refused(() -> Hls.best("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1,CODECS=\"av01.0\"\na.m3u8", BASE), Download.Problem.UNSUPPORTED);
        refused(() -> Hls.media(ts.replace("#EXT-X-ENDLIST", ""), BASE), Download.Problem.UNSUPPORTED);
        refused(() -> Hls.media(ts.replace("#EXTINF:4", "#EXT-X-DISCONTINUITY\n#EXTINF:4"), BASE), Download.Problem.UNSUPPORTED);
        refused(() -> Hls.media(ts.replace("#EXTINF:4", "#EXT-X-MAP:URI=\"b.mp4\"\n#EXTINF:4"), BASE), Download.Problem.UNSUPPORTED);
        refused(() -> Hls.media(ts.replace("#EXTINF:4", "#EXT-X-GAP\n#EXTINF:4"), BASE), Download.Problem.UNSUPPORTED);
        refused(() -> Hls.media("#EXTM3U\n" + "#EXTINF:1,\na.ts\n".repeat(10_001) + "#EXT-X-ENDLIST", BASE), Download.Problem.FILE);
        for (String bad : new String[]{"", "<html>", "#EXTM3U\n#EXT-X-ENDLIST", "#EXTM3U\n#EXTINF:NaN,\na.ts\n#EXT-X-ENDLIST", "#EXTM3U\n#EXTINF:-1,\na.ts\n#EXT-X-ENDLIST",
                "#EXTM3U\n#EXTINF:1,\n#EXT-X-BYTERANGE:5\na.ts\n#EXT-X-ENDLIST", "#EXTM3U\n#EXTINF:1,\n#EXT-X-BYTERANGE:5@-9\na.ts\n#EXT-X-ENDLIST",
                "#EXTM3U\n#EXTINF:1,\n#EXT-X-BYTERANGE:x@0\na.ts\n#EXT-X-ENDLIST", "#EXTM3U\n#EXTINF:1,\nhttp://a b\n#EXT-X-ENDLIST"})
            refused(() -> Hls.media(bad, BASE), Download.Problem.FILE);

        check(Hls.playlist("https://video.bsky.app/a/720p/video.m3u8?session_id=1") && !Hls.playlist("https://video.bsky.app/a.mp4?x=.m3u8") && !Hls.playlist(null));
        java.io.File out = new java.io.File("never.ts");
        refused(() -> { Hls.fetch("https://evil.example/a.m3u8", "Bluesky", out, null, null); return null; }, Download.Problem.UNSUPPORTED);
        refused(() -> { Hls.fetch("https://video.bsky.app/a.m3u8", "X", out, null, null); return null; }, Download.Problem.UNSUPPORTED);
        check(!out.exists() && !new java.io.File("never.ts.part").exists());
    }

    /** One ADTS frame at 44.1 kHz with size bytes of sound. */
    static byte[] adts(int size, boolean checked) {
        int head = checked ? 9 : 7, length = head + size;
        byte[] frame = new byte[length];
        java.util.Arrays.fill(frame, (byte) 0x21);
        frame[0] = (byte) 0xff;
        frame[1] = (byte) (checked ? 0xf0 : 0xf1);
        frame[2] = 0x50;
        frame[3] = (byte) (0x80 | length >> 11);
        frame[4] = (byte) (length >> 3);
        frame[5] = (byte) (length << 5 | 0x1f);
        frame[6] = (byte) 0xfc;
        return frame;
    }

    static int[] frames(byte[]... parts) throws IOException {
        java.nio.ByteBuffer data = java.nio.ByteBuffer.allocateDirect(100_000);
        for (byte[] part : parts) data.put(part);
        return Hls.frames(data, data.position());
    }

    static void sound() throws IOException {
        check(java.util.Arrays.equals(frames(adts(400, false)), new int[]{7, 400}));
        check(java.util.Arrays.equals(frames(adts(400, false), adts(8000, true), adts(1, false)), new int[]{7, 400, 416, 8000, 8423, 1}));
        byte[][] many = new byte[40][];
        java.util.Arrays.fill(many, adts(300, false));
        int[] found = frames(many);
        check(found.length == 80 && found[78] == 39 * 307 + 7 && found[79] == 300);
        check(frames(new byte[]{0x21, 0x10, 0x04, 0x60, (byte) 0x8c, 0x1c, 0, 0}) == null);
        // MP3 has the same first byte.
        check(frames(new byte[]{(byte) 0xff, (byte) 0xfb, (byte) 0x90, 0x44, 0, 0, 0, 0}) == null);
        check(frames(new byte[3]) == null && frames() == null);
        refused(() -> frames(adts(400, false), new byte[]{0x21}), null);
        refused(() -> frames(adts(400, false), new byte[20]), null);
        refused(() -> frames(java.util.Arrays.copyOf(adts(400, false), 300)), null);
        refused(() -> frames(adts(0, false)), null);
    }

    public static void main(String[] args) throws IOException {
        addresses();
        media();
        playlists();
        sound();
        System.out.println("OK " + count + " site checks");
    }
}
