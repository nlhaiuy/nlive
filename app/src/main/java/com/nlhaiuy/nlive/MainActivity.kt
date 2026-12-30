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
import com.nlhaiuy.nlive.ui.ChatList
import com.nlhaiuy.nlive.platform.Danmaku
import com.nlhaiuy.nlive.platform.Douyin
import com.nlhaiuy.nlive.player.PlaybackService
import com.nlhaiuy.nlive.ui.BiliLogin
import com.nlhaiuy.nlive.ui.CategorySheet
import com.nlhaiuy.nlive.ui.PlayerOptions
import com.nlhaiuy.nlive.data.DanmakuConfig
import com.nlhaiuy.nlive.data.History
import com.nlhaiuy.nlive.data.parseLink
import com.nlhaiuy.nlive.platform.Bilibili
import com.nlhaiuy.nlive.platform.Category
import com.nlhaiuy.nlive.player.attachGestures
import android.webkit.CookieManager
import android.widget.Toast
import androidx.compose.material.icons.filled.MoreVert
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
    private var watching by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        Douyin.context = applicationContext
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { LiveTheme { Surface(Modifier.fillMaxSize()) { Screen() } } }
    }

    /** 按主页键时进入小窗。 */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val background = getSharedPreferences("live", MODE_PRIVATE).getBoolean("background", false)
        if (watching && !background) enterPictureInPictureMode(PictureInPictureParams.Builder().build())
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
        val historyStore = remember { History(this) }
        var history by remember { mutableStateOf(historyStore.load()) }
        var showHistory by remember { mutableStateOf(false) }
        var page by remember { mutableIntStateOf(1) }
        var loader by remember { mutableStateOf<(suspend (Int) -> List<Room>)?>(null) }
        var hasMore by remember { mutableStateOf(false) }
        var listTitle by remember { mutableStateOf("") }
        var showCategories by remember { mutableStateOf(false) }
        var showOptions by remember { mutableStateOf(false) }
        var showLogin by remember { mutableStateOf(false) }
        var biliCookie by remember { mutableStateOf(prefs.getString("bili_cookie", "").orEmpty()) }
        var line by remember { mutableIntStateOf(0) }
        var sleepMinutes by remember { mutableIntStateOf(0) }
        var config by remember { mutableStateOf(DanmakuConfig.load(this)) }
        SideEffect {
            Bilibili.login = biliCookie
            player.onLine = { line = it }
        }
        val danmakuView = remember { DanmakuView(this) }
        var playing by remember { mutableStateOf("") }
        var danmakuOn by remember { mutableStateOf(prefs.getBoolean("danmaku", true)) }

        val chat = remember { mutableStateListOf<Danmaku>() }
        var background by remember { mutableStateOf(prefs.getBoolean("background", false)) }
        var groups by remember { mutableStateOf(followStore.groups()) }
        var groupFilter by remember { mutableStateOf("") }
        var grouping by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(current, playing, background) {
            danmakuView.clear()
            chat.clear()
            if (playing.isEmpty() || !current.hasDanmaku) return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                current.danmaku(playing)
                    .retryWhen { _, _ ->
                        danmakuView.add("弹幕重连中…")
                        delay(5000)
                        true
                    }
                    .collect {
                        if (chat.size >= 100) chat.removeAt(0)
                        chat.add(it)
                        if (danmakuOn && !inPip) danmakuView.add(it.text)
                    }
            }
        }
        LaunchedEffect(danmakuOn) { if (!danmakuOn) danmakuView.clear() }

        val updates = remember { UpdateState(this) { watching } }
        LaunchedEffect(Unit) { updates.checkOnLaunch() }

        DisposableEffect(Unit) {
            val observer = LifecycleEventObserver { _, event ->
                val keep = prefs.getBoolean("background", false) && watching
                if (event == Lifecycle.Event.ON_STOP) {
                    if (keep) player.audioOnly(true) else player.exo.pause()
                }
                if (event == Lifecycle.Event.ON_START) {
                    player.audioOnly(false)
                    if (!player.exo.isPlaying) player.resume()
                    refresh++ // 回到前台时刷新开播状态
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                player.exo.release()
            }
        }

        // 后台听声的常驻服务要在前台时启动
        LaunchedEffect(background, watching, playing) {
            PlaybackService.onStop = { player.exo.pause() }
            PlaybackService.set(this@MainActivity, background && watching && playing.isNotEmpty())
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
                    scope.launch {
                        runCatching { target.room(id) }.onSuccess {
                            history = historyStore.add("${target.key}:$id", it)
                        }
                    }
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

        fun fetchPage(number: Int) {
            val request = loader ?: return
            listJob?.cancel()
            listJob = scope.launch {
                listMessage = "加载中…"
                try {
                    val items = request(number)
                    val before = results.size
                    results = (results + items).distinctBy { it.id }
                    page = number
                    hasMore = platform.paged && results.size > before
                    listMessage = if (results.isEmpty()) "没有结果" else ""
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    listMessage = e.message ?: "加载失败"
                }
            }
        }

        fun browse(title: String, request: suspend (Int) -> List<Room>) {
            listTitle = title
            results = emptyList()
            hasMore = false
            loader = request
            fetchPage(1)
        }

        fun select(newTab: Int, newPlatform: LivePlatform) {
            tab = newTab
            platform = newPlatform
            listJob?.cancel()
            results = emptyList()
            hasMore = false
            listMessage = ""
            if (newTab == 1) browse("推荐") { newPlatform.recommend(it) }
        }

        LaunchedEffect(sleepMinutes) {
            if (sleepMinutes > 0) {
                delay(sleepMinutes * 60_000L)
                sleepMinutes = 0
                closePlayer()
                Toast.makeText(this@MainActivity, "定时关闭已到", Toast.LENGTH_LONG).show()
            }
        }

        if (showLogin) {
            BackHandler { showLogin = false }
            BiliLogin(
                onDone = {
                    biliCookie = it
                    prefs.edit().putString("bili_cookie", it).apply()
                    showLogin = false
                },
                onCancel = { showLogin = false }
            )
            return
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
                            attachGestures(this)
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
                    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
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
                        ChatList(chat, Modifier.weight(1f))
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
                        IconButton(onClick = { showOptions = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                        }
                    }
                }
            }
            if (showOptions && !full && !inPip) PlayerOptions(
                lineCount = if (info != null) player.lineCount else 0,
                line = line,
                onLine = { player.select(it) },
                sleepMinutes = sleepMinutes,
                onSleep = { sleepMinutes = it },
                config = config,
                onConfig = {
                    config = it
                    it.save(this@MainActivity)
                    danmakuView.config = it
                },
                onDismiss = { showOptions = false }
            )
            return
        }

        if (showCategories) CategorySheet(
            platform = platform,
            onSelect = { category: Category ->
                val target = platform
                showCategories = false
                browse(category.name) { target.categoryRooms(category, it) }
            },
            onDismiss = { showCategories = false }
        )

        grouping?.let { entry ->
            var name by remember(entry) { mutableStateOf(groups[entry].orEmpty()) }
            AlertDialog(
                onDismissRequest = { grouping = null },
                title = { Text("设置分组") },
                text = {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("分组名（留空为不分组）") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        groups = followStore.setGroup(entry, name)
                        grouping = null
                    }) { Text("保存") }
                },
                dismissButton = { TextButton(onClick = { grouping = null }) { Text("取消") } }
            )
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
                        label = { Text(if (platform.canSearch) "房间号、链接或关键词" else "房间号或链接") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    )
                    Row(Modifier.padding(horizontal = 12.dp)) {
                        Button(
                            onClick = {
                                val link = parseLink(keyword)
                                if (link != null) load(link.first, link.second) else load(platform, keyword.trim())
                            },
                            enabled = keyword.isNotBlank()
                        ) { Text("进入房间") }
                        Spacer(Modifier.width(8.dp))
                        if (platform.canSearch) OutlinedButton(
                            onClick = {
                                val target = platform
                                val text = keyword.trim()
                                browse("搜索结果") { target.search(text, it) }
                            },
                            enabled = keyword.isNotBlank()
                        ) { Text("搜索") }
                    }
                }

                if (tab == 0) {
                    Choices(
                        options = listOf(false, true),
                        selected = { it == showHistory },
                        label = { if (it) "观看历史" else "我的关注" },
                        onSelect = { showHistory = it },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    val names = groups.filterKeys { it in follows }.values.distinct().sorted()
                    if (groupFilter.isNotEmpty() && groupFilter !in names) SideEffect { groupFilter = "" }
                    if (!showHistory && names.isNotEmpty()) Choices(
                        options = listOf("") + names,
                        selected = { it == groupFilter },
                        label = { it.ifEmpty { "全部" } },
                        onSelect = { groupFilter = it },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    val empty = if (showHistory) history.isEmpty() else follows.isEmpty()
                    if (empty) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            if (showHistory) "还没有观看记录" else "还没有关注，去“推荐”里看看",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (showHistory) RoomGrid(
                        cards = history.map { (entry, item) ->
                            val name = platforms.firstOrNull { it.key == entry.substringBefore(':') }?.name.orEmpty()
                            Card(entry, item, name)
                        },
                        onOpen = { card ->
                            platforms.firstOrNull { it.key == card.key.substringBefore(':') }
                                ?.let { load(it, card.room.id) }
                        },
                        onRemove = { history = historyStore.remove(it.key) },
                        modifier = Modifier.weight(1f)
                    ) else FollowGrid(
                        entries = follows.filter { groupFilter.isEmpty() || groups[it] == groupFilter },
                        refreshKey = refresh,
                        onOpen = { target, id -> load(target, id) },
                        onRemove = { follows = followStore.toggle(it) },
                        onLongPress = { grouping = it },
                        modifier = Modifier.weight(1f)
                    )
                } else if (tab == 3) {
                    SettingsPage(
                        updates = updates,
                        biliLoggedIn = biliCookie.isNotEmpty(),
                        background = background,
                        onBackground = {
                            background = it
                            if (it && android.os.Build.VERSION.SDK_INT >= 33) {
                                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2)
                            }
                            prefs.edit().putBoolean("background", it).apply()
                        },
                        onRestored = {
                            follows = followStore.load()
                            groups = followStore.groups()
                            history = historyStore.load()
                            config = DanmakuConfig.load(this@MainActivity)
                            danmakuView.config = config
                        },
                        onBiliLogin = { showLogin = true },
                        onBiliLogout = {
                            biliCookie = ""
                            prefs.edit().remove("bili_cookie").apply()
                            CookieManager.getInstance().removeAllCookies(null)
                        }
                    )
                } else {
                    if (tab == 1 && platform.hasCategories) Row(
                        Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(onClick = { showCategories = true }) { Text("分区") }
                        Spacer(Modifier.width(8.dp))
                        Text(listTitle, style = MaterialTheme.typography.titleMedium)
                    }
                    if (listMessage == "加载中…") {
                        LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
                    } else if (listMessage.isNotEmpty()) {
                        Text(listMessage, Modifier.padding(12.dp))
                    }
                    RoomGrid(
                        cards = results.map { Card(it.id, it, if (it.isLive) "直播中" else "未开播") },
                        onOpen = { load(platform, it.room.id) },
                        onLoadMore = if (hasMore && listMessage != "加载中…") {
                            { fetchPage(page + 1) }
                        } else null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
