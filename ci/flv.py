import json, time, hashlib, collections, threading, urllib.request, urllib.parse
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Safari/537.36"
DID = "10000000000000000000000000001501"
H = {"User-Agent": UA, "Referer": "https://www.douyu.com/", "Cookie": f"dy_did={DID}; acf_did={DID}"}
def get(url, form=None):
    body = urllib.parse.urlencode(form).encode() if form else None
    return json.loads(urllib.request.urlopen(urllib.request.Request(url, body, H), timeout=20).read())
room = get("https://www.douyu.com/betard/252140")["room"]
rid = str(room["room_id"])
print("BG live", room.get("show_status"), room.get("videoLoop"), flush=True)
def md5(s): return hashlib.md5(s.encode()).hexdigest()
def play(rate, cdn):
    e = get(f"https://www.douyu.com/wgapi/livenc/liveweb/websec/getEncryption?did={DID}")["data"]
    t = str(int(time.time())); s = e["rand_str"]
    for _ in range(e["enc_time"]): s = md5(s + e["key"])
    auth = md5(s + e["key"] + ("" if e.get("is_special") == 1 else rid + t))
    r = get(f"https://www.douyu.com/lapi/live/getH5PlayV1/{rid}", {"enc_data": e["enc_data"], "tt": t, "did": DID, "auth": auth,
        "cdn": cdn, "rate": str(rate), "ver": "Douyu_new", "hevc": "0", "fa": "0", "ive": "0"})
    assert r.get("error") == 0, r.get("msg")
    return r["data"]
RATES = [96000,88200,64000,48000,44100,32000,24000,22050,16000,12000,11025,8000,7350]
def capture(label, url, seconds, out):
    try:
        r = urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": UA, "Referer": "https://www.douyu.com/"}), timeout=30)
        start = time.time(); buf = b""; pos = 13; audio = []; video = []; asc = None; raw = []
        while time.time() - start < seconds:
            chunk = r.read1(65536)
            if not chunk: break
            now = time.time() - start; buf += chunk
            while len(buf) - pos >= 11:
                typ = buf[pos] & 31; size = int.from_bytes(buf[pos+1:pos+4], "big")
                if len(buf) - pos < 11 + size + 4: break
                ts = int.from_bytes(buf[pos+4:pos+7], "big") | buf[pos+7] << 24
                d = buf[pos+11:pos+11+size]
                if typ == 8 and size > 2 and d[0] >> 4 == 10:
                    if d[1] == 0: asc = d[2:]
                    else: audio.append((now, ts)); raw.append((ts, bytes(d[2:])))
                elif typ == 9 and size > 5 and d[1] != 0: video.append((now, ts))
                pos += 11 + size + 4
            buf = buf[pos:]; pos = 0
        bits = int.from_bytes(asc, "big"); n = len(asc) * 8
        obj = bits >> (n-5); idx = (bits >> (n-9)) & 15; ch = (bits >> (n-13)) & 15
        rate = RATES[idx]; frame = (960 if obj == 2 and (bits >> (n-14)) & 1 else 1024) / rate
        lines = [f"{label}: asc={asc.hex()} object={obj} rate={rate} channels={ch}"]
        def report(name, a, v):
            wall = a[-1][0] - a[0][0]; ats = (a[-1][1] - a[0][1]) / 1000; smp = (len(a) - 1) * frame
            vts = (v[-1][1] - v[0][1]) / 1000
            lines.append(f"{label} {name}: wall={wall:.1f}s audio_ts={ats:.3f}s audio_samples={smp:.3f}s video_ts={vts:.3f}s video_frames={len(v)} samples/ts={smp/ats:.4f} ts/wall={ats/wall:.4f} samples/wall={smp/wall:.4f}")
        report("all", audio, video)
        report("after10s", [x for x in audio if x[0] > 10], [x for x in video if x[0] > 10])
        steps = collections.Counter(b[1]-a[1] for a, b in zip(audio, audio[1:]))
        lines.append(f"{label} audio ts steps (ms:count): {dict(steps.most_common(8))}")
        vsteps = collections.Counter(b[1]-a[1] for a, b in zip(video, video[1:]))
        lines.append(f"{label} video ts steps (ms:count): {dict(vsteps.most_common(6))}")
        lines.append(f"{label} first audio ts {[t for _, t in audio[200:230]]}")
        dup = [i for i in range(1, len(raw)) if raw[i][0] == raw[i-1][0]]
        same = sum(1 for i in dup if raw[i][1] == raw[i-1][1])
        anyrep = sum(1 for i in range(1, len(raw)) if raw[i][1] == raw[i-1][1])
        gaps = collections.Counter(b - a for a, b in zip(dup, dup[1:]))
        lines.append(f"{label} frames={len(raw)} same_ts={len(dup)} of_which_identical_bytes={same} identical_neighbours_total={anyrep} spacing={dict(gaps.most_common(5))}")
        lines.append(f"{label} dup sizes (prev,this): {[(len(raw[i-1][1]), len(raw[i][1])) for i in dup[:10]]} head: {[(raw[i-1][1][:6].hex(), raw[i][1][:6].hex()) for i in dup[:4]]}")
        def pure_fill(b):
            bits = "".join(f"{x:08b}" for x in b)
            if bits[:3] != "110": return False
            n = int(bits[3:7], 2); at = 7
            if n == 15: n += int(bits[7:15], 2) - 1; at = 15
            at += 8 * n
            return bits[at:at+3] == "111" and len(bits) - at - 3 < 8
        fill = [i for i in range(len(raw)) if pure_fill(raw[i][1])]
        lines.append(f"{label} pure_fill_frames={len(fill)} all_are_the_same_ts_ones={[i+1 for i in fill] == dup} audio_minus_fill={(len(raw)-len(fill)-1)*frame:.3f}s ts_span={(raw[-1][0]-raw[0][0])/1000:.3f}s payload_start={raw[fill[0]][1][:40].hex() if fill else None}")
        texts = []
        for i in fill:
            bits = "".join(f"{x:08b}" for x in raw[i][1])[15:]
            data = bytes(int(bits[k:k+8], 2) for k in range(0, len(bits) - 7, 8))
            texts.append(data)
        uniq = list(dict.fromkeys(texts))
        lines.append(f"{label} distinct_packets={len(uniq)} of {len(texts)}")
        for d in uniq[:3]: lines.append(f"{label} packet {d.hex()} TEXT {d.decode('latin1')!r}")
        out.extend(lines)
    except Exception as e:
        out.append(f"{label}: failed {type(e).__name__} {e}")
first = play(0, "")
cdns = [c["cdn"] for c in first.get("cdnsWithName", [])]
rates = [(q["rate"], q["name"]) for q in first.get("multirates", [])]
print("BG cdns", cdns, "current", first.get("rtmp_cdn"), "rates", [r for r, _ in rates], flush=True)
jobs = []
want = [(0, c) for c in cdns[:3]] + [(r, first.get("rtmp_cdn")) for r, _ in rates if r != 0][-2:]
results = []
for rate, cdn in want:
    try:
        d = play(rate, cdn)
        url = d["rtmp_url"] + "/" + d["rtmp_live"].replace("&amp;", "&")
        out = []; results.append(out)
        t = threading.Thread(target=capture, args=(f"[rate{rate} {cdn} {urllib.parse.urlparse(url).hostname}]", url, 20, out)); t.start(); jobs.append(t)
    except Exception as e:
        print("BG play failed", rate, cdn, e)
for t in jobs: t.join()
for out in results:
    for line in out: print("BG", line)
