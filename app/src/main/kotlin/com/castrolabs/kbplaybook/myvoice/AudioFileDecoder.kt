package com.castrolabs.kbplaybook.myvoice

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.castrolabs.kbplaybook.core.audio.DecodedAudio
import com.castrolabs.kbplaybook.core.audio.UnsupportedAudioException
import com.castrolabs.kbplaybook.core.audio.VoiceSampleImport
import com.castrolabs.kbplaybook.core.audio.WavReader
import java.nio.ByteOrder

/**
 * Decodifica una grabación elegida por el usuario a PCM mono. Los WAV (incluidos 24 bits y coma flotante, típicos de
 * un micrófono de estudio) se leen con [WavReader]; MP3, M4A/AAC, FLAC, OGG y Opus, con los decodificadores del
 * propio Android. Se lee como máximo [VoiceSampleImport.MAX_SOURCE_SECONDS].
 */
object AudioFileDecoder {

    fun decode(ctx: Context, uri: Uri): DecodedAudio {
        val head = ByteArray(12)
        val n = ctx.contentResolver.openInputStream(uri)?.use { it.read(head) } ?: throw UnsupportedAudioException("No se pudo abrir")
        if (n == 12 && WavReader.isWav(head)) {
            // Si el WAV usa una codificación rara (por ejemplo ADPCM), se intenta igual con Android.
            runCatching { return ctx.contentResolver.openInputStream(uri)!!.use { WavReader.read(it) } }
        }
        val ex = MediaExtractor()
        try {
            ex.setDataSource(ctx, uri, null)
            return decodeWith(ex)
        } catch (e: UnsupportedAudioException) {
            throw e
        } catch (e: Exception) {
            throw UnsupportedAudioException(e.message ?: "Formato no admitido")
        } finally {
            ex.release()
        }
    }

    fun decodeWith(ex: MediaExtractor, maxSeconds: Int = VoiceSampleImport.MAX_SOURCE_SECONDS): DecodedAudio {
        val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }
            ?: throw UnsupportedAudioException("El archivo no tiene audio")
        ex.selectTrack(track)
        val inFormat = ex.getTrackFormat(track)
        val mime = inFormat.getString(MediaFormat.KEY_MIME)!!
        val codec = runCatching { MediaCodec.createDecoderByType(mime) }.getOrElse { throw UnsupportedAudioException("Formato $mime no admitido") }
        var rate = inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var encoding = AudioFormat.ENCODING_PCM_16BIT
        var out = FloatArray(0)
        var count = 0
        var limit = rate * maxSeconds
        var truncated = false
        try {
            codec.configure(inFormat, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val size = ex.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, size, ex.sampleTime, 0); ex.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = f.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        limit = rate * maxSeconds
                    }
                    o >= 0 -> {
                        val buf = codec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN)
                        buf.position(info.offset); buf.limit(info.offset + info.size)
                        val frames = when (encoding) {
                            AudioFormat.ENCODING_PCM_FLOAT -> info.size / 4 / channels
                            AudioFormat.ENCODING_PCM_8BIT -> info.size / channels
                            else -> info.size / 2 / channels
                        }
                        if (count + frames > out.size) out = out.copyOf(maxOf(out.size * 2, count + frames, rate * 4).coerceAtMost(maxOf(limit, count + frames)))
                        for (f in 0 until frames) {
                            var s = 0f
                            for (c in 0 until channels) s += when (encoding) {
                                AudioFormat.ENCODING_PCM_FLOAT -> buf.float
                                AudioFormat.ENCODING_PCM_8BIT -> ((buf.get().toInt() and 0xFF) - 128) / 128f
                                else -> buf.short / 32768f
                            }
                            if (count < limit) out[count++] = s / channels
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (count >= limit) { truncated = true; outputDone = true }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
        }
        if (count == 0) throw UnsupportedAudioException("El archivo no tiene audio")
        return DecodedAudio(out.copyOf(count), rate, channels, truncated)
    }
}
