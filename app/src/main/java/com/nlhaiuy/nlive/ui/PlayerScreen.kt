@file:kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.nlhaiuy.nlive.ui

import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nlhaiuy.nlive.player.PlayStats
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.nlhaiuy.nlive.platform.Danmaku
import kotlinx.coroutines.launch
import android.view.View
import android.view.WindowManager
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import com.nlhaiuy.nlive.R
import com.nlhaiuy.nlive.danmaku.DanmakuView
import com.nlhaiuy.nlive.data.DanmakuConfig
import com.nlhaiuy.nlive.platform.LivePlatform
import com.nlhaiuy.nlive.platform.PlayInfo
import com.nlhaiuy.nlive.platform.Room
import com.nlhaiuy.nlive.player.LivePlayer
import kotlinx.coroutines.delay

/** 播放页需要的状态。 */
data class PlayerUi(
    val platform: LivePlatform,
    val roomId: String,
    val meta: Room?,
    val info: PlayInfo?,
    val message: String,
    val line: Int,
    val full: Boolean,
    val tall: Boolean,
    val inPip: Boolean,
    val followed: Boolean,
    val danmakuOn: Boolean,
    val sleepMinutes: Int,
    val sleepLeft: Int,
    val config: DanmakuConfig,
    val videoFit: Int,
    val doubleTapPause: Boolean,
    val chatSize: Int,
    val danmakuLost: Boolean
)

/** 播放页的操作。 */
class PlayerActions(
    val back: () -> Unit,
    val reload: () -> Unit,
    val quality: (Int) -> Unit,
    val fullscreen: () -> Unit,
    val pip: () -> Unit,
    val follow: () -> Unit,
    val danmaku: () -> Unit,
    val sleep: (Int) -> Unit,
    val config: (DanmakuConfig) -> Unit,
    val open: (LivePlatform, String) -> Unit
)

