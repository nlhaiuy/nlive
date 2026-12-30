package com.nlhaiuy.nlive.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.nlhaiuy.nlive.platform.Stream

/** 播放一组线路，当前线路出错时自动换下一条。 */
@OptIn(UnstableApi::class)
class LivePlayer(context: Context, onAllFailed: () -> Unit) {
    private val http = DefaultHttpDataSource.Factory()
    val exo = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(http))
        .build()
        .apply { setWakeMode(androidx.media3.common.C.WAKE_MODE_NETWORK) }

    private var lines = emptyList<Stream>()
    private var index = 0

    val lineCount: Int get() = lines.size
    val currentUrl: String? get() = lines.getOrNull(index)?.url
    var onLine: (Int) -> Unit = {}

    fun select(line: Int) {
        if (line !in lines.indices) return
        index = line
        start()
    }

    init {
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (++index < lines.size) start() else onAllFailed()
            }
        })
    }

    fun play(newLines: List<Stream>) {
        lines = newLines
        index = 0
        start()
    }

    private fun start() {
        val line = lines.getOrNull(index) ?: return
        http.setDefaultRequestProperties(line.headers)
        exo.setMediaItem(MediaItem.fromUri(line.url))
        exo.prepare()
        exo.playWhenReady = true
        onLine(index)
    }

    /** 离开播放页时停止并清空线路。 */
    fun stop() {
        lines = emptyList()
        exo.stop()
        exo.clearMediaItems()
    }

    /** 后台听声时不解码画面，节省流量和电量。 */
    fun audioOnly(enabled: Boolean) {
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO, enabled)
            .build()
    }

    /** 回到前台时追到最新画面。 */
    fun resume() {
        if (lines.isEmpty()) return
        exo.seekToDefaultPosition()
        exo.prepare()
        exo.play()
    }
}
