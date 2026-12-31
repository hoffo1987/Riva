"""Offline test for the readers of the other sites: rules, network limits, order of preference, update of yt-dlp."""
from pathlib import Path
from unittest.mock import patch
import importlib.util
import json
import re
import subprocess
import sys
import tempfile
import threading
import unittest
import zipfile

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "app/src/main/python"
sys.path.insert(0, str(SOURCE))
import riva_sites

AGENT = "Riva/test"


def page(**answers):
    """Stands for the network: the first key contained in the address gives (status, body)."""
    calls = []

    def send(self, url, data=None, headers=None, method=None, follow=True):
        if not riva_sites._listed(riva_sites._host(url), self.hosts):
            raise AssertionError("host " + url)
        calls.append(url)
        for part, (status, body) in answers["on"].items():
            if part in url:
                fields = {}
                if isinstance(body, dict):
                    fields, body = body.pop("headers", {}), json.dumps(body)
                return status, fields, url, body.encode()
        raise AssertionError("unexpected " + url)
    send.calls = calls
    return patch.object(riva_sites._Net, "send", send)


def resolve(url, on):
    with page(on=on):
        return json.loads(riva_sites.resolve(url, AGENT))


class Addresses(unittest.TestCase):
    def test_same_rules_as_java(self):
        """The table of TestSites.java is the only list of examples."""
        text = (ROOT / "tests/TestSites.java").read_text(encoding="utf-8")
        rows = re.findall(r'^\s+key\("([^"\\]+)", "([^"]+)"\);', text, re.M)
        block = text[text.index("for (String page"):text.index("key(page, null)")]
        rows += [(url, None) for url in re.findall(r'"([^"]*)"', block)]
        self.assertGreater(len(rows), 60)
        for url, key in rows:
            found = riva_sites.identify(url)
            actual = None
            if found and found[1] is None:
                actual = "share:" + found[0].lower()
            elif found:
                post = found[1].groupdict()
                place = {"Bluesky": "user", "Mastodon": "server"}.get(found[0])
                actual = found[0].lower() + ":" + (post[place] + "/" if place else "") + post["id"]
            self.assertEqual(actual, key, url)

    def test_unusual_addresses(self):
        for url in ("http://x.com/a/status/20", "https://a@x.com/a/status/20", "https://x.com:8443/a/status/20",
                    "https://x.com\\@evil.example/a/status/20", "https://x.com.evil.example/a/status/20",
                    "https://x.com/a/status/20\n", None, 7, "https://[x.com/a/status/20"):
            self.assertIsNone(riva_sites.identify(url), url)
        self.assertEqual(json.loads(riva_sites.resolve("https://www.youtube.com/watch?v=BaW_jenozKc")), {"problem": "UNSUPPORTED"})


class Network(unittest.TestCase):
    class Answer:
        def __init__(self, status=200, headers=None, body=b"ok"):
            self.status, self.headers, self.body = status, headers or {}, body

        def __enter__(self):
            return self

        def __exit__(self, *_):
            return False

        def read(self, size):
            part, self.body = self.body[:size], self.body[size:]
            return part

    def net(self, *answers):
        net, self.sent = riva_sites._Net({"x.com"}, AGENT), []
        queue = list(answers)

        def open_(request, timeout):
            self.sent.append(request)
            answer = queue.pop(0)
            if isinstance(answer, Exception):
                raise answer
            return answer
        net.opener.open = open_
        return net

    def fails(self, code, call):
        with self.assertRaises(riva_sites.Fail) as caught:
            call()
        self.assertEqual(str(caught.exception), code)

    def test_only_its_own_hosts(self):
        for url in ("https://evil.example/", "http://x.com/", "https://x.com.evil.example/", "https://u:p@x.com/", "file:///x"):
            net = self.net(self.Answer())
            self.fails("UNSUPPORTED", lambda: net.send(url))
            self.assertEqual(self.sent, [])
        net = self.net(self.Answer(302, {"Location": "https://evil.example/"}))
        self.fails("UNSUPPORTED", lambda: net.send("https://x.com/a"))
        self.assertEqual(len(self.sent), 1)
        net = self.net(self.Answer(302, {"Location": "/accounts/login/?next=a"}))
        self.fails("LOGIN", lambda: net.send("https://x.com/a"))
        for host, listed in (("vod3.cf.dmcdn.net", True), ("dmcdn.net", False), ("evildmcdn.net", False), ("a.dmcdn.net.evil.example", False), (None, False)):
            self.assertEqual(riva_sites._listed(host, {"x.com", ".dmcdn.net"}), listed, host)

    def test_honest_request(self):
        net = self.net(self.Answer())
        net.send("https://x.com/a", headers={"User-Agent": "Googlebot", "Cookie": "a=b", "X-Forwarded-For": "1.1.1.1"})
        sent = dict(self.sent[0].header_items())
        self.assertEqual(sent["User-agent"], AGENT)
        self.assertFalse({"Cookie", "X-forwarded-for"} & set(sent))

    def test_limits(self):
        self.fails("WAIT", lambda: self.net(self.Answer(429)).send("https://x.com/a"))
        self.fails("WAIT", lambda: self.net(self.Answer(503, {"Retry-After": "60"})).send("https://x.com/a"))
        self.fails("TIMEOUT", lambda: self.net(TimeoutError()).send("https://x.com/a"))
        self.fails("OFFLINE", lambda: self.net(riva_sites.urllib.error.URLError(riva_sites.socket.gaierror(7, "x"))).send("https://x.com/a"))
        for dropped in (ConnectionResetError(104, "x"), riva_sites.http.client.IncompleteRead(b"x")):
            self.fails("TIMEOUT", lambda: self.net(dropped).send("https://x.com/a"))
        self.fails("SITE", lambda: self.net(self.Answer(body=b"z" * (riva_sites.LIMIT + 1))).send("https://x.com/a"))
        bomb = riva_sites.zlib.compressobj(9, riva_sites.zlib.DEFLATED, 31)
        data = bomb.compress(b"\0" * (riva_sites.LIMIT * 3)) + bomb.flush()
        self.fails("SITE", lambda: self.net(self.Answer(headers={"Content-Encoding": "gzip"}, body=data)).send("https://x.com/a"))
        net = self.net(*[self.Answer() for _ in range(20)])
        self.fails("SITE", lambda: [net.send("https://x.com/a") for _ in range(20)])
        self.assertEqual(len(self.sent), 9)


