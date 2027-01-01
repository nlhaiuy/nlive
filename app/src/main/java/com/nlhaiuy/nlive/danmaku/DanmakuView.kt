package com.nlhaiuy.nlive.danmaku

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.Choreographer
import android.view.View
import com.nlhaiuy.nlive.data.DanmakuConfig
import com.nlhaiuy.nlive.log.PlayLog
import kotlin.math.ceil
import kotlin.math.min

/**
 * 从右向左滚动的弹幕层。
 * 每条弹幕带描边，只绘制一次并缓存为图片。
 * 和 B站网页一样，每条在屏上停留时间相同，越长越快，但保证不追上前一条。
 * 超过一屏宽的不再加速，改为停留更久。
 * 轨道排满时短暂排队，超时丢弃。
 */
class DanmakuView(context: Context) : View(context) {
    private class Item(val text: String, val image: Bitmap, val lane: Int, var x: Float, var speed: Float)
    private class Pending(val text: String, val color: Int, var age: Float = 0f)

    private val density = resources.displayMetrics.density
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val items = ArrayList<Item>()
    private val pending = ArrayDeque<Pending>()
    private var lineHeight = 0f
    private var baseline = 0f
    private var laidWidth = 0 // 上一次有效布局的宽度

    private var running = false
    private var lastFrame = 0L
    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val seconds = if (lastFrame == 0L) 0f else ((frameTimeNanos - lastFrame) / 1e9f).coerceIn(0f, 0.1f)
            // 弹幕在滚时两帧隔得太久，就是界面卡住了（超过 3 秒的是切后台，不算）
            val gap = if (lastFrame == 0L) 0L else (frameTimeNanos - lastFrame) / 1_000_000
            if (gap in 250..3000 && windowVisibility == VISIBLE) PlayLog.add("界面停顿 $gap 毫秒（弹幕 ${items.size} 条）")
            lastFrame = frameTimeNanos
            advance(seconds)
            invalidate()
            if (items.isEmpty() && pending.isEmpty()) running = false
            else Choreographer.getInstance().postFrameCallback(this)
        }
    }

    var config = DanmakuConfig()
        set(value) {
            val old = field
            field = value
            textPaint.textSize = value.size * density
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, if (value.bold) 700 else 500, false)
            val metrics = textPaint.fontMetrics
            lineHeight = (metrics.descent - metrics.ascent) * 1.15f
            baseline = -metrics.ascent + value.stroke * density
            imagePaint.alpha = (value.opacity * 255).toInt()
            // 只有影响排版或缓存图片的改动才清屏
            if (old.size != value.size || old.bold != value.bold || old.stroke != value.stroke ||
                old.colorful != value.colorful || old.area != value.area || old.top != value.top ||
                old.blocked != value.blocked
            ) clear() else invalidate()
        }

    init {
        config = DanmakuConfig.load(context)
    }

    fun add(text: String, color: Int = 0) {
        val line = text.replace('\n', ' ').trim()
        if (width == 0 || line.isEmpty() || config.blocks(line)) return
        if (config.merge && (items.any { it.text == line } || pending.any { it.text == line })) return
        if (pending.size >= MAX_PENDING) pending.removeFirst()
        pending.addLast(Pending(line, color))
        start()
    }

    fun clear() {
        items.clear()
        pending.clear()
        invalidate()
    }

    /** 前进 seconds 秒，并把排队的弹幕放进空出来的轨道。 */
    internal fun advance(seconds: Float) {
        items.forEach { it.x -= it.speed * seconds }
        items.removeAll { it.x + it.image.width < 0 }
        pending.forEach { it.age += seconds }
        pending.removeAll { it.age > MAX_WAIT }
        while (pending.isNotEmpty()) {
            if (!place(pending.first())) break
            pending.removeFirst()
        }
    }

    private fun place(next: Pending): Boolean {
        val lanes = lanes()
        val textWidth = textPaint.measureText(next.text)
        // 从进屏到完全离开的时间固定；超过一屏宽的按一屏宽的速度走
        val length = textWidth + config.stroke * density * 2
        val speed = (width + min(length, width.toFloat())) / DURATION * config.speed
        val gap = 28 * density
        val lane = (0 until lanes).firstOrNull { lane ->
            val last = items.lastOrNull { it.lane == lane } ?: return@firstOrNull true
            val right = last.x + last.image.width
            // 前一条已完全进入屏幕，且在它离开前新的一条追不到左边缘
            right + gap <= width && speed * (right / last.speed) <= width
        } ?: return false
        items.add(Item(next.text, render(next.text, next.color, textWidth), lane, width.toFloat(), speed))
        return true
    }

    private fun render(text: String, color: Int, textWidth: Float): Bitmap {
        val stroke = config.stroke * density
        val image = Bitmap.createBitmap(
            ceil(textWidth + stroke * 2).toInt().coerceIn(1, 4096),
            ceil(lineHeight + stroke * 2).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(image)
        val fill = if (config.colorful && color in 1..0xFFFFFF) color or Color.BLACK else Color.WHITE
        if (stroke > 0) {
            textPaint.style = Paint.Style.STROKE
            textPaint.strokeWidth = stroke * 2
            textPaint.strokeJoin = Paint.Join.ROUND
            textPaint.color = 0xCC000000.toInt()
            canvas.drawText(text, stroke, baseline, textPaint)
        }
        textPaint.style = Paint.Style.FILL
        textPaint.color = fill
        canvas.drawText(text, stroke, baseline, textPaint)
        return image
    }

    private fun start() {
        if (running || !isAttachedToWindow) return
        running = true
        lastFrame = 0L
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frame)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (items.isNotEmpty() || pending.isNotEmpty()) start()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    /** 竖屏和全屏切换时保留屏上的弹幕，按新宽度换算位置和速度。 */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        if (laidWidth > 0 && laidWidth != w) {
            items.forEach {
                // 保持已走过的时间比例
                val length = it.image.width
                it.x = w - (laidWidth - it.x) * (w + length).toFloat() / (laidWidth + length)
                it.speed *= (w + min(length, w)).toFloat() / (laidWidth + min(length, laidWidth))
            }
        }
        laidWidth = w
        // 放不下的轨道和变窄后挤在一起的弹幕去掉
        val lanes = lanes()
        val ends = HashMap<Int, Float>()
        items.removeAll { item ->
            val overlaps = item.x < (ends[item.lane] ?: -Float.MAX_VALUE)
            if (!overlaps) ends[item.lane] = item.x + item.image.width
            item.lane >= lanes || overlaps
        }
        // 重新挂上帧回调，避免布局切换后停住
        stop()
        if (items.isNotEmpty() || pending.isNotEmpty()) start()
        invalidate()
    }

    private fun lanes(): Int =
        (height * config.area.coerceAtMost(1f - config.top) / lineHeight).toInt().coerceAtLeast(1)

    override fun onDraw(canvas: Canvas) {
        val top = height * config.top + 2 * density
        items.forEach { canvas.drawBitmap(it.image, it.x, top + it.lane * lineHeight, imagePaint) }
    }

    private companion object {
        const val MAX_PENDING = 40
        const val MAX_WAIT = 3f
        const val DURATION = 10f // 1 倍速时每条弹幕的停留秒数
    }
}
