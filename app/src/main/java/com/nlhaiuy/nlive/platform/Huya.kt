package com.nlhaiuy.nlive.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import com.nlhaiuy.nlive.platform.Tars.bytes
import com.nlhaiuy.nlive.platform.Tars.int
import com.nlhaiuy.nlive.platform.Tars.string
import com.nlhaiuy.nlive.platform.Tars.strings
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

/** 非官方接口，虎牙改版后可能需要调整。 */
object Huya : LivePlatform {
    override val key = "huya"
    override val name = "虎牙"

    /** 登录后的 Cookie。 */
    @Volatile
    var login = ""

    private fun profile(roomId: String): JSONObject =
        JSONObject(
            fetch(
                "https://mp.huya.com/cache.php?m=Live&do=profileRoom&roomid=$roomId",
                if (login.isEmpty()) emptyMap() else mapOf("Cookie" to login)
            )
        )
            .optJSONObject("data") ?: error("房间不存在")

    /** 部分接口给的图片地址是 http，系统默认不允许明文请求。 */
    private fun secure(url: String) = url.replaceFirst("http://", "https://")

    private fun list(query: String): List<Room> =
        JSONObject(fetch("https://www.huya.com/cache.php?m=LiveList&do=getLiveListByPage&tagAll=0$query"))
            .getJSONObject("data").optJSONArray("datas").objects()
            .map {
                val title = it.optString("introduction").ifEmpty { it.optString("roomName") }
                Room(
                    it.getString("profileRoom"), it.getString("nick"), title, true, secure(it.optString("screenshot")),
                    avatar = secure(it.optString("avatar180")), viewers = popularity(it.optString("totalCount"))
                )
            }

    override suspend fun recommend(page: Int): List<Room> = withContext(Dispatchers.IO) { list("&page=$page") }

    override suspend fun categories(): List<Category> = withContext(Dispatchers.IO) {
        listOf("1" to "网游", "2" to "单机", "8" to "娱乐", "3" to "手游").flatMap { (type, group) ->
            JSONObject(fetch("https://live.cdn.huya.com/liveconfig/game/bussLive?bussType=$type"))
                .optJSONArray("data").objects().map {
                    val raw = it.get("gid")
                    val gid = when (raw) {
                        is JSONObject -> raw.optString("value").substringBefore(',')
                        is Number -> raw.toLong().toString()
                        else -> raw.toString()
                    }
                    Category(gid, it.getString("gameFullName"), group)
                }
        }
    }

    override suspend fun categoryRooms(category: Category, page: Int): List<Room> =
        withContext(Dispatchers.IO) { list("&gameId=${category.id}&page=$page") }

    override suspend fun search(keyword: String, page: Int): List<Room> = withContext(Dispatchers.IO) {
        JSONObject(
            fetch(
                "https://search.cdn.huya.com/?m=Search&do=getSearchContent&q=${encode(keyword)}" +
                    "&uid=0&v=1&typ=-5&livestate=0&rows=20&start=${(page - 1) * 20}"
            )
        ).getJSONObject("response").getJSONObject("1").optJSONArray("docs").objects()
            .map {
                val avatar = secure(it.optString("game_avatarUrl180"))
                // 搜索结果没有直播截图，封面用头像顶上
                Room(
                    it.getString("room_id"), it.getString("game_nick"), it.optString("live_intro"),
                    it.optBoolean("gameLiveOn"), avatar, avatar = avatar
                )
            }
    }

    override suspend fun room(roomId: String): Room = withContext(Dispatchers.IO) {
        val data = profile(roomId)
        Room(
            roomId,
            data.optJSONObject("profileInfo")?.optString("nick").orEmpty(),
            data.optJSONObject("liveData")?.optString("introduction").orEmpty(),
            data.optString("liveStatus") == "ON",
            secure(data.optJSONObject("liveData")?.optString("screenshot").orEmpty()),
            data.optJSONObject("liveData")?.optLong("startTime") ?: 0,
            secure(data.optJSONObject("profileInfo")?.optString("avatar180").orEmpty()),
            if (data.optString("liveStatus") == "ON") {
                popularity(data.optJSONObject("liveData")?.optString("userCount").orEmpty())
            } else ""
        )
    }

