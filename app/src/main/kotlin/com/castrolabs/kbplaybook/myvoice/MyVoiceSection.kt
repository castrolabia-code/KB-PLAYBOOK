package com.castrolabs.kbplaybook.myvoice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.audio.VoiceSampleIssue
import java.text.DateFormat
import java.util.Date

private enum class StepState { DONE, CURRENT, LATER }

/**
 * Tarjeta de KB My Voice dentro de KB Voice Lab, como guía de cuatro pasos: permiso → muestra (grabar o subir un
 * archivo) → modelo → escuchar y usar. Cada paso dice qué hacer, y los siguientes se habilitan al completar el anterior.
 */
@Composable
fun MyVoiceSection(vm: MyVoiceViewModel, previewText: String) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var rerecord by remember { mutableStateOf(false) }
    var showTips by remember { mutableStateOf(false) }
    LaunchedEffect(ui.profile) { rerecord = false }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.startRecording()
    }
    val pickPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.installFromFile(uri) }
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importFile(uri) }
    LaunchedEffect(Unit) { vm.refresh() }

    val profile = ui.profile
    val hasSample = profile != null && !rerecord
    val consentDone = ui.consent || hasSample
    val s1 = if (consentDone) StepState.DONE else StepState.CURRENT
    val s2 = when { hasSample -> StepState.DONE; consentDone -> StepState.CURRENT; else -> StepState.LATER }
    val s3 = when { ui.modelInstalled -> StepState.DONE; hasSample || !ui.modelAvailable -> StepState.CURRENT; else -> StepState.LATER }
    val s4 = if (hasSample && ui.modelInstalled) (if (ui.selected) StepState.DONE else StepState.CURRENT) else StepState.LATER

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)).padding(14.dp)
            .testTag("myvoice"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.myvoice_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.myvoice_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        // ---------- Paso 1: permiso ----------
        Step(1, stringResource(R.string.myvoice_step1_title), stringResource(R.string.myvoice_step1_hint), s1) {
            if (!hasSample) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(ui.consent, role = Role.Checkbox, onValueChange = vm::setConsent)
                        .testTag("myvoice_consent"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(ui.consent, onCheckedChange = null)
                    Text(stringResource(R.string.myvoice_consent), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp).weight(1f))
                }
            }
        }

        // ---------- Paso 2: muestra ----------
        Step(2, stringResource(R.string.myvoice_step2_title), stringResource(R.string.myvoice_step2_hint), s2) {
            if (hasSample && profile != null) {
                Text(
                    stringResource(R.string.myvoice_saved, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(profile.createdAtMs)), profile.snrDb.toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = { vm.setConsent(false); rerecord = true }) { Text(stringResource(R.string.myvoice_record_again)) }
                return@Step
            }
            val idle = !ui.recording && !ui.importing && ui.report == null
            if (idle) {
                // Opción A: grabar ahora con el teléfono.
                OptionBox(stringResource(R.string.myvoice_option_mic), stringResource(R.string.myvoice_option_mic_hint)) {
                    Text(stringResource(R.string.myvoice_script), style = MaterialTheme.typography.bodyMedium)
                    Button(
                        enabled = ui.consent,
                        modifier = Modifier.testTag("myvoice_record"),
                        onClick = {
                            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.startRecording()
                            else permission.launch(Manifest.permission.RECORD_AUDIO)
                        },
                    ) { Text(stringResource(R.string.myvoice_record)) }
                }
                // Opción B: subir una grabación hecha con un buen micrófono.
                OptionBox(stringResource(R.string.myvoice_option_file), stringResource(R.string.myvoice_option_file_hint)) {
                    OutlinedButton(
                        enabled = ui.consent,
                        modifier = Modifier.testTag("myvoice_upload"),
                        onClick = { pickAudio.launch(arrayOf("audio/*", "application/ogg")) },
                    ) { Text(stringResource(R.string.myvoice_upload)) }
                }
                TextButton(onClick = { showTips = !showTips }, modifier = Modifier.testTag("myvoice_tips")) {
                    Text(stringResource(if (showTips) R.string.myvoice_tips_hide else R.string.myvoice_tips_show))
                }
                if (showTips) {
                    Text(stringResource(R.string.myvoice_tips), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.myvoice_tips_studio), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (ui.recording) {
                val secs = (ui.elapsedMs / 1000).toInt()
                Text(stringResource(R.string.myvoice_script), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.myvoice_recording, secs, MyVoiceViewModel.MAX_RECORD_SECONDS))
                LinearProgressIndicator(progress = { (ui.level * 4f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                val enough = ui.elapsedMs >= MyVoiceStore.REFERENCE_SECONDS * 1000L
                Button(onClick = vm::stopRecording, enabled = enough) {
                    Text(if (enough) stringResource(R.string.myvoice_stop) else stringResource(R.string.myvoice_keep_talking, MyVoiceStore.REFERENCE_SECONDS - secs))
                }
            }
            if (ui.importing) {
                Text(stringResource(R.string.myvoice_upload_working), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }

            ui.report?.let { r ->
                if (ui.pendingFromFile) {
                    val from = ui.importStartSecond.toInt()
                    Text(stringResource(R.string.myvoice_upload_picked, mmss(from), mmss(from + MyVoiceStore.REFERENCE_SECONDS), mmss(ui.importSourceSeconds.toInt())), style = MaterialTheme.typography.bodyMedium)
                    if (ui.importTruncated) Text(stringResource(R.string.myvoice_upload_truncated, 120 / 60), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (ui.canSave) {
                    Text(stringResource(R.string.myvoice_check_ok, r.snrDb.toInt()), color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = vm::save, modifier = Modifier.testTag("myvoice_save")) { Text(stringResource(R.string.myvoice_save)) }
                        OutlinedButton(onClick = vm::playPending) { Text(stringResource(R.string.myvoice_listen_sample)) }
                    }
                    TextButton(onClick = vm::discard) { Text(stringResource(R.string.myvoice_discard)) }
                } else {
                    Text(stringResource(R.string.myvoice_check_failed), color = MaterialTheme.colorScheme.error)
                    val issues = r.issues.ifEmpty { setOf(VoiceSampleIssue.TOO_SHORT) }
                    issues.forEach { issue ->
                        Text(
                            "• " + stringResource(
                                when (issue) {
                                    VoiceSampleIssue.TOO_SHORT -> if (ui.pendingFromFile) R.string.myvoice_issue_short_file else R.string.myvoice_issue_short
                                    VoiceSampleIssue.TOO_QUIET -> if (ui.pendingFromFile) R.string.myvoice_issue_quiet_file else R.string.myvoice_issue_quiet
                                    VoiceSampleIssue.CLIPPED -> if (ui.pendingFromFile) R.string.myvoice_issue_clipped_file else R.string.myvoice_issue_clipped
                                    VoiceSampleIssue.NOISY -> if (ui.pendingFromFile) R.string.myvoice_issue_noisy_file else R.string.myvoice_issue_noisy
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    TextButton(onClick = vm::discard) { Text(stringResource(R.string.myvoice_try_again)) }
                }
            }
        }

        // ---------- Paso 3: modelo ----------
        Step(3, stringResource(R.string.myvoice_step3_title), stringResource(R.string.myvoice_step3_hint), s3) {
            when {
                ui.modelInstalled -> Text(stringResource(R.string.myvoice_model_ready), style = MaterialTheme.typography.bodyMedium)
                !ui.modelAvailable -> Text(stringResource(R.string.myvoice_model_unavailable), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                    Text(stringResource(R.string.myvoice_model_missing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (ui.installing) {
                        Text(stringResource(R.string.myvoice_installing), style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        OutlinedButton(onClick = { pickPack.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.myvoice_install_file)) }
                    }
                }
            }
        }

        // ---------- Paso 4: escuchar y usar ----------
        Step(4, stringResource(R.string.myvoice_step4_title), stringResource(R.string.myvoice_step4_hint), s4) {
            if (hasSample && ui.modelInstalled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { vm.preview(previewText) }) { Text(stringResource(R.string.voicelab_listen)) }
                    if (ui.selected) Text(stringResource(R.string.myvoice_in_use), color = MaterialTheme.colorScheme.primary)
                    else Button(onClick = vm::use) { Text(stringResource(R.string.myvoice_use)) }
                }
            }
        }

        ui.error?.let { Text(stringResource(R.string.lab_failed, it), color = MaterialTheme.colorScheme.error) }
        Text(stringResource(R.string.myvoice_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (profile != null) TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.myvoice_delete)) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.myvoice_delete_title)) },
            text = { Text(stringResource(R.string.myvoice_delete_text)) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete() }) { Text(stringResource(R.string.myvoice_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.lib_cancel)) } },
        )
    }
}

private fun mmss(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

/** Un paso de la guía: número (o ✓ si está hecho), título, una línea de ayuda y su contenido. */
@Composable
private fun Step(number: Int, title: String, hint: String, state: StepState, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val doneLabel = stringResource(R.string.myvoice_step_done)
    Row(Modifier.fillMaxWidth().testTag("myvoice_step$number").alpha(if (state == StepState.LATER) 0.55f else 1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(32.dp).background(if (state == StepState.LATER) cs.surfaceVariant else cs.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (state == StepState.DONE) "✓" else number.toString(),
                color = if (state == StepState.LATER) cs.onSurfaceVariant else cs.onPrimary,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.myvoice_step_label, number, title) + if (state == StepState.DONE) " · $doneLabel" else "",
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            if (state != StepState.DONE) Text(hint, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            content()
        }
    }
}

/** Recuadro de una de las dos formas de dar la muestra. */
@Composable
private fun OptionBox(title: String, hint: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}
