package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the shared post's public page data. Never scans the feed for media URLs. */
final class TikTokPost {
    private TikTokPost() {}

    private static final Pattern SCRIPT = Pattern.compile("(?i)<script\\s[^<>]*+>");
    private static final Pattern DATA_ID = Pattern.compile(
            "(?i)\\sid\\s*=\\s*[\"']?(__UNIVERSAL_DATA_FOR_REHYDRATION__|SIGI_STATE)[\"']?(?=\\s|>)");
    private static final Pattern END = Pattern.compile("(?i)</script\\s*>");
    private static final Pattern QUALITY = Pattern.compile("(?:^|_)(\\d{3,4})p(?:_(\\d{1,9}))?(?:_|$)");
    private static final Pattern AUDIO = Pattern.compile(
            "(?:[?&]mime_type=audio|[/-]music[/-]|[/-]audio[/-]|\\.(?:mp3|m4a|aac|ogg|wav)(?:$|[?#]))");
    private static final Pattern STILL = Pattern.compile("\\.(?:jpe?g|png|gif|webp|avif|heic)$");
    private static final Pattern MOVIE = Pattern.compile("\\.(?:mp4|mov|webm|m4v|3gp)$");
    private static final int MAX_ITEMS = 35;
    private static final InstagramLookup.Notes SILENT = new InstagramLookup.Notes() {};

    static JSONArray parse(String html, String id, boolean photo) throws Exception {
        return parse(html, id, photo, false);
    }

    static JSONArray parse(String html, String id, boolean photo, boolean story) throws Exception {
        return parse(html, id, photo, story, SILENT);
    }

    static JSONArray parse(String html, String id, boolean photo, boolean story, InstagramLookup.Notes notes) throws Exception {
        if (html == null || id == null || id.isEmpty()) return null;
        Matcher script = SCRIPT.matcher(html), end = END.matcher(html);
        int cursor = 0;
        while (script.find(cursor) && end.find(script.end())) {
            cursor = end.end();
            Matcher tag = DATA_ID.matcher(script.group());
            if (!tag.find()) continue;
            JSONObject root;
            try {
                root = new JSONObject(html.substring(script.end(), end.start()));
            } catch (JSONException invalid) {
                continue;
            }
            if ("SIGI_STATE".equalsIgnoreCase(tag.group(1))) {
                JSONObject share = root.optJSONObject("SharingVideoModule");
                if (share != null && share.has("videoData")) {
                    if (refused(share, notes)) return null;
                    return detail(share.optJSONObject("videoData"), id, photo, story, null, notes);
                }
                JSONObject module = root.optJSONObject("ItemModule");
                if (module != null && module.has(id)) {
                    describe(module.optJSONObject(id), id, notes);
                    return item(module.optJSONObject(id), id, photo);
                }
                continue;
            }
            JSONObject scope = root.optJSONObject("__DEFAULT_SCOPE__");
            if (scope == null) continue;
            JSONObject global = scope.optJSONObject("webapp.reflow.global.queryData");
            JSONObject query = global == null ? null : global.optJSONObject("queryData");
            if (query != null) {
                if (query.has("share_item_id") && !id.equals(query.opt("share_item_id"))) return null;
                story |= query.optInt("story_type") == 1;
            }
            JSONObject detail = story ? scope.optJSONObject("webapp.reflow.story.detail") : null;
            if (detail == null && story) detail = scope.optJSONObject("webapp.story-detail");
            if (detail == null) detail = scope.optJSONObject("webapp.video-detail");
            if (detail == null) detail = scope.optJSONObject("webapp.reflow.video.detail");
            if (detail == null) detail = scope.optJSONObject("webapp.photo-detail");
            if (detail == null) detail = scope.optJSONObject("webapp.reflow.photo.detail");
            if (detail == null) continue;
            return detail(detail, id, photo, story, query, notes);
        }
        return null;
    }

    private static boolean unavailable(JSONObject data) {
        return data == null || stated(data) != Download.Problem.NONE;
    }

    private static boolean refused(JSONObject data, InstagramLookup.Notes notes) {
        if (data == null) return true;
        Download.Problem problem = stated(data);
        if (problem == Download.Problem.NONE) return false;
        notes.cause(problem);
        return true;
    }

