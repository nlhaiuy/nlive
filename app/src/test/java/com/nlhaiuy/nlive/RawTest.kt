package com.nlhaiuy.nlive

import com.nlhaiuy.nlive.data.resolveLink
import com.nlhaiuy.nlive.platform.Douyu
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RawTest {
    @Test
    fun douyu() = runBlocking {
        for ((text, id) in listOf(
            "https://www.douyu.com/topic/xxx?rid=9999" to "9999", "https://www.douyu.com/topic/a?x=1&rid=52" to "52",
            "https://www.douyu.com/9999" to "9999", "https://m.douyu.com/9999?a=1" to "9999"
        )) assertEquals(id, resolveLink(text)?.second)
        val error = runCatching { Douyu.room("999999999999") }.exceptionOrNull()
        println("RAW missing=${error?.message}")
        assertEquals("房间不存在", error?.message)
        val n = Douyu.search("王者荣耀", 1).size
        println("RAW search=$n info=${Douyu.play("9999").current}")
        assertTrue(n > 0)
    }
}
