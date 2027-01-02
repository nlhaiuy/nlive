"""在模拟器里按用户的步骤操作，记录播放状态和流量。用法：background.py <apk> <直播间链接>"""
import re, subprocess, sys, time

APK, LINK = sys.argv[1], sys.argv[2]
NAME = APK.split("/")[-1].split(".")[0] + ("-douyu" if "douyu" in LINK else "-bili")
PKG = "com.nlhaiuy.nlive"

def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, text=True, errors="replace").stdout

def sh(cmd):
    return adb("shell", cmd)

def received():
    total = 0
    for line in sh("cat /proc/net/dev").splitlines()[2:]:
        name, data = line.split(":", 1)
        if name.strip() != "lo":
            total += int(data.split()[0])
    return total

def state():
    dump = sh("dumpsys media_session")
    at = dump.find("package=" + PKG)
    if at < 0:
        return "no-session"
    found = re.search(r"state=PlaybackState \{state=([A-Z_]*\(?\d+\)?), position=(\d+)", dump[at:])
    return found.group(1) if found else "unknown"

def audio():
    """系统里本应用的音频轨是否在出声。"""
    uid = re.search(r"userId=(\d+)|uid=(\d+)", sh(f"dumpsys package {PKG}"))
    uid = next(g for g in uid.groups() if g) if uid else "?"
    states = [m.group(1) for line in sh("dumpsys audio").splitlines()
              if "AudioPlaybackConfiguration" in line and f"u/pid:{uid}/" in line
              for m in [re.search(r"state:(\w+)", line)] if m]
    return ",".join(states) or "none"

def report(step, seconds=10):
    before = received()
    time.sleep(seconds)
    rate = (received() - before) / seconds / 1024
    service = "isForeground=true" in sh(f"dumpsys activity services {PKG}")
    top = re.search(r"(?:topResumedActivity|mResumedActivity).*? ([\w.]+)/", sh("dumpsys activity activities"))
    print(f"BG {step}: audio={audio()} state={state()} rate={rate:.0f}KB/s service={service} front={top.group(1) if top else '?'}", flush=True)

def home():
    sh("input keyevent KEYCODE_HOME")

def back_to_app():
    sh(f"am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n {PKG}/.MainActivity")

def nodes():
    sh("uiautomator dump /sdcard/ui.xml")
    return re.findall(r"<node [^>]*?>", sh("cat /sdcard/ui.xml"))

def tap(pattern):
    for node in nodes():
        if re.search(pattern, node):
            l, t, r, b = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
            sh(f"input tap {(l + r) // 2} {(t + b) // 2}")
            return True
    return False

def stop_from_notification():
    sh("cmd statusbar expand-notifications")
    time.sleep(3)
    for _ in range(3):
        if tap(r'text="(停止|STOP|Stop)"'):
            return True
        # 通知收着的时候先展开
        tap(r'content-desc="(Expand|展开)[^"]*"')
        time.sleep(2)
    for node in nodes():
        text = re.search(r' text="([^"]+)"', node)
        if text:
            print("BG ui:", text.group(1))
    return False

import base64, io
from PIL import Image

def picture(step):
    raw = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout
    image = Image.open(io.BytesIO(raw)).convert("RGB")
    image.thumbnail((420, 420))
    out = io.BytesIO()
    image.save(out, "JPEG", quality=70)
    print(f"IMG:{NAME}-{step}:" + base64.b64encode(out.getvalue()).decode(), flush=True)

def press_play():
    # 控制栏会自动收起，先点一下画面
    if not tap(r'content-desc="播放"'):
        size = re.search(r"(\d+)x(\d+)", sh("wm size"))
        w = int(size.group(1))
        sh(f"input tap {w // 2} {w // 4}")
        time.sleep(1)
        return tap(r'content-desc="播放"')
    return True

def open_room():
    sh(f"am force-stop {PKG}")
    sh(f"am start -n {PKG}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{LINK}'")
    time.sleep(25)

sh("settings put global hide_error_dialogs 1")
tap(r'text="Close app"')
time.sleep(20)
sh(f"am force-stop {PKG}")
adb("uninstall", PKG)
print(adb("install", "-g", APK).strip())
prefs = ('<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map>'
         '<boolean name="background" value="true" /><boolean name="set_auto_update" value="false" /></map>')
open("live.xml", "w").write(prefs)
adb("push", "live.xml", "/data/local/tmp/live.xml")
sh(f"run-as {PKG} mkdir -p shared_prefs")
sh(f"run-as {PKG} cp /data/local/tmp/live.xml shared_prefs/live.xml")
def dump_log(step):
    print(f"===== play.log {step}")
    for line in sh(f"run-as {PKG} cat files/play.log").splitlines():
        print("PLOG " + line)

def flag(step):
    dump = sh("dumpsys window windows")
    on = any("KEEP_SCREEN_ON" in block for block in dump.split("Window #") if PKG in block.split("\n")[0])
    print(f"BG screen-on {step}: {on} audio={audio()}", flush=True)

def tap_video():
    size = re.search(r"(\d+)x(\d+)", sh("wm size"))
    w = int(size.group(1))
    sh(f"input tap {w // 2} {w // 2}")
    time.sleep(1)

open_room()
report("playing", 35)
flag("playing")
picture("portrait")
tap(r'content-desc="更多"')
time.sleep(2)
picture("menu")
print("BG info:", tap(r'text="播放信息"'))
time.sleep(4)
picture("info")
tap(r'text="点这里关闭"')
time.sleep(1)
print("BG sleep:", tap(r'text="定时"'))
time.sleep(2)
picture("sleep")
sh("input keyevent KEYCODE_BACK")
time.sleep(2)
tap_video()
print("BG pause:", tap(r'content-desc="暂停"'))
time.sleep(5)
flag("paused")
tap_video()
print("BG play:", press_play())
time.sleep(15)
flag("resumed")
print("BG full:", tap(r'content-desc="全屏"'))
time.sleep(3)
tap_video()
picture("full")
sh("input keyevent KEYCODE_BACK")
time.sleep(3)
# 断网一阵造成卡顿
sh("svc wifi disable; svc data disable")
time.sleep(40)
picture("outage")
sh("svc wifi enable; svc data enable")
time.sleep(30)
report("after outage")
flag("after outage")
sh("input keyevent KEYCODE_BACK")
time.sleep(3)
dump_log("end")
tap(r'text="设置"')
time.sleep(2)
for _ in range(4):
    sh("input swipe 500 1800 500 400 200")
    time.sleep(1)
for node in nodes():
    if 'text="查看"' in node:
        break
print("BG open log:", tap(r'text="查看"'))
time.sleep(3)
picture("log")

for line in adb("logcat", "-b", "all", "-d").splitlines():
    if re.search(r"wm_(relaunch|destroy|on_create|create)\w*.*nlive|FATAL EXCEPTION|ANR in com\.nlhaiuy|Force finishing.*nlive", line):
        print("BG ev:", line[:220])
