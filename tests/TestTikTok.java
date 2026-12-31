package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

/** Offline public-page fixtures. No network, Android device, or signed CDN URLs required. */
public final class TestTikTok {
    private static final String ID = "7701866987609197837";
    private static final String OTHER = "7701866987609197838";
    private static final String IMAGE = "https://p16-sign-sg.tiktokcdn.com/slide-";
    private static final String VIDEO = "https://v16-webapp-prime.tiktok.com/video/";
    private static int checks;

    private static void check(boolean valid, String test) {
        if (!valid) throw new AssertionError(test);
        checks++;
    }

    private static String html(JSONObject item, int status) throws Exception {
        JSONObject detail = new JSONObject().put("statusCode", status)
                .put("itemInfo", new JSONObject().put("itemStruct", item));
        JSONObject root = new JSONObject().put("__DEFAULT_SCOPE__", new JSONObject()
                .put("webapp.video-detail", detail));
        return "<script src='app.js'></script>\n<script type=\"application/json\" "
                + "id = '__UNIVERSAL_DATA_FOR_REHYDRATION__' nonce='xyz'>\n"
                + root.toString().replace("/","\\u002F") + "\n</script>";
    }

    private static JSONObject photo(String... urls) throws Exception {
        return new JSONObject().put("imageWidth", 1600).put("imageHeight", 2400)
                .put("imageURL", new JSONObject().put("urlList", new JSONArray(urls)));
    }

    private static JSONObject variant(String key, long bitrate, int size, String... urls) throws Exception {
        JSONObject addr = new JSONObject().put("UrlList", new JSONArray(urls))
                .put("UrlKey", "v02001_" + key).put("DataSize", size);
        return new JSONObject().put("PlayAddr", addr).put("Bitrate", bitrate);
    }

    private static void photos() throws Exception {
        String mirror = "https://p77-sign-sg.tiktokcdn.com/slide-1.webp";
        String first = IMAGE + "1.webp?signature=a%2Bb%3D&expires=10";
        JSONArray slides = new JSONArray().put(photo("https://tiktokcdn.com.example.com/no.jpg",
                first, first, mirror)).put(photo(IMAGE + "2.jpg"));
        JSONObject item = new JSONObject().put("id", ID)
                .put("imagePost", new JSONObject().put("images", slides))
                .put("music", new JSONObject().put("playUrl", VIDEO + "sound.mp3"))
                .put("video", new JSONObject().put("playAddr", VIDEO + "preview.mp4"));
        String page = html(item, 0);
        JSONArray result = TikTokPost.parse(page, ID, true);
        check(result.length() == 2, "Two slides, no poster or sound");
        JSONObject a = result.getJSONObject(0), b = result.getJSONObject(1);
        check(a.getString("url").equals(first) && b.getString("url").equals(IMAGE + "2.jpg"), "Order and signatures");
        check(a.getString("kind").equals("image") && b.getString("kind").equals("image"), "Image types");
        check(a.getInt("width") == 1600 && a.getInt("height") == 2400, "Image size");
        check(a.getBoolean("visible") && !b.getBoolean("visible"), "Only the first is visible");
        check(a.getJSONArray("urls").length() == 2 && a.getJSONArray("urls").get(1).equals(mirror),
                "Per-slide mirrors, no duplicate or external host");
        check(TikTokPost.parse(page, ID, false).length() == 2, "Generic link preserves a photo post");
        check(TikTokPost.parse(page, OTHER, true) == null, "Similar 19-digit IDs are distinct");
        check(TikTokPost.parse(html(item, 10216), ID, true) == null, "Unavailable content");
        slides.put(photo("http://p16.tiktokcdn.com/3.jpg", VIDEO + "sound.m4a"));
        result = TikTokPost.item(item, ID, true);
        check(result.length() == 3 && result.getJSONObject(1).getString("url").equals(IMAGE + "2.jpg"), "One bad slide");
        JSONObject gone = result.getJSONObject(2);
        check(gone.getBoolean("unavailable") && gone.getInt("index") == 3 && !gone.has("url")
                && gone.getString("kind").equals("image"), "The missing slide keeps its number");
        slides.put(2, photo(IMAGE + "3.jpg").put("isUnavailable", true));
        check(TikTokPost.item(item, ID, true).getJSONObject(2).getBoolean("unavailable"), "Slide removed by the site");
        slides.put(2, photo(IMAGE + "3.jpg").put("downloadOff", true));
        check(TikTokPost.item(item, ID, true) == null, "Downloads off on a slide");
        slides.put(2, photo(first));
        check(TikTokPost.item(item, ID, true) == null, "No duplicate slides");
        slides.put(2, photo(VIDEO + "clip.mp4"));
        check(TikTokPost.item(item, ID, true).getJSONObject(2).getBoolean("unavailable"), "No clip as a slide");
        item.put("imagePost", new JSONObject().put("images", new JSONArray().put(photo(VIDEO + "clip.mp4"))));
        check(TikTokPost.item(item, ID, true) == null, "No usable slide");
        item.put("imagePost", new JSONObject());
        check(TikTokPost.item(item, ID, false) == null, "Broken album cannot become a preview clip");
    }

