package com.castrolabs.kbplaybook.ui

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.extras.BackupPart
import java.text.DateFormat
import java.util.Date

/** Sección "Respaldos" de Ajustes: crear y restaurar copias locales (§21). */
@Composable
fun BackupSection(vm: SettingsViewModel) {
    val state by vm.backup.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var createOpen by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<Boolean, CharArray?>?>(null) }
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val p = pending; pending = null
        if (uri != null && p != null) vm.createBackup(uri, p.first, p.second)
    }
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.openBackup(it) } }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Text(stringResource(R.string.backup_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { createOpen = true }) { Text(stringResource(R.string.backup_create)) }
            OutlinedButton(onClick = { openDoc.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.backup_restore)) }
        }
        when (val s = state) {
            is SettingsViewModel.BackupUi.Working -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                if (s.total > 0) Text(stringResource(R.string.backup_files_progress, s.done, s.total), style = MaterialTheme.typography.labelSmall)
            }
            is SettingsViewModel.BackupUi.Created -> Message(stringResource(R.string.backup_created, Formatter.formatShortFileSize(ctx, s.bytes)), vm::dismissBackup)
            is SettingsViewModel.BackupUi.Restored -> Message(
                stringResource(R.string.backup_restored, s.r.booksUpdated + s.r.booksAdded, s.r.bookmarksAdded, s.r.playlistsAdded, s.r.sessionsAdded) +
                    if (s.r.booksSkippedNoFile > 0) "\n" + stringResource(R.string.backup_skipped, s.r.booksSkippedNoFile) else "",
                vm::dismissBackup,
            )
            is SettingsViewModel.BackupUi.Failed -> Message(stringResource(R.string.backup_failed, s.message), vm::dismissBackup, error = true)
            else -> Unit
        }
    }

    if (createOpen) {
        var files by remember { mutableStateOf(false) }
        var pass by remember { mutableStateOf("") }
        var pass2 by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { createOpen = false },
            title = { Text(stringResource(R.string.backup_create)) },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(files, { files = it })
                        Text(stringResource(R.string.backup_include_files), style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(stringResource(R.string.backup_password_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PasswordField(pass, stringResource(R.string.backup_password)) { pass = it }
                    PasswordField(pass2, stringResource(R.string.backup_password_repeat)) { pass2 = it }
                    if (pass.isNotEmpty() && pass.length < 8) Text(stringResource(R.string.backup_password_short), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    else if (pass != pass2) Text(stringResource(R.string.backup_password_mismatch), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = pass == pass2 && (pass.isEmpty() || pass.length >= 8),
                    onClick = {
                        pending = files to pass.takeIf { it.isNotEmpty() }?.toCharArray()
                        createOpen = false
                        val day = java.time.LocalDate.now().toString()
                        createDoc.launch("kbplaybook-$day" + if (pass.isNotEmpty()) ".kbbk" else ".zip")
                    },
                ) { Text(stringResource(R.string.backup_choose_place)) }
            },
            dismissButton = { TextButton(onClick = { createOpen = false }) { Text(stringResource(R.string.lib_cancel)) } },
        )
    }

    (state as? SettingsViewModel.BackupUi.NeedsPassword)?.let { s ->
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = vm::dismissBackup,
            title = { Text(stringResource(R.string.backup_protected)) },
            text = {
                Column {
                    if (s.wrong) Text(stringResource(R.string.backup_wrong_password), color = MaterialTheme.colorScheme.error)
                    PasswordField(pass, stringResource(R.string.backup_password)) { pass = it }
                }
            },
            confirmButton = { TextButton(onClick = { vm.openBackup(s.uri, pass.toCharArray()) }) { Text(stringResource(R.string.backup_open)) } },
            dismissButton = { TextButton(onClick = vm::dismissBackup) { Text(stringResource(R.string.lib_cancel)) } },
        )
    }

    (state as? SettingsViewModel.BackupUi.Review)?.let { s ->
        var parts by remember { mutableStateOf(s.info.parts - BackupPart.SETTINGS) }
        AlertDialog(
            onDismissRequest = vm::dismissBackup,
            title = { Text(stringResource(R.string.backup_review_title)) },
            text = {
                Column {
                    Text(
                        stringResource(
                            R.string.backup_review_info, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(s.info.createdAt)),
                            s.info.appVersion, s.info.books, s.info.bookmarks, s.info.playlists,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    s.info.parts.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(p in parts, { on -> parts = if (on) parts + p else parts - p })
                            Text(partLabel(p), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text(stringResource(R.string.backup_merge_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(enabled = parts.isNotEmpty(), onClick = { vm.restore(parts) }) { Text(stringResource(R.string.backup_restore)) } },
            dismissButton = { TextButton(onClick = vm::dismissBackup) { Text(stringResource(R.string.lib_cancel)) } },
        )
    }
}

@Composable
private fun partLabel(p: BackupPart): String = stringResource(
    when (p) {
        BackupPart.LIBRARY -> R.string.backup_part_library
        BackupPart.PLAYLISTS -> R.string.backup_part_playlists
        BackupPart.STATS -> R.string.backup_part_stats
        BackupPart.SETTINGS -> R.string.backup_part_settings
        BackupPart.FILES -> R.string.backup_part_files
    },
)

@Composable
private fun PasswordField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}

@Composable
private fun Message(text: String, onDismiss: () -> Unit, error: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        TextButton(onClick = onDismiss) { Text("✕") }
    }
}