class Rank(unittest.TestCase):
    def order(self, *formats):
        return [re.search(r"example/(\w+)\.", c["url"])[1] for c in riva_sites.rank(formats)]

    def row(self, name, width=0, height=0, **more):
        return {"url": f"https://v.example/{name}", "width": width, "height": height, **more}

    def test_order(self):
        self.assertEqual(self.order(self.row("small.mp4", 640, 360), self.row("large.mp4", 1920, 1080),
                                    self.row("list.m3u8", 1920, 1080), self.row("av1.mp4", 3840, 2160, vcodec="av01.0.12M.08"),
                                    self.row("mute.mp4", 2560, 1440, acodec="none"), self.row("drm.mp4", 3840, 2160, has_drm=True),
                                    {"url": "http://v.example/plain.mp4", "width": 9000, "height": 9000}),
                         ["large", "list", "small", "mute", "av1"])

    def test_two_tracks(self):
        rows = riva_sites.rank([self.row("both.mp4", 1280, 720), self.row("picture.mp4", 1920, 1080, vcodec="avc1.640028", acodec="none"),
                                self.row("low.m4a", vcodec="none", acodec="mp4a.40.5", abr=48), self.row("high.m4a", vcodec="none", acodec="mp4a.40.2", abr=128),
                                self.row("opus.webm", vcodec="none", acodec="opus", abr=160), self.row("vp9.webm", 1920, 1080, vcodec="vp9", acodec="none")])
        self.assertEqual(rows[0]["url"], "https://v.example/picture.mp4")
        self.assertEqual(rows[0]["sound"], ["https://v.example/high.m4a", "https://v.example/low.m4a"])
        self.assertFalse(rows[0]["silent"])
        self.assertEqual(rows[1]["url"], "https://v.example/both.mp4")

    def test_silent_and_repeated(self):
        rows = riva_sites.rank([self.row("gif.mp4", 480, 480, acodec="none")])
        self.assertTrue(rows[0]["silent"])
        self.assertEqual(self.order(self.row("a.mp4?sign=1", 720, 1280), self.row("a.mp4?sign=2", 720, 1280)), ["a"])