    /** What the site says about this object. NONE when nothing stops it. */
    private static Download.Problem stated(JSONObject data) {
        if (data.optBoolean("downloadOff")) return Download.Problem.RIGHTS;
        int status = data.optInt("statusCode");
        // 10216 is a private post, 10222 a private account, 10204 a post that is no longer there.
        if (data.optBoolean("privateItem") || status == 10216 || status == 10222) return Download.Problem.PRIVATE;
        if (status == 10204 || data.optBoolean("isDeleted") || data.optBoolean("isUnavailable")
                || data.optBoolean("isExpired") || !data.optBoolean("isAvailable", true)
                || data.optBoolean("isBlocked")) return Download.Problem.GONE;
        return countMatches(data, "statusCode", 0) ? Download.Problem.NONE : Download.Problem.SITE;
    }

    private static void describe(JSONObject item, String id, InstagramLookup.Notes notes) {
        if (item == null || !id.equals(item.opt("id"))) return;
        refused(item, notes);
        // Older pages carry the handle alone in place of the author.
        Object author = item.opt("author");
        if (author instanceof JSONObject) author = ((JSONObject) author).opt("uniqueId");
        String text = item.isNull("desc") ? "" : item.optString("desc");
        JSONObject album = item.optJSONObject("imagePost");
        if (text.isEmpty() && album != null && !album.isNull("title")) text = album.optString("title");
        JSONArray slides = album == null ? null : album.optJSONArray("images");
        for (int i = 0; slides != null && i < slides.length(); i++) {
            JSONObject slide = slides.optJSONObject(i);
            if (slide != null && slide.optBoolean("downloadOff")) notes.cause(Download.Problem.RIGHTS);
        }
        notes.about(author instanceof String ? (String) author : null, text);
    }

    private static boolean countMatches(JSONObject source, String field, int count) {
        return source == null || source.isNull(field) || Integer.toString(count).equals(source.optString(field));
    }

    private static JSONArray detail(JSONObject detail, String id, boolean photo, boolean story, JSONObject query,
                                    InstagramLookup.Notes notes) throws Exception {
        if (refused(detail, notes)) return null;
        JSONObject info = detail.optJSONObject("itemInfo");
        if (refused(info, notes)) return null;
        JSONObject current = info.has("itemStruct") ? info.optJSONObject("itemStruct") : info;
        describe(current, id, notes);
        // pic_cnt describes the whole shared carousel. ug_photo_idx is only the sender's current slide.
        JSONArray selected = item(current, id, photo);
        if (selected == null) return null;
        int photos = current.optJSONObject("imagePost") == null ? 0 : selected.length();
        if (!countMatches(query, "pic_cnt", photos)) return null;
        if (!story) return selected;
        if (current.has("isStory") && !current.optBoolean("isStory")) return null;
        if (!detail.has("storyInfo")) return selected;
        return stories(detail.optJSONObject("storyInfo"), current, id, selected);
    }

    /** A feed or a list of suggestions is never proof of a user's ordered story sequence. */
    private static JSONArray stories(JSONObject series, JSONObject current, String id, JSONArray selected)
            throws Exception {
        if (unavailable(series) || series.optBoolean("hasMore")) return null;
        JSONArray clips = series.optJSONArray("orderedItems");
        if (clips == null) clips = series.optJSONArray("storyList");
        if (clips == null || clips.length() == 0 || clips.length() > MAX_ITEMS
                || !(series.has("total") || series.has("count"))
                || !countMatches(series, "total", clips.length())
                || !countMatches(series, "count", clips.length())) return null;
        JSONObject author = current.optJSONObject("author");
        String owner = author == null ? "" : author.optString("id", "");
        if (owner.isEmpty()) return null;
        Set<String> ids = new LinkedHashSet<>(), media = new LinkedHashSet<>();
        JSONArray all = new JSONArray();
        for (int i = 0; i < clips.length(); i++) {
            JSONObject clip = clips.optJSONObject(i);
            JSONObject creator = clip == null ? null : clip.optJSONObject("author");
            if (creator == null || !owner.equals(creator.opt("id")) || !clip.optBoolean("isStory")
                    || clip.optBoolean("isAd") || unavailable(clip)) return null;
            String key = clip.optString("id", "");
            if (!key.equals(clip.opt("id")) || !ids.add(key)) return null;
            JSONArray entries = id.equals(key) ? selected : item(clip, key, false);
            if (entries == null || all.length() + entries.length() > MAX_ITEMS) return null;
            for (int n = 0; n < entries.length(); n++) {
                JSONObject entry = entries.getJSONObject(n);
                String url = entry.optString("url", entry.optString("fallback"));
                if (!entry.optBoolean("unavailable") && !media.add(url)) return null;
                all.put(entry);
            }
        }
        return ids.contains(id) ? PublicPost.album(all) : null;
    }

