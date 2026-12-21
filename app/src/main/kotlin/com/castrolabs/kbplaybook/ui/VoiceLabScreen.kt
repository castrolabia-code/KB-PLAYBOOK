package com.castrolabs.kbplaybook.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.engine.voicepack.CommercialUse
import com.castrolabs.kbplaybook.engine.voicepack.NeuralVoice
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.engine.voicepack.VoicePack
import com.castrolabs.kbplaybook.narration.VoiceSource

@Composable
fun VoiceLabScreen(vm: VoiceLabViewModel, settingsVm: SettingsViewModel, modifier: Modifier = Modifier) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val settings by settingsVm.settings.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val sampleDefault = stringResource(R.string.voicelab_sample)
    var sample by rememberSaveable { mutableStateOf(sampleDefault) }

    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.statusBars), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
                Text("KB Voice Lab", style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.voicelab_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(ui.source == VoiceSource.NEURAL, onClick = { vm.setSource(VoiceSource.NEURAL) }, label = { Text(stringResource(R.string.lab_source_neural)) })
                FilterChip(ui.source == VoiceSource.SYSTEM, onClick = { vm.setSource(VoiceSource.SYSTEM) }, label = { Text(stringResource(R.string.lab_source_system)) })
            }
        }
        item {
            OutlinedTextField(sample, { sample = it }, label = { Text(stringResource(R.string.voicelab_preview_text)) }, minLines = 2, maxLines = 4,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        }
        if (now.narration.playing && now.book == null) {
            item { TextButton(onClick = vm::stopPreview, modifier = Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.voicelab_stop_preview)) } }
        }
        if (ui.source == VoiceSource.NEURAL) {
            item(key = "myvoice") { com.castrolabs.kbplaybook.myvoice.MyVoiceSection(androidx.lifecycle.viewmodel.compose.viewModel(), sample) }
            items(VoiceCatalog.voices, key = { it.id }) { v -> VoiceRow(v, ui, vm, sample) }
        } else {
            item { SystemVoices(ui, vm, sample) }
        }
        item { SectionTitle(stringResource(R.string.eff_title)) }
        item(key = "efficiency") { VoiceEfficiencySection(ui, vm) }
        item { SectionTitle(stringResource(R.string.voicelab_narration)) }
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(stringResource(R.string.voicelab_paragraph_pause, settings.paragraphPauseMs))
                Slider(settings.paragraphPauseMs.toFloat(), { v -> settingsVm.update { it.copy(paragraphPauseMs = v.toInt()) } }, valueRange = 0f..1500f, steps = 14)
                Text(stringResource(R.string.voicelab_speed_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (ui.source == VoiceSource.NEURAL) {
            item { SectionTitle(stringResource(R.string.dlg_title)) }
            item(key = "dialogue-${ui.selectedNeural}") { DialogueVoiceSection(ui.selectedNeural) }
        }
        item { SectionTitle(stringResource(R.string.pron_title)) }
        item(key = "pronunciation") { PronunciationSection() }
        item { SectionTitle(stringResource(R.string.kn_title)) }
        item(key = "smart_pronunciation") { SmartPronunciationSection() }
    }
}

