package com.nlhaiuy.nlive.platform

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0 Safari/537.36"

internal val http = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .build()

/** 阻塞请求，请在 IO 线程调用。传入 form 时用 POST。 */
internal fun fetch(url: String, headers: Map<String, String> = emptyMap(), form: Map<String, String>? = null): String {
    val request = Request.Builder().url(url).header("User-Agent", DESKTOP_UA)
    headers.forEach { (k, v) -> request.header(k, v) }
    form?.let { map ->
        val body = FormBody.Builder()
        map.forEach { (k, v) -> body.add(k, v) }
        request.post(body.build())
    }
    val call = request.build()
    var response = http.newCall(call).execute()
    // 网关临时出错时重试一次
    if (form == null && response.code in 502..504) {
        response.close()
        response = http.newCall(call).execute()
    }
    response.use {
        check(it.isSuccessful) { "请求失败 ${it.code}" }
        return it.body.string()
    }
}

internal fun encode(text: String): String = URLEncoder.encode(text, "UTF-8")

internal fun md5(text: String): String =
    MessageDigest.getInstance("MD5").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

/** 弹幕长连接：连上后发送 hello，定时发心跳；断开时抛出异常，由调用方重试。 */
internal fun socketFlow(
    url: String,
    hello: List<ByteString>,
    heartbeat: ByteString,
    interval: Long,
    parse: (ByteArray, (Danmaku) -> Unit) -> Unit
): Flow<Danmaku> = callbackFlow {
    val request = Request.Builder().url(url).header("User-Agent", DESKTOP_UA).build()
    val socket = http.newWebSocket(request, object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            hello.forEach { webSocket.send(it) }
            val _ = trySend(Danmaku("", "弹幕已连接"))
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            try {
                parse(bytes.toByteArray()) { val _ = trySend(it) }
            } catch (e: Exception) {
                // 忽略无法解析的单条消息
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
            delay(interval)
            socket.send(heartbeat)
        }
    }
    awaitClose { socket.cancel() }
}
