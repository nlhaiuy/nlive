package com.nlhaiuy.nlive

import com.nlhaiuy.nlive.platform.platforms
import com.nlhaiuy.nlive.platform.popularity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AvatarTest {
    @Test
    fun format() {
        assertEquals("", popularity("0"))
        assertEquals("", popularity(""))
        assertEquals("999", popularity("999"))
        assertEquals("1万", popularity("10000"))
        assertEquals("2270.5万", popularity("22704648"))
        assertEquals("1.2亿", popularity("120000000"))
        assertEquals("2万+", popularity("2万+"))
    }

    @Test
    fun everyPlatform() = runBlocking {
        for (p in platforms) {
            fun report(what: String, rooms: List<com.nlhaiuy.nlive.platform.Room>) = println(
                "AVA ${p.key} $what n=${rooms.size} avatar=${rooms.count { it.avatar.startsWith("http") }} " +
                    "viewers=${rooms.count { it.viewers.isNotEmpty() }} title=${rooms.count { it.title.isNotEmpty() }} " +
                    "live=${rooms.count { it.isLive }} e.g. ${rooms.firstOrNull()?.viewers} ${rooms.firstOrNull()?.avatar?.take(60)}"
            )
            runCatching {
                val list = p.recommend(1)
                report("recommend", list)
                report("room", listOf(p.room(list.first().id)))
                if (p.canSearch) report("search", p.search("音乐", 1))
                if (p.hasCategories) report("category", p.categoryRooms(p.categories().first(), 1))
            }.onFailure { println("AVA ${p.key} FAIL $it") }
        }
    }
}
