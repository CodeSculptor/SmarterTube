# Play on TV — device test script

Status of the feature: **IMPLEMENTED-UNVERIFIED.** The wire protocol (get_screen, bind as a remote, event
names) follows the receiver code we ship plus general protocol knowledge and has never run against a real
TV. Step 3 is therefore the one that decides whether everything else can pass.

## What you need

- A phone with this build (`stmobile`, debug or release-signed), on **Wi-Fi**.
- A **SmartTube TV** (Android TV / Fire TV / Shield) running a SmartTube release, on the **same Wi-Fi and
  subnet** as the phone. No guest network, no AP/client isolation, no VPN on the phone.
- Both devices need Internet (control goes through youtube.com).
- On the **TV**, SmartTube > **Settings > Remote control**:
  - **Show in YouTube cast list (DIAL)**: ON (this is what the phone discovers),
  - **Remote control** (link with TV code): ON (needed for step 12),
  - overlay permission granted if the TV asks (Android 10+), so the TV can open the player from the background.
- SmartTube open on the TV home screen or closed; either should work (step 4 checks both).
- Log capture: `adb logcat -s CastLounge CastController CastDiscovery` on the phone.
  Optionally on the TV: `adb logcat -s DialServer RemoteController`.

## Steps (pass / fail each; note the log line on a fail)

1. **Hidden without Wi-Fi.** Phone on mobile data only (Wi-Fi off), open a video, Modern player style,
   gear > the list has **no** "Play on TV" row. Turn Wi-Fi on: reopen the gear sheet, the row appears.
2. **Discovery.** Gear > **Play on TV**: the picker opens, says "Looking for TVs…", and within ~4 s lists
   the TV by name (`<device name> (SmartTube)`). With the TV's DIAL switch off the list stays empty and shows
   the "No TV found…" hint.
3. **First connect.** Tap the TV. Expect: "Connecting to <TV>…", the TV's SmartTube comes forward, the video
   starts on the TV within ~10 s at (about) the phone's position, the phone's video pauses and the
   **Playing on <TV>** screen opens. **If this fails, copy the `CastLounge` lines** (the HTTP codes for
   `bind` and `setPlaylist` show which request the server rejected).
4. **TV state when SmartTube was closed.** Repeat 3 after force-stopping SmartTube on the TV (Remote control
   service still running) and with the TV on another app. The TV should launch/bring SmartTube forward.
5. **Pause / play.** Tap play/pause on the phone: the TV pauses/plays, and the phone icon follows within ~1 s.
6. **Seek.** Drag the seek bar on the phone and release: the TV jumps there; the time label follows.
7. **TV-side changes.** Pause and seek with the TV remote: the phone screen updates (state and time) within ~2 s.
8. **Volume.** Move the volume slider: the TV volume changes. Change volume with the TV remote: the slider follows.
9. **Previous / next** (play a video from a playlist or with Up next on the TV): next/previous change the TV video.
   (For a single video, "next" plays the TV's autoplay pick; the phone may show only the poster for it.)
10. **Back keeps casting.** Press Back on the remote screen: the TV keeps playing; reopen via gear >
    "Playing on <TV>" and the screen resumes with the current state. Opening a second video on the phone and
    choosing Play on TV sends it to the same TV without the picker.
11. **Play on this phone.** Tap it: the remote screen closes, the phone resumes the video at (about) the TV's
    position, and the TV stops/ignores us.
12. **TV code.** In the picker choose **TV code…**, type the code from the TV (Settings > Remote control >
    Add device); it connects and plays like step 3. A wrong code shows "That code wasn't accepted".
13. **Stop casting.** Tap **Stop casting**: the TV stops the video and the phone returns to the player.
14. **Connection loss.** While casting, turn the phone's Wi-Fi off for ~20 s and on again. Either it reconnects
    on its own, or the screen closes with "Lost connection to the TV" (no hang, no crash).
15. **Long session.** Cast a long video and leave the remote screen open ~35 min: commands still work (token
    refresh).
16. **Phone as its own receiver.** With "Link with TV code" also ON on the phone, the phone must not show up
    as a target in its own picker (it only discovers other DIAL servers, so it may simply not appear).
17. **Stats boolean.** With anonymous stats ON, cast once; the next daily usage count sends `"cast":true`
    (visible in the stats worker log / `feature_days` table once the table is created); with stats OFF
    nothing is stored (`mobile_stats_prefs` has no `cast_used`).
18. **Multicast lock released.** With the picker closed: `adb shell dumpsys wifi | findstr -i multicast`
    shows no lock held by `com.codesculptor.smartertube`.

## Known gaps to report as such, not bugs

Classic player style has no Play on TV row; no long-press entry on cards; no mini-player / notification state
while casting; no queue ("add to queue"); Shorts are cast as a normal video; Chromecast is not supported.
