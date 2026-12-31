package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/** The media a post offers, already verified against the link the person shared. */
final class Album {
    static final class Slide {
        /** 1-based position in the post. It survives partial selections and ends up in the file name. */
        int index;
        /** Number of a story, or empty. What is online around it changes, so its place alone does not name it. */
        String id = "";
        /** When it was published, in milliseconds, or 0. */
        long taken;
        boolean video;
        /** Best address first. fallback holds watermarked copies, tried only when nothing else works. */
        final List<String> urls = new ArrayList<>(), fallback = new ArrayList<>();
        /** Separate sound for sites that split the two tracks. Merged on the device. */
        final List<String> sound = new ArrayList<>();
        String preview = "";
        int width, height, compare = 1;
        long bytes = -1, duration;
        boolean silent, selected, unavailable;
        InstagramLookup.Original original;
        /** TikTok says that the sound is the author's. */
        boolean own;
    }

    String origin = "", page, agent, author = "", caption = "";
    Visit visit;
    final List<Slide> slides = new ArrayList<>();
    String stamp = Sequence.stamp();
    /** One identified post, asked for explicitly: a lone file may start without another tap. */
    boolean safe;
    /** The place of the story that the link names among the others of that person. 0 when it names none. */
    int linked;
    /** The link names a story that is gone. The slides are what is still there. */
    boolean gone;
    /** Slide.index of those whose file is already in the archive. */
    final Set<Integer> saved = new HashSet<>();

    int usable() {
        int n = 0;
        for (Slide s : slides) if (!s.unavailable) n++;
        return n;
    }

    Slide slide(int index) {
        for (Slide s : slides) if (s.index == index) return s;
        return null;
    }

    /** One letter per position: v, p, or - when the site does not give that file. */
    String kinds() {
        StringBuilder text = new StringBuilder();
        for (Slide s : slides) text.append(s.unavailable ? '-' : s.video ? 'v' : 'p');
        return text.toString();
    }

    boolean silent() { return slides.size() == 1 && slides.get(0).silent; }

