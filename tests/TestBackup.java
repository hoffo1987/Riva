package io.github.hoffo1987.riva;
import java.util.*;

public final class TestBackup {
    private static int count;
    static void expect(boolean v) { if (!v) throw new AssertionError("case " + count); ++count; }
    static Backup.Entry entry(String name, String site, String page) {
        Backup.Entry e = new Backup.Entry();
        e.name = name;
        e.origin = site;
        e.page = page;
        return e;
    }
    static void refused(String text, boolean newer) {
        try { Backup.read(text); throw new AssertionError("read " + text); }
        catch (Backup.Unreadable e) { expect(e.newer == newer); }
    }
    public static void main(String[] args) throws Exception {
        Backup.Entry a = entry("Instagram_20260101_101010_123_002of003.jpg", "Instagram", "https://www.instagram.com/p/Cabc123XYZ_/?igsh=secret&utm_source=x");
        a.author = "luna.mare";
        a.caption = "Il molo\ndi sera";
        a.index = 2;
        a.count = 3;
        a.bytes = 1234;
        a.saved = 1760000000123L;
        a.liked = true;
        Backup.Entry b = entry("X_20260102_101010_123.mp4", "X", "https://x.com/porto/status/1234567890?s=20&t=secret");
        // An address of the file itself must never get into the copy.
        Backup.Entry c = entry("TikTok_1.mp4", "TikTok", "https://v16-webapp.tiktok.com/video/tos/x/?expire=1&signature=secret");
        String text = Backup.write(Arrays.asList(a, b, c), 1767000000000L);
        expect(!text.contains("secret") && !text.contains("igsh") && !text.contains("signature"));
        List<Backup.Entry> back = Backup.read(text);
        expect(back.size() == 3);
        Backup.Entry x = back.get(0);
        expect(x.name.equals(a.name) && x.author.equals(a.author) && x.caption.equals(a.caption) && x.index == 2 && x.count == 3);
        expect(x.bytes == 1234 && x.saved == a.saved && x.liked && x.origin.equals("Instagram"));
        expect(x.page.equals("https://www.instagram.com/p/Cabc123XYZ_/") && x.key().equals("post:Cabc123XYZ_") && x.lasting());
        expect(back.get(1).page.equals("https://x.com/porto/status/1234567890") && !back.get(1).liked);
        expect(back.get(2).page == null && !back.get(2).lasting());
        expect(Backup.write(back, 1767000000000L).equals(text));

        // Where the question itself names the post, only that part stays.
        expect("https://www.facebook.com/watch?v=1234567890".equals(Backup.page("https://www.facebook.com/watch?ref=saved&v=1234567890&x=secret", "Facebook")));
        String highlight = "https://www.instagram.com/stories/highlights/17890012345678901/";
        expect((highlight + "?story_media_id=3012345678901234567").equals(Backup.page(highlight + "?igsh=secret&story_media_id=3012345678901234567", "Instagram")));
        expect(highlight.equals(Backup.page(highlight + "?igsh=secret", "Instagram")));
        expect(Backup.page("https://www.youtube.com/watch?v=abcdefghijk", "YouTube") == null);
        expect(Backup.page("https://x.com/porto/status/1234567890", "Instagram") == null);
        expect(Backup.page("https://vm.tiktok.com/ZMabcdef/", "TikTok") == null);

        // Anything can be in the file.
        String head = "{\"app\":\"Riva\",\"format\":1,\"files\":[";
        back = Backup.read("\ufeff" + head + "7,null,{},{\"name\":\"../a.jpg\"},{\"name\":\"a.jpg\",\"site\":\"YouTube\",\"index\":9,\"count\":2,\"bytes\":-5," +
                "\"saved\":\"never\",\"author\":\"a\\u0000b\\n\"},{\"name\":\"a.jpg\",\"site\":\"X\"}]}");
        expect(back.size() == 1);
        x = back.get(0);
        expect(x.origin.equals("Import") && x.index == 0 && x.count == 0 && x.bytes == 0 && x.saved == 0 && x.author.equals("ab"));
        refused("", false);
        refused("[1]", false);
        refused("{\"hello\":1}", false);
        refused("{\"app\":\"Riva\"}", false);
        refused("{\"app\":\"Riva\",\"format\":1}", false);
        refused("{\"app\":\"Riva\",\"format\":2,\"files\":[]}", true);
        // Too deep or too full to be a copy: refused before anything is built. Brackets inside a caption do not count.
        refused(head + "[".repeat(100_000) + "]".repeat(100_000) + "]}", false);
        refused(head + "[],".repeat(2_000_000) + "[]]}", false);
        refused(head + "1,".repeat(2_000_000) + "1]}", false);
        refused(head + "1;".repeat(2_000_000) + "1]}", false);
        refused("\0\1\2 {[".repeat(1_000_000), false);
        expect(Backup.read(head + "{\"name\":\"b.jpg\",\"caption\":\"" + "\\\"[{,".repeat(50) + "\"}]}").get(0).caption.startsWith("\"[{,\"[{,"));

        // The same file, imported back next to the old one or with another content.
        expect(Backup.plain("Instagram_1_001of002 (1).jpg").equals("Instagram_1_001of002.jpg"));
        expect(Backup.plain("a (b).jpg").equals("a (b).jpg") && Backup.plain(null).isEmpty());
        expect(Backup.same(a, "Instagram_20260101_101010_123_002of003 (1).jpg", 1234, null, 0));
        expect(!Backup.same(a, a.name, 99, null, 0));
        // Two files of one post: only one of them is the file of the copy.
        expect(Backup.named(a, "Instagram_20260101_101010_123_002of003 (1).jpg", 1234) && !Backup.named(a, "Instagram_20270101_101010_123_002of003.jpg", 1234));
        // The same post saved again gets a new name.
        expect(Backup.same(a, "Instagram_20270101_101010_123_002of003.jpg", 99, "post:Cabc123XYZ_", 2));
        expect(!Backup.same(a, "Instagram_20270101_101010_123_001of003.jpg", 99, "post:Cabc123XYZ_", 1));
        expect(!entry("s.jpg", "Instagram", "https://www.instagram.com/stories/luna/").lasting());
        System.out.println("OK " + count + " backup checks");
    }
}
