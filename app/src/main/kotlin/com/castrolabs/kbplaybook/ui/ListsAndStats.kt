package com.castrolabs.kbplaybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.database.PlaylistWithCount
import com.castrolabs.kbplaybook.core.design.KbPalette
import com.castrolabs.kbplaybook.library.BookCover
import com.castrolabs.kbplaybook.library.TextInputDialog
import com.castrolabs.kbplaybook.library.authorsOf
import com.castrolabs.kbplaybook.narration.StatsSummary

/** "3 h 20 min", "12 min", "0 min". */
@Composable
fun listenedText(ms: Long): String {
    val min = ms / 60_000
    return if (min >= 60) stringResource(R.string.stats_hm, min / 60, min % 60) else stringResource(R.string.stats_m, min)
}

/** Tarjeta de estadísticas de escucha en Inicio; abre el detalle. */
@Composable
fun ListeningStatsCard(s: StatsSummary, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface).clickable(onClick = onOpen).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.stats_title).uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.stats_today, listenedText(s.todayMs)), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.stats_week, listenedText(s.weekMs)) + " · " + pluralStringResource(R.plurals.stats_streak, s.streakDays, s.streakDays),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DayBars(s.last14, Modifier.width(120.dp).height(40.dp))
    }
}

/** Barras de los últimos 14 días (sin librerías de gráficos). */
@Composable
fun DayBars(values: List<Long>, modifier: Modifier) {
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val chartLabel = stringResource(R.string.stats_last14)
    Row(modifier.semantics { contentDescription = chartLabel }, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        values.forEach { v ->
            Box(
                Modifier.weight(1f).fillMaxHeight((v.toFloat() / max).coerceIn(0.04f, 1f))
                    .background(if (v > 0) KbPalette.Gold else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsSheet(vm: HomeViewModel, onDismiss: () -> Unit) {
    val s by vm.listening.collectAsStateWithLifecycle()
    val top by vm.topBooks.collectAsStateWithLifecycle()
    val lib by vm.stats.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Text(stringResource(R.string.stats_title), style = MaterialTheme.typography.headlineSmall)
            s?.let { st ->
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Metric(listenedText(st.todayMs), stringResource(R.string.stats_label_today), Modifier.weight(1f))
                    Metric(listenedText(st.weekMs), stringResource(R.string.stats_label_week), Modifier.weight(1f))
                    Metric(listenedText(st.totalMs), stringResource(R.string.stats_label_total), Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Metric(st.streakDays.toString(), stringResource(R.string.stats_label_streak), Modifier.weight(1f))
                    Metric(st.bestStreak.toString(), stringResource(R.string.stats_label_best), Modifier.weight(1f))
                    Metric((lib?.finished ?: 0).toString(), stringResource(R.string.lib_filter_finished), Modifier.weight(1f))
                }
                Text(stringResource(R.string.stats_last14), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
                DayBars(st.last14, Modifier.fillMaxWidth().height(80.dp))
            }
            if (top.isNotEmpty()) {
                Text(stringResource(R.string.stats_top), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
                top.forEach { t ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(t.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listenedText(t.ms), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Text(stringResource(R.string.stats_privacy), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 16.dp))
        }
    }
}

@Composable
private fun Metric(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = KbPalette.Gold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** Fila de listas en Inicio. */
@Composable
fun PlaylistsRow(lists: List<PlaylistWithCount>, onOpen: (PlaylistWithCount) -> Unit, onNew: () -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(lists, key = { it.id }) { p ->
            AssistChip(onClick = { onOpen(p) }, label = { Text(if (p.smartQuery != null) "✦ ${p.name}" else "${p.name} · ${p.count}") })
        }
        item { TextButton(onClick = onNew) { Text(stringResource(R.string.list_new)) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistSheet(vm: HomeViewModel, onPlayed: () -> Unit) {
    val open by vm.openList.collectAsStateWithLifecycle()
    val (p, books) = open ?: return
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val smart = p.smartQuery != null
    ModalBottomSheet(onDismissRequest = vm::closePlaylist) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text(p.name, style = MaterialTheme.typography.headlineSmall)
            Text(
                if (smart) stringResource(R.string.list_smart_hint) else pluralStringResource(R.plurals.list_count, books.size, books.size),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.playPlaylist(); onPlayed() }, enabled = books.isNotEmpty()) { Text(stringResource(R.string.list_play_all)) }
                TextButton(onClick = { renaming = true }) { Text(stringResource(R.string.lib_rename)) }
                TextButton(onClick = { deleting = true }) { Text(stringResource(R.string.list_delete)) }
            }
            if (books.isEmpty()) Text(stringResource(R.string.list_empty), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 16.dp))
        }
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            itemsIndexed(books, key = { _, b -> b.id }) { i, b ->
                Row(Modifier.fillMaxWidth().clickable { vm.playPlaylist(i); onPlayed() }.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(28.dp))
                    BookCover(b, Modifier.width(36.dp).aspectRatio(2f / 3f))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(b.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(authorsOf(b), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    if (!smart) {
                        TextButton(onClick = { vm.moveInPlaylist(i, -1) }, enabled = i > 0) { Text("↑") }
                        TextButton(onClick = { vm.moveInPlaylist(i, 1) }, enabled = i < books.size - 1) { Text("↓") }
                        TextButton(onClick = { vm.removeFromPlaylist(b.id) }) { Text("✕") }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    if (renaming) TextInputDialog(stringResource(R.string.lib_rename), p.name, { renaming = false }) { vm.renamePlaylist(it) }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.list_delete_confirm, p.name)) },
        text = { Text(stringResource(R.string.list_delete_hint)) },
        confirmButton = { TextButton(onClick = { vm.deletePlaylist(); deleting = false }) { Text(stringResource(R.string.list_delete)) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.lib_cancel)) } },
    )
}
