package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only public pages belonging to the requested post. No script execution or third-party lookup. */
final class InstagramLookup {
    /** What a parser learns about the requested post besides its files. */
    interface Notes {
        default void about(String author, String caption) {}
        /** Only a cause the site states for this very post. */
        default void cause(Download.Problem problem) {}
    }

    interface Reader extends Notes {
        String read(String address) throws Exception;
        default String player(String code, String pk) throws Exception { return null; }
    }

    private static final Pattern HEAD_TAG = Pattern.compile("(?i)<(?:meta|link)\\b[^<>]*+>");
    private static final Pattern INERT = Pattern.compile("(?is)<!--.*?-->|<script\\b[^>]*>.*?</script\\s*>");
    private static final Pattern EMBED = Pattern.compile("(?i)<div\\b[^<>]*+>");
    private InstagramLookup() {}

    interface Formats {
        JSONArray rank(JSONObject item) throws Exception;
    }

    /** Retain only format hints from the verified post, never its entire page or author. */
    static final class Original {
        private final String pk, code;
        private final JSONArray pictures;
        private final Map<String,JSONObject> versions = new HashMap<>();

        private Original(JSONObject item, JSONArray urls, String additional) throws Exception {
            pk = item.getString("pk");
            code = item.getString("code");
            JSONArray manifest = SilentVideo.parse(item.optString("video_dash_manifest", ""), additional);
            pictures = manifest == null ? null : manifest.getJSONObject(0).optJSONArray("pictures");
            JSONArray resources = item.getJSONArray("video_versions");
            for (int i = 0; i < urls.length(); i++) {
                String url = urls.getString(i);
                JSONObject row = new JSONObject().put("url", url);
                for (int j = 0; j < resources.length(); j++) {
                    JSONObject v = resources.optJSONObject(j);
                    if (v == null || !url.equals(v.optString("url"))) continue;
                    for (String field : new String[]{"width", "height", "type"}) {
                        int n = v.optInt(field);
                        if (n > 0 && n <= 65535) row.put(field, n);
                    }
                    break;
                }
                versions.put(url, row);
            }
        }

        // This path is reachable only for dual-confirmed original sound. The
        // standalone stream supplies pixels only. Audio always stays with its own post.
        List<String> higherPictures(String complete, VideoQuality current) { return higherPictures(complete, current, 0); }
        List<String> higherPictures(String complete, VideoQuality current, int limit) {
            List<String> result = new ArrayList<>();
            if (pictures == null || current == null || !current.audio || !versions.containsKey(complete)) return result;
            for (int i = 0; i < pictures.length(); i++) {
                JSONObject v = pictures.optJSONObject(i);
                if (v == null) continue;
                String url = v.optString("url");
                if (MediaStoreIO.over(Math.min(v.optInt("width"), v.optInt("height")), limit)) continue;
                if (!versions.containsKey(url) && current.betterPicture(v.optInt("width"), v.optInt("height"),
                        v.optDouble("fps"), v.optLong("bandwidth"))) result.add(url);
            }
            return result;
        }

        // yt-dlp returns only positions. An invalid, repeated or missing index
        // leaves the original set and its native order intact, including on retry.
        void order(List<String> urls, Map<String,VideoQuality> measured, Formats engine) {
            if (engine == null || urls.isEmpty() || urls.size() > MediaStoreIO.IG_VIDEO_LIMIT || urls.size() != versions.size()) return;
            try {
                JSONArray rows = new JSONArray();
                for (String url : urls) {
                    JSONObject v = versions.get(url);
                    if (v == null || !MediaStoreIO.allowed(url, "Instagram") ||
                            !URI.create(url).getPath().toLowerCase(java.util.Locale.ROOT).endsWith(".mp4")) return;
                    JSONObject row = new JSONObject(v.toString());
                    VideoQuality q = measured.get(url);
                    if (q != null) {
                        row.put("width", q.width).put("height", q.height).put("audio", q.audio);
                        if (q.fps > 0 && Double.isFinite(q.fps)) row.put("fps", q.fps);
                        if (q.bitrate > 0) row.put("tbr", q.bitrate / 1000.0);
                    }
                    rows.put(row);
                }
                JSONObject payload = new JSONObject().put("code", code).put("pk", pk)
                        .put("original", true).put("has_audio", true).put("video_versions", rows);
                JSONArray result = engine.rank(payload);
                if (result == null || result.length() != urls.size()) return;
                List<String> sorted = new ArrayList<>();
                for (int i = 0; i < result.length(); i++) {
                    Object index = result.get(i);
                    if (!(index instanceof Integer)) return;
                    int pos = (Integer) index;
                    if (pos < 0 || pos >= urls.size() || sorted.contains(urls.get(pos))) return;
                    sorted.add(urls.get(pos));
                }
                for (int i = 0; i < sorted.size(); i++) urls.set(i, sorted.get(i));
            } catch (Exception | LinkageError unavailable) {
                // Optional ranking cannot invalidate a verified post. Never log signed URLs.
            }
        }
    }

