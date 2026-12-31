# Contributing

Bug reports, translations and changes are welcome, in English or Italian.

## Report a problem

Open an [issue](https://github.com/hoffo1987/Riva/issues) with the version of Riva, the version of Android, the phone, the site and what Riva said. If a public post fails, its link helps. Leave out private posts, cookies and media addresses copied from a log. Security problems go through [SECURITY.md](SECURITY.md).

## What a change has to respect

- Public posts only. The one exception is an Instagram story: the sign-in that the person made in Riva's browser, used with their consent, a few requests at a time, and sent only to Instagram. What a person sees signed in inside the browser is saved only with their tap. No automated sign-in, no way around private accounts, rate limits, rights notices or protected streams.
- YouTube stays out, also through yt-dlp.
- Nothing goes to the network before the person shares a link or taps.
- The person picks from a carousel, and the original position stays in the file name.
- A file is published in `Download/Riva` only after it has been checked, with its original bytes.
- No trackers, no advertising, no server in between, no new permission without a reason that fits in one line of the README.
- Nothing that identifies a person or a post goes to the log: no signed addresses, cookies or clipboard text.

## How the code is organised

Java 11, Android views made in code, no AppCompat, no Compose, no Kotlin. Everything is in `app/src/main/java/io/github/hoffo1987/riva`.

| Part | Where |
| --- | --- |
| Queue, background work, notifications | `Engine`, `EngineJob`, `EngineService`, `Download`, `Request` |
| Reading a post | `Links`, `PublicPost`, `InstagramLookup`, `InstagramPost`, `TikTokPost`, `Sites`, `app/src/main/python` |
| Choosing the version | `ImageQuality`, `VideoQuality`, `OriginalPicture`, `SilentVideo`, `YtFormats` |
| Writing and checking files | `MediaStoreIO`, `Sequence`, `Vp9Output` |
| Memory | `Store`, the `riva` preferences |
| Words | `res/values` in English and `res/values-it` in Italian, same keys |

Keep the style of the file you are in. Comments say why, not what. Every text a person can read is a resource in both languages: short, plain, without exclamation marks.

A new library needs a good reason, a free licence and its entry in `app/src/main/assets/licenses/index.json`, with the text next to it.

## Before a pull request

```
./gradlew :app:assembleDebug
pwsh tests/run.ps1 -JsonJar path/to/json-20250517.jar -Full
```

The [README](README.md#build) says what you need. A new test only has to be in `tests`: `Test*.java` with a `main` method, `*.cjs`, or `test_*.py`. Tests use invented data and never the network. If you add a site, name it in both readme files and in both store descriptions: a test checks.

Say in the pull request what you tried on a phone and on which Android version, and whether an AI tool wrote part of the code. Some stores ask, and an honest answer is enough here.

By sending a change you agree that it is published under the licence of the project, GPL-3.0-or-later, and you confirm that you may do so.
