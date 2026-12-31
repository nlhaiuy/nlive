package com.nlhaiuy.nlive

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ActivityScenario
import com.nlhaiuy.nlive.platform.platforms
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-xhdpi")
class UiShotTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun settle(seconds: Int) = repeat(seconds * 4) {
        Thread.sleep(250)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        rule.mainClock.advanceTimeBy(250)
    }

    private fun shot(scenario: ActivityScenario<MainActivity>, name: String) = scenario.onActivity {
        val view = it.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val out = java.io.ByteArrayOutputStream()
        Bitmap.createScaledBitmap(bitmap, view.width / 2, view.height / 2, true)
            .compress(Bitmap.CompressFormat.JPEG, 80, out)
        java.util.Base64.getEncoder().encodeToString(out.toByteArray()).chunked(4000).forEach { s -> println("UI:$name:$s") }
    }

    private fun tap(text: String, last: Boolean = false) {
        val nodes = rule.onAllNodesWithText(text)
        (if (last) nodes.onLast() else nodes.onFirst()).performClick()
    }

    @Test
    fun screens() {
        val follows = runBlocking {
            platforms.take(3).flatMap { p ->
                runCatching { p.recommend(1).take(2).map { "${p.key}:${it.id}" } }.getOrDefault(emptyList())
            }
        }
        RuntimeEnvironment.getApplication().getSharedPreferences("live", Context.MODE_PRIVATE).edit()
            .putString("follows", follows.joinToString(",")).putBoolean("set_auto_update", false).apply()
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun step(name: String, action: () -> Unit) {
                runCatching {
                    action()
                    settle(8)
                    shot(scenario, name)
                }.onFailure { println("UIFAIL $name $it"); it.printStackTrace() }
            }
            step("follow") {}
            step("recommend") { tap("推荐", last = true) }
            step("search") { tap("搜索", last = true) }
            step("settings") { tap("设置", last = true) }
            step("finding") {
                tap("关注", last = true)
                settle(2)
                rule.onAllNodes(hasContentDescription("在关注中查找")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            }
            step("menu") {
                rule.onAllNodes(hasContentDescription("关闭查找")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
                settle(2)
                rule.onAllNodes(hasContentDescription("操作")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            }
            step("player") {
                tap("取消", last = true)
                settle(2)
                rule.onAllNodesWithText("直播中", substring = true).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            }
        }
    }
}
