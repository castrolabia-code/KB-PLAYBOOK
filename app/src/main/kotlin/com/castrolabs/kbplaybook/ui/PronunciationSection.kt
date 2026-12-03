package com.castrolabs.kbplaybook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.KbApp
import com.castrolabs.kbplaybook.R

/** Diccionario de pronunciación: cómo leer abreviaturas, nombres o palabras que el motor pronuncia mal. */
@Composable
fun PronunciationSection() {
    val graph = (LocalContext.current.applicationContext as KbApp).graph
    val dict by graph.pronunciation.dictionary.collectAsStateWithLifecycle()
    var word by rememberSaveable { mutableStateOf("") }
    var sayAs by rememberSaveable { mutableStateOf("") }
    var failed by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).testTag("pronunciation"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.pron_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(word, { word = it; failed = false }, label = { Text(stringResource(R.string.pron_word)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(sayAs, { sayAs = it; failed = false }, label = { Text(stringResource(R.string.pron_say_as)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = word.isNotBlank(), onClick = {
                if (graph.pronunciation.put(word, sayAs)) { word = ""; sayAs = "" } else failed = true
            }) { Text(stringResource(R.string.pron_add)) }
            TextButton(enabled = word.isNotBlank() && sayAs.isNotBlank(), onClick = { graph.playback.playText(sayAs.trim()) }) {
                Text(stringResource(R.string.pron_try))
            }
        }
        if (failed) Text(stringResource(R.string.pron_invalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (dict.entries.isEmpty()) {
            Text(stringResource(R.string.pron_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        dict.entries.forEach { e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${e.word}  →  ${e.sayAs.ifEmpty { stringResource(R.string.pron_silent) }}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { graph.playback.playText(e.word) }) { Text(stringResource(R.string.voicelab_listen)) }
                TextButton(onClick = { graph.pronunciation.remove(e.word) }) { Text(stringResource(R.string.pron_remove)) }
            }
        }
    }
}
