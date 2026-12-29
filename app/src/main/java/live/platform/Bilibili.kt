package live.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** 非官方接口，B站改版后可能需要调整。 */
object Bilibili : LivePlatform {
    override val name = "哔哩哔哩"

    private const val API = "https://api.live.bilibili.com"
    internal val headers = mapOf(
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0 Safari/537.36",
        "Referer" to "https://live.bilibili.com/"
    )

    override fun danmaku(roomId: String) = bilibiliDanmaku(roomId).flowOn(Dispatchers.IO)

    override suspend fun room(roomId: String): Room = withContext(Dispatchers.IO) {
        val init = get("/room/v1/Room/room_init?id=$roomId")
        val info = get("/room/v1/Room/get_info?room_id=${init.getLong("room_id")}")
        val anchor = get("/live_user/v1/Master/info?uid=${init.getLong("uid")}")
            .getJSONObject("info").getString("uname")
        Room(roomId, anchor, info.getString("title"), init.getInt("live_status") == 1)
    }

    override suspend fun play(roomId: String, quality: Int): PlayInfo = withContext(Dispatchers.IO) {
        // 短号先换成真实房间号
        val room = get("/room/v1/Room/room_init?id=$roomId")
        check(room.getInt("live_status") == 1) { "主播未开播" }

        val data = get(
            "/xlive/web-room/v2/index/getRoomPlayInfo?room_id=${room.getLong("room_id")}" +
                "&protocol=0,1&format=0,1,2&codec=0&qn=$quality&platform=web"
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

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
}
