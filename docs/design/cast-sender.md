# "Send to TV" from the phone (cast sender) — feasibility spike and design

Status: **Owner approved TV-only (2026-11-23); M0-M2 implemented; in progress** (code in `smarttubetv/src/stmobile/.../mobile/cast/`, device script in `docs/cast-device-test.md`). Chromecast stays deferred. Branch `claude/feat-cast-sender`.

Built vs this design: discovery, DIAL launch, pairing, lounge bind/stream/commands, picker, remote screen (play/pause, seek, prev/next, volume, stop, play-here), TV-code fallback, stats boolean. Not built: Classic-style entry, long-press card entry, mini-player/notification/VolumeProvider integration, queue. Wire details marked "to confirm with a TV" are settled by the device script.

Scope: can the phone app send a video to a SmartTube TV on the same Wi-Fi, and can it also reach a
Chromecast, without the Google Cast SDK / Play Services. Clean-room: everything below comes from this
repo, upstream SmartTube code (`common/`, MediaServiceCore), and public protocol/platform behaviour. No
other client was read.

How sure am I: Part 1 facts about **what the TV receiver does** are read straight from our code
(file:line-level references). Facts about **what a sender must send** (the exact `bind` form fields,
`get_screen`, CASTV2 messages) are from general protocol knowledge, not from code in this repo (we have
no sender code). They are marked *(to confirm with a TV)* and are the first thing Milestone 0 (a half-day spike
against the real TV) pins down by capturing traffic from our own receiver.

## 1. Verdict (short)

| | Verdict |
|---|---|
| **TV-only "Send to TV" (DIAL + lounge)** | **GO.** The TV side is already complete. The phone needs a client, no new dependency, no Play Services. |
| **Chromecast** | **DEFER: feasible, build later (Milestone 3, experimental).** Technically doable without the SDK (CASTV2 is a documented, plain TLS+protobuf protocol and the hand-off lands in the same lounge session as the TV path). Do it only after the TV slice works and only as an "experimental" row. Don't use Google's Cast SDK. |

The reason to do TV first and Chromecast second is that they share ~80% of the work: both end in the
same YouTube **lounge** session. Only the "wake the receiver and learn its screen id" step differs.

## 2. Part 1 — what SmartTube on TV listens on

### 2.1 Two receiver entry points, one lounge underneath

The TV app (code in `common/`, shared with our phone build) can be reached two ways. Both are switched
on in **Settings > Remote control** (`RemoteControlSettingsPresenter`) and both need the background
service `RemoteControlService` running (`Utils.updateRemoteControlService`). `RemoteControlData.isRemoteListeningEnabled()`
is `deviceLink || dial`.

1. **"Link with TV code"** (`enableDeviceLink`, `AddDevicePresenter`): the TV shows a 12-digit pairing
   code (`LoungeService.getPairingCode()` → `POST /api/lounge/pairing/get_pairing_code`). A sender types
   it in and resolves it to the screen.
2. **DIAL** (`enableDial`, `common/.../misc/DialServer.java`): the TV makes itself visible in the cast
   dialog of YouTube senders on the LAN. This is the one a sender app can discover with zero typing.

Either way the actual remote control runs over the **YouTube lounge** (cloud relay) opened by
`LoungeService.startListening()` and consumed by `RemoteController` (a `BasePlayerController` plugin).
The LAN is only used to *find the TV and tell it to wake up and register*. Play/pause/seek traffic goes
phone → youtube.com → TV. So **both devices need Internet**, and a sender must not assume the TV is
reachable on the LAN once connected.

### 2.2 DIAL, exactly as implemented in `DialServer.java`

