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
import hashlib, time
_, spi = call("https://api.bilibili.com/x/frontend/finger/spi", FULL_UA)
cookie = f"buvid3={spi['data']['b_3']};buvid4={spi['data']['b_4']};"
mixin = [46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13,37,48,7,16,24,55,40,61,26,17,0,1,60,51,30,4,22,25,54,21,56,59,6,63,57,62,11,36,20,34,44,52]
_, nav = call("https://api.bilibili.com/x/web-interface/nav", FULL_UA, cookie)
raw = "".join(nav["data"]["wbi_img"][k].rsplit("/", 1)[1].split(".")[0] for k in ("img_url", "sub_url"))
key = "".join(raw[i] for i in mixin)[:32]
def signed(q):
    q += f"&wts={int(time.time())}"
    return q + "&w_rid=" + hashlib.md5((q + key).encode()).hexdigest()
for rid in ["21144080", "6", "1"]:
    status, body = call(f"{API}/xlive/web-room/v1/index/getInfoByRoom?{signed('room_id=' + rid)}", FULL_UA, cookie)
    d = body.get("data") or {}
    r, a = d.get("room_info") or {}, ((d.get("anchor_info") or {}).get("base_info") or {})
    print("BG byRoom", rid, status, {k: str(r.get(k))[:50] for k in ("room_id", "live_status", "title", "online", "live_start_time", "keyframe", "cover")}, a.get("uname"), str(a.get("face"))[:40])
    status, body = call(f"{API}/xlive/web-room/v1/index/getH5InfoByRoom?room_id={rid}", FULL_UA, cookie)
    print("BG h5", rid, status, sorted((body.get("data") or {}).keys())[:12])
    status, body = call(f"{API}/xlive/web-room/v2/index/getRoomPlayInfo?room_id={rid}&protocol=0,1&format=0,1,2&codec=0&qn=10000&platform=web", FULL_UA, cookie)
    d = body.get("data") or {}
    print("BG play", rid, status, d.get("room_id"), d.get("live_status"), bool(d.get("playurl_info")))
