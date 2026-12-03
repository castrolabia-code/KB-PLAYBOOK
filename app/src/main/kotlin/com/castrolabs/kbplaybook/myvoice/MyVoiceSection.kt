package com.castrolabs.kbplaybook.myvoice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.audio.VoiceSampleIssue
import java.text.DateFormat
import java.util.Date

/** Tarjeta de KB My Voice dentro de KB Voice Lab. */
@Composable
fun MyVoiceSection(vm: MyVoiceViewModel, previewText: String) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var rerecord by remember { mutableStateOf(false) }
    LaunchedEffect(ui.profile) { rerecord = false }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.startRecording()
    }
    val pickPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.installFromFile(uri) }
    LaunchedEffect(Unit) { vm.refresh() }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)).padding(14.dp)
            .testTag("myvoice"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.myvoice_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.myvoice_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!ui.modelAvailable) {
            Text(stringResource(R.string.myvoice_model_unavailable), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (!ui.modelInstalled) {
            Text(stringResource(R.string.myvoice_model_missing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (ui.installing) {
                Text(stringResource(R.string.myvoice_installing), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                OutlinedButton(onClick = { pickPack.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.myvoice_install_file)) }
            }
        }

        val profile = ui.profile
        val showRecorder = profile == null || rerecord || ui.recording || ui.report != null
        if (profile != null && !showRecorder) {
            Text(
                stringResource(R.string.myvoice_saved, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(profile.createdAtMs)), profile.snrDb.toInt()),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (ui.modelInstalled) {
                    OutlinedButton(onClick = { vm.preview(previewText) }) { Text(stringResource(R.string.voicelab_listen)) }
                    if (ui.selected) Text(stringResource(R.string.myvoice_in_use), color = MaterialTheme.colorScheme.primary)
                    else Button(onClick = vm::use) { Text(stringResource(R.string.myvoice_use)) }
                }
                TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.myvoice_delete)) }
            }
            TextButton(onClick = { vm.setConsent(false); rerecord = true }) { Text(stringResource(R.string.myvoice_record_again)) }
        }

        if (showRecorder) {
            if (!ui.recording && ui.report == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(ui.consent, vm::setConsent)
                    Text(stringResource(R.string.myvoice_consent), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
                Text(stringResource(R.string.myvoice_tips), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.myvoice_script), style = MaterialTheme.typography.bodyMedium)
                Button(
                    enabled = ui.consent,
                    onClick = {
                        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.startRecording()
                        else permission.launch(Manifest.permission.RECORD_AUDIO)
                    },
                ) { Text(stringResource(R.string.myvoice_record)) }
            }
        }

        if (ui.recording) {
            val secs = (ui.elapsedMs / 1000).toInt()
            Text(stringResource(R.string.myvoice_recording, secs, MyVoiceViewModel.MAX_RECORD_SECONDS))
            LinearProgressIndicator(progress = { (ui.level * 4f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
            val enough = ui.elapsedMs >= MyVoiceStore.REFERENCE_SECONDS * 1000L
            Button(onClick = vm::stopRecording, enabled = enough) {
                Text(if (enough) stringResource(R.string.myvoice_stop) else stringResource(R.string.myvoice_keep_talking, MyVoiceStore.REFERENCE_SECONDS - secs))
            }
        }

        ui.report?.let { r ->
            if (ui.canSave) {
                Text(stringResource(R.string.myvoice_check_ok, r.snrDb.toInt()), color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::save) { Text(stringResource(R.string.myvoice_save)) }
                    TextButton(onClick = vm::discard) { Text(stringResource(R.string.myvoice_discard)) }
                }
            } else {
                Text(stringResource(R.string.myvoice_check_failed), color = MaterialTheme.colorScheme.error)
                r.issues.forEach { issue ->
                    Text(
                        "• " + stringResource(
                            when (issue) {
                                VoiceSampleIssue.TOO_SHORT -> R.string.myvoice_issue_short
                                VoiceSampleIssue.TOO_QUIET -> R.string.myvoice_issue_quiet
                                VoiceSampleIssue.CLIPPED -> R.string.myvoice_issue_clipped
                                VoiceSampleIssue.NOISY -> R.string.myvoice_issue_noisy
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (r.issues.isEmpty()) Text("• " + stringResource(R.string.myvoice_issue_short), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = vm::discard) { Text(stringResource(R.string.myvoice_try_again)) }
            }
        }
        ui.error?.let { Text(stringResource(R.string.lab_failed, it), color = MaterialTheme.colorScheme.error) }
        Text(stringResource(R.string.myvoice_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
