package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the stories that a page or an answer of Instagram really holds. Data is found by the name of
 * its container, never by its path, which changes every few months. One story is judged by itself. A
 * whole series is refused when something says that it is only a part.
 */
final class InstagramSeries {
    private static final int LARGEST = 8 * 1024 * 1024, LIMIT = 100;
    private static final Pattern SCRIPT = Pattern.compile("(?is)<script\\b[^<>]*+>(.*?)</script\\s*>");
    private static final Pattern ASSIGNMENT = Pattern.compile("^window\\._sharedData\\s*=\\s*");
    private static final Pattern NUMBER = Pattern.compile("[1-9][0-9]{0,22}");

    /** What the public page of a person says without an account. */
    static final class Profile {
        /** Number of the profile, or null. */
        String pk;
        /** Null when it does not say. */
        Boolean closed;
        /** Time of the newest live story in seconds, 0 when there is none, -1 when it does not say. */
        long latest = -1;
    }

    private final String username, highlight, story, known;
    private final InstagramLookup.Notes notes;
    /** The numbers of the stories in rows. */
    Set<String> ids;
    /** The number of the person they belong to. */
    String keeper;
    private boolean container, met, invalid;
    /** Reads what surrounds one story. A part of the series is still something to choose from. */
    private boolean loose;
    JSONArray rows;
    /** Instagram states that this content cannot be saved. */
    boolean reserved;
    /** Whether the profile is private, or null when the answer does not say. */
    Boolean closed;

    private InstagramSeries(String key, String owner, InstagramLookup.Notes notes) {
        String[] parts = key == null || key.length() > 80 ? new String[0] : key.split(":", -1);
        boolean third = parts.length == 3 && number(parts[2]);
        this.notes = notes;
        known = owner;
        highlight = (parts.length == 2 || third) && "highlight".equals(parts[0]) && number(parts[1]) ? parts[1] : null;
        username = (parts.length == 2 && "stories".equals(parts[0]) || third && "story".equals(parts[0])) &&
                Links.validUser(parts[1]) ? parts[1] : null;
        story = third && (highlight != null || username != null) ? parts[2] : null;
    }

    static JSONArray parse(String html, String key) throws Exception {
        return parse(html, key, new InstagramLookup.Notes() {});
    }

    static JSONArray parse(String html, String key, InstagramLookup.Notes notes) throws Exception {
        return read(html, key, null, notes).rows;
    }

    /** owner is the number of the profile when another page already gave it, or null. */
    static InstagramSeries read(String text, String key, String owner, InstagramLookup.Notes notes) {
        InstagramSeries series = new InstagramSeries(key, owner, notes);
        series.scan(text);
        return series;
    }

    private void scan(String text) {
        if (username == null && highlight == null) return;
        documents(text, document -> {
            try { visit(document, null, null); }
            catch (JSONException malformed) { invalid = true; }
        }, "\"reel", "reels_media", "\"highlight\"");
        if (invalid) rows = null;
    }

    /**
     * The series that the story of the key belongs to, taken from an answer that was already read, or rows when
     * the answer has no more than that. The story itself is the one that is marked. rows is null for a story that is
     * gone: then what is still there comes back with nothing marked, or null when it is not known to be public.
     */
    static JSONArray around(String text, String key, String owner, boolean visible, JSONArray rows) {
        String[] parts = key.split(":", -1);
        if (parts.length != 3) return rows;
        InstagramSeries series = new InstagramSeries((parts[0].equals("highlight") ? "highlight:" : "stories:") + parts[1],
                owner, new InstagramLookup.Notes() {});
        series.loose = true;
        series.scan(text);
        if (series.rows == null || Boolean.TRUE.equals(series.closed) || rows == null && !visible && series.closed == null) return rows;
        try {
            boolean found = false;
            for (int i = 0; i < series.rows.length(); i++) {
                JSONObject row = series.rows.getJSONObject(i);
                boolean wanted = parts[2].equals(row.optString("story"));
                if (wanted && row.optBoolean("unavailable")) return rows;
                row.put("visible", wanted);
                found |= wanted;
            }
            return found || rows == null ? series.rows : rows;
        } catch (JSONException impossible) { return rows; }
    }

    /** One record on its own, as media/info and the in-page reader give it. The key must name its number. */
    static InstagramSeries one(JSONObject item, String key, String owner, InstagramLookup.Notes notes) {
        InstagramSeries series = new InstagramSeries(key, owner, notes);
        if (item == null || series.story == null) return series;
        series.container = true;
        try {
            JSONObject user = person(item);
            String name = text(user, "username", ""), number = text(user, "pk", keeper(item));
            if (series.fits(name, number)) series.take(new JSONArray().put(item), null, user, name, number, false);
        } catch (JSONException malformed) { series.invalid = true; }
        if (series.invalid) series.rows = null;
        return series;
    }

