package com.castrolabs.kbplaybook.extras

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Codifica una secuencia de WAV mono de 16 bits (los segmentos de la caché, todos de la misma voz y frecuencia)
 * a un M4A AAC-LC con el codificador del sistema (MediaCodec): sin dependencias ni licencias adicionales.
 */
class AacExporter(private val bitrate: Int) {

    /** Lee frecuencia y posición de datos de un WAV PCM 16 bits mono. */
    data class Wav(val sampleRate: Int, val dataOffset: Long, val dataBytes: Long)

    fun readWav(f: File): Wav {
        RandomAccessFile(f, "r").use { r ->
            val h = ByteArray(12); r.readFully(h)
            require(String(h, 0, 4) == "RIFF" && String(h, 8, 4) == "WAVE") { "no es WAV" }
            var rate = 0; var bits = 0; var channels = 0
            while (r.filePointer + 8 <= r.length()) {
                val idb = ByteArray(4); r.readFully(idb)
                val size = Integer.reverseBytes(r.readInt()).toLong() and 0xFFFFFFFFL
                when (String(idb)) {
                    "fmt " -> {
                        val fmt = ByteArray(size.toInt()); r.readFully(fmt)
                        val b = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                        channels = b.getShort(2).toInt(); rate = b.getInt(4); bits = b.getShort(14).toInt()
                    }
                    "data" -> {
                        require(channels == 1 && bits == 16) { "formato no soportado ($channels canales, $bits bits)" }
                        return Wav(rate, r.filePointer, minOf(size, r.length() - r.filePointer))
                    }
                    else -> r.seek(r.filePointer + size + (size and 1))
                }
            }
        }
        error("WAV sin datos")
    }

    /**
     * Codifica [inputs] en orden en [out]. [onFile] informa el avance; [cancelled] permite cortar.
     * @return duración total en ms.
     */
    fun encode(inputs: List<File>, out: File, onFile: (Int) -> Unit = {}, cancelled: () -> Boolean = { false }): Long {
        require(inputs.isNotEmpty())
        val rate = readWav(inputs.first()).sampleRate
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        var muxing = false
        var samples = 0L
        val info = MediaCodec.BufferInfo()
        try {
            fun drain(eos: Boolean) {
                while (true) {
                    val idx = codec.dequeueOutputBuffer(info, if (eos) 10_000 else 0)
                    when {
                        idx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!eos) return
                        idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = muxer.addTrack(codec.outputFormat); muxer.start(); muxing = true }
                        idx >= 0 -> {
                            val buf = codec.getOutputBuffer(idx)!!
                            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                            if (info.size > 0 && muxing) { buf.position(info.offset); buf.limit(info.offset + info.size); muxer.writeSampleData(track, buf, info) }
                            codec.releaseOutputBuffer(idx, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                        }
                    }
                }
            }
            val chunk = ByteArray(8192)
            for ((i, f) in inputs.withIndex()) {
                if (cancelled()) throw InterruptedException("cancelado")
                val w = readWav(f)
                require(w.sampleRate == rate) { "los segmentos tienen frecuencias distintas" }
                RandomAccessFile(f, "r").use { r ->
                    r.seek(w.dataOffset)
                    var left = w.dataBytes
                    while (left > 0) {
                        val n = r.read(chunk, 0, minOf(chunk.size.toLong(), left).toInt())
                        if (n <= 0) break
                        left -= n
                        var off = 0
                        while (off < n) {
                            val inIdx = codec.dequeueInputBuffer(10_000)
                            if (inIdx < 0) { drain(false); continue }
                            val ib = codec.getInputBuffer(inIdx)!!
                            ib.clear()
                            val m = minOf(ib.remaining(), n - off) and 1.inv()
                            ib.put(chunk, off, m)
                            codec.queueInputBuffer(inIdx, 0, m, samples * 1_000_000L / rate, 0)
                            samples += m / 2; off += m
                            drain(false)
                        }
                    }
                }
                onFile(i + 1)
            }
            var eosIdx: Int
            do { eosIdx = codec.dequeueInputBuffer(10_000) } while (eosIdx < 0)
            codec.queueInputBuffer(eosIdx, 0, 0, samples * 1_000_000L / rate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            drain(true)
        } finally {
            runCatching { codec.stop() }; codec.release()
            runCatching { if (muxing) muxer.stop() }; muxer.release()
        }
        return samples * 1000L / rate
    }
}