    private static void sounds() throws Exception {
        JSONObject music = new JSONObject().put("playUrl", VIDEO + "sound.mp3");
        JSONObject item = new JSONObject().put("id", ID).put("music", music)
                .put("video", new JSONObject().put("playAddr", VIDEO + "clip.mp4"));
        check(!TikTokPost.item(item, ID, false).getJSONObject(0).has("own"), "A silent site is not a yes");
        music.put("original", false);
        check(!TikTokPost.item(item, ID, false).getJSONObject(0).has("own"), "Music of the library");
        music.put("original", true);
        JSONArray clip = TikTokPost.item(item, ID, false);
        check(clip.getJSONObject(0).getBoolean("own"), "Sound of the author");
        String page = "https://www.tiktok.com/@a/video/" + ID;
        check(Album.of(clip, "TikTok", page, PublicPost.AGENT, true, null).slides.get(0).own, "Said by the page itself");
        check(!Album.of(clip, "TikTok", page, "Mozilla/5.0", true, null).slides.get(0).own, "Not by the browser");
        music.put("isCopyrighted", true);
        check(!TikTokPost.item(item, ID, false).getJSONObject(0).has("own"), "Protected sound");
        music.remove("isCopyrighted");
        item.put("itemMute", true);
        check(!TikTokPost.item(item, ID, false).getJSONObject(0).has("own"), "Muted post");
    }

    private static String reflow(JSONObject item, JSONObject query, JSONObject stories) throws Exception {
        JSONObject detail = new JSONObject().put("statusCode", 0).put("storyInfo", stories)
                .put("itemInfo", new JSONObject().put("itemStruct", item));
        JSONObject scope = new JSONObject().put("webapp.reflow.video.detail", detail)
                .put("webapp.reflow.global.queryData", new JSONObject().put("queryData", query));
        return "<script id='__UNIVERSAL_DATA_FOR_REHYDRATION__'>"
                + new JSONObject().put("__DEFAULT_SCOPE__", scope) + "</script>";
    }

