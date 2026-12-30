package com.nlhaiuy.nlive.platform

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.IOException
import java.util.zip.GZIPInputStream

private const val VERSION = "180800"
private const val SDK = "1.0.14-beta.0"

/** 直连抖音弹幕服务器。roomId 是本场直播的长房间号，不是网页房间号。 */
internal fun douyinDanmaku(roomId: String, cookie: String): Flow<Danmaku> = callbackFlow {
    val user = (100_000_000_000L..999_999_999_999L).random().toString()
    val signature = DouyinSign.sign(
        "live_id=1,aid=6383,version_code=$VERSION,webcast_sdk_version=$SDK,room_id=$roomId," +
            "sub_room_id=,sub_channel_id=,did_rule=3,user_unique_id=$user,device_platform=web," +
            "device_type=,ac=,identity=audience"
    )
    val now = System.currentTimeMillis()
    val query = listOf(
        "app_name" to "douyin_web", "version_code" to VERSION, "webcast_sdk_version" to SDK,
        "update_version_code" to SDK, "compress" to "gzip", "cursor" to "h-1_t-${now}_r-1_d-1_u-1",
        "host" to "https://live.douyin.com", "aid" to "6383", "live_id" to "1", "did_rule" to "3",
        "debug" to "false", "maxCacheMessageNumber" to "20", "endpoint" to "live_pc", "support_wrds" to "1",
        "im_path" to "/webcast/im/fetch/", "user_unique_id" to user, "device_platform" to "web",
        "cookie_enabled" to "true", "screen_width" to "1920", "screen_height" to "1080",
        "browser_language" to "zh-CN", "browser_platform" to "Win32", "browser_name" to "Mozilla",
        "browser_version" to DESKTOP_UA.removePrefix("Mozilla/"), "browser_online" to "true",
        "tz_name" to "Asia/Shanghai", "identity" to "audience", "room_id" to roomId,
        "heartbeatDuration" to "0", "signature" to signature
    ).joinToString("&") { "${it.first}=${encode(it.second)}" }

    val request = Request.Builder()
        .url("wss://webcast100-ws-web-lq.douyin.com/webcast/im/push/v2/?$query")
        .header("User-Agent", DESKTOP_UA)
        .header("Cookie", cookie)
        .header("Origin", "https://live.douyin.com")
        .build()

    // PushFrame: 2 logId, 7 payloadType, 8 payload
    val heartbeat = Proto.build(7 to "hb".toByteArray()).toByteString()

    val socket = http.newWebSocket(request, object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            webSocket.send(heartbeat)
            trySend(Danmaku("", "弹幕已连接"))
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            try {
                val frame = Proto(bytes.toByteArray())
                println("PROBE frame ${frame.text(7)} ${bytes.size}")
                if (frame.text(7) != "msg") return
                // Response: 1 messages, 5 internalExt, 9 needAck
                val body = Proto(GZIPInputStream(frame.bytes(8).inputStream()).use { it.readBytes() })
                if (body.number(9) != 0L) {
                    val ack = Proto.build(2 to frame.number(2), 7 to "ack".toByteArray(), 8 to body.bytes(5))
                    webSocket.send(ack.toByteString())
                }
                for (item in body.all(1)) {
                    val message = Proto(item)
                    println("PROBE method ${message.text(1)}")
                    if (message.text(1) != "WebcastChatMessage") continue
                    // ChatMessage: 2 user（3 为昵称）, 3 content
                    val chat = Proto(message.bytes(2))
                    trySend(Danmaku(Proto(chat.bytes(2)).text(3), chat.text(3)))
                }
            } catch (e: Exception) {
                println("PROBE parse error $e")
                // 忽略无法解析的单条消息
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            println("PROBE closing $code $reason")
            close(IOException("连接关闭 $code"))
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            close(t)
        }
    })
    launch {
        while (isActive) {
            delay(10_000)
            socket.send(heartbeat)
        }
    }
    awaitClose { socket.cancel() }
}
