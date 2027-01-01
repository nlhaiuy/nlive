package com.nlhaiuy.nlive.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 非官方接口，斗鱼改版后可能需要调整。 */
object Douyu : LivePlatform {
    override val key = "douyu"
    override val name = "斗鱼"

    private const val WEB = "https://www.douyu.com"
    private const val DID = "10000000000000000000000000001501"
    private val colors = mapOf(
        "1" to 0xFF0000, "2" to 0x1E87F0, "3" to 0x7AC84B, "4" to 0xFF7F00, "5" to 0x9B39F4, "6" to 0xFF69B4
    )

    /** 登录后的 Cookie。 */
    @Volatile
    var login = ""

    private val did: String
        get() = Regex("(?:^|; )(?:dy_did|acf_did)=([^;]+)").find(login)?.groupValues?.get(1) ?: DID

    private val headers: Map<String, String>
        get() = mapOf("Referer" to "$WEB/", "Cookie" to login.ifEmpty { "dy_did=$DID; acf_did=$DID" })

    private fun json(url: String, form: Map<String, String>? = null) = JSONObject(fetch(url, headers, form))

    /** 分区接口只给头像的路径部分。 */
    private fun avatar(value: String) = when {
        value.isEmpty() || value.startsWith("http") -> value
        else -> "https://apic.douyucdn.cn/upload/${value}_middle.jpg"
    }

    /** 房间不存在时接口返回的是网页，不是数据。 */
    private fun betard(roomId: String): JSONObject {
        val body = fetch("$WEB/betard/$roomId", headers)
        check(body.trimStart().startsWith("{")) { "房间不存在" }
        return JSONObject(body).getJSONObject("room")
    }

    private fun listed(item: JSONObject) = Room(
        item.getString("rid"), item.getString("nn"), item.getString("rn"), true, item.optString("rs16"),
        avatar = avatar(item.optString("av")), viewers = popularity(item.optString("ol"))
    )

    override suspend fun recommend(page: Int): List<Room> = withContext(Dispatchers.IO) {
        json("$WEB/japi/weblist/apinc/allpage/6/$page").getJSONObject("data").optJSONArray("rl").objects()
            .filter { it.optInt("type") == 1 }
            .map(::listed)
    }

    override suspend fun search(keyword: String, page: Int): List<Room> = withContext(Dispatchers.IO) {
        fun query() = json("$WEB/japi/search/api/searchShow?kw=${encode(keyword)}&page=$page&pageSize=20")
            .getJSONObject("data").optJSONArray("relateShow").objects()
        // 第一页偶尔会返回空，再要一次
        query().ifEmpty { if (page == 1) query() else emptyList() }
            .map {
                Room(
                    it.getString("rid"), it.getString("nickName"), it.getString("roomName"), it.optInt("isLive", 1) == 1,
                    it.optString("roomSrc"), avatar = it.optString("avatar"), viewers = popularity(it.optString("hot"))
                )
            }
    }

    override suspend fun categories(): List<Category> = withContext(Dispatchers.IO) {
        val data = json("https://m.douyu.com/api/cate/list").getJSONObject("data")
        val groups = data.optJSONArray("cate1Info").objects()
            .associate { it.getString("cate1Id") to it.getString("cate1Name") }
        data.optJSONArray("cate2Info").objects().map {
            Category(it.getString("cate2Id"), it.getString("cate2Name"), groups[it.getString("cate1Id")] ?: "其他")
        }
    }

    override suspend fun categoryRooms(category: Category, page: Int): List<Room> = withContext(Dispatchers.IO) {
        json("$WEB/gapi/rkc/directory/mixList/2_${category.id}/$page").getJSONObject("data").optJSONArray("rl")
            .objects().filter { it.optInt("type") == 1 }
            .map(::listed)
    }

    override suspend fun room(roomId: String): Room = withContext(Dispatchers.IO) {
        val room = betard(roomId)
        val live = room.optInt("show_status") == 1 && room.optInt("videoLoop") != 1
        Room(
            roomId, room.getString("owner_name"), room.getString("room_name"), live, room.optString("room_pic"),
            if (live) room.optLong("show_time") else 0,
            room.optString("owner_avatar"),
            if (live) popularity(room.optJSONObject("room_biz_all")?.optString("hot").orEmpty()) else ""
        )
    }