    private static void albums() throws Exception {
        JSONObject original = photo(IMAGE + "a.jpeg", IMAGE + "a-mirror.jpeg").getJSONObject("imageURL")
                .put("width", 2400).put("height", 3600);
        JSONObject preview = photo(IMAGE + "thumbnail.jpeg").getJSONObject("imageURL")
                .put("width", 80).put("height", 120);
        JSONObject first = photo(IMAGE + "a-medium.jpeg").put("originalImageURL", original)
                .put("imageVersions", new JSONArray().put(preview));
        JSONArray photos = new JSONArray().put(first).put(photo(IMAGE + "b.jpeg"));
        JSONObject album = new JSONObject().put("images", photos).put("cover", photo(IMAGE + "cover.jpeg"))
                .put("shareCover", photo(IMAGE + "share.jpeg"));
        JSONObject post = new JSONObject().put("imagePost", album).put("id", ID);
        JSONObject query = new JSONObject().put("share_item_id", ID).put("pic_cnt", "2").put("ug_photo_idx", "1");
        JSONArray result = TikTokPost.parse(reflow(post, query, null), ID, true);
        JSONObject a = result.getJSONObject(0);
        check(result.length() == 2 && a.getInt("width") == 2400 && a.getInt("height") == 3600,
                "Choose declared resolution, ignore cover and starting index");
        check(a.getString("thumbnail").equals(IMAGE + "a-medium.jpeg"),
                "preview uses smaller slide rendition, never cover or tiny thumbnail");
        JSONArray addresses = a.getJSONArray("urls");
        check(addresses.length() == 4 && addresses.getString(0).equals(IMAGE + "a.jpeg")
                && addresses.getString(1).equals(IMAGE + "a-mirror.jpeg")
                && addresses.getString(2).equals(IMAGE + "a-medium.jpeg"), "Keep same-size mirrors together");
        check(a.getInt("compare") == 2, "Only copies of the top size are worth comparing");
        original.put("width", 400).put("height", 600);
        check(TikTokPost.item(post, ID, true).getJSONObject(0).getInt("width") == 1600,
                "Explicit size beats name alone");
        query.put("pic_cnt", 3);
        check(TikTokPost.parse(reflow(post, query, null), ID, true) == null, "Reject truncated photo list");
        query.put("pic_cnt", 0);
        check(TikTokPost.parse(reflow(post, query, null), ID, true) == null, "Zero count contradicts photo album");
        query.put("pic_cnt", 2).put("share_item_id", OTHER);
        check(TikTokPost.parse(reflow(post, query, null), ID, true) == null, "Reject conflicting share ID");
        album.put("hasMore", true);
        check(TikTokPost.item(post, ID, true) == null, "Refuse incomplete album pages");
        album.remove("hasMore");
        while (photos.length() < 35) photos.put(photo(IMAGE + photos.length() + ".jpeg"));
        check(TikTokPost.item(post, ID, true).length() == 35, "Full 35-slide album");
        photos.put(photo(IMAGE + "36.jpeg"));
        check(TikTokPost.item(post, ID, true) == null, "Never silently truncate a longer album");
    }

    private static void stories() throws Exception {
        JSONObject author = new JSONObject().put("id", "3245789");
        JSONObject clip = new JSONObject().put("id", ID).put("isStory", true).put("author", author)
                .put("video", new JSONObject().put("playAddr", VIDEO + "single.mp4"));
        JSONObject image = new JSONObject().put("id", OTHER).put("isStory", true).put("author", author)
                .put("imagePost", new JSONObject().put("images", new JSONArray().put(photo(IMAGE + "first.jpeg"))));
        JSONObject series = new JSONObject().put("count", 2).put("hasMore", false)
                .put("orderedItems", new JSONArray().put(image).put(clip));
        JSONObject query = new JSONObject().put("share_item_id", ID).put("story_type", "1");
        String page = reflow(clip, query, series);
        JSONArray result = TikTokPost.parse(page, ID, false);
        check(result.length() == 2 && result.getJSONObject(0).getString("kind").equals("image")
                && !result.getJSONObject(1).getBoolean("visible"), "Whole ordered story includes selected ID");
        check(TikTokPost.parse(reflow(clip, null, series), ID, false).length() == 1, "Do not expand ordinary posts");
        check(TikTokPost.parse(reflow(clip, null, series), ID, false, true).length() == 2, "Story permalink");
        series.put("hasMore", true);
        check(TikTokPost.parse(reflow(clip, query, series), ID, false) == null, "No partial story");
        series.put("hasMore", false).put("count", 3);
        check(TikTokPost.parse(reflow(clip, query, series), ID, false) == null, "Count must match");
        series.put("count", 2);
        image.put("author", new JSONObject().put("id", "900"));
        check(TikTokPost.parse(reflow(clip, query, series), ID, false) == null, "Ignore other authors");
        image.put("author", author).put("isStory", false);
        check(TikTokPost.parse(reflow(clip, query, series), ID, false) == null, "Never include suggested posts");
        JSONObject legacy = new JSONObject().put("SharingVideoModule", new JSONObject().put("videoData",
                new JSONObject().put("itemInfo", new JSONObject().put("itemStruct", clip))));
        String old = "<script id='SIGI_STATE'>" + legacy + "</script>";
        check(TikTokPost.parse(old, ID, false, true).length() == 1, "Legacy shared story");
        check(TikTokPost.parse(old, OTHER, false, true) == null, "Legacy story ID pinned");
        clip.put("isExpired", true);
        check(TikTokPost.parse(reflow(clip, null, null), ID, false, true) == null, "Expired story");
    }

