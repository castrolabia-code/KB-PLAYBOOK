package com.castrolabs.kbplaybook.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.BuildConfig
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.design.KbThemeMode
import com.castrolabs.kbplaybook.settings.AppLanguage
import com.castrolabs.kbplaybook.settings.PerformanceProfile
import com.castrolabs.kbplaybook.settings.VisualizerStyle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag

private val ACCENTS = listOf(0xFFC9A45C, 0xFFE9D4A1, 0xFF7FB3D5, 0xFF8BC34A, 0xFFE57373, 0xFFBA68C8, 0xFFFFB74D, 0xFF4DB6AC)

@Composable
fun SettingsScreen(vm: SettingsViewModel, modifier: Modifier = Modifier) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val cache by vm.cacheBytes.collectAsStateWithLifecycle()
    val coverAuto by vm.coverAuto.collectAsStateWithLifecycle()
    val wifiOnly by vm.coverWifiOnly.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.statusBars), contentPadding = PaddingValues(bottom = 32.dp)) {
        item { Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp)) }

        item { SectionTitle(stringResource(R.string.settings_language)) }
        item { LanguageRow() }

        item { SectionTitle(stringResource(R.string.settings_appearance)) }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    KbThemeMode.PREMIUM_BLACK_GOLD to R.string.theme_premium, KbThemeMode.DARK to R.string.theme_dark, KbThemeMode.LIGHT to R.string.theme_light,
                    KbThemeMode.SEPIA to R.string.theme_sepia, KbThemeMode.CUSTOM to R.string.theme_custom, KbThemeMode.FOLLOW_SYSTEM to R.string.theme_system,
                ).forEach { (mode, label) -> FilterChip(s.theme == mode, onClick = { vm.update { it.copy(theme = mode) } }, label = { Text(stringResource(label)) }) }
            }
        }
        if (s.theme == KbThemeMode.CUSTOM) {
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(stringResource(R.string.settings_accent), style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                        val accentLabel = stringResource(R.string.settings_accent)
                        ACCENTS.forEachIndexed { i, a ->
                            ColorDot(Color(a), 36.dp, s.customAccent == a, stringResource(R.string.a11y_color_n, accentLabel, i + 1, ACCENTS.size)) { vm.update { it.copy(customAccent = a) } }
                        }
                    }
                    ToggleRow(stringResource(R.string.settings_custom_dark), s.customDark) { v -> vm.update { it.copy(customDark = v) } }
                }
            }
        }
        item { ToggleRow(stringResource(R.string.settings_dynamic_bg), s.dynamicCoverBackground) { v -> vm.update { it.copy(dynamicCoverBackground = v) } } }
        item { ToggleRow(stringResource(R.string.settings_reduce_motion), s.reduceMotion) { v -> vm.update { it.copy(reduceMotion = v) } } }

        item { SectionTitle(stringResource(R.string.perf_title)) }
        item { PerformanceRow(vm) }

        item { SectionTitle(stringResource(R.string.settings_playback)) }
        item { SliderRow(stringResource(R.string.settings_rewind, s.rewindSeconds), s.rewindSeconds.toFloat(), 5f..60f, 10) { v -> vm.update { it.copy(rewindSeconds = v.toInt()) } } }
        item { SliderRow(stringResource(R.string.settings_forward, s.forwardSeconds), s.forwardSeconds.toFloat(), 5f..120f, 22) { v -> vm.update { it.copy(forwardSeconds = v.toInt()) } } }
        item { SliderRow(stringResource(R.string.settings_resume_rewind, s.resumeRewindSeconds), s.resumeRewindSeconds.toFloat(), 0f..30f, 5) { v -> vm.update { it.copy(resumeRewindSeconds = v.toInt()) } } }
        item { ToggleRow(stringResource(R.string.settings_sleep_fade), s.sleepFadeOut) { v -> vm.update { it.copy(sleepFadeOut = v) } } }

        item { SectionTitle(stringResource(R.string.backup_title)) }
        item { BackupSection(vm) }

        item { SectionTitle(stringResource(R.string.settings_modes)) }
        item { ToggleRow(stringResource(R.string.settings_drive_screen_on), s.driveKeepScreenOn) { v -> vm.update { it.copy(driveKeepScreenOn = v) } } }
        item { ToggleRow(stringResource(R.string.mode_walk_resume), s.walkAutoResume) { v -> vm.update { it.copy(walkAutoResume = v) } } }
        item { ToggleRow(stringResource(R.string.vc_online_setting), s.voiceOnlineAllowed) { v -> vm.update { it.copy(voiceOnlineAllowed = v) } } }

        item { SectionTitle(stringResource(R.string.settings_visualizer)) }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    VisualizerStyle.SPECTRUM to R.string.viz_spectrum, VisualizerStyle.WAVEFORM to R.string.viz_waveform, VisualizerStyle.BARS to R.string.viz_bars,
                    VisualizerStyle.CIRCULAR to R.string.viz_circular, VisualizerStyle.RING to R.string.viz_ring, VisualizerStyle.MINIMAL to R.string.viz_minimal, VisualizerStyle.OFF to R.string.viz_off,
                ).forEach { (st, label) -> FilterChip(s.visualizer == st, onClick = { vm.update { it.copy(visualizer = st) } }, label = { Text(stringResource(label)) }) }
            }
        }
        if (s.visualizer != VisualizerStyle.OFF) {
            item { SliderRow(stringResource(R.string.settings_viz_intensity, s.visualizerIntensity), s.visualizerIntensity, 0.3f..2f, 0) { v -> vm.update { it.copy(visualizerIntensity = v) } } }
            item { SliderRow(stringResource(R.string.settings_viz_sensitivity, s.visualizerSensitivity), s.visualizerSensitivity, 0.5f..3f, 0) { v -> vm.update { it.copy(visualizerSensitivity = v) } } }
            item { SliderRow(stringResource(R.string.settings_viz_smoothing, s.visualizerSmoothing), s.visualizerSmoothing, 0f..0.9f, 0) { v -> vm.update { it.copy(visualizerSmoothing = v) } } }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.settings_viz_color), Modifier.padding(end = 4.dp))
                    val vizColors = listOf(0L) + ACCENTS
                    val vizLabel = stringResource(R.string.settings_viz_color)
                    vizColors.forEachIndexed { i, a ->
                        ColorDot(if (a == 0L) MaterialTheme.colorScheme.primary else Color(a), 30.dp, s.visualizerColor == a, stringResource(R.string.a11y_color_n, vizLabel, i + 1, vizColors.size)) { vm.update { it.copy(visualizerColor = a) } }
                    }
                }
            }
            item { Text(stringResource(R.string.settings_viz_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(horizontal = 20.dp)) }
        }

        item { SectionTitle(stringResource(R.string.settings_storage)) }
        item { SliderRow(stringResource(R.string.settings_cache_limit, s.cacheLimitMb), s.cacheLimitMb.toFloat(), 256f..8192f, 30) { v -> vm.update { it.copy(cacheLimitMb = (v / 256).toInt() * 256) } } }
        item {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.lab_cache, Formatter.formatShortFileSize(ctx, cache)), Modifier.weight(1f))
                OutlinedButton(onClick = vm::clearCache) { Text(stringResource(R.string.lab_clear_cache)) }
            }
        }

        item { SectionTitle(stringResource(R.string.cover_section)) }
        item { ToggleRow(stringResource(R.string.settings_cover_auto), coverAuto, vm::setCoverAuto) }
        item { ToggleRow(stringResource(R.string.settings_cover_wifi), wifiOnly, vm::setCoverWifiOnly) }

        item { SectionTitle(stringResource(R.string.settings_about)) }
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                KbHorizontalLogo()
                Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                Text(stringResource(R.string.settings_privacy_summary), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.settings_licenses_summary), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    // Toda la fila es el interruptor: TalkBack lee la etiqueta y el estado, y la zona táctil es la fila entera.
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 20.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(value, onCheckedChange = null)
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Slider(value, onChange, valueRange = range, steps = steps)
    }
}

