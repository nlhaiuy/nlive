package com.nlhaiuy.nlive

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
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
        // 底部面板和对话框是单独的窗口，依次画到同一张图上
        val views = android.view.inspector.WindowInspector.getGlobalWindowViews()
        val main = it.window.decorView
        val bitmap = Bitmap.createBitmap(main.width, main.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        main.draw(canvas)
        views.filter { v -> v !== main && v.width > 0 }.forEach { v ->
            canvas.drawColor(0x55000000)
            canvas.save()
            canvas.translate((main.width - v.width) / 2f, (main.height - v.height) / 2f)
            v.draw(canvas)
            canvas.restore()
        }
        val out = java.io.ByteArrayOutputStream()
        Bitmap.createScaledBitmap(bitmap, main.width / 2, main.height / 2, true)
            .compress(Bitmap.CompressFormat.JPEG, 80, out)
        java.util.Base64.getEncoder().encodeToString(out.toByteArray()).chunked(4000).forEach { s -> println("UI:$name:$s") }
    }

    private fun back() {
        rule.runOnUiThread {
            val top = android.view.inspector.WindowInspector.getGlobalWindowViews().last()
            listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP).forEach {
                top.dispatchKeyEvent(android.view.KeyEvent(it, android.view.KeyEvent.KEYCODE_BACK))
            }
        }
        settle(2)
    }

    private fun press(description: String) =
        rule.onAllNodes(hasContentDescription(description)).onFirst().performSemanticsAction(SemanticsActions.OnClick)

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
            .putString("follows", follows.joinToString(",")).putBoolean("set_auto_update", false).putBoolean("danmaku", false).apply()
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun step(name: String, action: () -> Unit) {
                runCatching {
                    action()
                    settle(8)
                    shot(scenario, name)
                }.onFailure { println("UIFAIL $name $it"); it.printStackTrace() }
            }
            step("history") {
                tap("历史")
            }
            step("categories") {
                tap("推荐", last = true)
                settle(3)
                rule.onAllNodesWithText("分区").onFirst().performSemanticsAction(SemanticsActions.OnClick)
            }
            step("results") {
                back()
                settle(2)
                tap("搜索", last = true)
                settle(2)
                rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).onFirst().performTextInput("音乐")
                settle(1)
                rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).onFirst().performImeAction()
            }
            step("player") {
                tap("关注", last = true)
                settle(2)
                tap("关注")
                settle(2)
                rule.onAllNodesWithText("直播中", substring = true).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            }
            step("options") { press("设置") }
            step("full") {
                back()
                settle(2)
                press("全屏")
                RuntimeEnvironment.setQualifiers("+land")
                settle(2)
                rule.onAllNodes(androidx.compose.ui.test.isRoot()).onFirst().performTouchInput { click(center) }
            }
        }
    }
}
