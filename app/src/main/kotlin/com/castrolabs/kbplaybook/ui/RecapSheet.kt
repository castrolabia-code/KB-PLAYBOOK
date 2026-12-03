package com.castrolabs.kbplaybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.engine.summary.RecapScope
import com.castrolabs.kbplaybook.narration.NowPlaying

/**
 * KB Smart Recap (§19). Resumen **extractivo**: frases textuales del libro elegidas automáticamente; no es texto
 * generado. Por defecto solo usa lo ya escuchado (sin spoilers). Cada frase lleva al punto del libro donde está.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecapSheet(vm: PlayerViewModel) {
    val state by vm.recap.collectAsStateWithLifecycle()
    val (scope, sections) = state ?: return
    ModalBottomSheet(onDismissRequest = vm::closeRecap) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.recap_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.recap_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(scope == RecapScope.LISTENED, { vm.buildRecap(RecapScope.LISTENED) }, label = { Text(stringResource(R.string.recap_listened)) })
                FilterChip(scope == RecapScope.CHAPTER_SO_FAR, { vm.buildRecap(RecapScope.CHAPTER_SO_FAR) }, label = { Text(stringResource(R.string.recap_chapter_so_far)) })
                FilterChip(scope == RecapScope.FULL_CHAPTER, { vm.buildRecap(RecapScope.FULL_CHAPTER) }, label = { Text(stringResource(R.string.recap_full_chapter)) })
            }
            if (scope == RecapScope.FULL_CHAPTER) Text(stringResource(R.string.recap_spoiler), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            if (sections.isEmpty()) Text(stringResource(R.string.recap_empty), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp))
            else Button(onClick = vm::listenRecap, modifier = Modifier.padding(vertical = 4.dp)) { Text(stringResource(R.string.recap_listen)) }
        }
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            sections.forEach { s ->
                item(key = "t${s.chapter}") {
                    Text(
                        s.title.ifBlank { stringResource(R.string.player_bookmark_chapter, s.chapter + 1) },
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
                items(s.picks, key = { "p${it.sentence.index}" }) { p ->
                    Text(
                        "“" + p.sentence.text + "”",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clickable { vm.goToSegment(p.sentence.index); vm.closeRecap() }
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/** Aviso al retomar un libro tras varios días sin escucharlo. */
@Composable
fun ResumeRecapBanner(now: NowPlaying, onRecap: () -> Unit, onDismiss: () -> Unit) {
    val days = (now.resumeGapMs / 86_400_000L).toInt()
    if (days < 3 || now.isAudioBook || now.segments.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(pluralStringResource(R.plurals.recap_resume_hint, days, days), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        TextButton(onClick = onRecap) { Text(stringResource(R.string.recap_short)) }
        TextButton(onClick = onDismiss) { Text("✕") }
    }
}
