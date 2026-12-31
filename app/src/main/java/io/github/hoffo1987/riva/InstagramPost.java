package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the public post embed. Never evaluates scripts, visits links or rewrites signed URLs. */
final class InstagramPost {
    private static final Pattern TAG = Pattern.compile("(?i)<(div|img)\\b[^<>]*+>");
    private static final Pattern ATTR = Pattern.compile("\\s([\\w:-]+)\\s*=\\s*(?:\"([^\"]*+)\"|'([^']*+)')");
    private static final Pattern CONTEXT = Pattern.compile("\"contextJSON\"\\s*:\\s*");
    private static final Pattern SOURCE = Pattern.compile("\\s*(\\S+)\\s+([0-9]{1,5})w\\s*(?:,|$)");
    private static final Pattern PHOTO = Pattern.compile(".+\\.(?:jpe?g|png|webp|avif|heic)");
    private static final Pattern SOUND = Pattern.compile(
            "\"(?:copyright_blocked|is_copyright_blocked|should_mute_audio|is_unavailable)\":true\\b");
    private static final Pattern NAME = Pattern.compile("class=\"UsernameText\"[^<>]*>([A-Za-z0-9_.]{1,30})<");
    // The full page gives photo sizes only inside the address: a crop, then the box the photo was fitted to.
    private static final Pattern CROP = Pattern.compile("[?&]stp=c[0-9]");
    private static final Pattern FIT = Pattern.compile("[?&]stp=(?:[^&]*_)?([ps])([0-9]{2,5})x[0-9]{2,5}(?:[_&]|$)");
    private static final Pattern VIDEO = Pattern.compile(".+\\.(?:mp4|mov|webm|m4v)");

    private InstagramPost() {}

    /** The embed's own data, or null when it carries none: a plain photo has no context. */
    private static JSONObject context(String html) throws JSONException {
        Matcher field = CONTEXT.matcher(html);
        if (!field.find()) return null;
        Object value = new JSONTokener(html.substring(field.end())).nextValue();
        if (field.find()) throw new JSONException("two contexts");
        if (value == JSONObject.NULL) return null;
        return value instanceof String ? new JSONObject((String) value) : (JSONObject) value;
    }

    private static JSONObject media(JSONObject data) {
        JSONObject graph = data == null ? null : data.optJSONObject("gql_data");
        return graph == null ? null : graph.optJSONObject("shortcode_media");
    }

    static JSONObject confirmedVideo(String html, String shortcode) {
        try {
            JSONObject data = context(html), media = media(data);
            JSONObject ctx = data == null ? null : data.optJSONObject("context");
            return ctx != null && media != null &&
                    shortcode.equals(ctx.opt("shortcode")) && shortcode.equals(media.opt("shortcode")) &&
                    "GraphVideo".equals(ctx.opt("type")) && "GraphVideo".equals(media.opt("__typename")) &&
                    Boolean.FALSE.equals(ctx.opt("copyright_blocked")) && !blocked(ctx) && !blocked(media) &&
                    Boolean.TRUE.equals(media.opt("is_video")) ? media : null;
        } catch (JSONException | ClassCastException malformed) { return null; }
    }

    /** What the embed states about this post. Other objects in the page say nothing about it. */
    static Download.Problem stated(String html, String shortcode) {
        try {
            JSONObject data = context(html), media = media(data);
            JSONObject ctx = data == null ? null : data.optJSONObject("context");
            Download.Problem found = Download.Problem.NONE;
            if (ctx != null && shortcode.equals(ctx.opt("shortcode"))) found = stated(ctx);
            if (found != Download.Problem.NONE || media == null || !shortcode.equals(media.opt("shortcode"))) return found;
            return stated(media);
        } catch (JSONException | ClassCastException malformed) { return Download.Problem.NONE; }
    }

    /** RIGHTS and GONE stop the whole post. A slide that is only unavailable does not. */
    static Download.Problem stated(JSONObject node) {
        if (reserved(node)) return Download.Problem.RIGHTS;
        if (node.optBoolean("is_unavailable")) return Download.Problem.GONE;
        JSONObject children = node.optJSONObject("edge_sidecar_to_children");
        JSONArray slides = children == null ? node.optJSONArray("carousel_media") : children.optJSONArray("edges");
        for (int i = 0; slides != null && i < slides.length(); i++) {
            JSONObject slide = slides.optJSONObject(i);
            if (slide != null && children != null) slide = slide.optJSONObject("node");
            if (slide != null && reserved(slide)) return Download.Problem.RIGHTS;
        }
        return Download.Problem.NONE;
    }

