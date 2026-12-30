@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.nlhaiuy.nlive

import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import com.nlhaiuy.nlive.ui.Card
import com.nlhaiuy.nlive.ui.Choices
import com.nlhaiuy.nlive.ui.SettingsPage
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import com.nlhaiuy.nlive.ui.FollowGrid
import com.nlhaiuy.nlive.ui.LiveTheme
import com.nlhaiuy.nlive.ui.RoomGrid
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retryWhen
import com.nlhaiuy.nlive.danmaku.DanmakuView
import com.nlhaiuy.nlive.data.Follows
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.nlhaiuy.nlive.platform.LivePlatform
import com.nlhaiuy.nlive.platform.Room
import com.nlhaiuy.nlive.platform.platforms
import com.nlhaiuy.nlive.platform.PlayInfo
import com.nlhaiuy.nlive.player.LivePlayer
import com.nlhaiuy.nlive.update.UpdateState

class MainActivity : ComponentActivity() {
    private var inPip by mutableStateOf(false)
    private var watching = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { LiveTheme { Surface(Modifier.fillMaxSize()) { Screen() } } }
    }

    /** 按主页键时进入小窗。 */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (watching) enterPictureInPictureMode(PictureInPictureParams.Builder().build())
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    /** 按当前方向在全屏横屏和竖屏之间切换。 */
    private fun toggleFullscreen() {
        requestedOrientation =
            if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
    }

    @Composable
    private fun Screen() {
        val prefs = remember { getSharedPreferences("live", MODE_PRIVATE) }
        val scope = rememberCoroutineScope()
        var platform by remember {
            mutableStateOf(platforms.firstOrNull { it.key == prefs.getString("platform", "") } ?: platforms.first())
        }
        var room by remember { mutableStateOf(prefs.getString("room", "") ?: "") }
        var current by remember { mutableStateOf(platform) } // 正在播放的平台
        var tab by remember { mutableIntStateOf(0) } // 0 关注 1 推荐 2 搜索
        var keyword by remember { mutableStateOf("") }
        var playerOpen by remember { mutableStateOf(false) }
        var listMessage by remember { mutableStateOf("") }
        var results by remember { mutableStateOf(emptyList<Room>()) }
        var listJob by remember { mutableStateOf<Job?>(null) }
        var info by remember { mutableStateOf<PlayInfo?>(null) }
        var message by remember { mutableStateOf("") }
        var job by remember { mutableStateOf<Job?>(null) }
        val player = remember {
            LivePlayer(this) { message = "所有线路都失败了，请重试" }
        }

        val followStore = remember { Follows(this) }
        var follows by remember { mutableStateOf(followStore.load()) }
        var refresh by remember { mutableIntStateOf(0) }
        val danmakuView = remember { DanmakuView(this) }
        var playing by remember { mutableStateOf("") }
        var danmakuOn by remember { mutableStateOf(prefs.getBoolean("danmaku", true)) }

        LaunchedEffect(current, playing, danmakuOn) {
            danmakuView.clear()
            if (playing.isEmpty() || !danmakuOn || !current.hasDanmaku) return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                current.danmaku(playing)
                    .retryWhen { _, _ ->
                        danmakuView.add("弹幕重连中…")
                        delay(5000)
                        true
                    }
                    .collect { if (!inPip) danmakuView.add(it.text) }
            }
        }

        val updates = remember { UpdateState(this) { watching } }
        LaunchedEffect(Unit) { updates.checkOnLaunch() }

        DisposableEffect(Unit) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) player.exo.pause()
                if (event == Lifecycle.Event.ON_START) {
                    player.resume()
                    refresh++ // 回到前台时刷新开播状态
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                player.exo.release()
            }
        }

        // 播放页横屏即全屏
        val full = !inPip && playerOpen &&
            LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        LaunchedEffect(full) {
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (full) bars.hide(WindowInsetsCompat.Type.systemBars())
            else bars.show(WindowInsetsCompat.Type.systemBars())
        }

        fun load(target: LivePlatform, id: String, quality: Int? = null) {
            job?.cancel()
            if (target != current || id != playing) {
                // 换房间时先停掉上一路
                player.stop()
                playing = ""
                info = null
                watching = false
            }
            current = target
            room = id
            playerOpen = true
            job = scope.launch {
                message = "加载中…"
                try {
                    val saved = prefs.getInt("quality_${target.key}", -1).takeIf { it >= 0 }
                    val result = target.play(id, quality ?: saved)
                    info = result
                    watching = true
                    playing = id
                    player.play(result.lines)
                    val edit = prefs.edit().putString("platform", target.key)
                    if (quality != null) edit.putInt("quality_${target.key}", quality)
                    edit.apply()
                    message = if (target.hasDanmaku) "" else "${target.name}暂不支持弹幕"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = e.message ?: "加载失败"
                }
            }
        }

        fun closePlayer() {
            job?.cancel()
            player.stop()
            playing = ""
            info = null
            watching = false
            playerOpen = false
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            refresh++
        }

        BackHandler(enabled = playerOpen) { if (full) toggleFullscreen() else closePlayer() }

        fun browse(request: suspend () -> List<Room>) {
            listJob?.cancel()
            results = emptyList()
            listJob = scope.launch {
                listMessage = "加载中…"
                try {
                    results = request()
                    listMessage = if (results.isEmpty()) "没有结果" else ""
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    listMessage = e.message ?: "加载失败"
                }
            }
        }

        fun select(newTab: Int, newPlatform: LivePlatform) {
            tab = newTab
            platform = newPlatform
            listJob?.cancel()
            results = emptyList()
            listMessage = ""
            if (newTab == 1) browse { newPlatform.recommend() }
        }

        if (playerOpen) {
            Column(
                when {
                    full || inPip -> Modifier.fillMaxSize().background(Color.Black)
                    else -> Modifier.fillMaxSize().safeDrawingPadding()
                }
            ) {
                AndroidView(
                    factory = {
                        PlayerView(it).apply {
                            this.player = player.exo
                            (danmakuView.parent as? ViewGroup)?.removeView(danmakuView)
                            overlayFrameLayout?.addView(danmakuView)
                            setFullscreenButtonClickListener { toggleFullscreen() }
                        }
                    },
                    update = {
                        it.useController = !inPip
                        danmakuView.visibility = if (inPip) View.GONE else View.VISIBLE
                    },
                    onRelease = { it.player = null },
                    modifier = if (inPip || full) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                )
                if (!inPip && !full) Box(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { closePlayer() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                            }
                            Text("${current.name} · $room", style = MaterialTheme.typography.titleLarge)
                        }
                        info?.let { playInfo ->
                            Choices(
                                options = playInfo.qualities,
                                selected = { it.id == playInfo.current },
                                label = { it.name },
                                onSelect = { load(current, room, it.id) }
                            )
                        }
                        if (message == "加载中…") {
                            LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
                        } else {
                            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (info == null) Button(onClick = { load(current, room) }) { Text("重试") }
                        }
                    }
                    val entry = "${current.key}:$room"
                    HorizontalFloatingToolbar(
                        expanded = true,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
                    ) {
                        IconToggleButton(
                            checked = entry in follows,
                            onCheckedChange = { follows = followStore.toggle(entry) }
                        ) {
                            Icon(
                                if (entry in follows) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "关注"
                            )
                        }
                        if (current.hasDanmaku) FilledIconToggleButton(
                            checked = danmakuOn,
                            onCheckedChange = {
                                danmakuOn = it
                                prefs.edit().putBoolean("danmaku", it).apply()
                            }
                        ) { Text("弹") }
                        IconButton(onClick = { load(current, room) }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "刷新")
                        }
                        TextButton(onClick = { toggleFullscreen() }) { Text("全屏") }
                    }
                }
            }
            return
        }

        Scaffold(
            topBar = { TopAppBar(title = { Text("nlive") }) },
            bottomBar = {
                ShortNavigationBar {
                    listOf("关注" to Icons.Filled.Favorite, "推荐" to Icons.Filled.Home, "搜索" to Icons.Filled.Search,
                        "设置" to Icons.Filled.Settings)
                        .forEachIndexed { index, (label, icon) ->
                            ShortNavigationBarItem(
                                selected = tab == index,
                                onClick = { select(index, platform) },
                                icon = { Icon(icon, contentDescription = null) },
                                label = { Text(label) }
                            )
                        }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (tab != 3) updates.release?.let {
                    FilledTonalButton(
                        onClick = { scope.launch { updates.update() } },
                        enabled = !updates.busy,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    ) { Text("发现新版本 v${it.code}，点击更新") }
                }
                if (tab != 3 && updates.status.isNotEmpty()) Text(updates.status, Modifier.padding(horizontal = 12.dp))

                if (tab == 1 || tab == 2) Choices(
                    options = platforms,
                    selected = { it == platform },
                    label = { it.name },
                    onSelect = { select(tab, it) },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                if (tab == 2) {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        label = { Text(if (platform.canSearch) "房间号或关键词" else "房间号") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    )
                    Row(Modifier.padding(horizontal = 12.dp)) {
                        Button(
                            onClick = { load(platform, keyword.trim()) },
                            enabled = keyword.isNotBlank()
                        ) { Text("进入房间") }
                        Spacer(Modifier.width(8.dp))
                        if (platform.canSearch) OutlinedButton(
                            onClick = {
                                val target = platform
                                val text = keyword.trim()
                                browse { target.search(text) }
                            },
                            enabled = keyword.isNotBlank()
                        ) { Text("搜索") }
                    }
                }

                if (tab == 0) {
                    if (follows.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("还没有关注，去“推荐”里看看", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else FollowGrid(
                        entries = follows,
                        refreshKey = refresh,
                        onOpen = { target, id -> load(target, id) },
                        onRemove = { follows = followStore.toggle(it) },
                        modifier = Modifier.weight(1f)
                    )
                } else if (tab == 3) {
                    SettingsPage(updates)
                } else {
                    if (listMessage == "加载中…") {
                        LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
                    } else if (listMessage.isNotEmpty()) {
                        Text(listMessage, Modifier.padding(12.dp))
                    }
                    RoomGrid(
                        cards = results.distinctBy { it.id }.map {
                            Card(it.id, it, if (it.isLive) "直播中" else "未开播")
                        },
                        onOpen = { load(platform, it.room.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
