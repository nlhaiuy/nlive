package com.nlhaiuy.nlive.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** 非官方接口，B站改版后可能需要调整。 */
object Bilibili : LivePlatform {
    override val key = "bili"
    override val name = "B站"

    private const val API = "https://api.live.bilibili.com"
    internal val headers = mapOf(
        // 要用完整的浏览器标识，写得不全会被风控拒绝
        "User-Agent" to DESKTOP_UA,
        "Referer" to "https://live.bilibili.com/"
    )

    /** 登录后的 Cookie，仅用于取播放地址。 */
    @Volatile
    var login = ""

    override fun danmaku(roomId: String) = bilibiliDanmaku(roomId).flowOn(Dispatchers.IO)

    /** 游客身份，申请一次后一直用；每次请求都换新的像脚本。 */
    @Volatile
    private var identity: Pair<String, String>? = null

    private fun identity(): Pair<String, String> = identity ?: synchronized(this) {
        identity ?: request("https://api.bilibili.com/x/frontend/finger/spi", null).let {
            (it.getString("b_3") to it.optString("b_4")).also { pair -> identity = pair }
        }
    }

    internal fun buvid(): String = identity().first

    internal fun guestCookie(): String = identity().let { "buvid3=${it.first};buvid4=${it.second};" }

    /** 取播放地址用：登录过就带上登录信息。 */
    private fun userCookie(): String = when {
        login.isEmpty() -> guestCookie()
        "buvid3" in login -> login
        else -> "${login.trimEnd(';', ' ')};${guestCookie()}"
    }

