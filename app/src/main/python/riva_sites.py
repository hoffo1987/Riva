"""Public posts of other sites, read on the device: one post in, one JSON string out.

yt-dlp does the reading where it works without an account. Facebook and LinkedIn are read from
the embed page they publish for other sites, Mastodon from the public interface of its servers,
Threads, Tumblr and Snapchat from the public page of the post.
"""
import html
import http.client
import importlib
import io
import json
import os
import re
import socket
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import zlib

os.environ["YTDLP_NO_PLUGINS"] = "1"

LIMIT = 8 * 1024 * 1024
MAX_ENTRIES = 100
# Mastodon is many independent servers. These keep their files at an address of their own.
SERVERS = ("mastodon.social", "mstdn.social", "mas.to", "mastodon.uno", "sociale.network", "techhub.social", "mstdn.jp")
# The only addresses this module may open, exact or below a name that starts with a dot.
# Media files are fetched by the app itself.
HOSTS = {
    "X": {"x.com", "api.x.com", "video.twimg.com"},
    "Facebook": {"www.facebook.com", "m.facebook.com", "fb.watch"},
    "Threads": {"www.threads.com", "www.threads.net"},
    "Pinterest": {"www.pinterest.com", "api.pinterest.com", "pin.it", "v1.pinimg.com", "v.pinimg.com"},
    "Bluesky": {"public.api.bsky.app", "plc.directory", "video.bsky.app"},
    "Twitch": {"gql.twitch.tv"},
    "Imgur": {"api.imgur.com"},
    "LinkedIn": {"www.linkedin.com"},
    "Tumblr": {"www.tumblr.com", "tmblr.co"},
    "Dailymotion": {"www.dailymotion.com", "cdndirector.dailymotion.com", ".dmcdn.net"},
    "Snapchat": {"www.snapchat.com"},
    "Mastodon": set(SERVERS),
}
_TLD = (r"(?:com|fr|de|ch|jp|cl|ca|it|co\.uk|nz|ru|com\.au|at|pt|co\.kr|es|com\.mx|dk|ph|co|nl|info|kr|ie|ec|mx|in|"
        r"pe|co\.at|hu|co\.in|co\.nz|id|tw|be|uk)")
_SLUG = r"(?:/[^/]{0,400})?"
_IMGUR = r"(?P<id>[A-Za-z0-9]{7}|[A-Za-z0-9]{5})"
# Matched against host + path. Sites.java holds the same rules.
POSTS = [(site, re.compile(rule)) for site, rule in (
    ("X", r"(?:(?:www|m|mobile)\.)?(?:x|twitter)\.com/(?:(?P<user>[A-Za-z0-9_]{1,20})/status(?:es)?|i/(?:web/)?status)"
          r"/(?P<id>[1-9][0-9]{0,19})(?:/(?:photo|video)/[0-9]{1,2})?"),
    ("Facebook", r"(?:(?:www|m|web|mbasic)\.)?facebook\.com/(?:reel|[^/]{1,200}/videos(?:/[^/]{1,400})?)"
                 r"/(?P<id>[1-9][0-9]{5,19})"),
    ("Threads", r"(?:www\.)?threads\.(?:com|net)/(?:@[A-Za-z0-9_.]{1,30}/post|t)/(?P<id>[A-Za-z0-9_-]{5,20})" + _SLUG),
    ("Pinterest", r"(?:[a-z]{2,3}\.)?pinterest\." + _TLD + r"/pin/(?:[^/]{0,400}--)?(?P<id>[1-9][0-9]{5,24})" + _SLUG),
    ("Bluesky", r"bsky\.app/profile/(?P<user>did:plc:[a-z2-7]{24}|[A-Za-z0-9-]{1,63}(?:\.[A-Za-z0-9-]{1,63}){1,8})"
                r"/post/(?P<id>[a-z0-9]{8,16})"),
    ("Twitch", r"(?:clips\.twitch\.tv|(?:(?:www|m)\.)?twitch\.tv/(?:[A-Za-z0-9_]{2,25}/)?clip)/(?P<id>[A-Za-z0-9_-]{8,100})"),
    ("Imgur", r"(?:(?:www|m)\.)?imgur\.com/(?P<kind>(?:a|gallery|(?:t|r|topic)/[^/]{1,60})/)?(?:[^/]{0,300}-)?"
              r"(?!(?:about|rules|privacy|memegen|account|gallery|removal)$)" + _IMGUR),
    ("Imgur", r"i\.imgur\.com/" + _IMGUR + r"[sbtmlh]?\.(?:jpe?g|png|gifv?|mp4|webm|webp)"),
    ("LinkedIn", r"(?:[a-z]{2,3}\.)?linkedin\.com/(?:posts/[^/]{1,600}[-_](?P<kind>activity|share|ugcPost)-"
                 r"(?P<id>[1-9][0-9]{17,19})-[A-Za-z0-9_-]{4})"),
    ("LinkedIn", r"(?:[a-z]{2,3}\.)?linkedin\.com/(?:embed/)?feed/update/urn(?::|%3A)li(?::|%3A)"
                 r"(?P<kind>activity|share|ugcPost)(?::|%3A)(?P<id>[1-9][0-9]{17,19})"),
    ("Tumblr", r"(?:www\.)?tumblr\.com/(?:blog/view/)?(?P<user>[A-Za-z0-9-]{1,32})/(?P<id>[1-9][0-9]{4,19})" + _SLUG),
    ("Tumblr", r"(?!www\.)(?P<user>[a-z0-9-]{1,32})\.tumblr\.com/(?:post|image)/(?P<id>[1-9][0-9]{4,19})" + _SLUG),
    # An address that starts with k is a private link, so it stays out.
    ("Dailymotion", r"(?:(?:(?:www|m|touch)\.)?dailymotion\.com/(?:embed/)?video|dai\.ly)/(?P<id>x[a-z0-9]{2,9})(?:_[^/]{0,300})?"),
    ("Snapchat", r"(?:(?:www|m|web)\.)?snapchat\.com/(?:@[^/]{1,64}/)?spotlight/(?P<id>[A-Za-z0-9_-]{20,120})"),
    ("Mastodon", r"(?P<server>" + "|".join(map(re.escape, SERVERS)) + r")/(?:@[A-Za-z0-9_.-]{1,64}(?:@[A-Za-z0-9.-]{1,120})?|"
                 r"users/[A-Za-z0-9_.-]{1,64}/statuses)/(?P<id>[1-9][0-9]{4,19})"),
)]
SHORT = [(site, re.compile(rule)) for site, rule in (
    ("Facebook", r"fb\.watch/[A-Za-z0-9_-]{4,40}|(?:(?:www|m)\.)?facebook\.com/share/(?:[rv]/)?[A-Za-z0-9_-]{6,40}"),
    ("Pinterest", r"pin\.it/[A-Za-z0-9]{4,20}"),
    ("Tumblr", r"tmblr\.co/[A-Za-z0-9_-]{6,40}"),
)]
LOGIN = re.compile(r"/(?:login|login_required|authwall|accounts/login|checkpoint)\b")
WATCH = re.compile(r"(?:(?:www|m|web|mbasic)\.)?facebook\.com/(?:watch(?:/live)?|video\.php)")
NUMBER = re.compile(r"(?:.*&)?v=([1-9][0-9]{5,19})(?:&.*)?")


