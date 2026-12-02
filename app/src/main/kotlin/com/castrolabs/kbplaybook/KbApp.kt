package com.castrolabs.kbplaybook

import android.app.Application
import com.castrolabs.kbplaybook.engine.cache.AudioSegmentCache
import com.castrolabs.kbplaybook.engine.voicepack.VoicePackInstaller
import com.castrolabs.kbplaybook.narration.PositionStore
import java.io.File

/** Contenedor de dependencias de la app (sin framework de inyección en esta etapa). */
class KbApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}

class AppGraph(app: Application) {
    val voiceInstaller = VoicePackInstaller(
        voicesRoot = File(app.filesDir, "voices"),
        downloadsDir = File(app.cacheDir, "voice-downloads"),
    )
    val audioCache = AudioSegmentCache(File(app.filesDir, "audio-cache"), maxBytes = DEFAULT_CACHE_BYTES)
    val positions = PositionStore(app)

    companion object {
        const val DEFAULT_CACHE_BYTES = 1024L * 1024 * 1024 // 1 GiB, configurable en Ajustes (fase 4)
    }
}
