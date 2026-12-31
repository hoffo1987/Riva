package io.github.hoffo1987.riva;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Public sites read by riva_sites.py, besides Instagram and TikTok which have their own readers. */
final class Sites {
    static final class Site {
        final String name, home;
        Site(String name, String home) { this.name = name; this.home = home; }
    }

    /** Matched against host + path, as in riva_sites.py. The groups that take part name the post. */
    private static final class Rule {
        final Site site;
        final Pattern hosts, post, link;
        /** Exact names, or suffixes that start with a dot. */
        final String[] media;
        Rule(String name, String home, String hosts, String post, String link, String... media) {
            site = new Site(name, home);
            this.hosts = Pattern.compile(hosts);
            this.post = Pattern.compile(post);
            this.link = link == null ? null : Pattern.compile(link);
            this.media = media;
        }
    }

    private static final String SLUG = "(?:/[^/]{0,400})?";
    private static final String TLD = "(?:com|fr|de|ch|jp|cl|ca|it|co\\.uk|nz|ru|com\\.au|at|pt|co\\.kr|es|com\\.mx|" +
            "dk|ph|co|nl|info|kr|ie|ec|mx|in|pe|co\\.at|hu|co\\.in|co\\.nz|id|tw|be|uk)";
    private static final String IMGUR = "([A-Za-z0-9]{7}|[A-Za-z0-9]{5})";
    /** Mastodon is many independent servers. These keep their files at an address of their own. */
    private static final String SERVERS = "mastodon\\.social|mstdn\\.social|mas\\.to|mastodon\\.uno|sociale\\.network|" +
            "techhub\\.social|mstdn\\.jp";
    private static final Pattern WATCH = Pattern.compile("/(?:watch(?:/live)?|video\\.php)");
    private static final Pattern NUMBER = Pattern.compile("(?:.*&)?v=([1-9][0-9]{5,19})(?:&.*)?");

    private static final Rule[] RULES = {
        new Rule("Facebook", "https://www.facebook.com/", "(?:(?:www|m|web|mbasic)\\.)?facebook\\.com|fb\\.watch",
                "(?:(?:www|m|web|mbasic)\\.)?facebook\\.com/(?:reel|[^/]{1,200}/videos(?:/[^/]{1,400})?)/([1-9][0-9]{5,19})",
                "fb\\.watch/[A-Za-z0-9_-]{4,40}|(?:(?:www|m)\\.)?facebook\\.com/share/(?:[rv]/)?[A-Za-z0-9_-]{6,40}",
                ".fbcdn.net"),
        new Rule("X", "https://x.com/", "(?:(?:www|m|mobile)\\.)?(?:x|twitter)\\.com",
                "(?:(?:www|m|mobile)\\.)?(?:x|twitter)\\.com/(?:[A-Za-z0-9_]{1,20}/status(?:es)?|i/(?:web/)?status)" +
                        "/([1-9][0-9]{0,19})(?:/(?:photo|video)/[0-9]{1,2})?",
                null, "video.twimg.com", "pbs.twimg.com"),
        new Rule("Threads", "https://www.threads.com/", "(?:www\\.)?threads\\.(?:com|net)",
                "(?:www\\.)?threads\\.(?:com|net)/(?:@[A-Za-z0-9_.]{1,30}/post|t)/([A-Za-z0-9_-]{5,20})" + SLUG,
                null, ".cdninstagram.com", ".fbcdn.net"),
        new Rule("Pinterest", "https://www.pinterest.com/", "(?:[a-z]{2,3}\\.)?pinterest\\." + TLD + "|pin\\.it",
                "(?:[a-z]{2,3}\\.)?pinterest\\." + TLD + "/pin/(?:[^/]{0,400}--)?([1-9][0-9]{5,24})" + SLUG,
                "pin\\.it/[A-Za-z0-9]{4,20}", "i.pinimg.com", "v.pinimg.com", "v1.pinimg.com"),
        new Rule("Bluesky", "https://bsky.app/", "bsky\\.app",
                "bsky\\.app/profile/(did:plc:[a-z2-7]{24}|[A-Za-z0-9-]{1,63}(?:\\.[A-Za-z0-9-]{1,63}){1,8})/post/([a-z0-9]{8,16})",
                null, "video.bsky.app", "video.cdn.bsky.app", "cdn.bsky.app", ".host.bsky.network",
                // Original files move on to the storage account of Bluesky, never to the rest of that domain.
                ".8443bac20f1f475b04c034a0d98c7ed9.r2.cloudflarestorage.com"),
        new Rule("Twitch", "https://www.twitch.tv/", "clips\\.twitch\\.tv|(?:(?:www|m)\\.)?twitch\\.tv",
                "(?:clips\\.twitch\\.tv|(?:(?:www|m)\\.)?twitch\\.tv/(?:[A-Za-z0-9_]{2,25}/)?clip)/([A-Za-z0-9_-]{8,100})",
                // The clips are on this one CloudFront distribution, never on the whole domain.
                null, "d1ndex63qxojbr.cloudfront.net", "static-cdn.jtvnw.net"),
        new Rule("Imgur", "https://imgur.com/", "(?:(?:www|m|i)\\.)?imgur\\.com",
                "(?:(?:www|m)\\.)?imgur\\.com/(?:(?:a|gallery|(?:t|r|topic)/[^/]{1,60})/)?(?:[^/]{0,300}-)?" +
                        "(?!(?:about|rules|privacy|memegen|account|gallery|removal)$)" + IMGUR +
                        "|i\\.imgur\\.com/" + IMGUR + "[sbtmlh]?\\.(?:jpe?g|png|gifv?|mp4|webm|webp)",
                null, "i.imgur.com"),
        new Rule("LinkedIn", "https://www.linkedin.com/", "(?:[a-z]{2,3}\\.)?linkedin\\.com",
                "(?:[a-z]{2,3}\\.)?linkedin\\.com/(?:posts/[^/]{1,600}[-_](?:activity|share|ugcPost)-([1-9][0-9]{17,19})-[A-Za-z0-9_-]{4}|" +
                        "(?:embed/)?feed/update/urn(?::|%3A)li(?::|%3A)(?:activity|share|ugcPost)(?::|%3A)([1-9][0-9]{17,19}))",
                null, "dms.licdn.com", "media.licdn.com"),
        new Rule("Tumblr", "https://www.tumblr.com/", "(?:[a-z0-9-]{1,32}\\.)?tumblr\\.com|tmblr\\.co",
                "(?:www\\.)?tumblr\\.com/(?:blog/view/)?[A-Za-z0-9-]{1,32}/([1-9][0-9]{4,19})" + SLUG +
                        "|(?!www\\.)[a-z0-9-]{1,32}\\.tumblr\\.com/(?:post|image)/([1-9][0-9]{4,19})" + SLUG,
                "tmblr\\.co/[A-Za-z0-9_-]{6,40}", ".media.tumblr.com"),
        new Rule("Dailymotion", "https://www.dailymotion.com/", "(?:(?:www|m|touch)\\.)?dailymotion\\.com|dai\\.ly",
                // An address that starts with k is a private link, so it stays out.
                "(?:(?:(?:www|m|touch)\\.)?dailymotion\\.com/(?:embed/)?video|dai\\.ly)/(x[a-z0-9]{2,9})(?:_[^/]{0,300})?",
                null, ".dmcdn.net"),
        new Rule("Snapchat", "https://www.snapchat.com/", "(?:(?:www|m|web)\\.)?snapchat\\.com",
                "(?:(?:www|m|web)\\.)?snapchat\\.com/(?:@[^/]{1,64}/)?spotlight/([A-Za-z0-9_-]{20,120})",
                null, ".sc-cdn.net"),
        new Rule("Mastodon", "https://mastodon.social/", SERVERS,
                "(" + SERVERS + ")/(?:@[A-Za-z0-9_.-]{1,64}(?:@[A-Za-z0-9.-]{1,120})?|users/[A-Za-z0-9_.-]{1,64}/statuses)/([1-9][0-9]{4,19})",
                null, "files.mastodon.social", "media.mstdn.social", "media.mas.to", "cdn.masto.host", "cdn.sociale.network",
                "files.techhub.social", "img.mstdn.jp"),
    };

