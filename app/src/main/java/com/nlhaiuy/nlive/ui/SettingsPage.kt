package com.nlhaiuy.nlive.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.nlhaiuy.nlive.data.Account
import com.nlhaiuy.nlive.data.Settings
import com.nlhaiuy.nlive.platform.orderedPlatforms
import androidx.compose.foundation.text.input.rememberTextFieldState
import kotlin.math.roundToInt
import com.nlhaiuy.nlive.data.accounts
import com.nlhaiuy.nlive.data.qrPlatforms
import com.nlhaiuy.nlive.update.UpdateState
import com.nlhaiuy.nlive.update.Updater

@Composable
fun SettingsPage(
    updates: UpdateState,
    settings: Settings,
    onCookie: (Account, String) -> Unit,
    onQrLogin: (Account) -> Unit,
    loggedIn: Set<String>,
    onLogin: (Account) -> Unit,
    onLogout: (Account) -> Unit,
    background: Boolean,
    onBackground: (Boolean) -> Unit,
    onRestored: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = (context as ComponentActivity).lifecycleScope // 切到别的页面时任务继续
    var shizuku by remember { mutableStateOf(shizukuState()) }
    val version = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).let { "${it.versionName}（v${it.longVersionCode}）" }
    }

    var cookieFor by remember { mutableStateOf<Account?>(null) }
    cookieFor?.let { account ->
        val state = rememberTextFieldState()
        val value = state.text.toString().trim()
        AlertDialog(
            onDismissRequest = { cookieFor = null },
            title = { Text("${account.name} Cookie 登录") },
            text = {
                OutlinedSecureTextField(
                    state = state,
                    label = { Text("粘贴本人账号的完整 Cookie") },
                    supportingText = { Text("需包含 ${account.marker.removeSuffix("=")}，不要发给他人") }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = account.marker in value && value.none { it.isISOControl() },
                    onClick = {
                        onCookie(account, value)
                        cookieFor = null
                    }
                ) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { cookieFor = null }) { Text("取消") } }
        )
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Group("版本与更新") {
            ListItem(
                content = { Text("当前版本") },
                supportingContent = { Text(version) }
            )
            ListItem(
                content = { Text("检查更新") },
                supportingContent = { Text(updates.status.ifEmpty { updates.failure.ifEmpty { "从 GitHub 获取最新版本" } }) },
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
                content = { Text("启动时自动检查更新") },
                trailingContent = { Switch(settings.autoUpdate, { settings.autoUpdate = it }) }
            )
            ListItem(
                content = { Text("静默安装（Shizuku）") },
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
        }
        Group("账号") {
            accounts.forEach { account ->
                val on = account.key in loggedIn
                ListItem(
                    content = { Text("${account.name}账号") },
                    supportingContent = { Text(if (on) "已登录" else "未登录") },
                    trailingContent = {
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            TextButton(onClick = { if (on) onLogout(account) else menu = true }) {
                                Text(if (on) "退出" else "登录")
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                fun pick(action: (Account) -> Unit) {
                                    menu = false
                                    action(account)
                                }
                                if (account.key in qrPlatforms) {
                                    DropdownMenuItem(text = { Text("扫码登录") }, onClick = { pick(onQrLogin) })
                                }
                                DropdownMenuItem(
                                    text = { Text(if (account.key in qrPlatforms) "网页登录" else "网页扫码或验证码登录") },
                                    onClick = { pick(onLogin) }
                                )
                                DropdownMenuItem(text = { Text("输入 Cookie") }, onClick = { pick { cookieFor = it } })
                            }
                        }
                    }
                )
            }
        }
        Group("播放") {
            Pick("画面尺寸", listOf("适应", "拉伸", "铺满"), settings.videoFit) { settings.videoFit = it }
            val qualities = listOf("记住上次", "最高", "中等", "最低")
            Pick("默认清晰度（Wi-Fi）", qualities, settings.qualityWifi) { settings.qualityWifi = it }
            Pick("默认清晰度（流量）", qualities, settings.qualityMobile) { settings.qualityMobile = it }
            ListItem(
                content = { Text("进入直播间自动全屏") },
                trailingContent = { Switch(settings.autoFullscreen, { settings.autoFullscreen = it }) }
            )
            Pick("双击画面", listOf("暂停或继续", "切换全屏"), if (settings.doubleTapPause) 0 else 1) {
                settings.doubleTapPause = it == 0
            }
            ListItem(
                content = { Text("后台听声") },
                supportingContent = { Text("切到后台继续播放声音；关闭时按主页键进入小窗") },
                trailingContent = { Switch(checked = background, onCheckedChange = onBackground) }
            )
        }
        Group("外观") {
            Pick("主题", listOf("浅色", "深色", "跟随系统"), settings.theme) { settings.theme = it }
            ListItem(
                content = { Text("动态取色") },
                supportingContent = { Text("颜色跟随壁纸，安卓 12 及以上") },
                trailingContent = { Switch(settings.dynamicColor, { settings.dynamicColor = it }) }
            )
            Text("聊天文字大小 ${settings.chatSize}", Modifier.padding(horizontal = 16.dp))
            ValueSlider(
                settings.chatSize.toFloat(),
                { settings.chatSize = it.roundToInt() },
                valueRange = 12f..22f,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        Group("主页") {
            Pick("打开应用时显示", listOf("关注", "推荐"), settings.startTab) { settings.startTab = it }
            val order = orderedPlatforms(settings.platformOrder)
            order.forEachIndexed { index, platform ->
                ListItem(
                    content = { Text(platform.name) },
                    trailingContent = {
                        if (index > 0) TextButton(onClick = {
                            val keys = order.map { it.key }.toMutableList()
                            keys.add(index - 1, keys.removeAt(index))
                            settings.platformOrder = keys.joinToString(",")
                        }) { Text("上移") }
                    }
                )
            }
        }
        Group("关注") {
            val intervals = listOf(0, 1, 5, 10, 30)
            Pick(
                "自动刷新开播状态",
                intervals.map { if (it == 0) "关闭" else "$it 分钟" },
                intervals.indexOf(settings.followRefresh).coerceAtLeast(0)
            ) { settings.followRefresh = intervals[it] }
        }
        Group("排查问题") {
            var log by remember { mutableStateOf(false) }
            ListItem(
                content = { Text("播放日志") },
                supportingContent = { Text("卡顿、丢帧、下载速度和报错都记在这里，可以分享") },
                trailingContent = { TextButton(onClick = { log = true }) { Text("查看") } }
            )
            if (log) LogDialog { log = false }
        }
        Group("数据") {
            BackupItems(onRestored)
            FollowTextItems(onRestored)
            SyncItems(onRestored)
            ListItem(
                content = { Text("自动上传到 WebDAV") },
                supportingContent = { Text("离开应用时，数据有变化就用本机覆盖云端") },
                trailingContent = { Switch(settings.autoUpload, { settings.autoUpload = it }) }
            )
            TextButton(
                onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Updater.DOWNLOAD_PAGE)))
                },
                modifier = Modifier.padding(horizontal = 8.dp)
            ) { Text("在浏览器打开下载页") }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** 一组设置项放在同一张圆角卡片里。 */
@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 28.dp, top = 16.dp, bottom = 6.dp)
    )
    val card = MaterialTheme.colorScheme.surfaceContainer
    Surface(shape = RoundedCornerShape(24.dp), color = card, modifier = Modifier.padding(horizontal = 12.dp).fillMaxWidth()) {
        // 列表项默认用 surface 做底色，这里换成卡片色
        MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(surface = card)) {
            Column(Modifier.padding(vertical = 4.dp), content = content)
        }
    }
}

@Composable
private fun Pick(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Choices(options.indices.toList(), { it == selected }, { options[it] }, onSelect)
    }
}

private fun shizukuState() = when {
    !Updater.running() -> "未运行，请先安装并启动 Shizuku"
    Updater.authorized() -> "已授权"
    else -> "未授权"
}
