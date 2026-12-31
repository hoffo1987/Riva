package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** What was asked, what is already on the phone, and what may happen next. No Android calls. */
final class Request {
    /** A file of this request in MediaStore. Addresses stay text, so a row can be read without Android. */
    static final class Piece {
        String uri, mime = "", name = "";
        int width, height;
        long bytes, duration;
    }

    final Download d = new Download();
    /** The address that is read again on a retry. It can be a short link until the first answer. */
    String link;
    String stamp = Sequence.stamp();
    /** Album.kinds() of the first answer. Empty before it. */
    String kinds = "";
    /** Album.ids() of the first answer: the numbers of the stories behind the positions. */
    List<String> ids = new ArrayList<>();
    /** Skip the question about a post already in the archive. */
    boolean again;
    /** Came from a page opened in the in-app browser. */
    boolean browser;
    /** Positions to save. Null until they are known. */
    TreeSet<Integer> picks;
    final TreeMap<Integer, Piece> saved = new TreeMap<>();
    final List<String> uris = new ArrayList<>();
    /** How many times the process ended while this request was running. */
    int falls;
    /** The MediaStore row being written, so a file published just before the end is not saved twice. */
    int openIndex;
    String openUri;

    boolean active() { return d.state.active(); }

    List<Integer> missing() {
        List<Integer> left = new ArrayList<>();
        if (picks != null) for (int index : picks) if (!saved.containsKey(index)) left.add(index);
        return left;
    }

    /** After a lookup: ask, or save everything the post offers. */
    static Download.State next(Album album, boolean ask) {
        boolean asks = !album.safe || album.silent() ||
                AlbumSelection.prompt(album.slides.size(), album.safe, ask) ||
                // Part of the post is missing. Never decide that for the person.
                album.usable() < album.slides.size() && album.linked == 0;
        return asks ? Download.State.CHOOSE : Download.State.SAVING;
    }

    /** What is saved without a question: the story of the link, or everything the post has. */
    void pickAll(Album album) {
        picks = new TreeSet<>();
        for (Album.Slide s : album.slides)
            if (!s.unavailable && (album.linked == 0 || album.linked == s.index)) picks.add(s.index);
    }

    /** Gives a new reading its places. Until something is chosen they mean nothing. From then on each story keeps its own. */
    void place(Album post, String key) {
        if (picks == null) {
            ids = new ArrayList<>();
            kinds = "";
        }
        // A request of an older Riva has the story of the link and nothing around it.
        if (ids.isEmpty() && kinds.length() == 1 && (post.linked > 0 || post.gone)) ids = List.of(key.substring(key.lastIndexOf(':') + 1));
        if (!ids.isEmpty()) post.settle(ids);
        else if (kinds.isEmpty()) ids = post.ids();
    }

    /** The stamp that all these files have in their name, or null. */
    static String stamp(Collection<Piece> files) {
        Set<String> groups = new TreeSet<>();
        for (Piece p : files) {
            Sequence q = Sequence.parse(p.name);
            groups.add(q == null ? "" : q.group);
        }
        String group = groups.size() == 1 ? groups.iterator().next() : "";
        // Between the site and the number of files.
        return group.isEmpty() ? null : group.substring(group.indexOf('_') + 1, group.lastIndexOf('_'));
    }

    /** Whether a new reading still describes the post whose files are already numbered. */
    boolean same(String key, String fresh) {
        if (d.key != null && !d.key.equals(key)) return false;
        if (kinds.isEmpty()) return true;
        if (kinds.length() != fresh.length()) return false;
        for (int i = 0; i < kinds.length(); i++) {
            char a = kinds.charAt(i), b = fresh.charAt(i);
            if (a != b && a != '-' && b != '-') return false;
        }
        return true;
    }

    /** A list that changes with time, like the current stories of a profile, is never "already saved". */
    static boolean lasting(String key) {
        return key != null && !key.startsWith("stories:") && !key.startsWith("highlight:") && !key.startsWith("story:");
    }

    static boolean holds(String kinds, Set<Integer> have) {
        boolean any = false;
        for (int i = 0; i < kinds.length(); i++) {
            if (kinds.charAt(i) == '-') continue;
            if (!have.contains(i + 1)) return false;
            any = true;
        }
        return any;
    }

    /** All positions of a post, when its length is all that is known. */
    static boolean holds(int count, Set<Integer> have) {
        if (count < 1) return false;
        for (int i = 1; i <= count; i++) if (!have.contains(i)) return false;
        return true;
    }

    Download.State ending() {
        if (picks != null && !picks.isEmpty() && missing().isEmpty()) return Download.State.DONE;
        return saved.isEmpty() ? Download.State.FAILED : Download.State.PARTIAL;
    }

    /**
     * The process that was working on this row is gone. It goes back in line, except when it
     * already ended twice in the middle: the third time the request itself may be the reason.
     */
    void revive() {
        d.step = Download.Step.NONE;
        d.bytes = d.speed = 0;
        d.size = -1;
        if (!d.state.active()) return;
        if (d.state == Download.State.LOOKING || d.state == Download.State.SAVING) falls++;
        if (falls > 2) {
            d.state = ending();
            if (d.state != Download.State.DONE) d.problem = Download.Problem.INTERRUPTED;
        } else {
            d.state = Download.State.QUEUED;
            d.problem = Download.Problem.NONE;
        }
    }

    /** Bytes per second. A burst or a pause bends the figure over a couple of seconds instead of replacing it. */
    static long speed(long before, long bytes, long millis) {
        if (millis <= 0 || bytes < 0) return before;
        double now = bytes * 1000.0 / millis;
        if (before <= 0) return Math.round(now);
        return Math.round(before + (now - before) * (1 - Math.exp(-millis / 2000.0)));
    }