    private static boolean reserved(JSONObject node) {
        JSONObject music = node.optJSONObject("clips_music_attribution_info");
        JSONObject clips = node.optJSONObject("clips_metadata");
        return node.optBoolean("copyright_blocked") || node.optBoolean("is_copyright_blocked") ||
                node.optBoolean("should_mute_audio") || (music != null && music.optBoolean("should_mute_audio")) ||
                (clips != null && SOUND.matcher(clips.toString()).find());
    }

    static void about(String html, String shortcode, InstagramLookup.Notes notes) {
        try {
            JSONObject media = media(context(html));
            if (media != null && shortcode.equals(media.opt("shortcode"))) {
                JSONObject owner = media.optJSONObject("owner"), text = media.optJSONObject("edge_media_to_caption");
                JSONArray edges = text == null ? null : text.optJSONArray("edges");
                JSONObject first = edges == null ? null : edges.optJSONObject(0);
                JSONObject node = first == null ? null : first.optJSONObject("node");
                notes.about(text(owner, "username"), text(node, "text"));
                return;
            }
        } catch (JSONException | ClassCastException malformed) { return; }
        Matcher name = NAME.matcher(html);
        if (name.find()) notes.about(name.group(1), null);
    }

    // Android's optString turns an explicit null into the word "null".
    static String text(JSONObject node, String field) {
        Object value = node == null ? null : node.opt(field);
        return value instanceof String ? (String) value : null;
    }

    static JSONArray parse(String html, String shortcode) throws Exception {
        if (html == null || shortcode == null || html.length() > 8 * 1024 * 1024) return null;
        Map<String, String> embed = null, image = null;
        Matcher tags = TAG.matcher(html);
        while (tags.find()) {
            boolean div = "div".equalsIgnoreCase(tags.group(1));
            String tag = tags.group(), name = div ? "Embed" : "EmbeddedMediaImage";
            if (!tag.contains(name)) continue;
            Map<String, String> attrs = attributes(tag);
            if (!(" " + attrs.get("class") + " ").contains(" " + name + " ")) continue;
            if (div) {
                if (embed != null) return null;
                embed = attrs;
            } else if (embed != null && "GraphImage".equals(embed.get("data-media-type"))) {
                if (image != null) return null;
                image = attrs;
            }
        }
        if (embed == null || !("post:" + shortcode).equals(Links.mediaKey(embed.get("data-permalink"))))
            return null;
        String type = embed.get("data-media-type");
        boolean video = "GraphVideo".equals(type), album = "GraphSidecar".equals(type);
        if (!video && !album && !"GraphImage".equals(type)) return null;
        if (!video && !URI.create(embed.get("data-permalink")).getPath().contains("/p/")) return null;
        if (embed.containsKey("data-copyright-blocked") &&
                !"false".equalsIgnoreCase(embed.get("data-copyright-blocked"))) return null;

        try {
            // A plain photo has a null context and its own srcset. Rich embeds carry a
            // JSON string inside the page's JSON, including the actual carousel order.
            JSONObject data = context(html);
            if (data == null) {
                if (video || album || image == null) return null;
                Variants variants = new Variants(false);
                Matcher srcset = SOURCE.matcher(image.getOrDefault("srcset", ""));
                while (srcset.lookingAt()) {
                    variants.add(srcset.group(1), Integer.parseInt(srcset.group(2)), 0);
                    srcset.region(srcset.end(), srcset.regionEnd());
                }
                variants.add(image.get("src"), 0, 0);
                JSONObject first = variants.item(true);
                return first == null ? null : new JSONArray().put(first);
            }
            JSONObject ctx = data.getJSONObject("context");
            JSONObject media = data.getJSONObject("gql_data").getJSONObject("shortcode_media");
            if (!shortcode.equals(ctx.opt("shortcode")) || !shortcode.equals(media.opt("shortcode")) ||
                    !type.equals(ctx.opt("type")) || !type.equals(media.opt("__typename")) ||
                    !Boolean.FALSE.equals(ctx.opt("copyright_blocked")) || blocked(ctx) || blocked(media) ||
                    stated(media) != Download.Problem.NONE ||
                    !Boolean.valueOf(video).equals(media.opt("is_video"))) return null;
            String id = embed.get("data-media-id");
            if (id != null && !id.equals(media.optString("id"))) return null;
            if (!album) {
                JSONObject first = item(media, true);
                return first == null ? null : new JSONArray().put(first);
            }
            JSONObject children = media.getJSONObject("edge_sidecar_to_children");
            JSONArray edges = children.getJSONArray("edges");
            if (edges.length() < 2 || edges.length() > 35 ||
                    (children.has("count") && children.optInt("count") != edges.length())) return null;
            JSONArray result = new JSONArray();
            Set<String> ids = new HashSet<>(), urls = new HashSet<>();
            for (int i = 0; i < edges.length(); i++) {
                JSONObject node = edges.getJSONObject(i).getJSONObject("node");
                String nodeId = node.optString("id", "");
                if (node.isNull("id") || nodeId.isEmpty() || !ids.add(nodeId)) return null;
                JSONObject slide = item(node, i == 0);
                if (slide != null && !urls.add(slide.getString("url"))) return null;
                result.put(slide == null ? PublicPost.missing(node.optBoolean("is_video")) : slide);
            }
            return PublicPost.album(result);
        } catch (JSONException | IllegalArgumentException | ClassCastException malformed) {
            return null;
        }
    }