class Posts(unittest.TestCase):
    def test_x(self):
        media = [{"type": "photo", "media_url_https": "https://pbs.twimg.com/media/Abc-1.jpg", "original_info": {"width": 4096, "height": 2048}},
                 {"type": "video", "media_url_https": "https://pbs.twimg.com/p.jpg", "allow_download_status": {"allow_download": False}},
                 {"type": "video", "media_url_https": "https://pbs.twimg.com/q.jpg", "video_info": {"duration_millis": 12400, "variants": [
                     {"url": "https://video.twimg.com/pl/a.m3u8"},
                     {"bitrate": 832000, "url": "https://video.twimg.com/vid/640x360/s.mp4?tag=1"},
                     {"bitrate": 2176000, "url": "https://video.twimg.com/vid/1280x720/l.mp4?tag=1"}]}}]
        status = {"user": {"screen_name": "someone"}, "full_text": "Ciao &amp; via https://t.co/abc", "extended_entities": {"media": media}}
        from yt_dlp.extractor.twitter import TwitterIE
        with patch.object(TwitterIE, "_extract_status", return_value=status):
            post = json.loads(riva_sites.resolve("https://twitter.com/i/status/20", AGENT))
        self.assertEqual((post["site"], post["page"], post["author"], post["caption"], post["total"]),
                         ("X", "https://x.com/someone/status/20", "someone", "Ciao & via", 3))
        photo, denied, video = post["entries"]
        self.assertEqual(photo["choices"][0]["url"], "https://pbs.twimg.com/media/Abc-1?format=jpg&name=orig")
        self.assertEqual(denied["choices"], [])
        self.assertEqual([c["width"] for c in video["choices"]], [1280, 640])
        self.assertEqual(video["duration"], 12400)
        status["extended_entities"]["media"] = [media[1]]
        with patch.object(TwitterIE, "_extract_status", return_value=status):
            self.assertEqual(json.loads(riva_sites.resolve("https://x.com/i/status/20", AGENT)), {"problem": "RIGHTS"})
        with patch.object(TwitterIE, "_extract_status", return_value={}):
            self.assertEqual(json.loads(riva_sites.resolve("https://x.com/i/status/20", AGENT)), {"problem": "GONE"})

    def facebook(self, **data):
        config = {"video_id": "1235695737051006", "videoData": [{"hd_src": "https://video.x.fbcdn.net/hd.mp4?a=1", "sd_src": "https://video.x.fbcdn.net/sd.mp4?a=1",
                                                                 "video_url": "https://www.facebook.com/NASA/videos/1235695737051006/", **data}]}
        return '<script>x(["VideoConfig"],[' + json.dumps(config) + "],1)</script>"

    def test_facebook(self):
        url = "https://www.facebook.com/watch/?v=1235695737051006"
        post = resolve(url, {"plugins/video.php": (200, self.facebook(original_width=1920, original_height=1080))})
        self.assertEqual((post["page"], post["author"]), ("https://www.facebook.com/reel/1235695737051006", "NASA"))
        self.assertTrue(post["entries"][0]["reduced"])
        self.assertIn("/hd.mp4", post["entries"][0]["choices"][0]["url"])
        post = resolve(url, {"plugins/video.php": (200, self.facebook(original_width=720, original_height=1280))})
        self.assertFalse(post["entries"][0]["reduced"])
        for body, code in (("<div>Video Unavailable</div>", "GONE"), ("<p>This video is owned by someone else</p>", "RIGHTS"), ("<p></p>", "SITE"),
                           (self.facebook(is_live_stream=True), "UNSUPPORTED")):
            self.assertEqual(resolve(url, {"plugins/video.php": (200, body)}), {"problem": code})

    def test_short_link(self):
        found = '<link rel="canonical" href="https://www.facebook.com/reel/1235695737051006/" />'
        post = resolve("https://www.facebook.com/share/r/1DvXJbgAPq/", {"/share/r/": (200, found), "plugins/video.php": (200, self.facebook())})
        self.assertEqual(post["id"], "1235695737051006")
        moved = {"headers": {"Location": "https://www.facebook.com/login/?next=x"}}
        self.assertEqual(resolve("https://fb.watch/wx6IVNMKpy/", {"fb.watch": (302, moved)}), {"problem": "LOGIN"})
        moved = {"headers": {"Location": "https://x.com/a/status/20"}}
        self.assertEqual(resolve("https://fb.watch/wx6IVNMKpy/", {"fb.watch": (302, moved)}), {"problem": "UNSUPPORTED"})

    def threads(self, **item):
        item = {"code": "DTqKZvZDv8s", "media_type": 8, "image_versions2": {}, "user": {"username": "some.one"}, "caption": {"text": "Testo"}, **item}
        return '<script type="application/json" data-sjs>' + json.dumps({"require": [[{"x": {"thread_items": [{"post": item}]}}]]}) + "</script>"

    def test_threads(self):
        def images(*widths):
            return {"candidates": [{"url": f"https://scontent.cdninstagram.com/{w}.jpg", "width": w, "height": w} for w in widths]}
        slides = [{"media_type": 1, "image_versions2": images(480, 1440, 720)}, {"media_type": 1, "image_versions2": {}},
                  {"media_type": 2, "image_versions2": images(640), "has_audio": False,
                   "video_versions": [{"url": f"https://scontent.cdninstagram.com/v.mp4?type={n}", "width": 720, "height": 1280} for n in range(3)]}]
        url = "https://www.threads.net/@some.one/post/DTqKZvZDv8s"
        post = resolve(url, {"/t/DTqKZvZDv8s": (200, self.threads(carousel_media=slides))})
        self.assertEqual((post["page"], post["caption"], post["total"]), ("https://www.threads.com/@some.one/post/DTqKZvZDv8s", "Testo", 3))
        photo, missing, video = post["entries"]
        self.assertEqual((photo["width"], photo["preview"]), (1440, "https://scontent.cdninstagram.com/480.jpg"))
        self.assertEqual(missing["choices"], [])
        self.assertEqual((len(video["choices"]), video["choices"][0]["silent"]), (1, True))
        self.assertEqual(resolve(url, {"/t/": (200, "<html></html>")}), {"problem": "GONE"})
        self.assertEqual(resolve(url, {"/t/": (200, self.threads(user={"username": "a", "text_post_app_is_private": True}))}), {"problem": "PRIVATE"})
        self.assertEqual(resolve(url, {"/t/": (200, self.threads(media_type=19))}), {"problem": "UNSUPPORTED"})

    def test_pinterest(self):
        def pin(**data):
            return {"api": (200, {"resource_response": {"data": {"title": "Titolo", "pinner": {"username": "a"}, "domain": "Uploaded by user", **data}}}),
                    "PinResource": (200, {"resource_response": {"data": {"title": "Titolo", "pinner": {"username": "a"}, "domain": "Uploaded by user", **data}}})}
        url = "https://it.pinterest.com/pin/664281013778109217/"
        rows = {k: {"url": f"https://v1.pinimg.com/videos/{f}", "width": 1080, "height": 1920, "duration": 9000}
                for k, f in (("A", "720p/a_t2.mp4"), ("B", "720p/a.mp4"), ("C", "720p/a_t4.mp4"), ("D", "hls/a.m3u8"))}
        post = resolve(url, pin(videos={"video_list": rows}))
        self.assertEqual([c["url"].rsplit("/", 1)[1] for c in post["entries"][0]["choices"]], ["a.mp4", "a_t4.mp4", "a_t2.mp4"])
        self.assertEqual(post["entries"][0]["duration"], 9000)
        orig = {"orig": {"url": "https://i.pinimg.com/originals/a.jpg", "width": 2000, "height": 3000}, "474x": {"url": "https://i.pinimg.com/474x/a.jpg"}}
        post = resolve(url, pin(images=orig))
        self.assertEqual((post["entries"][0]["width"], post["entries"][0]["preview"]), (2000, "https://i.pinimg.com/474x/a.jpg"))
        self.assertEqual(resolve(url, pin(images=orig, is_eligible_for_image_download=False)), {"problem": "RIGHTS"})
        self.assertEqual(resolve(url, pin(images=orig, domain="youtube.com", embed={"src": "https://www.youtube.com/embed/x"})), {"problem": "UNSUPPORTED"})

    def test_imgur(self):
        media = [{"id": "aaaaaaa", "type": "image", "url": "https://i.imgur.com/aaaaaaa.png", "width": 5120, "height": 2560, "size": 99, "metadata": {}},
                 {"id": "bbbbbbb", "type": "video", "url": "https://i.imgur.com/bbbbbbb.mp4", "width": 480, "height": 854, "metadata": {"has_sound": False, "duration": 3.5}}]
        album = {"id": "j6Orj", "title": "", "description": "Testo", "media": media}
        post = resolve("https://imgur.com/a/j6Orj", {"/albums/": (200, album)})
        self.assertEqual((post["page"], post["caption"], [e["kind"] for e in post["entries"]]), ("https://imgur.com/a/j6Orj", "Testo", ["photo", "video"]))
        self.assertEqual((post["entries"][1]["duration"], post["entries"][1]["choices"][0]["silent"]), (3500, True))
        self.assertEqual(resolve("https://imgur.com/a/j6Orj", {"/albums/": (200, {**album, "is_mature": True})}), {"problem": "LOGIN"})
        many = {**album, "media": [{**media[0], "url": f"https://i.imgur.com/a{n}.png"} for n in range(160)]}
        post = resolve("https://imgur.com/a/j6Orj", {"/albums/": (200, many)})
        self.assertEqual((post["total"], len(post["entries"])), (160, 100))
        # Some missing albums answer with a page instead of JSON.
        for status, code in ((404, "GONE"), (403, "LOGIN"), (500, "SITE")):
            self.assertEqual(resolve("https://imgur.com/a/j6Orj", {"/albums/": (status, "<html>")}), {"problem": code})
        twice = {**album, "media": [media[0], media[0], {**media[0], "url": "https://i.imgur.com/b.png"}]}
        self.assertEqual(resolve("https://imgur.com/a/j6Orj", {"/albums/": (200, twice)})["total"], 2)
        post = resolve("https://imgur.com/gallery/aaaaaaa", {"/albums/": (404, "<html>"), "/media/": (200, {**album, "media": media[:1]})})
        self.assertEqual((post["page"], post["total"]), ("https://imgur.com/aaaaaaa", 1))

    def bluesky(self, kind, did="did:plc:z72i7hdynmk6r22z27h6tvur", server="https://a.us-east.host.bsky.network", labels=(),
                codecs="avc1.640028,mp4a.40.2"):
        """Network of one post, with the real rule about hosts."""
        view = {"images": {"images": [{"fullsize": "https://cdn.bsky.app/img/feed_fullsize/plain/a", "thumb": "https://cdn.bsky.app/img/feed_thumbnail/plain/a",
                                       "aspectRatio": {"width": 2000, "height": 1000}}]},
                "gallery": {"items": [{"$type": "app.bsky.embed.gallery#viewImage", "fullsize": f"https://cdn.bsky.app/img/feed_fullsize/plain/{n}",
                                       "thumbnail": f"https://cdn.bsky.app/img/feed_thumbnail/plain/{n}", "aspectRatio": {"width": 2000, "height": 1000}}
                                      for n in range(6)]},
                "video": {"playlist": "https://video.bsky.app/watch/a/playlist.m3u8", "cid": "bafv", "aspectRatio": {"width": 1920, "height": 1080}}}[kind]
        blob = {"ref": {"$link": "bafv"}, "size": 5000, "mimeType": "video/mp4"}
        post = {"author": {"did": did, "handle": "some.one", "labels": [{"val": v} for v in labels]}, "embed": {"$type": f"app.bsky.embed.{kind}#view", **view},
                "record": {"text": "Testo", "embed": {"images": [{"image": blob}]} if kind == "images" else
                                                      {"items": [{"image": {**blob, "ref": {"$link": f"baf{n}"}}} for n in range(6)]} if kind == "gallery" else {"video": blob}}}
        answers = {"getPostThread": {"thread": {"post": post}}, "plc.directory": {"service": [{"type": "AtprotoPersonalDataServer", "serviceEndpoint": server}]},
                   "playlist.m3u8": "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=9,RESOLUTION=1280x720,CODECS=\"" + codecs + "\"\n720p/video.m3u8\n",
                   "video.m3u8": "#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:4,\na.ts\n#EXT-X-ENDLIST\n"}

        def send(net, url, *_, **__):
            if riva_sites._host(url) not in net.hosts:
                raise riva_sites.Fail("UNSUPPORTED")
            body = next(v for k, v in answers.items() if k in url)
            return 200, {}, url, (body if isinstance(body, str) else json.dumps(body)).encode()
        with patch.object(riva_sites._Net, "send", send):
            return json.loads(riva_sites.resolve("https://bsky.app/profile/some.one/post/3l3vgf77uco2g", AGENT))

    def test_bluesky(self):
        """The uploaded file when it can be reached. Otherwise the smaller copy, and the app is told."""
        self.assertEqual(self.bluesky("gallery")["total"], 6)
        for kind, copy in (("images", "cdn.bsky.app"), ("gallery", "cdn.bsky.app"), ("video", "video.bsky.app")):
            entry = self.bluesky(kind)["entries"][0]
            self.assertIn("/img/feed_thumbnail/" if kind != "video" else "", entry["preview"])
            self.assertIn("a.us-east.host.bsky.network/xrpc/com.atproto.sync.getBlob?", entry["choices"][0]["url"])
            self.assertEqual((len(entry["choices"]), entry["choices"][0]["bytes"], bool(entry.get("reduced"))), (2, 5000, False))
            # A server of its own, and an identity that lives on its own domain.
            for other in ({"server": "https://pds.example"}, {"did": "did:web:some.example"}):
                entry = self.bluesky(kind, **other)["entries"][0]
                self.assertEqual([riva_sites._host(c["url"]) for c in entry["choices"]], [copy], other)
                self.assertTrue(entry["reduced"])
        self.assertEqual(self.bluesky("images", labels=["!no-unauthenticated"]), {"problem": "LOGIN"})
        # Both kinds of file say the same about the sound, or a limit on the size could not choose the smaller one.
        for codecs, silent in (("avc1.640028,mp4a.40.2", False), ("avc1.640028", True)):
            entry = self.bluesky("video", codecs=codecs)["entries"][0]
            self.assertEqual([c["silent"] for c in entry["choices"]], [silent] * 2, codecs)

    def test_twitch(self):
        def clip(**data):
            def rows(*sizes):
                return [{"quality": str(s), "frameRate": 60, "sourceURL": f"https://d1ndex63qxojbr.cloudfront.net/{s}.mp4"} for s in sizes]
            return {"gql": (200, json.dumps([{"data": {"clip": {"playbackAccessToken": {"signature": "s", "value": "{}"}, "title": "Titolo", "durationSeconds": 30,
                "broadcaster": {"displayName": "Some"}, "assets": [{"aspectRatio": 1.777778, "videoQualities": rows(720, 1080)}, {"aspectRatio": .5625, "videoQualities": rows(1920)}], **data}}}]))}
        post = resolve("https://www.twitch.tv/some/clip/FaintLightGullWholeWheat", clip())
        self.assertEqual((post["author"], post["caption"], post["entries"][0]["duration"]), ("Some", "Titolo", 30000))
        self.assertEqual([(c["width"], c["height"]) for c in post["entries"][0]["choices"]], [(1920, 1080), (1280, 720)])
        self.assertEqual(resolve("https://clips.twitch.tv/FaintLightGullWholeWheat", {"gql": (200, '[{"data": {"clip": null}}]')}), {"problem": "GONE"})

    def test_linkedin(self):
        url = "https://www.linkedin.com/posts/nasa_a-title-activity-7539091194685865985-aB_9?utm_source=share"
        card = ('<a aria-label="View organization page for NASA &amp; co"></a><p class="x" data-test-id="main-feed-activity-embed-card__commentary">'
                'One &amp; <a href="#">two</a><br>three</p>%s')
        rows = [{"src": f"https://dms.licdn.com/playlist/vid/A/mp4-{n}p-30fp-crf28/0/1?e=1&t=a", "type": "video/mp4", "data-bitrate": n * 1000} for n in (360, 720)]
        video = f'<video class="v" data-sources="{riva_sites.html.escape(json.dumps(rows))}" data-poster-url="https://media.licdn.com/p?e=1&amp;t=b" data-aspect-ratio="0.5625"></video>'
        post = resolve(url, {"embed/feed/update/urn:li:activity:7539091194685865985": (200, card % video)})
        self.assertEqual((post["page"], post["author"], post["caption"]),
                         ("https://www.linkedin.com/feed/update/urn:li:activity:7539091194685865985", "NASA & co", "One & two\nthree"))
        entry = post["entries"][0]
        self.assertEqual((entry["width"], entry["height"], entry["preview"]), (720, 1280, "https://media.licdn.com/p?e=1&t=b"))
        self.assertEqual([c["width"] for c in entry["choices"]], [720, 360])
        # Photos are copies for the page, so none of them passes for the upload. A "+2" stands for two that are not there.
        item = '<li data-test-id="feed-images-content__list-item"><img data-delayed-url="https://media.licdn.com/{}?e=1&amp;t=c" alt="">{}</li>'
        images = '<ul class="g" data-test-id="feed-images-content">' + item.format("a", "") + item.format("b", "<span> +2 </span>") + "</ul>"
        post = resolve(url, {"embed/feed": (200, card % images)})
        self.assertEqual([(len(e["choices"]), e.get("reduced", False)) for e in post["entries"]], [(1, True), (1, True), (0, False), (0, False)])
        self.assertEqual(post["entries"][0]["choices"][0]["url"], "https://media.licdn.com/a?e=1&t=c")
        for status, body, code in ((200, card % "", "UNSUPPORTED"), (200, "<html>", "SITE"), (404, "", "GONE"), (429, "", "WAIT"), (999, "", "SITE")):
            self.assertEqual(resolve(url, {"embed/feed": (status, body)}), {"problem": code})

    def test_tumblr(self):
        url = "https://nasa.tumblr.com/post/834726497019379712/a-slug"

        def image(name, whole=True):
            rows = [{"url": f"https://64.media.tumblr.com/{name}/s{n}/f.jpg", "width": n, "height": n} for n in (500, 1280)]
            return {"type": "image", "media": [rows[0], {**rows[1], "hasOriginalDimensions": True} if whole else rows[1]]}

        def state(**post):
            post = {"objectType": "post", "id": "834726497019379712", "summary": "Testo", "content": [image("b", False)], **post}
            return f'<script type="application/json" id="___INITIAL_STATE___">{json.dumps({"r": {"objects": [{"objectType": "post", "id": "1"}, post]}})}</script>'

        movie = {"type": "video", "provider": "tumblr", "url": "https://64.media.tumblr.com/a/file.mov", "duration": 22,
                 "media": {"url": "https://64.media.tumblr.com/a/s720/b.mov", "width": 1920, "height": 1080}, "poster": [{"url": "https://64.media.tumblr.com/p.jpg"}]}
        other = {"type": "video", "provider": "youtube", "url": "https://www.youtube.com/watch?v=BaW_jenozKc"}
        post = resolve(url, {"www.tumblr.com/nasa/834726497019379712": (200, state(trail=[{"content": [{"type": "text"}, image("a"), movie, other]}]))})
        self.assertEqual((post["page"], post["author"], post["caption"]), ("https://www.tumblr.com/nasa/834726497019379712", "nasa", "Testo"))
        first, video, last = post["entries"]
        self.assertEqual((first["choices"][0]["url"], first["reduced"], last["reduced"]), ("https://64.media.tumblr.com/a/s1280/f.jpg", False, True))
        self.assertEqual((video["width"], video["height"], video["reduced"], video["duration"]), (1280, 720, True, 22000))
        self.assertIn("/s720/", video["choices"][0]["url"])
        for body, code in ((state(isNsfw=True), "LOGIN"), (state(communityLabels={"hasCommunityLabel": True}), "LOGIN"), (state(content=[other]), "UNSUPPORTED"),
                           (state(id="2"), "SITE"), ("<html>", "SITE")):
            self.assertEqual(resolve(url, {"www.tumblr.com": (200, body)}), {"problem": code})
        # The short link gives the address of the blog, which is not opened.
        moved = {"headers": {"Location": "https://nasa.tumblr.com/post/834726497019379712/a-slug"}}
        self.assertEqual(resolve("https://tmblr.co/ZE5FbyjzhTn_8y00", {"tmblr.co": (301, moved), "www.tumblr.com/nasa": (200, state())})["id"], "834726497019379712")
        moved = {"headers": {"Location": "https://www.tumblr.com/login_required/nasa"}}
        self.assertEqual(resolve("https://tmblr.co/ZE5FbyjzhTn_8y00", {"tmblr.co": (302, moved)}), {"problem": "LOGIN"})

    def test_dailymotion(self):
        master = "#EXTM3U\n" + "".join(
            f'#EXT-X-STREAM-INF:BANDWIDTH={n}000,RESOLUTION={w}x{n},CODECS="avc1.64001f,mp4a.40.2"\nhttps://vod3.cf.dmcdn.net/sec(a)/v/{n}.m3u8#cell=cf3\n' for w, n in ((848, 480), (1280, 720)))
        parts = "#EXTM3U\n#EXT-X-TARGETDURATION:4\n%s#EXTINF:4,\na.ts\n#EXT-X-ENDLIST\n"

        def read(key="", **data):
            data = {"title": "Testo", "mode": "vod", "duration": 187, "owner": {"screenname": "Deadline", "username": "d"}, "thumbnails": {"480": "https://s1.dmcdn.net/v/a"},
                    "stream_formats": {"720": "mpegts"}, "qualities": {"auto": [{"type": "application/x-mpegURL", "url": "https://cdndirector.dailymotion.com/cdn/x5kesuj.m3u8?sec=a"}]}, **data}
            return resolve("https://dai.ly/x5kesuj", {"/player/metadata/video/x5kesuj": (200, data), "cdndirector": (200, master), "720.m3u8": (200, parts % key), "480.m3u8": (200, parts % "")})
        post = read()
        entry = post["entries"][0]
        self.assertEqual((post["page"], post["author"], entry["duration"], entry["reduced"]), ("https://www.dailymotion.com/video/x5kesuj", "Deadline", 187000, False))
        self.assertEqual([(c["url"], c["height"]) for c in entry["choices"]], [(f"https://vod3.cf.dmcdn.net/sec(a)/v/{n}.m3u8", n) for n in (720, 480)])
        self.assertTrue(read(stream_formats={"720": "mpegts", "1080": "mpegts"})["entries"][0]["reduced"])
        entry = read('#EXT-X-KEY:METHOD=AES-128,URI="k"\n')["entries"][0]
        self.assertEqual(([c["height"] for c in entry["choices"]], entry["reduced"]), ([480], True))
        for data, code in (({"private": True}, "PRIVATE"), ({"is_password_protected": True}, "PRIVATE"), ({"protected_delivery": True}, "RIGHTS"), ({"explicit": True}, "LOGIN"),
                           ({"mode": "live"}, "UNSUPPORTED"), ({"owner": {"username": "ArtistVEVO"}}, "RIGHTS"), ({"error": {"code": "DM007", "title": "x"}}, "RIGHTS"),
                           ({"error": {"code": "404", "message": "Can't find object video"}}, "GONE"), ({"error": {"code": "DM010", "title": "This video is private"}}, "PRIVATE")):
            self.assertEqual(read(**data), {"problem": code}, data)

    def test_snapchat(self):
        url = "https://www.snapchat.com/spotlight/W7_ExampleSpotlightabcdefghijklmnopqrstuvwxyz0123456789abcd"
        item = {"@type": "VideoObject", "contentUrl": "https://cf-st.sc-cdn.net/c/a.27.IRZXSOY", "thumbnailUrl": "https://cf-st.sc-cdn.net/p", "width": 540, "height": 960,
                "duration": "PT1M6S", "creator": {"alternateName": "someone"}, "description": "Testo"}
        body = "".join(f'<script type="application/ld+json">{json.dumps(i)}</script>' for i in ({"@type": "WebSite"}, item))
        post = resolve(url, {"/spotlight/": (200, body)})
        entry = post["entries"][0]
        self.assertEqual((post["page"], post["author"], entry["marked"], entry["duration"], entry["width"]), (url, "someone", True, 66000, 540))
        self.assertEqual(resolve(url, {"/spotlight/": (200, "<html>")}), {"problem": "SITE"})
        self.assertEqual(resolve(url, {"/spotlight/": (404, "")}), {"problem": "GONE"})

    def test_mastodon(self):
        url = "https://mas.to/@someone@mastodon.social/117746010667745733"

        def media(kind, name="a", **more):
            return {"type": kind, "url": f"https://media.mas.to/{name}", "preview_url": "https://media.mas.to/s", "meta": {"original": {"width": 2880, "height": 1200, "duration": 3.5}}, **more}

        def read(status=200, **item):
            item = {"visibility": "public", "account": {"username": "someone", "acct": "someone@mastodon.social"}, "content": "<p>One &amp; <b>two</b></p><p>three</p>",
                    "media_attachments": [media("image"), media("video", "b"), media("gifv", "c"), media("audio", "d"), media("unknown", "e")], **item}
            return resolve(url, {"https://mas.to/api/v1/statuses/117746010667745733": (status, item)})
        post = read()
        self.assertEqual((post["page"], post["author"], post["caption"]), ("https://mas.to/@someone/117746010667745733", "someone@mastodon.social", "One & two\nthree"))
        self.assertEqual([(e["kind"], len(e["choices"])) for e in post["entries"]], [("photo", 1), ("video", 1), ("video", 1), ("photo", 0)])
        self.assertEqual([e["choices"][0]["silent"] for e in post["entries"][1:3]], [False, True])
        self.assertEqual(read(visibility="private"), {"problem": "PRIVATE"})
        self.assertEqual(read(media_attachments=[]), {"problem": "UNSUPPORTED"})
        self.assertEqual(read(media_attachments=[], reblog={"media_attachments": [media("image")]})["total"], 1)
        self.assertEqual((read(404), read(401)), ({"problem": "GONE"}, {"problem": "LOGIN"}))

    def test_side_by_side(self):
        """The app reads more than one post at a time, and yt-dlp looks at the console of the whole process."""
        answers = {"id": "aaaaaaa", "media": [{"id": "aaaaaaa", "type": "image", "url": "https://i.imgur.com/aaaaaaa.png"}]}
        found, console = [], (sys.stdout, sys.stderr)
        with patch.object(riva_sites._Net, "send", lambda net, url, *_, **__: (200, {}, url, json.dumps(answers).encode())):
            threads = [threading.Thread(target=lambda: [found.append(json.loads(riva_sites.resolve("https://imgur.com/aaaaaaa", AGENT)).get("problem"))
                                                        for _ in range(25)]) for _ in range(4)]
            for thread in threads:
                thread.start()
            for thread in threads:
                thread.join()
        self.assertEqual(found, [None] * 100)
        self.assertEqual((sys.stdout, sys.stderr), console)

    def test_locked_playlist(self):
        """A playlist with a key is never offered, whatever the site calls it."""
        rows = {"A": {"url": "https://v1.pinimg.com/hls/a.m3u8", "width": 720, "height": 1280}}
        data = {"resource_response": {"data": {"domain": "Uploaded by user", "videos": {"video_list": rows}}}}
        parts = "#EXTM3U\n#EXT-X-TARGETDURATION:4\n%s#EXTINF:4,\na.ts\n%s"
        for key, end, code in (("", "#EXT-X-ENDLIST\n", None), ('#EXT-X-KEY:METHOD=AES-128,URI="k"\n', "#EXT-X-ENDLIST\n", "RIGHTS"), ("", "", "UNSUPPORTED")):
            post = resolve("https://www.pinterest.com/pin/664281013778109217/", {"a.m3u8": (200, parts % (key, end)), "Pin": (200, data)})
            self.assertEqual(post.get("problem"), code)
            if not code:
                self.assertEqual(post["entries"][0]["choices"][0]["mode"], "hls")
        # What is left when the best one is out of reach is still offered, but not as the best.
        rows["A"]["url"] = "https://v1.pinimg.com/hls/all.m3u8"
        both = "#EXTM3U\n" + "".join(f'#EXT-X-STREAM-INF:BANDWIDTH={w},RESOLUTION={w}x{2 * w},CODECS="avc1.64001f,mp4a.40.2"\n{n}.m3u8\n' for n, w in (("one", 720), ("two", 360)))
        for first in ((200, parts % ('#EXT-X-KEY:METHOD=AES-128,URI="k"\n', "#EXT-X-ENDLIST\n")), (404, "")):
            post = resolve("https://www.pinterest.com/pin/664281013778109217/",
                           {"all.m3u8": (200, both), "one.m3u8": first, "two.m3u8": (200, parts % ("", "#EXT-X-ENDLIST\n")), "Pin": (200, data)})["entries"][0]
            self.assertEqual(([c["width"] for c in post["choices"]], post["reduced"]), ([360], True))

    def test_words_of_yt_dlp(self):
        for text, code in (("This tweet is unavailable. Protected account", "PRIVATE"), ("NSFW tweet requires authentication", "LOGIN"), ("Tweet has been deleted", "GONE"),
                           ("This video is DRM protected", "RIGHTS"), ("Unable to parse", "SITE")):
            self.assertEqual(riva_sites._problem(Exception(text)), code, text)

    def test_no_text_leaves(self):
        with patch.object(riva_sites, "_read", side_effect=ValueError("https://secret.example/?token=1")):
            self.assertEqual(json.loads(riva_sites.resolve("https://x.com/a/status/20", AGENT)), {"problem": "SITE"})

    def test_no_youtube(self):
        self.assertFalse([m for m in sys.modules if m.startswith("yt_dlp.extractor.") and re.search("youtube|generic", m)])