    private static void videos() throws Exception {
        String best = VIDEO + "best.mp4", backup = VIDEO + "mirror.mp4", download = VIDEO + "download.mp4";
        JSONArray rates = new JSONArray()
                .put(variant("h264_720p_4000", 4000, 9000, VIDEO + "720.mp4"))
                .put(variant("bytevc2_2160p_5000", 5000, 9000, VIDEO + "unplayable.mp4"))
                .put(variant("h264_1080p_1000", 1000, 3100, VIDEO + "lower.mp4"))
                .put(variant("bytevc1_2160p_4000", 4000, 9000, VIDEO + "media-video-hvc1/"))
                .put(variant("h264_1080p_2000", 2000, 2900, VIDEO + "smaller.mp4"))
                .put(variant("h264_1080p_2000", 2000, 3000, best, backup));
        JSONObject video = new JSONObject().put("width", 720).put("height", 1280)
                .put("bitrateInfo", rates).put("playAddr", new JSONArray()
                        .put(new JSONObject().put("src", VIDEO + "play.mp4"))
                        .put(new JSONObject().put("src", best)))
                .put("download", new JSONObject().put("url", download));
        JSONObject item = new JSONObject().put("id", ID).put("video", video);
        JSONArray result = TikTokPost.parse(html(item, 0), ID, false);
        JSONObject clip = result.getJSONObject(0);
        check(result.length() == 1 && clip.getString("kind").equals("video") && clip.getBoolean("visible"), "Video");
        check(clip.getInt("width") == 1080 && clip.getInt("height") == 1920, "Vertical quality");
        check(clip.getString("url").equals(best), "Resolution, then bitrate, then size");
        JSONArray urls = clip.getJSONArray("urls");
        check(urls.length() == 6 && urls.getString(1).equals(backup) && urls.getString(2).endsWith("smaller.mp4")
                && urls.getString(5).endsWith("play.mp4"), "Fallback order");
        check(clip.getJSONArray("fallback").length() == 1 && clip.getJSONArray("fallback").getString(0).equals(download)
                && !urls.toString().contains("download"), "The watermarked copy is never among the clean ones");
        video.getJSONObject("download").put("url", best + "?other=signature");
        check(!TikTokPost.item(item, ID, false).getJSONObject(0).has("fallback"), "Same file, not a marked copy");
        video.getJSONObject("download").put("url", download);
        String site = "https://www.tiktok.com/aweme/v1/play/?item_id=1";
        rates.put(variant("h264_1080p_9000", 9000, 9000, site));
        urls = TikTokPost.item(item, ID, false).getJSONObject(0).getJSONArray("urls");
        check(urls.getString(0).equals(best) && urls.getString(urls.length() - 1).equals(site), "File servers before the site");
        rates.remove(rates.length() - 1);
        check(TikTokPost.item(item, ID, true) == null, "Never save a clip as a photo");
        video.put("width", 1280).put("height", 720);
        check(TikTokPost.item(item, ID, false).getJSONObject(0).getInt("width") == 1920, "Landscape");
        video.remove("bitrateInfo");
        video.put("playAddr", "//v16-webapp-prime.tiktok.com/video/play.mp4");
        String legacy = "<script id=\"SIGI_STATE\">" + new JSONObject().put("ItemModule",
                new JSONObject().put(ID, item)) + "</script>";
        check(TikTokPost.parse(legacy, ID, false).getJSONObject(0).getString("url").equals(VIDEO + "play.mp4"),
                "Legacy page, HTTPS-relative direct source");
        video.remove("download");
        video.put("playAddr", VIDEO + "clip?mime_type=audio_mp4").put("cover", IMAGE + "cover.jpg");
        check(TikTokPost.item(item, ID, false) == null, "No audio or poster fallback");
        video.put("playAddr", IMAGE + "cover.jpg?token=abcd");
        check(TikTokPost.item(item, ID, false) == null, "No poster at the playback URL");
        video.put("downloadAddr", download);
        JSONObject last = TikTokPost.item(item, ID, false).getJSONObject(0);
        check(last.getJSONArray("urls").length() == 0 && !last.has("url")
                && last.getJSONArray("fallback").getString(0).equals(download), "Last resort, declared as such");
        video.put("playAddr", VIDEO + "play.mp4");
        String mobile = html(item, 0).replace("webapp.video-detail", "webapp.reflow.video.detail");
        JSONObject direct = TikTokPost.parse(mobile, ID, false).getJSONObject(0);
        check(direct.getString("url").equals(VIDEO + "play.mp4")
                && direct.getJSONArray("urls").length() == 1
                && direct.getJSONArray("fallback").getString(0).equals(download), "Mobile reflow page");
        item.put("id", Long.parseLong(ID));
        check(TikTokPost.item(item, ID, false) == null, "String ID required");
        item.put("id", ID).put("privateItem", true);
        check(TikTokPost.item(item, ID, false) == null, "Private post excluded");
    }

