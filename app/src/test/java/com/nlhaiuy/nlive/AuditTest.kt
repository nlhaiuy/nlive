package com.nlhaiuy.nlive

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-xhdpi")
class AuditTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun settle(seconds: Int) = repeat(seconds * 4) {
        Thread.sleep(250)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        rule.mainClock.advanceTimeBy(250)
    }

    private fun tap(text: String) {
        rule.onAllNodesWithText(text).onLast().performSemanticsAction(SemanticsActions.OnClick)
        settle(3)
    }

    private fun count(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size

    private fun prefs() = RuntimeEnvironment.getApplication().getSharedPreferences("live", Context.MODE_PRIVATE)

    @Test
    fun failedRoomStillShowsAnchor() {
        prefs().edit().putBoolean("set_auto_update", false).putString("follows", "bili:999999999999")
            .putString("follow_cache", """{"bili:999999999999":{"a":"测试主播","t":"测试标题","c":"","f":""}}""").apply()
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use {
            settle(8)
            println("AUDIT card name=${count("测试主播")} failed=${count("查询失败")} pending=${count("查询中")}")
            assertTrue(count("查询失败") > 0)
            rule.onAllNodesWithText("测试标题").onLast().performSemanticsAction(SemanticsActions.OnClick)
            settle(8)
            println("AUDIT player name=${count("测试主播")} title=${count("测试标题")} retry=${count("重试")}")
            assertTrue(count("测试主播") > 0)
            assertTrue(count("测试标题") > 0)
            assertTrue(count("重试") > 0)
        }
    }

    @Test
    fun searchFollowsPlatform() {
        prefs().edit().putBoolean("set_auto_update", false).putString("platform", "bili").apply()
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use {
            settle(3)
            tap("搜索")
            rule.onAllNodes(hasSetTextAction()).onLast().performTextInput("英雄联盟")
            settle(1)
            rule.onAllNodes(hasSetTextAction()).onLast().performImeAction()
            settle(8)
            val first = count("直播") + count("人气")
            tap("斗鱼")
            settle(8)
            println("AUDIT search bili=$first douyu=${count("人气")} none=${count("没有结果")}")
            assertTrue(count("人气") > 0)
        }
    }

    @Test
    fun historyStatusAndConfirm() {
        prefs().edit().putBoolean("set_auto_update", false).putString("follows", "bili:21144080").putString("group", "甲")
            .putString("groups", """{"bili:21144080":"甲"}""")
            .putString("history", """[{"k":"bili:6","a":"历史主播","t":"历史标题","c":"","f":""}]""").apply()
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use {
            settle(8)
            assertTrue(prefs().getString("group", "") == "甲")
            tap("历史")
            settle(8)
            println("AUDIT history live=${count("直播中")} off=${count("未开播")}")
            assertTrue(count("直播中") + count("未开播") > 0)
            rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("操作")).onLast()
                .performSemanticsAction(SemanticsActions.OnClick)
            settle(2)
            println("AUDIT confirm=${count("删除这条观看记录")}")
            assertTrue(count("删除这条观看记录") > 0)
            tap("取消")
            assertTrue(prefs().getString("history", "")!!.contains("历史主播"))
            // 历史查询不能冲掉关注缓存
            assertTrue(prefs().getString("follow_cache", "")!!.contains("21144080"))
        }
    }
}
