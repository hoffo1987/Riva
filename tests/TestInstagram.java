package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.file.Files;
import java.nio.file.Path;

/** Run offline. An optional folder can supply HTML snapshots of the four public embeds. */
public class TestInstagram {
    private static final String CDN = "https://scontent.cdninstagram.com/";
    private static final String CODE = "Post_A-1";
    private static int checks;

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
        checks++;
    }

    private static String tag(String type) {
        return "<div class=\"Embed\" data-media-id=\"42\" data-media-type=\"" + type +
                "\" data-permalink=\"https://www.instagram.com/p/" + CODE + "/?utm_source=ig_embed\">";
    }

    private static JSONObject size(int w, int h) throws Exception {
        return new JSONObject().put("width", w).put("height", h);
    }

    private static JSONObject media(String type) throws Exception {
        return new JSONObject().put("__typename", type).put("shortcode", CODE).put("id", "42")
                .put("is_video", type.equals("GraphVideo")).put("dimensions", size(720, 900))
                .put("display_url", CDN + "cover.jpg");
    }

    private static String embed(JSONObject media) throws Exception {
        String type = media.getString("__typename");
        JSONObject context = new JSONObject().put("shortcode", CODE).put("type", type)
                .put("copyright_blocked", false);
        JSONObject data = new JSONObject().put("context", context)
                .put("gql_data", new JSONObject().put("shortcode_media", media));
        return tag(type) + "</div><script>" + new JSONObject().put("contextJSON", data.toString()) + "</script>";
    }

    private static JSONArray parse(String html) throws Exception {
        return InstagramPost.parse(html, CODE);
    }

    private static JSONObject edge(JSONObject node) throws Exception {
        return new JSONObject().put("node", node);
    }

    public static void main(String[] args) throws Exception {
        String image = tag("GraphImage") + "<img class='Avatar' src='" + CDN + "other.jpg'>" +
                "<img src='" + CDN + "small.jpg' class='EmbeddedMediaImage' srcset='" +
                CDN + "small.jpg 320w," + CDN + "full.jpg?a=1&amp;b=2 1080w, " +
                "https://evil.example/extra.jpg 1440w'></div><script>{\"contextJSON\":null}</script>";
        JSONObject first = parse(image).getJSONObject(0);
        check(first.getString("url").equals(CDN + "full.jpg?a=1&b=2"), "best image");
        check(first.getJSONArray("urls").length() == 2, "distinct sources");
        check(first.getBoolean("visible") && first.getInt("width") == 1080, "image dimensions");
        check(parse(image.replace("EmbeddedMediaImage", "HoverCardPhoto")) == null, "profile image");
        check(parse(image.replace("GraphImage", "GraphVideo")) == null, "poster");
        check(parse(image.replace("GraphImage", "GraphSidecar")) == null, "cover");
        check(parse(image.replace("data-media-id", "data-copyright-blocked='true' data-media-id")) == null,
                "blocked image");
        check(parse(image.replace("www.instagram.com", "www.instagram.com.example")) == null, "permalink host");
        check(InstagramPost.parse(image, "other") == null, "permalink code");
        check(parse(image + image) == null, "ambiguous post");
        check(parse("<html>login</html>") == null && parse(null) == null, "unavailable");

        JSONObject video = media("GraphVideo");
        check(parse(embed(video)) == null, "poster without video");
        video.put("video_url", CDN + "sound.m4a");
        check(parse(embed(video)) == null, "audio");
        video.put("video_url", CDN + "sound.mp4?mime_type=audio%2Fmp4");
        check(parse(embed(video)) == null, "audio MIME");
        video.put("video_url", CDN + "medium.mp4?autoplay=1&lang=it");
        video.put("video_versions", new JSONArray()
                .put(size(1440, 1800).put("url", CDN + "full.mp4"))
                .put(size(2880, 3600).put("url", CDN + "track.mp4").put("is_audio_only", true))
                .put(size(2880, 3600).put("url", "https://evil.example/stolen.mp4")));
        String page = embed(video);
        first = parse(page).getJSONObject(0);
        check(first.getString("kind").equals("video") && first.getString("url").equals(CDN + "full.mp4"),
                "best video");
        check(first.getJSONArray("urls").getString(1).equals(video.getString("video_url")), "fallback");
        video.put("dimensions", size(2160, 2700));
        video.getJSONArray("video_versions").put(size(720, 900).put("url", video.getString("video_url")));
        check(parse(embed(video)).getJSONObject(0).getString("url").equals(CDN + "full.mp4"),
                "specific source dimensions override nominal dimensions");
        check(parse(page.replace("false", "true")) == null, "copyright");
        check(parse(page.replace("GraphVideo", "GraphImage")) == null, "wrong type");
        check(parse(page.replace("data-media-id=\"42\"", "data-media-id=\"22\"")) == null, "wrong id");
        check(parse(page.substring(0, page.length() - 24)) == null, "truncated JSON");
        check(parse(embed(media("GraphVideo").put("shortcode", "Other").put("video_url", CDN + "v.mp4"))) == null,
                "wrong inner shortcode");
        check(parse(embed(media("GraphVideo").put("video_url", CDN + "v.mp4")
                .put("clips_music_attribution_info", new JSONObject().put("should_mute_audio", true)))) == null,
                "mute restriction");

        JSONObject photo = new JSONObject().put("id", "43").put("is_video", false)
                .put("dimensions", size(720, 900)).put("display_url", CDN + "720.jpg")
                .put("display_resources", new JSONArray()
                        .put(size(1500, 1500).put("src", CDN + "square.jpg"))
                        .put(size(1080, 1350).put("src", CDN + "1080.jpg")));
        JSONObject clip = new JSONObject().put("id", "44").put("is_video", true)
                .put("display_url", CDN + "poster.jpg").put("video_url", CDN + "movie.mp4");
        JSONObject children = new JSONObject().put("count", 2)
                .put("edges", new JSONArray().put(edge(photo)).put(edge(clip)));
        JSONObject album = media("GraphSidecar").put("edge_sidecar_to_children", children);
        JSONArray slides = parse(embed(album));
        check(slides.length() == 2 && slides.getJSONObject(0).getString("url").equals(CDN + "1080.jpg"),
                "carousel order and crop");
        check(slides.getJSONObject(0).getString("thumbnail").equals(CDN + "720.jpg"),
                "smaller preview does not replace full media");
        check(slides.getJSONObject(1).getString("poster").equals(CDN + "poster.jpg"),
                "mixed carousel keeps a distinct video poster");
        check(!slides.getJSONObject(1).getBoolean("visible") &&
                slides.getJSONObject(1).getString("url").equals(CDN + "movie.mp4"), "second slide");
        children.put("count", 3);
        check(parse(embed(album)) == null, "incomplete carousel");
        children.put("count", 2);
        clip.put("id", "43");
        check(parse(embed(album)) == null, "duplicate slide");
        clip.put("id", "44").remove("video_url");
        slides = parse(embed(album));
        check(slides.length() == 2 && slides.getJSONObject(0).getString("url").equals(CDN + "1080.jpg"),
                "one missing slide does not cost the others");
        JSONObject gone = slides.getJSONObject(1);
        check(gone.getBoolean("unavailable") && gone.getInt("index") == 2 && gone.getString("kind").equals("video")
                && !gone.has("url") && !gone.getBoolean("visible"), "missing video slide keeps its place");
        children.getJSONArray("edges").put(0, edge(clip)).put(1, edge(photo));
        slides = parse(embed(album));
        check(slides.getJSONObject(0).getBoolean("unavailable") && slides.getJSONObject(1).getInt("index") == 2
                && slides.getJSONObject(1).getBoolean("visible"), "first usable slide is the visible one");
        photo.put("is_unavailable", true);
        check(parse(embed(album)) == null, "no usable slide");
        photo.put("is_unavailable", false).put("copyright_blocked", true);
        check(parse(embed(album)) == null, "a rights flag on one slide stops the post");
        lookupChecks();
        realLifeChecks();
        screenChecks();
        if (args.length > 0) {
            Path folder = Path.of(args[0]);
            snapshot(folder, "1B8Ql_ystj", "image", 1, 640, 0);
            snapshot(folder, "DOwlKaqESnT", "image", 4, 1440, 1800);
            snapshot(folder, "CGYiiqKpU7U", "video", 1, 720, 720);
            snapshot(folder, "Cvk_-eXObCN", "video", 1, 1080, 1920);
        }
        System.out.println("Instagram: " + checks + " checks passed");
    }

    private static void lookupChecks() throws Exception {
        String reel = Links.IG + "reel/" + CODE + "/?utm_source=ig_web_copy_link";
        String primary = Links.IG + "p/" + CODE + "/embed/";
        String poster = embed(media("GraphVideo"));
        String video = embed(media("GraphVideo").put("video_url", CDN + "public.mp4"));
        int[] reads = {0};
        JSONArray media = InstagramLookup.find(reel, url -> {
            reads[0]++;
            return url.equals(reel) || url.equals(primary) ? null : video;
        });
        check(reads[0] == 3 && media.getJSONObject(0).getString("url").equals(CDN + "public.mp4"),
                "captioned page even if first embed missing");
        reads[0] = 0;
        try {
            InstagramLookup.find(reel, url -> {
                if (url.equals(reel)) return null;
                if (++reads[0] != 1) throw new AssertionError("request after rights restriction");
                return poster.replace("false", "true");
            });
            throw new AssertionError("rights");
        } catch (InstagramLookup.Rights expected) {
            check(reads[0] == 1, "stop at rights restriction");
        }
        String head = "<head><link rel='canonical' href='" + reel + "'>" +
                "<meta property='og:url' content='" + Links.IG + "test/reel/" + CODE + "/'>" +
                "<meta property='og:type' content='video'><meta property='og:video:type' content='video/mp4'>" +
                "<meta property='og:video' content='" + CDN + "clip.mp4?a=1&amp;b=2'></head>";
        check(InstagramLookup.sharedTarget(Links.IG + "share/reel/XYZ/", head).equals(reel), "shared canonical");
        check(InstagramLookup.sharedTarget(Links.IG + "share/story/XYZ/", head) == null, "wrong share type");
        check(InstagramLookup.sharedTarget(Links.IG + "share/reel/XYZ/", head.replace("test/reel/", "test/reel/B")) == null,
                "inconsistent canonical URL");
        check(InstagramLookup.find(reel, url -> url.equals(reel) ? head : poster)
                .getJSONObject(0).getString("url").equals(CDN + "clip.mp4?a=1&b=2"), "public OG player");
        check(InstagramLookup.find(reel, url -> url.equals(reel) ? head : "") == null, "no verified context");
        check(InstagramLookup.find(reel, url -> url.equals(reel) ? head.replace(CODE,"Other") : poster) == null,
                "unrelated OG player");
        check(InstagramLookup.find(reel, url -> url.equals(reel) ? head.replace(".mp4?",".jpg?") : poster) == null,
                "video cannot be a poster");
        JSONObject user = new JSONObject().put("is_private", false);
        JSONObject rendition = new JSONObject().put("url", CDN + "selected.mp4");
        JSONObject item = new JSONObject().put("__typename", "XIGPolarisVideoMedia")
                .put("media_type", 2).put("user", user).put("pk","42").put("code",CODE)
                .put("video_versions", new JSONArray().put(rendition).put(rendition));
        JSONObject post = new JSONObject().put("__typename","XIGPolarisVideoMedia").put("code", CODE)
                .put("pk", "42").put("gating_ruling",JSONObject.NULL).put("if_not_gated_logged_out",item);
        JSONObject data = new JSONObject().put("xig_polaris_media", post);
        JSONObject box = new JSONObject().put("result", new JSONObject().put("data", data));
        JSONObject page = new JSONObject().put("require",new JSONArray().put(new JSONObject().put("__bbox",box)));
        InstagramLookup.Reader publicPage = url -> url.equals(reel)
                ? head + "<script type='application/json'>" + page + "</script>" : poster;
        JSONObject result = InstagramLookup.find(reel,publicPage).getJSONObject(0);
        check(result.getString("url").equals(CDN+"selected.mp4") && result.getJSONArray("urls").length()==1,
                "verified public video and distinct variants");
        // Only a public player and matching embed with positive original-sound evidence qualify.
        user.put("pk","543");
        item.put("clips_metadata",new JSONObject().put("music_info",JSONObject.NULL)
                .put("original_sound_info",new JSONObject())).put("has_audio",true);
        JSONObject music = new JSONObject().put("uses_original_audio",true).put("should_mute_audio",false);
        JSONObject owner = new JSONObject().put("id","543");
        JSONObject confirmed = media("GraphVideo").put("owner",owner).put("clips_music_attribution_info",music);
        InstagramLookup.Reader matching = url -> url.equals(reel) ? publicPage.read(url) : embed(confirmed);
        InstagramLookup.Original[] known = {null};
        java.util.function.Consumer<InstagramLookup.Original> deny = v -> { throw new AssertionError("unverified audio"); };
        item.put("video_versions",new JSONArray().put(rendition).put(new JSONObject().put("url",CDN+"v2.mp4")));
        InstagramLookup.find(reel,matching,v -> known[0]=v);
        check(known[0]!=null,"verified original audio");
        String postLink = Links.IG + "p/" + CODE + "/";
        InstagramLookup.Original[] fromPost = {null};
        JSONArray expanded = InstagramLookup.find(postLink,
                url -> postLink.equals(url) ? publicPage.read(reel) : embed(confirmed.put("video_url",CDN+"embedded.mp4")),
                v -> fromPost[0]=v);
        check(fromPost[0]!=null && expanded.getJSONObject(0).getJSONArray("urls").length()==3,
                "single /p/ video checks the full public player even when an embed URL exists");
        confirmed.remove("video_url");
        check(known[0].higherPictures(CDN + "selected.mp4",null).isEmpty(), "unknown resolution never guessed");
        item.put("video_dash_manifest",TestSilentVideo.splitStreams()
                .replace("720","2160").replace("1280","3840"));
        InstagramLookup.find(reel,matching,v -> known[0]=v);
        VideoQuality testHD = TestVideoQuality.original();
        check(known[0].higherPictures(CDN + "selected.mp4",testHD).size()==1,"4K over 1080p");
        check(known[0].higherPictures(CDN + "unrelated.mp4",testHD).isEmpty(),"wrong MP4");
        check(!testHD.betterPicture(720,1280,60,8000000),"pixels first");
        check(testHD.betterPicture(1080,1920,60,8000000),"same resolution higher FPS");
        check(!testHD.betterPicture(1080,1920,30,500000),"lower rate not better");
        item.remove("video_dash_manifest");
        JSONArray manyVersions = new JSONArray();
        for (int i=0;i<14;i++) manyVersions.put(new JSONObject().put("url", CDN+"v"+i+".mp4"));
        item.put("video_versions",manyVersions);
        JSONArray manyResult=InstagramLookup.find(reel,matching,v -> known[0]=v);
        check(manyResult.getJSONObject(0).getJSONArray("urls").length()==14, "more than eight variants");
        item.put("video_versions",new JSONArray().put(rendition).put(new JSONObject().put("url",CDN+"v2.mp4")));
        InstagramLookup.find(reel,matching,v -> known[0]=v);
        java.util.List<String> files = new java.util.ArrayList<>(java.util.Arrays.asList(
                CDN+"selected.mp4",CDN+"v2.mp4"));
        known[0].order(files,java.util.Collections.emptyMap(),payload -> {
            check(payload.getBoolean("original") && payload.getBoolean("has_audio") && !payload.has("user")
                    && payload.getJSONArray("video_versions").length()==2, "only minimal product metadata");
            return new JSONArray("[1,0]");
        });
        check(files.get(0).endsWith("v2.mp4"),"honor yt-dlp order");
        for (String invalid : new String[]{"[]","[0,0]","[1,1]","[5,0]","[1,0,1]","[1.1,0]","[\"1\",0]"}) {
            known[0].order(files,java.util.Collections.emptyMap(),payload -> new JSONArray(invalid));
            check(files.get(0).endsWith("v2.mp4") && files.get(1).endsWith("selected.mp4"), "reject corrupt format order");
        }
        known[0].order(files,java.util.Collections.emptyMap(),payload -> { throw new IllegalStateException(); });
        check(files.get(0).endsWith("v2.mp4"),"native fallback on runtime failure");
        owner.put("id","wrong"); InstagramLookup.find(reel,matching,deny); owner.put("id","543");
        confirmed.put("id","41"); InstagramLookup.find(reel,matching,deny); confirmed.put("id","42");
        music.put("uses_original_audio",false); InstagramLookup.find(reel,matching,deny);
        music.put("uses_original_audio",true); music.remove("should_mute_audio"); InstagramLookup.find(reel,matching,deny);
        music.put("should_mute_audio",false); item.put("has_audio",false); InstagramLookup.find(reel,matching,deny);
        item.put("has_audio",true); item.getJSONObject("clips_metadata").remove("music_info");
        InstagramLookup.find(reel,matching,deny);
        InstagramLookup.find(reel,publicPage,deny);
        item.put("video_versions",new JSONArray().put(rendition));
        item.put("clips_metadata",new JSONObject().put("music_info",new JSONObject()));
        item.put("video_dash_manifest",TestSilentVideo.splitStreams());
        JSONObject silent = InstagramLookup.find(reel, url -> {
            if (!reel.equals(url)) throw new AssertionError("extra request");
            return publicPage.read(url);
        },deny).getJSONObject(0);
        check(silent.getBoolean("silent") && silent.getString("url").equals(CDN+"picture.mp4"),
                "use standalone picture track");
        check(silent.getJSONArray("urls").length() == 1, "do not append mixed alternatives");
        JSONObject second = new JSONObject(data.toString());
        JSONObject extra = second.getJSONObject("xig_polaris_media");
        JSONObject hi = extra.getJSONObject("if_not_gated_logged_out");
        hi.put("video_dash_manifest",TestSilentVideo.splitStreams()
                .replace("picture.mp4","vp9.mp4").replace("720","1080").replace("1280","1920")
                .replace("avc1.640028","vp09.00.40.08.00.01.01.01.00"));
        String[] answer = {new JSONObject().put("data",second).toString()};
        InstagramLookup.Reader enhanced = new InstagramLookup.Reader() {
            public String read(String url) throws Exception { return publicPage.read(url); }
            public String player(String code, String pk) {
                if (!CODE.equals(code) || !"42".equals(pk)) throw new AssertionError("query binding");
                return answer[0];
            }
        };
        JSONObject best = InstagramLookup.find(reel,enhanced,deny).getJSONObject(0);
        check(best.getString("url").equals(CDN+"vp9.mp4") && best.getBoolean("silent")
                && best.getInt("width")==1080 && best.getJSONArray("urls").length()==2, "public player upgrade");
        String saved = answer[0];
        for(String invalid : new String[]{null, "<html>", "{", saved+"{}", "{}"}) {
            answer[0] = invalid;
            check(InstagramLookup.find(reel,enhanced,deny).getJSONObject(0).getInt("width")==720, "unavailable upgrade");
        }
        for(String mismatch : new String[]{saved.replace("543","544"), saved.replace(CODE,"WrongCode"),
                saved.replace("is_private\":false","is_private\":true"), saved.replace("gating_ruling\":null","gating_ruling\":1")}) {
            // An answer about something else is not used, and does not cost the verified file.
            answer[0] = mismatch;
            JSONObject kept = InstagramLookup.find(reel,enhanced).getJSONObject(0);
            check(kept.getInt("width") == 720 && kept.getJSONArray("urls").length() == 1, "unverified alternate player");
        }
        answer[0] = saved.replace("music_info\":{}", "music_info\":null");
        check(InstagramLookup.find(reel,enhanced).getJSONObject(0).getInt("width") == 720, "different soundtrack attribution");
        answer[0] = saved.replace("\"has_audio\":true", "\"has_audio\":true,\"copyright_blocked\":true");
        check(!answer[0].equals(saved), "restriction fixture");
        try { InstagramLookup.find(reel,enhanced); throw new AssertionError("restriction stated on this post"); }
        catch (InstagramLookup.Rights expected) { checks++; }
        InstagramLookup.Reader broken = new InstagramLookup.Reader() {
            public String read(String url) throws Exception { return publicPage.read(url); }
            public String player(String code, String pk) throws Exception { throw new java.net.SocketTimeoutException(); }
        };
        check(InstagramLookup.find(reel,broken).getJSONObject(0).getInt("width") == 720, "failed upgrade");
        item.remove("video_dash_manifest");
        try { InstagramLookup.find(reel,publicPage); throw new AssertionError("missing standalone video"); }
        catch (InstagramLookup.Rights expected) { checks++; }
        item.remove("clips_metadata");
        user.put("is_private", true);
        try { InstagramLookup.find(reel,publicPage); throw new AssertionError("private owner"); }
        catch (InstagramLookup.Unavailable expected) { check(expected.problem == Download.Problem.PRIVATE, "private"); }
        user.put("is_private", false);
        post.put("gating_ruling", "LOGIN");
        try { InstagramLookup.find(reel,publicPage); throw new AssertionError("gated"); }
        catch (InstagramLookup.Unavailable expected) { check(expected.problem == Download.Problem.LOGIN, "gated"); }
        post.put("gating_ruling",JSONObject.NULL);
        item.put("pk","43");
        check(!InstagramLookup.find(reel,publicPage).toString().contains("selected.mp4"), "contradictory id");
    }

    private static String script(JSONObject post) throws Exception {
        JSONObject data = new JSONObject().put("xig_polaris_media", post == null ? JSONObject.NULL : post);
        return "<script type='application/json'>" + new JSONObject().put("require", new JSONArray().put(new JSONObject()
                .put("__bbox", new JSONObject().put("result", new JSONObject().put("data", data))))) + "</script>";
    }

    private static JSONObject publicPost(int type) throws Exception {
        return new JSONObject().put("media_type", type).put("code", CODE).put("pk", "42")
                .put("__typename", "XIGPolarisMedia").put("original_width", 1080).put("original_height", 1350)
                .put("user", new JSONObject().put("is_private", false).put("pk", "543").put("username", "natgeo"))
                .put("caption", new JSONObject().put("text", "One\n\ntwo"));
    }

    private static String page(JSONObject item) throws Exception {
        return script(new JSONObject().put("__typename", "XIGPolarisMedia").put("code", CODE).put("pk", "42")
                .put("gating_ruling", JSONObject.NULL).put("if_not_gated_logged_out", item));
    }

    private static JSONObject candidates(String... urls) throws Exception {
        JSONArray list = new JSONArray();
        for (String url : urls) list.put(new JSONObject().put("url", url));
        return new JSONObject().put("candidates", list);
    }

    /** Pages that miss, change or fail one at a time, as they do outside a laboratory. */
    private static void realLifeChecks() throws Exception {
        String reel = Links.IG + "reel/" + CODE + "/", post = Links.IG + "p/" + CODE + "/";
        String primary = post + "embed/", captioned = post + "embed/captioned/";
        String video = embed(media("GraphVideo").put("video_url", CDN + "public.mp4"));
        // Instagram answers 200 with no media when it wants an account, and changes its shape without notice.
        for (String main : new String[]{script(null), script(new JSONObject().put("code", CODE)), "<html>login</html>",
                "<script type='application/json'>{\"xig_polaris_media\":{broken</script>"})
            check(InstagramLookup.find(reel, url -> url.equals(reel) ? main : video)
                    .getJSONObject(0).getString("url").equals(CDN + "public.mp4"), "embed after an empty main page");
        String silentEmbed = tag("GraphVideo") + "</div><script>{\"contextJSON\":null}</script>";
        check(InstagramLookup.find(reel, url -> url.equals(reel) ? null : url.equals(primary) ? silentEmbed : video)
                .getJSONObject(0).getString("url").equals(CDN + "public.mp4"), "next embed after one without data");
        // Flags count only on the requested post.
        String other = "<script>{\"suggested\":{\"is_unavailable\":true,\"copyright_blocked\":true,\"should_mute_audio\":true}}</script>";
        check(InstagramLookup.find(reel, url -> url.equals(reel) ? null : video + other) != null, "flags of another post");
        for (String flag : new String[]{"copyright_blocked", "is_copyright_blocked", "should_mute_audio"}) {
            String blocked = embed(media("GraphVideo").put("video_url", CDN + "public.mp4").put(flag, true));
            try { InstagramLookup.find(reel, url -> url.equals(reel) ? null : blocked); throw new AssertionError(flag); }
            catch (InstagramLookup.Rights expected) { checks++; }
            JSONObject reserved = publicPost(2).put("video_versions", new JSONArray().put(new JSONObject()
                    .put("url", CDN + "main.mp4"))).put("clips_metadata", new JSONObject().put("original_sound_info",
                    new JSONObject().put(flag, true)));
            try { InstagramLookup.find(reel, url -> url.equals(reel) ? page(reserved) : video); throw new AssertionError(flag); }
            catch (InstagramLookup.Rights expected) { checks++; }
        }
        String removed = embed(media("GraphVideo").put("is_unavailable", true));
        try { InstagramLookup.find(reel, url -> url.equals(reel) ? null : removed); throw new AssertionError("removed"); }
        catch (InstagramLookup.Unavailable expected) { check(expected.problem == Download.Problem.GONE, "removed"); }
        // Only the full page can prove a separate picture track for a catalogue song.
        String song = embed(media("GraphVideo").put("video_url", CDN + "public.mp4").put("clips_music_attribution_info",
                new JSONObject().put("uses_original_audio", false)));
        try { InstagramLookup.find(reel, url -> url.equals(reel) ? null : song); throw new AssertionError("song"); }
        catch (InstagramLookup.Rights expected) { checks++; }

        // A verified file survives whatever comes after it.
        JSONObject clip = publicPost(2).put("video_versions", new JSONArray().put(new JSONObject().put("url", CDN + "main.mp4")));
        JSONArray kept = InstagramLookup.find(reel, url -> {
            if (url.equals(reel)) return page(clip);
            throw new java.io.InterruptedIOException();
        });
        check(kept.getJSONObject(0).getString("url").equals(CDN + "main.mp4"), "rate limit after the verified file");
        check(InstagramLookup.find(reel, url -> url.equals(reel) ? page(clip) : null)
                .getJSONObject(0).getString("url").equals(CDN + "main.mp4"), "no embed at all");
        check(InstagramLookup.find(reel, url -> url.equals(reel) ? page(clip).replace(CODE, "Another") : null) == null,
                "main page of another post");

        // Photos and albums have the same three sources.
        String album = embed(media("GraphSidecar").put("edge_sidecar_to_children", new JSONObject().put("count", 2)
                .put("edges", new JSONArray().put(edge(new JSONObject().put("id", "43").put("is_video", false)
                        .put("dimensions", size(720, 900)).put("display_url", CDN + "a.jpg")))
                        .put(edge(new JSONObject().put("id", "44").put("is_video", false)
                                .put("dimensions", size(720, 900)).put("display_url", CDN + "b.jpg"))))));
        check(InstagramLookup.find(post, url -> url.equals(captioned) ? album : null).length() == 2,
                "album from the captioned embed");
        String emptyAlbum = tag("GraphSidecar") + "</div><script>{\"contextJSON\":null}</script>";
        check(InstagramLookup.find(post, url -> url.equals(captioned) ? album : url.equals(primary) ? emptyAlbum : null)
                .length() == 2, "captioned embed after one without the slides");
        JSONObject image = publicPost(1).put("image_versions2", candidates(
                CDN + "one.jpg?stp=c0.135.1080.1080a_dst-jpg_e35_s640x640&oh=1", CDN + "one.jpg?stp=dst-jpg_e35_p640x640&oh=2",
                CDN + "one.jpg?stp=dst-jpg_e35&oh=3", CDN + "one.jpg?stp=dst-jpg_e35&oh=4"));
        String[] author = new String[2];
        InstagramLookup.Reader mainOnly = new InstagramLookup.Reader() {
            public String read(String url) throws Exception { return url.equals(post) ? page(image) : null; }
            public void about(String name, String text) { author[0] = name; author[1] = text; }
        };
        JSONObject only = InstagramLookup.find(post, mainOnly).getJSONObject(0);
        check(only.getString("url").equals(CDN + "one.jpg?stp=dst-jpg_e35&oh=3") && only.getInt("width") == 1080
                && only.getInt("height") == 1350, "full size photo of the main page");
        check(only.getJSONArray("urls").length() == 2 && !only.toString().contains("stp=c0"), "no crop and no repeated file");
        check("natgeo".equals(author[0]) && author[1].startsWith("One"), "author of the main page");
        JSONObject slideA = new JSONObject().put("pk", "1").put("media_type", 1).put("original_width", 1080)
                .put("original_height", 1080).put("image_versions2", candidates(CDN + "a.jpg"));
        JSONObject slideB = new JSONObject().put("pk", "2").put("media_type", 2).put("original_width", 720)
                .put("original_height", 1280).put("video_versions", new JSONArray().put(new JSONObject().put("url", CDN + "b.mp4")));
        JSONObject many = publicPost(8).put("carousel_media_count", 2).put("carousel_media", new JSONArray().put(slideA).put(slideB));
        InstagramLookup.Reader albumPage = url -> url.equals(post) ? page(many) : null;
        JSONArray both = InstagramLookup.find(post, albumPage);
        check(both.length() == 2 && both.getJSONObject(1).getString("url").equals(CDN + "b.mp4")
                && both.getJSONObject(1).getInt("index") == 2, "album of the main page");
        slideB.put("clips_metadata", new JSONObject().put("music_info", new JSONObject()));
        both = InstagramLookup.find(post, albumPage);
        check(both.length() == 2 && both.getJSONObject(1).getBoolean("unavailable"), "song in a slide");
        slideB.remove("clips_metadata");
        slideB.put("copyright_blocked", true);
        try { InstagramLookup.find(post, albumPage); throw new AssertionError("slide rights"); }
        catch (InstagramLookup.Rights expected) { checks++; }
        slideB.remove("copyright_blocked");
        many.put("carousel_media_count", 3);
        check(InstagramLookup.find(post, albumPage) == null, "truncated album of the main page");

        // The same through the real reader: the network can fail around a good embed.
        JSONObject named = media("GraphVideo").put("video_url", CDN + "public.mp4")
                .put("owner", new JSONObject().put("username", "natgeo"))
                .put("edge_media_to_caption", new JSONObject().put("edges", new JSONArray().put(edge(
                        new JSONObject().put("text", "Line one\n\nline two " + "x".repeat(400))))));
        TestVisit.Web.fresh().on(reel, 302, "", "Location", Links.IG + "accounts/login/?next=%2Freel%2F" + CODE + "%2F")
                .fails(primary, new java.net.SocketTimeoutException()).on(primary, 200, embed(named));
        PublicPost found = new PublicPost(reel);
        JSONArray saved = found.resolve();
        check(saved != null && saved.getJSONObject(0).getString("url").equals(CDN + "public.mp4"), "login page, then a timeout");
        check(found.problem == Download.Problem.NONE && !found.needsAccess && !found.failed && !found.waitRequired, "no problem left");
        check(found.author.equals("natgeo") && found.caption.startsWith("Line one line two xxx")
                && found.caption.length() == 300, "author and caption");
        TestVisit.Web.fresh().on(reel, 200, page(clip)).on(primary, 429, "");
        found = new PublicPost(reel);
        check(found.resolve() != null && found.problem == Download.Problem.NONE && !found.waitRequired, "limit after a verified file");
        TestVisit.Web.fresh().on(reel, 200, page(clip).replace("is_private\":false", "is_private\":true"));
        found = new PublicPost(reel);
        check(found.resolve() == null && found.problem == Download.Problem.PRIVATE && !found.rights, "private profile");
        TestVisit.Web.fresh().on(reel, 404, "").on(primary, 200, song);
        found = new PublicPost(reel);
        check(found.resolve() == null && found.problem == Download.Problem.RIGHTS && found.rights, "rights");
    }

    private static JSONObject seen(String kind, JSONObject item) throws Exception {
        return new JSONObject().put("ok", true).put("kind", kind).put("id", item.getString("pk")).put("source", "embedded").put("item", item);
    }

    private static JSONObject record(String pk, boolean video) throws Exception {
        JSONObject item = new JSONObject().put("pk", pk).put("id", pk + "_543").put("media_type", video ? 2 : 1)
                .put("original_width", 1080).put("original_height", 1920)
                .put("user", new JSONObject().put("pk", "543").put("username", "natgeo").put("is_private", true))
                .put("image_versions2", candidates(CDN + pk + ".jpg"));
        if (video) item.put("video_versions", new JSONArray().put(new JSONObject().put("type", 101).put("url", CDN + pk + "a.mp4"))
                .put(new JSONObject().put("type", 102).put("url", CDN + pk + "b.mp4")));
        return item;
    }

    private static int rows(JSONObject answer, String page) {
        JSONArray rows = InstagramItem.rows(answer, page, new InstagramLookup.Notes() {});
        check((rows == null) == (Album.of(rows, "Instagram", page, "Browser", false, null) == null), "the engine takes what is offered");
        return rows == null ? 0 : rows.length();
    }

    /** What the reader finds in the page on screen. The page is not trusted, so everything is checked again. */
    private static void screenChecks() throws Exception {
        String person = Links.IG + "stories/natgeo/", story = person + "42/", lit = Links.IG + "stories/highlights/17891413903502821/";
        JSONObject answer = seen("story", record("42", true)).put("visible", "42");
        check(rows(answer, story) == 1 && rows(answer, person) == 1 && rows(answer, person + "?r=1") == 1, "story on screen");
        check(InstagramItem.rows(answer, story, new InstagramLookup.Notes() {}).getJSONObject(0).getJSONArray("urls").length() == 2,
                "a private profile, saved with a tap");
        Album one = Album.of(InstagramItem.rows(answer, person, new InstagramLookup.Notes() {}), "Instagram", InstagramItem.page(answer, person),
                PublicPost.AGENT, true, null);
        check(one.safe && one.slides.size() == 1 && Request.next(one, true) == Download.State.SAVING, "one tap, no question");
        check(story.equals(InstagramItem.page(answer, person)) && story.equals(InstagramItem.page(answer, story)), "address of the story");
        JSONObject shown = seen("highlight", record("42", false)).put("visible", "42");
        check(rows(shown, lit) == 1 && rows(shown, lit + "?story_media_id=42_543") == 1, "story of a highlight");
        check(rows(shown, lit + "?story_media_id=43_543") == 0, "another story of the highlight");
        check("highlight:17891413903502821:42".equals(Links.mediaKey(InstagramItem.page(shown, lit))) &&
                Links.within(lit, InstagramItem.page(shown, lit)), "address in the highlight");
        for (String other : new String[]{Links.IG + "stories/other/42/", person + "43/", lit, Links.IG, Links.IG + "p/" + CODE + "/",
                "https://www.instagram.com.evil.test/stories/natgeo/42/", "http://www.instagram.com/stories/natgeo/42/", "", null})
            check(rows(answer, other) == 0 && InstagramItem.page(answer, other) == null, "story on another page " + other);
        check(rows(new JSONObject(answer.toString()).put("visible", "43"), person) == 0, "another story is in front");
        check(rows(new JSONObject(answer.toString()).put("visible", "43"), story) == 1, "the story of the link, after the viewer moved on");
        check(rows(new JSONObject(answer.toString()).put("ok", false), story) == 0 && rows(new JSONObject(answer.toString()).put("ok", "true"), story) == 0
                && rows(null, story) == 0 && rows(new JSONObject(), story) == 0, "no answer");
        check(rows(new JSONObject(answer.toString()).put("id", "43"), person) == 0, "answer about another number");
        check(rows(new JSONObject(answer.toString()).put("kind", "post"), story) == 0, "wrong kind");
        for (Object[] change : new Object[][]{{"id", "42_9"}, {"id", "43_543"}, {"id", "42_543_1"}, {"pk", "43"}, {"media_type", 8},
                {"is_ad", true}, {"copyright_blocked", true}, {"video_versions", new JSONArray().put(new JSONObject().put("url", "https://evil.example/a.mp4"))},
                {"video_versions", "x"}, {"user", new JSONObject().put("username", "other").put("pk", "543")},
                {"user", new JSONObject().put("username", "natgeo").put("pk", "9")}}) {
            JSONObject item = record("42", true).put((String) change[0], change[1]);
            check(rows(new JSONObject().put("ok", true).put("kind", "story").put("id", "42").put("item", item), story) == 0, "changed " + change[0]);
        }
        check(rows(new JSONObject().put("ok", true).put("kind", "story").put("id", "42").put("item", record("42", true).put("pk", JSONObject.NULL)),
                story) == 1, "number only in the id");
        Download.Problem[] cause = {Download.Problem.NONE};
        InstagramLookup.Notes notes = new InstagramLookup.Notes() { public void cause(Download.Problem problem) { cause[0] = problem; } };
        check(InstagramItem.rows(seen("story", record("42", true).put("copyright_blocked", true)), story, notes) == null
                && cause[0] == Download.Problem.RIGHTS, "stated restriction");

        // Reels and posts, which used to end with a player that has no address.
        String reel = Links.IG + "reel/" + CODE + "/", post = Links.IG + "p/" + CODE + "/";
        JSONObject clip = seen("reel", record("42", true).put("code", CODE));
        check(rows(clip, reel) == 1 && rows(clip, post) == 1 && rows(clip, Links.IG + "natgeo/reel/" + CODE + "/") == 1, "reel on screen");
        check(rows(clip, Links.IG + "reel/Another/") == 0 && rows(clip, Links.IG + "reels/") == 0 && rows(clip, story) == 0, "another reel");
        check(reel.equals(InstagramItem.page(clip, reel)), "address of a reel");
        cause[0] = Download.Problem.NONE;
        check(InstagramItem.rows(seen("reel", record("42", true).put("code", CODE).put("should_mute_audio", true)), reel, notes) == null
                && cause[0] == Download.Problem.RIGHTS, "reel with a restriction");
        check(rows(seen("post", record("42", false).put("code", CODE)), post) == 1, "photo on screen");
        JSONArray slides = new JSONArray().put(record("1", false)).put(record("2", true)).put(record("3", false));
        JSONObject album = seen("post", record("42", false).put("code", CODE).put("media_type", 8).put("carousel_media", slides));
        JSONArray rows = InstagramItem.rows(album, post, new InstagramLookup.Notes() {});
        check(rows(album, post) == 3 && rows.getJSONObject(0).getBoolean("visible") && !rows.getJSONObject(1).getBoolean("visible"), "carousel");
        for (JSONArray marked : new JSONArray[]{InstagramItem.rows(album, post + "?img_index=2", new InstagramLookup.Notes() {}),
                InstagramItem.rows(new JSONObject(album.toString()).put("visible", "2"), post, new InstagramLookup.Notes() {})})
            check(!marked.getJSONObject(0).getBoolean("visible") && marked.getJSONObject(1).getBoolean("visible")
                    && !marked.getJSONObject(2).getBoolean("visible"), "slide on screen");
        check(InstagramItem.rows(new JSONObject(album.toString()).put("slide", 2), post, new InstagramLookup.Notes() {}).getJSONObject(2)
                .getBoolean("visible"), "slide by place");
        for (Object odd : new Object[]{-3, 99, "x", 1e30, JSONObject.NULL}) check(InstagramItem.rows(new JSONObject(album.toString()).put("slide", odd),
                post, new InstagramLookup.Notes() {}).getJSONObject(0).getBoolean("visible"), "odd place");
        check(InstagramItem.rows(album, post + "?img_index=9", new InstagramLookup.Notes() {}).getJSONObject(0).getBoolean("visible"), "slide that is not there");
        slides.getJSONObject(1).put("video_versions", new JSONArray());
        rows = InstagramItem.rows(seen("post", record("42", false).put("code", CODE).put("media_type", 8).put("carousel_media", slides)),
                post + "?img_index=2", new InstagramLookup.Notes() {});
        check(rows.length() == 3 && rows.getJSONObject(1).getBoolean("unavailable") && rows.getJSONObject(0).getBoolean("visible"), "slide without a file");
        slides.put(record("1", false));
        check(rows(seen("post", record("42", false).put("code", CODE).put("media_type", 8).put("carousel_media", slides)), post) == 0, "the same slide twice");

        // The code of a post is its number in base 64. Posts of private profiles have a longer one, and the page can give either.
        String code = "Cvk_-eXObCN", secret = code + "QmVuaWdub1NlZ3JldG8tMTIzNDU2", clipped = Links.IG + "reel/" + code + "/", closed = Links.IG + "reel/" + secret + "/";
        String number = new java.math.BigInteger(1, java.util.Base64.getUrlDecoder().decode("A" + code)).toString();
        for (String[] pair : new String[][]{{code, closed}, {secret, clipped}, {secret, closed}})
            check(rows(seen("reel", record(number, true).put("code", pair[0])), pair[1]) == 1, "post of a private profile");
        check(rows(seen("reel", record(number, true)), clipped) == 1 && rows(seen("reel", record(number, true)), closed) == 1, "a record without its code");
        check(rows(seen("reel", record("42", true)), clipped) == 0 && rows(seen("reel", record(number, true).put("code", "Cvk_-eXObCM")), clipped) == 0
                && rows(seen("reel", record(number, true)), Links.IG + "reel/Cvk_-eXObCM/") == 0, "a record that nothing ties to the link");
        // The person can come without a name, or with the number that is not in the addresses.
        for (JSONObject user : new JSONObject[]{new JSONObject(), new JSONObject().put("id", "17841401474538262").put("username", "natgeo")})
            check(rows(seen("story", record("42", true).put("user", user)), story) == 1, "person of a story " + user);
        // Close friends: with a tap, what is on screen is saved.
        check(rows(seen("story", record("42", true).put("audience", "besties")), story) == 1, "a story for some");
    }

    private static void snapshot(Path folder, String code, String kind, int count, int width, int height)
            throws Exception {
        String html = Files.readString(folder.resolve(code + "-embed.html"));
        JSONArray result = InstagramPost.parse(html, code);
        check(result != null && result.length() == count, code + " count");
        for (int i = 0; i < count; i++) {
            JSONObject item = result.getJSONObject(i);
            check(kind.equals(item.getString("kind")) && item.getBoolean("visible") == (i == 0),
                    code + " type or order");
            check(item.getInt("width") == width && item.getInt("height") == (i == 0 ? height : 1796),
                    code + " dimensions");
            check(item.getJSONArray("urls").getString(0).equals(item.getString("url")), code + " best URL");
        }
        System.out.println(code + " " + count + " " + kind + " OK");
    }
}