@Composable
private fun VoiceRow(v: NeuralVoice, ui: VoiceLabUi, vm: VoiceLabViewModel, sample: String) {
    val pack = VoiceCatalog.pack(v.packId) ?: return
    val status = ui.packStatus[pack.id] ?: PackStatus.NotInstalled
    val installed = status == PackStatus.Installed
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .selectable(v.id == ui.selectedNeural, enabled = installed, role = Role.RadioButton) { vm.selectNeural(v) }
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(v.id == ui.selectedNeural && ui.source == VoiceSource.NEURAL, onClick = null, enabled = installed)
            Column(Modifier.padding(start = 8.dp).weight(1f)) {
                Text("${v.displayName} · ${v.accentLabel}", style = MaterialTheme.typography.titleMedium)
                if (v.id == VoiceCatalog.DEFAULT_VOICE_ID) Text(stringResource(R.string.lab_recommended), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(licenseText(pack.commercialUse) + " · " + stringResource(R.string.lab_size_mb, (pack.sizeBytes / 1_000_000).toInt()),
                    style = MaterialTheme.typography.bodyMedium, color = if (pack.commercialUse == CommercialUse.ALLOWED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (installed) OutlinedButton(onClick = { vm.preview(v, sample) }) { Text(stringResource(R.string.voicelab_listen)) }
        }
        PackActions(pack, status, vm)
    }
}

@Composable
private fun licenseText(u: CommercialUse) = stringResource(
    when (u) {
        CommercialUse.ALLOWED -> R.string.lab_license_allowed
        CommercialUse.CONDITIONAL -> R.string.lab_license_conditional
        CommercialUse.RESTRICTED -> R.string.lab_license_restricted
        CommercialUse.UNVERIFIED -> R.string.lab_license_unverified
    },
)

@Composable
private fun PackActions(pack: VoicePack, status: PackStatus, vm: VoiceLabViewModel) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        when (status) {
            PackStatus.NotInstalled -> Button(onClick = { vm.download(pack) }) { Text(stringResource(R.string.lab_download)) }
            is PackStatus.Paused -> Button(onClick = { vm.download(pack) }) { Text(stringResource(R.string.lab_resume_download)) }
            is PackStatus.Failed -> {
                Text(stringResource(R.string.lab_failed, status.message), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Button(onClick = { vm.download(pack) }) { Text(stringResource(R.string.lab_resume_download)) }
            }
            is PackStatus.Downloading -> {
                val f = if (status.total > 0) status.bytes.toFloat() / status.total else 0f
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.lab_downloading, (f * 100).toInt()), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { f }, Modifier.fillMaxWidth())
                }
                OutlinedButton(onClick = { vm.cancel(pack) }) { Text(stringResource(R.string.lab_cancel)) }
            }
            PackStatus.Installing -> { Text(stringResource(R.string.lab_installing), Modifier.weight(1f)); LinearProgressIndicator(Modifier.weight(1f)) }
            PackStatus.Installed -> TextButton(onClick = { vm.delete(pack) }) { Text(stringResource(R.string.lab_delete)) }
        }
    }
}

@Composable
private fun SystemVoices(ui: VoiceLabUi, vm: VoiceLabViewModel, sample: String) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            ui.systemError != null -> Text(stringResource(R.string.diag_engine_error, ui.systemError), color = MaterialTheme.colorScheme.error)
            !ui.systemReady -> Text(stringResource(R.string.diag_engine_initializing))
            ui.systemEngines.isEmpty() -> Text(stringResource(R.string.diag_no_engines))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ui.systemEngines.forEach { e -> FilterChip(e.packageName == ui.selectedSystemEngine, onClick = { vm.selectSystemEngine(e.packageName) }, label = { Text(e.label) }) }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(ui.showAllLanguages, role = Role.Switch, onValueChange = vm::setShowAll),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.diag_show_all_languages), Modifier.weight(1f))
            Switch(ui.showAllLanguages, onCheckedChange = null)
        }
        ui.systemVoices.filter { ui.showAllLanguages || it.languageTag.startsWith("es") }.take(40).forEach { v ->
            Row(Modifier.fillMaxWidth().selectable(v.id == ui.selectedSystemVoice, role = Role.RadioButton) { vm.selectSystemVoice(v) }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(v.id == ui.selectedSystemVoice, onClick = null)
                Column(Modifier.padding(start = 8.dp)) {
                    Text(v.languageTag, style = MaterialTheme.typography.titleMedium)
                    Text(v.displayName + if (v.requiresNetwork) " · " + stringResource(R.string.diag_voice_online) else "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(stringResource(R.string.diag_pitch, ui.pitch))
        Slider(ui.pitch, vm::setPitch, valueRange = 0.5f..2f, steps = 5)
        OutlinedButton(onClick = { vm.previewSystem(sample) }, enabled = ui.systemReady) { Text(stringResource(R.string.voicelab_listen)) }
    }
}
