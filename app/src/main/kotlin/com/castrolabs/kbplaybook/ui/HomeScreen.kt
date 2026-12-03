package com.castrolabs.kbplaybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.database.BookEntity
import com.castrolabs.kbplaybook.core.design.KbPalette
import com.castrolabs.kbplaybook.library.BookCover
import com.castrolabs.kbplaybook.library.authorsOf
import com.castrolabs.kbplaybook.library.durationText

@Composable
fun HomeScreen(vm: HomeViewModel, onPlay: (String) -> Unit, onOpenLibrary: () -> Unit, onOpenCollection: (Long) -> Unit, onOpenPlayer: () -> Unit = {}, modifier: Modifier = Modifier) {
    val cont by vm.continueListening.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val finished by vm.finished.collectAsStateWithLifecycle()
    val recommended by vm.recommended.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val listening by vm.listening.collectAsStateWithLifecycle()
    val lists by vm.playlists.collectAsStateWithLifecycle()
    var statsOpen by remember { mutableStateOf(false) }
    var newList by remember { mutableStateOf(false) }

    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.statusBars), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { KbHorizontalLogo(Modifier.padding(start = 20.dp, top = 20.dp, bottom = 12.dp)) }
        if ((stats?.total ?: 0) == 0) {
            item {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.home_welcome), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.books_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onOpenLibrary) { Text(stringResource(R.string.books_import)) }
                }
            }
            return@LazyColumn
        }
        cont.firstOrNull()?.let { hero -> item { HeroCard(hero, onPlay) } }
        stats?.let { s ->
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(s.total.toString(), stringResource(R.string.home_stat_books), Modifier.weight(1f))
                    StatTile(s.listening.toString(), stringResource(R.string.lib_filter_listening), Modifier.weight(1f))
                    StatTile(s.finished.toString(), stringResource(R.string.lib_filter_finished), Modifier.weight(1f))
                    StatTile(s.favorites.toString(), stringResource(R.string.lib_filter_favorites), Modifier.weight(1f))
                }
            }
        }
        listening?.let { s -> if (s.totalMs > 0) item { ListeningStatsCard(s) { statsOpen = true } } }
        shelf(R.string.home_continue, cont.drop(1), onPlay)
        item { SectionTitle(stringResource(R.string.list_title)) }
        item { PlaylistsRow(lists, onOpen = vm::openPlaylist, onNew = { newList = true }) }
        shelf(R.string.home_recommended, recommended, onPlay)
        shelf(R.string.home_recent, recent, onPlay)
        shelf(R.string.lib_filter_favorites, favs, onPlay)
        shelf(R.string.lib_filter_finished, finished, onPlay)
        if (collections.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.home_collections)) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(collections, key = { it.id }) { c -> AssistChip(onClick = { onOpenCollection(c.id) }, label = { Text("${c.name} · ${c.count}") }) }
                }
            }
        }
    }
    if (statsOpen) StatsSheet(vm) { statsOpen = false }
    PlaylistSheet(vm, onPlayed = { vm.closePlaylist(); onOpenPlayer() })
    if (newList) com.castrolabs.kbplaybook.library.TextInputDialog(stringResource(R.string.list_new), "", { newList = false }) { vm.createPlaylist(it) }
}

private fun androidx.compose.foundation.lazy.LazyListScope.shelf(title: Int, books: List<BookEntity>, onPlay: (String) -> Unit) {
    if (books.isEmpty()) return
    item { SectionTitle(androidx.compose.ui.res.stringResource(title)) }
    item {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(books, key = { it.id }) { b ->
                Column(Modifier.width(112.dp).clickable { onPlay(b.id) }) {
                    BookCover(b, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
                    Text(b.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    if (b.progress > 0f) LinearProgressIndicator(progress = { b.progress }, Modifier.fillMaxWidth().padding(top = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun HeroCard(b: BookEntity, onPlay: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(24.dp))
            .background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surface)))
            .clickable { onPlay(b.id) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(b, Modifier.width(96.dp).aspectRatio(2f / 3f))
        Column(Modifier.padding(start = 16.dp).weight(1f)) {
            Text(stringResource(R.string.home_continue).uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(b.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(authorsOf(b), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { b.progress }, Modifier.fillMaxWidth())
            Text(stringResource(R.string.home_progress, (b.progress * 100).toInt(), durationText(b.estimatedDurationMs)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        }
        Box(Modifier.padding(start = 8.dp)) { PlayPauseButton(false, 56.dp) { onPlay(b.id) } }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = KbPalette.Gold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

