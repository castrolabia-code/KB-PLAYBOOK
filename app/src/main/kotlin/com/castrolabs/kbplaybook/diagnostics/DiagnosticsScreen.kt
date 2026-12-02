package com.castrolabs.kbplaybook.diagnostics

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.design.KbPalette

@Composable
fun DiagnosticsScreen(vm: DiagnosticsViewModel = viewModel()) {
    val sample = stringResource(R.string.diag_sample_text)
    LaunchedEffect(Unit) { vm.start(sample) }
    val state by vm.state.collectAsStateWithLifecycle()

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { BrandHeader() }
            item { SectionTitle(stringResource(R.string.diag_title)) }
            item {
                Text(
                    stringResource(R.string.diag_phase_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            item { EngineCard(state, vm) }
            item { VoiceCard(state, vm) }
            item { TextCard(state, vm) }
            item {
                SectionTitle(stringResource(R.string.diag_segments_section, state.segments.size))
            }
            itemsIndexed(state.segments) { index, text ->
                SegmentRow(index, text, active = (state.narration as? NarrationStatus.Speaking)?.index == index)
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun BrandHeader() {
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(KbPalette.GraphiteRaised, MaterialTheme.colorScheme.background)),
            )
            .padding(top = 32.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(112.dp)
                .background(KbPalette.DeepBlack, CircleShape)
                .border(1.dp, KbPalette.Gold.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(150.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.displaySmall,
            color = KbPalette.Champagne,
        )
        Text(
            stringResource(R.string.app_subtitle).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.brand_byline),
            style = MaterialTheme.typography.bodyMedium,
            color = KbPalette.SecondaryGray,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 20.dp),
    )
}

@Composable
private fun KbCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
private fun EngineCard(state: DiagnosticsState, vm: DiagnosticsViewModel) {
    KbCard(stringResource(R.string.diag_engine_section)) {
        when (val s = state.engineStatus) {
            EngineStatus.Initializing -> Text(stringResource(R.string.diag_engine_initializing))
            is EngineStatus.Error -> Text(
                stringResource(R.string.diag_engine_error, s.message),
                color = MaterialTheme.colorScheme.error,
            )
            EngineStatus.Ready -> if (state.engines.isEmpty()) {
                Text(stringResource(R.string.diag_no_engines))
            } else {
                state.engines.forEach { engine ->
                    FilterChip(
                        selected = engine.packageName == state.selectedEngine,
                        onClick = { vm.selectEngine(engine.packageName) },
                        label = { Text(engine.label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceCard(state: DiagnosticsState, vm: DiagnosticsViewModel) {
    if (state.engineStatus != EngineStatus.Ready) return
    val offline = state.voices.count { !it.requiresNetwork }
    val visible = state.voices.filter { state.showAllLanguages || it.languageTag.startsWith("es") }
    KbCard(stringResource(R.string.diag_voice_section)) {
        Text(
            stringResource(R.string.diag_voices_count, offline, state.voices.size - offline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.diag_show_all_languages), modifier = Modifier.weight(1f))
            Switch(checked = state.showAllLanguages, onCheckedChange = vm::setShowAllLanguages)
        }
        if (visible.isEmpty()) {
            Text(stringResource(R.string.diag_no_spanish_voices), style = MaterialTheme.typography.bodyMedium)
        }
        visible.take(MAX_VISIBLE_VOICES).forEach { voice ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = voice.id == state.selectedVoiceId,
                        onClick = { vm.selectVoice(voice) },
                        role = Role.RadioButton,
                    )
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = voice.id == state.selectedVoiceId, onClick = null)
                Column(Modifier.padding(start = 8.dp)) {
                    Text(voice.languageTag, style = MaterialTheme.typography.titleMedium)
                    Text(
                        voice.displayName + if (voice.requiresNetwork) " · " + stringResource(R.string.diag_voice_online) else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TextCard(state: DiagnosticsState, vm: DiagnosticsViewModel) {
    KbCard(stringResource(R.string.diag_text_section)) {
        OutlinedTextField(
            value = state.text,
            onValueChange = vm::updateText,
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            maxLines = 10,
        )
        Text(stringResource(R.string.diag_speed, state.speechRate))
        Slider(value = state.speechRate, onValueChange = vm::setSpeechRate, valueRange = 0.5f..3.0f, steps = 9)
        Text(stringResource(R.string.diag_pitch, state.pitch))
        Slider(value = state.pitch, onValueChange = vm::setPitch, valueRange = 0.5f..2.0f, steps = 5)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = vm::narrate,
                enabled = state.engineStatus == EngineStatus.Ready && state.segments.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(),
            ) { Text(stringResource(R.string.diag_narrate), fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = vm::stop,
                enabled = state.narration is NarrationStatus.Speaking,
            ) { Text(stringResource(R.string.diag_stop)) }
        }
        HorizontalDivider()
        Text(
            when (val n = state.narration) {
                NarrationStatus.Idle -> stringResource(R.string.diag_status_idle)
                is NarrationStatus.Speaking -> stringResource(R.string.diag_status_speaking, n.index + 1, state.segments.size)
                NarrationStatus.Finished -> stringResource(R.string.diag_status_finished)
                is NarrationStatus.Error -> stringResource(R.string.diag_status_error, n.index + 1, n.code)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.narration is NarrationStatus.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SegmentRow(index: Int, text: String, active: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(
                if (active) colors.primary.copy(alpha = 0.14f) else colors.surface.copy(alpha = 0.5f),
                MaterialTheme.shapes.medium,
            )
            .padding(14.dp),
    ) {
        Text(
            "%02d".format(index + 1),
            style = MaterialTheme.typography.labelLarge,
            color = if (active) colors.primary else colors.outline,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(text, style = MaterialTheme.typography.bodyLarge, color = if (active) colors.onBackground else colors.onSurface)
    }
}

private const val MAX_VISIBLE_VOICES = 40
