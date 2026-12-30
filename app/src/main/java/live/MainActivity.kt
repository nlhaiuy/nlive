package live

import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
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
import live.ui.RoomList
import live.platform.PlayInfo
import live.ui.FollowList
import live.player.LivePlayer
import live.update.UpdateState

class MainActivity : ComponentActivity() {
    private var inPip by mutableStateOf(false)
    private var watching = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { Surface(Modifier.fillMaxSize()) { Screen() } } }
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
        var showFollows by remember { mutableStateOf(true) }
        var results by remember { mutableStateOf(emptyList<Room>()) }
        var listTitle by remember { mutableStateOf("推荐") }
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

        // 正在播放时横屏即全屏
        val full = !inPip && playing.isNotEmpty() &&
            LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        LaunchedEffect(full) {
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (full) bars.hide(WindowInsetsCompat.Type.systemBars())
            else bars.show(WindowInsetsCompat.Type.systemBars())
        }
        BackHandler(enabled = full) { toggleFullscreen() }

        fun load(target: LivePlatform, id: String, quality: Int? = null) {
            job?.cancel()
            job = scope.launch {
                message = "加载中…"
                try {
                    val saved = prefs.getInt("quality_${target.key}", -1).takeIf { it >= 0 }
                    val result = target.play(id, quality ?: saved)
                    info = result
                    current = target
                    platform = target
                    room = id
                    watching = true
                    playing = id
                    player.play(result.lines)
                    val edit = prefs.edit().putString("platform", target.key).putString("room", id)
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

        fun browse(title: String, request: suspend () -> List<Room>) {
            listJob?.cancel()
            listTitle = title
            results = emptyList()
            showFollows = false
            listJob = scope.launch {
                message = "加载中…"
                try {
                    results = request()
                    message = if (results.isEmpty()) "没有结果" else ""
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = e.message ?: "加载失败"
                }
            }
        }

        Column(if (inPip || full) Modifier.fillMaxSize() else Modifier.fillMaxSize().safeDrawingPadding()) {
            AndroidView(
                factory = {
                    PlayerView(it).apply {
                        this.player = player.exo
                        overlayFrameLayout?.addView(danmakuView)
                        setFullscreenButtonClickListener { toggleFullscreen() }
                    }
                },
                update = {
                    it.useController = !inPip
                    danmakuView.visibility = if (inPip) View.GONE else View.VISIBLE
                },
                modifier = if (inPip || full) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            )
            if (!inPip && !full) Column(Modifier.padding(horizontal = 16.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    platforms.forEach { item ->
                        FilterChip(
                            selected = item == platform,
                            onClick = {
                                platform = item
                                room = ""
                                if (!showFollows) browse("推荐") { item.recommend() }
                            },
                            label = { Text(item.name) },
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text(if (platform.canSearch) "房间号或关键词" else "房间号") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    Button(onClick = { load(platform, room.trim()) }, enabled = room.isNotBlank()) { Text("进入") }
                    Spacer(Modifier.width(8.dp))
                    if (platform.canSearch) {
                        OutlinedButton(
                            onClick = {
                                val target = platform
                                val keyword = room.trim()
                                browse("搜索结果") { target.search(keyword) }
                            },
                            enabled = room.isNotBlank()
                        ) { Text("搜索") }
                        Spacer(Modifier.width(8.dp))
                    }
                    FilterChip(
                        selected = danmakuOn,
                        onClick = {
                            danmakuOn = !danmakuOn
                            prefs.edit().putBoolean("danmaku", danmakuOn).apply()
                        },
                        label = { Text("弹幕") }
                    )
                    Spacer(Modifier.width(8.dp))
                    val entry = "${current.key}:$playing"
                    FilterChip(
                        selected = entry in follows,
                        onClick = { follows = followStore.toggle(entry) },
                        enabled = playing.isNotEmpty(),
                        label = { Text(if (entry in follows) "已关注" else "关注") }
                    )
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    info?.qualities?.forEach { q ->
                        FilterChip(
                            selected = q.id == info?.current,
                            onClick = { load(current, playing, q.id) },
                            label = { Text(q.name) },
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                }
                Text(message)
                updates.release?.let {
                    TextButton(
                        onClick = { scope.launch { updates.update() } },
                        enabled = !updates.busy
                    ) { Text("发现新版本 v${it.code}，点击更新") }
                }
                Text(updates.status)
                Row {
                    TextButton(onClick = { showFollows = true; message = ""; refresh++ }) { Text("关注") }
                    TextButton(onClick = {
                        val target = platform
                        browse("推荐") { target.recommend() }
                    }) { Text("推荐") }
                    if (!showFollows) Text(listTitle, Modifier.padding(12.dp))
                }
                if (showFollows) {
                    FollowList(
                        entries = follows,
                        refreshKey = refresh,
                        onOpen = { target, id -> load(target, id) },
                        onRemove = { follows = followStore.toggle(it) },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    RoomList(results, onOpen = { load(platform, it) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
