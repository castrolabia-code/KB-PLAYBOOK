package com.castrolabs.kbplaybook.myvoice

import com.castrolabs.kbplaybook.core.audio.VoiceSampleReport
import com.castrolabs.kbplaybook.engine.cache.WavWriter
import com.castrolabs.kbplaybook.engine.voicepack.NeuralVoice
import com.castrolabs.kbplaybook.engine.voicepack.VoiceGender
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Properties

/** Datos del perfil de voz guardado (sin la grabación). */
data class MyVoiceProfile(
    val consentAtMs: Long,
    val createdAtMs: Long,
    val fingerprint: String,
    val speechSeconds: Double,
    val snrDb: Double,
)

/**
 * Perfil de KB My Voice: una grabación de referencia y sus datos, en el almacenamiento privado de la app.
 * La grabación nunca sale del teléfono (no se sube, no entra en los respaldos: ver BackupManager) y
 * [delete] la borra junto con el perfil.
 */
class MyVoiceStore(private val dir: File) {
    val referenceFile: File get() = File(dir, "reference.wav")
    private val metaFile: File get() = File(dir, "profile.properties")

    @Volatile private var cached: Pair<Long, MyVoiceProfile?>? = null

    /** Perfil guardado; se relee solo si cambió el archivo (se consulta a menudo al resolver voces). */
    fun profile(): MyVoiceProfile? {
        val stamp = if (metaFile.isFile && referenceFile.isFile) metaFile.lastModified() xor referenceFile.length() else -1L
        cached?.let { (s, p) -> if (s == stamp) return p }
        return readProfile().also { cached = stamp to it }
    }

    private fun readProfile(): MyVoiceProfile? {
        if (!referenceFile.isFile || !metaFile.isFile) return null
        val p = Properties().apply { metaFile.inputStream().use(::load) }
        return runCatching {
            MyVoiceProfile(
                consentAtMs = p.getProperty("consentAt").toLong(),
                createdAtMs = p.getProperty("createdAt").toLong(),
                fingerprint = p.getProperty("fingerprint"),
                speechSeconds = p.getProperty("speechSeconds").toDouble(),
                snrDb = p.getProperty("snrDb").toDouble(),
            )
        }.getOrNull()
    }

    /**
     * Guarda la grabación (solo si pasó la revisión y hubo consentimiento explícito). Se conservan exactamente
     * [REFERENCE_SECONDS]: el codificador de voz del modelo se exportó para esa longitud (D-030).
     */
    fun save(samples: FloatArray, sampleRate: Int, report: VoiceSampleReport, consentAtMs: Long, nowMs: Long): MyVoiceProfile {
        require(report.ok) { "La grabación no pasó la revisión: ${report.issues}" }
        require(consentAtMs > 0) { "Falta el consentimiento" }
        require(sampleRate == SAMPLE_RATE) { "La grabación debe ser de $SAMPLE_RATE Hz" }
        require(samples.size >= SAMPLE_RATE * REFERENCE_SECONDS) { "La grabación debe durar al menos $REFERENCE_SECONDS s" }
        dir.mkdirs()
        val kept = samples.copyOf(SAMPLE_RATE * REFERENCE_SECONDS)
        val tmp = File(dir, "reference.wav.tmp")
        WavWriter.writeMono16(tmp, kept, sampleRate)
        val profile = MyVoiceProfile(consentAtMs, nowMs, fingerprint(kept), report.speechSeconds, report.snrDb)
        val metaTmp = File(dir, "profile.properties.tmp")
        Properties().apply {
            setProperty("consentAt", profile.consentAtMs.toString())
            setProperty("createdAt", profile.createdAtMs.toString())
            setProperty("fingerprint", profile.fingerprint)
            setProperty("speechSeconds", profile.speechSeconds.toString())
            setProperty("snrDb", profile.snrDb.toString())
        }.let { props -> metaTmp.outputStream().use { props.store(it, "KB My Voice") } }
        check(tmp.renameTo(referenceFile) || (referenceFile.delete() && tmp.renameTo(referenceFile))) { "No se pudo guardar la grabación" }
        check(metaTmp.renameTo(metaFile) || (metaFile.delete() && metaTmp.renameTo(metaFile))) { "No se pudo guardar el perfil" }
        cached = null
        return profile
    }

    /** Borra la grabación y el perfil. Devuelve verdadero si no queda nada. */
    fun delete(): Boolean {
        dir.listFiles()?.forEach { it.delete() }
        cached = null
        return !referenceFile.exists() && !metaFile.exists()
    }

    /** Voz seleccionable si hay perfil. El paquete del modelo se verifica aparte. */
    fun voice(): NeuralVoice? = profile()?.let { p ->
        NeuralVoice(
            id = VOICE_ID, packId = PACK_ID, displayName = "Mi voz", languageTag = "es", accentLabel = "Tu voz",
            gender = VoiceGender.UNSPECIFIED, referenceAudio = referenceFile.absolutePath, referenceFingerprint = p.fingerprint,
        )
    }

    companion object {
        const val VOICE_ID = "myvoice"
        const val PACK_ID = "kb-myvoice-es"
        const val REFERENCE_SECONDS = 10
        const val SAMPLE_RATE = 24_000

        fun fingerprint(samples: FloatArray): String {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) {
                buf.putFloat(s)
                if (!buf.hasRemaining()) { md.update(buf.array()); buf.clear() }
            }
            md.update(buf.array(), 0, buf.position())
            return md.digest().take(8).joinToString("") { "%02x".format(it) }
        }
    }
}
