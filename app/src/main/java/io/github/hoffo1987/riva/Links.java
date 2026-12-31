package io.github.hoffo1987.riva;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Navigation policy shared by intents, clipboard, the browser and the automatic finder. */
final class Links {
    static final String IG = "https://www.instagram.com/";
    static final String TT = "https://www.tiktok.com/";
    // Invisible marks also end an address: right-to-left chats wrap links in them.
    private static final String REST = "[^\\s<>\"\\u00a0\\u200b-\\u200f\\u202a-\\u202e\\u2060-\\u2069\\ufeff]+";
    private static final Pattern URL = Pattern.compile("(?i)https?://" + REST +
            "|(?<![\\p{L}\\p{N}._@/\\\\=\\&?%#+~\\-])(?:[a-z0-9-]{1,63}\\.){1,4}[a-z]{2,10}/" + REST);
    private static final Pattern BARE = Pattern.compile("(?i)(?:(?:www|m|vm|vt|lite)\\.)?(?:instagram|tiktok)\\.com");
    private static final Pattern WRAPPED = Pattern.compile("[?&]u=([^&#]+)");
    private static final Pattern YOUTUBE = Pattern.compile(
            "(?:.+\\.)?(?:youtube[a-z-]*\\..+|youtu\\.be|yt\\.be|googlevideo\\.com|ytimg\\.com)");
    private static final Pattern TIKTOK = Pattern.compile("(?:(?:www|vm|vt|m|lite)\\.)?tiktok\\.com");
    private static final Pattern TIKTOK_POST = Pattern.compile(
            "/(?:(?:@|%40)(?:[A-Za-z0-9._-]|%[0-9A-Fa-f]{2}){0,64}/(?:video|photo|story)|share/(?:video|photo|story)|" +
            "player/v1|embed(?:/v[23])?|v)/([1-9][0-9]{10,21})(?:\\.html)?/?");
    private static final Pattern TIKTOK_SHORT = Pattern.compile("/t/[A-Za-z0-9_-]{4,80}/?");
    private static final String USER = "[A-Za-z0-9_][A-Za-z0-9_.]{0,29}";
    private static final String CODE = "[A-Za-z0-9_-]{1,64}";
    private static final String COMMENT = "/c/[0-9]{1,24}(?:/r/[0-9]{1,24})?|/comments";
    private static final Pattern POST = Pattern.compile("/(?:(" + USER + ")/)?(?:p|reels?|tv)/(" + CODE +
            ")(?:/embed(?:/captioned)?|" + COMMENT + ")?/?");
    private static final Pattern THREAD = Pattern.compile("(/(?:p|reels?|tv)/" + CODE + ")(?:" + COMMENT + ")/?(?=[?#]|$)");
    private static final Pattern STORY = Pattern.compile("/stories/(" + USER + ")/([1-9][0-9]{0,22})/?");
    private static final Pattern HIGHLIGHT = Pattern.compile("/stories/highlights/([1-9][0-9]{10,21})/?");
    /** Highlights are shared as base64 of "highlight:id". */
    private static final Pattern ENCODED = Pattern.compile("/s/([A-Za-z0-9_-]{8,80})(?:=|%3[Dd]){0,2}/?");
    /** The one story a highlight was shared from, with its owner after the underscore. */
    private static final Pattern ITEM = Pattern.compile("(?:.*&)?story_media_id=(([1-9][0-9]{0,22})(?:_[0-9]{1,23})?)(?:&.*)?");
    private static final Pattern STORIES = Pattern.compile("/stories/(" + USER + ")/?");
    private static final Pattern SHORT = Pattern.compile("/share/(?:(p|post|reels?|tv|story|stories|highlights?)/)?(" + CODE + ")/?");
    private static final Pattern RESERVED = Pattern.compile(
            "(?i)accounts|auth|login|challenge|checkpoint|direct|explore|share|p|post|reels?|tv|story|stories|highlights");

    private Links() {}

