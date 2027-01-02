package com.nlhaiuy.nlive.player

import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.nlhaiuy.nlive.log.PlayLog
import java.nio.ByteBuffer

/** 默认的渲染器，只把声音换成会丢掉“无声数据包”的那一个。 */
@OptIn(UnstableApi::class)
class LiveRenderers(context: Context) : DefaultRenderersFactory(context) {
    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>
    ) {
        out.add(
            LiveAudioRenderer(
                context, codecAdapterFactory, mediaCodecSelector, enableDecoderFallback,
                eventHandler, eventListener, audioSink
            )
        )
    }
}

/**
 * 有些直播流（见于斗鱼）在声音里夹带附加数据：一个 AAC 包里只有填充元素，没有任何声道，
 * 时间和下一帧相同。手机解码器仍会为它输出一帧空白，声音越积越多，播放器每隔几秒重新对时，
 * 画面和声音跟着顿一下。这种包不送进解码器。
 */
@OptIn(UnstableApi::class)
private class LiveAudioRenderer(
    context: Context,
    codecs: MediaCodecAdapter.Factory,
    selector: MediaCodecSelector,
    fallback: Boolean,
    handler: Handler,
    listener: AudioRendererEventListener,
    sink: AudioSink
) : MediaCodecAudioRenderer(context, codecs, selector, fallback, handler, listener, sink) {
    private var aac = false
    private var reported = false

    override fun onInputFormatChanged(formatHolder: FormatHolder): DecoderReuseEvaluation? {
        aac = formatHolder.format?.sampleMimeType == MimeTypes.AUDIO_AAC
        reported = false
        return super.onInputFormatChanged(formatHolder)
    }

    override fun shouldDiscardDecoderInputBuffer(buffer: DecoderInputBuffer): Boolean {
        val data = buffer.data
        if (aac && data != null && !buffer.isEncrypted && isDataOnly(data, data.position())) {
            if (!reported) {
                reported = true
                PlayLog.add("声音里夹带不含声音的数据包，已忽略")
            }
            buffer.clear()
            return true
        }
        return super.shouldDiscardDecoderInputBuffer(buffer)
    }
}

/** 这个 AAC 包是否只由一个填充元素和结束标记组成。 */
private fun isDataOnly(data: ByteBuffer, size: Int): Boolean {
    fun bits(from: Int, count: Int): Int {
        var value = 0
        for (i in from until from + count) value = value shl 1 or (data.get(i / 8).toInt() shr (7 - i % 8) and 1)
        return value
    }
    // 元素类型占 3 位：6 是填充，7 是结束；长度占 4 位，取 15 时再加 8 位
    if (size < 2 || bits(0, 3) != 6) return false
    var length = bits(3, 4)
    var start = 7
    if (length == 15) {
        length += bits(7, 8) - 1
        start = 15
    }
    val end = start + length * 8
    return end + 3 <= size * 8 && size * 8 - end - 3 < 8 && bits(end, 3) == 7
}
