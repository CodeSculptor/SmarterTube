# SmarterTube

**SmartTube's YouTube engine with a native touch interface for Android phones and tablets, a companion to [SmartTube](https://github.com/yuliskov/SmartTube) on your TV.**

**Website: [codesculptor.com/apps/smartertube](https://codesculptor.com/apps/smartertube/)**, the place to start. GitHub is for downloads, code and issues.

<table align="center">
  <tr>
    <td align="center" width="250"><img src="images/phone_browse.png" width="230" alt="Home feed with Recommended, Shorts and Continue watching rows"/></td>
    <td align="center" width="250"><img src="images/phone_player_portrait.png" width="230" alt="Portrait player with Modern controls, chapter and SponsorBlock marks, and the Chapters strip above up-next"/></td>
    <td align="center" width="250"><img src="images/phone_channel.png" width="230" alt="Channel page with tabs and Latest / Popular / Oldest sort chips"/></td>
  </tr>
  <tr>
    <td align="center"><sub><b>Home</b>: your recommendations, Shorts and Continue watching</sub></td>
    <td align="center"><sub><b>Player</b>: chapters and up-next under the video</sub></td>
    <td align="center"><sub><b>Channels</b>: tabs, sorting and Subscribe</sub></td>
  </tr>
</table>

## Features

- **Built for touch**: portrait home, search with voice input, channel pages, Shorts and a phone-style player with swipe gestures.
- **Offline saving**: keep a video on your phone at up to 1080p, or as audio only (Android 5+).
- **Play on TV**: send what you're watching to SmartTube on a TV on the same Wi-Fi.
- **SponsorBlock, Return YouTube Dislike and DeArrow**, from the SmartTube engine.
- **Background play, picture-in-picture and a mini-player.**
- **Seek previews and chapters** on the seek bar.
- **Your account**: subscriptions, history, playlists and opt-in upload notifications.

## Install

**[Download the latest APK](https://github.com/CodeSculptor/SmarterTube/releases/latest)** (most phones want `arm64-v8a`; [which one?](#download))

Or get automatic updates with **[Obtainium](#auto-updates-via-obtainium)** or SmarterTube's own **[F-Droid repo](#install-via-f-droid-self-hosted-repo)**.

Needs a touchscreen Android phone or tablet, Android 4.2 or newer. For a TV, use [SmartTube](https://github.com/yuliskov/SmartTube).

## FAQ

**Is it safe?**
It's open source (MIT), and each APK on the [Releases page](https://github.com/CodeSculptor/SmarterTube/releases) has a SHA-256 digest you can [check](#verifying-your-download). You sign in on Google's own page with a device code, not inside the app. Anonymous stats and crash reports are off unless you say yes ([privacy policy](PRIVACY.md)). It is an independent, unofficial project with no affiliation to Google or YouTube, and comes with no guarantees.

**Do I need root or Google Play Services?**
No, neither.

**How is it different from SmartTube?**
SmartTube is made for Android TV and set-top boxes, driven by a remote. SmarterTube puts a touch interface for phones and tablets on the same YouTube engine. It is a separate app, so you can have both installed.

**How do I update?**
The app tells you when a new release is out. On Android 7.1 or newer it downloads the APK and opens Android's installer for you to confirm; on older versions it opens the download link. Obtainium or the F-Droid repo can handle updates for you instead.

More questions? See the [SmarterTube page](https://codesculptor.com/apps/smartertube/).

---

## More screenshots

<table align="center">
  <tr>
    <td align="center" width="250"><img src="images/phone_search.png" width="230" alt="Search results grid with the voice search button"/></td>
    <td align="center" width="250"><img src="images/phone_shorts.png" width="230" alt="Full-screen Shorts player"/></td>
    <td align="center" width="250"><img src="images/phone_settings.png" width="230" alt="Settings with the Player style picker open"/></td>
  </tr>
  <tr>
    <td align="center"><sub><b>Search</b>, by typing or by voice</sub></td>
    <td align="center"><sub><b>Shorts</b>: swipe up and down between them</sub></td>
    <td align="center"><sub><b>Player style</b>: Modern, Classic or Tap to pause</sub></td>
  </tr>
</table>

<p align="center">
  <img src="images/phone_player.png" width="780" alt="Landscape player dragging the seek bar: preview frame with chapter title, SponsorBlock segment and chapter marks"/>
  <br/>
  <sub><b>Landscape</b>: drag the seek bar for a preview frame and the chapter name</sub>
</p>

---

## Download

[**GitHub Releases →**](https://github.com/CodeSculptor/SmarterTube/releases)

Pick the APK for your device:

| ABI | Who needs it |
|---|---|
| `arm64-v8a` | Most Android phones made after 2016 |
| `armeabi-v7a` | Older 32-bit devices |
| `x86` | Emulators |
| `universal` | Everything — larger file |

SmarterTube installs as `com.codesculptor.smartertube` and is **co-installable** with the upstream SmartTube TV build (`app.smarttube`). They do not conflict.

> **Upgrading from a build before this rename?** Versions up to `v0.4.2-beta.8` shipped under the old package `app.smarttube.mobile`. The new id is a separate app, so it installs *alongside* the old one rather than upgrading it — uninstall the old SmarterTube after installing this one. Settings and signed-in accounts do not carry over and need to be set up again (one-time).

### Auto-updates via Obtainium

SmarterTube is not on any app store. [Obtainium](https://github.com/ImranR98/Obtainium) installs and auto-updates apps straight from their GitHub Releases — no store and no central repository involved:

1. Install Obtainium (itself sideloaded from its own GitHub Releases).
2. **Add App** → paste `https://github.com/CodeSculptor/SmarterTube`.
3. Obtainium tracks each new release automatically; choose the `arm64-v8a` asset (or `universal`) when prompted.

This is the easiest way to stay current.

### Install via F-Droid (self-hosted repo)

SmarterTube runs its **own** F-Droid repository — the same APKs as GitHub Releases, signed with the same key, so installs upgrade in place. It is a self-hosted repo (not the official F-Droid index): you add it once in the F-Droid client and get auto-updates.

1. Install [F-Droid](https://f-droid.org/) (or a compatible client such as Droid-ify).
2. **Settings → Repositories → Add** this URL (fingerprint included so the client verifies it):

   ```
   https://codesculptor.github.io/SmarterTube/fdroid/repo?fingerprint=C7AE86B0A3291B5D7396411BE185C60B298C9D25012172DDFC859B25B540A46B
   ```

3. Refresh, search for **SmarterTube**, and install. Updates then arrive through F-Droid automatically.

> The repo serves SmarterTube's own builds only; it is not affiliated with the official F-Droid repository or with upstream SmartTube.

Official builds are published only on this GitHub Releases page (and the SmarterTube F-Droid repo above) unless another source is explicitly linked here.

### Verifying your download

Release APKs are named `SmarterTube-<version>-st<base>-<arch>.apk` (e.g. `SmarterTube-v1.0.4-st33.01-arm64-v8a.apk`).

Every APK on the Releases page carries a **SHA-256 digest**, shown by GitHub next to the asset. After downloading, compare it against the file on your device:

```bash
# Linux/macOS
sha256sum SmarterTube-*.apk
# Windows (PowerShell)
Get-FileHash SmarterTube-*.apk -Algorithm SHA256
```

If the hash matches the one GitHub shows for that asset, the file is intact.

---

## What works

### Phone UI (this fork adds)

**Browsing**
- Portrait home screen with drawer navigation (Notifications, Home, Shorts, Kids, Sports, LIVE, Gaming, News, Music, Channels, Subscriptions, History, Playlists, My videos, Settings)
- Search with suggestions, a results grid and voice search
- Channel pages: avatar and subscriber count, Subscribe / Unsubscribe and notification bell, Videos / Shorts / Live / Playlists tabs, Latest / Popular / Oldest sort, search inside the channel, 9:16 Shorts cards and playlist cards with a video count
- Thumbnails show the video length and a red watched-progress bar
- Long-press a video for the SmartTube video menu (Home, search, channels and the up-next list)

**Player**
- Player style (Settings > Player style): **Modern** phone-style controls (default for new installs), **Tap to pause** (tap plays/pauses, double tap seeks), or **Classic** SmartTube control rows
- Modern seek bar: preview frames while dragging, SponsorBlock segments and chapter marks on the bar, and the current chapter next to the time
- Chapters strip at the top of the up-next list (portrait panel and landscape "More videos"); tap a chapter to jump to it
- Swipe gestures in the landscape player: up/down on the right for volume, on the left for brightness, down in the middle to leave full screen (Settings > Swipe gestures)
- Portrait player: video on top, with channel row, like/dislike, up-next list, in-panel comments and a bottom bar with Save to playlist
- Rotate for full-screen landscape playback, or use the full-screen button
- Settings sheets (speed, quality, captions…) open as a bottom sheet over the video
- Shorts player: swipe up/down for the next Short, tap to pause, side rail with like/dislike/comments/channel, seek bar; fitted with side bars on tablets and foldables
- Picture-in-picture pop-up, and background audio with lock-screen media controls

**Account & notifications**
- Sign in / sign out with the OAuth device-code flow in an in-app browser tab. Switch between accounts with one tap on the toolbar avatar (long-press to manage accounts), or from Settings
- New-upload notifications from your subscriptions (opt-in; you're asked once after signing in), and a Notifications tab listing those uploads

**Settings & app**
- Settings built for touch: pickers in bottom sheets, sliders for numeric values, and long checkbox screens folded into sections
- Phone-only settings at the top: Theme, Player style, Swipe gestures, Upload notifications, Anonymous stats
- Update notice on launch when a new release is out, and a short "What's new" after you update
- Opt-in anonymous usage stats and crash reports (off unless you say yes; see [PRIVACY.md](PRIVACY.md)). The totals are public: [smartertube-stats.codesculptor.workers.dev](https://smartertube-stats.codesculptor.workers.dev/)
- Tablet layouts in portrait and landscape (more grid columns, Shorts fitted to the screen)
- Offline saving: Modern player, settings gear > Save offline, at 1080p, 720p (default), 480p, 360p or audio only; saved videos are in the side menu (Android 5+, not live streams)
- Play on TV: Modern player, settings gear > Play on TV sends the video to SmartTube on a TV on the same Wi-Fi (the TV needs its Remote control set up: turn on "Show in YouTube cast list (DIAL)" or pair with the TV code)

### Built on the SmartTube engine, so you also get
- SponsorBlock (skip or mark sponsor segments, per-channel exclusions)
- Return YouTube Dislike
- DeArrow
- Background play and picture-in-picture
- Voice search
- Adjustable playback speed
- Up to 8K / 60fps / HDR
- Remote control: link the YouTube app on another device to SmarterTube. It is hidden by default: turn on Settings > Show Remote control first, then use Settings > Remote control
- No Google Play Services required

---

## Known limitations & risks

A few realities are worth knowing before you install.

The core flows (Home, Search, channels, playback, Shorts, Settings, sign-in) work and have been checked on phones in portrait and landscape and on tablets. The [feature matrix](docs/FEATURE_MATRIX.md) lists each feature's status: a few are marked "Partially works", and some rows are carried over from earlier releases rather than re-tested for each one.

- **Some upstream options live only in Settings.** The phone UI covers the core journey (Home, Search, channels, playback, Shorts, sign-in); a few SmartTube options have no button of their own and are only in the Settings screens.
- **Upstream / YouTube breakage** — YouTube changes its private APIs without warning, which can break playback at any time. Fixes depend on upstream SmartTube's cadence, then a re-merge here.
- **Sideload only** — not on any app store. Install the APK yourself from Releases, or use [Obtainium](#auto-updates-via-obtainium) to install and auto-update directly from GitHub.
- **No guarantees** — this is an independent fork with no affiliation to Google/YouTube or to upstream SmartTube's author.

Specific gaps:

- **You can post comments but not reply to or delete them**: sign in to get the comment box. YouTube may filter or hide comments.
- **No YouTube notification inbox** — YouTube's own inbox isn't available to this client; the Notifications tab lists new uploads from your subscriptions instead.
- **Updates need your OK**: the app downloads the new release (Android 7.1+) but Android asks you to confirm the install. Obtainium or F-Droid can manage updates for you.
- **No seeking from the lock screen** — background audio has lock-screen media controls, but they can't seek within the video.
- **TV / leanback interface** — install [upstream SmartTube](https://github.com/yuliskov/SmartTube) for Android TV boxes and sticks.
- **Official F-Droid / IzzyOnDroid index** — not listed there; instead use GitHub Releases, [Obtainium](#auto-updates-via-obtainium), or SmarterTube's own [F-Droid repo](#install-via-f-droid-self-hosted-repo).
- **Casting to a Chromecast** — not supported, same as upstream SmartTube: sending to a Chromecast needs Google's Cast SDK, which requires Google Play Services, and SmartTube is deliberately built without them. The reverse works: after turning on Settings > Show Remote control, then Settings > Remote control, the YouTube app on another device can link to SmarterTube and control playback. You can also send a video to SmartTube on a TV with **Play on TV** (Modern player, settings gear).

---

## Device compatibility

SmarterTube is for **Android phones and tablets** with a touchscreen, running **Android 4.2 or newer**. It is a companion to [SmartTube](https://github.com/yuliskov/SmartTube), not a replacement: TV devices should run upstream SmartTube, and the app declares a touchscreen requirement so app stores don't offer it on TVs. It is not available for iPhone/iPad or desktop.

<p align="center">
  <img src="images/compatibility.png" width="300" alt="SmarterTube device compatibility: supported on Android phones, tablets, older 32-bit phones and foldables; partial on Chromebooks, car head units and emulators; use SmartTube instead on Android TV / Google TV, Fire TV and Nvidia Shield; not supported on iPhone/iPad or desktop"/>
</p>

The chart's source is [`images/compatibility.html`](images/compatibility.html).

---

## Relationship to SmartTube

SmarterTube is an **unofficial fork** of [yuliskov/SmartTube](https://github.com/yuliskov/SmartTube) by yuliskov, and a **companion to it, not a replacement**. It is not a patched YouTube app or a wrapper: the screens are native Android ones built on SmartTube's YouTube client engine. That engine, with its SponsorBlock, Return YouTube Dislike and DeArrow support, comes from upstream SmartTube, with small fixes where the phone app needs them. The upstream code structure is kept intact so new SmartTube releases can be merged in.

---

## Why this exists

Upstream SmartTube is built for Android TV — a leanback, 10-foot, D-pad interface. Phones and tablets need touch-native navigation instead. SmarterTube adds that UI while preserving upstream compatibility, so engine and feature updates keep flowing in from SmartTube.

| Project | Approach |
|---|---|
| SmartTube (upstream) | Android TV / leanback (10-foot) UI |
| SmarterTube (this fork) | Native phone/tablet touch UI on SmartTube's engine |

---

## Community & support

- Telegram: https://t.me/SmarterTubeApp
- Discord: https://discord.gg/kVCkEWvEjt
- Bug reports: https://github.com/CodeSculptor/SmarterTube/issues
- Feature ideas: [see what has been suggested](https://github.com/CodeSculptor/SmarterTube/issues?q=is%3Aissue+is%3Aopen+label%3Aenhancement+sort%3Areactions-%2B1-desc) and add a 👍 to the first post of the ones you want. The most wanted are listed first.
- Translations: the phone and tablet screens follow the app's language setting. To improve the wording in your language, see [correcting a translation](docs/translating.md).

---

## Building

Requires JDK 17 and Android SDK.

```bash
# Debug
./gradlew :smarttubetv:assembleStmobileDebug

# Release (needs keystore.properties + smartertube-release.jks at repo root)
./gradlew :smarttubetv:assembleStmobileRelease
```

Output APKs land in `smarttubetv/build/outputs/apk/stmobile/`.

All phone-specific code lives under `smarttubetv/src/stmobile/` — no changes to `src/main` (TV code) except bug fixes that benefit both targets, which are submitted upstream.

---

## Upstream & maintenance

The YouTube client engine (MediaServiceCore, ExoPlayer, InnerTube API code) is upstream's work and is merged from [yuliskov/SmartTube](https://github.com/yuliskov/SmartTube) on every release. Bug fixes that apply to both the TV and phone targets are submitted upstream rather than kept here — see open PRs for current patches. (Code layout is described under [Building](#building).)

Licensed under [MIT](LICENSE), same as upstream.

---

## Privacy

See [PRIVACY.md](PRIVACY.md).

---

## Versioning & releases

SmarterTube uses its own product version and records the upstream SmartTube base separately:

```text
v1.0.4+st33.01
   |       |
   |       +-- upstream SmartTube base (metadata only)
   +-- SmarterTube product version
```

Full policy: [docs/VERSIONING.md](docs/VERSIONING.md) · [docs/RELEASE_PROCESS.md](docs/RELEASE_PROCESS.md) · [docs/UPDATER_COMPATIBILITY.md](docs/UPDATER_COMPATIBILITY.md). Per-release status lives in [docs/FEATURE_MATRIX.md](docs/FEATURE_MATRIX.md) and [docs/KNOWN_ISSUES.md](docs/KNOWN_ISSUES.md).

### Older version numbers

Earlier `31.xx-mobile-1.x` builds mixed the two numbers and were published as full `1.x` releases too early. SmarterTube was then reset to a beta line with the scheme above and reached 1.0 from there. The updater treats the old builds as legacy.
