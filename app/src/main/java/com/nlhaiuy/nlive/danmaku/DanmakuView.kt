package com.nlhaiuy.nlive.danmaku

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import com.nlhaiuy.nlive.data.DanmakuConfig

/** 从右向左滚动的弹幕层。轨道排满时丢弃新弹幕，避免重叠。 */
class DanmakuView(context: Context) : View(context) {
    private class Item(val text: String, val color: Int, val width: Float, val lane: Int, var x: Float)

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        setShadowLayer(2 * density, 0f, 0f, Color.BLACK)
    }
    private val items = ArrayList<Item>()
    private var lastFrame = 0L
    private var lineHeight = 0f

    var config = DanmakuConfig()
        set(value) {
            field = value
            paint.textSize = value.size * density
            paint.isFakeBoldText = value.bold
            lineHeight = value.size * 1.4f * density
            clear()
        }

    init {
        config = DanmakuConfig.load(context)
    }

    fun add(text: String, color: Int = 0) {
        if (width == 0 || config.blocks(text)) return
        val lanes = (height * (config.area.coerceAtMost(1f - config.top)) / lineHeight).toInt().coerceAtLeast(1)
        val gap = 24 * density
        val lane = (0 until lanes).firstOrNull { lane ->
            items.none { it.lane == lane && it.x + it.width + gap > width }
        } ?: return
        if (items.isEmpty()) lastFrame = System.nanoTime()
        val shown = if (config.colorful && color in 1..0xFFFFFF) color or Color.BLACK else Color.WHITE
        items.add(Item(text, shown, paint.measureText(text), lane, width.toFloat()))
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
        val step = width / 8f * config.speed * seconds
        items.forEach {
            it.x -= step
            // 颜色带上当前的不透明度
            paint.color = it.color
            paint.alpha = (config.opacity * 255).toInt()
            canvas.drawText(it.text, it.x, height * config.top + (it.lane + 1) * lineHeight, paint)
        }
        items.removeAll { it.x + it.width < 0 }
        if (items.isNotEmpty()) postInvalidateOnAnimation()
    }
}