private const val CUSTOM = -1
/** 没在定时的时候不用列“取消”。 */
private fun sleepChoices(active: Boolean) = listOfNotNull(0.takeIf { active }, 15, 30, 60, CUSTOM)
private fun sleepLabel(minutes: Int) = when (minutes) {
    0 -> "取消定时"
    CUSTOM -> "自定义…"
    else -> "$minutes 分钟后关闭"
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    ui: PlayerUi,
    actions: PlayerActions,
    player: LivePlayer,
    danmakuView: DanmakuView,
    chat: List<ChatItem>,
    superChats: List<ChatItem>,
    follows: List<String>
) {
    var controls by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(false) }
    var switching by remember { mutableStateOf(false) } // 全屏时的换台面板
    var paused by remember { mutableStateOf(!player.exo.playWhenReady) }
    val landscape = ui.full
    var videoView by remember { mutableStateOf<PlayerView?>(null) }
    var customSleep by remember { mutableStateOf(false) }
    var unfollowing by remember { mutableStateOf(false) }
    val follow = { if (ui.followed) unfollowing = true else actions.follow() }
    var logOpen by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) } // 画面上的播放信息
    var picked by remember { mutableStateOf<Danmaku?>(null) } // 长按选中的弹幕
    val tabs = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    fun sleep(minutes: Int) {
        if (minutes == CUSTOM) customSleep = true else actions.sleep(minutes)
    }

    var buffering by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        buffering = player.exo.playbackState == Player.STATE_BUFFERING
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                paused = !playWhenReady
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
            }
        }
        player.exo.addListener(listener)
        onDispose { player.exo.removeListener(listener) }
    }
    LaunchedEffect(controls, touched, menuOpen) {
        if (controls && !menuOpen) {
            delay(4000)
            controls = false
        }
    }
    LaunchedEffect(landscape) {
        if (!landscape) {
            locked = false
            switching = false
        }
    }
    // 画面手势调过的亮度只在播放页有效，离开后交还给系统
    val activity = LocalContext.current as Activity
    DisposableEffect(activity) {
        onDispose {
            activity.window.attributes = activity.window.attributes.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }
    BackHandler(enabled = locked) { controls = true }
    BackHandler(enabled = panel && !locked) { panel = false }
    BackHandler(enabled = switching && !locked) { switching = false }

    fun togglePlay() {
        if (player.exo.playWhenReady) player.exo.pause() else player.resume()
    }

    Column(
        when {
            ui.full || ui.inPip -> Modifier.fillMaxSize().background(Color.Black)
            else -> Modifier.fillMaxSize().safeDrawingPadding()
        }
    ) {
        if (!ui.full && !ui.inPip) {
            TopBar(ui, actions.back, follow) {
                RoomMenu(
                    ui.platform, ui.roomId, { videoView }, { logOpen = true }, { infoOpen = true },
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            // 画面放在屏幕上部偏中的位置；竖画面本身高，不再下移
            Box(Modifier.fillMaxWidth().height(if (ui.tall) 44.dp else 72.dp).padding(horizontal = 16.dp)) {
                Column {
                    Text(
                        ui.meta?.title.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = if (ui.tall) 1 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (ui.info != null) InfoLine(ui, player) { infoOpen = !infoOpen }
                }
            }
        }
        Box(
            (if (ui.full || ui.inPip) Modifier.fillMaxSize()
            // 竖的画面给高一些，同时给聊天留出位置
            else Modifier.fillMaxWidth().aspectRatio(if (ui.tall) 1f else 16f / 9f))
                .background(Color.Black)
        ) {
            AndroidView(
                factory = {
                    PlayerView(it).apply {
                        this.player = player.exo
                        useController = false
                        (danmakuView.parent as? ViewGroup)?.removeView(danmakuView)
                        overlayFrameLayout?.addView(danmakuView)
                        videoView = this
                    }
                },
                update = {
                    danmakuView.visibility = if (ui.inPip || !ui.danmakuOn) View.GONE else View.VISIBLE
                    it.resizeMode = when (ui.videoFit) {
                        1 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize()
            )
            if (!ui.inPip) {
                VideoGestures(
                    onTap = {
                        if (panel || switching) {
                            panel = false
                            switching = false
                        } else controls = !controls
                    },
                    onDoubleTap = {
                        if (!locked) if (ui.doubleTapPause) togglePlay() else actions.fullscreen()
                    }
                )
                // 锁定时盖住手势层，只响应单击
                if (locked) Box(Modifier.fillMaxSize().clickable { controls = !controls })

                if (ui.message == "加载中…" || ui.info != null && buffering) LoadingIndicator(Modifier.align(Alignment.Center))
                else if (ui.info == null) Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(ui.message, color = Color.White)
                    Button(onClick = actions.reload) { Text("重试") }
                }

                androidx.compose.animation.AnimatedVisibility(controls, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
                    Box(Modifier.fillMaxSize().then(if (ui.full) Modifier.displayCutoutPadding() else Modifier)) {
                        if (locked) {
                            FilledTonalIconButton(
                                onClick = { locked = false },
                                modifier = Modifier.align(Alignment.CenterStart).padding(16.dp)
                            ) { Icon(Icons.Filled.Lock, contentDescription = "解锁") }
                        } else {
                            if (ui.full) {
                                // 竖屏全屏放不下一行，按钮换到第二行
                                val wide = LocalConfiguration.current.screenWidthDp >= 600
                                val title: @Composable RowScope.() -> Unit = {
                                    IconButton(onClick = actions.fullscreen) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Color.White)
                                    }
                                    Text(
                                        ui.meta?.let { "${it.title} · ${it.anchor}" }.orEmpty(),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                val tools: @Composable RowScope.() -> Unit = {
                                    VideoText("换台") { switching = true; controls = false }
                                    IconButton(onClick = follow) {
                                        Icon(
                                            if (ui.followed) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                            if (ui.followed) "已关注" else "关注",
                                            tint = Color.White
                                        )
                                    }
                                    VideoMenu(
                                        if (ui.sleepMinutes == 0) "定时" else "剩${ui.sleepLeft}分",
                                        sleepChoices(ui.sleepMinutes > 0), ::sleepLabel, ::sleep,
                                        icon = R.drawable.ic_timer.takeIf { ui.sleepMinutes == 0 }
                                    ) { menuOpen = it }
                                    VideoButton(R.drawable.ic_pip, "小窗", actions.pip)
                                    IconButton(onClick = { panel = true; controls = false }) {
                                        Icon(Icons.Filled.Settings, "设置", tint = Color.White)
                                    }
                                    RoomMenu(
                                        ui.platform, ui.roomId, { videoView }, { logOpen = true }, { infoOpen = true }
                                    ) { menuOpen = it }
                                }
                                Column(
                                    Modifier.align(Alignment.TopStart).fillMaxWidth()
                                        .background(Brush.verticalGradient(listOf(Color(0xA6000000), Color.Transparent)))
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        title()
                                        if (wide) tools()
                                    }
                                    if (!wide) Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) { tools() }
                                }
                            }
                            if (ui.full) {
                                FilledTonalIconButton(
                                    onClick = { locked = true },
                                    modifier = Modifier.align(Alignment.CenterStart).padding(16.dp)
                                ) { Icon(painterResource(R.drawable.ic_lock_open), "锁定") }
                            }
                            Row(
                                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xA6000000)))),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { togglePlay(); touched++ }) {
                                    if (paused) Icon(Icons.Filled.PlayArrow, "播放", tint = Color.White)
                                    else Icon(painterResource(R.drawable.ic_pause), "暂停", tint = Color.White)
                                }
                                IconButton(onClick = actions.reload) {
                                    Icon(Icons.Filled.Refresh, "刷新", tint = Color.White)
                                }
                                if (ui.full && ui.platform.hasDanmaku) VideoButton(
                                    if (ui.danmakuOn) R.drawable.ic_danmaku else R.drawable.ic_danmaku_off,
                                    if (ui.danmakuOn) "弹幕开" else "弹幕关",
                                    actions.danmaku
                                )
                                Spacer(Modifier.weight(1f))
                                if (ui.full) ui.info?.let { info ->
                                    VideoMenu(
                                        info.qualities.firstOrNull { it.id == info.current }?.name ?: "清晰度",
                                        info.qualities, { it.name }, { actions.quality(it.id) }
                                    ) { menuOpen = it }
                                    if (player.lineCount > 1) VideoMenu(
                                        "线路${ui.line + 1}",
                                        (0 until player.lineCount).toList(),
                                        { "线路${it + 1}" },
                                        { player.select(it) }
                                    ) { menuOpen = it }
                                }
                                if (ui.full) VideoButton(R.drawable.ic_fullscreen_exit, "全屏", actions.fullscreen)
                            }
                        }
                    }
                }

                if (!ui.full) Row(
                    Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val round = Modifier.size(40.dp).background(Color(0x80000000), CircleShape)
                    if (ui.platform.hasDanmaku) IconButton(onClick = actions.danmaku, modifier = round) {
                        Icon(
                            painterResource(if (ui.danmakuOn) R.drawable.ic_danmaku else R.drawable.ic_danmaku_off),
                            if (ui.danmakuOn) "弹幕开" else "弹幕关",
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = actions.fullscreen, modifier = round) {
                        Icon(painterResource(R.drawable.ic_fullscreen), "全屏", tint = Color.White)
                    }
                }

                if (infoOpen) InfoPanel(
                    ui, player,
                    Modifier.align(Alignment.TopStart)
                        .then(if (ui.full) Modifier.displayCutoutPadding().padding(start = 16.dp, top = 104.dp)
                        else Modifier.padding(8.dp))
                ) { infoOpen = false }

                // 全屏时设置从右侧滑出
                androidx.compose.animation.AnimatedVisibility(
                    visible = panel && ui.full,
                    modifier = Modifier.align(Alignment.CenterEnd),
                    enter = slideInHorizontally { it },
                    exit = slideOutHorizontally { it }
                ) {
                    Surface(Modifier.width(320.dp).fillMaxHeight()) { Options(ui, actions, player) }
                }

                // 全屏时直接换到其他正在直播的关注
                androidx.compose.animation.AnimatedVisibility(
                    visible = switching && ui.full,
                    modifier = Modifier.align(Alignment.CenterEnd),
                    enter = slideInHorizontally { it },
                    exit = slideOutHorizontally { it }
                ) {
                    Surface(Modifier.width(320.dp).fillMaxHeight()) {
                        LiveFollows(follows) { platform, id ->
                            switching = false
                            actions.open(platform, id)
                        }
                    }
                }
            }
        }

        if (!ui.full && !ui.inPip) {
            // 左右滑动切换三栏
            HorizontalPager(tabs, Modifier.weight(1f).fillMaxWidth()) { page ->
                when (page) {
                    0 -> Column(Modifier.fillMaxSize()) {
                        if (ui.danmakuLost) Text(
                            "弹幕没连上，正在重试…",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.fillMaxWidth()
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                        Box(Modifier.weight(1f)) {
                            ChatList(
                                chat,
                                if (ui.platform.hasDanmaku) "还没有弹幕" else "${ui.platform.name}暂不支持弹幕",
                                ui.chatSize,
                                onLongPress = { picked = it }
                            )
                        }
                    }
                    1 -> ChatList(superChats, "暂无醒目留言", ui.chatSize, onLongPress = { picked = it })
                    else -> LiveFollows(follows, actions.open)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("聊天", "留言", "关注").forEachIndexed { index, title ->
                        PageTab(title, tabs.currentPage == index) { scope.launch { tabs.animateScrollToPage(index) } }
                    }
                }
                var sleepOpen by remember { mutableStateOf(false) }
                Box {
                    BarButton(painterResource(R.drawable.ic_timer), if (ui.sleepMinutes == 0) "定时" else "剩${ui.sleepLeft}分") {
                        sleepOpen = true
                    }
                    DropdownMenu(expanded = sleepOpen, onDismissRequest = { sleepOpen = false }) {
                        sleepChoices(ui.sleepMinutes > 0).forEach {
                            DropdownMenuItem(
                                text = { Text((if (it == ui.sleepMinutes) "✓ " else "") + sleepLabel(it)) },
                                onClick = {
                                    sleepOpen = false
                                    sleep(it)
                                }
                            )
                        }
                    }
                }
                BarButton(painterResource(R.drawable.ic_pip), "小窗", actions.pip)
                BarButton(rememberVectorPainter(Icons.Filled.Settings), "设置") { panel = true }
            }
        }
    }

    if (logOpen) LogDialog { logOpen = false }

    picked?.let { message ->
        val word = rememberTextFieldState(message.text)
        val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(message.user) },
            text = {
                OutlinedTextField(state = word, label = { Text("可改短成关键词再屏蔽") }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                TextButton(enabled = word.text.isNotBlank(), onClick = {
                    actions.config(ui.config.withBlocked(word.text.toString()))
                    picked = null
                }) { Text("屏蔽") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        clipboard.setPrimaryClip(ClipData.newPlainText("nlive", message.text))
                        picked = null
                    }) { Text("复制") }
                    TextButton(onClick = { picked = null }) { Text("取消") }
                }
            }
        )
    }

    if (unfollowing) AlertDialog(
        onDismissRequest = { unfollowing = false },
        title = { Text("取消关注？") },
        confirmButton = {
            TextButton(onClick = {
                unfollowing = false
                actions.follow()
            }) { Text("取消关注") }
        },
        dismissButton = { TextButton(onClick = { unfollowing = false }) { Text("保留") } }
    )

    if (customSleep) {
        val input = rememberTextFieldState()
        val minutes = input.text.toString().toIntOrNull()?.takeIf { it in 1..1439 }
        AlertDialog(
            onDismissRequest = { customSleep = false },
            title = { Text("定时关闭") },
            text = {
                OutlinedTextField(
                    state = input,
                    inputTransformation = InputTransformation {
                        if (length > 4 || !asCharSequence().all { it.isDigit() }) revertAllChanges()
                    },
                    label = { Text("分钟（1-1439）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    lineLimits = TextFieldLineLimits.SingleLine
                )
            },
            confirmButton = {
                TextButton(enabled = minutes != null, onClick = {
                    actions.sleep(minutes!!)
                    customSleep = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { customSleep = false }) { Text("取消") } }
        )
    }

    if (panel && !ui.full && !ui.inPip) ModalBottomSheet(onDismissRequest = { panel = false }) {
        Options(ui, actions, player)
    }
}

@Composable
private fun PageTab(title: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.clip(CircleShape)
            .background(if (selected) colors.secondaryContainer else colors.surfaceContainer)
            .selectable(selected, onClick = onClick, role = Role.Tab)
            .padding(horizontal = 10.dp, vertical = 9.dp)
    )
}

/** 底部的工具按钮：图标下面带小字。 */
@Composable
private fun BarButton(icon: Painter, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick)
            .widthIn(min = 44.dp).padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
    }
}

