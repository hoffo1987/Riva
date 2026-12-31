package io.github.hoffo1987.riva;

public final class TestUpdates {
    private static int count;
    private static final String HOME = "https://github.com/hoffo1987/Riva";
    static void expect(int status, String text, String now, Updates.Result wanted, String page) {
        String[] found = new String[2];
        Updates.Result r = Updates.read(status, text, now, HOME, found);
        if (r != wanted || page != null && !page.equals(found[1])) throw new AssertionError("case " + count + " " + r + " " + found[1]);
        ++count;
    }
    static String tag(String tag) { return "{\"tag_name\":\"" + tag + "\",\"html_url\":\"https://example.com/\"}"; }
    public static void main(String[] args) {
        expect(404, "", "3.0.0", Updates.Result.NONE, null);
        expect(403, "", "3.0.0", Updates.Result.BUSY, null);
        expect(500, "", "3.0.0", Updates.Result.BUSY, null);
        expect(301, "", "3.0.0", Updates.Result.BUSY, null);
        expect(200, tag("v3.0.0"), "3.0.0", Updates.Result.SAME, null);
        expect(200, tag("3.0"), "3.0.0", Updates.Result.SAME, null);
        expect(200, tag("v2.6.0"), "3.0.0", Updates.Result.SAME, null);
        // The page is built here: the address in the answer is not used.
        expect(200, tag("v3.0.1"), "3.0.0", Updates.Result.NEWER, HOME + "/releases/tag/v3.0.1");
        expect(200, tag("v3.10.0"), "3.9.0-debug", Updates.Result.NEWER, HOME + "/releases/tag/v3.10.0");
        expect(200, tag("nightly/../../x"), "3.0.0", Updates.Result.BUSY, null);
        expect(200, "{}", "3.0.0", Updates.Result.BUSY, null);
        expect(200, "<html>", "3.0.0", Updates.Result.BUSY, null);
        System.out.println("OK " + count + " version checks");
    }
}
