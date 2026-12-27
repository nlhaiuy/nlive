package live.platform

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.InflaterInputStream

private val client = OkHttpClient()

private const val OP_HEARTBEAT = 2
private const val OP_MESSAGE = 5
private const val OP_AUTH = 7
private const val OP_AUTH_REPLY = 8

private val MIXIN = intArrayOf(
    46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35, 27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39,
    12, 38, 41, 13, 37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4, 22, 25, 54, 21, 56, 59, 6, 63,
    57, 62, 11, 36, 20, 34, 44, 52
)

/** 游客身份连接弹幕服务器。连接中断时抛出异常，由调用方重试。 */
internal fun bilibiliDanmaku(roomId: String): Flow<Danmaku> = callbackFlow {
    val room = Bilibili.get("/room/v1/Room/room_init?id=$roomId").getLong("room_id")
    val buvid = Bilibili.get("https://api.bilibili.com/x/frontend/finger/spi").getString("b_3")
    val cookie = "buvid3=$buvid"

    // 弹幕信息接口需要 WBI 签名；游客访问 nav 返回 -101，但仍带有密钥
    val wbi = Bilibili.get("https://api.bilibili.com/x/web-interface/nav", cookie, allow = -101)
        .getJSONObject("wbi_img")
    val raw = listOf("img_url", "sub_url").joinToString("") {
        wbi.getString(it).substringAfterLast('/').substringBefore('.')
    }
    val key = MIXIN.map { raw[it] }.joinToString("").take(32)
    val query = "id=$room&type=0&web_location=444.8&wts=${System.currentTimeMillis() / 1000}"
    val sign = MessageDigest.getInstance("MD5").digest((query + key).toByteArray())
        .joinToString("") { "%02x".format(it) }
    val info = Bilibili.get("/xlive/web-room/v1/index/getDanmuInfo?$query&w_rid=$sign", cookie)
    val host = info.getJSONArray("host_list").getJSONObject(0)

    val request = Request.Builder()
        .url("wss://${host.getString("host")}:${host.getInt("wss_port")}/sub")
        .apply { Bilibili.headers.forEach { (k, v) -> header(k, v) } }
        .build()

    val socket = client.newWebSocket(request, object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            val auth = JSONObject()
                .put("uid", 0).put("roomid", room).put("protover", 2).put("buvid", buvid)
                .put("platform", "web").put("type", 2).put("key", info.getString("token"))
            webSocket.send(packet(OP_AUTH, auth.toString()))
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            try {
                parse(bytes.toByteArray()) { trySend(it) }
            } catch (e: Exception) {
                close(e)
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            close(IOException("连接关闭 $code"))
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            close(t)
        }
    })

    launch {
        while (isActive) {
            delay(30_000)
            socket.send(packet(OP_HEARTBEAT, ""))
        }
    }
    awaitClose { socket.cancel() }
}

private fun packet(op: Int, body: String): ByteString {
    val data = body.toByteArray()
    return ByteBuffer.allocate(16 + data.size)
        .putInt(16 + data.size).putShort(16).putShort(1).putInt(op).putInt(1)
        .put(data)
        .array().toByteString()
}

private fun parse(data: ByteArray, emit: (Danmaku) -> Unit) {
    var offset = 0
    while (offset + 16 <= data.size) {
        val head = ByteBuffer.wrap(data, offset, 16)
        val length = head.int
        val headerLength = head.short.toInt()
        val version = head.short.toInt()
        val op = head.int
        if (length < headerLength || offset + length > data.size) return
        val body = data.copyOfRange(offset + headerLength, offset + length)
        offset += length

        if (op == OP_AUTH_REPLY) {
            check(JSONObject(String(body)).optInt("code", -1) == 0) { "弹幕认证失败" }
            emit(Danmaku("", "弹幕已连接"))
        } else if (op == OP_MESSAGE) {
            if (version == 2) {
                parse(InflaterInputStream(body.inputStream()).use { it.readBytes() }, emit)
            } else {
                val json = JSONObject(String(body))
                if (json.optString("cmd").startsWith("DANMU_MSG")) {
                    val info = json.getJSONArray("info")
                    emit(Danmaku(info.getJSONArray(2).getString(1), info.getString(1)))
                }
            }
        }
    }
}
