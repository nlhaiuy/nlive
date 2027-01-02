"""放一个直播间两分钟，看详细日志，再看日志页的开关。"""
exec(open("ci/lists.py").read().split('def swipe(left=True)')[0])
sh(f"am force-stop {PKG}")
sh(f"am start -n {PKG}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'https://live.bilibili.com/21144080'")
time.sleep(110)
for line in sh(f"run-as {PKG} cat files/play.log").splitlines():
    print("BG log", line)
print("BG menu:", tap(r'content-desc="更多"'))
time.sleep(3)
print("BG open:", tap(r'text="播放日志[^"]*"'))
time.sleep(4)
big("log")
for line in adb("logcat", "-b", "crash", "-d").splitlines():
    if "nlive" in line or "Exception" in line:
        print("BG crash:", line[:200])
