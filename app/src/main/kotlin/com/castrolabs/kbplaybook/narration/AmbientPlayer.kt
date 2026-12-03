package com.castrolabs.kbplaybook.narration

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.media3.common.Player
import com.castrolabs.kbplaybook.core.audio.AmbientGenerator
import com.castrolabs.kbplaybook.core.audio.AmbientKind

/**
 * Sonido ambiental de fondo (§17) con volumen propio. Suena solo mientras la narración suena
 * (así respeta llamadas, auriculares desconectados y el temporizador sin lógica extra), con fundidos de 400 ms.
 * Hilo propio con AudioTrack en modo streaming; el generador es continuo, sin bucles.
 */
class AmbientPlayer(player: Player) {
    @Volatile private var kind: AmbientKind? = null
    @Volatile private var volume = 0.3f
    @Volatile private var narrationPlaying = player.isPlaying
    private var thread: Thread? = null
    private val lock = Object()

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { narrationPlaying = isPlaying; sync() }
        })
    }

    /** null = desactivado (predeterminado). */
    fun set(kind: AmbientKind?, volume: Float) {
        val changed = kind != this.kind
        this.volume = volume.coerceIn(0f, 1f)
        if (changed) { stopThread(); this.kind = kind }
        sync()
    }

    private fun sync() {
        val want = kind != null && narrationPlaying
        synchronized(lock) {
            if (want && thread == null) thread = Thread({ run(kind ?: return@Thread) }, "kb-ambient").apply { priority = Thread.NORM_PRIORITY; start() }
        }
    }

    private fun stopThread() {
        val t = synchronized(lock) { thread.also { thread = null } } ?: return
        t.interrupt(); runCatching { t.join(800) }
    }

    private fun run(k: AmbientKind) {
        val rate = 22_050
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build())
            .setBufferSizeInBytes(maxOf(minBuf, rate / 5 * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        val gen = AmbientGenerator(k, rate, System.nanoTime())
        val block = FloatArray(rate / 50) // 20 ms
        var level = 0f
        val step = 1f / (rate * 0.4f) // fundido de 400 ms
        try {
            track.play()
            while (true) {
                val active = !Thread.currentThread().isInterrupted && narrationPlaying && kind == k
                val target = if (active) volume else 0f
                gen.fill(block)
                for (i in block.indices) {
                    level += (target - level).coerceIn(-step, step)
                    block[i] *= level
                }
                track.write(block, 0, block.size, AudioTrack.WRITE_BLOCKING)
                if (!active && level <= 0f) break
            }
        } catch (_: Exception) {
        } finally {
            runCatching { track.stop() }; track.release()
            synchronized(lock) { if (thread === Thread.currentThread()) thread = null }
            // Si mientras se apagaba la narración volvió a sonar, se reinicia.
            sync()
        }
    }

    fun release() { kind = null; stopThread() }
}