    /** 用页面下发的防盗链参数计算播放签名。 */
    private fun sign(stream: String, antiCode: String): String {
        val params = antiCode.split('&').filter { '=' in it }
            .associate { it.substringBefore('=') to it.substringAfter('=') }.toMutableMap()
        val fm = params["fm"] ?: return antiCode
        val template = String(Base64.getDecoder().decode(java.net.URLDecoder.decode(fm, "UTF-8")))
        val uid = (1_400_000_000_000L..1_499_999_999_999L).random()
        val seq = uid + System.currentTimeMillis()
        val ctype = params["ctype"] ?: "huya_live"
        val type = params["t"] ?: "100"
        val time = params.getValue("wsTime")
        val hash = md5("$seq|$ctype|$type")
        params["wsSecret"] = md5(
            template.replace("$0", uid.toString()).replace("$1", stream)
                .replace("$2", hash).replace("$3", time)
        )
        params["u"] = uid.toString()
        params["seqid"] = seq.toString()
        params["ver"] = "1"
        return params.entries.joinToString("&") { "${it.key}=${it.value}" }
    }

    override suspend fun play(roomId: String, quality: Int?): PlayInfo = withContext(Dispatchers.IO) {
        val data = profile(roomId)
        check(data.optString("liveStatus") == "ON") { "主播未开播" }
        val rate = quality ?: 0
        val lines = data.getJSONObject("stream").optJSONArray("baseSteamInfoList").objects().map {
            val stream = it.getString("sStreamName")
            var url = it.getString("sFlvUrl").replace("http://", "https://") + "/" + stream + "." +
                it.getString("sFlvUrlSuffix") + "?" + sign(stream, it.getString("sFlvAntiCode")) + "&codec=264"
            if (rate > 0) url += "&ratio=$rate"
            Stream(url, mapOf("User-Agent" to DESKTOP_UA, "Referer" to "https://www.huya.com/"))
        }
        check(lines.isNotEmpty()) { "没有可用线路" }
        val rates = data.optJSONObject("liveData")?.optString("bitRateInfo").orEmpty()
        val qualities = if (rates.isEmpty()) emptyList() else JSONArray(rates).objects()
            .map { Quality(it.getInt("iBitRate"), it.getString("sDisplayName")) }
            .filterNot { "HDR" in it.name }
        PlayInfo(rate, qualities, lines)
    }

    private fun command(type: Int, data: ByteArray) = Tars.build {
        int(0, type)
        bytes(1, data)
    }.toByteString()

    private fun chat(message: ByteArray, emit: (Danmaku) -> Unit) {
        val notice = Tars.read(message)
        val user = (notice[0] as? Map<*, *>)?.get(2) as? String ?: ""
        val text = notice[3] as? String ?: return
        // tBulletFormat.iFontColor，-1 为默认
        val color = ((notice[6] as? Map<*, *>)?.get(0) as? Long ?: 0L).toInt()
        if (user != "系统消息") emit(Danmaku(user, text, color = color.coerceAtLeast(0)))
    }

    override fun danmaku(roomId: String): Flow<Danmaku> {
        // 放在 flow 外面，断线重连时不重复显示
        val seen = HashSet<Long>()
        fun superChats(presenter: Long) = runCatching { huyaSuperChats(presenter) }.getOrDefault(emptyList())
            .filter { seen.add(it.first) }.map { it.second }
        return flow {
        val info = profile(roomId).getJSONObject("stream").getJSONArray("baseSteamInfoList").getJSONObject(0)
        val channel = info.getLong("lChannelId")
        val join = Tars.build {
            strings(0, listOf("live:$channel", "chat:$channel"))
            string(1, "")
        }
        superChats(channel).forEach { emit(it) }
        socketFlow(
            url = "wss://cdnws.api.huya.com/",
            hello = listOf(command(16, join)),
            heartbeat = command(5, ByteArray(0)),
            interval = 60_000
        ) { data, emit ->
            val frame = Tars.read(data)
            val body = frame[1] as? ByteArray ?: return@socketFlow
            when (frame[0]) {
                7L -> {
                    val push = Tars.read(body)
                    if (push[1] == 1400L) chat(push[2] as ByteArray, emit)
                }
                22L -> (Tars.read(body)[1] as? List<*>)?.forEach { item ->
                    val push = item as Map<*, *>
                    if (push[0] == 1400L) chat(push[1] as ByteArray, emit)
                    // 有新的上头条时重新查询
                    if (push[0] == 2001317L) superChats(channel).forEach(emit)
                }
            }
        }.collect { emit(it) }
        }.flowOn(Dispatchers.IO)
    }
}
