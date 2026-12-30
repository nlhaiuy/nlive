package com.nlhaiuy.nlive.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.nlhaiuy.nlive.data.DavAccount
import com.nlhaiuy.nlive.data.WebDav
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SyncItems(onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var account by remember { mutableStateOf(WebDav.load(context)) }
    var editing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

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
        headlineContent = { Text("WebDAV 同步") },
        supportingContent = { Text(account.url.ifEmpty { "未设置" }) },
        trailingContent = { TextButton(onClick = { editing = true }) { Text("设置") } }
    )
    if (account.url.isNotEmpty()) Row {
        TextButton(enabled = !busy, onClick = { run("已上传") { WebDav.upload(context) } }) { Text("上传到云端") }
        TextButton(enabled = !busy, onClick = {
            run("已从云端恢复") {
                WebDav.download(context)
                onRestored()
            }
        }) { Text("从云端恢复") }
    }

    if (editing) {
        var url by remember { mutableStateOf(account.url) }
        var user by remember { mutableStateOf(account.user) }
        var password by remember { mutableStateOf(account.password) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("WebDAV 账号") },
            text = {
                Column {
                    OutlinedTextField(url, { url = it }, label = { Text("文件夹地址（https）") }, singleLine = true)
                    OutlinedTextField(user, { user = it }, label = { Text("用户名") }, singleLine = true)
                    OutlinedTextField(
                        password, { password = it }, label = { Text("应用密码") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    account = DavAccount(url.trim(), user.trim(), password)
                    WebDav.save(context, account)
                    editing = false
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("取消") } }
        )
    }
}