    static Map<String, String> attributes(String tag) {
        Map<String, String> result = new HashMap<>();
        Matcher m = ATTR.matcher(tag);
        while (m.find()) {
            String value = m.group(2) != null ? m.group(2) : m.group(3);
            result.put(m.group(1).toLowerCase(Locale.ROOT), value.replace("&#38;", "&")
                    .replace("&#x26;", "&").replace("&amp;", "&"));
        }
        return result;
    }

    static JSONArray publicVideo(JSONObject node) throws JSONException {
        if (blocked(node) || node.optInt("media_type") != 2 || !node.isNull("carousel_media")) return null;
        JSONObject author = node.optJSONObject("user");
        if (author == null || !Boolean.FALSE.equals(author.opt("is_private"))) return null;
        JSONObject video = clip(node);
        return video == null ? null : new JSONArray().put(video);
    }

    /** The one file of a story, a reel or a photo, with or without the sizes. Null when nothing can be trusted. */
    static JSONObject file(JSONObject node) throws JSONException {
        Object flag = node.opt("is_video");
        int type = node.isNull("media_type") && flag instanceof Boolean ? (Boolean) flag ? 2 : 1 : node.optInt("media_type");
        if (blocked(node) || type != 1 && type != 2 || flag instanceof Boolean && (Boolean) flag != (type == 2)) return null;
        if (type == 2) return clip(node);
        JSONArray versions = node.optJSONArray("video_versions");
        return !node.isNull("video_url") || versions != null && versions.length() > 0 ? null : photo(node);
    }

    private static JSONObject clip(JSONObject node) throws JSONException {
        Variants variants = new Variants(true);
        JSONArray versions = node.optJSONArray("video_versions");
        variants.resources(versions, node.optInt("original_width"), node.optInt("original_height"));
        // A video is never listed as a cropped thumbnail: sizes that disagree do not make it another file.
        if (variants.list.isEmpty()) variants.resources(versions, 0, 0);
        JSONObject video = variants.item(true);
        if (video == null) return null;
        // The size in the post is advisory. Only the downloaded MP4 can confirm it.
        if (video.optInt("width") == 0 || video.optInt("height") == 0) {
            video.put("width", node.optInt("original_width")).put("height", node.optInt("original_height"));
        }
        Variants posters = new Variants(false);
        posters.add(node.optString("display_uri"), 0, 0);
        JSONObject still = posters.list.isEmpty() ? photo(node) : null;
        if (!posters.list.isEmpty()) video.put("poster", posters.list.get(0).url);
        else if (still != null) video.put("poster", still.getString("thumbnail"));
        return video;
    }

