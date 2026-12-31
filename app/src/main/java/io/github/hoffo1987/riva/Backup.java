package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The story of the archive as plain text: who made each file, its caption, its public link, whether it is a favorite.
 * No pictures, no addresses of files, nothing about a sign-in. No Android calls: Copies does the rest.
 */
final class Backup {
    /** Raised when an older Riva could misread the file. */
    private static final int FORMAT = 1;
    private static final int MOST = 100_000;
    /** Levels in a copy, with some to spare, and values: a file has at most a dozen. */
    private static final int DEEP = 8, VALUES = 12 * MOST;

    static final class Entry {
        /** File name, site, and what the site said about the post. page is a clean public address or null. */
        String name = "", origin = "Import", author = "", caption = "", page;
        int index, count;
        long bytes, saved, taken;
        boolean liked;

        String key() { return page == null ? null : Links.mediaKey(page); }
        /** It can be asked to the site again. Stories end, and a list of stories is never the same twice. */
        boolean lasting() { return page != null && !Links.isStory(page) && Request.lasting(key()); }
    }

    static final class Unreadable extends Exception {
        final boolean newer;
        Unreadable(boolean newer) { super(newer ? "newer" : "content"); this.newer = newer; }
    }

    private Backup() {}

    static String write(List<Entry> all, long now) throws JSONException {
        JSONArray files = new JSONArray();
        for (Entry e : all) {
            JSONObject o = new JSONObject().put("name", e.name).put("site", e.origin);
            if (!e.author.isEmpty()) o.put("author", e.author);
            if (!e.caption.isEmpty()) o.put("caption", e.caption);
            String page = page(e.page, e.origin);
            if (page != null) o.put("page", page);
            if (e.count > 0) o.put("index", e.index).put("count", e.count);
            if (e.bytes > 0) o.put("bytes", e.bytes);
            if (e.saved > 0) o.put("saved", Instant.ofEpochMilli(e.saved).toString());
            if (e.taken > 0) o.put("taken", Instant.ofEpochMilli(e.taken).toString());
            if (e.liked) o.put("favorite", true);
            files.put(o);
        }
        return new JSONObject().put("app", "Riva").put("format", FORMAT).put("made", Instant.ofEpochMilli(now).toString())
                .put("files", files).toString(1);
    }

    /** The file can come from anywhere: what does not hold up is left out, one file at a time. */
    static List<Entry> read(String text) throws Unreadable {
        if (!modest(text)) throw new Unreadable(false);
        List<Entry> all = new ArrayList<>();
        try {
            JSONObject top = new JSONObject(text.startsWith("\ufeff") ? text.substring(1) : text);
            if (!"Riva".equals(top.optString("app"))) throw new Unreadable(false);
            if (top.getInt("format") > FORMAT) throw new Unreadable(true);
            JSONArray files = top.getJSONArray("files");
            Map<String, Entry> seen = new HashMap<>();
            for (int i = 0; i < files.length() && all.size() < MOST; i++) {
                Entry e = entry(files.optJSONObject(i));
                if (e != null && seen.put(e.name, e) == null) all.add(e);
            }
        } catch (JSONException | StackOverflowError | OutOfMemoryError broken) { throw new Unreadable(false); }
        return all;
    }

    /** Looked at before the parser: it goes down one call for each level, and turns every value into an object. */
    private static boolean modest(String text) {
        int depth = 0, values = 0;
        boolean string = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (string && c == '\\') { i++; continue; }
            if (c == '"') string = !string;
            if (string) continue;
            boolean opens = c == '{' || c == '[';
            if (opens && ++depth > DEEP || (opens || c == ',' || c == ';') && ++values > VALUES) return false;
            if (c == '}' || c == ']') depth--;
        }
        return true;
    }

    private static Entry entry(JSONObject o) {
        if (o == null) return null;
        Entry e = new Entry();
        e.name = line(o, "name", 255);
        if (e.name.isEmpty() || e.name.indexOf('/') >= 0) return null;
        e.origin = known(o.optString("site"));
        e.author = line(o, "author", 100);
        e.caption = Request.brief(o.optString("caption").replace("\0", ""), 300);
        e.page = page(o.optString("page"), e.origin);
        int index = o.optInt("index"), count = o.optInt("count");
        if (index > 0 && index <= count && count <= 100) { e.index = index; e.count = count; }
        e.bytes = Math.max(0, o.optLong("bytes"));
        e.saved = time(o.optString("saved"));
        e.taken = time(o.optString("taken"));
        e.liked = o.optBoolean("favorite");
        return e;
    }
    private static String line(JSONObject o, String key, int limit) {
        return Request.brief(o.optString(key).replaceAll("\\p{Cntrl}", ""), limit);
    }
    private static long time(String text) {
        try { return Math.max(0, Instant.parse(text).toEpochMilli()); }
        catch (java.time.DateTimeException | ArithmeticException none) { return 0; }
    }
    static String known(String site) {
        if ("Instagram".equals(site) || "TikTok".equals(site)) return site;
        for (Sites.Site s : Sites.ALL) if (s.name.equals(site)) return site;
        return "Import";
    }

    /** The shortest address that still names the same post. A question mark is where people's marks and signatures live. */
    static String page(String page, String origin) {
        String key = Links.mediaKey(page);
        if (key == null || !origin.equals(Links.origin(page))) return null;
        int end = page.length();
        for (char mark : new char[]{'?', '#'}) if (page.indexOf(mark) >= 0) end = Math.min(end, page.indexOf(mark));
        String bare = page.substring(0, end);
        if (key.equals(Links.mediaKey(bare)) && Links.isStory(bare) == Links.isStory(page)) return bare;
        // The number of the post is in the question itself: only that part is kept.
        StringBuilder keep = new StringBuilder();
        String query = page.substring(end).replaceFirst("#.*", "");
        for (String part : query.isEmpty() ? new String[0] : query.substring(1).split("&"))
            if (part.matches("(?:v|story_media_id|story_type|aweme_type)=[0-9_]{1,50}")) keep.append(keep.length() == 0 ? '?' : '&').append(part);
        String brief = bare + keep;
        return key.equals(Links.mediaKey(brief)) ? brief : null;
    }

    private static final Pattern TWIN = Pattern.compile(" ?\\([0-9]{1,3}\\)(?=\\.[A-Za-z0-9]{1,5}$)");
    /** Android adds a number to a name that already exists, as when a file is imported back. */
    static String plain(String name) { return name == null ? "" : TWIN.matcher(name).replaceFirst(""); }

    /** Whether e was written for this very file. */
    static boolean named(Entry e, String name, long bytes) { return plain(e.name).equals(plain(name)) && (e.bytes == 0 || e.bytes == bytes); }
    /** Whether e tells the story of a file with this name and size, or of the same place in the same post. */
    static boolean same(Entry e, String name, long bytes, String key, int index) {
        if (named(e, name, bytes)) return true;
        return key != null && Request.lasting(key) && e.index == index && index > 0 && key.equals(e.key());
    }
}