    /** The container of the stories was there and did not have the one that was asked for. */
    boolean absent() { return rows == null && container && !met && !invalid && !reserved; }

    /** Looks for one person by name. Pages also hold the viewer and suggested people. */
    static Profile profile(String html, String username) {
        List<JSONObject> all = new ArrayList<>();
        documents(html, document -> objects(document, user -> {
            if (username.equalsIgnoreCase(text(user, "username", "")) &&
                    (user.has("is_private") || user.has("latest_reel_media"))) all.add(user);
        }), "\"is_private\"", "\"latest_reel_media\"");
        if (all.isEmpty()) return null;
        Profile found = new Profile();
        for (JSONObject user : all) {
            Object closed = user.opt("is_private");
            if (closed instanceof Boolean && !Boolean.TRUE.equals(found.closed)) found.closed = (Boolean) closed;
            found.latest = Math.max(found.latest, user.optLong("latest_reel_media", -1));
            if (number(text(user, "pk", ""))) found.pk = text(user, "pk", "");
        }
        return found;
    }

    /** The person a highlight belongs to, as its public page says. Null when it does not. */
    static String owner(String html, String highlight) {
        String[] name = {null};
        documents(html, document -> objects(document, node -> {
            String user = text(node.optJSONObject("user"), "username", "");
            if (("highlight:" + highlight).equals(node.opt("highlight_id")) && Links.validUser(user)) name[0] = user;
        }), "\"highlight:" + highlight + "\"");
        return name[0];
    }

