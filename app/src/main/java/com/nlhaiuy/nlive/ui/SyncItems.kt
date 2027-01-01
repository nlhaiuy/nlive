package com.nlhaiuy.nlive.ui

import androidx.compose.foundation.text.input.TextFieldLineLimits
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.input.rememberTextFieldState
import com.nlhaiuy.nlive.data.DavAccount
import com.nlhaiuy.nlive.data.WebDav
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope

@Composable
fun SyncItems(onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = (context as ComponentActivity).lifecycleScope // 切到别的页面时任务继续
    var account by remember { mutableStateOf(WebDav.load(context)) }
    var editing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }

    fun run(done: String, action: suspend () -> Unit) {
        busy = true
        scope.launch {
            val text = try {
                action()
                done
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "同步失败：${e.message}"
            } finally {
                busy = false
            }
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }

    ListItem(
        content = { Text("WebDAV 同步") },
        supportingContent = { Text(account.url.ifEmpty { "未设置" }) },
        trailingContent = { TextButton(onClick = { editing = true }) { Text("设置") } }
    )
    if (account.url.isNotEmpty()) Row {
        TextButton(enabled = !busy, onClick = { run("已上传") { WebDav.upload(context) } }) { Text("上传到云端") }
        TextButton(enabled = !busy, onClick = { restoring = true }) { Text("从云端恢复") }
    }

    if (restoring) AlertDialog(
        onDismissRequest = { restoring = false },
        title = { Text("从云端恢复？") },
        text = { Text("本机的关注、分组、历史和设置会被云端备份覆盖。") },
        confirmButton = {
            TextButton(onClick = {
                restoring = false
                run("已从云端恢复") {
                    WebDav.download(context)
                    onRestored()
                }
            }) { Text("恢复") }
        },
        dismissButton = { TextButton(onClick = { restoring = false }) { Text("取消") } }
    )

    if (editing) {
        val url = rememberTextFieldState(account.url)
        val user = rememberTextFieldState(account.user)
        val password = rememberTextFieldState(account.password)
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("WebDAV 账号") },
            text = {
                Column {
                    OutlinedTextField(url, label = { Text("文件夹地址（https）") }, lineLimits = TextFieldLineLimits.SingleLine)
                    OutlinedTextField(user, label = { Text("用户名") }, lineLimits = TextFieldLineLimits.SingleLine)
                    OutlinedSecureTextField(state = password, label = { Text("应用密码") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    account = DavAccount(url.text.toString().trim(), user.text.toString().trim(), password.text.toString())
                    WebDav.save(context, account)
                    editing = false
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("取消") } }
        )
    }
}
