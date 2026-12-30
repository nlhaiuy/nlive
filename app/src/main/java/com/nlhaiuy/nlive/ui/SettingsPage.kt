package com.nlhaiuy.nlive.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.nlhaiuy.nlive.data.Account
import com.nlhaiuy.nlive.data.accounts
import com.nlhaiuy.nlive.update.UpdateState
import com.nlhaiuy.nlive.update.Updater

@Composable
fun SettingsPage(
    updates: UpdateState,
    loggedIn: Set<String>,
    onLogin: (Account) -> Unit,
    onLogout: (Account) -> Unit,
    background: Boolean,
    onBackground: (Boolean) -> Unit,
    onRestored: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shizuku by remember { mutableStateOf(shizukuState()) }
    val version = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).let { "${it.versionName}（v${it.longVersionCode}）" }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ListItem(
            headlineContent = { Text("当前版本") },
            supportingContent = { Text(version) }
        )
        ListItem(
            headlineContent = { Text("检查更新") },
            supportingContent = { Text(updates.status.ifEmpty { "从 GitHub 获取最新版本" }) },
            trailingContent = {
                Button(
                    onClick = {
                        scope.launch {
                            if (updates.release == null) updates.checkNow() else updates.update()
                        }
                    },
                    enabled = !updates.busy
                ) { Text(updates.release?.let { "更新到 v${it.code}" } ?: "检查") }
            }
        )
        ListItem(
            headlineContent = { Text("静默安装（Shizuku）") },
            supportingContent = { Text(shizuku) },
            trailingContent = {
                TextButton(onClick = {
                    scope.launch {
                        Updater.authorize()
                        shizuku = shizukuState()
                    }
                }) { Text("授权") }
            }
        )
        accounts.forEach { account ->
            val on = account.key in loggedIn
            ListItem(
                headlineContent = { Text("${account.name}账号") },
                supportingContent = { Text(if (on) "已登录" else "未登录") },
                trailingContent = {
                    TextButton(onClick = { if (on) onLogout(account) else onLogin(account) }) {
                        Text(if (on) "退出" else "登录")
                    }
                }
            )
        }
        ListItem(
            headlineContent = { Text("后台听声") },
            supportingContent = { Text("切到后台继续播放声音；关闭时按主页键进入小窗") },
            trailingContent = { Switch(checked = background, onCheckedChange = onBackground) }
        )
        BackupItems(onRestored)
        SyncItems(onRestored)
        TextButton(
            onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Updater.DOWNLOAD_PAGE)))
            },
            modifier = Modifier.padding(horizontal = 8.dp)
        ) { Text("在浏览器打开下载页") }
    }
}

private fun shizukuState() = when {
    !Updater.running() -> "未运行，请先安装并启动 Shizuku"
    Updater.authorized() -> "已授权"
    else -> "未授权"
}