| Item | Value in our code |
|---|---|
| Discovery | SSDP. Binds UDP `1900`, joins `239.255.255.250`, answers `M-SEARCH` whose `ST` is `urn:dial-multiscreen-org:service:dial:1` (or `ssdp:all`) |
| Reply | `200 OK`, `LOCATION: http://<ip>:8090/dd.xml`, `USN: uuid:<udn>::urn:dial-multiscreen-org:service:dial:1`, `SERVER: Linux/<rel> UPnP/1.0 SmartTube/1.0` |
| Device description | `GET /dd.xml` on **TCP 8090** → UPnP XML (`friendlyName` = `"<device name> (<app label>)"`, `manufacturer` = `SmartTube`, `UDN`), response header `Application-URL: http://<ip>:8090/apps/` |
| App status | `GET /apps/YouTube` → DIAL XML `<state>running|stopped</state>` |
| Launch | `POST /apps/YouTube` with form body `pairingCode=...&theme=cl&dialLaunch=watch|browse` → `201 Created` + `Location: .../run`. Body size is capped at 16 KB |
| Stop | `DELETE /apps/YouTube...` → 200 (only flips a flag; `allowStop="false"`) |
| What launch does | `onLaunch(pairingCode)` → `RemoteControlService.registerPairingCode(code)` → `POST /api/lounge/pairing/register_pairing_code` (fields `access_type=permanent, app=lb-v4, pairing_code, screen_id, screen_name, device_id`). On success `ViewManager.moveAppToForeground()` |
| Stable identity | `RemoteControlData.getDialUdn()` (random UUID persisted once) |
| Permissions | `CHANGE_WIFI_MULTICAST_STATE` (already in `smarttubetv/src/main/AndroidManifest.xml`, so the `stmobile` flavor inherits it) and a `WifiManager.MulticastLock` held for the server's life |

Observations that matter for a sender:

- The TV never validates the sender. Any LAN host that can reach `:8090` can launch. (Fine for us, but
  note it as a security property of the receiver; we are not changing it here.)
- The TV answers SSDP only to a **unicast reply** to the searcher's port. A sender therefore needs no
  multicast *lock* just to get replies on most devices, but see 2.4.
- `dialLaunch` and `theme` are ignored; only `pairingCode` is read.
- `getLocalIp()` picks the first IPv4 on an interface whose name starts with `wlan` or `eth`. A TV
  with only a differently named interface won't answer correctly (receiver-side quirk, not for the
  sender to fix).

### 2.3 What the lounge session expects from a sender (receiver side, from our code)

`RemoteController.processCommand()` maps lounge commands (`YouTubeCommand.from`) to player actions.
The set the TV **already handles** is the sender's whole command surface:

| Lounge command (sender → TV) | TV behaviour (`RemoteController`) |
|---|---|
| `setPlaylist` (`videoId`, `videoIds`, `listId`, `currentIndex`, `currentTime`) | opens the video, seeks to `currentTime`, sets remote playlist id/index (`TYPE_OPEN_VIDEO`) |
| `updatePlaylist` | reloads suggestions for the current remote playlist |
| `play` / `pause` | `setPlayWhenReady`, then posts state back; if no player, reopens last video |
| `seekTo` (`newTime` seconds) | `setPositionMs`, posts state |
| `next` / `previous` | `VideoLoaderController.loadNext/loadPrevious` |
| `setVolume` (`volume` or `delta`) | sets system volume, posts `onVolumeChanged` |
| `stopVideo` | closes the player |
| `getNowPlaying` | TV answers with a `nowPlaying` event |
| `setSubtitlesTrack` | selects subtitles |
| `dpadCommand`, `voiceCommand` | key events / voice search (not needed for "send to TV") |
| `remoteConnected` / `remoteDisconnected` (server events) | TV registers/unregisters its volume observer |

