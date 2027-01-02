"""进斗鱼 252140 直播间放几分钟，取播放日志。"""
exec(open("ci/background.py").read().split('def flag(step)')[0].replace("APK, LINK = sys.argv[1], sys.argv[2]", "APK, LINK = sys.argv[1], 'https://www.douyu.com/252140'"))

open_room()
open_room()
sh(f"run-as {PKG} rm -f files/play.log")
open_room()
time.sleep(240)
print("BG audio:", audio(), "state:", state(), flush=True)
picture("room")
for line in sh(f"run-as {PKG} cat files/play.log").splitlines():
    print("BG log", line[:170])
for line in adb("logcat", "-b", "crash", "-d").splitlines():
    if "nlive" in line:
        print("BG crash:", line[:200])
