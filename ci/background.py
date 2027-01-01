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

sh(f"am force-stop {PKG}")
adb("uninstall", PKG)
print(adb("install", "-g", APK).strip())
prefs = ('<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map>'
         '<boolean name="background" value="true" /><boolean name="set_auto_update" value="false" /></map>')
open("live.xml", "w").write(prefs)
adb("push", "live.xml", "/data/local/tmp/live.xml")
sh(f"run-as {PKG} mkdir -p shared_prefs")
sh(f"run-as {PKG} cp /data/local/tmp/live.xml shared_prefs/live.xml")
adb("logcat", "-c")
home()
report("idle", 10)
sh(f"am start -n {PKG}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{LINK}'")
time.sleep(20)
report("playing")
dump = sh("dumpsys media_session")
for line in dump[max(dump.find("package=" + PKG), 0):].splitlines()[:14]:
    print("BG session:", line.strip()[:250])
def shot(step):
    with open(f"shot-{NAME}-{step}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
shot("playing")
for round in (1, 2, 3):
    home()
    report(f"home{round}", 12)
    report(f"home{round} later", 20)
    back_to_app()
    report(f"back{round}")
    shot(f"back{round}")
home()
time.sleep(5)
print("BG tapped stop:", stop_from_notification())
time.sleep(3)
sh("cmd statusbar collapse")
time.sleep(5)
report("stopped")
report("stopped later", 20)
back_to_app()
report("back after stop")
for line in adb("logcat", "-d").splitlines():
    if re.search(r"ExoPlayer|Playback error|FATAL|AndroidRuntime|MediaCodec.*(rror|xception)|AudioTrack.*rror|ANR in", line):
        print("BG log:", line[:220])
