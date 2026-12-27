#!/usr/bin/env python3
"""Start-up timings for an installed SmarterTube build, over adb.

Each run force-stops the app, cold starts it from the launcher, then taps a video card on Home.
The screen is recorded on the device and the times are read from the video frames:

  cold start    `am start -W` TotalTime: launch to the first frame of Home (may still be empty)
  screen ready  launch to the thumbnail of the card about to be tapped being on screen
  first frame   tap on a card to the first picture in the player

System animations are turned off while it runs, so none of the times include a window transition.

Usage:
  python tools/perf/startup_timings.py --serial <serial> [--runs 20] [--out <dir>] [--tap X,Y]

Needs adb, ffmpeg and ffprobe, and Python with numpy and Pillow.
Before running: unlock the device in portrait, answer any first-run or "What's new" dialog, and
leave the app on a Home section with ordinary (landscape thumbnail) video cards. On a shared test
phone take its lock first. Tapped videos play, so they go into a signed-in account's history.

The frame PNGs saved in --out show what was counted as "ready" and "first frame": look at a few.
"""
import argparse
import csv
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

import numpy as np
from PIL import Image

PKG = "com.codesculptor.smartertube"
ACTIVITY = "com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity"
REMOTE = "/sdcard/st_timing.mp4"
METRICS = ("cold_start_ms", "screen_ready_ms", "first_frame_ms")


def find_adb():
    sdk = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME") \
        or os.path.expanduser("~/AppData/Local/Android/Sdk")
    return shutil.which("adb") or os.path.join(sdk, "platform-tools", "adb")


class Device:
    def __init__(self, serial):
        self.base = [find_adb(), "-s", serial]

    def run(self, *args, timeout=90):
        r = subprocess.run(self.base + list(args), capture_output=True, timeout=timeout)
        return r.stdout.decode("utf-8", "replace")

    def sh(self, command, timeout=90):
        return self.run("shell", command, timeout=timeout)

    def focus(self):
        m = re.search(r"mCurrentFocus=.*", self.sh("dumpsys window | grep mCurrentFocus"))
        return m.group(0) if m else ""

    def require_app(self):
        focus = self.focus()
        if PKG not in focus:
            raise RuntimeError("the app is not in front (locked screen or a system dialog?): " + focus)

    def record(self, seconds, size, action, local):
        """Records the screen while running action(); returns action's result."""
        self.sh("rm -f " + REMOTE)
        proc = subprocess.Popen(self.base + ["shell", "screenrecord", "--bit-rate", "8000000",
                                             "--size", "%dx%d" % size, "--time-limit", str(seconds), REMOTE])
        try:
            time.sleep(1.5)
            result = action()
            proc.wait(timeout=seconds + 30)
        finally:
            if proc.poll() is None:
                proc.kill()
        time.sleep(0.5)
        self.run("pull", REMOTE, local)
        return result


def frames(path, width=180):
    """Grayscale frames and their timestamps. screenrecord only writes a frame when the screen changes."""
    probe = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "v", "-show_entries",
                            "stream=width,height:frame=best_effort_timestamp_time", "-of", "csv=p=0", path],
                           capture_output=True, text=True, check=True).stdout.split()
    w, h = [int(x) for x in next(l for l in probe if "," in l.strip(",")).split(",")[:2]]
    pts = [float(l.strip(",")) for l in probe if "," not in l.strip(",")]
    height = int(round(h * width / w / 2)) * 2
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-fps_mode", "passthrough", "-vf",
                          "scale=%d:%d,format=gray" % (width, height), "-f", "rawvideo", "-"],
                         capture_output=True, check=True).stdout
    data = np.frombuffer(raw, np.uint8).reshape(-1, height, width).astype(np.int16)
    n = min(len(pts), len(data))
    return pts[:n], data[:n]


def changed(a, b):
    return float(np.mean(np.abs(a - b) > 20))


