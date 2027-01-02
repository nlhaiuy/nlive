@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.nlhaiuy.nlive

import kotlinx.coroutines.flow.drop
import com.nlhaiuy.nlive.ui.rememberFollowRooms
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.automirrored.filled.List
import com.nlhaiuy.nlive.platform.DANMAKU_CONNECTED
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import androidx.media3.common.VideoSize
import androidx.media3.common.Player
import androidx.media3.common.MediaItem
import android.util.Rational
import androidx.compose.ui.platform.LocalFocusManager
import com.nlhaiuy.nlive.ui.Listing
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import com.nlhaiuy.nlive.ui.Card
import com.nlhaiuy.nlive.platform.Danmaku
import com.nlhaiuy.nlive.player.PlaybackService
import com.nlhaiuy.nlive.ui.WebLogin
import com.nlhaiuy.nlive.data.Account
import com.nlhaiuy.nlive.data.Secret
import com.nlhaiuy.nlive.data.Settings
import com.nlhaiuy.nlive.data.SearchHistory
import com.nlhaiuy.nlive.ui.isDark
import android.net.ConnectivityManager
import com.nlhaiuy.nlive.data.accounts
import com.nlhaiuy.nlive.platform.Douyu
import com.nlhaiuy.nlive.platform.Douyin
import com.nlhaiuy.nlive.platform.Huya
import com.nlhaiuy.nlive.ui.QrLoginPage
import com.nlhaiuy.nlive.ui.CategorySheet
import com.nlhaiuy.nlive.data.DanmakuConfig
import com.nlhaiuy.nlive.data.History
import com.nlhaiuy.nlive.log.PlayLog
import com.nlhaiuy.nlive.data.FollowCache
import com.nlhaiuy.nlive.data.resolveLink
import android.content.Intent
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.nlhaiuy.nlive.platform.Bilibili
import com.nlhaiuy.nlive.platform.Category
import com.nlhaiuy.nlive.ui.ChatItem
import com.nlhaiuy.nlive.ui.PlayerActions
import com.nlhaiuy.nlive.ui.PlayerScreen
import com.nlhaiuy.nlive.ui.PlayerUi
import android.webkit.CookieManager
import android.widget.Toast
import androidx.compose.material.icons.filled.MoreVert
import com.nlhaiuy.nlive.ui.Choices
import com.nlhaiuy.nlive.ui.SettingsPage
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import com.nlhaiuy.nlive.ui.FollowGrid
import com.nlhaiuy.nlive.ui.HistoryGrid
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
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import com.nlhaiuy.nlive.platform.LivePlatform
import com.nlhaiuy.nlive.platform.Room
import com.nlhaiuy.nlive.platform.platforms
import com.nlhaiuy.nlive.platform.orderedPlatforms
import com.nlhaiuy.nlive.data.WebDav
import androidx.lifecycle.lifecycleScope
import com.nlhaiuy.nlive.platform.PlayInfo
import com.nlhaiuy.nlive.player.LivePlayer
import com.nlhaiuy.nlive.update.UpdateState

class MainActivity : ComponentActivity() {
    private var inPip by mutableStateOf(false)
    private var watching by mutableStateOf(false)
    private var shared by mutableStateOf<String?>(null)
    private var videoTall by mutableStateOf(false) // 当前画面是竖的
    private var tallFull by mutableStateOf(false) // 竖屏画面的全屏：手机不转向
    private var videoRatio = Rational(16, 9)

    /** 小窗比例跟着画面走，系统只接受 1:2.39 到 2.39:1。 */
    private fun pipParams(): PictureInPictureParams =
        PictureInPictureParams.Builder().setAspectRatio(videoRatio).build()

