package com.nlhaiuy.nlive

import com.nlhaiuy.nlive.data.accounts
import com.nlhaiuy.nlive.data.qrPlatforms
import com.nlhaiuy.nlive.data.startQrLogin
import com.nlhaiuy.nlive.platform.http
import com.nlhaiuy.nlive.platform.platforms
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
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
            if (p.hasDanmaku) step("$k danmaku") { p.danmaku(id).take(4).toList() }
        }
        for (account in accounts.filter { it.key in qrPlatforms }) {
            val session = step("${account.key} qr generate") { startQrLogin(account) }
            session?.let { step("${account.key} qr poll") { it.poll() } }
        }
    }
}
