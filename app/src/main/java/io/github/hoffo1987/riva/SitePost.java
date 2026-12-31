package io.github.hoffo1987.riva;

import android.content.Context;
import android.util.Log;

import com.chaquo.python.Python;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** One public post of the sites in Sites. riva_sites.py reads it, this class trusts none of its addresses. */
final class SitePost {
    static final class Failure extends IOException {
        final Download.Problem problem;
        Failure(Download.Problem problem) { super(problem.name()); this.problem = problem; }
    }

    private static final int MAX_SLIDES = 100, MAX_CHOICES = 12, MAX_SIDE = 16384;
    private static final long MAX_BYTES = 1L << 40, MAX_TIME = 24L * 3600 * 1000;
    private static final Set<Album.Slide> REDUCED =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    /** Short side of each version, where the site declares it. */
    private static final Map<Album.Slide, Map<String,Integer>> SIDES = Collections.synchronizedMap(new WeakHashMap<>());

    private SitePost() {}

    /** The site has a better version, but not at an address this app may read without an account. */
    static boolean reduced(Album.Slide slide) { return REDUCED.contains(slide); }

    static Map<String,Integer> sides(Album.Slide slide) { return SIDES.getOrDefault(slide, Collections.emptyMap()); }

    /** Worker thread. Takes at most 45 seconds and cannot be interrupted while Python is reading. */
    static Album resolve(Context c, String link) throws Failure {
        if (Sites.key(link) == null) throw new Failure(Download.Problem.UNSUPPORTED);
        String found;
        try {
            Core.prepare(c);
            found = Python.getInstance().getModule("riva_sites")
                    .callAttr("resolve", link, PublicPost.AGENT).toString();
        } catch (Exception | LinkageError unavailable) {
            // No exception text: Python tracebacks could contain the post or CDN URLs.
            Log.w("RivaSites", "Reader (" + unavailable.getClass().getSimpleName() + ")");
            throw new Failure(Download.Problem.SITE);
        }
        return read(found, link);
    }

    static Album read(String json, String link) throws Failure {
        try {
            JSONObject post = new JSONObject(json);
            if (post.has("problem")) throw new Failure(problem(post.getString("problem")));
            Album album = new Album();
            album.page = post.getString("page");
            if (!Links.matches(link, album.page)) throw new Failure(Download.Problem.CHANGED);
            album.origin = post.getString("site");
            if (!album.origin.equals(Sites.origin(Sites.plain(album.page).getHost()))) throw new Failure(Download.Problem.SITE);
            album.agent = PublicPost.AGENT;
            album.author = post.optString("author");
            album.caption = post.optString("caption");
            JSONArray entries = post.getJSONArray("entries");
            for (int i = 0; i < entries.length() && i < MAX_SLIDES; i++)
                album.slides.add(slide(entries.getJSONObject(i), i + 1, album.origin));
            if (album.usable() == 0) throw new Failure(Download.Problem.UNSUPPORTED);
            return album;
        } catch (JSONException invalid) { throw new Failure(Download.Problem.SITE); }
    }

    private static Album.Slide slide(JSONObject entry, int index, String origin) throws JSONException {
        Album.Slide slide = new Album.Slide();
        slide.index = index;
        slide.video = "video".equals(entry.getString("kind"));
        String preview = Sites.address(entry.optString("preview"), origin);
        if (preview != null) slide.preview = preview;
        slide.duration = Math.min(Math.max(0, entry.optLong("duration")), MAX_TIME);
        JSONArray choices = entry.getJSONArray("choices");
        // Not slide.silent: that one stands for music the site withholds, and these files never had a sound.
        boolean mute = false;
        Map<String,Integer> sides = new HashMap<>();
        for (int i = 0; i < choices.length() && i < MAX_CHOICES; i++) {
            JSONObject choice = choices.getJSONObject(i);
            String url = Sites.address(choice.getString("url"), origin);
            JSONArray tracks = choice.optJSONArray("sound");
            boolean split = tracks != null && tracks.length() > 0;
            if (url == null) continue;
            if (slide.urls.isEmpty()) {
                if (split) add(tracks, slide.sound, origin);
                if (split && slide.sound.isEmpty()) continue;
                slide.width = side(choice, "width");
                slide.height = side(choice, "height");
                mute = choice.optBoolean("silent");
                long bytes = choice.optLong("bytes");
                if (bytes > 0 && bytes < MAX_BYTES) slide.bytes = bytes;
            // sound belongs to every address of a slide, so complete files and lone pictures never mix.
            } else if (split == slide.sound.isEmpty() || choice.optBoolean("silent") != mute) continue;
            if (!slide.urls.contains(url)) slide.urls.add(url);
            int w = side(choice, "width"), h = side(choice, "height");
            if (w + h > 0) sides.putIfAbsent(url, w == 0 || h == 0 ? w + h : Math.min(w, h));
        }
        if (!sides.isEmpty()) SIDES.put(slide, sides);
        slide.unavailable = slide.urls.isEmpty();
        // The only public copy has the mark of the site on it.
        if (entry.optBoolean("marked")) {
            slide.fallback.addAll(slide.urls);
            slide.urls.clear();
        }
        if (entry.optBoolean("reduced")) REDUCED.add(slide);
        return slide;
    }

    private static void add(JSONArray from, List<String> to, String origin) throws JSONException {
        for (int i = 0; i < from.length() && i < MAX_CHOICES; i++) {
            String url = Sites.address(from.getString(i), origin);
            if (url != null && !to.contains(url)) to.add(url);
        }
    }

    private static int side(JSONObject choice, String name) {
        int value = choice.optInt(name);
        return value > 0 && value <= MAX_SIDE ? value : 0;
    }

    private static Download.Problem problem(String name) {
        try { return Download.Problem.valueOf(name); }
        catch (IllegalArgumentException unknown) { return Download.Problem.SITE; }
    }
}