    static JSONArray item(JSONObject item, String id, boolean photo) throws Exception {
        // A 19-digit post ID must never pass through floating-point conversion.
        if (item == null || id == null || id.isEmpty() || !id.equals(item.opt("id"))) return null;
        if (unavailable(item)) return null;
        JSONObject post = item.optJSONObject("imagePost");
        if (post != null) return images(post);
        // A photo URL must not silently turn into the cover, music or slideshow video.
        if (photo || !item.isNull("imagePost")) return null;
        JSONArray clip = video(item.optJSONObject("video"));
        JSONObject music = item.optJSONObject("music");
        if (clip != null && music != null && Boolean.TRUE.equals(music.opt("original")) &&
                !music.optBoolean("isCopyrighted") && !item.optBoolean("itemMute")) clip.getJSONObject(0).put("own", true);
        return clip;
    }

    private static JSONArray images(JSONObject post) throws JSONException {
        JSONArray slides = post.optJSONArray("images");
        if (unavailable(post) || post.optBoolean("hasMore") || slides == null || slides.length() == 0
                || slides.length() > MAX_ITEMS || !countMatches(post, "imageCount", slides.length())
                || !countMatches(post, "count", slides.length())) return null;
        JSONArray result = new JSONArray();
        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < slides.length(); i++) {
            JSONObject slide = slides.optJSONObject(i);
            if (slide != null && slide.optBoolean("downloadOff")) return null;
            if (unavailable(slide)) { result.put(PublicPost.missing(false)); continue; }
            int width = slide.optInt("imageWidth"), height = slide.optInt("imageHeight");
            List<Variant> versions = new ArrayList<>();
            // Only sources owned by this slide. A urlList contains mirrors of one size.
            imageVersion(versions, slide.optJSONObject("originalImageURL"), width, height);
            imageVersion(versions, slide.optJSONObject("originImageURL"), width, height);
            imageVersion(versions, slide.optJSONObject("imageURL"), width, height);
            JSONArray alternatives = slide.optJSONArray("imageVersions");
            for (int n = 0; alternatives != null && n < alternatives.length(); n++)
                imageVersion(versions, alternatives.optJSONObject(n), 0, 0);
            if (versions.isEmpty()) { result.put(PublicPost.missing(false)); continue; }
            versions.sort(Comparator.comparingLong((Variant v) -> (long) v.width * v.height).reversed());
            Variant best = versions.get(0);
            Set<String> mirrors = new LinkedHashSet<>();
            for (Variant version : versions) mirrors.addAll(version.urls);
            for (String mirror : mirrors) if (!seen.add(mirror)) return null;
            Variant thumb = best;
            for (Variant version : versions)
                if (version.shortSide >= 256 && version.shortSide < thumb.shortSide) thumb = version;
            int same = 0;
            for (Variant version : versions)
                if (version.width == best.width && version.height == best.height) same += version.urls.size();
            result.put(entry(mirrors, "image", i == 0, best.width, best.height)
                    .put("compare", Math.min(same, mirrors.size())).put("thumbnail", thumb.urls.iterator().next()));
        }
        return PublicPost.album(result);
    }

    private static void imageVersion(List<Variant> versions, JSONObject source, int width, int height) {
        if (unavailable(source)) return;
        int w = source.optInt("width", source.optInt("imageWidth", width));
        int h = source.optInt("height", source.optInt("imageHeight", height));
        if (w < 0 || h < 0 || w > 65535 || h > 65535) return;
        Variant version = new Variant(w, h, Math.min(w, h), 0, 0);
        collect(version.urls, source.optJSONArray("urlList"), false);
        if (!version.urls.isEmpty()) versions.add(version);
    }

    private static JSONObject entry(Set<String> urls, String kind, boolean visible, int w, int h)
            throws JSONException {
        return new JSONObject().put("url", urls.isEmpty() ? null : urls.iterator().next()).put("urls", new JSONArray(urls))
                .put("kind", kind).put("visible", visible)
                .put("width", Math.max(0, w)).put("height", Math.max(0, h));
    }

    private static final class Variant {
        final Set<String> urls = new LinkedHashSet<>();
        final int width, height, shortSide;
        final long bitrate, bytes;

        Variant(int width, int height, int shortSide, long bitrate, long bytes) {
            this.width = width;
            this.height = height;
            this.shortSide = shortSide;
            this.bitrate = bitrate;
            this.bytes = bytes;
        }
    }

    private static JSONArray video(JSONObject video) throws JSONException {
        if (unavailable(video)) return null;
        int width = video.optInt("width"), height = video.optInt("height");
        List<Variant> variants = new ArrayList<>();
        JSONArray rates = video.optJSONArray("bitrateInfo");
        for (int i = 0; rates != null && i < rates.length(); i++) {
            JSONObject rate = rates.optJSONObject(i);
            JSONObject address = rate == null ? null : rate.optJSONObject("PlayAddr");
            if (address == null) continue;
            String key = address.optString("UrlKey", "").toLowerCase(Locale.ROOT);
            if (key.contains("bytevc2") || key.contains("h266") || rate.optInt("IsBytevc2") == 1) continue;
            int w = address.optInt("Width", rate.optInt("Width"));
            int h = address.optInt("Height", rate.optInt("Height"));
            int side = Math.min(w, h);
            long bitrate = rate.optLong("Bitrate");
            Matcher label = QUALITY.matcher(key);
            if (label.find()) {
                if (bitrate <= 0 && label.group(2) != null) bitrate = Long.parseLong(label.group(2));
                if (side <= 0) {
                    // The label refers to the short edge, even for vertical clips.
                    side = Integer.parseInt(label.group(1));
                    if (side == 540) side = 576;
                    if (width > 0 && height > 0) {
                        double scale = (double) side / Math.min(width, height);
                        w = (int) Math.round(width * scale);
                        h = (int) Math.round(height * scale);
                    }
                }
            }
            Variant variant = new Variant(w, h, side, bitrate, address.optLong("DataSize"));
            collect(variant.urls, address.optJSONArray("UrlList"), true);
            if (!variant.urls.isEmpty()) variants.add(variant);
        }
        Variant play = new Variant(width, height, Math.min(width, height), video.optLong("bitrate"), 0);
        collect(play.urls, video.opt("playAddr"), true);
        if (!play.urls.isEmpty()) variants.add(play);
        variants.sort(Comparator.comparingInt((Variant v) -> v.shortSide)
                .thenComparingLong(v -> v.bitrate).thenComparingLong(v -> v.bytes).reversed());

        Set<String> urls = new LinkedHashSet<>(), late = new LinkedHashSet<>(), files = new LinkedHashSet<>();
        for (Variant variant : variants) for (String url : variant.urls) {
            URI uri = URI.create(url);
            files.add(uri.getPath());
            // The player address on the site itself often refuses. The file servers come first.
            ("www.tiktok.com".equalsIgnoreCase(uri.getHost()) ? late : urls).add(url);
        }
        urls.addAll(late);
        // These two fields hold the copy with TikTok's watermark. It never competes on
        // resolution or bitrate: only a caller that found nothing else may use it.
        Set<String> marked = new LinkedHashSet<>();
        collect(marked, video.opt("downloadAddr"), true);
        JSONObject download = video.optJSONObject("download");
        if (download != null) collect(marked, download.opt("url"), true);
        marked.removeIf(url -> files.contains(URI.create(url).getPath()));
        if (urls.isEmpty() && marked.isEmpty()) return null;
        Variant best = variants.isEmpty() ? play : variants.get(0);
        JSONObject entry = entry(urls, "video", true, best.width, best.height);
        if (!marked.isEmpty()) entry.put("fallback", new JSONArray(marked));
        return new JSONArray().put(entry);
    }

    private static void collect(Set<String> urls, Object value, boolean video) {
        JSONArray list = value instanceof JSONArray ? (JSONArray) value : null;
        int count = list == null ? 1 : list.length();
        for (int i = 0; i < count; i++) {
            Object candidate = list == null ? value : list.opt(i);
            if (video && candidate instanceof JSONObject) candidate = ((JSONObject) candidate).opt("src");
            if (!(candidate instanceof String)) continue;
            String url = (String) candidate;
            if (url.startsWith("//")) url = "https:" + url;
            if (!MediaStoreIO.allowed(url, "TikTok")) continue;
            String lower = url.toLowerCase(Locale.ROOT);
            if (AUDIO.matcher(lower).find()) continue;
            String path = URI.create(url).getPath().toLowerCase(Locale.ROOT);
            if (path.isEmpty() || path.endsWith(".m3u8") || path.endsWith(".mpd")) continue;
            if ((video ? STILL : MOVIE).matcher(path).find()) continue;
            // These are separate video tracks. Saving one would silently drop the audio.
            if (video && (path.contains("/media-video-") || lower.contains("bytevc2"))) continue;
            urls.add(url);
        }
    }
}