    /** Only links to supported posts, with no surrounding clipboard text. */
    static String offer(CharSequence raw) {
        if (raw == null) return null;
        String link = extract(raw.subSequence(0, Math.min(16384, raw.length())).toString());
        return canAuto(link) ? link : null;
    }

    /** Every post in the text, in its order and once each. A message can hold a list of them, or the same one twice. */
    static List<String> all(CharSequence raw) {
        Map<String,String> found = new LinkedHashMap<>();
        if (raw == null) return new ArrayList<>();
        int end = Math.min(16384, raw.length());
        // Half an address at the end could name another post.
        if (end < raw.length()) while (end > 0 && !Character.isWhitespace(raw.charAt(end))) end--;
        Matcher m = URL.matcher(raw.subSequence(0, end).toString().replaceAll("[,;|]+(?=https?://)", " "));
        while (m.find() && found.size() < 100) {
            String link = plain(m.group());
            if (!canAuto(link)) continue;
            String key = mediaKey(link);
            found.putIfAbsent(key == null ? link : key, link);
        }
        return new ArrayList<>(found.values());
    }

    static String extract(String raw) {
        if (raw == null) return null;
        String text = raw.substring(0, Math.min(16384, raw.length())).trim();
        if (BARE.matcher(text).matches()) return "https://" + text;
        Matcher m = URL.matcher(text);
        String fallback = null;
        while (m.find()) {
            String s = plain(m.group());
            if (canAuto(s)) return s;
            if (fallback == null && origin(s) != null) fallback = s;
        }
        return fallback;
    }

    /** What the pattern found, without the text around it. */
    private static String plain(String s) {
        int markdown = s.indexOf("](");
        if (markdown > 0) s = s.substring(0, markdown);
        // An emoji or a word can follow with no space. Post addresses are plain ASCII.
        int end = s.indexOf('/', s.matches("(?i)https?://.*") ? 8 : 0);
        if (end < 0) end = s.length();
        while (end < s.length() && s.charAt(end) <= 126) end++;
        while (end > 0 && ".,;!?)>]}»”’'…*،؛؟。、".indexOf(s.charAt(end - 1)) >= 0) end--;
        return normal(s.substring(0, end), true);
    }

    /**
     * The spellings people really share, rewritten to the address the site itself uses.
     * The host is never guessed: whatever comes out still has to pass origin().
     */
    private static String normal(String url, boolean unwrap) {
        int start = url.matches("(?i)https?://.*") ? url.indexOf("://") + 3 : 0, path = start;
        while (path < url.length() && "/?#".indexOf(url.charAt(path)) < 0) path++;
        String host = url.substring(start, path), rest = legal(url.substring(path));
        String name = host.toLowerCase(Locale.ROOT);
        if (name.equals("instagr.am") || name.equals("www.instagr.am")) host = "www.instagram.com";
        // Instagram wraps outgoing links once. The address inside is judged like any other.
        Matcher inside = WRAPPED.matcher(rest);
        if (unwrap && name.equals("l.instagram.com") && inside.find()) {
            String target = decoded(inside.group(1));
            if (target != null && target.regionMatches(true, 0, "http", 0, 4)) {
                target = normal(target, false);
                if (origin(target) != null) return target;
            }
        }
        return direct("https://" + host + rest);
    }