    /** No tracking, no signature: the address shown to the person and kept next to the file. */
    static String clean(String page) {
        String key = Links.mediaKey(page);
        // What follows a story only tells who shared it. A highlight needs it to name one story.
        if (key != null && key.startsWith("stor") && page.indexOf('?') > 0) return page.substring(0, page.indexOf('?'));
        if (key == null || !(key.startsWith("post:") || key.startsWith("tt:")) || Links.isStory(page)) return page;
        int end = page.length();
        for (char mark : new char[]{'?', '#'}) if (page.indexOf(mark) >= 0) end = Math.min(end, page.indexOf(mark));
        return page.substring(0, end);
    }

    static String brief(String text, int limit) {
        if (text == null) return "";
        String line = text.trim();
        if (line.length() <= limit) return line;
        int end = Character.isHighSurrogate(line.charAt(limit - 1)) ? limit - 1 : limit;
        return line.substring(0, end).trim();
    }

    String pack() throws JSONException {
        JSONObject o = new JSONObject().put("origin", d.origin).put("page", d.page).put("key", d.key)
                .put("author", d.author).put("caption", d.caption).put("state", d.state.name())
                .put("problem", d.problem.name()).put("need", d.need.name()).put("position", d.position).put("total", d.total)
                .put("video", d.video).put("silent", d.silent).put("reduced", d.reduced).put("marked", d.marked)
                .put("fit", d.fit).put("shared", d.shared).put("created", d.created).put("updated", d.updated)
                .put("link", link).put("stamp", stamp).put("kinds", kinds).put("again", again)
                .put("browser", browser).put("falls", falls).put("openIndex", openIndex).put("openUri", openUri);
        if (picks != null) o.put("picks", new JSONArray(picks));
        if (!ids.isEmpty()) o.put("ids", new JSONArray(ids));
        if (!uris.isEmpty()) o.put("uris", new JSONArray(uris));
        JSONArray files = new JSONArray();
        for (int index : saved.keySet()) {
            Piece p = saved.get(index);
            files.put(new JSONObject().put("index", index).put("uri", p.uri).put("mime", p.mime).put("name", p.name)
                    .put("width", p.width).put("height", p.height).put("bytes", p.bytes).put("duration", p.duration));
        }
        return o.put("saved", files).toString();
    }

    /** Throws on anything unexpected. The caller drops that row and goes on with the others. */
    static Request unpack(long id, String text) throws JSONException {
        JSONObject o = new JSONObject(text);
        Request r = new Request();
        Download d = r.d;
        d.id = id;
        d.origin = o.getString("origin");
        d.page = text(o, "page");
        d.key = text(o, "key");
        d.author = o.optString("author");
        d.caption = o.optString("caption");
        try {
            d.state = Download.State.valueOf(o.getString("state"));
            d.problem = Download.Problem.valueOf(o.optString("problem", "NONE"));
            d.need = PublicPost.Story.valueOf(o.optString("need", "NONE"));
        } catch (IllegalArgumentException unknown) { throw new JSONException("state"); }
        d.position = o.optInt("position");
        d.total = o.optInt("total");
        d.video = o.optBoolean("video");
        d.silent = o.optBoolean("silent");
        d.reduced = o.optBoolean("reduced");
        d.marked = o.optBoolean("marked");
        d.fit = o.optInt("fit");
        d.shared = o.optBoolean("shared");
        d.created = o.optLong("created");
        d.updated = o.optLong("updated");
        r.link = text(o, "link");
        r.stamp = o.getString("stamp");
        r.kinds = o.optString("kinds");
        r.again = o.optBoolean("again");
        r.browser = o.optBoolean("browser");
        r.falls = o.optInt("falls");
        r.openIndex = o.optInt("openIndex");
        r.openUri = text(o, "openUri");
        JSONArray picks = o.optJSONArray("picks");
        if (picks != null) {
            r.picks = new TreeSet<>();
            for (int i = 0; i < picks.length(); i++) r.picks.add(picks.getInt(i));
        }
        JSONArray ids = o.optJSONArray("ids");
        for (int i = 0; ids != null && i < ids.length(); i++) r.ids.add(ids.getString(i));
        JSONArray uris = o.optJSONArray("uris");
        for (int i = 0; uris != null && i < uris.length(); i++) r.uris.add(uris.getString(i));
        JSONArray files = o.getJSONArray("saved");
        for (int i = 0; i < files.length(); i++) {
            JSONObject f = files.getJSONObject(i);
            Piece p = new Piece();
            p.uri = f.getString("uri");
            p.mime = f.optString("mime");
            p.name = f.optString("name");
            p.width = f.optInt("width");
            p.height = f.optInt("height");
            p.bytes = f.optLong("bytes");
            p.duration = f.optLong("duration");
            r.saved.put(f.getInt("index"), p);
        }
        if (!d.local() && r.link == null) throw new JSONException("link");
        return r;
    }

    private static String text(JSONObject o, String name) {
        return o.isNull(name) ? null : o.optString(name);
    }

    /** Files the person deleted are neither saved nor missing any more. */
    boolean drop(Collection<String> removed) {
        boolean changed = false;
        for (Integer index : new ArrayList<>(saved.keySet())) if (removed.contains(saved.get(index).uri)) {
            saved.remove(index);
            if (picks != null) picks.remove(index);
            changed = true;
        }
        return changed;
    }
}
