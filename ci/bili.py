"""B站：进房间、弹幕、关注、推荐、搜索。"""
exec(open("ci/lists.py").read().split('def swipe(left=True)')[0].replace('douyu:9999,bili:21144080,douyu:288016,bili:5440,bili:1,douyu:6979222', 'bili:21144080,bili:6,bili:1,bili:5440'))
sh(f"am force-stop {PKG}")
sh(f"am start -n {PKG}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'https://live.bilibili.com/21144080'")
time.sleep(30)
big("room")
print("BG audio:", audio())
for line in sh(f"run-as {PKG} cat files/play.log").splitlines():
    if any(w in line for w in ("打开", "清晰度", "连接线路", "起播", "失败", "出错", "412")):
        print("BG log", line)
sh("input keyevent KEYCODE_BACK")
time.sleep(10)
big("follows")
print("BG recommend:", tap(r'text="推荐"'))
time.sleep(12)
big("recommend")
print("BG search:", tap(r'text="搜索"'))
time.sleep(4)
sh("input tap 500 400")
time.sleep(2)
sh("input text dota")
sh("input keyevent KEYCODE_ENTER")
time.sleep(12)
big("search")
for line in adb("logcat", "-b", "crash", "-d").splitlines():
    if "nlive" in line:
        print("BG crash:", line[:200])
for line in adb("logcat", "-d", "-s", "NLPROBE").splitlines()[-6:]:
    print("BG err:", line[-200:])
