package com.nlhaiuy.nlive.player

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
    }

    fun release() {
        finish()
        handler.removeCallbacks(tick)
        runCatching { connectivity.unregisterNetworkCallback(watcher) }
    }

    /** 开始连一条线路。 */
    fun open(url: String, line: Int, count: Int) {
        if (since == 0L) since = SystemClock.elapsedRealtime()
        opened = SystemClock.elapsedRealtime()
        played = false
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
        if (droppedFrames >= 10) PlayLog.add("丢帧 $droppedFrames（${tenths(elapsedMs)} 秒内）")
    }

    override fun onAudioUnderrun(
        eventTime: AnalyticsListener.EventTime,
        bufferSize: Int,
        bufferSizeMs: Long,
        elapsedSinceLastFeedMs: Long
    ) {
        PlayLog.add("声音供应不上（断续）")
    }

    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        bytes.addAndGet(bytesTransferred.toLong())
    }
}
