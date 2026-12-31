# Riva

Riva is an Android app that saves photos and videos from public posts. Share a post to it from any app, and the files land in `Download/Riva` on your phone. Riva has no account of its own, no advertising, no tracker and no server of ours in between: the phone talks to the site of the post.

[Leggi in italiano](docs/README.it.md) · [Privacy](PRIVACY.md) · [Changes](CHANGELOG.md) · [Releases](https://github.com/hoffo1987/Riva/releases)

| Home | Archive | Share | Viewer | Dark theme |
| --- | --- | --- | --- | --- |
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_home.jpg" width="160" alt="Home, with the bay and a field for a link"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_archive.jpg" width="160" alt="Archive of saved photos and videos"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3_share.jpg" width="160" alt="Riva open over the app a post was shared from"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4_viewer.jpg" width="160" alt="A saved photo in the viewer"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5_dark.jpg" width="160" alt="Home in the dark theme"> |

Riva is an independent project. It is not affiliated with, endorsed by or sponsored by Instagram, TikTok or any other site named here. The names only say which links it reads.

## What it does

- **Save by sharing.** Tap Share on a post and choose Riva. The download starts and you stay in the app you came from. Pasting a link works too, and so does a text with several links: they all go in the queue.
- **Pick from carousels.** Choose the photos and videos you want. Each file name keeps the original position in the post, even when you take only some of them.
- **See all the stories of a profile.** Share one story and Riva shows everything that profile has online, with the shared one already chosen.
- **Keep going in the background.** You can leave the app or turn the screen off. The queue goes on by itself when the connection returns and after a restart of the phone. If a site asks to slow down, Riva waits and tries again. A notification is optional.
- **Take the best public version.** Riva compares the versions a site offers to everyone, reads the real size, frame rate and bitrate where it can, and keeps the original bytes. It has no resolution limit of its own, does not enlarge anything and does not recompress. If you prefer smaller videos, choose 1080p or 720p in Settings.
- **Keep only the sound.** From a saved video, Riva writes the same audio to an `.m4a` file. Where a site lends music to posts, only when it says that the sound is the author's.
- **Find things again.** The archive searches by author, caption, name and site, opens files full screen, shares them and deletes them. It shows how much space each site takes and which files are the largest.
- **Do not lose the archive.** Save a copy of authors, captions, links and favorites in a readable file, and restore it on another phone.
- **Your way.** Only on Wi-Fi, a folder for each author, a quick settings tile and shortcuts on the icon.
- **Import your own files.** Share a photo or a video to Riva to keep an identical copy in the same archive.
- **English and Italian**, light and dark theme, TalkBack, large text and reduced motion.

## Where it works

Riva reads public posts on Instagram and TikTok with its own code: photos, videos, reels and carousels. It also reads public posts on the sites below, on the phone, partly with [yt-dlp](https://github.com/yt-dlp/yt-dlp) and partly with its own code.

Facebook, X, Threads, Pinterest, Bluesky, Twitch, Imgur, LinkedIn, Tumblr, Dailymotion, Snapchat, Mastodon

From Facebook only videos and reels, from Twitch only clips, from Snapchat only Spotlight. Mastodon has thousands of servers: Riva reads mastodon.social, mstdn.social, mas.to, mastodon.uno, sociale.network, techhub.social and mstdn.jp.

YouTube is left out on purpose, and will stay out.

## What to expect

- Riva reads posts that anyone can open without signing in. It never asks for a password, and does not get around private accounts, rate limits or protected streams.
- Sites change without notice. A kind of link that works today can stop working until Riva or yt-dlp is updated. You can update yt-dlp, which reads X, Pinterest, Bluesky, Twitch, Imgur and Dailymotion, from the settings, only when you ask for it. For the other sites the fix comes with a new version of Riva.
- The best public version is not always the file the author uploaded. Some sites show less to people who are not signed in.
- Where a site marks music as licensed from its catalogue, Riva leaves the music out. If the site offers a separate video track, it saves that one and adds `_senza_audio`, "without audio", to the name. Otherwise it says why it stopped.
- Instagram shows stories only to people who are signed in, so no app can read them without an account. Sign in once in Riva's browser, say yes when it asks, and share the story of a public profile: Riva shows everything that profile has online, with the one you shared already chosen, and you add the others you want. Any other story on your screen can be saved from the browser, with a tap. The sign-in stays on the phone and goes only to Instagram.
- Riva has a small browser for pages it cannot read by itself. It opens only when you choose it. There you can save, with a tap, what your own account shows you, and what you do is between you and the site.

Save only what is yours or what you may keep. The terms of a site or the rights of an author can forbid a copy even when the post is public.

## Install

Riva needs Android 10 or later on a 64 bit device. Get the APK from [Releases](https://github.com/hoffo1987/Riva/releases):

| File | For |
| --- | --- |
| `Riva-3.1.0-arm64-v8a.apk` | almost every phone and tablet |
| `Riva-3.1.0-x86_64.apk` | emulators and devices with an Intel or AMD processor |
| `Riva-3.1.0-universal.apk` | both, if you are not sure. It is larger |

Android asks once for permission to install apps from your browser or file manager. To be told about new versions, add `https://github.com/hoffo1987/Riva` to [Obtainium](https://github.com/ImranR98/Obtainium): Riva does not look for updates of itself, unless you tap its version in Settings, under Help.

A new version installs over the old one and keeps your settings. You can move from one of the three files to another with any later release.

### Check the file

Every release is signed with the same key. The SHA-256 fingerprint of the certificate is:

```
f4adcd07f6ff4462336bc7396aa36a0450daeba85ea4e7a9cb86247e7b7696a0
```

With the Android SDK Build Tools:

```
apksigner verify --print-certs Riva-3.1.0-arm64-v8a.apk
```

`SHA256SUMS`, next to the APK files, has the checksum of each one. On Linux and macOS run `sha256sum --check --ignore-missing SHA256SUMS`, on Windows `Get-FileHash Riva-3.1.0-arm64-v8a.apk`.

## Permissions

Riva does not ask for your gallery, contacts, location, microphone or camera. Android asks you only about notifications.

| Permission | Why |
| --- | --- |
| Internet (`INTERNET`) | to read the post and download its files |
| Network state (`ACCESS_NETWORK_STATE`) | to wait for a connection and resume when it returns |
| Notifications (`POST_NOTIFICATIONS`) | to show progress and tell you when a download ends. You can say no, downloads work the same |
| User-initiated jobs (`RUN_USER_INITIATED_JOBS`) | to finish a download you started after you leave the app, on Android 14 and later |
| Foreground service (`FOREGROUND_SERVICE`) | the same thing, on Android 10 to 13 |
| Start with the phone (`RECEIVE_BOOT_COMPLETED`) | to finish a queue that a restart interrupted. It is off when nothing is waiting |
| Keep awake (`WAKE_LOCK`) | so the phone does not fall asleep in the middle of a file |

The package also lists `io.github.hoffo1987.riva.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`: a library adds it so that other apps cannot send messages to Riva. It gives access to nothing.

What stays on the phone and what goes to each site is in [PRIVACY.md](PRIVACY.md).

## Build

You need JDK 17 or 21, the Android SDK with platform 36 and Build Tools 36.0.0, and Python 3.12. Set `JAVA_HOME` and `ANDROID_HOME`. If `python` is not version 3.12, set `RIVA_PYTHON` to the right one. The first build downloads Gradle, the libraries and yt-dlp, whose version and checksum are fixed in `app/src/main/requirements.txt`.

```
./gradlew :app:assembleDebug
```

The APK is `app/build/outputs/apk/debug/app-debug.apk`. It is signed with a debug key, so it cannot update a released copy. Add `-PrivaAbi=arm64-v8a` or `-PrivaAbi=x86_64` for one processor. On Windows, `.\build.ps1` builds and also checks the package. With a signing key in the environment it makes the release files.

## Tests

```
pwsh tests/run.ps1 -JsonJar path/to/json-20250517.jar
```

It runs the Java, JavaScript and Python tests on the computer, without a phone or a network. It needs Node.js too. `powershell -File tests\run.ps1` works on Windows without PowerShell 7. The [org.json jar](https://repo1.maven.org/maven2/org/json/json/20250517/json-20250517.jar) is only for these tests: without it, those that read JSON are skipped.

[CONTRIBUTING.md](CONTRIBUTING.md) explains how the code is organised and what a change needs. For a security problem see [SECURITY.md](SECURITY.md).

## Licence

Riva is free software under the [GNU General Public License](LICENSE), version 3 or later. `SPDX-License-Identifier: GPL-3.0-or-later`

It ships Python, yt-dlp, Chaquopy, AndroidX Media3 and other free software. The list is in [NOTICE](NOTICE), and the texts are inside the app too. [Hazel](https://github.com/SibtainOcn/Hazel) was a reference for how to organise the features. Riva does not contain its code.

Riva is written with AI tools, under the direction of its maintainer.
