package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The record the in-page reader found, checked again here: the page it comes from is not trusted. */
final class InstagramItem {
    private static final Pattern SLIDE = Pattern.compile("(?:.*&)?img_index=([1-9][0-9]?)(?:&.*)?");
    private InstagramItem() {}

    /**
     * Rows for Album.of, or null when the record is not the one of this page or holds no usable file.
     * page says what may be saved: the address on screen while the reader ran, or the link it had to look for.
     * To save what is on screen when the address is behind, give the page of the person without a number.
     */
    static JSONArray rows(JSONObject answer, String page, InstagramLookup.Notes notes) {
        String key = key(answer, page);
        if (key == null) return null;
        JSONObject item = answer.optJSONObject("item");
        try {
            if (Links.igSeries(key)) return InstagramSeries.one(item, key, null, notes).rows;
            Download.Problem stated = InstagramPost.stated(item);
            if (stated != Download.Problem.NONE) {
                notes.cause(stated);
                return null;
            }
            JSONObject file = item.optInt("media_type") == 2 && item.isNull("carousel_media") ? InstagramPost.file(item) : null;
            JSONArray rows = file == null ? InstagramPost.publicPhotos(item) : new JSONArray().put(file);
            if (rows == null) return null;
            notes.about(InstagramPost.text(item.optJSONObject("user"), "username"), null);
            show(rows, item.optJSONArray("carousel_media"), answer, page);
            return rows;
        } catch (JSONException | RuntimeException malformed) { return null; }
    }

    /**
     * The address of exactly what was found, for Engine.addFound. A story on screen is one story even when
     * the address only names the person or the highlight. Null when rows() would refuse the answer.
     */
    static String page(JSONObject answer, String page) {
        String key = key(answer, page);
        if (key == null || !Links.igSeries(key)) return key == null ? null : page;
        String[] parts = key.split(":", -1);
        return Links.IG + "stories/" + (parts[0].equals("highlight") ? "highlights/" + parts[1] + "/?story_media_id=" + parts[2]
                : parts[1] + "/" + parts[2] + "/");
    }

    /** The key of the thing on screen, once the answer, its record and the address agree about it. */
    private static String key(JSONObject answer, String page) {
        String key = "Instagram".equals(Links.origin(page)) ? Links.mediaKey(page) : null;
        JSONObject item = answer == null ? null : answer.optJSONObject("item");
        if (key == null || item == null || !Boolean.TRUE.equals(answer.opt("ok"))) return null;
        String kind = answer.optString("kind"), id = InstagramSeries.text(answer, "id", "");
        String[] number = InstagramSeries.text(item, "id", id).split("_", -1);
        JSONObject user = item.optJSONObject("user");
        String owner = InstagramSeries.text(user, "pk", "");
        if (!InstagramSeries.number(id) || !id.equals(InstagramSeries.text(item, "pk", id)) || !id.equals(number[0]) ||
                number.length > 2 || number.length == 2 && !owner.isEmpty() && !owner.equals(number[1])) return null;
        if (key.startsWith("post:")) {
            boolean post = "post".equals(kind) || "reel".equals(kind);
            String code = head(key.substring(5)), said = head(InstagramSeries.text(item, "code", ""));
            return post && (said.isEmpty() ? id.equals(decoded(code)) : said.equals(code)) ? key : null;
        }
        if (!(key.startsWith("highlight:") ? "highlight" : "story").equals(kind)) return null;
        String[] parts = key.split(":", -1);
        if (!parts[0].equals("highlight") && !parts[1].equalsIgnoreCase(InstagramSeries.text(user, "username", parts[1]))) return null;
        if (parts.length == 3) return id.equals(parts[2]) ? key : null;
        // The address does not say which story: only the one on screen can be meant.
        if (!id.equals(InstagramSeries.text(answer, "visible", id))) return null;
        return (parts[0].equals("highlight") ? "highlight:" : "story:") + parts[1] + ":" + id;
    }

    /** The code of a post is its number in base 64. Posts of private profiles add a secret after it. */
    private static String head(String code) { return code.substring(0, Math.min(11, code.length())); }

    private static String decoded(String code) {
        long number = 0;
        for (int i = 0; i < code.length(); i++)
            number = number << 6 | "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_".indexOf(code.charAt(i));
        return String.valueOf(number);
    }

    /** Marks the slide on screen when the reader or the address says which one it is. */
    private static void show(JSONArray rows, JSONArray slides, JSONObject answer, String page) throws JSONException {
        String query = URI.create(page).getRawQuery(), id = InstagramSeries.text(answer, "visible", "");
        Matcher index = SLIDE.matcher(query == null ? "" : query);
        int shown = index.matches() ? Integer.parseInt(index.group(1)) - 1 : answer.optInt("slide", -1);
        for (int i = 0; slides != null && i < slides.length(); i++)
            if (!id.isEmpty() && id.equals(InstagramSeries.text(slides.optJSONObject(i), "pk", ""))) shown = i;
        if (shown < 0 || shown >= rows.length() || rows.getJSONObject(shown).optBoolean("unavailable")) return;
        for (int i = 0; i < rows.length(); i++) rows.getJSONObject(i).put("visible", i == shown);
    }
}