    /** 从其他应用分享直播间链接进来。 */
    private fun readShare(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) shared = intent.getStringExtra(Intent.EXTRA_TEXT)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readShare(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlayLog.init(this)
        if (savedInstanceState == null) readShare(intent)
        val settings = Settings(this)
        setContent {
            // 状态栏图标颜色跟随主题
            val dark = isDark(settings.theme)
            LaunchedEffect(dark) {
                WindowCompat.enableEdgeToEdge(window)
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            LiveTheme(settings.theme, settings.dynamicColor) {
                Surface(Modifier.fillMaxSize()) { Screen(settings) }
            }
        }
    }

    /** 按主页键时进入小窗。 */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val background = getSharedPreferences("live", MODE_PRIVATE).getBoolean("background", false)
        if (watching && !background) enterPictureInPictureMode(pipParams())
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    /** 进出全屏。横的画面转成横屏，竖的画面保持手机竖着铺满。 */
    private fun toggleFullscreen() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        when {
            tallFull -> tallFull = false
            landscape -> requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            videoTall -> enterTallFull()
            else -> requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun enterTallFull() {
        tallFull = true
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    @Composable
    private fun Screen(settings: Settings) {
        val prefs = remember { getSharedPreferences("live", MODE_PRIVATE) }
        val scope = rememberCoroutineScope()
        var platform by remember {
            mutableStateOf(platforms.firstOrNull { it.key == prefs.getString("platform", "") } ?: platforms.first())
        }
        var room by remember { mutableStateOf(prefs.getString("room", "") ?: "") }
        var current by remember { mutableStateOf(platform) } // 正在播放的平台
        var tab by remember { mutableIntStateOf(0) } // 0 关注 1 推荐 2 搜索
        val keywordState = rememberTextFieldState()
        val keyword = keywordState.text.toString()
        var playerOpen by remember { mutableStateOf(false) }
        var info by remember { mutableStateOf<PlayInfo?>(null) }
        var message by remember { mutableStateOf("") }
        var job by remember { mutableStateOf<Job?>(null) }
        var dropped by remember { mutableIntStateOf(0) } // 所有线路都断开的次数
        val player = remember {
            LivePlayer(this) { dropped++ }
        }

        val followStore = remember { Follows(this) }
        var follows by remember { mutableStateOf(followStore.load()) }
        var refresh by remember { mutableIntStateOf(0) }
        val historyStore = remember { History(this) }
        var history by remember { mutableStateOf(historyStore.load()) }
        var showHistory by remember { mutableStateOf(false) }
        val followPager = rememberPagerState { 2 } // 直播中、未开播
        val showOffline = followPager.currentPage == 1
        var followCounts by remember { mutableStateOf<Pair<Int, Int>?>(null) }
        val offlineGrid = rememberLazyGridState()
        val listings = remember { mutableMapOf<String, Listing>() }
        fun listing(tab: Int, platform: LivePlatform) = listings.getOrPut("$tab:${platform.key}") { Listing() }
        val list = listing(tab, platform)
        val followGrid = rememberLazyGridState()
        val historyGrid = rememberLazyGridState()
        var pullingFollows by remember { mutableStateOf(false) }
        var showCategories by remember { mutableStateOf(false) }
        var meta by remember { mutableStateOf<Room?>(null) }
        var loginFor by remember { mutableStateOf<Account?>(null) }
        var qrFor by remember { mutableStateOf<Account?>(null) }
        var cookies by remember {
            mutableStateOf(accounts.associate { it.key to Secret.open(prefs.getString("${it.key}_cookie", "").orEmpty()) })
        }
        var line by remember { mutableIntStateOf(0) }
        var sleepMinutes by remember { mutableIntStateOf(0) }
        var sleepLeft by remember { mutableIntStateOf(0) }
        var config by remember { mutableStateOf(DanmakuConfig.load(this)) }
        SideEffect {
            Bilibili.login = cookies["bili"].orEmpty()
            Douyu.login = cookies["douyu"].orEmpty()
            Douyin.login = cookies["douyin"].orEmpty()
            Huya.login = cookies["huya"].orEmpty()
            player.onLine = { line = it }
        }
        val danmakuView = remember { DanmakuView(this) }
        var playing by remember { mutableStateOf("") }
        var danmakuOn by remember { mutableStateOf(prefs.getBoolean("danmaku", true)) }

        val chat = remember { mutableStateListOf<ChatItem>() }
        val superChats = remember { mutableStateListOf<ChatItem>() }
        var nextId by remember { mutableLongStateOf(0L) }
        var background by remember { mutableStateOf(prefs.getBoolean("background", false)) }
        var groups by remember { mutableStateOf(followStore.groups()) }
        var groupFilter by remember { mutableStateOf(prefs.getString("group", "").orEmpty()) }
        var grouping by remember { mutableStateOf<String?>(null) }
        var managing by remember { mutableStateOf(false) }
        val followQueryState = rememberTextFieldState()
        val followQuery = followQueryState.text.toString()
        var removing by remember { mutableStateOf<String?>(null) }
        var menuFor by remember { mutableStateOf<String?>(null) } // 打开了操作菜单的关注条目
        var finding by remember { mutableStateOf(false) } // 是否在关注中查找
        var clearing by remember { mutableStateOf(false) }
        var forgetting by remember { mutableStateOf<String?>(null) } // 待删除的历史记录
        val searchStore = remember { SearchHistory(this) }
        var searches by remember { mutableStateOf(searchStore.load()) }

        fun saveCookie(account: Account, value: String) {
            cookies = cookies + (account.key to value)
            prefs.edit().putString("${account.key}_cookie", Secret.seal(value)).apply()
        }

        // 停留在关注页时按设定间隔刷新
        LaunchedEffect(settings.followRefresh, tab, playerOpen) {
            if (settings.followRefresh <= 0 || tab != 0 || playerOpen) return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(settings.followRefresh * 60_000L)
                    refresh++
                }
            }
        }

        var danmakuLost by remember { mutableStateOf(false) }
        LaunchedEffect(current, playing, background) {
            danmakuView.clear()
            chat.clear()
            superChats.clear()
            danmakuLost = false
            if (playing.isEmpty() || !current.hasDanmaku) return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var connected = false
                // 连不上才提醒；画面上每次断开只飘一条
                fun lost() {
                    if (!danmakuLost && danmakuOn && !inPip) danmakuView.add("弹幕没连上，重试中…")
                    danmakuLost = true
                }
                launch {
                    delay(12_000)
                    if (!connected) lost()
                }
                current.danmaku(playing)
                    .retryWhen { _, _ ->
                        lost()
                        delay(5000)
                        true
                    }
                    .collect {
                        connected = true
                        danmakuLost = false
                        if (it == DANMAKU_CONNECTED) return@collect
                        if (it.price == 0 && config.blocks(it.text)) return@collect
                        if (chat.size >= 100) chat.removeAt(0)
                        val item = ChatItem(nextId++, it)
                        chat.add(item)
                        if (it.price > 0) superChats.add(item)
                        if (danmakuOn && !inPip) danmakuView.add(it.text, it.color)
                    }
            }
        }
        LaunchedEffect(danmakuOn) { if (!danmakuOn) danmakuView.clear() }

        val updates = remember { UpdateState(this) { watching } }

        DisposableEffect(Unit) {
            var resumeLater = false // 切到后台时正在播放，回来接着播
            val observer = LifecycleEventObserver { _, event ->
                val keep = prefs.getBoolean("background", false) && watching
                if (event == Lifecycle.Event.ON_STOP) {
                    if (settings.autoUpload) lifecycleScope.launch {
                        try {
                            WebDav.autoUpload(this@MainActivity)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Toast.makeText(this@MainActivity, "自动上传失败：${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                    // 后台听声且正在播时什么都不用动：画面没了解码器自己会停，切换轨道反而会卡
                    if (!keep || !player.exo.playWhenReady) {
                        resumeLater = player.exo.playWhenReady || job?.isActive == true
                        player.halt()
                    }
                }
                if (event == Lifecycle.Event.ON_START) {
                    if (keep && playing.isNotEmpty()) PlaybackService.set(this@MainActivity, true)
                    // 用户自己暂停的、拔耳机停下的，回来后保持暂停
                    // 还在正常播的不去动它，重连会卡一下
                    val broken = player.exo.playbackState == Player.STATE_IDLE || player.exo.playbackState == Player.STATE_ENDED
                    if (resumeLater || (player.exo.playWhenReady && broken)) player.resume()
                    resumeLater = false
                    refresh++ // 回到前台时刷新开播状态
                    // 注册监听时也会收到一次，所以冷启动同样走这里
                    if (settings.autoUpdate) lifecycleScope.launch { updates.checkOnLaunch() }
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                player.release()
            }
        }

        // 后台听声的常驻服务要在前台时启动
        LaunchedEffect(background, watching, playing, meta) {
            PlaybackService.title = meta?.anchor.orEmpty()
            PlaybackService.text = meta?.title.orEmpty()
            PlaybackService.onStop = {
                if (job?.isActive == true && info == null) message = "已停止"
                job?.cancel()
                player.halt()
            }
            PlaybackService.set(this@MainActivity, background && watching && playing.isNotEmpty())
        }

        // 只有画面在播（含缓冲）才保持常亮；未开播、暂停、出错时照常息屏
        var playingNow by remember { mutableStateOf(false) }
        DisposableEffect(player) {
            fun check() {
                val state = player.exo.playbackState
                playingNow = player.exo.playWhenReady &&
                    (state == Player.STATE_READY || state == Player.STATE_BUFFERING)
            }
            val listener = object : Player.Listener {
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = check()
                override fun onPlaybackStateChanged(playbackState: Int) = check()
            }
            check()
            player.exo.addListener(listener)
            onDispose { player.exo.removeListener(listener) }
        }
        LaunchedEffect(playerOpen, playingNow) {
            if (playerOpen && playingNow) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        // 换了房间要等第一帧出来，才知道画面方向
        var autoFull by remember { mutableStateOf(false) }
        DisposableEffect(player) {
            var fresh = true
            val listener = object : Player.Listener {
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    val width = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt()
                    val height = videoSize.height
                    if (width <= 0 || height <= 0) return
                    videoTall = height > width
                    val ratio = (width.toFloat() / height).coerceIn(1 / 2.39f, 2.39f)
                    videoRatio = Rational((ratio * 1000).toInt(), 1000)
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    fresh = true
                }

                override fun onRenderedFirstFrame() {
                    if (!fresh) return
                    fresh = false
                    val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    // 全屏状态下（或设置了进房自动全屏）按新画面的方向调整
                    if (videoTall) {
                        if (landscape || autoFull) enterTallFull()
                    } else if (tallFull || autoFull) {
                        tallFull = false
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                    autoFull = false
                }
            }
            player.exo.addListener(listener)
            onDispose { player.exo.removeListener(listener) }
        }

        // 播放页横屏即全屏；竖的画面另有不转向的全屏
        val full = !inPip && playerOpen &&
            (tallFull || LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE)
        LaunchedEffect(full) {
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (full) bars.hide(WindowInsetsCompat.Type.systemBars())
            else bars.show(WindowInsetsCompat.Type.systemBars())
        }

        /** 进房间前手上已有的主播信息（列表、关注缓存、历史），接口返回前和未开播时靠它显示。 */
        fun known(target: LivePlatform, id: String): Room? {
            val entry = "${target.key}:$id"
            return listings.filterKeys { it.endsWith(":${target.key}") }.values
                .firstNotNullOfOrNull { list -> list.results.firstOrNull { it.id == id } }
                ?: FollowCache(this).load()[entry]
                ?: history.firstOrNull { it.first == entry }?.second
        }

        fun load(target: LivePlatform, id: String, quality: Int? = null, keepQuality: Boolean = true) {
            job?.cancel()
            val entering = target != current || id != playing
            if (entering) {
                // 换房间时先停掉上一路
                player.stop()
                playing = ""
                info = null
                watching = false
                meta = known(target, id)
                videoTall = false
            }
            current = target
            room = id
            playerOpen = true
            if (entering) autoFull = settings.autoFullscreen
            job = scope.launch {
                message = "加载中…"
                PlayLog.add("打开 ${target.name} 房间 $id")
                // 主播信息单独取，取流失败或未开播时照样能显示
                val details = async {
                    try {
                        target.room(id).also { if (current == target && room == id) meta = it }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                }
                try {
                    val saved = prefs.getInt("quality_${target.key}", -1).takeIf { it >= 0 }
                    val metered = getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
                    val preferred = if (metered) settings.qualityMobile else settings.qualityWifi
                    var result = target.play(id, quality ?: saved.takeIf { preferred == 0 })
                    if (quality == null && preferred != 0 && result.qualities.isNotEmpty()) {
                        // 清晰度列表从高到低
                        val wanted = when (preferred) {
                            1 -> result.qualities.first()
                            2 -> result.qualities[result.qualities.size / 2]
                            else -> result.qualities.last()
                        }
                        if (wanted.id != result.current) result = target.play(id, wanted.id)
                    }
                    info = result
                    // 平台可能不给所选的清晰度（比如 B站未登录），不说明的话像是点了没反应
                    if (quality != null && result.current != quality) {
                        val actual = result.qualities.firstOrNull { it.id == result.current }?.name
                        val hint = if (cookies[target.key].isNullOrEmpty()) "，登录账号后可能可以看" else ""
                        Toast.makeText(
                            this@MainActivity,
                            "平台没有给这个清晰度$hint" + (actual?.let { "（当前$it）" } ?: ""),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    PlayLog.add("清晰度 " + (result.qualities.firstOrNull { it.id == result.current }?.name ?: "未知"))
                    watching = true
                    playing = id
                    player.play(result.lines)
                    launch { details.await()?.let { history = historyStore.add("${target.key}:$id", it) } }
                    val edit = prefs.edit().putString("platform", target.key)
                    if (quality != null && keepQuality) edit.putInt("quality_${target.key}", quality)
                    edit.apply()
                    message = if (target.hasDanmaku) "" else "${target.name}暂不支持弹幕"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = e.message ?: "加载失败"
                    PlayLog.add("取直播地址失败：$message")
                    // 原来的画面还在播时（切清晰度、刷新失败），画面上没有提示位置
                    if (info != null) Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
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
            tallFull = false
            autoFull = false
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            refresh++
        }

        player.onRefetch = { if (playerOpen && room.isNotEmpty()) load(current, room, info?.current, keepQuality = false) }

        // 线路全断时重新取一次地址（地址会过期）；短时间内又断就停下来让用户决定
        var refetchedAt by remember { mutableLongStateOf(0L) }
        LaunchedEffect(Unit) {
            snapshotFlow { dropped }.collect {
                if (it == 0 || !playerOpen || playing.isEmpty()) return@collect
                val quality = info?.current
                info = null
                val now = SystemClock.elapsedRealtime()
                if (now - refetchedAt > 60_000L) {
                    refetchedAt = now
                    load(current, room, quality, keepQuality = false)
                } else {
                    message = "所有线路都失败了，请重试"
                }
            }
        }

        BackHandler(enabled = playerOpen) { if (full) toggleFullscreen() else closePlayer() }

        fun fetchPage(target: Listing, number: Int) {
            val request = target.loader ?: return
            target.job?.cancel()
            target.job = scope.launch {
                target.message = "加载中…"
                try {
                    val items = request(number)
                    val kept = if (number == 1) emptyList() else target.results
                    val before = kept.size
                    target.results = (kept + items).distinctBy { it.id }
                    target.page = number
                    target.hasMore = target.paged && target.results.size > before
                    target.message = if (target.results.isEmpty()) "没有结果" else ""
                    if (number == 1) target.loadedAt = SystemClock.elapsedRealtime()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    target.failedPage = number
                    target.message = e.message ?: "加载失败"
                }
                target.refreshing = false
            }
        }

        fun browse(target: Listing, source: LivePlatform, title: String, request: suspend (Int) -> List<Room>) {
            target.title = title
            target.results = emptyList()
            target.grid = LazyGridState()
            target.hasMore = false
            target.paged = source.paged
            target.loader = request
            fetchPage(target, 1)
        }

        /** 重新取第一页，取到之前继续显示旧内容。 */
        fun reload(target: Listing) {
            target.refreshing = true
            fetchPage(target, 1)
        }

        fun recommend(source: LivePlatform) = browse(listing(1, source), source, "推荐") { source.recommend(it) }

        fun search(target: LivePlatform, text: String) {
            val results = listing(2, target)
            results.query = text
            browse(results, target, "搜索结果") { target.search(text, it) }
        }

        fun select(newTab: Int, newPlatform: LivePlatform) {
            // 搜索页换平台时，用同一个关键词接着搜，不用再按一次
            val text = keywordState.text.toString().trim()
            if (tab == 2 && newTab == 2 && newPlatform != platform && newPlatform.canSearch && text.isNotEmpty() &&
                listing(2, platform).query == text && listing(2, newPlatform).query != text
            ) search(newPlatform, text)
            tab = newTab
            platform = newPlatform
            prefs.edit().putString("platform", newPlatform.key).apply()
            if (newTab != 1) return
            val target = listing(1, newPlatform)
            val loader = target.loader
            val loading = target.job?.isActive == true
            when {
                loader == null -> recommend(newPlatform)
                loading -> Unit
                // 没加载出来，或放了很久，重新取
                target.results.isEmpty() || SystemClock.elapsedRealtime() - target.loadedAt > 10 * 60_000L ->
                    browse(target, newPlatform, target.title, loader)
            }
        }

        /** 再点一次当前页：先回到顶部，已经在顶部就刷新。 */
        // 推荐和搜索左右滑换平台
        val ordered = orderedPlatforms(settings.platformOrder)
        val platformPager = rememberPagerState(ordered.indexOf(platform).coerceAtLeast(0)) { ordered.size }
        LaunchedEffect(tab, ordered) {
            if (tab != 1 && tab != 2) return@LaunchedEffect
            platformPager.scrollToPage(ordered.indexOf(platform).coerceAtLeast(0))
            snapshotFlow { platformPager.settledPage }.drop(1).collect {
                if (ordered[it] != platform) select(tab, ordered[it])
            }
        }

        fun reselect() {
            val grid = when (tab) {
                0 -> if (showHistory) historyGrid else if (showOffline) offlineGrid else followGrid
                1, 2 -> list.grid
                else -> return
            }
            if (grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 0) {
                scope.launch { grid.animateScrollToItem(0) }
            } else if (tab == 0) {
                refresh++
            } else if (tab == 1) {
                reload(list)
            }
        }

        LaunchedEffect(sleepMinutes) {
            if (sleepMinutes > 0) {
                for (left in sleepMinutes downTo 1) {
                    sleepLeft = left
                    delay(60_000L)
                }
                sleepMinutes = 0
                closePlayer()
                Toast.makeText(this@MainActivity, "定时关闭已到", Toast.LENGTH_LONG).show()
            }
        }

        LaunchedEffect(Unit) { if (settings.startTab == 1) select(1, platform) }

        LaunchedEffect(shared) {
            val text = shared ?: return@LaunchedEffect
            val link = try {
                resolveLink(text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (link != null) load(link.first, link.second)
            else Toast.makeText(this@MainActivity, "没有识别出直播间链接", Toast.LENGTH_LONG).show()
            shared = null
        }

        qrFor?.let { account ->
            BackHandler { qrFor = null }
            QrLoginPage(
                account = account,
                onDone = {
                    saveCookie(account, it)
                    qrFor = null
                },
                onCancel = { qrFor = null }
            )
            return
        }

        loginFor?.let { account ->
            BackHandler { loginFor = null }
            WebLogin(
                account = account,
                onDone = {
                    saveCookie(account, it)
                    loginFor = null
                },
                onCancel = { loginFor = null }
            )
            return
        }

        if (playerOpen) {
            val entry = "${current.key}:$room"
            PlayerScreen(
                ui = PlayerUi(
                    platform = current,
                    roomId = room,
                    meta = meta,
                    info = info,
                    message = message,
                    line = line,
                    full = full,
                    tall = videoTall,
                    inPip = inPip,
                    followed = entry in follows,
                    danmakuOn = danmakuOn,
                    sleepMinutes = sleepMinutes,
                    sleepLeft = sleepLeft,
                    config = config,
                    videoFit = settings.videoFit,
                    doubleTapPause = settings.doubleTapPause,
                    chatSize = settings.chatSize,
                    danmakuLost = danmakuLost
                ),
                actions = PlayerActions(
                    back = { closePlayer() },
                    reload = { load(current, room) },
                    quality = { load(current, room, it) },
                    fullscreen = { toggleFullscreen() },
                    pip = { enterPictureInPictureMode(pipParams()) },
                    follow = { follows = followStore.toggle(entry) },
                    danmaku = {
                        danmakuOn = !danmakuOn
                        prefs.edit().putBoolean("danmaku", danmakuOn).apply()
                    },
                    sleep = { sleepMinutes = it },
                    config = {
                        config = it
                        it.save(this@MainActivity)
                        // 新屏蔽的内容也从聊天列表里拿掉
                        chat.removeAll { item -> item.message.price == 0 && it.blocks(item.message.text) }
                        danmakuView.config = it
                    },
                    open = { target, id -> load(target, id) }
                ),
                player = player,
                danmakuView = danmakuView,
                chat = chat,
                superChats = superChats,
                follows = follows
            )
            return
        }

        if (showCategories) CategorySheet(
            platform = platform,
            onSelect = { category: Category ->
                val target = platform
                showCategories = false
                browse(listing(1, target), target, category.name) { target.categoryRooms(category, it) }
            },
            onDismiss = { showCategories = false }
        )

        if (managing) {
            var editing by remember { mutableStateOf<String?>(null) }
            val nameState = rememberTextFieldState()
            val names = groups.filterKeys { it in follows }.values.distinct().sorted()
            AlertDialog(
                onDismissRequest = { managing = false },
                title = { Text("管理分组") },
                text = {
                    Column {
                        names.forEach { group ->
                            if (editing == group) Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    state = nameState,
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(enabled = nameState.text.isNotBlank(), onClick = {
                                    groups = followStore.renameGroup(group, nameState.text.toString())
                                    editing = null
                                }) { Text("保存") }
                            } else Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(group, Modifier.weight(1f))
                                TextButton(onClick = { editing = group; nameState.setTextAndPlaceCursorAtEnd(group) }) { Text("改名") }
                                TextButton(onClick = { groups = followStore.renameGroup(group, "") }) { Text("解散") }
                            }
                        }
                        if (names.isEmpty()) Text("还没有分组，长按关注卡片可以设置")
                    }
                },
                confirmButton = { TextButton(onClick = { managing = false }) { Text("完成") } }
            )
        }

        menuFor?.let { entry ->
            AlertDialog(
                onDismissRequest = { menuFor = null },
                title = { Text("关注操作") },
                text = {
                    Column {
                        ListItem(
                            content = { Text("设置分组") },
                            modifier = Modifier.clickable { menuFor = null; grouping = entry }
                        )
                        ListItem(
                            content = { Text("取消关注") },
                            modifier = Modifier.clickable { menuFor = null; removing = entry }
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { menuFor = null }) { Text("取消") } }
            )
        }

        removing?.let { entry ->
            AlertDialog(
                onDismissRequest = { removing = null },
                title = { Text("取消关注？") },
                confirmButton = {
                    TextButton(onClick = {
                        follows = followStore.toggle(entry)
                        removing = null
                    }) { Text("取消关注") }
                },
                dismissButton = { TextButton(onClick = { removing = null }) { Text("保留") } }
            )
        }
        if (clearing) AlertDialog(
            onDismissRequest = { clearing = false },
            title = { Text("清空全部观看记录？") },
            confirmButton = {
                TextButton(onClick = {
                    history = historyStore.clear()
                    clearing = false
                }) { Text("清空") }
            },
            dismissButton = { TextButton(onClick = { clearing = false }) { Text("取消") } }
        )

        forgetting?.let { entry ->
            AlertDialog(
                onDismissRequest = { forgetting = null },
                title = { Text("删除这条观看记录？") },
                confirmButton = {
                    TextButton(onClick = {
                        history = historyStore.remove(entry)
                        forgetting = null
                    }) { Text("删除") }
                },
                dismissButton = { TextButton(onClick = { forgetting = null }) { Text("取消") } }
            )
        }

        grouping?.let { entry ->
            val nameState = remember(entry) { TextFieldState(groups[entry].orEmpty()) }
            AlertDialog(
                onDismissRequest = { grouping = null },
                title = { Text("设置分组") },
                text = {
                    OutlinedTextField(
                        state = nameState,
                        label = { Text("分组名（留空为不分组）") },
                        lineLimits = TextFieldLineLimits.SingleLine
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        groups = followStore.setGroup(entry, nameState.text.toString())
                        grouping = null
                    }) { Text("保存") }
                },
                dismissButton = { TextButton(onClick = { grouping = null }) { Text("取消") } }
            )
        }

        BackHandler(enabled = tab != settings.startTab) { select(settings.startTab, platform) }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        when (tab) {
                            0 -> Choices(
                                options = listOf(false, true),
                                selected = { !showHistory && it == showOffline },
                                label = { offline ->
                                    val count = followCounts?.takeIf { follows.isNotEmpty() }?.let { if (offline) it.second else it.first }
                                    (if (offline) "未开播" else "直播中") + count?.let { " $it" }.orEmpty()
                                },
                                onSelect = {
                                    showHistory = false
                                    scope.launch { followPager.animateScrollToPage(if (it) 1 else 0) }
                                }
                            )
                            1, 2 -> Choices(
                                options = ordered,
                                selected = { it == platform },
                                label = { it.name },
                                onSelect = {
                                    scope.launch { platformPager.animateScrollToPage(ordered.indexOf(it)) }
                                }
                            )
                            else -> Text("设置")
                        }
                    },
                    actions = {
                        if (tab == 0 && !showHistory && follows.isNotEmpty()) {
                            IconButton(onClick = {
                                finding = !finding
                                followQueryState.clearText()
                            }) {
                                Icon(
                                    if (finding) Icons.Filled.Close else Icons.Filled.Search,
                                    if (finding) "关闭查找" else "在关注中查找"
                                )
                            }
                            if (groups.keys.any { it in follows }) IconButton(onClick = { managing = true }) {
                                Icon(Icons.AutoMirrored.Filled.List, "管理分组")
                            }
                        }
                        if (tab == 0 && showHistory && history.isNotEmpty()) {
                            TextButton(onClick = { clearing = true }) { Text("清空") }
                        }
                        if (tab == 0) IconButton(onClick = {
                            showHistory = !showHistory
                            finding = false
                            followQueryState.clearText()
                        }) {
                            Icon(
                                painterResource(R.drawable.ic_clock), "观看历史",
                                tint = if (showHistory) MaterialTheme.colorScheme.primary else LocalContentColor.current
                            )
                        }
                        if (tab == 1 && platform.hasCategories) TextButton(onClick = { showCategories = true }) { Text("分区") }
                    }
                )
            },
            bottomBar = {
                ShortNavigationBar {
                    listOf("关注" to Icons.Filled.Favorite, "推荐" to Icons.Filled.Home, "搜索" to Icons.Filled.Search,
                        "设置" to Icons.Filled.Settings)
                        .forEachIndexed { index, (label, icon) ->
                            ShortNavigationBarItem(
                                selected = tab == index,
                                onClick = { if (tab == index) reselect() else select(index, platform) },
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

                if (tab == 2) {
                    val focus = LocalFocusManager.current
                    val enter = {
                        focus.clearFocus() // 收起键盘
                        val target = platform
                        val text = keyword.trim()
                        scope.launch {
                            val link = try {
                                resolveLink(text)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                null
                            }
                            if (link != null) load(link.first, link.second) else load(target, text)
                        }
                        Unit
                    }
                    val find = {
                        focus.clearFocus()
                        val target = platform
                        val text = keyword.trim()
                        searches = searchStore.add(text)
                        search(target, text)
                    }
                    OutlinedTextField(
                        state = keywordState,
                        placeholder = { Text(if (platform.canSearch) "房间号、链接或关键词" else "房间号或链接") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = if (keyword.isEmpty()) null else {
                            {
                                IconButton(onClick = {
                                    keywordState.clearText()
                                    list.job?.cancel()
                                    list.results = emptyList()
                                    list.message = ""
                                    list.hasMore = false
                                    list.loader = null
                                    list.query = ""
                                }) {
                                    Icon(Icons.Filled.Close, "清除")
                                }
                            }
                        },
                        lineLimits = TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        onKeyboardAction = {
                            // 链接和纯数字直接进房间，其余按关键词搜索
                            if (keyword.isNotBlank()) {
                                if (!platform.canSearch || "://" in keyword || keyword.trim().all { it.isDigit() }) enter()
                                else find()
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    )
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (platform.canSearch) Button(onClick = find, enabled = keyword.isNotBlank()) { Text("搜索") }
                        FilledTonalButton(onClick = enter, enabled = keyword.isNotBlank()) { Text("进入房间") }
                    }
                    if (searches.isNotEmpty() && platform.canSearch && list.results.isEmpty()) Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        searches.forEach { word ->
                            SuggestionChip(onClick = { keywordState.setTextAndPlaceCursorAtEnd(word) }, label = { Text(word) })
                        }
                        TextButton(onClick = { searches = searchStore.clear() }) { Text("清空") }
                    }
                }

                if (tab == 0) {
                    BackHandler(enabled = showHistory) { showHistory = false }
                    BackHandler(enabled = finding) {
                        finding = false
                        followQueryState.clearText()
                    }
                    val names = groups.filterKeys { it in follows }.values.distinct().sorted()
                    // 关注为空时不清掉记住的分组
                    if (follows.isNotEmpty() && groupFilter.isNotEmpty() && groupFilter !in names) SideEffect { groupFilter = "" }
                    if (!showHistory && names.isNotEmpty()) Choices(
                        options = listOf("") + names,
                        selected = { it == groupFilter },
                        label = { it.ifEmpty { "全部" } },
                        onSelect = {
                            groupFilter = it
                            prefs.edit().putString("group", it).apply()
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    if (!showHistory && finding && follows.isNotEmpty()) {
                        val focus = remember { FocusRequester() }
                        LaunchedEffect(Unit) { focus.requestFocus() }
                        OutlinedTextField(
                            state = followQueryState,
                            placeholder = { Text("主播名、标题或房间号") },
                            lineLimits = TextFieldLineLimits.SingleLine,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).focusRequester(focus)
                        )
                    }
                    val empty = if (showHistory) history.isEmpty() else follows.isEmpty()
                    if (empty) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            if (showHistory) "还没有观看记录" else "还没有关注，去“推荐”里看看",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (showHistory) HistoryGrid(
                        history = history,
                        refreshKey = refresh,
                        onOpen = { target, id -> load(target, id) },
                        onRemove = { forgetting = it },
                        state = historyGrid,
                        modifier = Modifier.weight(1f)
                    ) else {
                        val shown = follows.filter { groupFilter.isEmpty() || groups[it] == groupFilter }
                        val status = rememberFollowRooms(shown, refresh, onLoaded = { pullingFollows = false })
                        PullToRefreshBox(
                            isRefreshing = pullingFollows,
                            onRefresh = {
                                pullingFollows = true
                                refresh++
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            HorizontalPager(followPager, Modifier.fillMaxSize()) { page ->
                                FollowGrid(
                                    entries = shown,
                                    status = status,
                                    query = if (finding) followQuery else "",
                                    onOpen = { target, id -> load(target, id) },
                                    onMore = { menuFor = it },
                                    state = if (page == 1) offlineGrid else followGrid,
                                    offline = page == 1,
                                    onCounts = { live, off -> followCounts = live to off },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                } else if (tab == 3) {
                    SettingsPage(
                        updates = updates,
                        settings = settings,
                        onCookie = ::saveCookie,
                        onQrLogin = { qrFor = it },
                        loggedIn = cookies.filterValues { it.isNotEmpty() }.keys,
                        onLogin = { loginFor = it },
                        onLogout = { account ->
                            cookies = cookies + (account.key to "")
                            prefs.edit().remove("${account.key}_cookie").apply()
                            CookieManager.getInstance().removeAllCookies(null)
                        },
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
                            settings.reload()
                            background = prefs.getBoolean("background", false)
                            danmakuOn = prefs.getBoolean("danmaku", true)
                            config = DanmakuConfig.load(this@MainActivity)
                            danmakuView.config = config
                        }
                    )
                } else {
                    if (tab == 1 && list.title != "推荐") {
                        BackHandler { recommend(platform) } // 从分区返回推荐
                        Text(
                            list.title,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                    HorizontalPager(platformPager, Modifier.weight(1f)) { page ->
                        val source = ordered[page]
                        val list = listing(tab, source)
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.Start) {
                            if (list.results.isEmpty() && (list.message == "加载中…" || tab == 1 && list.message.isEmpty())) {
                                LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
                            } else if (list.message.isNotEmpty() && list.message != "加载中…") {
                                Text(list.message, Modifier.padding(12.dp))
                                if (list.message != "没有结果") TextButton(
                                    onClick = { fetchPage(list, list.failedPage) },
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) { Text("重试") }
                            }
                            PullToRefreshBox(
                                isRefreshing = list.refreshing,
                                onRefresh = { if (list.loader != null) reload(list) },
                                modifier = Modifier.weight(1f)
                            ) {
                            RoomGrid(
                                cards = list.results.map {
                                    val followed = "${source.key}:${it.id}" in follows
                                    Card(it.id, it, "", followed, status = if (it.isLive) "" else "未开播")
                                },
                                onOpen = { load(source, it.room.id) },
                                state = list.grid,
                                loadingMore = list.message == "加载中…" && !list.refreshing,
                                // 长按直接关注；已经关注的打开操作菜单
                                onLongPress = {
                                    val entry = "${source.key}:${it.room.id}"
                                    if (entry in follows) menuFor = entry else {
                                        follows = followStore.toggle(entry)
                                        val name = it.room.anchor.ifEmpty { it.room.id }
                                        Toast.makeText(this@MainActivity, "已关注 $name", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onLoadMore = if (list.hasMore && list.message.isEmpty()) {
                                    { fetchPage(list, list.page + 1) }
                                } else null,
                                modifier = Modifier.fillMaxSize()
                            )
                            }
                        }
                    }
                }
            }
        }
    }
}
