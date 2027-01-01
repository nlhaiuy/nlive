package com.nlhaiuy.nlive

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.request.allowHardware
import com.nlhaiuy.nlive.platform.Bilibili
import com.nlhaiuy.nlive.platform.Douyu
import com.nlhaiuy.nlive.ui.Card
import com.nlhaiuy.nlive.ui.RoomGrid
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h600dp-xhdpi")
class CardShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun cards() {
        SingletonImageLoader.setSafe { ImageLoader.Builder(it).allowHardware(false).build() }
        val rooms = runBlocking { Bilibili.recommend(1).take(3) + Douyu.recommend(1).take(3) }
        rule.setContent {
            MaterialTheme {
                Surface {
                    RoomGrid(rooms.map { Card(it.id, it, "直播中") }, onOpen = {}, onMore = {})
                }
            }
        }
        repeat(40) {
            Thread.sleep(250)
            shadowOf(android.os.Looper.getMainLooper()).idle()
            rule.mainClock.advanceTimeBy(250)
        }
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val out = java.io.ByteArrayOutputStream()
            Bitmap.createScaledBitmap(bitmap, view.width / 2, view.height / 2, true)
                .compress(Bitmap.CompressFormat.JPEG, 80, out)
            java.util.Base64.getEncoder().encodeToString(out.toByteArray()).chunked(4000)
                .forEach { println("UI:cards:$it") }
        }
    }
}