    private static final class Evidence {
        JSONObject item;
        boolean eligible = true;

        void check(JSONObject media) {
            if (!eligible || item == null) { eligible = false; return; }
            JSONObject clips = item.optJSONObject("clips_metadata");
            JSONObject attribution = media.optJSONObject("clips_music_attribution_info");
            JSONObject owner = media.optJSONObject("owner");
            String author = item.optJSONObject("user").optString("pk", "");
            eligible = item.optString("pk").equals(media.optString("id")) &&
                    author.matches("[1-9][0-9]{0,22}") && owner != null &&
                    author.equals(owner.optString("id")) && !owner.optBoolean("is_private") &&
                    Boolean.TRUE.equals(item.opt("has_audio")) &&
                    clips != null && clips.has("music_info") && clips.isNull("music_info") &&
                    clips.optJSONObject("original_sound_info") != null &&
                    attribution != null && Boolean.TRUE.equals(attribution.opt("uses_original_audio")) &&
                    Boolean.FALSE.equals(attribution.opt("should_mute_audio"));
        }
    }

    static JSONArray find(String page, Reader reader) throws Exception {
        return find(page, reader, null);
    }

    /**
     * The full page and the public embeds are alternatives: each one is verified on its own
     * against the shortcode, and one that is missing or has changed says nothing about the others.
     */
    static JSONArray find(String page, Reader reader, Consumer<Original> verified) throws Exception {
        String key = Links.mediaKey(page);
        if (key == null || !key.startsWith("post:")) return null;
        String id = key.substring(5);
        String path = URI.create(page).getRawPath();
        boolean video = path.contains("/reel/") || path.contains("/reels/") || path.contains("/tv/");
        String primary = Links.IG + "p/" + id + "/embed/";
        String base = Links.IG + (video ? "reel/" : "p/") + id + "/";
        String main = path.contains("/embed/") || path.endsWith("/embed") ? base : page;
        // A public Reel player may offer a self-contained picture track independent of its music.
        // Never substitute a mixed file for that track, including on an expired URL or a retry.
        JSONArray result = null, player = null;
        Evidence evidence = new Evidence();
        boolean looked = video, confirmed = false, stopped = false;
        if (video) {
            player = regular(reader.read(main), key, evidence, reader);
            if (player != null && !mixed(player)) return player;
        }
        for (String url : new String[]{primary, base + "embed/captioned/", Links.IG + "reel/" + id + "/embed/"}) {
            if (url.endsWith("/embed/") && !url.equals(primary) && (!video || result != null || player != null)) break;
            String html;
            try { html = reader.read(url); }
            catch (IOException stop) {
                // No more pages, but the address that is already verified stays good.
                if (evidence.item == null || Thread.currentThread().isInterrupted()) throw stop;
                break;
            }
            if (html == null || html.isEmpty()) continue;
            Map<String,String> embed = embed(html, key);
            if (embed == null) continue;
            check(InstagramPost.stated(html, id));
            JSONArray parsed = InstagramPost.parse(html, id);
            if (!"GraphVideo".equals(embed.get("data-media-type"))) {
                if (parsed == null || player != null || result != null) continue;
                InstagramPost.about(html, id, reader);
                return parsed;
            }
            video = true;
            if (!looked) {
                // /p/ also carries single videos. Do not query another page for
                // photos or albums, and never let an embed mask the main player.
                looked = true;
                try { player = regular(reader.read(main), key, evidence, reader); }
                catch (IOException stop) {
                    if (parsed == null || Thread.currentThread().isInterrupted()) throw stop;
                    stopped = true;
                }
                if (player != null && !mixed(player)) return player;
            }
            JSONObject media = InstagramPost.confirmedVideo(html, id);
            if (media == null) continue;
            JSONObject sound = media.optJSONObject("clips_music_attribution_info");
            // Without the full page there is no separate picture track for a catalogue song.
            if (evidence.item == null && sound != null && Boolean.FALSE.equals(sound.opt("uses_original_audio")))
                throw new Rights();
            if (evidence.item != null && !evidence.item.optString("pk").equals(embed.get("data-media-id")))
                evidence.eligible = false;
            evidence.check(media);
            confirmed = true;
            InstagramPost.about(html, id, reader);
            result = combine(result, parsed);
            if (stopped || player != null || (result != null && result.getJSONObject(0).getJSONArray("urls").length() > 1)) break;
        }
        if (result == null && !looked) {
            player = regular(reader.read(main), key, evidence, reader);
            if (player != null && !mixed(player)) return player;
        }
        // Open Graph tags state neither privacy nor restrictions, so that player needs the embed.
        if (!confirmed && evidence.item == null) return null;
        JSONArray combined = combine(result, player);
        if (verified != null && combined != null && player != null && confirmed && evidence.eligible) {
            String extra = additionalManifest(evidence.item, reader);
            try { verified.accept(new Original(evidence.item, combined.getJSONObject(0).getJSONArray("urls"), extra)); }
            catch (org.json.JSONException incomplete) { /* The complete MP4 needs no comparison. */ }
        }
        return combined;
    }

