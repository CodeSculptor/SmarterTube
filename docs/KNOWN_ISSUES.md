# SmarterTube Known Issues

Tracked issues for the current release. Keep this honest and current — it is part of the release
checklist and what makes a release trustworthy.

Current release: `v1.0.7+st33.07`  ·  Upstream SmartTube base: `33.07`  ·  Channel: stable

## Status / classification

- SmarterTube is **stable** from `v1.0.0`. Previous `31.xx-mobile-1.x` releases were labelled as
  full releases prematurely; they are superseded by the beta reset (see
  [VERSIONING.md](VERSIONING.md)).
- Many feature-matrix rows are **Unknown** (not re-verified on a device this cycle).

## Open bugs

- Subscriptions cards show no view count or upload date ([#135]).

## Background playback + lockscreen controls (added beta.2)

- **Background audio** is now on by default (BACKGROUND_MODE_SOUND). Locking the phone keeps
  audio playing. Users can change this in player settings.
- **Lockscreen media controls** appear on the Android lockscreen and notification shade, showing
  the current video title and author. Controls update as you navigate between videos.
- **Seeking from the lockscreen** is not supported (the MediaSession does not expose a seek
  action through the notification compact view). This may be added in a later release.

## Known functional gaps

- **Comments: posting only.** You can post a comment when signed in (since v1.0.6, [#140]). Replying to
  and deleting comments are not available in the app.
- **YouTube's own notification inbox is not available.** The upstream notifications source is
  dead; the Notifications tab instead lists the new uploads found by the subscriptions-feed poll
  that drives upload alerts.
- **No in-app APK install.** The launch update notice and "Check for updates" detect a newer
  release and open the GitHub APK/release URL; the user installs the APK manually.
- **Casting to a Chromecast is not supported** (by design, same as upstream SmartTube): a Cast
  sender needs Google's Cast SDK, which requires Google Play Services; SmartTube deliberately runs
  without them (also a condition for F-Droid). Closed [#7]. Sending a video to a SmartTube **TV** is separate and does not need the Cast SDK: see "Play on TV" in the feature matrix.
- **Auto frame rate is not in the phone Settings** (by choice): it switches a TV's refresh rate.
  **Remote control is hidden by default** and opt-in: turn on Settings > **Show Remote control**
  (Account & data) to reveal the upstream Remote control screen, which pairs the YouTube app on
  another device to cast to this one ([#154]). The TV app is unchanged.

[#7]: https://github.com/CodeSculptor/SmarterTube/issues/7
[#154]: https://github.com/CodeSculptor/SmarterTube/issues/154

## Settings UI (mobile-friendly inputs)

Reworked for touch ([#26], verified on device — Player, General, Auto Frame Rate, Subtitles, etc.):

- **Categorical single-choice settings** collapse to one value row that opens a bottom-sheet
  picker instead of a long inline radio list (e.g. Video buffer, Audio language, Network engine).
- **Numeric ranges** (playback speed, video zoom, seek interval, volume, auto-hide timeout) use an
  inline slider over the option list. The slider only drags from its thumb, so scrolling the list
  past a slider does not change its value.
- **Checkbox-heavy screens** (e.g. General) group each category under a collapsible section header.
  On long screens (3+ sections) the sections start collapsed — a folded checkbox section shows an
  "N ON" count — so the whole screen can be scanned at a glance; tap a header to expand its rows.
  Short screens stay expanded. (Phase C, verified on device.)
- Switch rows are unchanged.

[#26]: https://github.com/CodeSculptor/SmarterTube/issues/26

## Accessibility and tablet text size (next release)

- **Small text on tablets** ([#161]): the system font size is now kept after rotation and in the
  player, and on tablets **UI size** now enlarges the phone screens too (it used to reach only the
  player). Values below 1.0x leave the phone screens at normal size, and phones are unaffected.
- **Narrow video cards after a screen was rebuilt** (rotation, theme change): card widths now
  follow the current window.
- **Screen readers:** buttons are labelled, liked / subtitles-on / current-section states are
  announced, TalkBack can bring the player controls back through the video itself, and the
  controls no longer hide on a timer while TalkBack is on.
- Still open:
  - The player seek bar's touch area is 24dp high, under the 48dp guideline.
  - The player's bottom sheets don't stop TalkBack moving to what is behind them.
  - In the Classic player style, faded-out control buttons can still be focused by TalkBack.

[#161]: https://github.com/CodeSculptor/SmarterTube/issues/161

## Layout / orientation (Gate C audit, [#25])

- Audited for `v0.6.0-beta.1`: phone landscape (player only; other phone screens are
  portrait-locked by design) and tablet portrait/landscape on a 1536x2048 emulator. All core
  screens work. The two cosmetic follow-ups are fixed (next release, verified on the tablet
  emulator):
  - **Tablet landscape channel grid** now re-flows on rotation to 4 columns like Home (the
    channel page kept its portrait column count and card width).
  - **Light theme: side-menu icons** are now tinted to the text colour and clearly visible.
  - Real large-tablet reports are still welcome on [#25].

[#25]: https://github.com/CodeSculptor/SmarterTube/issues/25

## Shorts

- The TikTok-style Shorts redesign shipped in Gate B (`v0.4.1-beta.1+st31.93`) and is
  **VERIFIED-ON-DEVICE**: swipe pager, tap-to-pause, vertical action rail (like/dislike/comments/
  channel), auto-hide chrome, seek bar above system gesture pill.
- Gate C fixed a loop regression: upstream 31.94 changed the repeat handler from
  `setPositionMs(100)` to `setPositionMs(0)`; the seek to 0ms briefly blanked the surface on
  loop. Fixed in stmobile by covering the seek with the current video's thumbnail poster.
  **VERIFIED-ON-DEVICE Gate C.**
- **Shorts seek bar now visible and auto-hides** — fixed in beta.8 ([#28]). The Leanback
  overlay was hidden for Shorts, blocking the seek bar; the fix keeps the overlay always-shown
  and controls the bar's visibility directly. Dim scrim removed for Shorts. Auto-hide honours
  the *Auto-hide UI* timeout setting; when the setting is off (0s) the seek bar stays visible.
  **VERIFIED-ON-DEVICE.**
- **Classic control rows no longer show over the Shorts action rail** — fixed in
  `v0.9.1-beta.1` ([#50]). Tapping a Short showed the Leanback button
  rows and time readout over the rail: the [#28] fix reveals the whole control row to show the
  seek bar, which brought the compact button row back (Classic, since beta.8), and the Modern
  styles keep the full action set, so they got both rows (since `v0.7.0-beta.1`). Shorts now
  hide the button rows and time readout and show only the rail and seek bar (kept at the
  bottom), in every Player style — also on the first Short after opening Shorts or resuming the
  app, when the player rebuilds its controls. They return as soon as the player leaves Shorts.
  **VERIFIED-ON-DEVICE.**

[#50]: https://github.com/CodeSculptor/SmarterTube/issues/50

## Channel page (native content tabs)

Native content tabs (Videos / Shorts / Live / Playlists — one swipeable 2-column grid per group)
are **VERIFIED-ON-DEVICE**. Added in the next release (verified on the phone and the tablet
emulator):

- **Sort chips (Latest / Popular / Oldest)** above the Videos tab, the same options as upstream's
  channel sort; the sorted list keeps paging as you scroll.
- **In-channel search**: the search button in the channel title bar opens a search field; the
  results open as their own "Search: …" tab, and closing the field removes it.
- **Shorts and Playlists cards**: the Shorts tab uses vertical 9:16 cards (3 columns on phones),
  and playlists show a stacked card with a video-count badge, like the YouTube app.

Resolved this release:

- **Channels list keeps its content after Back** — fixed in beta.7. Backing out of a channel into
  the subscriptions "Channels" list previously showed the previous channel's content until
  pull-to-refresh; the list now retains its own content ([#22], fixed).

[#22]: https://github.com/CodeSculptor/SmarterTube/issues/22

## Player

- **Player style** ([#46]): Settings > Player style picks Classic (SmartTube control rows),
  Modern (phone-style controls; the default on new installs) or Tap to pause. The Modern seek bar
  now matches Classic: storyboard preview thumbnails (with chapter title and time) while dragging,
  and SponsorBlock / chapter marks on the bar. Known gap: Tap to pause's double-tap seek shows the
  seek bar rather than the ripple. The portrait panel
  under the video keeps its current look for now.
- **Swipe gestures in the landscape player** — added ([#48], verified on device): with the controls
  hidden, swipe up/down on the right half for volume, on the left half for brightness. Settings >
  Swipe gestures turns it off (default on for Modern / Tap to pause, off for Classic). A swipe down in
  the middle third leaves full screen ([#178]); upright full screen takes it anywhere on the video.
- **Player controls under a corner notch / MIUI notch strip** ([#47]): screens and the player now
  keep clear of a cutout band that reaches the outer part of an edge (corner notch, MIUI's
  blacked-out notch area). A centred camera hole or notch keeps the full-bleed layout (verified
  unchanged on a Samsung). The MIUI case is emulator-verified only; awaiting the reporter's
  confirmation. The status/navigation bars staying visible over the landscape player on that
  Redmi (MIUI, Android 11), and the first tap on a new Settings screen doing nothing there, got a
  fix in v0.9.9-beta.1: the bars are hidden again on resume, when focus returns and after
  rotation. Checked on a Samsung only; awaiting the reporter's confirmation on MIUI.
- **No way back from full screen in the Classic style** — fixed in v0.9.9-beta.1 ([#47]): an
  exit-full-screen button at the end of the landscape control row (verified on device).
- **Empty nav-bar strip on Android 7–10 in Fullscreen mode** — fixed in v0.9.10-beta.1 ([#47]):
  hidden bars no longer pad the screen below Android 11 (verified on an API 24 emulator).
- **Landscape video cropped with the tab bar over it when an app language/country is set** — fixed
  in v0.9.10-beta.1 ([#82], ojkaas's fix from PR #76; verified on device with a country set).
- **Media notification had no controls and tapping it did nothing** — fixed in v0.9.10-beta.1
  ([#84]).
- **Picture-in-picture stopped after a second lock/unlock** — fixed in v0.9.10-beta.1 ([#69],
  verified on device).
- **New in v0.9.10-beta.1:** share a video from the current time ([#83]) and smooth pinch to zoom
  with two-finger pan in the landscape player ([#85]), both verified on device.
- **Double-tap seek highlight on the wrong side in landscape** — fixed ([#46]). The shared
  double-tap view measured taps against stale portrait display metrics.
- **Back stops the video and leaves** (phone UX). With background audio on (the default), the
  shared player otherwise kept the engine alive on Back and navigated to the channel, leaving
  audio playing and looping Back between player and channel ([#23], fixed). Home / lock-screen
  background audio is unchanged; PIP mode still enters PIP on Back.
- **Back from a video no longer opens a duplicate channel page** — fixed ([#24], verified on
  device). The channel/uploads screens now drop themselves from the `ViewManager` stack when
  genuinely left (Back), so returning to the player resolves its parent to Home instead of
  re-launching a stale channel. Previously the lingering stack entry caused a duplicate channel on
  Back (and fed [#33]).
- **Tap the video to hide the controls** — fixed in beta.8 ([#39], verified on device). While the
  controls were showing, taps went to the Leanback overlay and nothing hid it; a tap on empty
  video now hides them. Taps on controls, drags and double-tap seek are unchanged.
- **Up-next long-press menu** — added in beta.8 ([#42], verified on device): long-pressing an
  up-next row in the portrait player opens the same video menu as Home thumbnails.
- **Top bar under the status bar on some phones** — fixed in beta.8 ([#37]). Fullscreen mode
  (default) hides the system bars; where the OS keeps the status bar visible (reported on a Pixel,
  Android 17), screens are now padded below it. If the status bar is only swiped in briefly it
  overlays the content, as in any fullscreen app; turning off Settings > User interface > Fullscreen
  mode keeps the bars permanently and lays everything out below them (since #148, full-screen
  video still hides them).
- **Landscape play/pause icon was out of sync after rotation** — fixed ([#27], verified on device).
  Rotating into landscape rebuilds the full transport control set mid-playback, creating a fresh
  play/pause action that defaulted to the PLAY icon; it is now re-synced to the real playback state
  on every rebuild, so the icon is correct from the moment landscape is entered.
- **Settings panel Back navigation fixed** — beta.8. Opening a settings panel (e.g. Video speed)
  during playback and pressing Back on the video previously re-opened the panel. Fixed by
  excluding the dialog activity from the ViewManager navigation stack. **VERIFIED-ON-DEVICE.**
- **Settings panels now show as a bottom-sheet card over the player.** Single-category settings
  dialogs (e.g. Video speed, Quality) open as a translucent bottom-sheet so the video stays
  visible behind a dim scrim. Tap outside the card or press Back to close without leaving the
  player. **VERIFIED-ON-DEVICE.**
- **Video shrank in landscape when a settings panel was open** — fixed in `v0.6.0-beta.1`
  ([#29], verified on device). It wasn't the system bars: upstream's TV "resize video to fit
  dialog" feature zooms the video to ~63% and pins it left so a TV side-panel doesn't cover it.
  Phone dialogs are bottom sheets, so the phone now turns on "Don't resize video to fit dialog"
  once (Settings > Player; a user can turn it back off).
- **Video quality and zoom sliders were lists in beta.8** — fixed in `v0.6.1-beta.1` ([#44],
  verified on device). A beta.8 guard meant for the context-menu position picker (#43) rejected any
  slider with a label over 16 characters, so Video formats and Video zoom became tap-to-open
  lists. Now only numbered sentences ("16 Exclude this channel…") are kept as lists.
- **Shorts oversized on tablets** — fixed in `v0.6.0-beta.1` ([#30]). The Shorts area was always
  full-width 9:16, taller than a 4:3 tablet screen; on screens wider than 10:16 it is now sized
  from the available height and centred with side bars.
- **Save to playlist from the portrait nav bar** — the "Playlists" tab in the portrait bottom nav
  bar opens a bottom-sheet checklist that adds/removes the current video to/from the user's
  playlists (same behaviour as the landscape player's playlist button). The panel slides up above
  the nav bar, is capped to the area below the video so it never overlaps it, and scrolls
  internally when the list is long. **VERIFIED-ON-DEVICE.**
- **Pop-up mode now shows the video** — fixed ([#33], verified on device). Two causes: (1) a stale
  channel entry on the `ViewManager` stack (same root as [#24], fixed above) made the pop-up's
  parent resolve to the channel; and (2) a pre-existing PIP race — on pop-up entry the player
  relaunched Home (`MobileBrowseActivity`, `singleTask`, this task's root), which cleared the player
  out of the task as PIP pinning settled, destroying it and leaving a browse page (not the video)
  in the pop-up. The phone player now skips that redundant Home relaunch (Home is already behind the
  PIP window) and only does the stack bookkeeping, so the video reliably fills the pop-up. Portrait
  pop-up entry and a portrait video queue are requested separately ([#31], [#32]).
- **Closing the pop-up (PIP) window now stops the audio** — fixed ([#35], verified on device).
  Entering PIP blocks the player engine so it survives the stopped activity (that's what keeps the
  pop-up playing); closing the window doesn't finish the activity (the overridden `finish()` keeps a
  blocked engine alive), so the audio used to keep playing behind the closed window.
  `MobilePlaybackActivity` now detects the dismiss via `onPictureInPictureModeChanged(false)` while the
  activity is only `CREATED` (vs `STARTED`/`RESUMED` when expanding back to fullscreen) and releases
  the engine. Screen-off / Home background audio (`BACKGROUND_MODE_SOUND`) never enters PIP, so it's
  unaffected.

[#23]: https://github.com/CodeSculptor/SmarterTube/issues/23
[#37]: https://github.com/CodeSculptor/SmarterTube/issues/37
[#39]: https://github.com/CodeSculptor/SmarterTube/issues/39
[#42]: https://github.com/CodeSculptor/SmarterTube/issues/42
[#24]: https://github.com/CodeSculptor/SmarterTube/issues/24
[#27]: https://github.com/CodeSculptor/SmarterTube/issues/27
[#28]: https://github.com/CodeSculptor/SmarterTube/issues/28
[#29]: https://github.com/CodeSculptor/SmarterTube/issues/29
[#30]: https://github.com/CodeSculptor/SmarterTube/issues/30
[#44]: https://github.com/CodeSculptor/SmarterTube/issues/44
[#46]: https://github.com/CodeSculptor/SmarterTube/issues/46
[#47]: https://github.com/CodeSculptor/SmarterTube/issues/47
[#69]: https://github.com/CodeSculptor/SmarterTube/issues/69
[#82]: https://github.com/CodeSculptor/SmarterTube/issues/82
[#83]: https://github.com/CodeSculptor/SmarterTube/issues/83
[#84]: https://github.com/CodeSculptor/SmarterTube/issues/84
[#85]: https://github.com/CodeSculptor/SmarterTube/issues/85
[#48]: https://github.com/CodeSculptor/SmarterTube/issues/48
[#31]: https://github.com/CodeSculptor/SmarterTube/issues/31
[#32]: https://github.com/CodeSculptor/SmarterTube/issues/32
[#33]: https://github.com/CodeSculptor/SmarterTube/issues/33

## Comment replies and deleting own comments

- Phone comments can be posted at the top level only. Replies need a device-attestation token that
  the YouTube TV client path can't produce, and a reply request built like a comment silently becomes
  a top-level comment, so replies are not offered.
- Deleting your own comment is not offered: no delete action is known on the TV client path. Use
  YouTube in a browser to delete a comment.

## Updater notes

- The phone "Check for updates" reads the fork's GitHub releases. Its manifest URL / release
  data only reflects releases that have actually been published; before the first beta-reset
  release exists, a check may report "up to date" against whatever is currently published.
- The upstream auto-update check is inert on the phone (the phone `versionCode` sits far above
  upstream SmartTube's), so it does not offer upstream TV APKs. See
  [UPDATER_COMPATIBILITY.md](UPDATER_COMPATIBILITY.md) → As-Built Updater Audit.

## TV functionality

- This is a phone/tablet companion to SmartTube, **not** a TV replacement. The TV/leanback
  interface is intentionally not part of this product; use upstream SmartTube on a TV.
[#135]: https://github.com/CodeSculptor/SmarterTube/issues/135
[#136]: https://github.com/CodeSculptor/SmarterTube/issues/136
[#140]: https://github.com/CodeSculptor/SmarterTube/issues/140
[#144]: https://github.com/CodeSculptor/SmarterTube/issues/144
[#178]: https://github.com/CodeSculptor/SmarterTube/issues/178
