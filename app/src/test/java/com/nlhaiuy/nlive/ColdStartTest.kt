package com.nlhaiuy.nlive

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.test.core.app.ActivityScenario
import com.nlhaiuy.nlive.platform.Bilibili
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-xhdpi")
class ColdStartTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun settle(seconds: Int) = repeat(seconds * 4) {
        Thread.sleep(250)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        rule.mainClock.advanceTimeBy(250)
    }

    @Test
    fun followListOpensAtTop() {
        // 没开播的在前、开播的在后，状态查回来后顺序会变
        val offline = (1..12).map { "huya:999999999$it" }
        val live = runBlocking { Bilibili.recommend(1).take(6).map { "bili:${it.id}" } }
        RuntimeEnvironment.getApplication().getSharedPreferences("live", Context.MODE_PRIVATE).edit()
            .putString("follows", (offline + live).joinToString(",")).putBoolean("set_auto_update", false).apply()
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use {
            settle(15)
            val value = rule.onAllNodes(hasScrollToIndexAction()).onLast()
                .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
            println("COLD scroll=$value live=${live.size}")
            assertEquals(0f, value, 1f)
        }
    }
}
