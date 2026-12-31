package com.nlhaiuy.nlive

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.nlhaiuy.nlive.danmaku.DanmakuView
import com.nlhaiuy.nlive.data.DanmakuConfig
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/** 在亮暗渐变背景上渲染弹幕，输出图片，并检查同一轨道不重叠。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w640dp-h360dp-land-xhdpi")
class DanmakuShotTest {
    @Test
    fun render() {
        val view = DanmakuView(RuntimeEnvironment.getApplication())
        view.layout(0, 0, 1280, 720)
        view.config = DanmakuConfig(size = 18f, area = 0.7f)
        val words = listOf(
            "哈哈哈哈", "主播好强！", "666666", "这波操作可以的", "来了来了", "晚上好呀",
            "这是一条特别特别长的弹幕，用来检查长弹幕会不会追上前面那一条", "nice", "GG 😂", "前方高能"
        )
        val colors = listOf(0, 0, 0, 0xFF5555, 0x55DDFF, 0x7AC84B, 0xFFD700)
        val random = Random(7)
        val items = DanmakuView::class.java.getDeclaredField("items").apply { isAccessible = true }
        var overlaps = 0
        for (step in 0 until 1500) {
            if (step % 8 == 0) view.add(words[random.nextInt(words.size)] + " ".repeat(step % 3), colors[random.nextInt(colors.size)])
            view.advance(1f / 60)
            val rows = (items.get(view) as List<*>).map { item ->
                fun value(name: String) = item!!.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(item)
                Triple(value("lane") as Int, value("x") as Float, (value("image") as Bitmap).width)
            }.groupBy { it.first }
            rows.values.forEach { row ->
                row.sortedBy { it.second }.zipWithNext { a, b -> if (a.second + a.third > b.second) overlaps++ }
            }
            if (step == 1499) {
                val shot = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(shot)
                val paint = Paint().apply {
                    shader = LinearGradient(0f, 0f, 1280f, 0f, Color.rgb(20, 30, 50), Color.rgb(245, 240, 225), Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, 1280f, 720f, paint)
                view.draw(canvas)
                File("build/danmaku.png").apply { parentFile!!.mkdirs() }.outputStream()
                    .use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
                val small = java.io.ByteArrayOutputStream()
                Bitmap.createScaledBitmap(shot, 960, 540, true).compress(Bitmap.CompressFormat.JPEG, 82, small)
                java.util.Base64.getEncoder().encodeToString(small.toByteArray()).chunked(4000).forEach { println("IMG:$it") }
                println("SHOT items=${rows.values.sumOf { it.size }} overlaps=$overlaps")
            }
        }
        assertTrue("同一轨道出现重叠 $overlaps 次", overlaps == 0)
    }
}
