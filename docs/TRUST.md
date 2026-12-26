# Can I trust this APK?

SmarterTube is sideloaded, so this page sets out what you can check for yourself. The full source is in [this repository](https://github.com/CodeSculptor/SmarterTube).

## Where to download

- [GitHub Releases](https://github.com/CodeSculptor/SmarterTube/releases)
- [Obtainium](../README.md#auto-updates-via-obtainium), which installs from those same GitHub Releases
- [SmarterTube's own F-Droid repo](../README.md#install-via-f-droid-self-hosted-repo)

A copy from anywhere else is not an official build unless one of these pages links to it.

## Signing certificate

Release APKs for `com.codesculptor.smartertube` are signed with a certificate with this SHA-256 fingerprint:

```text
50:FD:B4:12:C6:E3:B6:83:BB:D0:3F:9F:7A:69:C4:0F:43:6B:77:69:81:03:10:E3:0E:C9:6A:91:25:9B:98:A2
```

To check a downloaded APK with `apksigner` (part of the Android SDK build-tools):

```bash
apksigner verify --print-certs SmarterTube-*.apk
```

The `SHA-256 digest` line should be the fingerprint above (printed without the colons, in lower case). If it differs, do not install the file.

Android also refuses to install an update over SmarterTube if it is signed with a different certificate.

## Checking a download's SHA-256

GitHub shows a `sha256:` digest next to every file on a release. Compare it with the file you downloaded:

```bash
# Linux
sha256sum SmarterTube-*.apk
# macOS
shasum -a 256 SmarterTube-*.apk
```

```powershell
# Windows
Get-FileHash SmarterTube-*.apk -Algorithm SHA256
```

Every release has its own digests. A matching digest means your file is the one on the release; the certificate check above tells you who signed it.

## No Google Play Services, no root

SmarterTube does not include or need Google Play Services, and does not need root. Voice search uses whatever speech recognition app your device has; without one you type instead.

## Permissions

This is the full list in the release APK. Much of it comes from the SmartTube code and libraries SmarterTube is built on, some of it for TV features the phone app does not use.

### Used by the phone app

| Permission | Why |
|---|---|
| `INTERNET` | Loading videos, search, sign-in and update checks |
| `ACCESS_NETWORK_STATE` | Resuming playback when the connection comes back |
| `CHANGE_WIFI_MULTICAST_STATE` | Finding TVs on your network for Play on TV, and being found when Remote control is on |
| `POST_NOTIFICATIONS` | Upload notifications. Android 13 and newer ask you first |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Keeping audio playing, with controls, while the app is in the background |
| `FOREGROUND_SERVICE_DATA_SYNC` | Saving videos for offline viewing |
| `WAKE_LOCK` | Lets background work finish |
| `RECEIVE_BOOT_COMPLETED`, `QUICKBOOT_POWERON` | Restarting background tasks, such as Remote control, after a reboot |
| `REQUEST_INSTALL_PACKAGES` | Opening Android's installer for an app update. Android asks you to allow it, and you confirm each install |
| `SYSTEM_ALERT_WINDOW`, `ACTION_MANAGE_OVERLAY_PERMISSION` | "Display over other apps", so Remote control can open the player from the background. You are asked only if you turn Remote control on |
| `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE` | Backup and restore, and importing subscription groups from a file |
| `ACCESS_VIDEO_DATA`, `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | SmarterTube's own private permissions, which stop other apps reaching its internal components |

### Declared, but the phone app never asks you for it

| Permission | Where it comes from |
|---|---|
| `RECORD_AUDIO` (microphone) | SmartTube's TV search. Voice search on phones goes through your device's speech recognition app, so SmarterTube does not ask for the microphone |
| `MANAGE_EXTERNAL_STORAGE` (all files access) | SmartTube's backup feature |
| `REQUEST_DELETE_PACKAGES` | SmartTube's TV builds |
| `READ_EPG_DATA`, `WRITE_EPG_DATA` | Android TV home screen channels |
| `BLUETOOTH` | A shared SmartTube module |

## Anonymous stats and crash reports

Both are off unless you say yes. You are asked once on the Home screen, and can change your answer in **Settings > Anonymous stats**. The server is a small Cloudflare Worker whose code is in [`stats-worker/`](../stats-worker/).

**Usage count**, at most once a day. The app sends:

- the app version and Android version
- a coarse label for how the app was installed (for example F-Droid, Obtainium or a downloaded APK)
- whether this is your first count this week, this month, or ever
- if you used Play on TV since the last count, a yes to say so

The server adds these to daily totals. The totals are public at [smartertube-stats.codesculptor.workers.dev](https://smartertube-stats.codesculptor.workers.dev/).

**Crash report**, the next time you open the app after a crash. The app sends the app version, Android version, phone make and model, and the stack trace: error types and places in the code, with the error messages left out. The server groups identical crashes and keeps them for the developer to read.

If you said no and the app crashes, it asks whether to send that one report. Choosing **Don't send** deletes it.

**Send diagnostics** (on the About screen) is separate and only runs when you press it. It shows you the exact text first: versions, phone model, whether you are signed in, a few player settings and a short log of recent app events. Nothing is uploaded unless you then tap **Send & get code**. Reports older than 30 days are deleted when the next report arrives.

None of these carries your Google account, sign-in token, watch history, video titles, searches or an ID for you or your device. Cloudflare, which hosts the server, sees your IP address as any web host does; the server code does not read or store it.

The app contains no advertising or third-party analytics SDK. What it sends to YouTube and to optional services such as SponsorBlock is described in the [privacy policy](../PRIVACY.md).
