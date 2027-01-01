package com.nlhaiuy.nlive

import com.nlhaiuy.nlive.platform.LivePlatform
import com.nlhaiuy.nlive.platform.Stream
import com.nlhaiuy.nlive.platform.http
import com.nlhaiuy.nlive.platform.platforms
import com.nlhaiuy.nlive.data.resolveLink
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Request
import org.junit.Test

/** 各平台的核心流程逐个房间、逐个清晰度、逐条线路实测。只报告，不让构建失败。 */
class CoreTest {
    private fun probe(line: Stream): String = try {
        val request = Request.Builder().url(line.url)
        line.headers.forEach { (k, v) -> request.header(k, v) }
        http.newCall(request.build()).execute().use { r ->
            if (!r.isSuccessful) "HTTP${r.code}" else { r.body.source().require(16); "ok" }
        }
    } catch (e: Exception) {
        "${e.javaClass.simpleName}"
    }

    private fun why(e: Throwable) = "${e.javaClass.simpleName}: ${e.message?.take(120)}"

    @Test
    fun core() = runBlocking {
        for (p in platforms) {
            val k = p.key
            val rooms = try { p.recommend(1) } catch (e: Exception) { println("CORE $k recommend FAIL ${why(e)}"); continue }
            val page2 = try { p.recommend(2).count { r -> rooms.none { it.id == r.id } }.toString() } catch (e: Exception) { why(e) }
            println("CORE $k recommend=${rooms.size} page2new=$page2")
            for (room in rooms.take(6)) {
                try {
                    withTimeout(60_000) {
                        val detail = p.room(room.id)
                        val info = p.play(room.id)
                        val lines = info.lines.map { probe(it) }
                        val others = info.qualities.filter { it.id != info.current }.map { q ->
                            try {
                                val r = p.play(room.id, q.id)
                                "${q.name}=${probe(r.lines.first())}" + if (r.current != q.id) "(实得${r.current})" else ""
                            } catch (e: Exception) {
                                "${q.name}=${why(e)}"
                            }
                        }
                        println("CORE $k ${room.id} live=${detail.isLive} started=${detail.startedAt > 0} cur=${info.current} lines=$lines $others")
                    }
                } catch (e: Throwable) {
                    println("CORE $k ${room.id} FAIL ${why(e)}")
                }
            }
            if (p.canSearch) for (word in listOf("王者荣耀", "户外")) {
                try { println("CORE $k search $word=${p.search(word, 1).size} page2=${p.search(word, 2).size}") }
                catch (e: Exception) { println("CORE $k search $word FAIL ${why(e)}") }
            }
            if (p.hasCategories) try {
                val cats = p.categories()
                val empty = cats.shuffled(java.util.Random(1)).take(6).map { c ->
                    c.name + "=" + try { p.categoryRooms(c, 1).size.toString() } catch (e: Exception) { why(e) }
                }
                println("CORE $k categories=${cats.size} $empty")
            } catch (e: Exception) { println("CORE $k categories FAIL ${why(e)}") }
            if (p.hasDanmaku) for (room in rooms.take(2)) {
                var count = 0
                try {
                    withTimeout(25_000) { p.danmaku(room.id).filter { it.user.isNotEmpty() }.take(3).collect { count++ } }
                    println("CORE $k danmaku ${room.id} =$count")
                } catch (e: Throwable) { println("CORE $k danmaku ${room.id} =$count ${why(e)}") }
            }
            try { println("CORE $k missing room -> ${p.room("999999999999").isLive}") }
            catch (e: Exception) { println("CORE $k missing room -> ${why(e)}") }
        }
        for (text in listOf(
            "https://www.douyu.com/topic/xxx?rid=9999", "https://m.douyu.com/9999", "https://m.huya.com/660000",
            "https://live.bilibili.com/h5/6", "看直播 https://live.douyin.com/123456?from=share"
        )) println("CORE link $text -> " + resolveLink(text)?.let { it.first.key + ":" + it.second })
    }
}
