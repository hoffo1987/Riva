package io.github.hoffo1987.riva;

import org.json.JSONArray;
import org.json.JSONObject;

/** Synthetic metadata only. No media or external XML resources. */
public final class TestSilentVideo {
    private static final String CDN = "https://scontent.cdninstagram.com/";
    private static final String HEADER = "<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" type=\"static\">";
    private static final String BASE = "<SegmentBase indexRange=\"800-999\"><Initialization range=\"0-799\"/></SegmentBase>";
    private static final String AUDIO = "<AdaptationSet contentType=\"audio\"><Representation mimeType=\"audio/mp4\" " +
            "codecs=\"mp4a.40.2\"><BaseURL>" + CDN + "sound.mp4</BaseURL>" + BASE + "</Representation></AdaptationSet>";
    private static int checks;

    private static String rep(String file, int width, int height, String fps, int bitrate) {
        return "<Representation mimeType=\"video/mp4\" codecs=\"avc1.640028\" width=\"" + width +
                "\" height=\"" + height + "\" frameRate=\"" + fps + "\" bandwidth=\"" + bitrate +
                "\"><BaseURL>" + CDN + file + "</BaseURL>" + BASE + "</Representation>";
    }

    private static String mpd(String variants, String other) {
        return HEADER + "<Period><AdaptationSet contentType=\"video\">" + variants +
                "</AdaptationSet>" + other + "</Period></MPD>";
    }

    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
        checks++;
    }

    private static void reject(String xml, String detail) {
        check(SilentVideo.parse(xml) == null, detail);
    }

    static String splitStreams() {
        return mpd("<SupplementalProperty schemeIdUri='urn:mpeg:mpegB:cicp:TransferCharacteristics' value='1'/>"
                + rep("picture.mp4",720,1280,"12288/512",725000), AUDIO);
    }

    public static void main(String[] args) throws Exception {
        String low = rep("small.mp4", 720, 1280, "60", 9000000);
        String high = rep("best.mp4?token=a%2Bb&amp;x=2", 2160, 3840, "60000/1001", 5000000);
        String middle = rep("middle.mp4", 2160, 3840, "30", 8000000);
        String lowerRate = rep("same.mp4", 2160, 3840, "60000/1001", 4000000);
        String xml = mpd(low + middle + lowerRate + high, AUDIO);
        JSONArray files = SilentVideo.parse("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + xml);
        check(files != null && files.length() == 1, "one file");
        JSONObject item = files.getJSONObject(0);
        check(item.getBoolean("silent") && item.getBoolean("visible") && "video".equals(item.getString("kind")),
                "video-only flags");
        check(item.getInt("width") == 2160 && item.getInt("height") == 3840, "no resolution downscaling");
        check((CDN + "best.mp4?token=a%2Bb&x=2").equals(item.getString("url")), "URL unchanged");
        JSONArray urls = item.getJSONArray("urls");
        check(urls.length() == 4 && urls.getString(0).equals(item.getString("url")), "no audio URLs");
        check(urls.getString(1).endsWith("same.mp4") && urls.getString(2).endsWith("middle.mp4") &&
                urls.getString(3).endsWith("small.mp4"), "pixels then FPS then bitrate");
        String one = mpd(low, "");
        check(SilentVideo.parse(one) != null, "standalone video");
        String vp9 = mpd(rep("vp9.mp4",1080,1920,"30000/1001",3643004)
                .replace("avc1.640028","vp09.00.40.08.00.01.01.01.00"), AUDIO);
        String avc = mpd(rep("lower.mp4",1080,1920,"30",1200000), "");
        JSONArray paired = SilentVideo.parse(avc, vp9).getJSONObject(0).getJSONArray("urls");
        check(paired.length()==2 && paired.getString(0).endsWith("vp9.mp4"), "29.97 vs 30, prefer video bitrate");
        check(SilentVideo.parse(vp9,vp9).getJSONObject(0).getJSONArray("urls").length()==1,"same URL twice");
        check(SilentVideo.parse(one,vp9.replace("<Period>","<Period><ContentProtection/>"))
                .getJSONObject(0).getInt("width")==720,"ignore protected second list");
        check(SilentVideo.parse(one,vp9).getJSONObject(0).getInt("width")==1080,"second list higher resolution");
        check(SilentVideo.parse(mpd(high,""),vp9).getJSONObject(0).getInt("width")==2160, "no ceiling at 1080p");
        check(SilentVideo.parse(one.replace("avc1.640028", "hvc1.1.6.L120.B0")
                .replace("scontent.cdninstagram.com", "video.fbcdn.net")) != null, "HEVC on FB CDN");
        StringBuilder many = new StringBuilder();
        for (int i = 1; i <= 10; i++) many.append(rep("v" + i + ".mp4", 720, 1280, "30", i * 100000));
        JSONArray top = SilentVideo.parse(mpd(many.toString(), "")).getJSONObject(0).getJSONArray("urls");
        check(top.length() == 10 && top.getString(0).endsWith("v10.mp4") && top.getString(9).endsWith("v1.mp4"),
                "limit after sorting");
        reject(null, "missing");
        reject(one.substring(0, one.length() - 3), "truncated");
        reject("<!DOCTYPE MPD [<!ENTITY x 'test'>]>" + one, "DTD");
        reject("<!-- comment -->" + one, "declaration");
        reject("<?xml-stylesheet type=\"text/xsl\"?>" + one, "processing instruction");
        reject(one.replace("static", "dynamic"), "live manifest");
        reject(one.replace(" type=\"static\"", ""), "not explicitly static");
        reject(one.replace("</MPD>", "<Period/></MPD>"), "two periods");
        reject(one.replace("schema:mpd:2011", "unknown"), "wrong namespace");
        reject(one.replace(" contentType=\"video\"", ""), "missing type");
        reject(mpd("", AUDIO), "audio only");
        reject(one.replace("avc1.640028", "avc1.640028,mp4a.40.2"), "muxed codecs");
        reject(one.replace("avc1.640028", "mp4a.40.2"), "audio codec");
        reject(one.replace("avc1.640028", "hvc1.mp4a.40.2"), "invalid HEVC codec");
        reject(one.replace("video/mp4", "audio/mp4"), "wrong MIME");
        reject(one.replace("width=\"720\"", "audioSamplingRate=\"44100\" width=\"720\""), "audio fields");
        reject(one.replace("<BaseURL>", "<AudioChannelConfiguration/><BaseURL>"), "audio config");
        reject(mpd(low, AUDIO.replace("sound.mp4", "small.mp4")), "file shared with audio");
        reject(mpd(low, AUDIO.replace("sound.mp4", "small.mp4?other=1")), "same file other signature");
        reject(one.replace("<BaseURL>", "<ContentProtection/><BaseURL>"), "protected video");
        reject(one.replace("<Period>", "<Period xmlns:cenc=\"urn:mpeg:cenc:2013\" cenc:default_KID=\"1\">"),
                "encrypted group");
        reject(xml.replace("sound.mp4</BaseURL>",
                "sound.mp4</BaseURL><ContentProtection/>"), "protected audio");
        reject(one.replace("https:", "http:"), "cleartext");
        reject(one.replace(CDN, "https://cdninstagram.com.example/"), "fake CDN");
        reject(one.replace(CDN, "https://www.instagram.com/"), "page host");
        reject(one.replace(CDN, "https://test@video.fbcdn.net/"), "credentials");
        reject(one.replace(CDN, ""), "relative URL");
        reject(one.replace("small.mp4", "piece.m4s"), "segment");
        reject(one.replace("small.mp4", "small.mp4?bytestart=0&amp;byteend=100"), "partial file");
        reject(one.replace("</BaseURL>", "</BaseURL><BaseURL>" + CDN + "x.mp4</BaseURL>"), "two base URLs");
        reject(one.replace(BASE, ""), "no SegmentBase");
        reject(one.replace(BASE, "<SegmentTemplate/>"), "template");
        reject(one.replace("<Initialization ", "<Initialization sourceURL=\"init.mp4\" "), "external init");
        reject(one.replace("0-799", "500-300"), "invalid initial range");
        reject(one.replace("800-999", "799-999"), "overlapping index");
        reject(one.replace("frameRate=\"60\"", "frameRate=\"30/0\""), "invalid framerate");
        reject(one.replace("width=\"720\"", "width=\"0\""), "invalid width");
        reject(one.replace("bandwidth=\"9000000\"", "bandwidth=\"0\""), "invalid bandwidth");
        System.out.println("SilentVideo: " + checks + " checks passed");
    }
}
