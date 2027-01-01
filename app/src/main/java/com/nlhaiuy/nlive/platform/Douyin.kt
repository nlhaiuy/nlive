package com.nlhaiuy.nlive.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import org.json.JSONTokener

/** 读取网页版数据。搜索需要抖音的请求签名，暂未支持。 */
object Douyin : LivePlatform {
    override val key = "douyin"
    override val name = "抖音"
    override val canSearch = false
    override val paged = false
    override val hasCategories = false

    private const val WEB = "https://live.douyin.com"

    /** 登录后的 Cookie。 */
    @Volatile
    var login = ""

    private val cookie: String get() = login.ifEmpty { guest }

    /** 访问首页领取游客 ttwid。 */
    private val guest: String by lazy {
        val request = Request.Builder().url("$WEB/").header("User-Agent", DESKTOP_UA).build()
        val ttwid = http.newCall(request).execute().use { response ->
            response.headers("set-cookie").firstOrNull { it.startsWith("ttwid=") }?.substringBefore(';')
        }
        val nonce = (1..21).joinToString("") { "0123456789abcdef".random().toString() }
        listOfNotNull(ttwid, "__ac_nonce=$nonce").joinToString("; ")
    }

    private fun get(url: String) = fetch(url, mapOf("Referer" to "$WEB/", "Cookie" to cookie))

    private fun image(json: JSONObject?, name: String) =
        json?.optJSONObject(name)?.optJSONArray("url_list")?.optString(0).orEmpty()

    private fun cover(json: JSONObject) = image(json, "cover")

    private fun viewers(room: JSONObject) =
        room.optJSONObject("stats")?.optString("user_count_str").orEmpty()
            .ifEmpty { room.optString("user_count_str") }

    override suspend fun recommend(page: Int): List<Room> = withContext(Dispatchers.IO) {
        val url = "$WEB/webcast/feed/?aid=6383&app_name=douyin_web&need_map=1&is_draw=1" +
            "&inner_from_drawer=0&enter_source=web_homepage_hot_web_live_card" +
            "&source_key=web_homepage_hot_web_live_card"
        JSONObject(get(url)).optJSONArray("data").objects().mapNotNull {
            val data = it.optJSONObject("data") ?: return@mapNotNull null
            val owner = data.optJSONObject("owner") ?: return@mapNotNull null
            val id = owner.optString("web_rid")
            if (id.isEmpty()) null
            else Room(
                id, owner.optString("nickname"), data.optString("title"), true, cover(data),
                avatar = image(owner, "avatar_thumb"), viewers = viewers(data)
            )
        }
    }

    override suspend fun search(keyword: String, page: Int): List<Room> = emptyList()

    /** 房间数据以转义后的 JSON 嵌在页面脚本里。 */
    private fun roomInfo(roomId: String): JSONObject {
        val html = get("$WEB/$roomId")
        val start = "self.__pace_f.push([1,"
        var from = html.indexOf(start)
        while (from >= 0) {
            val end = html.indexOf("</script>", from)
            if (end < 0) break
            val chunk = JSONTokener(html.substring(from + start.length, end)).nextValue() as? String
            val at = chunk?.indexOf("\"roomInfo\":{") ?: -1
            if (chunk != null && at >= 0) {
                val info = JSONTokener(chunk.substring(at + "\"roomInfo\":".length)).nextValue() as JSONObject
                if (info.has("room")) return info
            }
            from = html.indexOf(start, end)
        }
        error("读取房间失败，请检查房间号")
    }

    private fun toRoom(roomId: String, info: JSONObject): Room {
        val room = info.getJSONObject("room")
        val anchor = info.optJSONObject("anchor")
        val live = room.optInt("status") == 2
        return Room(
            roomId, anchor?.optString("nickname").orEmpty(), room.optString("title"), live, cover(room),
            avatar = image(anchor, "avatar_thumb"), viewers = if (live) viewers(room) else ""
        )
    }

    override suspend fun room(roomId: String): Room = withContext(Dispatchers.IO) {
        toRoom(roomId, roomInfo(roomId))
    }

    override suspend fun play(roomId: String, quality: Int?): PlayInfo = withContext(Dispatchers.IO) {
        val info = roomInfo(roomId)
        check(toRoom(roomId, info).isLive) { "主播未开播" }
        val stream = info.getJSONObject("room").getJSONObject("stream_url")
        val flv = stream.getJSONObject("flv_pull_url")
        val hls = stream.optJSONObject("hls_pull_url_map")
        val names = listOf("FULL_HD1" to "原画", "HD1" to "超清", "SD1" to "高清", "SD2" to "标清")
            .filter { flv.has(it.first) }
        check(names.isNotEmpty()) { "没有可用线路" }
        val current = (quality ?: 0).coerceIn(names.indices)
        val key = names[current].first
        val headers = mapOf("User-Agent" to DESKTOP_UA, "Referer" to "$WEB/")
        PlayInfo(
            current,
            names.mapIndexed { index, it -> Quality(index, it.second) },
            listOfNotNull(flv.optString(key), hls?.optString(key))
                .filter { it.isNotEmpty() }
                .map { Stream(it, headers) }
        )
    }

    override fun danmaku(roomId: String): Flow<Danmaku> = flow {
        val id = roomInfo(roomId).getJSONObject("room").getString("id_str")
        emitAll(douyinDanmaku(id, cookie))
    }.flowOn(Dispatchers.IO)
}
