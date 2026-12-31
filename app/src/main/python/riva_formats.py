"""Offline format extraction for pre-validated, original-sound Instagram clips."""
import json
import os

os.environ["YTDLP_NO_PLUGINS"] = "1"

from yt_dlp import YoutubeDL
from yt_dlp.extractor.instagram import InstagramIE
from yt_dlp.version import __version__


class _Offline(YoutubeDL):
    def urlopen(self, *args, **kwargs):
        raise RuntimeError("The Android worker owns network access")

    def to_screen(self, *args, **kwargs):
        pass

    def to_stderr(self, *args, **kwargs):
        pass


def rank(payload):
    """Return original array positions only. Never return, resolve or request an address."""
    data = json.loads(payload)
    if data.get("original") is not True or data.get("has_audio") is not True:
        return "[]"
    rows = data.get("video_versions", [])
    if not 1 <= len(rows) <= 32:
        return "[]"
    indices = {row["url"]: i for i, row in enumerate(rows)}
    # Enable only the Instagram product parser. Metadata never contains a
    # manifest, credentials, command line, arbitrary options or an input page.
    product = {"pk": data["pk"], "video_versions": rows, "has_audio": True}
    with _Offline({"quiet": True, "no_warnings": True, "skip_download": True,
                   "cachedir": False, "simulate": True, "noplaylist": True,
                   "check_formats": False, "format_sort": ["res", "fps", "br"],
                   "format_sort_force": True}, auto_init=False) as app:
        info = InstagramIE(app)._extract_product_media(product)
        if info.get("id") != data["code"] or not info.get("formats"):
            return "[]"
        for fmt in info["formats"]:
            idx = indices.get(fmt.get("url"))
            if idx is None:
                return "[]"
            probe = rows[idx]
            for field in ("fps", "tbr"):
                value = probe.get(field)
                if isinstance(value, (int, float)) and value > 0:
                    fmt[field] = value
        app.sort_formats(info)
        selected = []
        for fmt in reversed(info["formats"]):
            if fmt.get("has_drm") or fmt.get("acodec") == "none" or fmt.get("vcodec") == "none":
                continue
            idx = indices.get(fmt.get("url"))
            if idx is not None and idx not in selected:
                selected.append(idx)
        return json.dumps(selected)