/** 实时信息，每秒刷新。 */
@Composable
private fun stats(player: LivePlayer): PlayStats {
    var value by remember { mutableStateOf(player.stats()) }
    LaunchedEffect(player) {
        while (true) {
            value = player.stats()
            delay(1000)
        }
    }
    return value
}

private fun qualityName(ui: PlayerUi) = ui.info?.let { info ->
    info.qualities.firstOrNull { it.id == info.current }?.name
}.orEmpty()

/** 标题下面的一行摘要，点一下看详情。 */
@Composable
private fun InfoLine(ui: PlayerUi, player: LivePlayer, onClick: () -> Unit) {
    val stats = stats(player)
    val parts = listOf(
        qualityName(ui),
        if (player.lineCount > 1) "线路${ui.line + 1}" else "",
        stats.size,
        stats.speed
    ).filter { it.isNotEmpty() && it != "未知" }
    Text(
        parts.joinToString(" · ") + "  详情 ›",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 2.dp)
    )
}

@Composable
private fun InfoPanel(ui: PlayerUi, player: LivePlayer, modifier: Modifier, onClose: () -> Unit) {
    val stats = stats(player)
    val lines = listOf(
        "清晰度" to qualityName(ui),
        "线路" to if (player.lineCount > 0) "${ui.line + 1}/${player.lineCount} ${stats.format}" else "",
        "画面" to listOf(stats.size, if (stats.fps > 0) "${stats.fps}帧" else "", stats.video)
            .filter { it.isNotEmpty() }.joinToString(" "),
        "声音" to stats.audio,
        "下载" to stats.speed,
        "缓冲" to "%.1f 秒".format(stats.buffered),
        "丢帧" to "${stats.dropped}",
        "解码器" to stats.decoder,
        "服务器" to stats.host
    ).filter { it.second.isNotEmpty() }
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xCC000000))
            .clickable(onClickLabel = "关闭播放信息", onClick = onClose)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        lines.forEach { (name, value) ->
            Text(
                "$name  $value",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text("点这里关闭", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Options(ui: PlayerUi, actions: PlayerActions, player: LivePlayer) {
    PlayerOptions(
        info = ui.info,
        onQuality = actions.quality,
        lineCount = if (ui.info != null) player.lineCount else 0,
        line = ui.line,
        onLine = { player.select(it) },
        config = ui.config,
        onConfig = actions.config
    )
}

/** 已开播时长，每分钟刷新。 */
@Composable
private fun liveFor(startedAt: Long): String? {
    var now by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis() / 1000
            delay(60_000)
        }
    }
    val minutes = (now - startedAt) / 60
    if (startedAt <= 0 || minutes < 0) return null
    return if (minutes < 60) "${minutes}分" else "%d:%02d".format(minutes / 60, minutes % 60)
}

@Composable
private fun TopBar(ui: PlayerUi, onBack: () -> Unit, onFollow: () -> Unit, menu: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
        Avatar(ui.meta ?: Room(ui.roomId, "", "", false), 40.dp)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(
                ui.meta?.anchor?.ifEmpty { ui.roomId } ?: ui.roomId,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Detail(null, ui.platform.name)
                ui.meta?.viewers?.ifEmpty { null }?.let { Detail(R.drawable.ic_hot to "人气", it) }
                liveFor(ui.meta?.startedAt ?: 0)?.let { Detail(R.drawable.ic_clock to "已播", it) }
            }
        }
        IconButton(onClick = onFollow) {
            Icon(
                if (ui.followed) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                if (ui.followed) "已关注" else "关注",
                tint = if (ui.followed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
        menu()
    }
}

/** 主播名下面的一项：小图标加数值。 */
@Composable
private fun Detail(icon: Pair<Int, String>?, text: String) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    if (icon != null) Icon(
        painterResource(icon.first), icon.second,
        modifier = Modifier.padding(start = 8.dp, end = 2.dp).size(13.dp),
        tint = color
    )
    Text(text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, softWrap = false)
}

/** 正在直播的关注主播，点一下直接换台。 */
@Composable
private fun LiveFollows(follows: List<String>, onOpen: (LivePlatform, String) -> Unit) {
    val status = rememberFollowRooms(follows, 0)
    val rooms = status.rooms
    val live = follows.filter { rooms[it]?.isLive == true }
    Box(Modifier.fillMaxSize()) {
        if (live.isEmpty()) Text(
            if (status.loading && follows.isNotEmpty()) "查询中…" else "没有正在直播的关注",
            Modifier.align(Alignment.Center),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
            items(live, key = { it }) { entry ->
                val (platform, id) = parseEntry(entry) ?: return@items
                val room = rooms.getValue(entry)
                ListItem(
                    leadingContent = { Avatar(room, 40.dp) },
                    content = { Text("${platform.name} · ${room.anchor.ifEmpty { id }}") },
                    supportingContent = { Text(room.title, maxLines = 1) },
                    modifier = Modifier.clickable { onOpen(platform, id) }
                )
            }
        }
    }
}
