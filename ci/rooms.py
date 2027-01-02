"""按应用进房间的顺序请求 B站接口，对比不同请求头的结果。"""
import json, urllib.request, urllib.error
APP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0 Safari/537.36"
FULL_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
API = "https://api.live.bilibili.com"
def call(url, ua, cookie=""):
    h = {"User-Agent": ua, "Referer": "https://live.bilibili.com/"}
    if cookie: h["Cookie"] = cookie
    try:
        with urllib.request.urlopen(urllib.request.Request(url, headers=h), timeout=15) as r:
            body = json.load(r)
            return f"{r.status} code={body.get('code')}", body
    except urllib.error.HTTPError as e:
        return str(e.code), {}
    except Exception as e:
        return repr(e)[:80], {}
_, spi = call("https://api.bilibili.com/x/frontend/finger/spi", FULL_UA)
buvid = "buvid3=" + spi["data"]["b_3"]
for label, ua, cookie in [("app", APP_UA, ""), ("app+buvid", APP_UA, buvid), ("full-ua", FULL_UA, ""), ("full-ua+buvid", FULL_UA, buvid)]:
    status, init = call(f"{API}/room/v1/Room/room_init?id=21144080", ua, cookie)
    out = [f"room_init={status}"]
    d = init.get("data") or {}
    rid, uid = d.get("room_id", 21144080), d.get("uid", 1)
    for name, url in [("get_info", f"{API}/room/v1/Room/get_info?room_id={rid}"),
                      ("master", f"{API}/live_user/v1/Master/info?uid={uid}"),
                      ("playinfo", f"{API}/xlive/web-room/v2/index/getRoomPlayInfo?room_id={rid}&protocol=0,1&format=0,1,2&codec=0&qn=10000&platform=web")]:
        out.append(f"{name}={call(url, ua, cookie)[0]}")
    print("BG", label, *out, flush=True)
