"""详细日志和总开关。"""
exec(open("ci/lists.py").read().split('def swipe(left=True)')[0])
ROOM = f"am start -n {PKG}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'https://live.bilibili.com/21144080'"
def lines():
    return sh(f"run-as {PKG} cat files/play.log").splitlines()
def watch(seconds):
    sh(f"am force-stop {PKG}")
    sh(f"am start -n {PKG}/.MainActivity")
    time.sleep(40)  # 模拟器首次启动会重建一次界面
    sh(ROOM)
    time.sleep(seconds)
watch(75)
for line in lines():
    if "界面停顿" not in line:
        print("BG log", line)
sh("input keyevent KEYCODE_BACK")
time.sleep(5)
print("BG settings:", tap(r'text="设置"'))
time.sleep(3)
for _ in range(5):
    sh("input swipe 500 1800 500 400 200")
    time.sleep(1)
print("BG view:", tap(r'text="查看"'))
time.sleep(4)
big("1-log-on")
print("BG switch:", tap(r'checkable="true"[^>]*checked="true"'))
time.sleep(2)
big("2-log-off")
before = len(lines())
watch(30)
after = lines()
print("BG off: before", before, "after", len(after))
for line in after[before:]:
    print("BG new", line)
for line in adb("logcat", "-b", "crash", "-d").splitlines():
    if "nlive" in line or "Exception" in line:
        print("BG crash:", line[:200])