    private static boolean mixed(JSONArray player) {
        return singleVideo(player) && !player.optJSONObject(0).optBoolean("silent");
    }

    private static void check(Download.Problem stated) throws Rights, Unavailable {
        if (stated == Download.Problem.RIGHTS) throw new Rights();
        if (stated != Download.Problem.NONE) throw new Unavailable(stated);
    }

    static final class Rights extends Exception {
        private static final long serialVersionUID = 1L;
    }

    private static final Pattern SCRIPT = Pattern.compile("(?is)<script\\b([^<>]*+)>(.*?)</script\\s*>");

    // The full player can offer VP9 at a higher resolution than the initial HTML. Accept only
    // the video manifest of exactly this public post. Everything else leaves the known file alone,
    // except a restriction stated on this very post.
    private static String additionalManifest(JSONObject first, Reader reader) throws Exception {
        String code = first.getString("code"), pk = first.getString("pk");
        String owner = first.getJSONObject("user").optString("pk", "");
        if (!owner.matches("[1-9][0-9]{0,22}")) return null;
        JSONObject response, second;
        try {
            String raw = reader.player(code, pk);
            if (raw == null || raw.isEmpty() || !InstagramSeries.bounded(raw)) return null;
            org.json.JSONTokener tokener = new org.json.JSONTokener(raw);
            response = new JSONObject(tokener);
            if (tokener.nextClean() != 0) return null;
            second = publicItem(new JSONObject().put("result", response), code, 0);
        } catch (IOException | org.json.JSONException | Unavailable refused) {
            if (Thread.currentThread().isInterrupted()) throw refused;
            return null;
        }
        if (second == null || !pk.equals(second.optString("pk")) || second.optInt("media_type") != 2 ||
                !second.isNull("carousel_media")) return null;
        JSONObject user = second.optJSONObject("user");
        if (user == null || !owner.equals(user.optString("pk")) ||
                !Boolean.FALSE.equals(user.opt("is_private"))) return null;
        check(InstagramPost.stated(second));
        JSONObject before = first.optJSONObject("clips_metadata"), after = second.optJSONObject("clips_metadata");
        if (before == null || after == null || !after.has("music_info") || response.has("errors") ||
                before.isNull("music_info") != after.isNull("music_info")) return null;
        if (after.isNull("music_info") && (after.optJSONObject("original_sound_info") == null ||
                !Boolean.TRUE.equals(second.opt("has_audio")))) return null;
        return second.optString("video_dash_manifest", "");
    }

