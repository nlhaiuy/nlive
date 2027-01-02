"""看 B站各个接口里封面相关的字段。"""
import hashlib, json, time, urllib.request
H = {"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0 Safari/537.36", "Referer": "https://live.bilibili.com/"}
def get(url, cookie=""):
    req = urllib.request.Request(url, headers={**H, "Cookie": cookie})
    return json.load(urllib.request.urlopen(req, timeout=15))
def show(name, item):
    keys = {k: str(v)[:90] for k, v in item.items() if any(w in k.lower() for w in ("cover", "frame", "area_name", "areaname", "cate_name"))}
    print("BG", name, json.dumps(keys, ensure_ascii=False), flush=True)
API = "https://api.live.bilibili.com"
buvid = get("https://api.bilibili.com/x/frontend/finger/spi")["data"]["b_3"]
cookie = "buvid3=" + buvid
def run(name, f):
    try:
        f(name)
    except Exception as e:
        print("BG", name, "失败", repr(e)[:150])
def recommend(name):
    mixin = [46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13,37,48,7,16,24,55,40,61,26,17,0,1,60,51,30,4,22,25,54,21,56,59,6,63,57,62,11,36,20,34,44,52]
    wbi = get("https://api.bilibili.com/x/web-interface/nav", cookie)["data"]["wbi_img"]
    raw = "".join(wbi[k].rsplit("/", 1)[1].split(".")[0] for k in ("img_url", "sub_url"))
    key = "".join(raw[i] for i in mixin)[:32]
    q = f"page=1&page_size=30&platform=web&sort=online&wts={int(time.time())}"
    d = get(f"{API}/xlive/web-interface/v1/second/getListByArea?{q}&w_rid={hashlib.md5((q + key).encode()).hexdigest()}", cookie)
    print("BG", name, "code", d["code"])
    for item in d["data"]["list"][:3]:
        show(name, item)
def area(name):
    d = get(f"{API}/room/v3/area/getRoomList?platform=web&parent_area_id=2&area_id=0&sort_type=online&page=1&page_size=5")
    for item in d["data"]["list"][:3]:
        show(name, item)
def search(name):
    d = get("https://api.bilibili.com/x/web-interface/search/type?search_type=live&keyword=dota&page=1", cookie)
    for item in d["data"]["result"]["live_room"][:3]:
        show(name, item)
def info(name):
    show(name, get(f"{API}/room/v1/Room/get_info?room_id=21144080")["data"])
for n, f in [("recommend", recommend), ("area", area), ("search", search), ("info", info)]:
    run(n, f)
