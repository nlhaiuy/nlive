package com.nlhaiuy.nlive

import com.nlhaiuy.nlive.data.DanmakuConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockTest {
    @Test
    fun wholeMessageStaysOneRule() {
        for (text in listOf("666", "来了 来了", "a/b，c", "（?.*）[x]{1}", "/正则/", "1+1=2 \\o/ ^$|")) {
            val config = DanmakuConfig().withBlocked(text)
            assertTrue(text, config.blocks("前$text 后"))
            assertFalse(text, config.blocks("无关内容 c b"))
        }
        val both = DanmakuConfig(blocked = "广告").withBlocked("来了 来了")
        assertTrue(both.blocks("广告"))
        assertFalse(both.blocks("来了"))
    }
}