**Gap on the TV side worth knowing:** there is **no `addVideo`/"add to queue" handler**. Official-style
"Add to queue" would send `addVideo`/`insertVideo`; the TV ignores unknown types. Queueing is therefore
only possible as a fresh `setPlaylist` with several `videoIds` (replaces the TV's list) or as
`updatePlaylist` on a real playlist id. For the first slice, "queue" means "play next list I send",
not "append". Adding a real `addVideo` handler is a small upstream-style change in `RemoteController`
and `YouTubeCommand` (MediaServiceCore submodule) — that's a conflict-prone area, so avoid it in v1.

State the TV posts back (what the phone gets to show): `nowPlaying` (videoId, currentTime, duration,
state, listId, currentIndex, ctt), `onStateChange` (currentTime, duration, state 1=playing 2=paused
3=idle), `onVolumeChanged`, `onSubtitlesTrackChanged`. See `CommandParams` (the *receiver-direction*
builders, `lounge/CommandParams.java` in MediaServiceCore).

### 2.4 How a sender discovers the TV, and the Android permission picture

- **SSDP** (UDP multicast `239.255.255.250:1900`): send an `M-SEARCH` with
  `ST: urn:dial-multiscreen-org:service:dial:1`, `MX: 2`, listen ~3 s for unicast replies, fetch
  `LOCATION`, read `Application-URL`, optionally `GET <Application-URL>/YouTube` to confirm the app
  exists. Pure `java.net` sockets; **no new dependency**.
- **Multicast lock:** `CHANGE_WIFI_MULTICAST_STATE` is already merged into our manifest. Acquire a
  `WifiManager.MulticastLock` only while the picker is open / a search is running (it keeps the Wi-Fi
  radio out of power-save filtering; a permanent lock is a battery cost). Replies are unicast, so a
  sender may work without it on many devices, but some OEMs drop them without the lock. Cheap enough
  to just acquire.
- **Android 4.2+**: nothing special for sockets. minSdk is 21, so the old pre-4.2 caveats don't apply.
- **Android 13+ `NEARBY_WIFI_DEVICES`**: required only for Wi-Fi Aware / Wi-Fi Direct / some scan
  APIs. Plain multicast sockets and `NsdManager` do **not** need it. We do not request it.
- **Android 16/17 "local network access"**: Google has announced a runtime permission for LAN
  traffic (multicast and local TCP) that becomes enforced for apps targeting a recent SDK **[verify
  against the target-SDK we ship at the time]**. Plan: declare the permission when we raise
  `targetSdk`, and show a one-line rationale before the first Cast tap. Until then nothing to do.
  This also affects any future Chromecast mDNS work.
- **Multiple interfaces / VPN / hotspot:** bind the search socket to the Wi-Fi `Network` (use
  `ConnectivityManager.getActiveNetwork()` / `Network.bindSocket`) so a VPN doesn't swallow multicast.
- **Wi-Fi AP "client isolation"** and guest networks block SSDP and the :8090 call. Detect "found
  nothing" and show a hint; offer the pairing-code fallback.

### 2.5 The fallback that needs no discovery: manual TV code

When DIAL isn't found (isolation, VLANs, TV on Ethernet segment), the sender can resolve the 12-digit
code the TV shows under Settings > Remote control > Add device. Same lounge underneath. Cheap to
include as a second entry in the picker ("Link with TV code").

### 2.6 What a sender must implement (minimum)

1. **Discovery:** SSDP search (2.4) → list `{friendlyName, udn, applicationUrl}`.
2. **Launch / pair:** generate a pairing code client-side; `POST <applicationUrl>/YouTube` with
   `pairingCode=<code>&theme=cl&dialLaunch=watch` → expect `201`. The TV then calls
   `register_pairing_code` itself (2.2). *(to confirm with a TV)* Sender then resolves the code to a screen:
   `POST /api/lounge/pairing/get_screen` with `pairing_code=<code>` → `{screen: {screenId, loungeToken, name, ...}}`.
   (For the manual-code flow the user-typed code goes into the same call.) Store `screenId`
   (stable, `access_type=permanent`) so the second connection to the same TV skips pairing.
3. **Token:** `POST /api/lounge/pairing/get_lounge_token_batch` with `screen_ids=<id>` →
   short-lived `loungeToken` (our `InfoManager.getTokenInfo` already does exactly this call from the
   receiver side; the endpoint is identical). Refresh at ~30 min (`TOKEN_ACTIVE_TIME_MS` in
   `LoungeService`).
4. **Bind a session:** `POST https://www.youtube.com/api/lounge/bc/bind` as **`device=REMOTE_CONTROL`**
   (the receiver uses `device=LOUNGE_SCREEN`; `BindParams.java`), with `id=<phone uuid>`,
   `name=<phone name>`, `loungeIdToken`, `VER=8`, `v=2`, `app=...`, `RID`, `AID`, `zx`, form
   `count=0` for the first call → response yields `SID` (type `c`) and `gsessionid` (type `S`)
   (our `CommandItem.TYPE_SESSION_ID/TYPE_G_SESSION_ID` already parse these). **[verify exact
   query/field set against traffic.]**
5. **Receive events:** a long-poll `GET` on the same endpoint (`RID=rpc`, `CI=0`, chunked body) read
   line-by-line until the closing `]` — identical loop to `LoungeService.startListeningInt()`. Parse
   `loungeStatus`, `nowPlaying`, `onStateChange`, `onVolumeChanged`, `remoteConnected`.
6. **Send commands:** `POST .../bind` with `req0__sc=<command>` plus `req0_*` fields, `ofs`
   counter incremented per request. Start with `setPlaylist` (`req0_videoId`, `req0_currentTime`,
   `req0_currentIndex=0`, `req0_listId` empty for a single video); then `play`, `pause`,
   `seekTo` (`req0_newTime`), `next`, `previous`, `setVolume` (`req0_volume`), `stopVideo`,
   `getNowPlaying`.
7. **State machine:** disconnected → discovering → pairing → connecting (bind) → connected(idle) →
   playing/paused. Reconnect with backoff; treat `remoteDisconnected` and a read timeout (60 s with no
   `noop`, same as the receiver loop) as "reconnect".

### 2.7 What we can reuse vs write

Reusable **as-is, no new dependency** (OkHttp, Retrofit, RxJava are already on the classpath via
MediaServiceCore/`common`):

| Piece | Where | Reuse |
|---|---|---|
| HTTP stack, `RetrofitHelper`, OkHttp with long read timeout | MediaServiceCore `googlecommon` | direct |
| Lounge URL building, `ACCESS_TYPE`, `APP`, `RID/AID/ZX` constants | `lounge/BindParams.java` | copy the constants; `device=REMOTE_CONTROL` needs a new URL (the existing ones hard-code `LOUNGE_SCREEN`) |
| `get_lounge_token_batch` Retrofit call + `TokenInfoList` model | `InfoManager`, `models/info/TokenInfo*.java` | direct |
| Chunked long-poll read loop (`]` terminated, 60 s timeout) | `LoungeService.startListeningInt` | pattern/copy — the class itself is a receiver **singleton** with receiver state, so don't call it from the sender |
| Inbound event parsing (`CommandList`, `CommandItem` JSON-path models, `SeekToParams`, `PlaylistParams`) | `lounge/models/commands` | partially: they model **sender→TV** commands. Sender needs models for TV→sender events (`nowPlaying`, `onStateChange`, `onVolumeChanged`, `loungeStatus`) — add as new classes |
| Outbound field maps | `CommandParams` | receiver-direction only (`getNowPlaying`, `getOnStateChange`…). Sender needs `setPlaylist`, `play`, `pause`, `seekTo`, `next`, `previous`, `setVolume`, `stopVideo`, `getNowPlaying` builders. New |
| Device id / name helpers | `MediaServiceData.getDeviceId()`, `Helpers.getUserDeviceName` | direct (but use a **separate** id from the receiver's so the phone never pairs with itself) |
| SSDP/DIAL **server** side | `DialServer` | useful as a reference for field names and as the test double on a second device; the **client** half is new |
| Current video / position / `Video` model | `PlaybackPresenter`, `Video.videoId` | direct for "send what I'm watching at this time" |

New code (all in `smarttubetv/src/stmobile/.../mobile/cast/`, nothing in `common/` or the
submodule, to keep upstream-merge cost near zero):

1. `DialDiscovery` — SSDP search + dd.xml parse (≈150 lines).
2. `DialLauncher` — `POST /apps/YouTube` (≈60).
3. `LoungeRemoteClient` — screen resolve, token, bind, long-poll, command send, reconnect (≈400–500),
   OkHttp + `org.json` (platform), independent of `LoungeService`.
4. `CastSession` (state machine + listener interface, `PlaybackState` model) (≈200).
5. UI: cast button, picker sheet, "Playing on" states (≈300–400), plus strings.

**New dependencies: none.** If we later find `org.json` parsing painful for the odd-shaped bind
payload (`[[0,["c","SID"]],...]`), reuse the existing `JsonPath` adapter instead of adding Gson.

## 3. Part 2 — Chromecast without the Google Cast SDK

### 3.1 Protocol facts (public)

- **Discovery:** mDNS/DNS-SD, service `_googlecast._tcp.local`. TXT records carry `fn` (friendly
  name), `md` (model), `id` (device id), `ca`, `ic`, `ve`, `rs` (current app), plus SRV host/port
  (port normally **8009**). Android's `NsdManager.discoverServices("_googlecast._tcp")` (API 16+, stable
  enough from API 21) returns host + port + TXT; no library or Play Services.
- **Transport (CASTV2):** TCP+**TLS** to `<ip>:8009`. The device presents a self-signed/Google-issued
  cert, so a sender uses a trust-all `SSLContext` bound to that single host (acceptable on a LAN
  because CASTV2 does its own device-auth challenge when one wants it; **it is optional for senders**).
  Framing: 4-byte big-endian length followed by a protobuf `CastMessage`
  (`protocol_version`, `source_id`, `destination_id`, `namespace`, `payload_type`, `payload_utf8` |
  `payload_binary`). The message is small enough to hand-encode (≈80 lines) — **no protobuf
  dependency needed**.
- **Namespaces used by any sender:**
  - `urn:x-cast:com.google.cast.tp.connection` (`CONNECT` / `CLOSE`)
  - `urn:x-cast:com.google.cast.tp.heartbeat` (`PING` / `PONG` every ~5 s; miss two and the device drops us)
  - `urn:x-cast:com.google.cast.receiver` (`GET_STATUS`, `LAUNCH {appId}`, `STOP`, `SET_VOLUME`)
- **YouTube on Chromecast:** `LAUNCH` with the YouTube Cast app id (public, widely documented
  **[verify the current id by capture]**). The receiver app then registers itself as a **lounge
  screen**, same as SmartTube TV. Its custom namespace `urn:x-cast:com.google.youtube.mdx` lets a sender
  ask for / hand over the screen id (`getMdxSessionStatus` → `mdxSessionStatus {screenId}`,
  `setScreenId`) **[verify by capture]**. After that the sender does steps 3–7 of 2.6 unchanged.
- So the Chromecast delta over the TV path is: mDNS instead of SSDP, CASTV2 instead of the DIAL POST,
  and "ask the receiver for its screen id" instead of `pairingCode` registration. Everything after
  that — lounge token, bind, commands, state events — is shared code.

### 3.2 Licensing and distribution

- **Google Cast SDK (sender):** proprietary, requires Google Play Services (`play-services-cast-framework`).
  Cannot go into F-Droid's main repo (non-free dependency, flagged `NonFreeDep` and unusable without
  GMS), and it contradicts our stated "no Play Services" distribution (GitHub + self-hosted F-Droid
  repo). **Rule: do not use it. Not even as an optional flavor** — a second flavor with GMS would fork
  the whole release/CI pipeline and the "free software" positioning for one button.
