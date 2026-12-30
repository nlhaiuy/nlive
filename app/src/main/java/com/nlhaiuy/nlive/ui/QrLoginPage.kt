package com.nlhaiuy.nlive.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.nlhaiuy.nlive.data.Account
import com.nlhaiuy.nlive.data.QrResult
import com.nlhaiuy.nlive.data.startQrLogin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private fun qrBitmap(content: String): Bitmap {
    val size = 720
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 2))
    val pixels = IntArray(size * size) { if (matrix[it % size, it / size]) Color.BLACK else Color.WHITE }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

/** 存到相册，方便在同一台手机上用平台应用“从相册识别”。 */
private fun saveToAlbum(context: Context, bitmap: Bitmap) {
    val saved = Build.VERSION.SDK_INT >= 29 && runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "nlive_login_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/nlive")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        resolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.isSuccess
    val text = if (saved) "已保存到相册" else "保存失败，请直接截屏"
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

@Composable
fun QrLoginPage(account: Account, onDone: (String) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember { mutableStateOf("") }
    val done by rememberUpdatedState(onDone)

    LaunchedEffect(attempt) {
        bitmap = null
        status = "正在获取二维码…"
        try {
            val session = startQrLogin(account)
            bitmap = qrBitmap(session.content)
            status = "请用${account.name}应用扫码并确认"
            var failures = 0
            // 二维码几分钟后过期
            repeat(100) {
                delay(3000)
                // 切到平台应用扫码时网络可能短暂中断，连续失败才放弃
                val result = try {
                    session.poll().also { failures = 0 }
                } catch (e: java.io.IOException) {
                    if (++failures >= 5) throw e
                    QrResult.Waiting
                }
                when (result) {
                    is QrResult.Done -> return@LaunchedEffect done(result.cookie)
                    QrResult.Scanned -> status = "已扫码，请在手机上确认"
                    QrResult.Expired -> {
                        status = "二维码已过期"
                        bitmap = null
                        return@LaunchedEffect
                    }
                    QrResult.Waiting -> Unit
                }
            }
            status = "二维码已过期"
            bitmap = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = e.message ?: "登录失败"
            bitmap = null
        }
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel) { Text("关闭") }
            Text("${account.name}扫码登录", Modifier.weight(1f))
        }
        bitmap?.let {
            Image(it.asImageBitmap(), "登录二维码", Modifier.size(260.dp))
        }
        Text(status, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { attempt++ }) { Text("刷新二维码") }
            bitmap?.let { image -> Button(onClick = { saveToAlbum(context, image) }) { Text("保存到相册") } }
        }
        Text(
            "同一台手机登录：先保存二维码，再到${account.name}应用的扫一扫里从相册选取。",
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center
        )
    }
}
