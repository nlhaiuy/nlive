package com.nlhaiuy.nlive.player

import android.content.Context
import android.os.Handler
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import com.nlhaiuy.nlive.log.PlayLog
import com.nlhaiuy.nlive.platform.Stream

class PlayStats(
    val size: String,
    val fps: Int,
    val video: String,
    val audio: String,
    val speed: String,
    val buffered: Float,
    val dropped: Int,
    val decoder: String,
    val format: String,
    val host: String
)

/** 播放一组线路，当前线路出错时自动换下一条。 */
@OptIn(UnstableApi::class)
class LivePlayer(context: Context, private val onGiveUp: () -> Unit) {
    private val http = DefaultHttpDataSource.Factory()
    val exo = ExoPlayer.Builder(context, LiveRenderers(context))
        .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(http))
        // 来电和其他应用出声时让出音频；拔掉耳机时暂停，避免突然外放
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply { setWakeMode(C.WAKE_MODE_NETWORK) }

    // 让耳机、蓝牙和车机上的播放暂停键起作用
    private val session = MediaSession.Builder(context, exo).setId("live-${System.nanoTime()}").build()

    private var lines = emptyList<Stream>()
    private var index = 0
    private var held = false // 已停止接收数据，取到新地址也先不连

    val lineCount: Int get() = lines.size
    val currentUrl: String? get() = lines.getOrNull(index)?.url
    var onLine: (Int) -> Unit = {}
    var onRefetch: () -> Unit = {} // 重新取直播地址
    private var stale = false // 暂停或停止过

    private val recovery = Recovery()
    private var readyAt = 0L // 当前这次开始正常播放的时间，0 表示还没播起来
    private val handler = Handler(exo.applicationLooper)
    private val stalled = Runnable {
        if (exo.playWhenReady) {
            PlayLog.add("缓冲超过 ${STALL / 1000} 秒，换线或重连")
            recover()
        }
    }

    private val diagnostics = Diagnostics(context, exo, handler)

    init {
        http.setTransferListener(diagnostics)
    }

    /** 播放页显示的实时信息。 */
    fun stats(): PlayStats {
        val video = exo.videoFormat
        val audio = exo.audioFormat
        val url = currentUrl?.let(android.net.Uri::parse)
        val path = url?.path.orEmpty()
        return PlayStats(
            size = exo.videoSize.let { if (it.width > 0) "${it.width}×${it.height}" else "" },
            fps = video?.frameRate?.takeIf { it > 0 }?.toInt() ?: 0,
            video = video?.codecs ?: video?.sampleMimeType?.substringAfter('/').orEmpty(),
            audio = audio?.let { "${it.sampleRate / 1000}kHz ${it.channelCount}声道" }.orEmpty(),
            speed = diagnostics.speed(),
            buffered = exo.totalBufferedDuration / 1000f,
            dropped = diagnostics.dropped,
            decoder = diagnostics.decoder,
            format = when {
                path.endsWith(".m3u8") -> "HLS"
                path.endsWith(".flv") -> "FLV"
                else -> ""
            },
            host = url?.host.orEmpty()
        )
    }

    fun select(line: Int) {
        if (line !in lines.indices) return
        index = line
        recovery.reset()
        start()
    }

    init {
        exo.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) {
                    stale = true
                } else if (stale) {
                    resume() // 耳机按钮等直接让播放器继续的，也走重新取地址
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                handler.removeCallbacks(stalled)
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    exo.seekToDefaultPosition()
                    exo.prepare()
                } else recover()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                handler.removeCallbacks(stalled)
                when (playbackState) {
                    Player.STATE_READY -> if (readyAt == 0L) readyAt = SystemClock.elapsedRealtime()
                    Player.STATE_BUFFERING -> handler.postDelayed(stalled, STALL)
                    // 直播不该播完，多半是地址过期或连接被掐断
                    Player.STATE_ENDED -> recover()
                    else -> Unit
                }
            }
        })
    }

    private fun recover() {
        if (lines.isEmpty()) return
        val stable = readyAt != 0L && SystemClock.elapsedRealtime() - readyAt >= STABLE
        val next = recovery.next(index, lines.size, stable)
        if (next == null) {
            PlayLog.add("所有线路都失败，重新取地址")
            exo.stop()
            onGiveUp()
        } else {
            index = next
            start(exo.playWhenReady) // 暂停时断开，重连后保持暂停
        }
    }

    fun play(newLines: List<Stream>) {
        lines = newLines
        index = 0
        recovery.reset()
        start()
    }

    private fun start(playWhenReady: Boolean = true) {
        handler.removeCallbacks(stalled)
        readyAt = 0L
        val line = lines.getOrNull(index) ?: return
        http.setDefaultRequestProperties(line.headers)
        stale = false
        if (!held) diagnostics.open(line.url, index, lines.size)
        exo.setMediaItem(MediaItem.fromUri(line.url))
        if (!held) {
            exo.prepare()
            exo.playWhenReady = playWhenReady
            // 缓冲中换线时状态没有变化，不会触发回调，这里要重新计时，否则新线路连不上就一直转圈
            if (exo.playbackState == Player.STATE_BUFFERING) {
                handler.removeCallbacks(stalled)
                handler.postDelayed(stalled, STALL)
            }
        }
        onLine(index)
    }

    fun release() {
        handler.removeCallbacks(stalled)
        diagnostics.release()
        session.release()
        exo.release()
    }

    /** 离开播放页时停止并清空线路。 */
    fun stop() {
        diagnostics.finish()
        lines = emptyList()
        held = false
        stale = false
        handler.removeCallbacks(stalled)
        exo.stop()
        exo.clearMediaItems()
    }

    /** 停止播放并断开连接。只暂停的话直播流还会继续下载。 */
    fun halt() {
        if (lines.isNotEmpty() && !held) PlayLog.add("停止接收数据（后台停止或离开应用）")
        diagnostics.finish()
        held = true
        stale = true
        handler.removeCallbacks(stalled)
        exo.playWhenReady = false
        exo.stop()
    }

    /** 接着播。直播地址断开后常常只能再放出一小段，所以重新取一次。 */
    fun resume() {
        held = false
        stale = false
        // 可能是从播放器回调里进来的，等这次回调走完再取
        handler.post(onRefetch)
    }

    private companion object {
        const val STALL = 15_000L // 连续缓冲这么久就换线
        const val STABLE = 20_000L // 播够这么久才算这条线路没问题
    }
}