    private val mixin = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35, 27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39,
        12, 38, 41, 13, 37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4, 22, 25, 54, 21, 56, 59, 6, 63,
        57, 62, 11, 36, 20, 34, 44, 52
    )

    @Volatile
    private var wbiKey = ""
    private var wbiAt = 0L

    private fun wbiKey(): String {
        if (wbiKey.isNotEmpty() && System.currentTimeMillis() - wbiAt < 3600_000) return wbiKey
        val wbi = get("https://api.bilibili.com/x/web-interface/nav", allow = -101).getJSONObject("wbi_img")
        val raw = listOf("img_url", "sub_url").joinToString("") {
            wbi.getString(it).substringAfterLast('/').substringBefore('.')
        }
        wbiAt = System.currentTimeMillis()
        return mixin.map { raw[it] }.joinToString("").take(32).also { wbiKey = it }
    }

    /** 给参数加 WBI 签名，参数需按名称排好序。游客访问 nav 返回 -101，但仍带有密钥。 */
    internal fun signed(query: String): String {
        val full = "$query&wts=${System.currentTimeMillis() / 1000}"
        return "$full&w_rid=${md5(full + wbiKey())}"
    }

    private fun image(url: String) = when {
        url.startsWith("//") -> "https:$url"
        else -> url.replace("http://", "https://")
    }

    /** 直播中的房间用直播画面截图做封面，取不到再用主播上传的封面。 */
    private fun liveCover(item: JSONObject, frame: String = "system_cover") = image(
        item.optString(frame).ifEmpty { item.optString("user_cover").ifEmpty { item.optString("cover") } }
    )

    override suspend fun recommend(page: Int): List<Room> = withContext(Dispatchers.IO) {
        val query = signed("page=$page&page_size=30&platform=web&sort=online")
        get("/xlive/web-interface/v1/second/getListByArea?$query").optJSONArray("list").objects()
            .map {
                Room(
                    it.getString("roomid"), it.getString("uname"), it.getString("title"), true, liveCover(it),
                    avatar = image(it.optString("face")), viewers = popularity(it.optString("online"))
                )
            }
    }

    override suspend fun search(keyword: String, page: Int): List<Room> = withContext(Dispatchers.IO) {
        val result = get(
            "https://api.bilibili.com/x/web-interface/search/type?search_type=live&keyword=${encode(keyword)}&page=$page"
        ).optJSONObject("result")
        result?.optJSONArray("live_room").objects().map {
            val title = it.getString("title").replace(Regex("<[^>]*>"), "")
            Room(
                it.getString("roomid"), it.getString("uname"), title, true, liveCover(it, "cover"),
                avatar = image(it.optString("uface")), viewers = popularity(it.optString("online"))
            )
        }
    }

    override suspend fun categories(): List<Category> = withContext(Dispatchers.IO) {
        org.json.JSONObject(fetch("$API/room/v1/Area/getList?need_entrance=1&parent_id=0", headers + ("Cookie" to guestCookie())))
            .optJSONArray("data").objects().flatMap { parent ->
                parent.optJSONArray("list").objects().map {
                    Category("${it.getString("parent_id")}:${it.getString("id")}", it.getString("name"), parent.getString("name"))
                }
            }
    }

    override suspend fun categoryRooms(category: Category, page: Int): List<Room> = withContext(Dispatchers.IO) {
        val parent = category.id.substringBefore(':')
        val area = category.id.substringAfter(':')
        // xlive 的 getList 会被风控拦截（-352），这里用按分区列房间的旧接口
        get("/room/v3/area/getRoomList?platform=web&parent_area_id=$parent&area_id=$area&sort_type=online&page=$page&page_size=30")
            .optJSONArray("list").objects().map {
                Room(
                    it.getString("roomid"), it.getString("uname"), it.getString("title"), true, liveCover(it),
                    avatar = image(it.optString("face")), viewers = popularity(it.optString("online"))
                )
            }
    }

    override suspend fun room(roomId: String): Room = withContext(Dispatchers.IO) {
        try {
            quickRoom(roomId)
        } catch (e: Exception) {
            android.util.Log.e("NLPROBE", "h5 $roomId $e")
            // 单请求的接口偶尔被风控（-352），退回分三次查
            plainRoom(roomId)
        }
    }

    /** 一个请求拿全房间和主播信息，短号也能直接查。 */
    private fun quickRoom(roomId: String): Room {
        val data = get("/xlive/web-room/v1/index/getH5InfoByRoom?room_id=$roomId")
        val info = data.getJSONObject("room_info")
        val anchor = data.getJSONObject("anchor_info").getJSONObject("base_info")
        val live = info.optInt("live_status") == 1
        return Room(
            roomId, anchor.getString("uname"), info.getString("title"), live,
            if (live) liveCover(info, "keyframe") else image(info.optString("cover")),
            if (live) info.optLong("live_start_time") else 0,
            image(anchor.optString("face")),
            if (live) popularity(info.optString("online")) else ""
        )
    }

    private fun plainRoom(roomId: String): Room {
        val init = get("/room/v1/Room/room_init?id=$roomId")
        val info = get("/room/v1/Room/get_info?room_id=${init.getLong("room_id")}")
        val master = get("/live_user/v1/Master/info?uid=${init.getLong("uid")}").getJSONObject("info")
        val live = init.getInt("live_status") == 1
        return Room(
            roomId, master.getString("uname"), info.getString("title"), live,
            if (live) liveCover(info, "keyframe") else image(info.optString("user_cover")),
            if (live) init.optLong("live_time") else 0,
            image(master.optString("face")),
            if (live) popularity(info.optString("online")) else ""
        )
    }

    override suspend fun play(roomId: String, quality: Int?): PlayInfo = withContext(Dispatchers.IO) {
        val data = get(
            "/xlive/web-room/v2/index/getRoomPlayInfo?room_id=$roomId" +
                "&protocol=0,1&format=0,1,2&codec=0&qn=${quality ?: 10000}&platform=web",
            userCookie()
        )
        check(data.optInt("live_status") == 1) { "主播未开播" }
        val playurl = data.getJSONObject("playurl_info").getJSONObject("playurl")
        val names = playurl.getJSONArray("g_qn_desc").objects()
            .associate { it.getInt("qn") to it.getString("desc") }

        val codecs = playurl.getJSONArray("stream").objects()
            .flatMap { it.getJSONArray("format").objects() }
            .flatMap { it.getJSONArray("codec").objects() }
        check(codecs.isNotEmpty()) { "没有可用线路" }

        val lines = codecs.flatMap { codec ->
            codec.getJSONArray("url_info").objects().map {
                Stream(it.getString("host") + codec.getString("base_url") + it.getString("extra"), headers)
            }
        }
        val accept = codecs.first().getJSONArray("accept_qn")
        PlayInfo(
            current = codecs.first().getInt("current_qn"),
            qualities = (0 until accept.length()).map {
                val id = accept.getInt(it)
                Quality(id, names[id] ?: id.toString())
            },
            lines = lines
        )
    }

    @Volatile
    private var blockedUntil = 0L
    private const val BLOCKED = "B站限制访问（412），请换个网络或稍后再试"

    /** path 可以是完整地址，也可以是直播接口的相对路径。不指定 cookie 时用游客身份。 */
    internal fun get(path: String, cookie: String? = null, allow: Int = 0): JSONObject {
        // 被拦之后先停一会儿，接着请求只会让限制更久
        check(System.currentTimeMillis() >= blockedUntil) { BLOCKED }
        return try {
            request(path, cookie ?: guestCookie(), allow)
        } catch (e: Blocked) {
            identity = null
            try {
                request(path, cookie ?: guestCookie(), allow) // 换个游客身份再试一次
            } catch (again: Blocked) {
                blockedUntil = System.currentTimeMillis() + 30_000
                throw IllegalStateException(BLOCKED)
            }
        }
    }

    private class Blocked : Exception(BLOCKED)

    private fun request(path: String, cookie: String?, allow: Int = 0): JSONObject {
        val url = if (path.startsWith("http")) path else API + path
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            cookie?.let { conn.setRequestProperty("Cookie", it) }
            if (conn.responseCode == 412) throw Blocked()
            check(conn.responseCode == 200) { "请求失败 ${conn.responseCode}" }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            check(json.getInt("code") in listOf(0, allow)) { json.optString("message", "接口错误") }
            return json.getJSONObject("data")
        } finally {
            conn.disconnect()
        }
    }
}
