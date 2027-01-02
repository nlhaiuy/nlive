"""按 360dp 宽的手机截图看布局。"""
exec(open("ci/background.py").read().split('def flag(step)')[0].replace("APK, LINK = sys.argv[1], sys.argv[2]", "APK, LINK = sys.argv[1], 'https://www.douyu.com/9999'"))

sh("wm density 480")
sh("settings put secure immersive_mode_confirmations confirmed")
def big(step):
    raw = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout
    image = Image.open(io.BytesIO(raw)).convert("RGB")
    image.thumbnail((720, 720))
    out = io.BytesIO()
    image.save(out, "JPEG", quality=75)
    print(f"IMG:{step}:" + base64.b64encode(out.getvalue()).decode(), flush=True)

LINK = "https://live.bilibili.com/21144080"
open_room()
open_room()
time.sleep(8)
big("hidden")
sh("input tap 400 750")
time.sleep(0.7)
big("shown1")
time.sleep(1.5)
big("shown2")
time.sleep(9)
sh("input tap 994 1057")
time.sleep(6)
sh("input tap 500 500")
time.sleep(1.5)
big("full")
print("BG done", flush=True)
