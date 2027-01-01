package com.nlhaiuy.nlive

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertEquals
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
class UseTest {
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

    private fun keptOn(scenario: ActivityScenario<MainActivity>): Boolean {
        var on = false
        scenario.onActivity {
            on = it.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        }
        return on
    }

    /** 列表当前的纵向滚动值。 */
    private fun scrolled(): Float = rule.onAllNodes(hasScrollToIndexAction()).onLast()
        .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    @Test
    fun keepsPlace() {
        RuntimeEnvironment.getApplication().getSharedPreferences("live", Context.MODE_PRIVATE).edit()
            .putBoolean("set_auto_update", false).putBoolean("danmaku", false).apply()
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun back() {
                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                settle(3)
            }
            settle(3)
            tap("推荐")
            settle(5)
            rule.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToIndex(10)
            settle(2)
            val before = scrolled()
            println("USE before=$before")
            assertTrue(before > 0)

            tap("关注")
            tap("推荐")
            println("USE afterTabs=${scrolled()}")
            assertEquals(before, scrolled(), 1f)

            back() // 回首页
            assertTrue(rule.onAllNodesWithText("历史").fetchSemanticsNodes().isNotEmpty())
            tap("推荐")
            println("USE afterBack=${scrolled()}")
            assertEquals(before, scrolled(), 1f)

            // 进直播间再返回
            rule.onAllNodes(androidx.compose.ui.test.hasClickAction() and androidx.compose.ui.test.hasAnyAncestor(hasScrollToIndexAction()))[1]
                .performSemanticsAction(SemanticsActions.OnClick)
            settle(5)
            assertTrue(rule.onAllNodesWithText("醒目留言").fetchSemanticsNodes().isNotEmpty())
            assertTrue(keptOn(scenario))
            tap("醒目留言")
            println("USE superchatTab=${rule.onAllNodesWithText("暂无醒目留言").fetchSemanticsNodes().size}")
            tap("聊天")
            // 竖的画面：全屏不转向
            scenario.onActivity {
                val field = MainActivity::class.java.getDeclaredField("videoTall\$delegate")
                field.isAccessible = true
                @Suppress("UNCHECKED_CAST")
                (field.get(it) as androidx.compose.runtime.MutableState<Boolean>).value = true
            }
            settle(2)
            fun present(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
            fun icon(name: String) = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(name))
            if (icon("全屏").fetchSemanticsNodes().isEmpty()) {
                rule.onAllNodes(androidx.compose.ui.test.isRoot()).onLast().performTouchInput { down(percentOffset(0.5f, 0.15f)); up() }
                settle(2)
            }
            icon("全屏").onLast().performSemanticsAction(SemanticsActions.OnClick)
            settle(2)
            scenario.onActivity { println("USE tallFull requested=${it.requestedOrientation} now=${it.resources.configuration.orientation}") }
            println("USE tallFull chatHidden=${!present("醒目留言")}")
            assertTrue(!present("醒目留言"))
            back()
            assertTrue(present("醒目留言"))
            println("USE tallFull exited")
            // 全屏换台
            RuntimeEnvironment.setQualifiers("+land")
            settle(3)
            fun showControls() {
                if (rule.onAllNodesWithText("换台").fetchSemanticsNodes().isEmpty()) {
                    rule.onAllNodes(androidx.compose.ui.test.isRoot()).onLast()
                        .performTouchInput { down(center); up() }
                    settle(2)
                }
            }
            showControls()
            scenario.onActivity { println("USE orientation=${it.resources.configuration.orientation}") }
            println("USE back=${rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("返回")).fetchSemanticsNodes().size}")
            val switch = rule.onAllNodesWithText("换台").fetchSemanticsNodes()
            println("USE switchButtons=${switch.size}")
            if (switch.isNotEmpty()) {
                tap("换台")
                assertTrue(rule.onAllNodesWithText("没有正在直播的关注").fetchSemanticsNodes().isNotEmpty())
                println("USE switchPanel=shown")
                back()
            }
            RuntimeEnvironment.setQualifiers("+port")
            settle(3)
            back()
            assertTrue(!keptOn(scenario))
            println("USE afterRoom=${scrolled()}")
            assertEquals(before, scrolled(), 1f)

            tap("推荐") // 再点一次回到顶部
            settle(3)
            println("USE afterReselect=${scrolled()}")
            assertEquals(0f, scrolled(), 1f)
        }
    }

    /** 列表条目数：能滚到的最大下标加一。 */
    private fun count(): Int {
        val grid = rule.onAllNodes(hasScrollToIndexAction()).onLast()
        var n = 0
        while (n < 500 && runCatching { grid.performScrollToIndex(n) }.isSuccess) n++
        return n
    }

    @Test
    fun loadsMoreAndFollows() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("live", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("set_auto_update", false).putString("follows", "").apply()
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use {
            settle(3)
            tap("推荐")
            settle(5)
            val first = count() // 滚到底会触发下一页
            settle(8)
            val second = count()
            println("USE items first=$first second=$second")
            assertTrue(second > first)

            rule.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToIndex(0)
            settle(2)
            rule.onAllNodes(androidx.compose.ui.test.hasClickAction() and androidx.compose.ui.test.hasAnyAncestor(hasScrollToIndexAction()))[0]
                .performSemanticsAction(SemanticsActions.OnLongClick)
            settle(2)
            println("USE follows=${prefs.getString("follows", "")}")
            assertTrue(!prefs.getString("follows", "").isNullOrEmpty())
            assertTrue(rule.onAllNodesWithText("已关注").fetchSemanticsNodes().isNotEmpty())
        }
    }
}