class Update(unittest.TestCase):
    """load runs once per process, so every case has its own."""
    PACKAGE = Path(importlib.util.find_spec("yt_dlp").origin).parent

    def load(self, change=None, whole=True):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "yt_dlp-2027.1.5.zip"
            with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as out:
                for file in self.PACKAGE.rglob("*.py"):
                    name = "yt_dlp/" + file.relative_to(self.PACKAGE).as_posix()
                    text = file.read_text(encoding="utf-8")
                    if name == "yt_dlp/version.py":
                        text = re.sub(r"__version__ = '[^']+'", "__version__ = '2027.01.05'", text)
                    out.writestr(name, change(name, text) if change else text)
            if not whole:
                path.write_bytes(path.read_bytes()[:5000])
            code = ("import sys, json; sys.path[:0] = json.loads(sys.argv[1]); import riva_sites; got = riva_sites.load(sys.argv[2]); "
                    "import riva_formats, yt_dlp; from yt_dlp.version import __version__ as v; "
                    "print(json.dumps([got, v, sys.argv[2] in sys.path, yt_dlp.__file__.startswith(sys.argv[2])]))")
            done = subprocess.run([sys.executable, "-B", "-X", "utf8", "-S", "-E", "-c", code, json.dumps([str(SOURCE), str(self.PACKAGE.parent)]), str(path)],
                                  capture_output=True, text=True, timeout=120)
            self.assertEqual(done.returncode, 0, done.stderr[-600:])
            return json.loads(done.stdout)

    def test_same_version_as_the_app(self):
        pinned = re.match(r"yt-dlp==(\S+)", (ROOT / "app/src/main/requirements.txt").read_text(encoding="utf-8"))[1]
        core = (ROOT / "app/src/main/java/io/github/hoffo1987/riva/Core.java").read_text(encoding="utf-8")
        self.assertIn(f'BUNDLED = "{pinned}"', core)

    def test_good(self):
        self.assertEqual(self.load(), ["2027.01.05", "2027.01.05", True, True])

    def test_broken(self):
        from yt_dlp.version import __version__ as bundled
        back = ["", bundled, False, False]
        self.assertEqual(self.load(whole=False), back)
        self.assertEqual(self.load(lambda name, text: "raise SystemError" if name == "yt_dlp/YoutubeDL.py" else text), back)
        # The contract of riva_formats.py: the private method it calls could be renamed at any time.
        self.assertEqual(self.load(lambda name, text: text.replace("_extract_product_media", "_renamed")), back)
        self.assertEqual(self.load(lambda name, text: text.replace("_extract_status", "_renamed")), back)
        self.assertEqual(self.load(lambda name, text: text.replace("class DailymotionIE", "class Renamed")), back)


if __name__ == "__main__":
    unittest.main()