class Fail(Exception):
    """Carries a name of Download.Problem. Never an address."""


def load(path=""):
    """Puts a checked update of yt-dlp before the bundled copy. Returns the version in use, or "" if it does not work."""
    if path and "yt_dlp" not in sys.modules:
        sys.path.insert(0, path)
        importlib.invalidate_caches()
        try:
            version = _self_test()
            # Python passes over a file it cannot open and would quietly take the bundled copy.
            if not sys.modules["yt_dlp"].__file__.startswith(path):
                raise Fail("SITE")
            return version
        except BaseException:
            sys.path.remove(path)
            sys.path_importer_cache.pop(path, None)
            for name in [n for n in sys.modules if n == "yt_dlp" or n.startswith("yt_dlp.") or n == "riva_formats"]:
                del sys.modules[name]
            importlib.invalidate_caches()
            return ""
    from yt_dlp.version import __version__
    return __version__


def _self_test():
    """Everything this app takes from yt-dlp, without network."""
    import riva_formats
    from yt_dlp.version import __version__
    rows = [{"url": f"https://example.invalid/{n}.mp4", "width": 720 * n, "height": 1280 * n} for n in (1, 2)]
    if json.loads(riva_formats.rank(json.dumps({"code": "Cvk_-eXObCN", "pk": "3162934208460599437", "original": True,
                                                "has_audio": True, "video_versions": rows}))) != [1, 0]:
        raise Fail("SITE")
    reader = _reader(_Net(set(), "Riva"))
    for module, name, members in (
            ("twitter", "TwitterIE", ("_extract_status", "_extract_m3u8_formats")),
            ("bluesky", "BlueskyIE", ("_extract_post", "_extract_videos", "_get_service_endpoint")),
            ("pinterest", "PinterestIE", ("_call_api",)), ("twitch", "TwitchClipsIE", ("extract",)),
            ("imgur", "ImgurIE", ("_call_api",)), ("dailymotion", "DailymotionIE", ("_extract_m3u8_formats",))):
        extractor = getattr(importlib.import_module("yt_dlp.extractor." + module), name)(reader)
        if not all(callable(getattr(extractor, member)) for member in members):
            raise Fail("SITE")
    return __version__


