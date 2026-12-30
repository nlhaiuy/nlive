package com.nlhaiuy.nlive.player

import android.annotation.SuppressLint
import android.app.Activity
import android.media.AudioManager
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.roundToInt

/** 画面左半边上下滑调亮度，右半边调音量；单击仍然呼出控制栏。 */
@SuppressLint("ClickableViewAccessibility")
fun Activity.attachGestures(view: View) {
    val audio = getSystemService(AudioManager::class.java)
    var startBrightness = 0f
    var startVolume = 0
    var toast: Toast? = null

    fun show(text: String) {
        toast?.cancel()
        toast = Toast.makeText(this, text, Toast.LENGTH_SHORT).also { it.show() }
    }

    val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            startBrightness = window.attributes.screenBrightness.takeIf { it >= 0 } ?: 0.5f
            startVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            view.performClick()
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            val start = e1 ?: return false
            val dy = start.y - e2.y
            if (abs(dy) < abs(e2.x - start.x) || view.height == 0) return false
            val delta = dy / view.height
            if (start.x < view.width / 2) {
                val value = (startBrightness + delta).coerceIn(0.01f, 1f)
                window.attributes = window.attributes.apply { screenBrightness = value }
                show("亮度 ${(value * 100).roundToInt()}%")
            } else {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val value = (startVolume + delta * max).roundToInt().coerceIn(0, max)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
                show("音量 ${value * 100 / max}%")
            }
            return true
        }
    })
    view.setOnTouchListener { _, event -> detector.onTouchEvent(event) || true }
}
