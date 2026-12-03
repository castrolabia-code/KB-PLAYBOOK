package com.castrolabs.kbplaybook.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.extras.VoiceCommandParser
import com.castrolabs.kbplaybook.settings.Settings

/**
 * Micrófono para órdenes de voz (§ comandos de voz). Solo escucha mientras el usuario lo toca; usa el
 * reconocimiento **en el teléfono** cuando Android lo ofrece (12+). Si no hay, pide permiso explícito antes de
 * usar el reconocimiento en línea del sistema. Pausa la narración mientras escucha y la retoma después.
 */
@Composable
fun VoiceCommandChip(vm: PlayerViewModel, settings: Settings) {
    val ctx = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    var listening by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var askOnline by remember { mutableStateOf(false) }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    DisposableEffect(Unit) { onDispose { recognizer?.destroy() } }

    val onDevice = remember { Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) }
    val anyAvailable = remember { SpeechRecognizer.isRecognitionAvailable(ctx) }

    fun start() {
        if (!onDevice && !settings.voiceOnlineAllowed) { askOnline = true; return }
        val wasPlaying = vm.playback.player.isPlaying
        if (wasPlaying) vm.toggle()
        recognizer?.destroy()
        val r = if (onDevice && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) else SpeechRecognizer.createSpeechRecognizer(ctx)
        recognizer = r
        listening = true
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                listening = false
                val alts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val cmd = VoiceCommandParser.parse(alts)
                message = if (cmd != null) vm.execute(cmd, wasPlaying) else {
                    if (wasPlaying) vm.toggle()
                    res.getString(R.string.vc_not_understood, alts.firstOrNull().orEmpty())
                }
            }
            override fun onError(error: Int) {
                listening = false
                if (wasPlaying && !vm.playback.player.isPlaying) vm.toggle()
                message = res.getString(if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) R.string.vc_nothing else R.string.vc_error, error)
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true),
        )
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else message = res.getString(R.string.vc_permission)
    }

    if (!anyAvailable) return
    FilterChip(
        selected = listening,
        onClick = {
            if (listening) { recognizer?.stopListening(); return@FilterChip }
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
            else permission.launch(Manifest.permission.RECORD_AUDIO)
        },
        label = { Text(if (listening) stringResource(R.string.vc_listening) else stringResource(R.string.vc_chip)) },
    )
    message?.let { m ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(m, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { TextButton(onClick = { message = null }) { Text(stringResource(R.string.amb_done)) } },
        )
    }
    if (askOnline) AlertDialog(
        onDismissRequest = { askOnline = false },
        title = { Text(stringResource(R.string.vc_online_title)) },
        text = { Column { Text(stringResource(R.string.vc_online_body)) } },
        confirmButton = {
            TextButton(onClick = { askOnline = false; vm.updateSettings { it.copy(voiceOnlineAllowed = true) } }) { Text(stringResource(R.string.vc_online_allow)) }
        },
        dismissButton = { TextButton(onClick = { askOnline = false }) { Text(stringResource(R.string.lib_cancel)) } },
    )
}
