package com.nlhaiuy.nlive

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.nlhaiuy.nlive.data.DanmakuConfig
import com.nlhaiuy.nlive.platform.PlayInfo
import com.nlhaiuy.nlive.platform.Quality
import com.nlhaiuy.nlive.ui.PlayerOptions
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-xhdpi")
class PanelShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun options() {
        val sample = PlayInfo(10000, listOf("原画", "蓝光", "超清", "高清").mapIndexed { i, n -> Quality(10000 - i, n) }, emptyList())
        rule.setContent {
            MaterialTheme {
                Surface {
                    PlayerOptions(
                        info = sample, onQuality = {}, lineCount = 3, line = 0, onLine = {},
                        config = DanmakuConfig(), onConfig = {}
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val out = java.io.ByteArrayOutputStream()
            Bitmap.createScaledBitmap(bitmap, view.width / 2, view.height / 2, true)
                .compress(Bitmap.CompressFormat.JPEG, 80, out)
            java.util.Base64.getEncoder().encodeToString(out.toByteArray()).chunked(4000)
                .forEach { println("UI:options:$it") }
        }
    }
}
