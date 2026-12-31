package com.nlhaiuy.nlive

import android.graphics.Bitmap
import android.graphics.Canvas
import com.nlhaiuy.nlive.danmaku.DanmakuView
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 竖屏切到全屏再切回，弹幕应保留，新弹幕照常出现。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-port-xhdpi")
class DanmakuRotateTest {
    private fun count(view: DanmakuView) =
        (DanmakuView::class.java.getDeclaredField("items").apply { isAccessible = true }.get(view) as List<*>).size

    private fun visiblePixels(view: DanmakuView): Int {
        val shot = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(shot))
        val pixels = IntArray(shot.width * shot.height)
        shot.getPixels(pixels, 0, shot.width, 0, 0, shot.width, shot.height)
        return pixels.count { it ushr 24 > 0 }
    }

    @Test
    fun rotate() {
        val view = DanmakuView(RuntimeEnvironment.getApplication())
        view.layout(0, 0, 720, 405)
        repeat(6) { view.add("竖屏弹幕 $it") }
        repeat(120) { view.advance(1f / 60) }
        val before = count(view)
        for ((w, h) in listOf(1600 to 720, 720 to 405, 1600 to 720)) {
            view.layout(0, 0, w, h)
            val kept = count(view)
            view.add("切换后的新弹幕 $w")
            repeat(60) { view.advance(1f / 60) }
            println("ROTATE ${w}x$h before=$before kept=$kept now=${count(view)} pixels=${visiblePixels(view)}")
            assertTrue("切换后弹幕丢失", kept > 0)
            assertTrue("切换后看不到弹幕", visiblePixels(view) > 0)
        }
    }
}
