"""Offline test for the pinned yt-dlp Instagram parser and its order of preference."""
from pathlib import Path
import json
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "app/src/main/python"))
import riva_formats


class Formats(unittest.TestCase):
    def setUp(self):
        self.payload = {
            "code": "Cvk_-eXObCN", "pk": "3162934208460599437",
            "original": True, "has_audio": True,
            "video_versions": [
                {"url": "https://example.invalid/a.mp4", "width": 720, "height": 1280, "fps": 30, "tbr": 1500},
                {"url": "https://example.invalid/b.mp4", "width": 1080, "height": 1920, "fps": 30, "tbr": 2500},
                {"url": "https://example.invalid/c.mp4", "width": 1080, "height": 1920, "fps": 60, "tbr": 1800},
                {"url": "https://example.invalid/d.mp4", "width": 1080, "height": 1920, "fps": 60, "tbr": 3200},
            ],
        }

    def rank(self):
        with patch.object(riva_formats._Offline, "urlopen", side_effect=AssertionError("network")) as network:
            result = json.loads(riva_formats.rank(json.dumps(self.payload)))
            network.assert_not_called()
            return result

    def test_quality(self):
        self.assertEqual(self.rank(), [3, 2, 1, 0])

    def test_large_ladder(self):
        rows = self.payload["video_versions"]
        for n in range(10):
            rows.append({"url": f"https://example.invalid/{n}.mp4", "width": 720, "height": 1280})
        rows.append({"url":"https://example.invalid/full.mp4", "width":2160, "height":3840})
        order = self.rank()
        self.assertEqual(order[0], 14)
        self.assertEqual(sorted(order), list(range(15)))

    def test_id(self):
        self.payload["code"] = "Other"
        self.assertEqual(self.rank(), [])

    def test_audio(self):
        for key in ["original", "has_audio"]:
            for value in [False, None, "true", 1]:
                self.payload[key] = value
                self.assertEqual(self.rank(), [])
            self.payload[key] = True

    def test_bounds(self):
        self.payload["video_versions"] *= 9
        self.assertEqual(self.rank(), [])
        self.payload["video_versions"] = []
        self.assertEqual(self.rank(), [])


if __name__ == "__main__":
    unittest.main()