- **Own CASTV2 implementation:** protocol is public and implemented in the open by several libraries
  (the format is documented in Chromium's open-source Cast code and community write-ups). Our code
  would be a **clean-room reimplementation from the protocol description** under the repo's licence.
  The protobuf schema is tiny; hand-encode it. No third-party licence issues. Don't copy any other
  sender's code (house rule).
- **F-Droid:** official F-Droid has no AI block per our distribution notes, and no rule against a
  sender protocol; it does require all dependencies free — satisfied. Our self-hosted repo has no such
  rules anyway. (Distribution risk is low either way.)
- **Risk that Google blocks unofficial senders:**
  - TV/DIAL path: **low.** We are driving *our own* receiver and the lounge relay the receiver already
    uses; it is the same traffic family the TV app speaks today. If Google changes lounge, our TV app
    breaks too, and we'd fix both with one change.
  - Chromecast path: **medium.** CASTV2 doesn't authenticate senders today, but the Google-owned
    YouTube receiver app is under Google's control: it can start requiring signed-in/linked-account
    senders or a tighter mdx handshake. If it does, the Chromecast row degrades to "doesn't work" with
    no fix available on our side. Ship it labelled experimental and keep it behind a Settings switch.
  - Also not to be ignored: casting YouTube to a **Google** device from an **unofficial** client is
    the part most likely to attract attention, which is another reason to sequence it last.

### 3.3 Go / no-go

- **TV (DIAL + lounge): GO.**
  The work is mostly a thin client over code and endpoints the app already speaks; zero new dependencies;
  no Google SDK; fits the "companion to SmartTube on TV" positioning.
- **Chromecast: feasible without the SDK, but DEFER the build** (do not start it with the TV slice; revisit after TV ships).
  Reasons: higher fragility (Google-controlled receiver), needs real Chromecast hardware to test
  (unlike TV, the owner hasn't listed one), adds an mDNS + TLS + protobuf stack with its own failure
  modes, and delivers value only to the subset of users with a Chromecast who don't also have a
  SmartTube TV. If, after TV ships, users ask for it, Milestone 3 is a contained addition (see §6).

## 4. UX

### 4.1 Entry points

1. **Cast icon in the player** (Modern chrome top-right next to CC/gear; Classic: the row of
   secondary buttons). Visible only when ≥1 receiver was ever found or the feature is enabled. Tap =
   picker sheet.
2. **Video long-press / "More" menu**: "Play on TV…" (sends the video from the start, or at the current
   position if it is the playing one). Works from Home, Search, Channel cards without opening the player.
3. **Mini-player bar** (design in `docs/design/mini-player.md`): while casting, the bar shows the TV
   state instead of local state; the cast icon appears on the bar too.
4. Settings > Remote control > "Send to TV" section (enable, forget TVs, "enter TV code").

### 4.2 Device picker

Bottom sheet (same visual language as the gear sheet): title "Play on…", rows:
- **This phone** (checkmark when local),
- discovered TVs by `friendlyName`, each with a "last used" badge, a spinner while connecting,
- "Link with TV code…" (manual 12-digit entry), "Can't see your TV?" help line (same Wi-Fi? AP isolation?
  Settings > Remote control on the TV).

Search runs while the sheet is open (SSDP ~3 s, repeated every ~10 s), multicast lock held only then.

### 4.3 States

- **Playing on <TV>**: the local player stops (engine released, no double audio). The player screen
  becomes a remote-control surface: poster, title, seekbar bound to TV position, play/pause, prev/next,
  volume, "Disconnect" and "Play on this phone" (hands the position back).
- **Mini-player**: shows "Playing on <TV>" with play/pause that sends lounge commands.
- **Background / lock screen:** the existing `MediaNotificationService` shows the *remote* state
  (title, play/pause, seek) and the MediaSession can be switched to remote playback with a
  `VolumeProvider` so hardware volume keys drive the TV volume (Android's standard mechanism, no
  library). Background audio on the phone is **off** while casting.
- **Failure:** TV disappeared → "Lost connection to <TV>" snackbar with Retry / Play here.
- **Not signed in:** casting works signed-out (the screen id is device-level, not account-level); TV
  keeps its own account history.

### 4.4 Interaction with existing features

- Phone's own receiver (`RemoteController`, if "Link with TV code" is enabled on the phone) must not
  be selected as a target; filter by our own UDN and use a **different** `id` for the sender session.
- Network-resume (`NetworkResumeHelper`) must be bypassed while casting (nothing local is buffering).
- Shorts: v1 does not cast Shorts' vertical layout; "Play on TV" on a Short sends the video id.
- Update notices/Anonymous stats: record only "cast used: yes/no" (no TV names) if stats are on.

## 5. Risks

| Risk | Impact | Mitigation |
|---|---|---|
| Lounge sender fields wrong/changed | No control | Milestone 0 pins them against our own receiver (we control both ends). Add a unit test with a recorded bind transcript, like `BindManagerTest` in MSC |
| AP client isolation / VLAN | "No TV found" | Manual TV code path (2.5) + help text |
| Android local-network permission on new target SDK | Discovery blocked | Declare + explain when `targetSdk` rises; track |
| Duplicate/zombie sessions (token expiry at 30 min) | Commands silently ignored | Refresh token before expiry; on `remoteDisconnected`/403 re-bind |
| Phone pairs with itself or another sender app | Confusing | Own-UDN filter, distinct device id |
| TV has Remote control off | TV found? No (DIAL server not started) | Picker help text names the TV setting; in-picker "Link with TV code" fallback |
| TV ignores unknown commands (`addVideo`) | Queue semantics weaker than official | Document: "Send as list" in v1; add receiver handler only if requested |
| Google tightens the Chromecast receiver | Chromecast row breaks | Experimental flag, last milestone |
| Receiver DIAL has no sender auth | Anyone on the LAN can launch | Out of scope, note for a hardening pass (an allow-list in the TV app) |
| Battery: multicast lock + discovery loops | Drain | Only while sheet open; stop on dismiss |
| Upstream merge conflicts | Cost per sync | All code in `stmobile/…/mobile/cast/`; no edit of `common/` or MSC submodule in v1 |

## 6. Milestones

**M0 — wire spike (½ day, throwaway).** Run our own TV build with Remote control + DIAL on; capture the
phone-side requests from the official YouTube app (or write the 5 curl calls from 2.6 by hand) against a
real TV; record `get_screen`, `bind`, and one command round-trip. Output: confirmed field list
replacing every *(to confirm with a TV)* above. Gate for M1.

**M1 — smallest useful slice: "Send to TV" (TV only).**
- SSDP + DIAL launch + `get_screen` + token + bind + long-poll + `setPlaylist`/`play`/`pause`/`seekTo`.
- Entry: player cast icon + picker sheet + "Playing on <TV>" bar in the player; local playback stops
  on connect. Remember the last TV.
- No queue, no volume, no mini-player integration, no background notification yet.
- Size: ≈1,100–1,400 new lines + ≈300 UI, **4–5 dev-days**, plus one device-test round.

**M2 — remote control polish.** Volume (incl. VolumeProvider), prev/next, queue-as-list,
mini-player + notification integration, "Play on this phone", manual TV code, reconnect/backoff, long-press
"Play on TV…". ≈2–3 days.

**M3 — Chromecast (optional, experimental).** NsdManager `_googlecast._tcp`, CASTV2 over TLS, heartbeat,
LAUNCH YouTube, mdx `getMdxSessionStatus`/`setScreenId`, then reuse M1 lounge. ≈600 new lines, **2–3 days
+ needs a Chromecast to test**. Gated on M1/M2 success and on the owner having/lending a Chromecast.

Total for the recommended scope (M0+M1+M2): **≈1.5–2 working weeks including testing**.
With M3: +3 days.

## 7. Device test plan

Needs from the owner:
- a real **SmartTube TV build running on an Android TV / Fire TV / Shield** on the same Wi-Fi as the phone
  (not a guest/isolated network), with **Settings > Remote control** → "Link with TV code" and
  "Show in YouTube cast list (DIAL)" **both on** (and the overlay permission granted on Android 10+),
- the TV's name and its router (any AP isolation / mesh "multicast optimisation" switch noted),
- a phone on Android 13+ and, if possible, an older one (Android 7 `Phone_API24` AVD can only check
  UI, not Wi-Fi discovery),
- for M3 only: a Chromecast (or Google TV) with the stock YouTube app.

Steps (each pass/fail, with `adb logcat` tag `Cast*`):
1. Cold start the phone app, open a video, tap Cast: picker lists the TV by name within 3 s.
2. Pick the TV: TV wakes/foregrounds SmartTube; phone shows "Playing on <TV>"; the video starts on the TV
   within ~5 s at the phone's current position (± 2 s).
3. Pause/play from the phone: TV pauses/plays; phone UI follows the TV state within 1 s.
4. Seek on the phone: TV jumps; seekbar on the phone tracks TV position.
5. Pause/seek from the TV remote: phone UI reflects it.
6. Next/previous (M2): TV changes; phone shows the new title.
7. Volume buttons on the phone change the TV volume (M2).
8. Turn the phone screen off for 2 min: control still works after wake (M2: notification controls too).
9. Kill the phone app, reopen: it offers "Resume on <TV>" or shows "TV playing" (nowPlaying) and can re-bind.
10. Switch Wi-Fi off/on on the phone for 10 s: session reconnects (or shows Retry); no zombie playback.
11. Switch the TV to a different video from the TV's own UI: phone updates.
12. Disconnect from the phone: TV stops (or keeps playing per setting); local player returns.
13. Router with AP isolation (or TV on a different VLAN): picker shows the "Can't see your TV?" help and
    **manual TV code** works.
14. TV with Remote control off: picker doesn't list it; help text points to the TV setting.
15. Phone with its own "Link with TV code" enabled: phone does not appear as a target in its own picker.
16. Lounge token expiry: leave connected 35 min; commands still work (refresh).
17. M3: Chromecast appears in the picker; pick it; YouTube launches there and plays; control works.
18. Battery spot check: picker open for 1 min, then closed: multicast lock released
    (`adb shell dumpsys wifi | findstr -i multicast`).

## 8. Decisions needed from the owner

1. **Approve TV-only M0→M2 and defer Chromecast?** *Recommend yes.* TV needs zero SDK and fits the
   companion positioning; Chromecast is a separate, higher-risk call later.
2. **Chromecast: what should the docs/matrix say?** *Recommend:* keep "not supported by design — would
   need Google's Cast SDK / Play Services" for the **SDK** route and add "possible later without the SDK
   (experimental), after TV ships". This is the wording I'd use in the matrix row once decided.
3. **Do we ship a Google Cast SDK / Play Services flavor at all?** *Recommend no, never.* Contradicts
   distribution and F-Droid rules and doubles release work.
4. **Is a hand-written sender in `stmobile` OK, no `common/` or MSC changes in v1?** *Recommend yes*
   (keeps upstream merges cheap). The only cost is that "add to queue" (`addVideo`) won't exist on the
   TV; fine for v1.
5. **Do you want an upstream receiver tweak later (accept `addVideo`, allow-list for DIAL launchers)?**
   *Recommend defer;* raise it upstream if the sender proves out.
6. **Who provides the hardware?** I need **one** SmartTube TV on the same Wi-Fi for M0/M1 testing (your
   own TV is fine). For M3, one Chromecast. *Recommend:* confirm which TV you'll test with before M0 starts.
7. **Name and placement of the feature:** "Play on TV" in menus + a cast-style icon in the player (matches
   what users expect), settings entry under Remote control. *Recommend as written in §4.*
8. **Stats:** OK to add a single "cast used" boolean to the opt-in anonymous stats? *Recommend yes,
   no TV names or IDs.*