def home_and_ready(data, title_rows, card, scale):
    """Indexes of (first frame of Home, the tapped card's thumbnail painted)."""
    final = data[-1]
    bar = slice(int(title_rows[0] * scale), int(title_rows[1] * scale) + 1)
    ink = np.abs(final[bar] - np.median(final[bar])) > 40  # the letters of the title
    x, y, r = int(card[0] * scale), int(card[1] * scale), max(4, int(100 * scale))
    patch = (slice(y - r, y + r), slice(x - r, x + r))
    if not ink.any() or np.std(final[patch]) < 8:  # still a flat placeholder at the end
        return None, None
    home = next((i for i in range(len(data))
                 if np.mean(np.abs(data[i][bar] - final[bar])[ink] < 30) > .8), None)
    if home is None:
        return None, None
    return home, next((i for i in range(home, len(data))
                       if np.mean(np.abs(data[i][patch] - final[patch])) < 12), None)


def first_picture(data, tap, scale, video_height):
    """Indexes of (tap visible, first video picture)."""
    x, y = int(tap[0] * scale), int(tap[1] * scale)
    area = (slice(max(0, y - 6), y + 6), slice(max(0, x - 6), x + 6))
    start = next((i for i in range(1, len(data)) if changed(data[i][area], data[0][area]) > .10), None)
    if start is None:
        return None, None
    bottom = int(video_height * scale)
    went_dark = False
    for i in range(start, len(data)):
        video = data[i][:bottom]
        if np.mean(video < 40) > .85:
            went_dark = True
        elif went_dark and np.mean(video > 16) > .15:  # low bar: a night scene is mostly near black
            return start, i
    return start, None


def save_frame(video, seconds, png):
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", "%.3f" % max(0, seconds - .001), "-i", video,
                    "-frames:v", "1", png])


