package com.castrolabs.kbplaybook.myvoice

import android.Manifest
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.sqrt

/**
 * Graba del micrófono en PCM mono de 16 bits a [MyVoiceStore.SAMPLE_RATE] y devuelve muestras en -1..1.
 * La grabación queda en memoria hasta que el usuario decide guardarla o descartarla.
 */
class MicRecorder(private val maxSeconds: Int = 20) {
    @Volatile private var stopRequested = false

    fun stop() { stopRequested = true }

    /**
     * Graba hasta [stop], hasta [maxSeconds] o hasta que se cancele la corrutina.
     * [onLevel] recibe el tiempo transcurrido y el nivel RMS (0..1) unas 10 veces por segundo.
     */
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    suspend fun record(onLevel: (elapsedMs: Long, rms: Float) -> Unit): FloatArray = withContext(Dispatchers.IO) {
        stopRequested = false
        val sr = MyVoiceStore.SAMPLE_RATE
        val minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(minBuf > 0) { "El micrófono no admite $sr Hz" }
        // VOICE_RECOGNITION evita el control automático de ganancia y la supresión de ruido agresiva del modo llamada.
        val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, sr / 5))
        check(rec.state == AudioRecord.STATE_INITIALIZED) { "No se pudo abrir el micrófono" }
        val total = ShortArray(sr * maxSeconds)
        var n = 0
        try {
            rec.startRecording()
            val chunk = ShortArray(sr / 10)
            while (n < total.size && !stopRequested && coroutineContext.isActive) {
                val read = rec.read(chunk, 0, minOf(chunk.size, total.size - n))
                if (read < 0) error("Error del micrófono ($read)")
                System.arraycopy(chunk, 0, total, n, read)
                n += read
                var sum = 0.0
                for (i in 0 until read) { val s = chunk[i] / 32768.0; sum += s * s }
                onLevel(n * 1000L / sr, if (read > 0) sqrt(sum / read).toFloat() else 0f)
            }
        } finally {
            runCatching { rec.stop() }
            rec.release()
        }
        FloatArray(n) { total[it] / 32768f }
    }
}
