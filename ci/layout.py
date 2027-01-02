"""按 360dp 宽的手机截图看布局。"""
exec(open("ci/background.py").read().split('def flag(step)')[0].replace("APK, LINK = sys.argv[1], sys.argv[2]", "APK, LINK = sys.argv[1], 'https://www.douyu.com/9999'"))

sh("wm density 480")
sh("settings put secure immersive_mode_confirmations confirmed")
for i, link in enumerate(["https://www.douyu.com/9999", "https://live.bilibili.com/21144080"]):
    LINK = link
    open_room()
    if i == 0: open_room()
    picture(f"portrait{i}")
    print("BG full:", tap(r'content-desc="全屏"'))
    time.sleep(3)
    sh("input tap 500 500")
    time.sleep(1)
    picture(f"full{i}")
    sh("input keyevent KEYCODE_BACK")
    time.sleep(3)
