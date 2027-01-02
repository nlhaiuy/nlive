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
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0 Safari/537.36",
        "Referer" to "https://live.bilibili.com/"
    )

    /** 登录后的 Cookie，仅用于取播放地址。 */
    @Volatile
    var login = ""

    override fun danmaku(roomId: String) = bilibiliDanmaku(roomId).flowOn(Dispatchers.IO)

    private fun buvid(): String = get("https://api.bilibili.com/x/frontend/finger/spi").getString("b_3")

    private val mixin = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35, 27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39,
        12, 38, 41, 13, 37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4, 22, 25, 54, 21, 56, 59, 6, 63,
        57, 62, 11, 36, 20, 34, 44, 52
    )

    /** 给参数加 WBI 签名，参数需按名称排好序。游客访问 nav 返回 -101，但仍带有密钥。 */
    internal fun signed(query: String, cookie: String): String {
        val wbi = get("https://api.bilibili.com/x/web-interface/nav", cookie, allow = -101).getJSONObject("wbi_img")
        val raw = listOf("img_url", "sub_url").joinToString("") {
            wbi.getString(it).substringAfterLast('/').substringBefore('.')
        }
        val key = mixin.map { raw[it] }.joinToString("").take(32)
        val full = "$query&wts=${System.currentTimeMillis() / 1000}"
        return "$full&w_rid=${md5(full + key)}"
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
        val cookie = "buvid3=${buvid()}"
        val query = signed("page=$page&page_size=30&platform=web&sort=online", cookie)
        get("/xlive/web-interface/v1/second/getListByArea?$query", cookie).optJSONArray("list").objects()
            .map {
                Room(
                    it.getString("roomid"), it.getString("uname"), it.getString("title"), true, liveCover(it),
                    avatar = image(it.optString("face")), viewers = popularity(it.optString("online"))
                )
            }
    }

    override suspend fun search(keyword: String, page: Int): List<Room> = withContext(Dispatchers.IO) {
        val result = get(
            "https://api.bilibili.com/x/web-interface/search/type?search_type=live&keyword=${encode(keyword)}&page=$page",
            "buvid3=${buvid()}"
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
        org.json.JSONObject(fetch("$API/room/v1/Area/getList?need_entrance=1&parent_id=0"))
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
        val init = get("/room/v1/Room/room_init?id=$roomId")
        val info = get("/room/v1/Room/get_info?room_id=${init.getLong("room_id")}")
        val master = get("/live_user/v1/Master/info?uid=${init.getLong("uid")}").getJSONObject("info")
        val live = init.getInt("live_status") == 1
        Room(
            roomId, master.getString("uname"), info.getString("title"), live,
            if (live) liveCover(info, "keyframe") else image(info.optString("user_cover")),
            if (live) init.optLong("live_time") else 0,
            image(master.optString("face")),
            if (live) popularity(info.optString("online")) else ""
        )
    }

    override suspend fun play(roomId: String, quality: Int?): PlayInfo = withContext(Dispatchers.IO) {
        // 短号先换成真实房间号
        val room = get("/room/v1/Room/room_init?id=$roomId")
        check(room.getInt("live_status") == 1) { "主播未开播" }

        val data = get(
            "/xlive/web-room/v2/index/getRoomPlayInfo?room_id=${room.getLong("room_id")}" +
                "&protocol=0,1&format=0,1,2&codec=0&qn=${quality ?: 10000}&platform=web",
            login.ifEmpty { null }
        )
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

    /** path 可以是完整地址，也可以是直播接口的相对路径。 */
    internal fun get(path: String, cookie: String? = null, allow: Int = 0): JSONObject {
        val url = if (path.startsWith("http")) path else API + path
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            cookie?.let { conn.setRequestProperty("Cookie", it) }
            check(conn.responseCode == 200) { "请求失败 ${conn.responseCode}" }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            check(json.getInt("code") in listOf(0, allow)) { json.optString("message", "接口错误") }
            return json.getJSONObject("data")
        } finally {
            conn.disconnect()
        }
    }
}
