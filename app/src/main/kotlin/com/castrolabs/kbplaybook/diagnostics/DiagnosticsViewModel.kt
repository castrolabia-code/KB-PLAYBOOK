package com.castrolabs.kbplaybook.diagnostics

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.castrolabs.kbplaybook.core.model.VoiceDescriptor
import com.castrolabs.kbplaybook.engine.text.NarrationPlanner
import com.castrolabs.kbplaybook.engine.text.RawChapter
import com.castrolabs.kbplaybook.engine.tts.AndroidSystemTtsEngine
import com.castrolabs.kbplaybook.engine.tts.InstalledTtsEngine
import com.castrolabs.kbplaybook.engine.tts.NarrationEvent
import com.castrolabs.kbplaybook.engine.tts.SpeakRequest
import com.castrolabs.kbplaybook.engine.tts.SynthesisParams
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface EngineStatus {
    data object Initializing : EngineStatus
    data object Ready : EngineStatus
    data class Error(val message: String) : EngineStatus
}

sealed interface NarrationStatus {
    data object Idle : NarrationStatus
    data class Speaking(val index: Int) : NarrationStatus
    data object Finished : NarrationStatus
    data class Error(val index: Int, val code: Int) : NarrationStatus
}

data class DiagnosticsState(
    val engineStatus: EngineStatus = EngineStatus.Initializing,
    val engines: List<InstalledTtsEngine> = emptyList(),
    val selectedEngine: String? = null,
    val voices: List<VoiceDescriptor> = emptyList(),
    val selectedVoiceId: String? = null,
    val showAllLanguages: Boolean = false,
    val text: String = "",
    val segments: List<String> = emptyList(),
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val narration: NarrationStatus = NarrationStatus.Idle,
)

class DiagnosticsViewModel(app: Application) : AndroidViewModel(app) {

    private val planner = NarrationPlanner()
    private val _state = MutableStateFlow(DiagnosticsState())
    val state: StateFlow<DiagnosticsState> = _state.asStateFlow()

    private var engine: AndroidSystemTtsEngine? = null
    private var eventsJob: Job? = null

    fun start(sampleText: String) {
        if (engine != null) return
        updateText(sampleText)
        connect(null)
    }

    fun selectEngine(packageName: String) {
        if (packageName == _state.value.selectedEngine) return
        connect(packageName)
    }

    private fun connect(packageName: String?) {
        stop()
        eventsJob?.cancel()
        engine?.shutdown()
        _state.update { it.copy(engineStatus = EngineStatus.Initializing, voices = emptyList(), selectedVoiceId = null) }
        val newEngine = AndroidSystemTtsEngine(getApplication(), packageName)
        engine = newEngine
        viewModelScope.launch {
            val result = newEngine.initialize()
            if (result.isFailure) {
                _state.update { it.copy(engineStatus = EngineStatus.Error(result.exceptionOrNull()?.message ?: "?")) }
                return@launch
            }
            val engines = newEngine.installedEngines()
            val voices = newEngine.voices()
            val preferred = voices.firstOrNull { !it.requiresNetwork && it.languageTag.startsWith("es") }
            preferred?.let { newEngine.selectVoice(it) }
            _state.update {
                it.copy(
                    engineStatus = EngineStatus.Ready,
                    engines = engines,
                    selectedEngine = packageName ?: engines.firstOrNull()?.packageName,
                    voices = voices,
                    selectedVoiceId = preferred?.id,
                )
            }
        }
        eventsJob = viewModelScope.launch {
            newEngine.events.collect(::onEvent)
        }
    }

    private fun onEvent(event: NarrationEvent) {
        val index = event.utteranceId.removePrefix(UTTERANCE_PREFIX).toIntOrNull() ?: return
        val total = _state.value.segments.size
        _state.update {
            it.copy(
                narration = when (event) {
                    is NarrationEvent.Started -> NarrationStatus.Speaking(index)
                    is NarrationEvent.Done -> if (index == total - 1) NarrationStatus.Finished else it.narration
                    is NarrationEvent.Stopped -> NarrationStatus.Idle
                    is NarrationEvent.Failed -> NarrationStatus.Error(index, event.errorCode)
                },
            )
        }
    }

    fun selectVoice(voice: VoiceDescriptor) {
        if (engine?.selectVoice(voice) == true) _state.update { it.copy(selectedVoiceId = voice.id) }
    }

    fun setShowAllLanguages(show: Boolean) = _state.update { it.copy(showAllLanguages = show) }

    fun updateText(text: String) {
        val segments = planner.prepare(listOf(RawChapter("Prueba", text)))
            .flatMap { chapter -> chapter.segments.map { it.text } }
        _state.update { it.copy(text = text, segments = segments, narration = NarrationStatus.Idle) }
    }

    fun setSpeechRate(rate: Float) = _state.update { it.copy(speechRate = rate) }

    fun setPitch(pitch: Float) = _state.update { it.copy(pitch = pitch) }

    fun narrate() {
        val s = _state.value
        val e = engine ?: return
        if (s.segments.isEmpty()) return
        val requests = s.segments.mapIndexed { i, text -> SpeakRequest("$UTTERANCE_PREFIX$i", text) }
        e.speak(requests, SynthesisParams(speechRate = s.speechRate, pitch = s.pitch), flush = true)
    }

    fun stop() {
        engine?.stop()
        _state.update { it.copy(narration = NarrationStatus.Idle) }
    }

    override fun onCleared() {
        engine?.shutdown()
        engine = null
    }

    private companion object {
        const val UTTERANCE_PREFIX = "diag-"
    }
}