    private static void objects(Object value, Consumer<JSONObject> each) {
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) objects(array.opt(i), each);
        } else if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            each.accept(object);
            for (Iterator<String> it = object.keys(); it.hasNext();) objects(object.opt(it.next()), each);
        }
    }

    /** The JSON of an answer, or of the scripts of a page that name one of the marks. */
    private static void documents(String html, Consumer<Object> each, String... marks) {
        if (html == null || html.length() > LARGEST) return;
        String text = html.trim();
        if (text.startsWith("{") || text.startsWith("[")) document(text, each, marks);
        else {
            Matcher script = SCRIPT.matcher(text);
            while (script.find()) {
                String body = script.group(1).trim();
                if (body.startsWith("window._sharedData")) body = ASSIGNMENT.matcher(body).replaceFirst("");
                if (body.startsWith("{") || body.startsWith("[")) document(body, each, marks);
            }
        }
    }

    private static void document(String text, Consumer<Object> each, String[] marks) {
        boolean wanted = false;
        for (String mark : marks) wanted |= text.contains(mark);
        Object value = wanted ? json(text) : null;
        if (value != null) each.accept(value);
    }

    /** Null for anything that is not one whole value: a page can hold scripts that are not data. */
    static Object json(String text) {
        if (text.length() > LARGEST || !bounded(text)) return null;
        try {
            JSONTokener json = new JSONTokener(text);
            Object value = json.nextValue();
            char tail = json.nextClean();
            if (tail == ';') tail = json.nextClean();
            return tail == 0 ? value : null;
        } catch (JSONException | IllegalArgumentException malformed) { return null; }
    }

    // Android's JSONTokener descends recursively. Bound nesting before passing it input.
    static boolean bounded(String text) {
        int depth = 0;
        boolean string = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (string && c == '\\') { i++; continue; }
            if (c == '"') string = !string;
            if (string) continue;
            if (c == '{' || c == '[') {
                if (++depth > 80) return false;
            } else if ((c == '}' || c == ']') && --depth < 0) return false;
        }
        return !string && depth == 0;
    }

    private static boolean holds(String name) {
        return name.contains("reels_media") || "reels".equals(name) || "reel".equals(name) || "highlight".equals(name);
    }

    private void visit(Object value, String from, String mapId) throws JSONException {
        if (invalid) return;
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            for (int i = 0; !invalid && i < array.length(); i++) visit(array.opt(i), from, null);
        } else if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            if (from != null && object.has("items")) {
                accept(object, mapId, "highlight".equals(from));
                return;
            }
            if (blocked(object)) return;
            // The pages of a connection are the reels around this one, not the rest of its stories.
            if (story == null && !loose && from != null && !object.has("edges") && partial(object)) { met = true; return; }
            for (Iterator<String> it = object.keys(); !invalid && it.hasNext();) {
                String name = it.next();
                Object child = object.opt(name);
                boolean holder = holds(name);
                boolean keyed = from != null && (number(name) || name.startsWith("highlight:"));
                boolean step = from != null && ("edges".equals(name) || "node".equals(name));
                container |= name.contains("reels") && holder && (child instanceof JSONArray || child instanceof JSONObject);
                visit(child, holder ? name : keyed || step ? from : null, keyed ? name : null);
            }
        }
    }

    private void accept(JSONObject group, String mapId, boolean named) throws JSONException {
        JSONObject user = person(group);
        String name = text(user, "username", ""), number = text(user, "pk", "");
        String id = text(group, "id", mapId == null ? "" : mapId), type = text(group, "reel_type", "");
        boolean isHighlight = named || id.startsWith("highlight:") || mapId != null && mapId.startsWith("highlight:") ||
                "highlight_reel".equals(type) || "GraphHighlightReel".equals(group.optString("__typename"));
        // Another person's reel, the one of the viewer and adverts can sit beside the one that was asked for.
        if (highlight != null) {
            if (!isHighlight || !id.equals("highlight:" + highlight) && !id.equals(highlight)) return;
        } else {
            if (isHighlight) return;
            if (!number(number)) number = id;
            if (name.isEmpty() && !number.equals(known)) {
                // Without a number to compare it could be the wanted one: that is not the same as absent.
                met |= known == null;
                return;
            }
        }
        if (!fits(name, number)) return;
        met = true;
        if (mapId != null && !mapId.equals(id) && !(isHighlight && (mapId.equals(highlight) || mapId.equals("highlight:" + highlight))) ||
                highlight == null && !id.equals(number) ||
                !type.isEmpty() && !(isHighlight ? "highlight_reel" : "user_reel").equals(type) ||
                !owned(group, name, number) || blocked(group)) {
            invalid = true;
            return;
        }
        // Without its list a reel is only a mention. An empty one says that nothing is there now.
        JSONArray items = group.optJSONArray("items");
        if (items == null) return;
        met = false;
        take(items, group, user, name, number, isHighlight);
    }

    /** By name when there is one, and by number when another page gave it. A highlight does not name anybody. */
    private boolean fits(String name, String number) {
        return (username == null || name.isEmpty() || username.equalsIgnoreCase(name)) &&
                (known == null || !number(number) || known.equals(number));
    }

    /** group is the reel around the items, or null for a single record. */
    private void take(JSONArray items, JSONObject group, JSONObject user, String name, String number, boolean isHighlight)
            throws JSONException {
        privacy(user);
        Set<String> numbers = new LinkedHashSet<>();
        List<JSONObject> ordered = new ArrayList<>();
        boolean timed = true, open = false;
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null && !number(number)) number = keeper(item);
            String pk = item == null ? null : pk(item, number);
            if (story != null && !story.equals(pk) || item != null && advert(item)) continue;
            met = true;
            if (pk == null || !numbers.add(pk) || !owned(item, name, number) || ordered.size() == LIMIT) {
                invalid = true;
                return;
            }
            if (reserved(item) && !loose) {
                notes.cause(Download.Problem.RIGHTS);
                reserved = invalid = true;
                return;
            }
            timed &= item.optLong("taken_at") > 0;
            open |= !limited(item);
            ordered.add(item);
        }
        if (ordered.isEmpty()) return;
        if (story == null && !loose && group != null && (partial(group) || !complete(group, items.length(), numbers))) return;
        // Saved only with a tap in the browser, like the stories of a private profile.
        if (!open) closed = true;
        if (!isHighlight && timed) ordered.sort(Comparator.comparingLong(o -> o.optLong("taken_at")));
        JSONArray series = new JSONArray();
        Set<String> urls = new HashSet<>();
        for (JSONObject item : ordered) {
            privacy(person(item));
            JSONObject file = blocked(item) || story == null && limited(item) ? null : InstagramPost.file(item);
            if (file != null && !urls.add(file.getString("url"))) { invalid = true; return; }
            series.put((file == null ? PublicPost.missing(item.optInt("media_type") == 2) : file)
                    .put("story", pk(item, number)).put("taken", item.optLong("taken_at")));
        }
        series = PublicPost.album(series);
        if (series == null) return;
        if (Links.validUser(name)) notes.about(name, null);
        // A page can repeat a series, whole or in part. Two different ones cannot both be the right one.
        if (ids != null && ids.containsAll(numbers)) return;
        if (ids != null && !numbers.containsAll(ids)) { invalid = true; return; }
        ids = numbers;
        keeper = number;
        rows = series;
    }

    private void privacy(JSONObject user) {
        Object value = user == null ? null : user.opt("is_private");
        if (value instanceof Boolean && !Boolean.TRUE.equals(closed)) closed = (Boolean) value;
    }

    private static JSONObject person(JSONObject node) {
        JSONObject user = node.optJSONObject("user");
        return user == null ? node.optJSONObject("owner") : user;
    }

    /** Android's optString returns the word "null" for an explicit null, not the default. */
    static String text(JSONObject node, String field, String missing) {
        return node == null || node.isNull(field) ? missing : node.optString(field, missing);
    }

    static boolean number(String text) { return NUMBER.matcher(text).matches(); }

    /** Who an item belongs to, from "<pk>_<owner>" or from the person it names. */
    private static String keeper(JSONObject item) {
        String[] parts = text(item, "id", "").split("_", -1);
        return parts.length == 2 ? parts[1] : text(person(item), "pk", "");
    }

    /** The number of a story, or null when its fields disagree or belong to somebody else. */
    private static String pk(JSONObject item, String owner) {
        String[] parts = text(item, "id", text(item, "pk", "")).split("_", -1);
        return parts.length > 2 || !number(parts[0]) || parts.length == 2 && !parts[1].equals(owner) ||
                !parts[0].equals(text(item, "pk", parts[0])) ? null : parts[0];
    }

    /** Instagram gives a person two numbers: pk is the one in the links. id can be another, so it proves nothing. */
    private static boolean matches(JSONObject user, String name, String owner) {
        return user != null && (name.isEmpty() || name.equalsIgnoreCase(text(user, "username", name))) &&
                owner.equals(text(user, "pk", owner));
    }

    private static boolean owned(JSONObject media, String name, String owner) {
        return owner.equals(text(media, "user_id", owner)) && owner.equals(text(media, "owner_id", owner)) &&
                (media.isNull("user") || matches(media.optJSONObject("user"), name, owner)) &&
                (media.isNull("owner") || matches(media.optJSONObject("owner"), name, owner));
    }

    /** A count that is missing says nothing. One that disagrees says that the list is a part. */
    private static boolean complete(JSONObject group, int listed, Set<String> numbers) {
        for (String field : new String[]{"media_count", "count", "item_count", "total_count", "total_media_count"}) {
            String count = text(group, field, "");
            if (!count.isEmpty() && !count.equals(String.valueOf(listed)) && !count.equals(String.valueOf(numbers.size())))
                return false;
        }
        JSONArray expected = group.optJSONArray("media_ids");
        for (int i = 0; expected != null && i < expected.length(); i++)
            if (!numbers.contains(expected.optString(i, "").split("_", -1)[0])) return false;
        return true;
    }

    private static boolean partial(JSONObject group) {
        JSONObject page = group.optJSONObject("page_info");
        return flag(group, "has_more") || flag(group, "more_available") ||
                flag(group, "has_next_page") || flag(group, "has_previous_page") ||
                !text(group, "next_max_id", "").isEmpty() || (page != null &&
                (flag(page, "has_next_page") || flag(page, "has_previous_page")));
    }

    private static boolean flag(JSONObject node, String name) {
        return node.optBoolean(name) || node.optInt(name) != 0;
    }

    private static boolean advert(JSONObject item) {
        return flag(item, "is_ad") || !item.isNull("ad_id") || "ad".equals(item.optString("product_type"));
    }

    /** For close friends, or for people who pay. */
    private static boolean limited(JSONObject item) { return text(item, "audience", "").matches("besties|fan_club"); }

    private static boolean blocked(JSONObject node) {
        return reserved(node) || flag(node, "is_unavailable") || flag(node, "is_blocked") ||
                flag(node, "is_removed") || flag(node, "is_ad") || flag(node, "is_audio_only") ||
                !node.optBoolean("is_available", true) || node.optInt("is_available", 1) == 0;
    }

    /** Stops the whole series, unlike an item that is merely missing. */
    private static boolean reserved(JSONObject node) {
        JSONObject audio = node.optJSONObject("clips_music_attribution_info");
        return flag(node, "copyright_blocked") || flag(node, "is_copyright_blocked") ||
                flag(node, "should_mute_audio") ||
                !node.optBoolean("can_download", true) || node.optInt("can_download", 1) == 0 ||
                (audio != null && flag(audio, "should_mute_audio"));
    }
}