    /** Photos and carousels as the full page lists them, for when the embeds say nothing. */
    static JSONArray publicPhotos(JSONObject node) throws JSONException {
        if (blocked(node)) return null;
        if (node.optInt("media_type") == 1) {
            JSONObject photo = node.isNull("carousel_media") ? photo(node) : null;
            return photo == null ? null : new JSONArray().put(photo);
        }
        JSONArray slides = node.optJSONArray("carousel_media");
        if (node.optInt("media_type") != 8 || slides == null || slides.length() < 2 || slides.length() > 35 ||
                (!node.isNull("carousel_media_count") && node.optInt("carousel_media_count") != slides.length())) return null;
        JSONArray result = new JSONArray();
        Set<String> ids = new HashSet<>(), urls = new HashSet<>();
        for (int i = 0; i < slides.length(); i++) {
            JSONObject slide = slides.getJSONObject(i), clips = slide.optJSONObject("clips_metadata"), item = null;
            String id = slide.optString("pk", "");
            if (slide.isNull("pk") || id.isEmpty() || !ids.add(id)) return null;
            int type = slide.optInt("media_type");
            if (!blocked(slide) && type == 1) item = photo(slide);
            // The page offers no separate picture track for a slide with catalogue music.
            if (!blocked(slide) && type == 2 && (clips == null || clips.isNull("music_info"))) item = clip(slide);
            if (item != null && !urls.add(item.getString("url"))) return null;
            result.put(item == null ? PublicPost.missing(type == 2) : item);
        }
        return PublicPost.album(result);
    }

    private static JSONObject photo(JSONObject node) throws JSONException {
        int width = node.optInt("original_width"), height = node.optInt("original_height");
        JSONObject images = node.optJSONObject("image_versions2");
        JSONArray list = images == null ? null : images.optJSONArray("candidates");
        if (list == null) return null;
        Variants variants = new Variants(false);
        JSONArray sized = new JSONArray();
        Set<String> files = new HashSet<>();
        for (int i = 0; i < Math.min(list.length(), 100); i++) {
            JSONObject entry = list.optJSONObject(i);
            String url = text(entry, "url");
            if (url == null || CROP.matcher(url).find() || entry.optBoolean("is_cropped") ||
                    entry.optBoolean("is_thumbnail")) continue;
            // Instagram lists the whole picture first. It gives the shape when the post does not.
            if ((width <= 0 || height <= 0) && entry.optInt("width") > 0 && entry.optInt("height") > 0) {
                width = entry.optInt("width");
                height = entry.optInt("height");
            }
            if (entry.optInt("width") > 0 && entry.optInt("height") > 0) { sized.put(entry); continue; }
            Matcher box = FIT.matcher(url);
            double scale = 1;
            if (box.find() && width > 0 && height > 0)
                scale = Math.min(1, Double.parseDouble(box.group(2)) /
                        ("p".equals(box.group(1)) ? Math.min(width, height) : Math.max(width, height)));
            // The same file can be listed several times with a different signature.
            if (files.add(url.split("\\?", 2)[0] + scale))
                variants.add(url, (int) Math.round(width * scale), (int) Math.round(height * scale));
        }
        variants.resources(sized, width, height);
        return variants.item(true);
    }

    static JSONArray openGraphVideo(Map<String,String> head) throws JSONException {
        Variants variants = new Variants(true);
        int width, height;
        try {
            width = Integer.parseInt(head.getOrDefault("og:video:width", "0"));
            height = Integer.parseInt(head.getOrDefault("og:video:height", "0"));
        } catch (NumberFormatException invalid) { return null; }
        for (String field : new String[]{"og:video:secure_url", "og:video:url", "og:video"})
            variants.add(head.get(field), width, height);
        JSONObject video = variants.item(true);
        return video == null ? null : new JSONArray().put(video);
    }

    private static boolean blocked(JSONObject node) {
        return reserved(node) || node.optBoolean("is_unavailable") || node.optBoolean("is_audio_only") ||
                node.optString("mime_type").toLowerCase(Locale.ROOT).startsWith("audio/");
    }