    private fun realId(roomId: String) = betard(roomId).getString("room_id")

    override suspend fun play(roomId: String, quality: Int?): PlayInfo = withContext(Dispatchers.IO) {
        check(room(roomId).isLive) { "主播未开播" }
        val id = realId(roomId)
        val enc = json("$WEB/wgapi/livenc/liveweb/websec/getEncryption?did=$did").getJSONObject("data")
        val time = (System.currentTimeMillis() / 1000).toString()
        val secretKey = enc.getString("key")
        var secret = enc.getString("rand_str")
        repeat(enc.getInt("enc_time")) { secret = md5(secret + secretKey) }
        val salt = if (enc.optInt("is_special") == 1) "" else id + time
        val auth = md5(secret + secretKey + salt)

        fun request(rate: Int, cdn: String): JSONObject {
            val result = json(
                "$WEB/lapi/live/getH5PlayV1/$id",
                mapOf(
                    "enc_data" to enc.getString("enc_data"), "tt" to time, "did" to did, "auth" to auth,
                    "cdn" to cdn, "rate" to rate.toString(), "ver" to "Douyu_new",
                    "hevc" to "0", "fa" to "0", "ive" to "0"
                )
            )
            check(result.optInt("error") == 0) { result.optString("msg", "获取播放地址失败") }
            return result.getJSONObject("data")
        }

        val rate = quality ?: 0
        val first = request(rate, "")
        fun line(data: JSONObject) = Stream(
            data.getString("rtmp_url") + "/" + data.getString("rtmp_live").replace("&amp;", "&"),
            mapOf("User-Agent" to DESKTOP_UA, "Referer" to "$WEB/")
        )
        // 备用线路获取失败不影响主线路
        val backups = first.optJSONArray("cdnsWithName").objects()
            .map { it.getString("cdn") }
            .filter { it != first.optString("rtmp_cdn") }
            .take(2)
            .mapNotNull { runCatching { line(request(rate, it)) }.getOrNull() }
        PlayInfo(
            current = first.optInt("rate", rate),
            qualities = first.optJSONArray("multirates").objects()
                .map { Quality(it.getInt("rate"), it.getString("name")) },
            lines = listOf(line(first)) + backups
        )
    }

    private fun packet(body: String): ByteString {
        val data = body.toByteArray()
        val length = data.size + 9
        return ByteBuffer.allocate(length + 4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(length).putInt(length).putShort(689).put(0).put(0)
            .put(data).put(0)
            .array().toByteString()
    }

    private fun field(message: String, name: String): String? =
        message.split('/').firstOrNull { it.startsWith("$name@=") }
            ?.substringAfter("@=")?.replace("@S", "/")?.replace("@A", "@")

    override fun danmaku(roomId: String): Flow<Danmaku> = kotlinx.coroutines.flow.flow {
        val id = realId(roomId)
        socketFlow(
            url = "wss://danmuproxy.douyu.com:8506/",
            hello = listOf(packet("type@=loginreq/roomid@=$id/"), packet("type@=joingroup/rid@=$id/gid@=-9999/")),
            heartbeat = packet("type@=mrkl/"),
            interval = 45_000
        ) { data, emit ->
            var offset = 0
            while (offset + 12 <= data.size) {
                val length = ByteBuffer.wrap(data, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (length < 9 || offset + 4 + length > data.size) break
                val message = String(data, offset + 12, length - 9)
                if (field(message, "type") == "chatmsg") {
                    val text = field(message, "txt")
                    if (text != null) {
                        val color = colors[field(message, "col")] ?: 0
                        emit(Danmaku(field(message, "nn").orEmpty(), text, color = color))
                    }
                } else if (field(message, "type") == "comm_chatmsg") {
                    // 醒目留言，内容嵌在 chatmsg 里，价格单位是分
                    val chat = field(message, "chatmsg").orEmpty()
                    val price = (field(message, "cprice")?.toIntOrNull() ?: 0) / 100
                    val text = field(chat, "txt")
                    if (text != null) emit(Danmaku(field(chat, "nn").orEmpty(), text, price))
                }
                offset += length + 4
            }
        }.collect { emit(it) }
    }.flowOn(Dispatchers.IO)
}
