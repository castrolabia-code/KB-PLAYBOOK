package com.castrolabs.kbplaybook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog

/**
 * Voz para los diálogos: otra voz del mismo paquete que la del narrador (cambiar de paquete en cada diálogo obligaría a
 * recargar el modelo). Los diálogos se detectan por raya o por comillas « » “ ” balanceadas.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DialogueVoiceSection(narratorId: String?) {
    val graph = (LocalContext.current.applicationContext as KbApp).graph
    var selected by remember { mutableStateOf(graph.voiceSettings.dialogueVoiceId) }
    val narrator = narratorId?.let(VoiceCatalog::voice)
    val options = narrator?.let { n -> VoiceCatalog.voices.filter { it.packId == n.packId && it.id != n.id } }.orEmpty()
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).testTag("dialogue"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.dlg_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (narrator == null || options.isEmpty()) {
            Text(stringResource(R.string.dlg_unavailable), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        val active = selected?.takeIf { id -> options.any { it.id == id } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(active == null, onClick = { graph.voiceSettings.dialogueVoiceId = null; selected = null },
                label = { Text(stringResource(R.string.dlg_same)) })
            options.forEach { v ->
                FilterChip(active == v.id, onClick = { graph.voiceSettings.dialogueVoiceId = v.id; selected = v.id },
                    label = { Text(v.displayName) })
            }
        }
        if (active != null) {
            Row {
                TextButton(onClick = { graph.playback.playText(SAMPLE) }) { Text(stringResource(R.string.dlg_try)) }
            }
        }
    }
}

/** Texto de prueba sintético con narración y diálogo. */
private const val SAMPLE = "—¿Seguimos leyendo esta noche? —preguntó Ana, cerrando la ventana—. Todavía faltan doce páginas."
