package com.castrolabs.kbplaybook.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.engine.text.DecimalStyle
import com.castrolabs.kbplaybook.engine.text.DollarReading
import com.castrolabs.kbplaybook.engine.text.NormRule
import com.castrolabs.kbplaybook.engine.text.SpeechNormalizer

/**
 * KB Smart Pronunciation (Fase 9.1): reglas de lectura de números, fechas, unidades y abreviaturas, con una prueba
 * en vivo que muestra exactamente el texto que recibirá la voz. Todo local, sin conexión.
 */
@Composable
fun SmartPronunciationSection() {
    val graph = (LocalContext.current.applicationContext as KbApp).graph
    val options by graph.normalizerSettings.options.collectAsStateWithLifecycle()
    val sample = stringResource(R.string.kn_sample)
    var text by rememberSaveable { mutableStateOf(sample) }
    val normalizer = remember(options) { SpeechNormalizer(options) }
    val result = remember(text, normalizer) { normalizer.normalize(text).text }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).testTag("smart_pronunciation"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.kn_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(text, { text = it }, label = { Text(stringResource(R.string.kn_try_label)) }, modifier = Modifier.fillMaxWidth().testTag("kn_input"))
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text(stringResource(R.string.kn_result), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(result, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("kn_output"))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = text.isNotBlank(), onClick = { graph.playback.playText(text.trim()) }) { Text(stringResource(R.string.kn_listen)) }
            TextButton(onClick = { graph.normalizerSettings.reset() }) { Text(stringResource(R.string.kn_reset)) }
        }

        Text(stringResource(R.string.kn_decimal), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(DecimalStyle.AUTO to R.string.kn_decimal_auto, DecimalStyle.COMMA to R.string.kn_decimal_comma, DecimalStyle.DOT to R.string.kn_decimal_dot).forEach { (v, label) ->
                FilterChip(selected = options.decimalStyle == v, onClick = { graph.normalizerSettings.update { it.copy(decimalStyle = v) } },
                    label = { Text(stringResource(label)) }, modifier = Modifier.testTag("kn_decimal_${v.name}"))
            }
        }
        Text(stringResource(R.string.kn_dollar), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(DollarReading.NUMBER_ONLY to R.string.kn_dollar_number, DollarReading.PESOS to R.string.kn_dollar_pesos, DollarReading.DOLLARS to R.string.kn_dollar_dollars).forEach { (v, label) ->
                FilterChip(selected = options.dollar == v, onClick = { graph.normalizerSettings.update { it.copy(dollar = v) } },
                    label = { Text(stringResource(label)) }, modifier = Modifier.testTag("kn_dollar_${v.name}"))
            }
        }
        SwitchRow(stringResource(R.string.kn_first_ordinal), options.firstOfMonthOrdinal, "kn_first") { on ->
            graph.normalizerSettings.update { it.copy(firstOfMonthOrdinal = on) }
        }
        Text(stringResource(R.string.kn_rules), style = MaterialTheme.typography.titleSmall)
        NormRule.entries.forEach { rule ->
            SwitchRow(stringResource(ruleLabel(rule)), rule in options.enabled, "kn_rule_${rule.name}") { on ->
                graph.normalizerSettings.update { o -> o.copy(enabled = if (on) o.enabled + rule else o.enabled - rule) }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, value: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        // Toda la fila es el interruptor: TalkBack lee el nombre de la regla y su estado.
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = value, role = Role.Switch, onValueChange = onChange).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = value, onCheckedChange = null)
    }
}

private fun ruleLabel(r: NormRule): Int = when (r) {
    NormRule.ABBREVIATIONS -> R.string.kn_rule_abbreviations
    NormRule.ACRONYMS -> R.string.kn_rule_acronyms
    NormRule.URLS -> R.string.kn_rule_urls
    NormRule.PHONES -> R.string.kn_rule_phones
    NormRule.DATES -> R.string.kn_rule_dates
    NormRule.TIMES -> R.string.kn_rule_times
    NormRule.CURRENCY -> R.string.kn_rule_currency
    NormRule.PERCENT -> R.string.kn_rule_percent
    NormRule.UNITS -> R.string.kn_rule_units
    NormRule.ROMAN -> R.string.kn_rule_roman
    NormRule.ORDINALS -> R.string.kn_rule_ordinals
    NormRule.RANGES -> R.string.kn_rule_ranges
    NormRule.FRACTIONS -> R.string.kn_rule_fractions
    NormRule.DECIMALS -> R.string.kn_rule_decimals
    NormRule.NEGATIVES -> R.string.kn_rule_negatives
    NormRule.CODES -> R.string.kn_rule_codes
    NormRule.CARDINALS -> R.string.kn_rule_cardinals
}
