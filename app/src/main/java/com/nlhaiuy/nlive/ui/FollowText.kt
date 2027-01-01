package com.nlhaiuy.nlive.ui

import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.nlhaiuy.nlive.data.Follows
import com.nlhaiuy.nlive.data.resolveLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope

/** 关注列表以直播间链接的文本形式导入导出，一行一个。 */
@Composable
fun FollowTextItems(onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = (context as ComponentActivity).lifecycleScope // 切到别的页面时任务继续
    var importing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    ListItem(
        content = { Text("关注列表文本") },
        supportingContent = { Text(if (busy) "正在导入…" else "直播间链接，一行一个") },
        trailingContent = {
            androidx.compose.foundation.layout.Row {
                TextButton(onClick = {
                    val text = Follows(context).load().mapNotNull { entry ->
                        parseEntry(entry)?.let { roomUrl(it.first, it.second) }
                    }.joinToString("\n")
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("nlive", text))
                    toast("关注列表已复制")
                }) { Text("复制") }
                TextButton(enabled = !busy, onClick = { importing = true }) { Text("导入") }
            }
        }
    )

    if (importing) {
        val input = rememberTextFieldState()
        val text = input.text.toString()
        AlertDialog(
            onDismissRequest = { importing = false },
            title = { Text("导入关注") },
            text = {
                OutlinedTextField(
                    state = input,
                    label = { Text("粘贴直播间链接，一行一个") },
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 8)
                )
            },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = {
                    importing = false
                    busy = true
                    scope.launch {
                        val lines = text.lines().filter { it.isNotBlank() }
                        val entries = lines.mapNotNull { line ->
                            try {
                                resolveLink(line)?.let { "${it.first.key}:${it.second}" }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                null
                            }
                        }
                        Follows(context).addAll(entries)
                        busy = false
                        onRestored()
                        toast("识别 ${entries.size} 个，未识别 ${lines.size - entries.size} 行")
                    }
                }) { Text("导入") }
            },
            dismissButton = { TextButton(onClick = { importing = false }) { Text("取消") } }
        )
    }
}
