package live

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
import live.ui.Card
import live.ui.FollowGrid
import live.ui.LiveTheme
import live.ui.RoomGrid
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
import live.danmaku.DanmakuView
import live.data.Follows
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import live.platform.LivePlatform
import live.platform.Room
import live.platform.platforms
import live.platform.PlayInfo
import live.player.LivePlayer
import live.update.UpdateState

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

    @OptIn(ExperimentalMaterial3Api::class)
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
                if (!inPip && !full) Column(Modifier.padding(horizontal = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { closePlayer() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                        Text("${current.name} · $room", style = MaterialTheme.typography.titleMedium)
                    }
                    Row {
                        val entry = "${current.key}:$room"
                        FilterChip(
                            selected = entry in follows,
                            onClick = { follows = followStore.toggle(entry) },
                            label = { Text(if (entry in follows) "已关注" else "关注") }
                        )
                        Spacer(Modifier.width(8.dp))
                        if (current.hasDanmaku) FilterChip(
                            selected = danmakuOn,
                            onClick = {
                                danmakuOn = !danmakuOn
                                prefs.edit().putBoolean("danmaku", danmakuOn).apply()
                            },
                            label = { Text("弹幕") }
                        )
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        info?.qualities?.forEach { q ->
                            FilterChip(
                                selected = q.id == info?.current,
                                onClick = { load(current, room, q.id) },
                                label = { Text(q.name) },
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    }
                    Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (info == null && message != "加载中…") {
                        Button(onClick = { load(current, room) }) { Text("重试") }
                    }
                }
            }
            return
        }

        Scaffold(
            topBar = { TopAppBar(title = { Text("LiveHub") }) },
            bottomBar = {
                NavigationBar {
                    listOf("关注" to Icons.Filled.Favorite, "推荐" to Icons.Filled.Home, "搜索" to Icons.Filled.Search)
                        .forEachIndexed { index, (label, icon) ->
                            NavigationBarItem(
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
                updates.release?.let {
                    FilledTonalButton(
                        onClick = { scope.launch { updates.update() } },
                        enabled = !updates.busy,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    ) { Text("发现新版本 v${it.code}，点击更新") }
                }
                if (updates.status.isNotEmpty()) Text(updates.status, Modifier.padding(horizontal = 12.dp))

                if (tab != 0) Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)
                ) {
                    platforms.forEach { item ->
                        FilterChip(
                            selected = item == platform,
                            onClick = { select(tab, item) },
                            label = { Text(item.name) },
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                }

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
                } else {
                    if (listMessage.isNotEmpty()) Text(listMessage, Modifier.padding(12.dp))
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
