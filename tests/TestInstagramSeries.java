package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONObject;

/** Offline fixtures. No network, Android device or authenticated page is used by this test. */
public class TestInstagramSeries {
    private static final String CDN = "https://scontent.cdninstagram.com/";
    private static final String HIGHLIGHT = "highlight:17891413903502821";
    private static final String SERIES = "stories:example.one";
    private static int checks;

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
        checks++;
    }

    private static JSONObject source(String file, int w, int h) throws Exception {
        return new JSONObject().put("url", CDN + file).put("width", w).put("height", h);
    }

    private static JSONObject slide(int id, boolean video) throws Exception {
        JSONObject item = new JSONObject().put("id", id + "_123").put("pk", id).put("user_id", "123")
                .put("media_type", video ? 2 : 1).put("is_video", video).put("taken_at", 1600000000 + id)
                .put("original_width", 1080).put("original_height", 1920);
        JSONArray photos = new JSONArray()
                .put(source(id + "-small.jpg", 360, 640))
                .put(source(id + "-square.jpg", 1440, 1440))
                .put(source(id + "-full.jpg", 1080, 1920))
                .put(source(id + "-full.jpg", 1080, 1920))
                .put(source(id + "-crop.jpg", 2160, 3840).put("is_cropped", true));
        item.put("image_versions2", new JSONObject().put("candidates", photos));
        if (video) item.put("video_versions", new JSONArray()
                .put(source(id + ".mp4", 720, 1280))
                .put(source(id + "-best.mp4?a=1&b=2", 1080, 1920).put("bitrate", 3000))
                .put(source(id + "-other.mp4", 1080, 1920).put("bitrate", 1500))
                .put(source("sound.mp4", 2160, 3840).put("mime_type", "audio/mp4")));
        return item;
    }

    private static JSONObject group(boolean highlight) throws Exception {
        return new JSONObject().put("id", highlight ? HIGHLIGHT : "123")
                .put("reel_type", highlight ? "highlight_reel" : "user_reel")
                .put("user", new JSONObject().put("username", "Example.One").put("pk", "123"))
                .put("media_count", 2).put("has_more", false)
                .put("items", new JSONArray().put(slide(12, true)).put(slide(11, false)));
    }

    private static String html(JSONObject... groups) throws Exception {
        JSONArray array = new JSONArray();
        for (JSONObject group : groups) array.put(group);
        JSONObject data = new JSONObject().put("reels_media", array);
        return "<html><meta property='og:image' content='" + CDN + "avatar.jpg'>" +
                "<script>ignored()</script><script type='application/json' data-sjs>" +
                new JSONObject().put("data", data) + "</script></html>";
    }

    private static void reject(JSONObject group, String reason) throws Exception {
        check(InstagramSeries.parse(html(group), SERIES) == null, reason);
    }

    /** The slide that cannot be used keeps its place. The other one is still offered. */
    private static void missing(JSONObject group, String reason) throws Exception {
        JSONArray result = InstagramSeries.parse(html(group), SERIES);
        check(result != null && result.length() == 2 && result.getJSONObject(0).getString("url").endsWith("11-full.jpg"), reason);
        JSONObject slide = result.getJSONObject(1);
        check(slide.getBoolean("unavailable") && slide.getInt("index") == 2 && !slide.has("url"), reason + " row");
    }

    private static JSONObject changedItem(String name, Object value) throws Exception {
        JSONObject group = group(false);
        group.getJSONArray("items").getJSONObject(0).put(name, value);
        return group;
    }

    static final String PK = "3790123456789012345", OTHER = "3790123456789012346", OWNER = "528817151";
    private static final String STORY = "story:nasa:" + PK;

    /** A story as the page gives it since September 2026: addresses without sizes, nobody named. */
    static JSONObject bare(String pk, String owner, boolean video) throws Exception {
        JSONObject item = new JSONObject().put("pk", pk).put("id", pk + "_" + owner).put("taken_at", 1798570000L)
                .put("media_type", video ? 2 : 1).put("original_width", 1080).put("original_height", 1920).put("user", JSONObject.NULL);
        item.put("image_versions2", new JSONObject().put("candidates", new JSONArray()
                .put(source(pk + ".jpg?stp=dst-jpg_e15_tt6", 720, 1280))
                .put(source(pk + ".jpg?stp=c0.420.1080.1080a_dst-jpg_e35_s1080x1080", 1080, 1080))
                .put(source(pk + ".jpg?stp=dst-jpg_e15_p360x360", 360, 640))));
        if (video) item.put("video_versions", new JSONArray()
                .put(new JSONObject().put("type", 101).put("url", CDN + pk + "-a.mp4?s=1"))
                .put(new JSONObject().put("type", 102).put("url", CDN + pk + "-b.mp4?s=2"))
                .put(new JSONObject().put("type", 103).put("url", CDN + pk + "-a.mp4?s=1")));
        return item;
    }

    static JSONObject reel(String owner, String name, JSONObject... items) throws Exception {
        JSONArray list = new JSONArray();
        for (JSONObject item : items) list.put(item);
        return new JSONObject().put("id", owner).put("reel_type", "user_reel").put("seen", JSONObject.NULL)
                .put("latest_reel_media", 1798570000L).put("items", list)
                .put("user", new JSONObject().put("pk", owner).put("username", name));
    }

    static JSONObject lit(JSONObject... items) throws Exception {
        return reel(OWNER, "nasa", items).put("id", HIGHLIGHT).put("reel_type", "highlight_reel").put("title", "Apollo");
    }

    /** The two containers of today: a list of reels, or a connection of nodes. */
    static JSONObject listed(JSONObject... reels) throws Exception {
        JSONArray all = new JSONArray();
        for (JSONObject reel : reels) all.put(reel);
        return new JSONObject().put("xdt_api__v1__feed__reels_media", new JSONObject().put("reels_media", all));
    }

    static JSONObject linked(JSONObject... reels) throws Exception {
        JSONArray all = new JSONArray();
        for (JSONObject reel : reels) all.put(new JSONObject().put("cursor", reel.opt("id")).put("node", reel));
        // The connection goes on with the next person or the next highlight, not with more of this one.
        return new JSONObject().put("xdt_api__v1__feed__reels_media__connection", new JSONObject().put("edges", all)
                .put("page_info", new JSONObject().put("has_next_page", true).put("has_previous_page", true).put("end_cursor", "x")));
    }

    /** The nesting a story page puts around its data. The parser must not depend on it. */
    static String wrap(JSONObject data) throws Exception {
        JSONObject box = new JSONObject().put("__bbox", new JSONObject().put("complete", true)
                .put("result", new JSONObject().put("data", data)));
        JSONArray inner = new JSONArray().put("RelayPrefetchedStreamCache").put("next").put(new JSONArray())
                .put(new JSONArray().put("adp_PolarisStories").put(box));
        JSONObject outer = new JSONObject().put("require", new JSONArray().put(new JSONArray().put("ScheduledServerJS")
                .put("handle").put(JSONObject.NULL).put(new JSONArray().put(new JSONObject().put("__bbox",
                        new JSONObject().put("require", new JSONArray().put(inner)))))));
        return "<!DOCTYPE html><html><head><title>Stories</title><script>var reels_media = 1;</script></head><body>" +
                "<script type=\"application/json\" data-content-len=\"9\" data-sjs>{\"reel\": broken</script>" +
                "<script type=\"application/json\" data-content-len=\"10\" data-sjs>" + outer + "</script></body></html>";
    }

    private static JSONArray rows(JSONObject data, String key) throws Exception {
        JSONArray page = InstagramSeries.parse(wrap(data), key);
        JSONArray answer = InstagramSeries.parse(new JSONObject().put("data", data).put("status", "ok").toString(), key);
        check(String.valueOf(page).equals(String.valueOf(answer)), "a page and a bare answer say the same");
        return page;
    }

    private static void today() throws Exception {
        for (boolean connection : new boolean[]{false, true}) {
            JSONObject mine = reel(OWNER, "nasa", bare(OTHER, OWNER, false), bare(PK, OWNER, true));
            JSONArray found = rows(connection ? linked(mine) : listed(mine), STORY);
            check(found.length() == 1, "one story");
            JSONObject row = found.getJSONObject(0);
            check("video".equals(row.getString("kind")) && row.getJSONArray("urls").length() == 2 &&
                    row.getInt("index") == 1 && row.getBoolean("visible"), "every different address goes to the measuring");
            check(rows(connection ? linked(mine) : listed(mine), "stories:nasa").length() == 2, "all of a person");
            JSONObject shown = lit(bare(PK, OWNER, true), bare(OTHER, OWNER, false));
            check(rows(connection ? linked(shown) : listed(shown), HIGHLIGHT).length() == 2, "a highlight");
            found = rows(connection ? linked(shown) : listed(shown), HIGHLIGHT + ":" + OTHER);
            check(found.length() == 1 && "image".equals(found.getJSONObject(0).getString("kind")), "one of a highlight");
            check(rows(connection ? linked(shown) : listed(shown), HIGHLIGHT + ":77") == null, "not in this highlight");
            check(rows(connection ? linked(shown) : listed(shown), "stories:nasa") == null, "a highlight is not live");
        }
        // The list itself can also sit right under the name.
        JSONObject flat = new JSONObject().put("xdt_api__v1__feed__reels_media", new JSONArray().put(reel(OWNER, "nasa", bare(PK, OWNER, true))));
        check(rows(flat, STORY).length() == 1, "direct list");
        // Numbers as text, as numbers, or only inside the id.
        for (Object pk : new Object[]{PK, Long.parseLong(PK), JSONObject.NULL}) {
            JSONArray found = rows(listed(reel(OWNER, "nasa", bare(PK, OWNER, true).put("pk", pk))), STORY);
            check(found != null && found.length() == 1, "number of a story");
        }
        String longest = "12345678901234567890123";
        check(rows(listed(reel(OWNER, "nasa", bare(longest, OWNER, true))), "story:nasa:" + longest).length() == 1, "numbers stay text");
        // A person has two numbers, and only pk is the one in the addresses.
        JSONObject two = reel(OWNER, "nasa", bare(PK, OWNER, true).put("user", new JSONObject().put("pk", OWNER).put("id", "17841401474538262")));
        two.getJSONObject("user").put("id", "17841401474538262");
        check(rows(listed(two), STORY).length() == 1, "the other number of a person");
        // Without a name the number has to come from somewhere else.
        JSONObject unnamed = reel(OWNER, "nasa", bare(PK, OWNER, true));
        unnamed.getJSONObject("user").remove("username");
        check(rows(listed(unnamed), STORY) == null, "nobody says whose reel it is");
        InstagramLookup.Notes quiet = new InstagramLookup.Notes() {};
        check(InstagramSeries.read(wrap(listed(unnamed)), STORY, OWNER, quiet).rows.length() == 1, "known by number");
        check(InstagramSeries.read(wrap(listed(unnamed)), STORY, "1", quiet).rows == null, "another number");
        check(InstagramSeries.read(wrap(listed(reel(OWNER, "nasa", bare(PK, OWNER, true)))), STORY, "1", quiet).rows == null,
                "same name, another number");
        JSONObject nobody = lit(bare(PK, OWNER, true), bare(OTHER, OWNER, false));
        nobody.remove("user");
        check(rows(linked(nobody), HIGHLIGHT).length() == 2, "a highlight without its person");
        nobody.getJSONArray("items").getJSONObject(1).put("id", OTHER + "_9");
        check(rows(linked(nobody), HIGHLIGHT) == null, "stories of two people in one highlight");
    }

    /** What happens around the wanted story is not its fault. */
    private static void neighbors() throws Exception {
        JSONObject wanted = bare(PK, OWNER, true);
        JSONObject[] odd = {bare(OTHER, "999", true), bare(OTHER, OWNER, true).put("copyright_blocked", true),
                bare(OTHER, OWNER, true).put("is_ad", true), bare(OTHER, OWNER, true).put("ad_id", "12"),
                bare(OTHER, OWNER, true).put("video_versions", JSONObject.NULL), new JSONObject(), new JSONObject().put("pk", "x"),
                bare(OTHER, OWNER, true).put("id", OTHER + "_" + OWNER + "_1"), bare(OTHER, OWNER, true).put("pk", "5")};
        for (JSONObject neighbor : odd)
            check(rows(listed(reel(OWNER, "nasa", neighbor, wanted)), STORY).length() == 1, "neighbor " + neighbor);
        JSONObject part = reel(OWNER, "nasa", wanted).put("media_count", 9).put("has_more", true).put("next_max_id", "abc")
                .put("page_info", new JSONObject().put("has_next_page", true)).put("media_ids", new JSONArray().put(OTHER));
        check(rows(listed(part), STORY).length() == 1, "one story of a partial list");
        check(rows(listed(part), "stories:nasa") == null, "a partial list is not all the stories");
        JSONObject outer = listed(reel(OWNER, "nasa", wanted));
        outer.getJSONObject("xdt_api__v1__feed__reels_media").put("has_more", true);
        check(rows(outer, STORY).length() == 1 && rows(outer, "stories:nasa") == null, "partial answer");
        // Other people's reels, the one of the viewer and an advert, before and after.
        JSONObject viewer = reel("42", "owner.of.the.phone", bare("51", "42", false));
        JSONObject advert = reel("43", "some.shop", bare("52", "43", true).put("is_ad", true)).put("reel_type", "ad_reel");
        JSONObject mine = reel(OWNER, "NASA", wanted, bare(OTHER, OWNER, false));
        for (JSONObject data : new JSONObject[]{listed(viewer, advert, mine), listed(mine, viewer, advert), linked(viewer, mine, advert)}) {
            data.put("xdt_viewer", new JSONObject().put("user", new JSONObject().put("pk", "42").put("username", "owner.of.the.phone")));
            check(rows(data, STORY).length() == 1 && rows(data, "stories:nasa").length() == 2, "somebody else's reel");
        }
        check(rows(listed(viewer), STORY) == null, "only the viewer");
        // The wanted number in somebody else's reel is not the wanted story.
        check(rows(listed(reel("43", "some.shop", bare(PK, "43", true))), STORY) == null, "right number, wrong person");
        check(rows(listed(reel(OWNER, "nasa", bare(PK, "43", true))), STORY) == null, "right number, wrong owner");
        check(rows(listed(reel(OWNER, "nasa", bare(PK, OWNER, true).put("user", new JSONObject().put("pk", "43")))), STORY) == null,
                "right number, another author");
        check(rows(listed(reel(OWNER, "nasa", wanted, bare(PK, OWNER, false))), STORY) == null, "the same number twice");
        check(rows(listed(reel("43", "nasa", wanted)), STORY) == null, "owner of the reel");
        check(rows(listed(reel(OWNER, "nasa", wanted).put("id", "43")), STORY) == null, "number of the reel");
        // The page can repeat a series, whole or in part.
        JSONObject first = reel(OWNER, "nasa", wanted), all = reel(OWNER, "nasa", wanted, bare(OTHER, OWNER, false));
        check(rows(listed(first, all), "stories:nasa").length() == 2 && rows(listed(all, first), "stories:nasa").length() == 2,
                "the larger copy wins");
        check(rows(listed(reel(OWNER, "nasa"), all), "stories:nasa").length() == 2, "an empty copy");
        InstagramLookup.Notes quiet = new InstagramLookup.Notes() {};
        InstagramSeries empty = InstagramSeries.read(wrap(listed()), STORY, null, quiet);
        check(empty.absent(), "an empty answer");
        check(InstagramSeries.read(wrap(linked()), HIGHLIGHT, null, quiet).absent(), "an empty connection");
        check(InstagramSeries.read(wrap(listed(reel(OWNER, "nasa", bare(OTHER, OWNER, true)))), STORY, null, quiet).absent(), "gone from the reel");
        check(!InstagramSeries.read(wrap(new JSONObject().put("other", 1)), STORY, null, quiet).absent(), "a page without stories");
        check(!InstagramSeries.read(wrap(listed(reel(OWNER, "nasa", bare(PK, OWNER, true).put("video_versions", JSONObject.NULL)))),
                STORY, null, quiet).absent(), "there, but not readable");
        InstagramSeries closed = InstagramSeries.read(wrap(listed(reel(OWNER, "nasa", bare(PK, OWNER, true).put("copyright_blocked", 1)))),
                STORY, null, quiet);
        check(closed.rows == null && closed.reserved && !closed.absent(), "rights on the wanted story");
        for (String bad : new String[]{null, "", "story", "story:nasa", "story:nasa:0", "story:na sa:5", "stories:nasa:5", "highlight:x",
                HIGHLIGHT + ":x", HIGHLIGHT + ":5:6", "story:nasa:" + "9".repeat(80)})
            check(InstagramSeries.parse(wrap(listed(all)), bad) == null, "key " + bad);
        check(InstagramSeries.parse(null, STORY) == null && InstagramSeries.parse("", STORY) == null, "nothing to read");
        check(InstagramSeries.parse(wrap(listed(all)) + " ".repeat(8 * 1024 * 1024), STORY) == null, "too large");
    }

    private static JSONObject only(JSONObject item) throws Exception {
        JSONArray found = rows(listed(reel(OWNER, "nasa", item)), STORY);
        return found == null ? null : found.getJSONObject(0);
    }

    private static void files() throws Exception {
        // The largest whole picture, never the square crop, and every one of the same size is compared.
        JSONObject photo = only(bare(PK, OWNER, false));
        check(photo.getString("url").equals(CDN + PK + ".jpg?stp=dst-jpg_e15_tt6") && photo.getInt("width") == 720 &&
                photo.getJSONArray("urls").length() == 2 && !photo.toString().contains("stp=c0"), "whole picture");
        JSONObject item = bare(PK, OWNER, false);
        item.getJSONObject("image_versions2").put("candidates", new JSONArray().put(source("a.jpg?stp=dst-jpg_e35", 1080, 1920))
                .put(source("b.jpg?stp=dst-jpg_e35", 1080, 1920)).put(source("c.jpg", 1440, 1440)));
        photo = only(item);
        check(photo.getInt("compare") == 2 && photo.getJSONArray("urls").length() == 2, "same size, measured");
        // Without the shape of the original, the first picture gives it.
        item.remove("original_width");
        check(only(item).getInt("height") == 1920 && !only(item).toString().contains("c.jpg"), "shape from the list");
        // A mobile page gives one square address and no sizes at all.
        item.getJSONObject("image_versions2").put("candidates", new JSONArray().put(new JSONObject().put("url", CDN + "square.jpg?stp=dst-jpg_e35")));
        item.put("original_width", 1080).put("original_height", 1080);
        check(only(item).getString("url").contains("square.jpg"), "one picture without sizes");
        item.remove("original_width");
        item.remove("original_height");
        check(only(item).getString("url").contains("square.jpg"), "nothing but an address");
        item.getJSONObject("image_versions2").put("candidates", new JSONArray().put(new JSONObject().put("url", CDN + "x.jpg?stp=c0.1.2.3a")));
        check(only(item) == null, "only a crop");
        // Sizes known for some versions only: all of them are offered, and the measured file decides.
        JSONObject clip = bare(PK, OWNER, true);
        clip.getJSONArray("video_versions").put(source("sized.mp4", 720, 1280)).put(source("sound.mp4", 0, 0).put("mime_type", "audio/mp4"));
        JSONObject video = only(clip);
        check(video.getJSONArray("urls").length() == 3 && video.getString("url").endsWith("sized.mp4") &&
                !video.toString().contains("sound.mp4"), "known and unknown sizes");
        check(video.getString("poster").contains(PK + ".jpg") && !video.getString("poster").contains("stp=c0"), "poster");
        clip.put("video_versions", new JSONArray().put(source("wide.mp4", 1280, 720)));
        check(only(clip).getString("url").endsWith("wide.mp4"), "a video is not a crop");
        JSONArray many = new JSONArray();
        for (int i = 0; i < 500; i++) many.put(new JSONObject().put("url", CDN + "v" + i + ".mp4"));
        check(only(clip.put("video_versions", many)).getJSONArray("urls").length() == MediaStoreIO.IG_VIDEO_LIMIT, "bounded list");
        for (String url : new String[]{"http://scontent.cdninstagram.com/v.mp4", "https://evil.example/v.mp4",
                "https://scontent.cdninstagram.com.evil.example/v.mp4", "https://user@scontent.cdninstagram.com/v.mp4",
                CDN + "v.jpg", CDN + "v/t51.2885-19/v.mp4", CDN + "audio/v.mp4", "javascript:alert(1)", "", "\u0000"})
            check(only(bare(PK, OWNER, true).put("video_versions", new JSONArray().put(new JSONObject().put("url", url)))) == null, "address " + url);
        check(only(bare(PK, OWNER, true).put("video_versions", new JSONObject().put("url", CDN + "v.mp4"))) == null, "not a list");
        check(only(bare(PK, OWNER, true).put("media_type", 1)) == null, "a photo with a video in it");
        check(only(bare(PK, OWNER, true).put("media_type", 19)) == null, "unknown type");
        // What the engine will accept as it is.
        String page = Links.IG + "stories/nasa/" + PK + "/";
        Album album = Album.of(rows(listed(reel(OWNER, "nasa", bare(PK, OWNER, true))), STORY), "Instagram", page, PublicPost.AGENT, true, null);
        check(album.safe && album.slides.size() == 1 && album.slides.get(0).urls.size() == 2 && album.slides.get(0).video, "album");
    }

    private static void privacy() throws Exception {
        InstagramLookup.Notes quiet = new InstagramLookup.Notes() {};
        JSONObject mine = reel(OWNER, "nasa", bare(PK, OWNER, true));
        check(InstagramSeries.read(wrap(listed(mine)), STORY, null, quiet).closed == null, "not said");
        mine.getJSONObject("user").put("is_private", false);
        check(Boolean.FALSE.equals(InstagramSeries.read(wrap(listed(mine)), STORY, null, quiet).closed), "public");
        mine.getJSONArray("items").getJSONObject(0).put("user", new JSONObject().put("pk", OWNER).put("is_private", true));
        check(Boolean.TRUE.equals(InstagramSeries.read(wrap(listed(mine)), STORY, null, quiet).closed), "private wins");
        // The viewer's own profile says nothing about the one that was asked for.
        JSONObject viewer = reel("42", "me", bare("51", "42", false));
        viewer.getJSONObject("user").put("is_private", true);
        check(InstagramSeries.read(wrap(listed(viewer, reel(OWNER, "nasa", bare(PK, OWNER, true)))), STORY, null, quiet).closed == null, "viewer");

        JSONObject nasa = new JSONObject().put("username", "nasa").put("pk", OWNER).put("id", "17841401474538262")
                .put("is_private", false).put("latest_reel_media", 1798571143L);
        JSONObject other = new JSONObject().put("username", "esa").put("pk", "7").put("is_private", true).put("latest_reel_media", 5);
        InstagramSeries.Profile found = InstagramSeries.profile(wrap(new JSONObject().put("xig_user_by_username", nasa).put("more", other)), "NASA");
        check(OWNER.equals(found.pk) && Boolean.FALSE.equals(found.closed) && found.latest == 1798571143L, "public profile");
        nasa.put("latest_reel_media", JSONObject.NULL).remove("is_private");
        found = InstagramSeries.profile(wrap(new JSONObject().put("user", nasa)), "nasa");
        check(found.closed == null && found.latest == -1, "a profile that says little");
        nasa.put("latest_reel_media", 0);
        check(InstagramSeries.profile(wrap(new JSONObject().put("user", nasa)), "nasa").latest == 0, "nothing live");
        check(InstagramSeries.profile(wrap(new JSONObject().put("user", other)), "nasa") == null, "somebody else");
        check(InstagramSeries.profile(null, "nasa") == null && InstagramSeries.profile("<html></html>", "nasa") == null, "no profile");
        String lit = wrap(new JSONObject().put("props", new JSONObject().put("highlight_id", HIGHLIGHT)
                .put("user", new JSONObject().put("id", 528817151).put("username", "nasa"))));
        check("nasa".equals(InstagramSeries.owner(lit, HIGHLIGHT.substring(10))) && InstagramSeries.owner(lit, "1") == null
                && InstagramSeries.owner(null, "1") == null, "whose highlight");
        check(InstagramSeries.owner(lit.replace("\"nasa\"", "\"../login\""), HIGHLIGHT.substring(10)) == null, "a name that is an address");

        // One record by itself, as media/info gives it.
        JSONObject alone = bare(PK, OWNER, true).put("user", new JSONObject().put("pk", OWNER).put("username", "nasa").put("is_private", false));
        InstagramSeries one = InstagramSeries.one(alone, STORY, null, quiet);
        check(one.rows.length() == 1 && Boolean.FALSE.equals(one.closed), "one record");
        check(InstagramSeries.one(alone, HIGHLIGHT + ":" + PK, null, quiet).rows.length() == 1, "one record of a highlight");
        check(InstagramSeries.one(alone, "stories:nasa", null, quiet).rows == null, "a series is not one record");
        check(InstagramSeries.one(alone, "story:nasa:" + OTHER, null, quiet).rows == null, "another record");
        check(InstagramSeries.one(alone, "story:esa:" + PK, null, quiet).rows == null, "another person");
        check(InstagramSeries.one(alone, STORY, "1", quiet).rows == null && InstagramSeries.one(null, STORY, null, quiet).rows == null, "no record");
    }

    public static void main(String[] args) throws Exception {
        String page = html(group(true), group(false));
        JSONArray results = InstagramSeries.parse(page, SERIES);
        check(results != null && results.length() == 2, "collection and count");
        JSONObject photo = results.getJSONObject(0), video = results.getJSONObject(1);
        check(photo.getString("url").equals(CDN + "11-full.jpg") && "image".equals(photo.getString("kind")),
                "chronology and uncropped photo");
        check(photo.getInt("width") == 1080 && photo.getInt("height") == 1920 && photo.getBoolean("visible"),
                "first dimensions");
        check(photo.getJSONArray("urls").length() == 2 &&
                photo.getJSONArray("urls").getString(1).endsWith("small.jpg"), "photo fallbacks");
        check(video.getString("url").equals(CDN + "12-best.mp4?a=1&b=2") && !video.getBoolean("visible"),
                "signed URL and video quality");
        check("video".equals(video.getString("kind")) && video.getJSONArray("urls").length() == 3,
                "video instead of cover");
        // Once this gave the whole series. A link to one story now saves that story.
        JSONArray one = InstagramSeries.parse(page, "story:EXAMPLE.one:12");
        check(one.length() == 1 && one.getJSONObject(0).getString("url").endsWith("12-best.mp4?a=1&b=2") &&
                one.getJSONObject(0).getBoolean("visible") && one.getJSONObject(0).getInt("index") == 1, "selected story");
        check(InstagramSeries.parse(page, "story:example.one:13") == null, "wrong story");
        check(InstagramSeries.parse(page, "stories:other") == null, "wrong user");
        check(InstagramSeries.parse(page, HIGHLIGHT).getJSONObject(0).getString("kind").equals("video"),
                "original highlight order");
        check(InstagramSeries.parse(page, "highlight:123") == null, "story id is not a highlight");
        check(InstagramSeries.parse(html(group(true)), SERIES) == null, "highlight is not active series");
        check(InstagramSeries.parse(html(group(false)), "highlight:123") == null, "wrong collection type");
        String map = new JSONObject().put("reels", new JSONObject().put("123", group(false))).toString();
        check(InstagramSeries.parse(map, SERIES).length() == 2, "keyed map");
        check(InstagramSeries.parse(map.replace("\"123\":{", "\"987\":{"), SERIES) == null, "wrong map key");
        JSONObject highlight = group(true).put("id", HIGHLIGHT.substring(10)).put("reel_type", (Object) null);
        check(InstagramSeries.parse(new JSONObject().put("highlight", highlight).toString(), HIGHLIGHT) != null,
                "explicit highlight with numeric id");
        check(InstagramSeries.parse(new JSONObject().put("reels", new JSONObject().put(HIGHLIGHT, highlight))
                .toString(), HIGHLIGHT) != null, "highlight keyed map");
        check(InstagramSeries.parse(html(group(false), group(false)), SERIES).length() == 2,
                "identical copies");
        check(InstagramSeries.parse(html(group(false).put("media_ids", new JSONArray().put(11).put(12))
                .put("media_count", (Object) null)), SERIES) != null, "verified media id list");
        JSONObject wrapped = new JSONObject().put("xdt_api__v1__feed__reels_media",
                new JSONObject().put("reels_media", new JSONArray().put(group(false))));
        check(InstagramSeries.parse("<script>window._sharedData = " + wrapped + ";</script>", SERIES).length() == 2,
                "nested GraphQL payload");
        check(InstagramSeries.parse(page.replace("reels_media", "suggestions"), SERIES) == null, "wrong key");
        check(InstagramSeries.parse(page.replace("reels_media", "xdt_api__v1__feed__reels_media"), SERIES) != null,
                "direct GraphQL array");
        check(InstagramSeries.parse(page, "story:example.one:") == null, "malformed key");
        check(InstagramSeries.parse("<meta property='og:image' content='avatar.jpg'>", SERIES) == null, "no data");
        check(InstagramSeries.parse("{\"reels_media\":[{", SERIES) == null, "truncated");
        check(InstagramSeries.parse("{\"reels_media\":" + "[".repeat(101) + "]".repeat(101) + "}", SERIES) == null,
                "nesting limit");
        reject(group(false).put("media_count", 4), "count");
        // Instagram no longer counts its stories. Without a count nothing says that some are missing.
        check(InstagramSeries.parse(html(group(false).put("media_count", (Object) null)), SERIES).length() == 2, "no count");
        reject(group(false).put("has_more", true), "next page");
        reject(group(false).put("has_more", 1), "numeric pagination");
        reject(group(false).put("page_info", new JSONObject().put("has_previous_page", true)), "previous page");
        reject(group(false).put("media_ids", new JSONArray().put(11).put(456)), "wrong media list");
        reject(group(false).put("user_id", "124"), "owner mismatch");
        reject(group(false).put("id", "124"), "collection id mismatch");
        reject(changedItem("user", new JSONObject().put("username", "other")), "foreign slide");
        reject(changedItem("id", "12_999"), "foreign owner suffix");
        reject(changedItem("pk", 42), "wrong pk");
        missing(changedItem("video_versions", null), "no video versions");
        missing(changedItem("video_versions", new JSONArray().put(source("cover.jpg", 1080, 1920))), "cover only");
        missing(changedItem("video_versions", new JSONArray().put(source("audio.mp4", 1080, 1920))), "audio only");
        missing(changedItem("is_unavailable", true), "removed slide");
        missing(changedItem("is_available", false), "unavailable slide");
        JSONObject empty = changedItem("is_unavailable", true);
        empty.getJSONArray("items").getJSONObject(1).put("is_unavailable", true);
        reject(empty, "no usable slide");
        // An advert between the stories used to cost the whole series. It is only left out.
        JSONArray left = InstagramSeries.parse(html(changedItem("is_ad", true)), SERIES);
        check(left.length() == 1 && left.getJSONObject(0).getString("url").endsWith("11-full.jpg"), "advert");
        reject(group(false).put("id", JSONObject.NULL), "explicit null id");
        JSONObject nulls = group(false);
        nulls.getJSONObject("user").put("id", JSONObject.NULL);
        nulls.getJSONArray("items").getJSONObject(0).put("owner_id", JSONObject.NULL).put("pk", JSONObject.NULL);
        check(InstagramSeries.parse(html(nulls), SERIES).length() == 2, "explicit nulls are missing values");
        Download.Problem[] cause = {Download.Problem.NONE};
        String[] author = {null};
        InstagramLookup.Notes notes = new InstagramLookup.Notes() {
            public void about(String name, String text) { author[0] = name; }
            public void cause(Download.Problem problem) { cause[0] = problem; }
        };
        check(InstagramSeries.parse(page, SERIES, notes) != null && "example.one".equalsIgnoreCase(author[0])
                && cause[0] == Download.Problem.NONE, "author of the series");
        check(InstagramSeries.parse(html(changedItem("copyright_blocked", true)), SERIES, notes) == null
                && cause[0] == Download.Problem.RIGHTS, "stated restriction");
        missing(changedItem("is_video", false), "contradictory type");
        reject(changedItem("copyright_blocked", true), "copyright blocked");
        reject(changedItem("can_download", false), "download disabled");
        reject(changedItem("can_download", 0), "download disabled number");
        reject(changedItem("clips_music_attribution_info", new JSONObject().put("should_mute_audio", true)),
                "mute restriction");
        reject(group(false).put("items", new JSONArray().put(slide(11, false)).put(slide(11, false))), "duplicate");
        check(InstagramSeries.parse(page.replace(CDN, "https://cdninstagram.com.example/"), SERIES) == null, "host");
        check(InstagramSeries.parse(page.replace(CDN, CDN + "v/t51.2885-19/"), SERIES) == null, "avatars");
        check(InstagramSeries.parse(html(group(false), group(false).put("items",
                new JSONArray().put(slide(15, false)).put(slide(16, true)))), SERIES) == null, "ambiguous");
        JSONArray many = new JSONArray();
        for (int i = 1; i <= 100; i++) many.put(slide(i, false));
        JSONObject large = group(false).put("items", many).put("media_count", 100);
        check(InstagramSeries.parse(html(large), SERIES).length() == 100, "limit included");
        many.put(slide(101, true));
        reject(large.put("media_count", 101), "over limit");
        today();
        neighbors();
        files();
        privacy();
        System.out.println("Instagram series: " + checks + " checks passed");
    }
}