/** Idioma de la interfaz: el del teléfono, español, inglés o portugués. */
@Composable
private fun LanguageRow() {
    val ctx = LocalContext.current
    var current by remember { mutableStateOf(AppLanguage.current(ctx)) }
    val options = listOf("" to stringResource(R.string.lang_system)) + AppLanguage.OPTIONS
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (tag, label) ->
            FilterChip(
                selected = current == tag,
                onClick = {
                    if (current != tag) {
                        current = tag
                        if (AppLanguage.set(ctx, tag)) (ctx as? android.app.Activity)?.recreate()
                    }
                },
                label = { Text(label) },
                modifier = Modifier.testTag("lang_" + tag.ifEmpty { "system" }),
            )
        }
    }
}

/** Muestra de color tocable: el círculo se ve chico pero la zona táctil mide 48 dp y el lector de pantalla la nombra. */
@Composable
private fun ColorDot(color: Color, dot: androidx.compose.ui.unit.Dp, selected: Boolean, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clickable(role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(dot).background(color, CircleShape).border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onBackground, CircleShape))
    }
}

/** Perfil de rendimiento (§25): automático, ahorro, equilibrado o alta calidad, con lo que realmente cambia. */
@Composable
private fun PerformanceRow(vm: SettingsViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val plan by vm.performance.collectAsStateWithLifecycle()
    val names = mapOf(
        PerformanceProfile.SAVER to stringResource(R.string.perf_saver),
        PerformanceProfile.BALANCED to stringResource(R.string.perf_balanced),
        PerformanceProfile.QUALITY to stringResource(R.string.perf_quality),
    )
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PerformanceProfile.entries.forEach { p ->
                val label = if (p == PerformanceProfile.AUTO) stringResource(R.string.perf_auto, names.getValue(plan.profile)) else names.getValue(p)
                FilterChip(s.performance == p, onClick = { vm.update { it.copy(performance = p) } }, label = { Text(label) }, modifier = Modifier.testTag("perf_" + p.name))
            }
        }
        Text(
            stringResource(R.string.perf_summary, plan.synthesisThreads, (plan.bufferAheadMs / 1000).toInt()) +
                if (plan.reduceMotion) " · " + stringResource(R.string.perf_less_motion) else "",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp).testTag("perf_summary"),
        )
    }
}
