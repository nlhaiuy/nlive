"""只检查屏幕常亮：播放、暂停、断网停下、未开播各是什么状态。"""
import re, sys, time
exec(open("ci/background.py").read().split('def flag(step)')[0].replace("APK, LINK = sys.argv[1], sys.argv[2]", "APK, LINK = sys.argv[1], 'https://live.bilibili.com/21144080'"))

def flag(step):
    dump = sh("dumpsys window windows")
    on = any("KEEP_SCREEN_ON" in block for block in dump.split("Window #") if PKG in block.split("\n")[0])
    texts = [t for n in nodes() for t in re.findall(r' text="(主播未开播|已停止|重试|[^"]*失败[^"]*)"', n)]
    print(f"BG screen-on {step}: {on} audio={audio()} 画面提示={texts}", flush=True)

open_room()
time.sleep(10)
flag("playing")
sh("input keyevent KEYCODE_MEDIA_PAUSE"); time.sleep(5)
flag("paused")
sh("input keyevent KEYCODE_MEDIA_PLAY"); time.sleep(15)
flag("resumed")
sh("svc wifi disable; svc data disable"); time.sleep(150)
flag("network lost")
sh("svc wifi enable; svc data enable"); time.sleep(10)
for link in ["https://www.douyu.com/288016", "https://live.bilibili.com/5440", "https://live.bilibili.com/1", "https://www.huya.com/lck"]:
    LINK = link
    open_room()
    flag("room " + link)