    /** In the order shown to people. Without Instagram and TikTok. */
    static final List<Site> ALL;
    static {
        List<Site> all = new ArrayList<>();
        for (Rule rule : RULES) all.add(rule.site);
        ALL = Collections.unmodifiableList(all);
    }

    private Sites() {}

    private static Rule rule(String host) {
        if (host != null) for (Rule rule : RULES) if (rule.hosts.matcher(host).matches()) return rule;
        return null;
    }

    /** Site name for a host this class handles, or null. host is lower case. */
    static String origin(String host) {
        Rule rule = rule(host);
        return rule == null ? null : rule.site.name;
    }

    /** Strict host equality also rejects credentials, Unicode lookalikes and other ports. */
    static URI plain(String url) {
        if (url == null || url.length() > 8192 || url.indexOf('\\') >= 0) return null;
        try {
            URI u = new URI(url);
            String host = u.getHost(), authority = u.getRawAuthority();
            return "https".equalsIgnoreCase(u.getScheme()) && host != null && u.getRawUserInfo() == null &&
                    (host.equalsIgnoreCase(authority) || (host + ":443").equalsIgnoreCase(authority)) ? u : null;
        } catch (URISyntaxException invalid) { return null; }
    }

    /** "x:123", "imgur:abc" for a post address, "share:facebook" for a short link, null for any other page. */
    static String key(String url) {
        URI u = plain(url);
        if (u == null) return null;
        String host = u.getHost().toLowerCase(Locale.ROOT), path = u.getRawPath();
        Rule rule = rule(host);
        if (rule == null || path == null) return null;
        int end = path.length();
        while (end > 0 && path.charAt(end - 1) == '/') end--;
        path = path.substring(0, end);
        String prefix = rule.site.name.toLowerCase(Locale.ROOT) + ":";
        if (rule.site.name.equals("Facebook") && !host.equals("fb.watch") && WATCH.matcher(path).matches()) {
            Matcher number = NUMBER.matcher(u.getRawQuery() == null ? "" : u.getRawQuery());
            return number.matches() ? prefix + number.group(1) : null;
        }
        Matcher post = rule.post.matcher(host + path);
        if (post.matches()) {
            List<String> name = new ArrayList<>();
            for (int i = 1; i <= post.groupCount(); i++) if (post.group(i) != null) name.add(post.group(i));
            return prefix + String.join("/", name);
        }
        return rule.link != null && rule.link.matcher(host + path).matches() ? "share:" + prefix.replace(":", "") : null;
    }

    /** Whether a media address of that site may be fetched. host is lower case. */
    static boolean media(String host, String origin) {
        if (host == null) return false;
        for (Rule rule : RULES) if (rule.site.name.equals(origin))
            for (String name : rule.media)
                if (name.startsWith(".") ? host.endsWith(name) && host.length() > name.length() : host.equals(name)) return true;
        return false;
    }

    /** The address itself when it is a plain https media address of that site, or null. */
    static String address(String url, String origin) {
        URI u = plain(url);
        return u != null && media(u.getHost().toLowerCase(Locale.ROOT), origin) ? url : null;
    }
}
