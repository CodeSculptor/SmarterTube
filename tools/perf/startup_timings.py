#!/usr/bin/env python3
"""Start-up timings for an installed SmarterTube build, over adb.

Each run force-stops the app, cold starts it from the launcher, then taps a video card on Home.
The screen is recorded on the device and the times are read from the video frames:

  cold start    `am start -W` TotalTime: launch to the first frame of Home (may still be empty)
  screen ready  start of the launch animation to Home cards with thumbnails on screen
  first frame   tap on a card to the first picture in the player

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


def detail(frame):
    """How much picture is in the content area: near zero for blank or loading screens."""
    h = frame.shape[0]
    return float(np.mean(np.abs(np.diff(frame[int(h * .10):int(h * .88)], axis=1))))


def screen_ready(data):
    """Indexes of (launch animation start, Home filled)."""
    start = next((i for i in range(1, len(data)) if changed(data[i], data[0]) > .10), None)
    if start is None:
        return None, None
    levels = [detail(f) for f in data]
    final = levels[-1]
    blank = next((i for i in range(start, len(data)) if levels[i] < .3 * final), None)
    if blank is None:
        return start, None
    return start, next((i for i in range(blank, len(data)) if levels[i] >= .6 * final), None)


def first_picture(data, tap, scale, video_top, video_height):
    """Indexes of (tap visible, first video picture)."""
    x, y = int(tap[0] * scale), int(tap[1] * scale)
    area = (slice(max(0, y - 6), y + 6), slice(max(0, x - 6), x + 6))
    start = next((i for i in range(1, len(data)) if changed(data[i][area], data[0][area]) > .10), None)
    if start is None:
        return None, None
    top, bottom = int(video_top * scale), int((video_top + video_height) * scale)
    went_dark = False
    for i in range(start, len(data)):
        video = data[i][top:bottom]
        if np.mean(video < 40) > .85:
            went_dark = True
        elif went_dark and np.mean(video > 40) > .35:
            return start, i
    return start, None


def save_frame(video, seconds, png):
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", "%.3f" % max(0, seconds - .001), "-i", video,
                    "-frames:v", "1", png])


def find_card(dev):
    dev.sh("uiautomator dump /sdcard/st_timing.xml")
    xml = dev.sh("cat /sdcard/st_timing.xml")
    for node in ET.fromstring(xml[xml.index("<hierarchy"):]).iter("node"):
        if node.get("resource-id") == PKG + ":id/card_thumb":
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
            if x2 - x1 > y2 - y1 > 100:  # a whole landscape card, not a Short
                return (x1 + x2) // 2, (y1 + y2) // 2
    raise RuntimeError("no video card on screen; pass --tap X,Y")


def summarise(name, values):
    if not values:
        return "%-15s no samples" % name
    return "%-15s median %6.0f ms   p90 %6.0f ms   min %6.0f   max %6.0f   n=%d" % (
        name[:-3], np.median(values), np.percentile(values, 90), min(values), max(values), len(values))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--serial", required=True)
    ap.add_argument("--runs", type=int, default=20)
    ap.add_argument("--out", default=None, help="where to keep results (default: a new temp folder)")
    ap.add_argument("--tap", help="card position in screen pixels, X,Y (default: found on screen)")
    ap.add_argument("--settle", type=int, default=15, help="seconds of recording for the cold start")
    args = ap.parse_args()

    out = args.out or tempfile.mkdtemp(prefix="st-timings-")
    os.makedirs(out, exist_ok=True)
    dev = Device(args.serial)
    sizes = re.findall(r"(\d+)x(\d+)", dev.sh("wm size"))
    if not sizes:
        sys.exit("cannot reach device " + args.serial)
    width, height = map(int, sizes[-1])
    status = re.search(r"type=(?:ITYPE_STATUS_BAR|statusBars).*?frame=\[0,0\]\[\d+,(\d+)\]", dev.sh("dumpsys window"))
    density = int(re.findall(r"\d+", dev.sh("wm density"))[-1])
    video_top = int(status.group(1)) if status else 24 * density // 160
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
                if total and "Status: ok" in launch:
                    row["cold_start_ms"] = int(total.group(1))
                pts, data = frames(video)
                start, ready = screen_ready(data)
                if ready is not None:
                    row["screen_ready_ms"] = round((pts[ready] - pts[start]) * 1000)
                    save_frame(video, pts[ready], os.path.join(out, "start-%02d-ready.png" % run))

                dev.require_app()
                tap = tuple(map(int, args.tap.split(","))) if args.tap else find_card(dev)
                dev.require_app()
                video = os.path.join(out, "play-%02d.mp4" % run)
                dev.record(15, record_size, lambda: dev.sh("input tap %d %d" % tap), video)
                pts, data = frames(video)
                start, picture = first_picture(data, tap, data.shape[2] / width, video_top, width * 9 // 16)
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
