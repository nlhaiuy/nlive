package com.nlhaiuy.nlive.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.nlhaiuy.nlive.platform.LivePlatform
import com.nlhaiuy.nlive.player.LivePlayer

internal fun roomUrl(platform: LivePlatform, id: String) = when (platform.key) {
    "bili" -> "https://live.bilibili.com/$id"
    "douyu" -> "https://www.douyu.com/$id"
    "huya" -> "https://www.huya.com/$id"
    else -> "https://live.douyin.com/$id"
}

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

private fun copy(context: Context, text: String, done: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("nlive", text))
    toast(context, done)
}

/** 把当前画面保存到相册。需要安卓 10 及以上。 */
@OptIn(UnstableApi::class)
private fun screenshot(context: Context, view: PlayerView?) {
    val surface = view?.videoSurfaceView as? SurfaceView
    if (Build.VERSION.SDK_INT < 29) return toast(context, "截图需要安卓 10 及以上")
    if (surface == null || surface.width == 0 || !surface.holder.surface.isValid) return toast(context, "暂无画面")
    val bitmap = Bitmap.createBitmap(surface.width, surface.height, Bitmap.Config.ARGB_8888)
    PixelCopy.request(surface, bitmap, { result ->
        val saved = result == PixelCopy.SUCCESS && runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "nlive_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/nlive")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
            resolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.isSuccess
        toast(context, if (saved) "截图已保存到相册" else "截图失败")
    }, Handler(Looper.getMainLooper()))
}

@OptIn(UnstableApi::class)
private fun playInfo(player: LivePlayer): String {
    val video = player.exo.videoFormat
    val audio = player.exo.audioFormat
    return listOfNotNull(
        video?.let { "分辨率：${it.width} × ${it.height}" },
        video?.frameRate?.takeIf { it > 0 }?.let { "帧率：${it.toInt()}" },
        video?.let { "视频编码：${it.codecs ?: it.sampleMimeType}" },
        audio?.let { "音频：${it.sampleRate} Hz，${it.channelCount} 声道" },
        player.exo.videoDecoderCounters?.let { "丢帧：${it.droppedBufferCount}" },
        "已缓冲：${player.exo.totalBufferedDuration / 1000} 秒",
        player.currentUrl?.let { "线路服务器：${Uri.parse(it).host}" }
    ).joinToString("\n")
}

/** 直播间的更多操作。 */
@Composable
fun RoomMenu(
    platform: LivePlatform,
    roomId: String,
    player: LivePlayer,
    videoView: () -> PlayerView?,
    onOpenChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    val url = roomUrl(platform, roomId)

    fun set(value: Boolean) {
        open = value
        onOpenChange(value)
    }
    DisposableEffect(Unit) { onDispose { onOpenChange(false) } }

    Box {
        IconButton(onClick = { set(true) }) { Icon(Icons.Filled.MoreVert, "更多", tint = Color.White) }
        DropdownMenu(expanded = open, onDismissRequest = { set(false) }) {
            @Composable
            fun item(text: String, action: () -> Unit) = DropdownMenuItem(
                text = { Text(text) },
                onClick = {
                    set(false)
                    action()
                }
            )
            item("截图") { screenshot(context, videoView()) }
            item("分享直播间") {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
                context.startActivity(Intent.createChooser(send, "分享直播间"))
            }
            item("复制链接") { copy(context, url, "已复制直播间链接") }
            item("在原站打开") {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    .onFailure { toast(context, "没有可以打开链接的应用") }
            }
            item("复制播放直链") {
                player.currentUrl?.let { copy(context, it, "已复制直链，链接有时效，请勿公开转发") }
                    ?: toast(context, "暂无可用线路")
            }
            item("播放信息") { info = playInfo(player) }
        }
    }

    info?.let {
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text("播放信息") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { info = null }) { Text("关闭") } }
        )
    }
}
