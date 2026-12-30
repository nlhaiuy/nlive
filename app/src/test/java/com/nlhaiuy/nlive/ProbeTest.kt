package com.nlhaiuy.nlive

import com.nlhaiuy.nlive.data.accounts
import com.nlhaiuy.nlive.data.qrPlatforms
import com.nlhaiuy.nlive.data.startQrLogin
import com.nlhaiuy.nlive.platform.http
import com.nlhaiuy.nlive.platform.platforms
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Request
import org.junit.Test

/** 实际请求各平台接口，只报告结果，不让构建失败。 */
class ProbeTest {
    private fun <T> step(name: String, block: suspend () -> T): T? = runBlocking {
        try {
            val value = withTimeout(30_000) { block() }
            println("PROBE OK   $name -> ${value.toString().take(160)}")
            value
        } catch (e: Throwable) {
            println("PROBE FAIL $name -> ${e.javaClass.simpleName}: ${e.message?.take(200)} @ " +
                e.stackTrace.firstOrNull { it.className.startsWith("com.nlhaiuy") })
            null
        }
    }

    @Test
    fun probe() {
        for (p in platforms) {
            val k = p.key
            val rooms = step("$k recommend") { p.recommend(1).also { check(it.isNotEmpty()) { "空列表" } } }
            if (p.hasCategories) {
                val cats = step("$k categories") { p.categories().also { check(it.isNotEmpty()) { "空列表" } } }
                cats?.firstOrNull()?.let { c ->
                    step("$k categoryRooms ${c.name}") { p.categoryRooms(c, 1).also { check(it.isNotEmpty()) { "空列表" } } }
                }
            }
            if (p.canSearch) step("$k search") { p.search("英雄联盟", 1).also { check(it.isNotEmpty()) { "空列表" } } }
            val id = rooms?.firstOrNull { it.isLive }?.id ?: continue
            step("$k room $id") { p.room(id) }
            val info = step("$k play") { p.play(id).also { check(it.lines.isNotEmpty()) } }
            info?.let {
                step("$k stream") {
                    val line = it.lines.first()
                    val request = Request.Builder().url(line.url)
                    line.headers.forEach { (n, v) -> request.header(n, v) }
                    http.newCall(request.build()).execute().use { r ->
                        check(r.isSuccessful) { "HTTP ${r.code}" }
                        "HTTP ${r.code} ${r.body.source().readByteString(16).hex()}"
                    }
                }
                step("$k qualities") { it.qualities.joinToString { q -> "${q.id}:${q.name}" } + " current=${it.current}" }
            }
            if (p.hasDanmaku) for (room in if (k == "douyin") rooms.sortedBy { "歌" in it.title || "歌" in it.anchor }.take(5) else rooms.take(1)) {
                var count = 0
                step("$k danmaku ${room.id} ${room.anchor}") {
                    try {
                        p.danmaku(room.id).take(4).collect { count++; println("PROBE msg  $k ${it.text.take(30)}") }
                    } finally {
                        println("PROBE count $k ${room.id} = $count")
                    }
                }
            }
        }
        // B站分区列表的备选接口
        step("bili buvid") { com.nlhaiuy.nlive.platform.Bilibili.get("https://api.bilibili.com/x/frontend/finger/spi") }
        val spi = step("bili spi") { com.nlhaiuy.nlive.platform.Bilibili.get("https://api.bilibili.com/x/frontend/finger/spi") }
        val candidates = mapOf(
            "room/v1/area/getRoomList" to "https://api.live.bilibili.com/room/v1/area/getRoomList?platform=web&parent_area_id=2&cate_id=0&area_id=86&sort_type=online&page=1&page_size=30",
            "room/v3/area/getRoomList" to "https://api.live.bilibili.com/room/v3/area/getRoomList?platform=web&parent_area_id=2&area_id=86&sort_type=online&page=1&page_size=30",
            "second/getList plain" to "https://api.live.bilibili.com/xlive/web-interface/v1/second/getList?platform=web&parent_area_id=2&area_id=86&page=1"
        )
        for ((name, url) in candidates) {
            val cookie = "buvid3=${spi?.optString("b_3")}; buvid4=${spi?.optString("b_4")}"
            step("alt $name") {
                com.nlhaiuy.nlive.platform.fetch(url, mapOf("Cookie" to cookie, "Referer" to "https://live.bilibili.com/")).take(150)
            }
        }
        step("alt second/getList signed buvid4") {
            val cookie = "buvid3=${spi?.optString("b_3")}; buvid4=${spi?.optString("b_4")}"
            val b = com.nlhaiuy.nlive.platform.Bilibili
            val q = b.signed("area_id=86&page=1&parent_area_id=2&platform=web&sort_type=", cookie)
            b.get("/xlive/web-interface/v1/second/getList?$q", cookie)
        }

        for (account in accounts.filter { it.key in qrPlatforms }) {
            val session = step("${account.key} qr generate") { startQrLogin(account) }
            session?.let { step("${account.key} qr poll") { it.poll() } }
        }
    }
}
