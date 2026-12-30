package com.nlhaiuy.nlive.danmaku

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/** 从右向左滚动的弹幕层。轨道排满时丢弃新弹幕，避免重叠。 */
class DanmakuView(context: Context) : View(context) {
    private class Item(val text: String, val width: Float, val lane: Int, var x: Float)

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 16 * density
        setShadowLayer(2 * density, 0f, 0f, Color.BLACK)
    }
    private val lineHeight = 22 * density
    private val items = ArrayList<Item>()
    private var lastFrame = 0L

    fun add(text: String) {
        if (width == 0) return
        val lanes = (height * 0.6f / lineHeight).toInt().coerceAtLeast(1)
        val gap = 24 * density
        val lane = (0 until lanes).firstOrNull { lane ->
            items.none { it.lane == lane && it.x + it.width + gap > width }
        } ?: return
        if (items.isEmpty()) lastFrame = System.nanoTime()
        items.add(Item(text, paint.measureText(text), lane, width.toFloat()))
        postInvalidateOnAnimation()
    }

    fun clear() {
        items.clear()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val seconds = ((now - lastFrame) / 1e9f).coerceIn(0f, 0.1f)
        lastFrame = now
        val step = width / 8f * seconds
        items.forEach {
            it.x -= step
            canvas.drawText(it.text, it.x, (it.lane + 1) * lineHeight, paint)
        }
        items.removeAll { it.x + it.width < 0 }
        if (items.isNotEmpty()) postInvalidateOnAnimation()
    }
}