    /** java.net.URI refuses query characters that browsers accept. */
    private static String legal(String rest) {
        StringBuilder out = new StringBuilder(rest.length() + 8);
        boolean query = false;
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            query |= c == '?';
            boolean stray = c == '%' && (i + 2 >= rest.length() || Character.digit(rest.charAt(i + 1), 16) < 0 ||
                    Character.digit(rest.charAt(i + 2), 16) < 0);
            if (query && (stray || "|^`{}".indexOf(c) >= 0))
                out.append('%').append(Integer.toHexString(c).toUpperCase(Locale.ROOT));
            else out.append(c);
        }
        return out.toString();
    }

    static String decoded(String value) {
        try { return URLDecoder.decode(value, "UTF-8"); }
        catch (UnsupportedEncodingException | IllegalArgumentException malformed) { return null; }
    }

    /** Comment threads and encoded highlights point at a post or a collection with its own address. */
    private static String direct(String url) {
        String site = origin(url);
        if ("TikTok".equals(site)) return url.replaceFirst("(?i)^(https://[^/]+/)%40", "$1@");
        if (!"Instagram".equals(site)) return url;
        String path = URI.create(url).getRawPath();
        if (path == null) return url;
        if (path.startsWith("/s/")) {
            String id = highlight(path);
            Matcher item = item(url);
            return id == null ? url : IG + "stories/highlights/" + id + "/" + (item == null ? "" : "?story_media_id=" + item.group(1));
        }
        return THREAD.matcher(url).replaceFirst("$1/");
    }

    /** Where a page sends the reader, or null when the address cannot be followed. */
    static String follow(URI from, String location) {
        if (location == null || location.length() > 8192) return null;
        try { return normal(from.resolve(legal(location)).toString(), false); }
        catch (IllegalArgumentException malformed) { return null; }
    }

    /** Strict host equality also rejects credentials, Unicode lookalikes and non-default ports. */
    static String origin(String url) {
        if (url == null || url.length() > 8192 || url.indexOf('\\') >= 0) return null;
        try {
            URI u = new URI(url);
            if (!"https".equalsIgnoreCase(u.getScheme()) || u.getHost() == null ||
                    u.getRawUserInfo() != null) return null;
            String host = u.getHost().toLowerCase(Locale.ROOT);
            String authority = u.getRawAuthority();
            if (!host.equalsIgnoreCase(authority) && !(host + ":443").equalsIgnoreCase(authority))
                return null;
            if (host.equals("www.instagram.com") || host.equals("instagram.com") ||
                    host.equals("m.instagram.com")) return "Instagram";
            if (TIKTOK.matcher(host).matches()) return "TikTok";
            return YOUTUBE.matcher(host).matches() ? null : Sites.origin(host);
        } catch (URISyntaxException ignored) {}
        return null;
    }

    /** Remove analytics from direct public posts only. CDN and share URLs stay intact. */
    static String publicAddress(String url) {
        String key = mediaKey(url);
        if (key == null || !"Instagram".equals(origin(url))) return url;
        url = direct(url);
        if (!key.startsWith("post:")) return url;
        URI uri = URI.create(url);
        String query = uri.getRawQuery();
        if (query == null) return url;
        StringBuilder keep = new StringBuilder();
        for (String part : query.split("&", -1)) {
            String name = part.split("=", 2)[0].toLowerCase(Locale.ROOT);
            if (name.startsWith("utm_") || "igsh".equals(name) || "igshid".equals(name)
                    || "lqvp".equals(name) || "avpt".equals(name)) continue;
            if (keep.length() > 0) keep.append('&');
            keep.append(part);
        }
        return url.substring(0,url.indexOf('?')) + (keep.length() == 0 ? "" : "?" + keep);
    }

    static boolean canAuto(String url) {
        return classify(url) != null;
    }

    static boolean validUser(String user) {
        return user != null && user.matches(USER) && !user.contains("..") &&
                !user.endsWith(".") && !RESERVED.matcher(user).matches();
    }

    /** The number of a highlight, from its own address or from the encoded one people share. */
    private static String highlight(String path) {
        Matcher plain = HIGHLIGHT.matcher(path), encoded = ENCODED.matcher(path);
        if (plain.matches()) return plain.group(1);
        if (!encoded.matches()) return null;
        try {
            String text = new String(Base64.getUrlDecoder().decode(encoded.group(1)), StandardCharsets.US_ASCII);
            return text.matches("highlight:[1-9][0-9]{10,21}") ? text.substring(10) : null;
        } catch (IllegalArgumentException malformed) { return null; }
    }

    private static Matcher item(String url) {
        String query = URI.create(url).getRawQuery();
        Matcher item = query == null ? null : ITEM.matcher(query);
        return item != null && item.matches() ? item : null;
    }

    private static String classify(String url) {
        String site=origin(url);
        if(site==null)return null;
        if(!site.equals("Instagram")&&!site.equals("TikTok"))return Sites.key(url);
        URI uri=URI.create(url);
        String path = uri.getRawPath();
        if (path == null) return null;
        if ("TikTok".equals(site)) {
            String host=uri.getHost().toLowerCase(Locale.ROOT);
            if(host.equals("vm.tiktok.com")||host.equals("vt.tiktok.com"))
                return path.matches("/[A-Za-z0-9_-]{4,80}/?")?"share:tt":null;
            Matcher video=TIKTOK_POST.matcher(path);
            if(video.matches())return "tt:"+video.group(1);
            return TIKTOK_SHORT.matcher(path).matches()?"share:tt":null;
        }
        Matcher p = POST.matcher(path);
        if (p.matches() && (p.group(1) == null || validUser(p.group(1))))
            return "post:" + p.group(2);
        String highlight = highlight(path);
        if (highlight != null) {
            Matcher item = item(url);
            return "highlight:" + highlight + (item == null ? "" : ":" + item.group(2));
        }
        Matcher series = STORIES.matcher(path);
        if (series.matches() && validUser(series.group(1)))
            return "stories:" + series.group(1).toLowerCase(Locale.ROOT);
        Matcher story = STORY.matcher(path);
        if (story.matches() && validUser(story.group(1)))
            return "story:" + story.group(1).toLowerCase(Locale.ROOT) + ":" + story.group(2);
        Matcher link = SHORT.matcher(path);
        if (link.matches() && !RESERVED.matcher(link.group(2)).matches()) {
            String type = link.group(1);
            if (type == null) return "share:any";
            if (type.startsWith("highlight")) return "share:highlight";
            return type.startsWith("stor") ? "share:story" : "share:post";
        }
        return null;
    }

    /** A /share link identifies a redirect, never an actual photo or story. */
    static String mediaKey(String url) {
        String key = classify(url);
        return key != null && !key.startsWith("share:") ? key : null;
    }

    static boolean igSeries(String key) {
        return key != null && (key.startsWith("highlight:") || key.startsWith("stories:") ||
                key.startsWith("story:"));
    }

    static boolean isStory(String url) {
        String key = mediaKey(url);
        if (igSeries(key)) return true;
        if (key == null || !key.startsWith("tt:")) return false;
        URI uri = URI.create(url);
        if (uri.getRawPath().contains("/story/")) return true;
        String query = uri.getRawQuery();
        if (query != null) for (String part : query.split("&"))
            if (part.equals("story_type=1") || part.equals("aweme_type=40")) return true;
        return false;
    }

    /**
     * Whether opened is the page of shared, or one story inside it. The address of a person's stories and of
     * a highlight gains the number of the story on screen while they play. A shared link is judged by matches().
     */
    static boolean within(String shared, String opened) {
        String whole = mediaKey(shared), now = mediaKey(opened);
        if (whole == null || now == null) return false;
        if (whole.equals(now)) return true;
        return whole.startsWith("stories:") && now.startsWith("story:" + whole.substring(8) + ":") ||
                whole.startsWith("highlight:") && whole.indexOf(':', 10) < 0 && now.startsWith(whole + ":");
    }

    static boolean matches(String shared, String resolved) {
        String expected = classify(shared), actual = mediaKey(resolved);
        if (expected == null || actual == null) return false;
        String site = origin(shared);
        if (!site.equals(origin(resolved))) return false;
        if (!site.equals("Instagram") && !site.equals("TikTok"))
            return expected.startsWith("share:") || expected.equals(actual);
        switch (expected) {
            case "share:tt": return actual.startsWith("tt:");
            case "share:any": return actual.startsWith("post:") || igSeries(actual);
            case "share:story": return igSeries(actual);
            case "share:highlight": return actual.startsWith("highlight:");
            case "share:post": return actual.startsWith("post:");
            default: return expected.equals(actual);
        }
    }
}