    private static PublicPost lookup(String body, boolean usable) throws Exception {
        String link = Links.TT + "@natgeo/video/" + ID;
        TestVisit.Web.fresh().on(link, 200, body);
        PublicPost post = new PublicPost(link);
        JSONArray media = post.resolve();
        check((media != null) == usable, "Expected " + (usable ? "a file" : "no file"));
        return post;
    }

    private static void reasons() throws Exception {
        JSONObject item = new JSONObject().put("id", ID).put("desc", "First line\n\nsecond").put("author",
                new JSONObject().put("uniqueId", "natgeo")).put("video", new JSONObject().put("playAddr", VIDEO + "play.mp4"));
        PublicPost post = lookup(html(item, 0), true);
        check(post.problem == Download.Problem.NONE && post.author.equals("natgeo")
                && post.caption.equals("First line second"), "Author and caption");
        Object[][] codes = {{10204, Download.Problem.GONE}, {10216, Download.Problem.PRIVATE},
                {10222, Download.Problem.PRIVATE}, {10101, Download.Problem.SITE}};
        for (Object[] code : codes)
            check(lookup(html(null, (Integer) code[0]), false).problem == code[1], "Status " + code[0]);
        check(lookup(html(item.put("privateItem", true), 0), false).problem == Download.Problem.PRIVATE, "Private");
        item.put("privateItem", false).put("downloadOff", true);
        post = lookup(html(item, 0), false);
        check(post.problem == Download.Problem.RIGHTS && post.rights, "Downloads off");
        JSONObject locked = new JSONObject().put("id", ID).put("imagePost", new JSONObject().put("images",
                new JSONArray().put(photo(IMAGE + "1.jpg")).put(photo(IMAGE + "2.jpg").put("downloadOff", true))));
        check(lookup(html(locked, 0), false).problem == Download.Problem.RIGHTS, "Downloads off on one slide");
        item.put("downloadOff", false).put("id", OTHER).put("privateItem", true);
        check(lookup(html(item, 0), false).problem == Download.Problem.SITE, "Another post says nothing about this one");
        item.put("id", ID).put("privateItem", false).put("isAd", true);
        lookup(html(item, 0), true);
        item.put("statusCode", JSONObject.NULL);
        lookup(html(item, 0), true);
    }

    public static void main(String[] args) throws Exception {
        photos();
        sounds();
        albums();
        stories();
        videos();
        reasons();
        check(TikTokPost.parse("<script id='SIGI_STATE'>{broken</script>", ID, false) == null, "Invalid JSON");
        check(TikTokPost.parse("<html>login</html>", ID, true) == null, "No public data");
        if (args.length == 3) {
            String page = Files.readString(Path.of(args[0]));
            JSONArray media = TikTokPost.parse(page, args[1], "image".equals(args[2]));
            check(media != null && media.length() > 0, "Expected media missing from public page");
            for (int i = 0; i < media.length(); i++) {
                JSONObject entry = media.getJSONObject(i);
                check(args[2].equals(entry.getString("kind")), "Unexpected media type");
                System.out.printf("%d %s %dx%d %s (%d URLs)%n", i + 1, entry.getString("kind"),
                        entry.getInt("width"), entry.getInt("height"), URI.create(entry.getString("url")).getHost(),
                        entry.getJSONArray("urls").length());
            }
        }
        System.out.println("TikTokPost OK (" + checks + ")");
    }
}