    /**
     * A second boundary behind the readers and the in-app browser. A malformed or partial
     * list is refused as a whole, so positions never shift and nothing starts by itself.
     */
    static Album of(JSONArray items, String origin, String page, String agent, boolean automatic,
                    InstagramLookup.Original original) {
        boolean story = Links.isStory(page);
        if (origin == null || !origin.equals(Links.origin(page)) || items == null ||
                items.length() < 1 || items.length() > (story ? 100 : 35)) return null;
        boolean direct = PublicPost.AGENT.equals(agent);
        Album album = new Album();
        album.origin = origin;
        album.page = page;
        album.agent = agent;
        Set<String> seen = new HashSet<>();
        int visible = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject raw = items.optJSONObject(i);
            if (raw == null) return null;
            Slide s = new Slide();
            s.index = i + 1;
            s.video = "video".equals(raw.optString("kind"));
            if (story && InstagramSeries.number(raw.optString("story"))) {
                s.id = raw.optString("story");
                s.taken = Math.max(0, raw.optLong("taken")) * 1000;
            }
            s.selected = raw.optBoolean("visible");
            if (s.selected) visible++;
            album.slides.add(s);
            String url = raw.optString("url");
            if (raw.optBoolean("unavailable")) {
                s.unavailable = true;
                s.selected = false;
                continue;
            }
            String kind = s.video ? "video" : "image";
            int limit = MediaStoreIO.variantLimit(kind, origin);
            collect(s.fallback, raw.optJSONArray("fallback"), origin, limit);
            // TikTok may give nothing but the copy with a watermark. That is still the whole post.
            boolean marked = url.isEmpty() && !s.fallback.isEmpty();
            if (!marked && !MediaStoreIO.allowed(url, origin) || !seen.add(marked ? s.fallback.get(0) : url) ||
                    !(s.video || "image".equals(raw.optString("kind")))) return null;
            if (!marked) s.urls.add(url);
            collect(s.urls, raw.optJSONArray("urls"), origin, limit);
            s.fallback.removeAll(s.urls);
            String poster = raw.optString(s.video ? "poster" : "thumbnail", s.video ? "" : url);
            s.preview = MediaStoreIO.allowed(poster, origin) ? poster : s.video ? "" : url;
            s.silent = raw.optBoolean("silent") && s.video && items.length() == 1 &&
                    "Instagram".equals(origin) && direct;
            if (!s.silent && s.video && items.length() == 1 && "Instagram".equals(origin) && direct)
                s.original = original;
            s.own = raw.optBoolean("own") && "TikTok".equals(origin) && direct;
            s.compare = "TikTok".equals(origin) ? s.urls.size() : raw.optInt("compare", 1);
            int w = raw.optInt("width"), h = raw.optInt("height");
            if (w > 0 && h > 0 && Math.max(w, h) <= 65535) { s.width = w; s.height = h; }
            s.bytes = raw.optLong("bytes", raw.optLong("size", -1));
        }
        if (album.usable() == 0) return null;
        String[] key = String.valueOf(Links.mediaKey(page)).split(":", -1);
        if (story && key.length == 3) {
            for (Slide s : album.slides) if (s.id.equals(key[2])) album.linked = s.index;
            album.gone = album.linked == 0 && !album.slides.get(0).id.isEmpty();
        }
        boolean marked = false;
        for (Slide s : album.slides) marked |= s.selected;
        if (!marked) for (Slide s : album.slides) if (!s.unavailable) { s.selected = true; break; }
        album.safe = automatic && Links.mediaKey(page) != null && visible == 1 && (!story || direct) && !album.gone;
        return album;
    }

    /** The number of every slide, or nothing when the site gives them no number of their own. */
    List<String> ids() {
        List<String> all = new ArrayList<>();
        for (Slide s : slides) if (s.id.isEmpty()) return new ArrayList<>(); else all.add(s.id);
        return all;
    }

    /**
     * Puts a new reading back in the places of the first one. Stories come and go by the hour: the ones that are
     * gone leave a hole and the new ones stay out, so a choice that was made keeps its meaning.
     */
    void settle(List<String> places) {
        List<Slide> fresh = new ArrayList<>(slides);
        slides.clear();
        linked = 0;
        for (String id : places) {
            Slide slide = null;
            for (Slide s : fresh) if (s.id.equals(id)) slide = s;
            if (slide == null) {
                slide = new Slide();
                slide.id = id;
                slide.unavailable = true;
            }
            slides.add(slide);
            slide.index = slides.size();
        }
        String[] key = String.valueOf(Links.mediaKey(page)).split(":", -1);
        if (key.length == 3) for (Slide s : slides) if (s.id.equals(key[2])) linked = s.index;
    }

    private static void collect(List<String> into, JSONArray urls, String origin, int limit) {
        for (int n = 0; urls != null && n < Math.min(urls.length(), 32) && into.size() < limit; n++) {
            String url = urls.optString(n);
            if (MediaStoreIO.allowed(url, origin) && !into.contains(url)) into.add(url);
        }
    }

    /** The same boundary for an album built by another reader. */
    boolean vet(String site) {
        if (!site.equals(origin) || !site.equals(Links.origin(page)) || slides.isEmpty() || slides.size() > 100) return false;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < slides.size(); i++) {
            Slide s = slides.get(i);
            s.index = i + 1;
            for (List<String> urls : List.of(s.urls, s.fallback, s.sound))
                for (Iterator<String> it = urls.iterator(); it.hasNext();)
                    if (!MediaStoreIO.allowed(it.next(), site)) it.remove();
            if (s.urls.isEmpty() && s.fallback.isEmpty()) s.unavailable = true;
            else if (!s.unavailable && !seen.add(s.urls.isEmpty() ? s.fallback.get(0) : s.urls.get(0))) return false;
            if (!MediaStoreIO.allowed(s.preview, site)) s.preview = "";
        }
        safe = Links.mediaKey(page) != null;
        return usable() > 0;
    }
}
