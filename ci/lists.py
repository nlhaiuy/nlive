"""放几个关注和分组，按 360dp 宽截关注页。"""
exec(open("ci/layout.py").read().split('LINK = "https://live.bilibili.com/21144080"\nopen_room')[0].split('sh("wm density 480")')[0])
sh("wm density 440")
prefs = ('<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map>'
         '<string name="follows">douyu:9999,bili:21144080,douyu:288016,bili:5440,bili:1,douyu:6979222</string>'
         '<string name="groups">{"douyu:9999":"游戏"}</string>'
         '<boolean name="set_auto_update" value="false" /></map>')
open("live.xml", "w").write(prefs)
adb("push", "live.xml", "/data/local/tmp/live.xml")
sh(f"run-as {PKG} cp /data/local/tmp/live.xml shared_prefs/live.xml")

def big(step):
    raw = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout
    image = Image.open(io.BytesIO(raw)).convert("RGB")
    image.thumbnail((720, 720))
    out = io.BytesIO()
    image.save(out, "JPEG", quality=75)
    print(f"IMG:{step}:" + base64.b64encode(out.getvalue()).decode(), flush=True)

sh(f"am force-stop {PKG}")
sh(f"am start -n {PKG}/.MainActivity")
time.sleep(25)
big("live")
print("BG offline:", tap(r'text="未开播[^"]*"'))
time.sleep(6)
big("offline")
sh(f"am force-stop {PKG}")
sh(f"am start -n {PKG}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'https://www.douyu.com/9999'")
time.sleep(20)
sh("input keyevent KEYCODE_BACK")
time.sleep(5)
print("BG history:", tap(r'content-desc="观看历史"'))
time.sleep(8)
big("history")
print("BG home:", tap(r'text="推荐"'))
time.sleep(10)
big("home")