    private static JSONArray regular(String html, String key, Evidence evidence, Reader reader) throws Exception {
        if (html == null || html.isEmpty()) return null;
        Map<String,String> head = head(html);
        String address = head == null ? null : head.get("og:url");
        if (address != null && !key.equals(Links.mediaKey(address))) return null;
        JSONObject candidate = null;
        Matcher tags = SCRIPT.matcher(html);
        while (tags.find()) {
            if (!"application/json".equalsIgnoreCase(InstagramPost.attributes(" " + tags.group(1)).get("type")))
                continue;
            String body = tags.group(2).trim();
            if (!body.contains("\"xig_polaris_media\"")) continue;
            if (!body.startsWith("{") || !InstagramSeries.bounded(body)) continue;
            JSONObject found;
            try { found = publicItem(new JSONObject(body), key.substring(5), 0); }
            catch (org.json.JSONException malformed) { continue; }
            if (found == null) continue;
            if (candidate != null && !candidate.optString("pk").equals(found.optString("pk"))) return null;
            if (candidate == null) candidate = found;
        }
        if (candidate != null) {
            JSONObject author = candidate.optJSONObject("user"), text = candidate.optJSONObject("caption");
            if (author != null && Boolean.TRUE.equals(author.opt("is_private")))
                throw new Unavailable(Download.Problem.PRIVATE);
            if (author == null || !Boolean.FALSE.equals(author.opt("is_private"))) return null;
            check(InstagramPost.stated(candidate));
            reader.about(InstagramPost.text(author, "username"), InstagramPost.text(text, "text"));
            if (candidate.optInt("media_type") != 2) return InstagramPost.publicPhotos(candidate);
            if (!candidate.isNull("carousel_media")) return null;
            JSONObject clips = candidate.optJSONObject("clips_metadata");
            if (clips != null && !clips.isNull("music_info")) {
                JSONArray onlyVideo = SilentVideo.parse(candidate.optString("video_dash_manifest", ""),
                        additionalManifest(candidate, reader));
                if (onlyVideo == null || !singleVideo(onlyVideo)) throw new Rights();
                JSONObject selected = onlyVideo.getJSONObject(0);
                if (!selected.optBoolean("silent")) throw new Rights();
                String poster = candidate.optString("display_uri", "");
                if (MediaStoreIO.allowed(poster, "Instagram") && URI.create(poster).getPath()
                        .matches("(?i).+\\.(?:jpg|jpeg|webp|png)")) selected.put("poster", poster);
                return onlyVideo;
            }
            JSONArray versions = InstagramPost.publicVideo(candidate);
            if (versions != null) evidence.item = candidate;
            return versions;
        }
        if (address == null) return null;
        if (!"video".equals(head.get("og:type")) && !"video.other".equals(head.get("og:type"))) return null;
        if (!"video/mp4".equalsIgnoreCase(head.get("og:video:type"))) return null;
        return InstagramPost.openGraphVideo(head);
    }

    // Only descend into public page data envelopes. Never scan recommendations,
    // comments, scripts, or arbitrary strings for media addresses. A shape Riva does not
    // know is no answer. Only a restriction stated for this post is one.
    private static JSONObject publicItem(Object value, String code, int depth) throws Unavailable {
        if (depth > 32) return null;
        JSONObject candidate = null;
        if (value instanceof JSONArray) {
            JSONArray items = (JSONArray)value;
            for (int i = 0; i < items.length(); i++) {
                JSONObject next = publicItem(items.opt(i), code, depth + 1);
                if (next != null && candidate == null) candidate = next;
            }
        } else if (value instanceof JSONObject) {
            JSONObject envelope = (JSONObject)value;
            JSONObject result = envelope.optJSONObject("result");
            JSONObject data = result == null ? null : result.optJSONObject("data");
            if (data != null && data.has("xig_polaris_media")) {
                JSONObject post = data.optJSONObject("xig_polaris_media");
                if (post == null || !code.equals(post.opt("code")) || !post.has("gating_ruling")) return null;
                if (!post.isNull("gating_ruling")) throw new Unavailable(Download.Problem.LOGIN);
                JSONObject media = post.optJSONObject("if_not_gated_logged_out");
                String pk = post.optString("pk", "");
                return media != null && code.equals(media.opt("code")) && pk.matches("[1-9][0-9]{0,22}") &&
                        pk.equals(media.optString("pk", "")) && post.has("__typename") &&
                        post.opt("__typename").equals(media.opt("__typename")) ? media : null;
            }
            if (envelope.has("__bbox")) return publicItem(envelope.opt("__bbox"), code, depth + 1);
            if (envelope.has("require")) return publicItem(envelope.opt("require"), code, depth + 1);
        }
        return candidate;
    }