def find_card(dev):
    """Centre of the first video card, and the top and bottom of the toolbar title."""
    dev.sh("uiautomator dump /sdcard/st_timing.xml")
    xml = dev.sh("cat /sdcard/st_timing.xml")
    nodes = ET.fromstring(xml[xml.index("<hierarchy"):]).iter("node")
    boxes = [(n.get("resource-id"), n.get("text"), list(map(int, re.findall(r"\d+", n.get("bounds")))))
             for n in nodes]
    for name, _, (x1, y1, x2, y2) in boxes:
        if name != PKG + ":id/card_thumb" or not x2 - x1 > y2 - y1 > 100:  # not a Short or a cut-off card
            continue
        # A length badge marks a single video, as opposed to a mix, album or playlist.
        if any(n == PKG + ":id/card_duration" and re.match(r"\d+(:\d\d)+$", t or "")
               and x1 < b[0] < x2 and y1 < b[1] < y2 for n, t, b in boxes):
            title = next((b for n, _, b in boxes if n == PKG + ":id/toolbar_title"), None)
            if not title:
                raise RuntimeError("no toolbar title on screen")
            return ((x1 + x2) // 2, (y1 + y2) // 2), (title[1], title[3])
    raise RuntimeError("no video card on screen; pass --tap X,Y")


def summarise(name, values):
    if not values:
        return "%-15s no samples" % name[:-3]
    return "%-15s median %6.0f ms   p90 %6.0f ms   min %6.0f   max %6.0f   n=%d" % (
        name[:-3], np.median(values), np.percentile(values, 90), min(values), max(values), len(values))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--serial", required=True)
    ap.add_argument("--runs", type=int, default=20)
    ap.add_argument("--out", default=None, help="where to keep results (default: a new temp folder)")
    ap.add_argument("--tap", help="card position in screen pixels, X,Y (default: found on screen)")
    ap.add_argument("--settle", type=int, default=30, help="seconds of recording for the cold start")
    args = ap.parse_args()

    out = args.out or tempfile.mkdtemp(prefix="st-timings-")
    os.makedirs(out, exist_ok=True)
    dev = Device(args.serial)
    sizes = re.findall(r"(\d+)x(\d+)", dev.sh("wm size"))
    if not sizes:
        sys.exit("cannot reach device " + args.serial)
    width, height = map(int, sizes[-1])
    record_size = (width // 2 // 2 * 2, height // 2 // 2 * 2)
    component = PKG + "/" + ACTIVITY
    version = re.search(r"versionName=(\S+)", dev.sh("dumpsys package " + PKG))
    if not version:
        sys.exit(PKG + " is not installed")
    device = "%s %s, Android %s, %dx%d, app %s" % (
        dev.sh("getprop ro.product.manufacturer").strip(), dev.sh("getprop ro.product.model").strip(),
        dev.sh("getprop ro.build.version.release").strip(), width, height, version.group(1))
    print(device)
    print("results in " + out)

    touches = dev.sh("settings get system show_touches").strip()
    dev.sh("settings put system show_touches 1")
    scales = {}
    for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        scales[key] = dev.sh("settings get global " + key).strip()
        dev.sh("settings put global %s 0" % key)
    rows = []
    try:
        for run in range(1, args.runs + 1):
            row = {"run": run}
            try:
                dev.sh("am force-stop " + PKG)
                dev.sh("input keyevent KEYCODE_HOME")
                time.sleep(3)

                video = os.path.join(out, "start-%02d.mp4" % run)
                launch = dev.record(args.settle, record_size,
                                    lambda: dev.sh("am start -W -n " + component), video)
                total = re.search(r"TotalTime: (\d+)", launch)
                if total and "Status: ok" in launch and "LaunchState: WARM" not in launch:
                    row["cold_start_ms"] = int(total.group(1))
                dev.require_app()
                tap, title = find_card(dev)
                if args.tap:
                    tap = tuple(map(int, args.tap.split(",")))

                pts, data = frames(video)
                scale = data.shape[2] / width
                home, ready = home_and_ready(data, title, tap, scale)
                if ready is not None and "cold_start_ms" in row:
                    # Home's first frame is where the cold start time ends; add the wait for its contents.
                    row["screen_ready_ms"] = row["cold_start_ms"] + round((pts[ready] - pts[home]) * 1000)
                    save_frame(video, pts[ready], os.path.join(out, "start-%02d-ready.png" % run))

                dev.require_app()
                video = os.path.join(out, "play-%02d.mp4" % run)
                dev.record(20, record_size, lambda: dev.sh("input tap %d %d" % tap), video)
                if "Playback" not in dev.focus():
                    raise RuntimeError("the tap did not open the player: " + dev.focus())
                pts, data = frames(video)
                start, picture = first_picture(data, tap, data.shape[2] / width, width * 9 // 16)
                if picture is not None:
                    row["first_frame_ms"] = round((pts[picture] - pts[start]) * 1000)
                    save_frame(video, pts[picture], os.path.join(out, "play-%02d-frame.png" % run))
            except Exception as e:  # keep going; the missing values are counted in n
                row["error"] = str(e)
            rows.append(row)
            print("run %2d  %s" % (run, "  ".join("%s=%s" % (k, v) for k, v in row.items() if k != "run")))
    finally:
        dev.sh("am force-stop " + PKG)
        dev.sh("rm -f %s /sdcard/st_timing.xml" % REMOTE)
        if touches in ("0", "1"):
            dev.sh("settings put system show_touches " + touches)
        else:
            dev.sh("settings delete system show_touches")
        for key, value in scales.items():
            if value in ("", "null"):
                dev.sh("settings delete global " + key)
            else:
                dev.sh("settings put global %s %s" % (key, value))

    with open(os.path.join(out, "runs.csv"), "w", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=("run",) + METRICS + ("error",))
        writer.writeheader()
        writer.writerows(rows)
    summary = "\n".join([device] + [summarise(m, [r[m] for r in rows if m in r]) for m in METRICS])
    with open(os.path.join(out, "summary.txt"), "w") as f:
        f.write(summary + "\n")
    print("\n" + summary)


if __name__ == "__main__":
    main()
