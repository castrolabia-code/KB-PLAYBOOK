package com.castrolabs.kbplaybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.narration.BenchState
import com.castrolabs.kbplaybook.narration.EfficiencyCategory
import com.castrolabs.kbplaybook.narration.SYSTEM_VOICE_ID
import com.castrolabs.kbplaybook.narration.ThermalLevel
import com.castrolabs.kbplaybook.narration.VoiceEfficiency
import com.castrolabs.kbplaybook.narration.VoiceMeasurement
import java.util.Locale

/**
 * Eficiencia de las voces en este teléfono (Fase 9.1): medición local voluntaria, categorías calculadas a partir de lo
 * medido, valoración de naturalidad del propio usuario, filtros y orden, y elección de voz principal y de bajo consumo.
 */
@Composable
fun VoiceEfficiencySection(ui: VoiceLabUi, vm: VoiceLabViewModel) {
    val bench by vm.bench.collectAsStateWithLifecycle()
    val ratings by vm.ratings.collectAsStateWithLifecycle()
    val state by vm.benchState.collectAsStateWithLifecycle()
    val thermal by vm.thermal.collectAsStateWithLifecycle()
    val tele by vm.telemetry.collectAsStateWithLifecycle()
    var confirm by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(VoiceEfficiency.Sort.EFFICIENCY) }
    var filter by rememberSaveable { mutableStateOf<String?>(null) } // nombre de categoría, "UNMEASURED" o null

    val installed = VoiceCatalog.voices.filter { v -> ui.packStatus[v.packId] == com.castrolabs.kbplaybook.ui.PackStatus.Installed }
    data class Row(val id: String, val name: String, val accent: String)
    val rows = installed.map { Row(it.id, it.displayName, it.accentLabel) } + Row(SYSTEM_VOICE_ID, stringResource(R.string.eff_system_engine), stringResource(R.string.eff_system_accent))
    val filtered = rows.filter { r ->
        val cat = VoiceEfficiency.categorize(bench[r.id], ratings[r.id])
        when (filter) { null -> true; "UNMEASURED" -> bench[r.id] == null; else -> cat?.name == filter }
    }
    val sorted = VoiceEfficiency.sort(filtered, sort, { it.id }, { it.accent }, bench, ratings)

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).testTag("voice_efficiency"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.eff_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Estado térmico y diagnóstico de la última narración: valores del sistema y medidos en el teléfono.
        Text(stringResource(R.string.eff_thermal_now, thermalLabel(thermal)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("eff_thermal"))
        if (tele.segments > 0) {
            Text(
                stringResource(
                    R.string.eff_diagnostics, tele.threads, tele.bufferedAheadMs / 1000, tele.segments,
                    fmt(tele.rtf ?: 0.0), tele.cpuPerAudio?.let(::fmt) ?: "—",
                    ((tele.dutyCycle(android.os.SystemClock.elapsedRealtime()) ?: 0.0) * 100).toInt(),
                ) + " · " + stringResource(R.string.eff_diagnostics_memory, tele.memoryMb, tele.queuedItems, tele.underruns),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        when (val s = state) {
            is BenchState.Running -> {
                Text(stringResource(R.string.eff_running, s.index + 1, s.total), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(progress = { (s.index.toFloat() / s.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = vm::cancelBenchmark) { Text(stringResource(R.string.eff_cancel)) }
            }
            else -> {
                if (s is BenchState.Done) Text(
                    when {
                        s.stoppedByHeat -> stringResource(R.string.eff_done_heat, s.measured)
                        s.cancelled -> stringResource(R.string.eff_done_cancelled, s.measured)
                        else -> stringResource(R.string.eff_done, s.measured)
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                )
                Button(onClick = { confirm = true }, enabled = thermal < ThermalLevel.MODERATE, modifier = Modifier.testTag("eff_run")) { Text(stringResource(R.string.eff_run)) }
                if (thermal >= ThermalLevel.MODERATE) Text(stringResource(R.string.eff_too_hot), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        Text(stringResource(R.string.eff_sort), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                VoiceEfficiency.Sort.EFFICIENCY to R.string.eff_sort_efficiency, VoiceEfficiency.Sort.NATURALNESS to R.string.eff_sort_naturalness,
                VoiceEfficiency.Sort.LANGUAGE to R.string.eff_sort_language, VoiceEfficiency.Sort.RESOURCES to R.string.eff_sort_resources,
            ).forEach { (v, l) -> FilterChip(sort == v, onClick = { sort = v }, label = { Text(stringResource(l)) }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(filter == null, onClick = { filter = null }, label = { Text(stringResource(R.string.eff_filter_all)) })
            EfficiencyCategory.entries.forEach { c -> FilterChip(filter == c.name, onClick = { filter = c.name }, label = { Text(categoryLabel(c)) }) }
            FilterChip(filter == "UNMEASURED", onClick = { filter = "UNMEASURED" }, label = { Text(stringResource(R.string.eff_unmeasured)) })
        }
        sorted.forEach { r ->
            EfficiencyRow(r.id, r.name, r.accent, bench[r.id], ratings[r.id], r.id == ui.selectedNeural, r.id == ui.lowPowerVoice, vm)
        }
        Text(stringResource(R.string.eff_criteria), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.eff_run)) },
            text = { Text(stringResource(R.string.eff_confirm, installed.size + 1)) },
            confirmButton = { TextButton(onClick = { confirm = false; vm.runBenchmark(includeSystem = true) }) { Text(stringResource(R.string.eff_start)) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.eff_cancel)) } },
        )
    }
}

@Composable
private fun EfficiencyRow(id: String, name: String, accent: String, m: VoiceMeasurement?, rating: Int?, isMain: Boolean, isLowPower: Boolean, vm: VoiceLabViewModel) {
    val cat = VoiceEfficiency.categorize(m, rating)
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)).padding(12.dp).testTag("eff_row_$id"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("$name · $accent", style = MaterialTheme.typography.titleMedium)
                if (isMain) Text(stringResource(R.string.eff_is_main), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                if (isLowPower) Text(stringResource(R.string.eff_is_low_power), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            AssistChip(onClick = {}, label = { Text(cat?.let { categoryLabel(it) } ?: stringResource(if (m == null) R.string.eff_unmeasured else R.string.eff_uncategorized)) })
        }
        if (m == null) {
            Text(stringResource(R.string.eff_no_data), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val parts = buildList {
                add(stringResource(R.string.eff_speed, fmt(m.rtf)))
                add(m.cpuPerAudio?.let { stringResource(R.string.eff_cpu, fmt(it)) } ?: stringResource(R.string.eff_cpu_na))
                m.memoryMb?.let { add(stringResource(R.string.eff_memory, it)) }
                m.sizeMb?.let { add(stringResource(R.string.eff_size, it)) }
                m.loadMs?.let { add(stringResource(R.string.eff_load, fmt(it / 1000.0))) }
                m.threads?.let { add(stringResource(R.string.eff_threads, it)) }
            }
            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.eff_thermal_use, thermalLabel(m.thermalStart), thermalLabel(m.thermalEnd)), style = MaterialTheme.typography.bodySmall)
            Text(
                stringResource(if (VoiceEfficiency.immediateOk(m) == true) R.string.eff_immediate_ok else R.string.eff_immediate_prepare) + " · " +
                    stringResource(if (VoiceEfficiency.prepareOk(id)) R.string.eff_prepare_ok else R.string.eff_prepare_no),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.eff_your_rating), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(end = 4.dp))
            (1..5).forEach { star ->
                val label = stringResource(R.string.eff_rate_star, star)
                IconButton(onClick = { vm.rate(id, if (rating == star) null else star) }, modifier = Modifier.size(48.dp).semantics { contentDescription = label }) {
                    Text(if ((rating ?: 0) >= star) "★" else "☆", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        if (id != SYSTEM_VOICE_ID) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VoiceCatalog.voice(id)?.let { v -> if (!isMain) OutlinedButton(onClick = { vm.selectNeural(v) }) { Text(stringResource(R.string.eff_set_main)) } }
            OutlinedButton(onClick = { vm.setLowPower(if (isLowPower) null else id) }, modifier = Modifier.testTag("eff_low_$id")) {
                Text(stringResource(if (isLowPower) R.string.eff_unset_low_power else R.string.eff_set_low_power))
            }
        }
    }
}

private fun fmt(v: Double): String = String.format(Locale.getDefault(), "%.2f", v)

@Composable
fun thermalLabel(l: ThermalLevel): String = stringResource(
    when (l) {
        ThermalLevel.UNKNOWN -> R.string.thermal_unknown
        ThermalLevel.NORMAL -> R.string.thermal_normal
        ThermalLevel.LIGHT -> R.string.thermal_light
        ThermalLevel.MODERATE -> R.string.thermal_moderate
        ThermalLevel.SEVERE -> R.string.thermal_severe
        ThermalLevel.CRITICAL -> R.string.thermal_critical
    },
)

@Composable
private fun categoryLabel(c: EfficiencyCategory): String = stringResource(
    when (c) {
        EfficiencyCategory.ENERGY_SAVER -> R.string.eff_cat_saver
        EfficiencyCategory.BALANCED -> R.string.eff_cat_balanced
        EfficiencyCategory.HIGH_QUALITY -> R.string.eff_cat_quality
        EfficiencyCategory.INTENSIVE -> R.string.eff_cat_intensive
    },
)
