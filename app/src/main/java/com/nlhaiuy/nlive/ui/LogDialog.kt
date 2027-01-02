package com.nlhaiuy.nlive.ui

import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nlhaiuy.nlive.log.PlayLog

private val problems = listOf("卡顿", "出错", "丢帧", "断续", "换线", "闪退", "断开", "结束", "小结", "界面停顿", "失败", "短暂停顿")

/** 查看、分享播放日志。用对话框显示，直播间里打开时不打断播放。 */
@Composable
fun LogDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var lines by remember { mutableStateOf(PlayLog.read()) }
    var onlyProblems by remember { mutableStateOf(false) }
    val prefs = remember { context.getSharedPreferences("live", Context.MODE_PRIVATE) }
    var detail by remember { mutableStateOf(prefs.getBoolean("detail_log", true)) }
    val shown = if (onlyProblems) lines.filter { line -> problems.any { it in line } } else lines
    val list = rememberLazyListState()
    LaunchedEffect(shown.size) { if (shown.isNotEmpty()) list.scrollToItem(shown.lastIndex) }

    // 发给别人时取最新的一段就够了
    fun text() = lines.joinToString("\n").takeLast(100_000)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text("关闭") }
                    Text("播放日志", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { lines = PlayLog.read() }) { Text("刷新") }
                }
                Row(
                    Modifier.padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(onlyProblems, { onlyProblems = !onlyProblems }, { Text("只看问题") })
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text())
                        context.startActivity(Intent.createChooser(send, "分享日志"))
                    }) { Text("分享") }
                    TextButton(onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("播放日志", text()))
                        Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                    }) { Text("复制") }
                    TextButton(onClick = {
                        PlayLog.clear()
                        lines = emptyList()
                    }) { Text("清空") }
                }
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("详细记录", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "记下短暂停顿、实际播放进度和声音输出设备",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(detail, {
                        detail = it
                        prefs.edit().putBoolean("detail_log", it).apply()
                    })
                }
                Text(
                    "卡顿时下载速度接近 0，多半是网络或线路问题，换条线路试试；速度正常却丢帧多，多半是解码吃力，降一档清晰度。",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                SelectionContainer(Modifier.weight(1f)) {
                    LazyColumn(
                        state = list,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (shown.isEmpty()) item { Text(if (onlyProblems) "没有记录到问题" else "还没有记录") }
                        items(shown) { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}
