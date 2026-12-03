package com.castrolabs.kbplaybook.narration

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import com.castrolabs.kbplaybook.core.audio.PcmConvert
import com.castrolabs.kbplaybook.core.audio.PcmRingBuffer
import java.nio.ByteBuffer

/**
 * Deriva una copia del PCM que se reproduce hacia [ring] para los visualizadores. Es el audio real de la
 * app (voz sintetizada o audiolibro), sin micrófono ni captura de pantalla. Se puede pausar con [enabled]
 * para no gastar batería cuando el visualizador no está visible.
 */
@OptIn(UnstableApi::class)
class AudioTap(private val ring: PcmRingBuffer) : TeeAudioProcessor.AudioBufferSink {
    @Volatile var enabled: Boolean = false
    private var rate = 44_100
    private var channels = 1
    private var encoding = C.ENCODING_PCM_16BIT
    private val scratch = FloatArray(4096)

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        rate = sampleRateHz; channels = channelCount.coerceAtLeast(1); this.encoding = encoding
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!enabled || encoding != C.ENCODING_PCM_16BIT) return
        val frames = PcmConvert.int16ToMono(buffer, channels, scratch)
        if (frames > 0) ring.write(scratch, frames, rate)
    }

    fun newPlayer(context: Context): ExoPlayer = ExoPlayer.Builder(context, TapRenderersFactory(context, this)).build()

    private class TapRenderersFactory(context: Context, private val tap: AudioTap) : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf(TeeAudioProcessor(tap)))
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .build()
    }
}