    /** Instagram says that this post is not for everyone, or no longer there. */
    static final class Unavailable extends Exception {
        private static final long serialVersionUID = 1L;
        final Download.Problem problem;
        Unavailable(Download.Problem problem) { this.problem = problem; }
    }

    private static boolean singleVideo(JSONArray media) {
        return media.length() == 1 && media.optJSONObject(0) != null &&
                "video".equals(media.optJSONObject(0).optString("kind"));
    }

    private static JSONArray combine(JSONArray first, JSONArray next) throws Exception {
        if (next == null || !singleVideo(next)) return first;
        if (first == null) return next;
        JSONArray current = first.getJSONObject(0).getJSONArray("urls");
        JSONArray added = next.getJSONObject(0).getJSONArray("urls");
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < current.length(); i++) seen.add(current.getString(i));
        for (int i = 0; i < added.length() && current.length() < MediaStoreIO.IG_VIDEO_LIMIT; i++) {
            String address = added.getString(i);
            if (seen.add(address)) current.put(address);
        }
        return first;
    }

    /** The one embed of this very post, or null when the page shows something else. */
    private static Map<String,String> embed(String html, String key) throws Rights {
        Matcher tags = EMBED.matcher(html);
        Map<String,String> found = null;
        while (tags.find()) {
            String tag = tags.group();
            if (!tag.contains("Embed")) continue;
            Map<String,String> attrs = InstagramPost.attributes(tag);
            if (!(" " + attrs.get("class") + " ").contains(" Embed ")) continue;
            if (found != null || !key.equals(Links.mediaKey(attrs.get("data-permalink")))) return null;
            found = attrs;
        }
        if (found != null && !"false".equalsIgnoreCase(found.getOrDefault("data-copyright-blocked", "false")))
            throw new Rights();
        return found;
    }

    static String sharedTarget(String page, String html) {
        if (html == null || !"Instagram".equals(Links.origin(page)) || Links.mediaKey(page) != null ||
                !Links.canAuto(page)) return null;
        Map<String, String> fields = head(html);
        if (fields == null) return null;
        String target = fields.getOrDefault("canonical", fields.get("og:url"));
        return Links.matches(page, target) ? target : null;
    }

    private static Map<String,String> head(String html) {
        int end = html.indexOf("</head>");
        if (end < 0 || end > 2 * 1024 * 1024) return null;
        String header = INERT.matcher(html.substring(0, end)).replaceAll("");
        if (header.contains("<body") || header.contains("<script") || header.contains("<!--")) return null;
        Map<String,String> fields = new HashMap<>();
        Matcher tags = HEAD_TAG.matcher(header);
        while (tags.find()) {
            String tag = tags.group();
            Map<String,String> attrs = InstagramPost.attributes(tag);
            boolean link = tag.regionMatches(true, 1, "link", 0, 4);
            String key = attrs.get(link ? "rel" : "property");
            if (key == null || !(link ? "canonical".equals(key) : key.startsWith("og:"))) continue;
            if (!"canonical".equals(key) && !"og:url".equals(key) && !"og:type".equals(key)
                    && !key.startsWith("og:video")) continue;
            String value = attrs.get(link ? "href" : "content");
            if (value == null) return null;
            String previous = fields.put(key, value);
            if (previous != null && !previous.equals(value)) return null;
        }
        if (fields.containsKey("canonical") && fields.containsKey("og:url") &&
                !Links.matches(fields.get("canonical"), fields.get("og:url"))) return null;
        return fields;
    }
}
