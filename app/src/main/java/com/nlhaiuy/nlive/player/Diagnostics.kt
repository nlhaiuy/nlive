package com.nlhaiuy.nlive.player

import android.os.Build
import android.media.AudioManager
import android.media.AudioDeviceInfo
import android.media.AudioDeviceCallback
import android.media.AudioAttributes
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import com.nlhaiuy.nlive.log.PlayLog
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

/** 把卡顿、丢帧、下载速度和报错记进播放日志。 */
@OptIn(UnstableApi::class)
internal class Diagnostics(context: Context, private val exo: ExoPlayer, private val handler: Handler) :
    AnalyticsListener, TransferListener {

    private val bytes = AtomicLong()
    private var samples = ArrayDeque<Pair<Long, Long>>() // 时间和累计字节，每秒一个
    private var ticks = 0

    private var opened = 0L // 这次连接开始的时间
    private var played = false // 这次连接已经出过画面或声音
    private var stalledAt = 0L
    private var lastError = ""
    var decoder = ""
        private set

    // 一次观看（直到换房间或停止）的合计
    private var since = 0L
    private var stalls = 0
    private var stalledFor = 0L
    var dropped = 0
        private set

    // 详细记录：短暂停顿、实际播放进度、声音从哪里出
    private val prefs = context.getSharedPreferences("live", Context.MODE_PRIVATE)
    private val detail get() = prefs.getBoolean("detail_log", true)

    private var lastAt = 0L
    private var lastPosition = 0L
    private var wall = 0L // 这一段里连续播放的时间
    private var advanced = 0L // 这一段里播放进度走了多少
    private var lost = 0L // 正在发生的停顿累计
    private var hiccups = 0

    private val probe = object : Runnable {
        override fun run() {
            if (detail && exo.isPlaying) measure() else lastAt = 0L
            handler.postDelayed(this, 200)
        }
    }

    /** 缓冲状态不会变化的短停顿，只能从播放进度走得比时钟慢看出来。 */
    private fun measure() {
        val now = SystemClock.elapsedRealtime()
        val position = exo.currentPosition
        val step = now - lastAt
        val moved = position - lastPosition
        val fresh = lastAt == 0L || moved < 0 // 刚开始播，或换了线路进度归零
        lastAt = now
        lastPosition = position
        if (fresh) {
            wall = 0L
            advanced = 0L
            lost = 0L
            hiccups = 0
            return
        }
        wall += step
        advanced += moved
        if (step - moved > 80) {
            lost += step - moved
        } else if (lost > 0) {
            if (lost >= 150) {
                hiccups++
                PlayLog.add("短暂停顿 $lost 毫秒，${health()}")
            }
            lost = 0L
        }
        if (wall >= 30_000) {
            PlayLog.add("这 ${tenths(wall)} 秒实际播放 ${tenths(advanced)} 秒，短暂停顿 $hiccups 次")
            wall = 0L
            advanced = 0L
            hiccups = 0
        }
    }

    private val audio = context.getSystemService(AudioManager::class.java)
    private var output = ""

    private fun logOutput() {
        if (!detail) return
        val devices = if (Build.VERSION.SDK_INT >= 33) audio.getAudioDevicesForAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
        ) else audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        val bluetooth = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || Build.VERSION.SDK_INT >= 31 &&
                (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        }
        val wired = devices.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        val name = when {
            bluetooth != null -> "蓝牙（${bluetooth.productName}）"
            wired -> "有线耳机"
            else -> "手机外放"
        }
        if (name != output) {
            output = name
            PlayLog.add("声音输出：$name")
        }
    }

    private val devices = object : AudioDeviceCallback() {
        // 切换输出要一小会儿才生效
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
            handler.postDelayed(::logOutput, 500)
        }

        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
            handler.postDelayed(::logOutput, 500)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            samples.addLast(SystemClock.elapsedRealtime() to bytes.get())
            while (samples.size > 6) samples.removeFirst()
            if (exo.isPlaying && ++ticks % 30 == 0) PlayLog.add("播放中，${health()}")
            handler.postDelayed(this, 1000)
        }
    }

    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var network = ""
    private val watcher = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(net: Network, capabilities: NetworkCapabilities) {
            val name = when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "流量"
                else -> "其他网络"
            }
            if (name != network) {
                network = name
                PlayLog.add("当前网络：$name")
            }
        }

        override fun onLost(net: Network) {
            network = ""
            PlayLog.add("网络断开")
        }
    }

    init {
        exo.addAnalyticsListener(this)
        runCatching { connectivity.registerDefaultNetworkCallback(watcher) }
        handler.post(tick)
        handler.post(probe)
        audio.registerAudioDeviceCallback(devices, handler)
    }

    fun release() {
        finish()
        handler.removeCallbacks(tick)
        handler.removeCallbacks(probe)
        audio.unregisterAudioDeviceCallback(devices)
        runCatching { connectivity.unregisterNetworkCallback(watcher) }
    }

    /** 开始连一条线路。 */
    fun open(url: String, line: Int, count: Int) {
        if (since == 0L) {
            since = SystemClock.elapsedRealtime()
            output = ""
            logOutput()
        }
        opened = SystemClock.elapsedRealtime()
        played = false
        lastAt = 0L
        val path = url.substringBefore('?')
        val kind = when {
            path.endsWith(".m3u8") -> "HLS"
            path.endsWith(".flv") -> "FLV"
            else -> "其他格式"
        }
        PlayLog.add("连接线路${line + 1}/$count（$kind，${PlayLog.clean(url)}）")
    }

    /** 结束一次观看，写合计。 */
    fun finish() {
        if (since == 0L) return
        endStall()
        val seconds = (SystemClock.elapsedRealtime() - since) / 1000
        PlayLog.add("小结：观看 ${seconds / 60}分${seconds % 60}秒，卡顿 $stalls 次共 ${tenths(stalledFor)} 秒，丢帧 $dropped")
        since = 0L
        stalledAt = 0L
        lastError = ""
        stalls = 0
        stalledFor = 0L
        dropped = 0
    }

    private fun tenths(ms: Long) = "%.1f".format(ms / 1000f)

    fun speed(): String {
        val (time, total) = samples.firstOrNull() ?: return "未知"
        val elapsed = SystemClock.elapsedRealtime() - time
        if (elapsed <= 0) return "未知"
        return "%.0fKB/s".format((bytes.get() - total) * 1000f / elapsed / 1024)
    }

    private fun health() = "缓冲余量 ${tenths(exo.totalBufferedDuration)} 秒，近几秒下载 ${speed()}"

    private fun endStall() {
        if (stalledAt == 0L) return
        val length = SystemClock.elapsedRealtime() - stalledAt
        stalledAt = 0L
        stalledFor += length
        PlayLog.add("卡顿结束，停了 ${tenths(length)} 秒，${health()}")
    }

    override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
        when (state) {
            Player.STATE_BUFFERING -> if (played && exo.playWhenReady && stalledAt == 0L) {
                stalledAt = SystemClock.elapsedRealtime()
                stalls++
                PlayLog.add("卡顿开始，${health()}")
            }

            Player.STATE_READY -> if (!played) {
                played = true
                PlayLog.add("起播用时 ${tenths(SystemClock.elapsedRealtime() - opened)} 秒")
                endStall()
            } else endStall()

            Player.STATE_ENDED -> PlayLog.add("直播流结束（服务器断开或地址过期）")
            else -> Unit
        }
    }

    override fun onPlayWhenReadyChanged(eventTime: AnalyticsListener.EventTime, playWhenReady: Boolean, reason: Int) {
        val why = when (reason) {
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "（其他应用占用声音）"
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "（耳机拔出）"
            Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "（远程控制）"
            else -> ""
        }
        PlayLog.add((if (playWhenReady) "播放" else "暂停") + why)
    }

    override fun onPlayerError(eventTime: AnalyticsListener.EventTime, error: PlaybackException) {
        PlayLog.add("播放出错 ${error.errorCodeName}：${error.cause?.message ?: error.message}")
    }

    override fun onLoadError(
        eventTime: AnalyticsListener.EventTime,
        loadEventInfo: LoadEventInfo,
        mediaLoadData: MediaLoadData,
        error: IOException,
        wasCanceled: Boolean
    ) {
        val text = "下载出错：${error.javaClass.simpleName} ${error.message}"
        // 断网时同一个错误会连续报，只记第一次
        if (!wasCanceled && text != lastError) {
            lastError = text
            PlayLog.add(text)
        }
    }

    override fun onVideoDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long
    ) {
        decoder = decoderName
        PlayLog.add("视频解码器 $decoderName")
    }

    override fun onVideoInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?
    ) {
        val rate = if (format.frameRate > 0) " ${format.frameRate.toInt()}帧" else ""
        PlayLog.add("画面 ${format.width}x${format.height}$rate ${format.codecs ?: format.sampleMimeType}")
    }

    override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
        dropped += droppedFrames
        if (droppedFrames >= if (detail) 3 else 10) PlayLog.add("丢帧 $droppedFrames（${tenths(elapsedMs)} 秒内）")
    }

    override fun onAudioUnderrun(
        eventTime: AnalyticsListener.EventTime,
        bufferSize: Int,
        bufferSizeMs: Long,
        elapsedSinceLastFeedMs: Long
    ) {
        PlayLog.add("声音供应不上（断续）")
    }

    override fun onAudioSinkError(eventTime: AnalyticsListener.EventTime, audioSinkError: Exception) {
        PlayLog.add("声音输出出错：${audioSinkError.message}")
    }

    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        bytes.addAndGet(bytesTransferred.toLong())
    }
}
