"""Offline checks on what goes out with a release: licences, store texts, version numbers."""
from pathlib import Path
import json
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
STORE = ROOT / "fastlane/metadata/android"
LOCALES = ("en-US", "it-IT")


def text(path):
    return (ROOT / path).read_text(encoding="utf-8")


def properties():
    return dict(line.split("=", 1) for line in text("gradle.properties").splitlines()
                if "=" in line and not line.startswith("#"))


class Publishing(unittest.TestCase):
    def setUp(self):
        self.licences = json.loads((ASSETS / "licenses/index.json").read_text(encoding="utf-8"))

    def version(self, name):
        return next(row["version"] for row in self.licences if row["name"] == name)

    def test_licences(self):
        for row in self.licences:
            self.assertEqual(set(row), {"name", "version", "licence", "file", "url"})
            self.assertTrue(all(row.values()), row)
            self.assertTrue(row["url"].startswith("https://"), row)
            self.assertGreater((ASSETS / row["file"]).stat().st_size, 500, row)
        listed = {row["file"] for row in self.licences}
        for file in (ASSETS / "licenses").glob("*.txt"):
            self.assertIn(f"licenses/{file.name}", listed)

    def test_versions(self):
        """The list shown in the app follows what the build really takes."""
        build = text("app/build.gradle")
        self.assertEqual(self.version("Riva"), properties()["rivaVersionName"])
        java = "app/src/main/java/io/github/hoffo1987/riva/"
        self.assertIn(f'"Riva/{self.version("Riva")} (', text(java + "PublicPost.java"))
        bundled = re.search(r'BUNDLED = "([^"]+)"', text(java + "Core.java"))
        if bundled:
            self.assertEqual(bundled[1], self.version("yt-dlp"))
        self.assertIn(f"yt-dlp=={self.version('yt-dlp')} ", text("app/src/main/requirements.txt"))
        self.assertIn(f"media3-exoplayer:{self.version('AndroidX Media3')}'", build)
        self.assertIn(f"recyclerview:{self.version('AndroidX RecyclerView')}'", build)
        self.assertRegex(text("build.gradle"), rf"com\.chaquo\.python['\"].*{re.escape(self.version('Chaquopy'))}")

    def test_shortcuts(self):
        """Gradle does not rewrite the package inside res/xml: a wrong one opens nothing."""
        targets = re.findall(r'targetPackage="([^"]+)"', text("app/src/main/res/xml/shortcuts.xml"))
        self.assertEqual(targets, [properties()["rivaApplicationId"]] * 3)

    def test_store(self):
        code = int(properties()["rivaVersionCode"]) * 10
        limits = {"title.txt": 30, "short_description.txt": 80, "full_description.txt": 4000}
        limits.update({f"changelogs/{code + abi}.txt": 500 for abi in range(3)})
        for locale in LOCALES:
            for name, limit in limits.items():
                body = (STORE / locale / name).read_text(encoding="utf-8").strip()
                self.assertTrue(0 < len(body) <= limit, f"{locale}/{name}: {len(body)}")
            self.assertTrue((STORE / locale / "images/icon.png").is_file())

    def test_sites(self):
        """Every site the app reads is named to people, and no marker is left behind."""
        registry = text("app/src/main/java/io/github/hoffo1987/riva/Sites.java")
        sites = re.findall(r'new\s+(?:Site|Rule)\(\s*"([^"]+)"\s*,\s*"https:', registry)
        if not sites:
            self.skipTest("Sites.java has no sites yet")
        pages = ["README.md", "docs/README.it.md"] + [f"fastlane/metadata/android/{l}/full_description.txt" for l in LOCALES]
        for page in pages:
            body = text(page)
            self.assertFalse("[[SITES]]" in body, f"{page}: write {', '.join(sites)} in place of [[SITES]]")
            for site in sites:
                self.assertTrue(re.search(rf"(?<!\w){re.escape(site)}(?!\w)", body), f"{page} does not name {site}")


if __name__ == "__main__":
    unittest.main()
