package com.nlhaiuy.nlive.platform

import com.nlhaiuy.nlive.platform.Tars.bytes
import com.nlhaiuy.nlive.platform.Tars.emptyMap
import com.nlhaiuy.nlive.platform.Tars.int
import com.nlhaiuy.nlive.platform.Tars.long
import com.nlhaiuy.nlive.platform.Tars.map
import com.nlhaiuy.nlive.platform.Tars.short
import com.nlhaiuy.nlive.platform.Tars.string
import com.nlhaiuy.nlive.platform.Tars.struct
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.nio.ByteBuffer

private const val UA = "HYSDK(Windows,30000002)_APP(pc_exe&7100004&official)_SDK(trans&2.40.0.6448)"

/** 查询虎牙当前的上头条留言，返回 消息编号 -> 留言。需在 IO 线程调用。 */
internal fun huyaSuperChats(presenter: Long): List<Pair<Long, Danmaku>> {
    val query = Tars.build {
        struct(0) {
            long(0, presenter)
            string(1, "")
            struct(2) { string(3, UA) }
            int(3, 0)
            int(4, 50)
        }
    }
    // TUP 请求包
    val body = Tars.build {
        short(1, 3)
        int(2, 0)
        int(3, 0)
        int(4, 1)
        string(5, "wupui")
        string(6, "getHeadLineMessageBoard")
        bytes(7, Tars.build { map(0, mapOf("tReq" to query)) })
        int(8, 0)
        emptyMap(9)
        emptyMap(10)
    }
    val packet = ByteBuffer.allocate(body.size + 4).putInt(body.size + 4).put(body).array()
    val request = Request.Builder().url("http://wup.huya.com").header("User-Agent", UA)
        .header("Referer", "https://www.huya.com").post(packet.toRequestBody()).build()
    val data = http.newCall(request).execute().use {
        check(it.isSuccessful) { "请求失败 ${it.code}" }
        it.body.bytes()
    }

    val buffer = Tars.read(data.copyOfRange(4, data.size))[7] as ByteArray
    val entries = Tars.read(buffer)[0] as List<*>
    val result = entries.map { it as Pair<*, *> }.first { it.first == "tRsp" }.second as ByteArray
    val response = Tars.read(result)[0] as Map<*, *>
    val items = (response[1] as? Map<*, *>)?.get(1) as? List<*> ?: return emptyList()
    return items.mapNotNull { raw ->
        val item = raw as Map<*, *>
        val text = (item[1] as? String)?.trim().orEmpty()
        if (text.isEmpty()) return@mapNotNull null
        val user = (item[0] as? Map<*, *>)?.get(1) as? String ?: ""
        var price = (item[2] as? Long ?: 0).toInt()
        if (price <= 0) price = ((item[12] as? Long ?: 0) / 100).toInt().coerceAtLeast(1)
        (item[9] as? Long ?: text.hashCode().toLong()) to Danmaku(user, text, price)
    }
}