    private static JSONObject item(JSONObject node, boolean visible) throws JSONException {
        if (!(node.opt("is_video") instanceof Boolean) || blocked(node)) return null;
        boolean video = node.getBoolean("is_video");
        if (node.has("__typename") && !(video ? "GraphVideo" : "GraphImage").equals(node.opt("__typename")))
            return null;
        if (!video && (!node.isNull("video_url") || !node.isNull("video_versions") ||
                !node.isNull("video_resources"))) return null;
        Variants variants = new Variants(video);
        JSONObject size = node.optJSONObject("dimensions");
        int width = size == null ? 0 : size.optInt("width");
        int height = size == null ? 0 : size.optInt("height");
        String direct = node.optString(video ? "video_url" : "display_url");
        if (video) {
            variants.resources(node.optJSONArray("video_versions"), width, height);
            variants.resources(node.optJSONArray("video_resources"), width, height);
        } else {
            variants.resources(node.optJSONArray("display_resources"), width, height);
        }
        // A post's dimensions can exceed the direct file's actual resolution. Prefer the
        // dimensions of a matching entry in the resource list when Instagram supplies both.
        boolean listed = false;
        for (Variant v : variants.list) {
            if (v.url.equals(direct) && v.width > 0 && v.height > 0) listed = true;
        }
        if (!listed) variants.add(direct, width, height);
        JSONObject result = variants.item(visible);
        if (result != null && video) {
            // A poster is presentation only, never a fallback for a video.
            Variants poster = new Variants(false);
            poster.add(node.optString("display_url"), width, height);
            if (!poster.list.isEmpty()) result.put("poster", poster.list.get(0).url);
        }
        return result;
    }

    private static final class Variant {
        final String url;
        final int width, height;
        Variant(String url, int width, int height) {
            this.url = url;
            this.width = width;
            this.height = height;
        }
        long pixels() { return (long) width * Math.max(1, height); }
    }

    private static final class Variants {
        final boolean video;
        final List<Variant> list = new ArrayList<>();

        Variants(boolean video) { this.video = video; }

        void resources(JSONArray array, int width, int height) {
            for (int i = 0; array != null && i < Math.min(array.length(), 100); i++) {
                JSONObject entry = array.optJSONObject(i);
                if (entry == null || blocked(entry)) continue;
                int w = entry.optInt("config_width", entry.optInt("width"));
                int h = entry.optInt("config_height", entry.optInt("height"));
                // Instagram also lists square thumbnail crops in display_resources.
                if (width > 0 && height > 0 && w > 0 && h > 0 &&
                        Math.abs((double) w * height / ((double) h * width) - 1) > 0.02) continue;
                add(entry.optString("src", entry.optString("url")), w, h);
            }
        }

        void add(String url, int w, int h) {
            if (w < 0 || h < 0 || w > 65535 || h > 65535 || !MediaStoreIO.allowed(url, "Instagram")) return;
            URI uri = URI.create(url);
            String path = uri.getPath().toLowerCase(Locale.ROOT);
            if (!(video ? VIDEO : PHOTO).matcher(path).matches() || path.contains("-19/") ||
                    path.contains("/avatar") || path.contains("/profile_pic") || path.contains("/audio/") || path.endsWith("/audio.mp4") ||
                    (uri.getQuery() != null && uri.getQuery().toLowerCase(Locale.ROOT).contains("=audio/")) ||
                    uri.getHost().toLowerCase(Locale.ROOT).startsWith("static.")) return;
            list.add(new Variant(url, w, h));
        }

        JSONObject item(boolean visible) throws JSONException {
            if (list.isEmpty()) return null;
            list.sort(Comparator.comparingLong(Variant::pixels).reversed());
            Variant first = list.get(0);
            JSONArray urls = new JSONArray();
            Set<String> seen = new HashSet<>();
            int comparable = 0;
            for (Variant v : list) {
                if (seen.add(v.url)) {
                    urls.put(v.url);
                    if (v.pixels() == first.pixels()) comparable++;
                }
                if (urls.length() == (video ? MediaStoreIO.IG_VIDEO_LIMIT : 8)) break;
            }
            // Use a smaller rendition for the grid without altering the ranked file list.
            Variant thumb = first;
            if (!video) for (Variant v : list)
                if (Math.max(v.width, v.height) >= 320 && v.pixels() < thumb.pixels()) thumb = v;
            return new JSONObject().put("url", first.url).put("urls", urls)
                    .put("thumbnail", video ? null : thumb.url)
                    .put("kind", video ? "video" : "image").put("visible", visible).put("compare", comparable)
                    .put("width", first.width).put("height", first.height);
        }
    }
}
