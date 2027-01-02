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

def swipe(left=True):
    size = re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1]
    w, h = int(size[0]), int(size[1])
    a, b = (int(w * .85), int(w * .15)) if left else (int(w * .15), int(w * .85))
    sh(f"input swipe {a} {h * 6 // 10} {b} {h * 6 // 10} 250")

sh(f"am force-stop {PKG}")
sh(f"am start -n {PKG}/.MainActivity")
time.sleep(25)
big("1-live")
swipe()
time.sleep(4)
big("2-swiped-offline")
swipe(False)
time.sleep(4)
print("BG recommend:", tap(r'text="推荐"'))
time.sleep(10)
swipe()
time.sleep(12)
big("3-swiped-douyu")
print("BG huya:", tap(r'text="虎牙"'))
time.sleep(12)
big("4-tapped-huya")
print("BG search:", tap(r'text="搜索"'))
time.sleep(4)
sh("input tap 500 400")
time.sleep(2)
sh("input text dota")
sh("input keyevent KEYCODE_ENTER")
time.sleep(10)
big("5-search")
swipe()
time.sleep(12)
big("6-search-swiped")
for line in adb("logcat", "-b", "crash", "-d").splitlines():
    if "nlive" in line:
        print("BG crash:", line[:200])
