package com.nlhaiuy.nlive.ui

import android.app.Activity
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** 画面手势：单击、双击，左半边上下滑调亮度，右半边调音量。 */
@Composable
fun VideoGestures(onTap: () -> Unit, onDoubleTap: () -> Unit, modifier: Modifier = Modifier) {
    val activity = LocalContext.current as Activity
    val audio = remember { activity.getSystemService(AudioManager::class.java) }
    var label by remember { mutableStateOf("") }
    var level by remember { mutableFloatStateOf(0f) }
    var left by remember { mutableStateOf(true) }
    var active by remember { mutableStateOf(false) }
    val tap by rememberUpdatedState(onTap)
    val doubleTap by rememberUpdatedState(onDoubleTap)

    Box(
        modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onTap = { tap() }, onDoubleTap = { doubleTap() }) }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { start ->
                        val edge = 32.dp.toPx()
                        active = start.y > edge && start.y < size.height - edge
                        left = start.x < size.width / 2
                        level = if (left) {
                            // 第一次调节时从系统当前亮度起步，避免突然跳变
                            activity.window.attributes.screenBrightness.takeIf { it >= 0 }
                                ?: (Settings.System.getInt(
                                    activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128
                                ) / 255f).coerceIn(0f, 1f)
                        } else {
                            audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                                audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        }
                    },
                    onDragEnd = { label = "" },
                    onDragCancel = { label = "" }
                ) { _, delta ->
                    if (!active) return@detectVerticalDragGestures
                    level = (level - delta / size.height).coerceIn(0f, 1f)
                    if (left) {
                        activity.window.attributes = activity.window.attributes.apply {
                            screenBrightness = level.coerceAtLeast(0.01f)
                        }
                    } else {
                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * max).roundToInt(), 0)
                    }
                    label = "${if (left) "亮度" else "音量"} ${(level * 100).roundToInt()}%"
                }
            }
    ) {
        if (label.isNotEmpty()) Column(
            Modifier.align(Alignment.Center)
                .background(Color(0xB3000000), RoundedCornerShape(16.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = Color.White)
            LinearProgressIndicator(progress = { level }, modifier = Modifier.width(140.dp).padding(top = 8.dp))
        }
    }
}

/** 画面上按钮背后的半透明底色。 */
val VideoScrim = Color(0x66555559)

/** 视频上的圆形按钮：底色小一圈，点击范围仍是 48dp。 */
@Composable
fun VideoIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier) {
        Box(Modifier.size(34.dp).background(VideoScrim, CircleShape), contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/** 视频上的图标按钮。 */
@Composable
fun VideoButton(icon: Int, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(icon), contentDescription = description, tint = Color.White)
    }
}

/** 单独浮在画面上的按钮才加圆底。 */
@Composable
fun FloatingVideoButton(icon: Int, description: String, onClick: () -> Unit) {
    VideoIconButton(onClick) {
        Icon(painterResource(icon), contentDescription = description, modifier = Modifier.size(20.dp), tint = Color.White)
    }
}

/** 视频上的文字按钮。 */
@Composable
fun VideoText(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp)) {
        Text(text, color = Color.White, maxLines = 1, softWrap = false)
    }
}

/** 视频上的下拉菜单按钮。 */
@Composable
fun <T> VideoMenu(
    text: String,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    icon: Int? = null,
    onOpenChange: (Boolean) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    fun set(value: Boolean) {
        open = value
        onOpenChange(value)
    }
    // 控制栏隐藏时菜单一起移除，这里同步状态
    DisposableEffect(Unit) { onDispose { onOpenChange(false) } }
    Box {
        if (icon != null) VideoButton(icon, text) { set(true) }
        else VideoText("$text ▾") { set(true) }
        DropdownMenu(expanded = open, onDismissRequest = { set(false) }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    onClick = {
                        set(false)
                        onSelect(option)
                    }
                )
            }
        }
    }
}