class _Stay(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


class _Net:
    """The only way out: https, the hosts of one site, no cookies, few requests, bounded answers."""

    def __init__(self, hosts, agent):
        self.hosts, self.agent, self.left = hosts, agent, 9
        self.end = time.monotonic() + 45
        self.opener = urllib.request.build_opener(_Stay)
        self.opener.addheaders = []

    def send(self, url, data=None, headers=None, method=None, follow=True):
        """(status, headers, address, body). Redirects stay within the same hosts."""
        for _ in range(5):
            if not _listed(_host(url), self.hosts):
                raise Fail("UNSUPPORTED")
            self.left -= 1
            if self.left < 0:
                raise Fail("SITE")
            fields = {"Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                      "Accept-Language": "en-us,en;q=0.5", "Sec-Fetch-Mode": "navigate"}
            fields.update({k.title(): v for k, v in (headers or {}).items()})
            for name in ("Cookie", "X-Forwarded-For"):
                fields.pop(name, None)
            fields.update({"User-Agent": self.agent, "Accept-Encoding": "gzip"})
            request = urllib.request.Request(url, data=data, headers=fields, method=method)
            try:
                try:
                    answer = self.opener.open(request, timeout=self._time())
                except urllib.error.HTTPError as error:
                    answer = error
                with answer:
                    status, fields = answer.status, answer.headers
                    if status == 429 or (status >= 400 and fields.get("Retry-After")):
                        raise Fail("WAIT")
                    if follow and status in (301, 302, 303, 307, 308) and fields.get("Location"):
                        url, data, method = urllib.parse.urljoin(url, fields["Location"]), None, None
                        if LOGIN.search(urllib.parse.urlsplit(url).path):
                            raise Fail("LOGIN")
                        continue
                    return status, fields, url, self._body(answer, fields.get("Content-Encoding"))
            except Fail:
                raise
            except Exception as error:
                raise Fail(_network(error)) from None
        raise Fail("SITE")

    def page(self, url):
        status, _, _, body = self.send(url)
        if status != 200:
            raise Fail(_status(status))
        return body.decode("utf-8", "replace")

    def _time(self):
        left = self.end - time.monotonic()
        if left <= 0:
            raise Fail("TIMEOUT")
        return min(12, left)

    def _body(self, answer, encoding):
        unzip = zlib.decompressobj(31) if (encoding or "").lower() == "gzip" else None
        body = bytearray()
        while chunk := answer.read(65536):
            self._time()
            body += unzip.decompress(chunk, LIMIT + 1) if unzip else chunk
            if len(body) > LIMIT or (unzip and unzip.unconsumed_tail):
                raise Fail("SITE")
        return bytes(body)


def _network(error):
    reason = getattr(error, "reason", error)
    if isinstance(reason, (TimeoutError, socket.timeout)) or "timed out" in str(reason):
        return "TIMEOUT"
    # 101 and 113 are ENETUNREACH and EHOSTUNREACH on the device.
    if isinstance(reason, socket.gaierror) or getattr(reason, "errno", None) in (101, 113, 10051, 10065):
        return "OFFLINE"
    # The line dropped in the middle. Worth another try, unlike an answer nobody can read.
    return "TIMEOUT" if isinstance(reason, (ConnectionError, http.client.IncompleteRead)) else "SITE"


def _status(code):
    return ("WAIT" if code == 429 else "LOGIN" if code in (401, 403) else "GONE" if code in (404, 410)
            else "RIGHTS" if code == 451 else "SITE")


def _problem(error):
    """Reads yt-dlp's own wording. Only the resulting code leaves this module."""
    cause = getattr(error, "cause", None)
    for inner in (cause, getattr(cause, "cause", None)):
        if isinstance(inner, Fail):
            return str(inner)
    if getattr(cause, "status", None):
        return _status(cause.status)
    text = str(error).lower()
    for code, words in (
            ("RIGHTS", r"\bdrm\b|copyright|withheld|geo.?restrict|not available (?:in|from) your"),
            ("PRIVATE", r"protected|not authorized|limits who can|private"),
            ("LOGIN", r"nsfw|log ?in|sign ?in|authentication|age.?restricted|registered users|sensitive"),
            ("GONE", r"no longer|deleted|not (?:be )?found|unavailable|suspend|exist|tombstone"),
            ("UNSUPPORTED", r"no video|unsupported|not a video")):
        if re.search(words, text):
            return code
    return "SITE"


def _reader(net):
    from yt_dlp import YoutubeDL
    from yt_dlp.networking.common import Response
    from yt_dlp.networking.exceptions import HTTPError, TransportError

    class Quiet:
        def debug(self, *_):
            pass
        info = warning = error = debug

    class Reader(YoutubeDL):
        def urlopen(self, request):
            url = request if isinstance(request, str) else request.url
            plain = isinstance(request, str)
            try:
                status, headers, url, body = net.send(
                    url, None if plain else request.data, None if plain else dict(request.headers),
                    None if plain else request.method)
            except Fail as problem:
                # yt-dlp can do without some answers, but it only forgives its own errors.
                if str(problem) in ("UNSUPPORTED", "SITE"):
                    raise TransportError(cause=problem) from None
                raise
            fields = {k: v for k, v in headers.items() if k.lower() not in ("content-encoding", "content-length")}
            answer = Response(io.BytesIO(body), url, fields, status)
            if not 200 <= status < 300:
                raise HTTPError(answer)
            return answer

        def to_screen(self, *args, **kwargs):
            pass
        to_stderr = to_stdout = to_screen

    return Reader({"quiet": True, "no_warnings": True, "logger": Quiet(), "skip_download": True, "simulate": True,
                   "cachedir": False, "noplaylist": True, "check_formats": False, "geo_bypass": False,
                   "extractor_retries": 0}, auto_init=False)


def _host(url):
    """Host of a plain https address, None for anything unusual."""
    if not isinstance(url, str) or len(url) > 8192 or re.search(r"[\\\s\x00-\x1f]", url):
        return None
    try:
        part = urllib.parse.urlsplit(url)
        host = (part.hostname or "").lower()
        return host if part.scheme == "https" and part.netloc.lower() in (host, host + ":443") and host else None
    except ValueError:
        return None


def _listed(host, names):
    return bool(host) and any(host.endswith(name) if name.startswith(".") else host == name for name in names)


def identify(url):
    """(site, match) for a post, (site, None) for a short link, None otherwise."""
    host = _host(url)
    if not host:
        return None
    part = urllib.parse.urlsplit(url)
    text = host + part.path.rstrip("/")
    if WATCH.fullmatch(text):
        number = NUMBER.fullmatch(part.query)
        text = "www.facebook.com/reel/" + (number[1] if number else "")
    for site, rule in POSTS:
        if found := rule.fullmatch(text):
            return site, found
    for site, rule in SHORT:
        if rule.fullmatch(text):
            return site, None
    return None


def _follow(net, url, site):
    """A short link leads to exactly one post of the same site. Stops before opening it."""
    url = url.replace("https://facebook.com/", "https://www.facebook.com/", 1)
    for _ in range(4):
        status, headers, _, body = net.send(url, follow=False)
        target = headers.get("Location") if 300 <= status < 400 else None
        if status == 200 and site == "Facebook":
            found = re.search(rb'<link rel="canonical" href="([^"]{1,2000})"', body)
            target = html.unescape(found.group(1).decode("utf-8", "replace")) if found else None
        if not target:
            raise Fail("GONE" if status == 200 else _status(status))
        url = urllib.parse.urljoin(url, target)
        if LOGIN.search(urllib.parse.urlsplit(url).path):
            raise Fail("LOGIN")
        found = identify(url)
        if found and found[0] != site:
            break
        if found and found[1]:
            return found[1]
    raise Fail("UNSUPPORTED")


def _int(value):
    return int(value) if isinstance(value, (int, float)) and 0 < value < 1e12 else 0


def _text(value, limit=2000):
    return re.sub(r"[\x00-\x09\x0b-\x1f\x7f\u200b\u202a-\u202e\u2066-\u2069]", " ", value).strip()[:limit] \
        if isinstance(value, str) else ""


def _photo(url, width=0, height=0, preview="", size=0):
    return {"kind": "photo", "preview": preview or url or "", "width": _int(width), "height": _int(height),
            "choices": [{"mode": "file", "url": url, "width": _int(width), "height": _int(height), "bytes": _int(size)}]}


def _video(formats, preview="", duration=0, **more):
    """duration in seconds."""
    choices = rank(formats)
    first = choices[0] if choices else {}
    return {"kind": "video", "preview": preview or "", "duration": int(duration * 1000) if _int(duration * 1000) else 0,
            "width": first.get("width", 0), "height": first.get("height", 0), "choices": choices, **more}


def rank(formats):
    """Sound first, then the best picture. At equal size a complete file wins over two tracks, and both over a playlist."""
    rows = [f for f in formats if _host(f.get("url")) and not f.get("has_drm") and
            f.get("ext") not in ("mhtml", "gif", "vtt")]

    def playlist(f):
        return "m3u8" in (f.get("protocol") or "") or urllib.parse.urlsplit(f["url"]).path.endswith(".m3u8")

    def codec(f):
        return (f.get("vcodec") or "").lower()

    sounds = sorted((f for f in rows if codec(f) == "none" and re.match(r"mp4a|aac|$", f.get("acodec") or "")),
                    key=lambda f: f.get("abr") or f.get("tbr") or 0, reverse=True)
    result = []
    for f in rows:
        if codec(f) == "none":
            continue
        tracks = [s["url"] for s in sounds if playlist(s) == playlist(f)] if f.get("acodec") == "none" else []
        # The platform muxer writes only H.264 and H.265 into an MP4 on Android 10.
        plays = re.match(r"avc|h264|hvc|hev|h265|$" if tracks else r"avc|h264|hvc|hev|h265|vp0?9|$", codec(f))
        width, height = _int(f.get("width")), _int(f.get("height"))
        silent = f.get("acodec") == "none" and not tracks
        order = (bool(plays), not silent, width * height, 0 if playlist(f) else 1 if tracks else 2,
                 f.get("fps") or 0, f.get("tbr") or f.get("vbr") or 0)
        result.append((order, {
            "mode": "hls" if playlist(f) else "file", "url": f["url"], "sound": tracks,
            "width": width, "height": height, "bytes": _int(f.get("filesize")),
            "silent": silent}))
    result.sort(key=lambda row: row[0], reverse=True)
    # The same file can come more than once, signed differently.
    single = {choice["url"].partition("?")[0]: choice for _, choice in reversed(result)}
    return sorted(single.values(), key=[choice for _, choice in result].index)[:12]


def _x(net, reader, post):
    from yt_dlp.extractor.twitter import TwitterIE
    status = TwitterIE(reader)._extract_status(post["id"])
    user = ((status or {}).get("user") or {}).get("screen_name") or ""
    if not user:
        raise Fail("GONE")
    entries, blocked = [], ""
    for media in (status.get("extended_entities") or {}).get("media") or []:
        size = media.get("original_info") or {}
        picture = media.get("media_url_https") or ""
        if (media.get("allow_download_status") or {}).get("allow_download") is False:
            blocked = "RIGHTS"
            entries.append({"kind": "video", "preview": picture, "choices": []})
        elif ((media.get("ext_media_availability") or {}).get("status") or "Available") != "Available":
            blocked = "GONE"
            entries.append({"kind": "photo" if media.get("type") == "photo" else "video", "choices": []})
        elif media.get("type") == "photo":
            found = re.fullmatch(r"(https://pbs\.twimg\.com/media/[A-Za-z0-9_-]+)\.(\w{3,4})", picture)
            best = f"{found[1]}?format={found[2]}&name=orig" if found else picture
            entries.append(_photo(best, size.get("width"), size.get("height"), picture))
        else:
            info, formats = media.get("video_info") or {}, []
            for variant in info.get("variants") or []:
                sides = re.search(r"/(\d+)x(\d+)/", variant.get("url") or "")
                formats.append({"url": variant.get("url"), "tbr": (variant.get("bitrate") or 0) / 1000,
                                "width": int(sides[1]) if sides else 0, "height": int(sides[2]) if sides else 0,
                                "acodec": "none" if media.get("type") == "animated_gif" else None})
            files = [f for f in formats if ".m3u8" not in (f["url"] or "")]
            if not files and formats:
                files = TwitterIE(reader)._extract_m3u8_formats(formats[0]["url"], post["id"], "mp4", m3u8_id="hls")
            entries.append(_video(files, picture, (info.get("duration_millis") or 0) / 1000))
    caption = re.sub(r"\s*https://t\.co/\w+\s*$", "", html.unescape(status.get("full_text") or ""))
    return f"https://x.com/{user}/status/{post['id']}", user, caption, entries, blocked


def _facebook(net, reader, post):
    page = f"https://www.facebook.com/reel/{post['id']}"
    text = net.page("https://www.facebook.com/plugins/video.php?show_text=0&href=" + urllib.parse.quote(page, safe=""))
    found = re.search(r'\["VideoConfig"\],\[', text)
    if not found:
        words = re.sub(r"<(script|style)\b.*?</\1>|<[^>]+>", " ", text, flags=re.S)
        if "owned by someone else" in words:
            raise Fail("RIGHTS")
        raise Fail("GONE" if "Video Unavailable" in words else "SITE")
    config = json.JSONDecoder().raw_decode(text[found.end():])[0]
    data = (config.get("videoData") or [{}])[0]
    if str(config.get("video_id")) != post["id"] or data.get("is_live_stream"):
        raise Fail("UNSUPPORTED")
    formats = [{"url": data.get(k), "tbr": n} for n, k in ((2, "hd_src"), (1, "sd_src")) if data.get(k)]
    # The embed stops at 720 lines while its page can show more, so say when the original is larger.
    lines = min(_int(data.get("original_width")), _int(data.get("original_height")))
    picture = re.search(r'<img\b[^>]*?\ssrc="(https://scontent[^"]+)"', text)
    owner = re.match(r"https://www\.facebook\.com/([A-Za-z0-9.]{3,60})/videos/", data.get("video_url") or "")
    entry = _video(formats, html.unescape(picture[1]) if picture else "",
                   reduced=lines > (720 if data.get("hd_src") else 480))
    return page, owner[1] if owner else "", "", [entry], ""


def _threads(net, reader, post):
    text = net.page("https://www.threads.com/t/" + post["id"])

    def find(node):
        if isinstance(node, dict):
            if node.get("code") == post["id"] and "media_type" in node and "image_versions2" in node:
                return node
            node = list(node.values())
        if isinstance(node, list):
            for child in node:
                if found := find(child):
                    return found
        return None

    item = None
    for block in re.finditer(r'<script type="application/json"[^>]*>(.*?)</script>', text, re.S):
        if post["id"] in block[1] and "image_versions2" in block[1] and (item := find(json.loads(block[1]))):
            break
    if not item or (item.get("text_post_app_info") or {}).get("is_post_unavailable"):
        raise Fail("GONE")
    user = item.get("user") or {}
    if user.get("text_post_app_is_private"):
        raise Fail("PRIVATE")
    entries = []
    for media in item.get("carousel_media") or [item]:
        images = [i for i in (media.get("image_versions2") or {}).get("candidates") or [] if _host(i.get("url"))]
        images.sort(key=lambda i: _int(i.get("width")) * _int(i.get("height")), reverse=True)
        small = min(images, key=lambda i: abs(_int(i.get("width")) - 480))["url"] if images else ""
        if media.get("video_versions"):
            silent = "none" if media.get("has_audio") is False else None
            entries.append(_video([{**v, "acodec": silent} for v in media["video_versions"]], small))
        elif media.get("media_type") == 1 and images:
            entries.append(_photo(images[0]["url"], images[0].get("width"), images[0].get("height"), small))
        elif item.get("carousel_media"):
            entries.append({"kind": "photo", "choices": []})
    name = user.get("username") or ""
    return (f"https://www.threads.com/@{name}/post/{post['id']}" if name else "https://www.threads.com/t/" + post["id"],
            name, (item.get("caption") or {}).get("text"), entries, "")


def _pinterest(net, reader, post):
    from yt_dlp.extractor.pinterest import PinterestIE
    site = PinterestIE(reader)
    data = site._call_api("Pin", post["id"], {"field_set_key": "unauth_react_main_pin", "id": post["id"]}).get("data")
    if not data:
        raise Fail("GONE")
    if data.get("privacy") not in (None, "public"):
        raise Fail("PRIVATE")
    if data.get("is_eligible_for_image_download") is False:
        raise Fail("RIGHTS")
    if (data.get("domain") or "").lower() != "uploaded by user" and (data.get("embed") or {}).get("src"):
        raise Fail("UNSUPPORTED")

    def picture(images):
        images = images or {}
        best = images.get("orig") or images.get("originals") or {}
        small = (images.get("474x") or images.get("736x") or best).get("url") or ""
        return best, small

    def video(block, images):
        rows = list(((block or {}).get("video_list") or {}).values())
        files = [r for r in rows if ".m3u8" not in (r.get("url") or "")]
        if not files and rows:
            formats = site._extract_m3u8_formats(rows[0]["url"], post["id"], "mp4", m3u8_id="hls")
        else:
            # Every row declares the size of the original, also the smaller copies named t4 to t1.
            formats = []
            for r in files:
                step = re.search(r"_t(\d)\.", r.get("url") or "")
                formats.append({"url": r.get("url"), "tbr": int(step[1])} if step else
                               {"url": r.get("url"), "width": r.get("width"), "height": r.get("height"), "tbr": 9})
        length = max((_int(r.get("duration")) for r in rows), default=0) / 1000
        return _video(formats, (rows[0].get("thumbnail") if rows else "") or picture(images)[1], length)

    entries = []
    for story in (data.get("story_pin_data") or {}).get("pages") or []:
        for block in story.get("blocks") or []:
            if block.get("video"):
                entries.append(video(block["video"], data.get("images")))
            elif images := (block.get("image") or {}).get("images"):
                best, small = picture(images)
                entries.append(_photo(best.get("url"), best.get("width"), best.get("height"), small))
    if not entries and data.get("videos"):
        entries.append(video(data["videos"], data.get("images")))
    if not entries:
        slots = [s.get("images") for s in (data.get("carousel_data") or {}).get("carousel_slots") or []]
        for best, small in map(picture, slots or [data.get("images")]):
            entries.append(_photo(best.get("url"), best.get("width"), best.get("height"), small))
    owner = data.get("native_creator") or data.get("closeup_attribution") or data.get("pinner") or {}
    return (f"https://www.pinterest.com/pin/{post['id']}/", owner.get("username") or "",
            _text(data.get("title")) or _text(data.get("description")), entries, "")


def _bluesky(net, reader, post):
    from yt_dlp.extractor.bluesky import BlueskyIE
    site = BlueskyIE(reader)
    try:
        item = site._extract_post(post["user"], post["id"])
    except Exception as error:
        # 400 is the answer for a deleted post, and a blocked one comes without its content.
        if isinstance(error, KeyError) or getattr(getattr(error, "cause", None), "status", 0) == 400:
            raise Fail("GONE") from None
        raise
    author = item.get("author") or {}
    # The author asked not to be shown to people without an account.
    if any(label.get("val") == "!no-unauthenticated" for label in author.get("labels") or []):
        raise Fail("LOGIN")
    path, record, embed = ("embed",), (item.get("record") or {}).get("embed") or {}, item.get("embed") or {}
    if embed.get("$type") == "app.bsky.embed.recordWithMedia#view":
        path, record, embed = ("embed", "media"), record.get("media") or {}, embed.get("media") or {}
    entries, did = [], author.get("did") or ""
    if embed.get("$type") in ("app.bsky.embed.images#view", "app.bsky.embed.gallery#view"):
        # More than four pictures come as a gallery, with other names for the same things.
        shown, kept = (one.get("images") or one.get("items") or [] for one in (embed, record))
        # The picture shown is recompressed. The file the author uploaded stays on their server.
        server = site._get_service_endpoint(did, post["id"]) if did.startswith("did:plc:") else ""
        files = [((i.get("image") or {}).get("ref") or {}).get("$link") for i in kept]
        for n, image in enumerate(shown):
            size = image.get("aspectRatio") or {}
            entry = _photo(image.get("fullsize"), size.get("width"), size.get("height"), image.get("thumb") or image.get("thumbnail"))
            if (_host(server) or "").endswith(".host.bsky.network") and n < len(files) and files[n]:
                entry["choices"].insert(0, {**entry["choices"][0], "url": _blob(server, did, files[n]),
                                            "bytes": _int(kept[n]["image"].get("size"))})
            else:
                entry["reduced"] = True
            entries.append(entry)
    elif embed.get("$type") == "app.bsky.embed.video#view":
        found = [v for v in site._extract_videos(item, post["id"], embed_path=path,
                                                 record_subpath=path) if v.get("formats")]
        for video in found[:1]:
            # A blob on a server outside the list cannot be fetched, so its playlist is next.
            formats = [f for f in video["formats"] if f.get("format_id") != "blob" or
                       (_host(f["url"]) or "").endswith(".host.bsky.network")]
            entry = _video(formats, video.get("thumbnail"))
            entry["choices"].sort(key=lambda c: c["mode"] == "hls")
            # The blob does not say that it has no sound, and the playlist does. The app compares only files of one kind.
            plays = [c["silent"] for c in entry["choices"] if c["mode"] == "hls"]
            if plays and all(plays):
                for choice in entry["choices"]:
                    choice["silent"] = True
            entry["reduced"] = all(c["mode"] == "hls" for c in entry["choices"])
            entries.append(entry)
    return (f"https://bsky.app/profile/{post['user']}/post/{post['id']}", author.get("handle") or "",
            (item.get("record") or {}).get("text"), entries, "")


def _blob(server, did, cid):
    return f"{server.rstrip('/')}/xrpc/com.atproto.sync.getBlob?" + urllib.parse.urlencode({"did": did, "cid": cid})


def _twitch(net, reader, post):
    from yt_dlp.extractor.twitch import TwitchClipsIE
    info = TwitchClipsIE(reader).extract("https://clips.twitch.tv/" + post["id"])
    formats = []
    for f in info.get("formats") or []:
        if not str(f.get("format_id")).startswith("portrait"):
            width = round((f.get("height") or 0) * (f.get("aspect_ratio") or 16 / 9))
            formats.append({**f, "width": width + width % 2})
    pictures = [t["url"] for t in info.get("thumbnails") or [] if t.get("id") != "portrait"]
    author = (info.get("creators") or [info.get("channel") or ""])[0]
    return ("https://clips.twitch.tv/" + post["id"], author, info.get("title"),
            [_video(formats, pictures[0] if pictures else "", info.get("duration") or 0)], "")


def _imgur(net, reader, post):
    from yt_dlp.extractor.imgur import ImgurIE
    site, kind = ImgurIE(reader), post.get("kind") or ""
    data = {}
    if kind:
        try:
            data = site._call_api("albums", post["id"])
        except Exception as error:
            if getattr(getattr(error, "cause", None), "status", 0) != 404:
                raise
    album = bool(data.get("media"))
    if not album:
        if kind == "a/":
            raise Fail("GONE")
        data = site._call_api("media", post["id"])
    if data.get("is_mature"):
        raise Fail("LOGIN")
    entries = []
    for media in data.get("media") or []:
        about = media.get("metadata") or {}
        if media.get("type") == "video":
            entries.append(_video([{**{k: media.get(k) for k in ("url", "width", "height")}, "filesize": media.get("size"),
                                    "acodec": "none" if about.get("has_sound") is False else None}],
                                  f"https://i.imgur.com/{media['id']}h.jpg", about.get("duration") or 0))
        else:
            entries.append(_photo(media.get("url"), media.get("width"), media.get("height"),
                                  f"https://i.imgur.com/{media['id']}l.jpg", media.get("size")))
    return (f"https://imgur.com/{'a/' if album else ''}{post['id']}", (data.get("account") or {}).get("username") or "",
            _text(data.get("title")) or _text(data.get("description")), entries, "")


def _linkedin(net, reader, post):
    urn = f"urn:li:{post['kind']}:{post['id']}"
    text = net.page("https://www.linkedin.com/embed/feed/update/" + urn)
    if "main-feed-activity-embed-card" not in text:
        raise Fail("SITE")

    def field(name, where):
        found = re.search(rf'\b{name}="([^"]*)"', where)
        return html.unescape(found[1]) if found else ""

    entries = []
    for tag in re.findall(r"<video\b[^>]*>", text)[:1]:
        formats = []
        for source in json.loads(field("data-sources", tag) or "[]"):
            # The name of a version gives its short side.
            lines = re.search(r"/mp4-(\d{3,4})p-", source.get("src") or "")
            if (source.get("type") or "video/mp4") == "video/mp4":
                formats.append({"url": source.get("src"), "tbr": _int(source.get("data-bitrate")) / 1000,
                                **_sides(int(lines[1]) if lines else 0, field("data-aspect-ratio", tag))})
        entries.append(_video(formats, field("data-poster-url", tag)))
    pictures = re.search(r'<ul\b[^>]*data-test-id="feed-images-content".*?</ul>', text, re.S)
    if not entries and pictures:
        for block in re.split(r"<li\b", pictures[0])[1:]:
            url = field("data-delayed-url", block) or field("src", block)
            # The page carries copies up to 800 pixels wide. The upload is only for people with an account.
            entries.append({**_photo(url), "reduced": True})
            more = re.search(r">\s*\+\s*(\d{1,2})\s*<", block)
            entries += [{"kind": "photo", "choices": []} for _ in range(int(more[1]) if more else 0)]
    author = re.search(r'aria-label="View (?:organization page|profile) for ([^"]{1,200})"', text)
    words = re.search(r'<p\b[^>]*data-test-id="main-feed-activity-embed-card__commentary"[^>]*>(.*?)</p>', text, re.S)
    caption = html.unescape(re.sub(r"<[^>]+>", "", re.sub(r"<br\s*/?>", "\n", words[1]))) if words else ""
    return "https://www.linkedin.com/feed/update/" + urn, html.unescape(author[1]) if author else "", caption, entries, ""


def _sides(lines, aspect):
    """Width and height from the short side and the shape, or nothing at all."""
    try:
        shape = float(aspect)
    except ValueError:
        shape = 0
    if not lines or not 0.2 < shape < 5:
        return {}
    long = round(lines * max(shape, 1 / shape) / 2) * 2
    return {"width": long, "height": lines} if shape > 1 else {"width": lines, "height": long}


def _tumblr(net, reader, post):
    text = net.page(f"https://www.tumblr.com/{post['user']}/{post['id']}")
    found = re.search(r'<script\b[^>]*id="___INITIAL_STATE___"[^>]*>(.*?)</script>', text, re.S)

    def find(node):
        if isinstance(node, dict):
            if node.get("objectType") == "post" and str(node.get("id")) == post["id"]:
                return node
            node = list(node.values())
        for child in node if isinstance(node, list) else ():
            if hit := find(child):
                return hit
        return None

    item = find(json.loads(found[1])) if found else None
    if not item:
        raise Fail("SITE")
    if item.get("isNsfw") or (item.get("communityLabels") or {}).get("hasCommunityLabel"):
        raise Fail("LOGIN")
    entries = []
    # A reblog carries the posts before it, in the order people see them.
    for block in [b for part in (item.get("trail") or []) + [item] for b in part.get("content") or []]:
        if block.get("type") == "image" and block.get("media"):
            rows = sorted(block["media"], key=lambda m: _int(m.get("width")) * _int(m.get("height")), reverse=True)
            small = min(rows, key=lambda m: abs(_int(m.get("width")) - 500))
            entry = _photo(rows[0].get("url"), rows[0].get("width"), rows[0].get("height"), small.get("url"))
            entries.append({**entry, "reduced": not rows[0].get("hasOriginalDimensions")})
        elif block.get("type") == "video" and block.get("provider") == "tumblr":
            media, formats = block.get("media") or {}, []
            shape = _int(media.get("width")) / (_int(media.get("height")) or 1)
            for url in (media.get("url"), block.get("url")):
                # Both declare the size of the upload. The name in the address says what the file is.
                lines = re.search(r"[/_]s?(\d{3,4})(?:/|\.)", urllib.parse.urlsplit(url or "").path)
                formats.append({"url": url, "tbr": len(block) - len(formats), **_sides(int(lines[1]) if lines else 0, shape)})
            entry = _video(formats, (block.get("poster") or [{}])[0].get("url"), block.get("duration") or 0)
            most = min(_int(media.get("width")), _int(media.get("height")))
            entries.append({**entry, "reduced": 0 < min(entry["width"], entry["height"]) < most})
    return f"https://www.tumblr.com/{post['user']}/{post['id']}", post["user"], item.get("summary"), entries, ""


def _dailymotion(net, reader, post):
    from yt_dlp.extractor.dailymotion import DailymotionIE
    status, _, _, body = net.send(f"https://www.dailymotion.com/player/metadata/video/{post['id']}?app=com.dailymotion.neon")
    if status != 200:
        raise Fail(_status(status))
    data = json.loads(body)
    if error := data.get("error"):
        code = str(error.get("code"))
        raise Fail("RIGHTS" if code == "DM007" else "GONE" if code in ("404", "410") else
                   _problem(ValueError(str(error.get("title") or error.get("message")))))
    if data.get("private") or data.get("is_password_protected"):
        raise Fail("PRIVATE")
    if data.get("protected_delivery"):
        raise Fail("RIGHTS")
    if data.get("explicit"):
        raise Fail("LOGIN")
    owner = data.get("owner") or {}
    # Music of the catalogue has its own license.
    if "vevo" in str(owner.get("username")).lower():
        raise Fail("RIGHTS")
    lists = [q.get("url") for rows in (data.get("qualities") or {}).values() for q in rows
             if q.get("type") == "application/x-mpegURL"]
    if data.get("mode") != "vod" or not lists:
        raise Fail("UNSUPPORTED")
    formats = DailymotionIE(reader)._extract_m3u8_formats(lists[0], post["id"], "mp4", m3u8_id="hls")
    # The name of a delivery network follows the sign, and it is not part of the address.
    formats = [{**f, "url": f["url"].partition("#")[0]} for f in formats]
    pictures = data.get("thumbnails") or {}
    entry = _video(formats, pictures.get("480") or pictures.get("360") or "", data.get("duration") or 0)
    # The larger versions it names here are for its own app.
    most = max((int(lines) for lines in data.get("stream_formats") or {} if lines.isdigit()), default=0)
    entry["reduced"] = 0 < entry["height"] < most
    return "https://www.dailymotion.com/video/" + post["id"], owner.get("screenname") or "", data.get("title"), [entry], ""


def _snapchat(net, reader, post):
    text = net.page("https://www.snapchat.com/spotlight/" + post["id"])
    for block in re.findall(r'<script\b[^>]*type="application/ld\+json"[^>]*>(.*?)</script>', text, re.S):
        item = json.loads(block)
        if isinstance(item, dict) and item.get("@type") == "VideoObject" and item.get("contentUrl"):
            break
    else:
        raise Fail("GONE" if "404" in text[:2000] else "SITE")
    length = re.fullmatch(r"PT(?:(\d+)M)?(?:(\d+)S)?", item.get("duration") or "")
    seconds = int(length[1] or 0) * 60 + int(length[2] or 0) if length else 0
    name = (item.get("creator") or {}).get("alternateName") or ""
    # The only public copy has the mark of the site on the picture.
    entry = _video([{"url": item["contentUrl"], "width": item.get("width"), "height": item.get("height")}],
                   item.get("thumbnailUrl") if isinstance(item.get("thumbnailUrl"), str) else "", seconds, marked=True)
    return "https://www.snapchat.com/spotlight/" + post["id"], name, item.get("description"), [entry], ""


def _mastodon(net, reader, post):
    status, _, _, body = net.send(f"https://{post['server']}/api/v1/statuses/{post['id']}", headers={"Accept": "application/json"})
    if status != 200:
        raise Fail(_status(status))
    item = json.loads(body)
    if item.get("visibility") not in ("public", "unlisted"):
        raise Fail("PRIVATE")
    item = item.get("reblog") or item
    entries = []
    for media in item.get("media_attachments") or []:
        size, small = (media.get("meta") or {}).get("original") or {}, media.get("preview_url")
        if media.get("type") == "image":
            entries.append(_photo(media.get("url"), size.get("width"), size.get("height"), small))
        elif media.get("type") in ("video", "gifv"):
            entries.append(_video([{"url": media.get("url"), "width": size.get("width"), "height": size.get("height"),
                                    "acodec": "none" if media["type"] == "gifv" else None}], small, size.get("duration") or 0))
        elif media.get("type") == "unknown":
            entries.append({"kind": "photo", "choices": []})
    account = item.get("account") or {}
    name = account.get("acct") or ""
    caption = html.unescape(re.sub(r"<[^>]+>", "", re.sub(r"<br\s*/?>|</p>\s*<p>", "\n", item.get("content") or "")))
    return f"https://{post['server']}/@{account.get('username') or 'i'}/{post['id']}", name, caption, entries, ""


READERS = {"X": _x, "Facebook": _facebook, "Threads": _threads, "Pinterest": _pinterest,
           "Bluesky": _bluesky, "Twitch": _twitch, "Imgur": _imgur, "LinkedIn": _linkedin, "Tumblr": _tumblr,
           "Dailymotion": _dailymotion, "Snapchat": _snapchat, "Mastodon": _mastodon}


def _locked(net, url):
    """Why a playlist cannot be saved, or "" for a complete one without a key. Only a media playlist can tell."""
    try:
        text = net.page(url)
    except Fail as problem:
        if str(problem) in ("OFFLINE", "TIMEOUT", "WAIT"):
            raise
        return str(problem)
    keys = re.findall(r"#EXT-X-(?:SESSION-)?KEY:([^\n]*)", text)
    if not all(re.search(r"\bMETHOD=NONE\b", key) for key in keys):
        return "RIGHTS"
    return "" if "#EXT-X-ENDLIST" in text else "UNSUPPORTED"


def _read(url, agent):
    found = identify(url)
    if not found:
        raise Fail("UNSUPPORTED")
    site, post = found
    net = _Net(HOSTS[site], agent)
    if post is None:
        post = _follow(net, url, site)
    page, author, caption, entries, blocked = READERS[site](net, _reader(net), post.groupdict())
    for entry in entries:
        choices = entry["choices"] = [c for c in entry["choices"] if _host(c["url"])]
        while choices and choices[0]["mode"] == "hls" and (reason := _locked(net, choices[0]["url"])):
            choices.pop(0)
            entry["reduced"] = True
            blocked = blocked or reason
    # The same picture twice in a post is one file, and Album.vet refuses a post that repeats an address.
    first = [entry["choices"][0]["url"] if entry["choices"] else None for entry in entries]
    entries = [entry for n, entry in enumerate(entries) if first[n] is None or first[n] not in first[:n]]
    if not entries:
        raise Fail("UNSUPPORTED")
    if not any(entry["choices"] for entry in entries):
        raise Fail(blocked or "UNSUPPORTED")
    return {"site": site, "id": post["id"], "page": page, "author": _text(author, 100).lstrip("@"),
            "caption": _text(caption), "total": len(entries), "entries": entries[:MAX_ENTRIES]}


def resolve(url, agent="Riva (Android)"):
    """One public post, as {"entries": [...]} or as {"problem": "<Download.Problem>"}."""
    try:
        return json.dumps(_read(url, agent))
    except Fail as problem:
        return json.dumps({"problem": str(problem)})
    except Exception as error:
        # The text could hold addresses, so only a code leaves.
        return json.dumps({"problem": _problem(error)})
