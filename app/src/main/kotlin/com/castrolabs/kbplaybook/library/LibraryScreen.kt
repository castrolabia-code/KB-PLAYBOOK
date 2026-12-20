package com.castrolabs.kbplaybook.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.AssistChip
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.database.BookEntity
import com.castrolabs.kbplaybook.core.database.ReadingState
import com.castrolabs.kbplaybook.core.database.SortField
import com.castrolabs.kbplaybook.core.design.KbPalette
import kotlin.math.absoluteValue

@Composable
fun LibraryScreen(vm: LibraryViewModel, onListen: (String) -> Unit, modifier: Modifier = Modifier, onRead: (String) -> Unit = {}) {
  androidx.compose.runtime.CompositionLocalProvider(LocalReadBook provides onRead) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val languages by vm.languages.collectAsStateWithLifecycle()
    val importing by vm.importing.collectAsStateWithLifecycle()
    val books = vm.books.collectAsLazyPagingItems()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.import(it) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(vm::importFolder) }
    var dialog by remember { mutableStateOf<LibraryDialog?>(null) }
    val searchFocus = remember { FocusRequester() }
    var focusSearch by remember { mutableStateOf(false) }
    LaunchedEffect(focusSearch) { if (focusSearch) { runCatching { searchFocus.requestFocus() }; focusSearch = false } }

    var options by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.statusBars)) {
        // Arriba, poco y fijo: título, búsqueda y una sola fila de botones. El resto de la pantalla es para los libros.
        if (ui.selecting) {
            SelectionBar(ui, vm, visibleIds = { books.itemSnapshotList.items.map { it.id } }, onDialog = { dialog = it })
        } else {
            LibraryHeader(stats?.total ?: 0, stats?.listening ?: 0, onImport = { picker.launch(BookStore.IMPORT_MIME_TYPES) })
        }
        importing?.let { ImportBanner(it, vm) }
        if (ui.coverConsentPending && (stats?.total ?: 0) > 0) CoverConsentCard(vm)
        ui.coverBatch?.let { CoverBatchBanner(it, vm) }
        OutlinedTextField(
            value = ui.search,
            onValueChange = vm::setSearch,
            placeholder = { Text(stringResource(R.string.lib_search_hint)) },
            singleLine = true,
            trailingIcon = { if (ui.search.isNotEmpty()) TextButton(onClick = { vm.setSearch("") }) { Text("✕") } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(searchFocus).testTag("library_search"),
            shape = RoundedCornerShape(24.dp),
        )
        val filters = (if (ui.quick != QuickFilter.ALL) 1 else 0) + (if (ui.language != null) 1 else 0) + (if (ui.collectionId != null) 1 else 0)
        ViewControls(ui, vm, total = stats?.total ?: 0, filters = filters, onAll = { vm.showAll(); focusSearch = true }, onOptions = { options = true })
        if (filters > 0 || ui.search.isNotBlank()) {
            Text(
                stringResource(R.string.lib_filtered_note),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { vm.showAll() }.padding(horizontal = 20.dp).wrapContentHeight(Alignment.CenterVertically),
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (books.itemCount == 0 && (stats?.total ?: 0) == 0) {
                EmptyLibrary(onImport = { picker.launch(BookStore.IMPORT_MIME_TYPES) })
            } else if (ui.view == LibraryView.SHELVES) {
                ShelvesView(vm, ui) { dialog = it }
            } else if (ui.view == LibraryView.LIST) {
                BookList(books, ui, vm) { dialog = it }
            } else {
                BookGrid(books, ui, vm, coversOnly = ui.view == LibraryView.COVERS) { dialog = it }
            }
        }
    }
    if (options) {
        LibraryOptionsSheet(
            ui, vm, languages, collections,
            onFolder = { folderPicker.launch(null) },
            onDialog = { dialog = it },
            dismiss = { options = false },
        )
    }

    if (ui.detailId != null) BookDetailSheet(vm, onListen = { id -> vm.openDetail(null); onListen(id) })
    ui.coverSearch?.let { CoverSearchDialog(it, vm) }
    dialog?.let { d -> LibraryDialogs(d, vm, collections.map { it.id to it.name }) { dialog = null } }
  }
}

/** Abrir un libro en el lector (lo da la pantalla principal). */
val LocalReadBook = androidx.compose.runtime.staticCompositionLocalOf<(String) -> Unit> { {} }

/** Los audiolibros no tienen texto para leer. */
fun readable(b: BookEntity) = b.format != "MP3" && b.format != "M4B"

sealed interface LibraryDialog {
    data class NewCollection(val addSelection: Boolean) : LibraryDialog
    data class RenameCollection(val id: Long, val name: String) : LibraryDialog
    data class DeleteCollection(val id: Long) : LibraryDialog
    data object AddToCollection : LibraryDialog
    data object AddToPlaylist : LibraryDialog
    data object SaveSmartList : LibraryDialog
    data object Tag : LibraryDialog
    data object Genre : LibraryDialog
    data object ConfirmRemove : LibraryDialog
    data class BookToCollection(val id: String) : LibraryDialog
    data class RenameBook(val id: String, val title: String) : LibraryDialog
    data class RemoveBook(val id: String, val title: String) : LibraryDialog
}

@Composable
private fun ChipsRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun quickLabel(q: QuickFilter) = stringResource(
    when (q) {
        QuickFilter.ALL -> R.string.lib_filter_all
        QuickFilter.LISTENING -> R.string.lib_filter_listening
        QuickFilter.PENDING -> R.string.lib_filter_pending
        QuickFilter.FINISHED -> R.string.lib_filter_finished
        QuickFilter.FAVORITES -> R.string.lib_filter_favorites
    },
)

@Composable
private fun LibraryHeader(total: Int, listening: Int, onImport: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.lib_title), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(
                pluralStringResource(R.plurals.lib_count, total, total) + " · " + stringResource(R.string.lib_listening_count, listening),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Button(onClick = onImport) { Text(stringResource(R.string.books_import)) }
    }
}

@Composable
private fun ImportOptions(ui: LibraryUi, vm: LibraryViewModel, onFolder: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onFolder) { Text(stringResource(R.string.lib_import_folder)) }
        Spacer(Modifier.weight(1f))
        FilterChip(
            selected = !ui.copyFiles,
            onClick = { vm.setCopyFiles(!ui.copyFiles) },
            label = { Text(stringResource(if (ui.copyFiles) R.string.lib_mode_copy else R.string.lib_mode_reference)) },
        )
    }
    if (ui.missingCount > 0) {
        Text(
            pluralStringResource(R.plurals.lib_missing, ui.missingCount, ui.missingCount),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
    ui.relinkResult?.let { ok ->
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (ok) R.string.lib_relink_ok else R.string.lib_relink_fail), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = vm::clearRelinkResult) { Text(stringResource(R.string.books_ok)) }
        }
    }
}

@Composable
private fun ImportBanner(imp: ImportUi, vm: LibraryViewModel) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        when {
            imp.running -> {
                Text(
                    when {
                        imp.totalPages > 0 && imp.ocr -> stringResource(R.string.books_ocr_pages, imp.page, imp.totalPages)
                        imp.totalPages > 0 -> stringResource(R.string.books_reading_pages, imp.page, imp.totalPages)
                        imp.count > 1 -> stringResource(R.string.lib_importing_n, imp.current, imp.count)
                        else -> stringResource(R.string.books_importing)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (imp.totalPages > 0) LinearProgressIndicator(progress = { imp.page.toFloat() / imp.totalPages }, Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            imp.error != null -> {
                Text(importErrorText(imp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (imp.canRetryWithOcr) Button(onClick = vm::retryOcr) { Text(stringResource(R.string.books_ocr_retry)) }
                    TextButton(onClick = vm::dismissImport) { Text(stringResource(R.string.books_ok)) }
                }
            }
            imp.count > 1 -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.lib_imported_n, imp.imported, imp.count), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = vm::dismissImport) { Text(stringResource(R.string.books_ok)) }
            }
        }
    }
}

/**
 * Una sola fila (desplazable) de botones: Todos, Ver, Orden, Filtros y Seleccionar. Cada uno abre su menú,
 * así la lista de libros ocupa casi toda la pantalla.
 */
@Composable
private fun ViewControls(ui: LibraryUi, vm: LibraryViewModel, total: Int, filters: Int, onAll: () -> Unit, onOptions: () -> Unit) {
    var viewMenu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    ChipsRow {
        AssistChip(onClick = onAll, label = { Text(stringResource(R.string.lib_all_books, total)) }, modifier = Modifier.testTag("all_books"))
        Box {
            AssistChip(
                onClick = { viewMenu = true },
                label = { Text(stringResource(R.string.lib_view_label) + " " + viewLabel(ui) + " ▾") },
                modifier = Modifier.testTag("view_menu"),
            )
            DropdownMenu(expanded = viewMenu, onDismissRequest = { viewMenu = false }) {
                listOf(LibraryView.COVERS, LibraryView.GRID, LibraryView.LIST).forEach { v ->
                    DropdownMenuItem(
                        text = { Text((if (ui.view == v) "✓ " else "    ") + stringResource(when (v) { LibraryView.COVERS -> R.string.lib_view_covers; LibraryView.GRID -> R.string.lib_view_grid; else -> R.string.lib_view_list })) },
                        onClick = { vm.setView(v); viewMenu = false },
                        modifier = Modifier.testTag("view_${v.name}"),
                    )
                }
                ShelfGroup.entries.forEach { g ->
                    DropdownMenuItem(
                        text = { Text((if (ui.view == LibraryView.SHELVES && ui.shelfGroup == g) "✓ " else "    ") + stringResource(R.string.lib_shelves_by, shelfGroupLabel(g))) },
                        onClick = { vm.setShelfGroup(g); vm.setView(LibraryView.SHELVES); viewMenu = false },
                        modifier = Modifier.testTag("shelf_${g.name}"),
                    )
                }
                androidx.compose.material3.HorizontalDivider()
                CoverSize.entries.forEach { c ->
                    DropdownMenuItem(
                        text = { Text((if (ui.coverSize == c) "✓ " else "    ") + stringResource(R.string.lib_cover_size, stringResource(when (c) { CoverSize.SMALL -> R.string.lib_size_s; CoverSize.MEDIUM -> R.string.lib_size_m; CoverSize.LARGE -> R.string.lib_size_l }))) },
                        onClick = { vm.setCoverSize(c); viewMenu = false },
                    )
                }
            }
        }
        Box {
            AssistChip(
                onClick = { sortMenu = true },
                label = { Text(sortLabel(ui.sort) + (if (ui.descending) " ↓" else " ↑") + " ▾") },
                modifier = Modifier.testTag("sort_menu"),
            )
            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                SortField.entries.forEach { s ->
                    DropdownMenuItem(text = { Text((if (s == ui.sort) "✓ " else "    ") + sortLabel(s)) }, onClick = { vm.setSort(s); sortMenu = false })
                }
                androidx.compose.material3.HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(if (ui.descending) R.string.lib_sort_asc else R.string.lib_sort_desc)) },
                    onClick = { vm.setDescending(!ui.descending); sortMenu = false },
                    modifier = Modifier.testTag("sort_direction"),
                )
            }
        }
        AssistChip(
            onClick = onOptions,
            label = { Text(stringResource(R.string.lib_filters) + if (filters > 0) " ($filters)" else "") },
            modifier = Modifier.testTag("filters"),
        )
        AssistChip(onClick = vm::startSelecting, label = { Text(stringResource(R.string.lib_select)) }, modifier = Modifier.testTag("select_mode"))
    }
}

@Composable
private fun viewLabel(ui: LibraryUi) = when (ui.view) {
    LibraryView.COVERS -> stringResource(R.string.lib_view_covers)
    LibraryView.GRID -> stringResource(R.string.lib_view_grid)
    LibraryView.LIST -> stringResource(R.string.lib_view_list)
    LibraryView.SHELVES -> stringResource(R.string.lib_view_shelves)
}

/** Filtros, colecciones e importación, en una hoja aparte para no tapar los libros. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryOptionsSheet(
    ui: LibraryUi, vm: LibraryViewModel, languages: List<String>, collections: List<com.castrolabs.kbplaybook.core.database.CollectionWithCount>,
    onFolder: () -> Unit, onDialog: (LibraryDialog) -> Unit, dismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = dismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(stringResource(R.string.lib_filters), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp))
            ChipsRow {
                QuickFilter.entries.forEach { q -> FilterChip(selected = ui.quick == q, onClick = { vm.setQuick(q) }, label = { Text(quickLabel(q)) }) }
            }
            if (languages.isNotEmpty()) ChipsRow {
                languages.forEach { l -> FilterChip(selected = ui.language == l, onClick = { vm.setLanguage(if (ui.language == l) null else l) }, label = { Text(l.uppercase()) }) }
            }
            Text(stringResource(R.string.lib_collections), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 20.dp, top = 12.dp))
            ChipsRow {
                collections.forEach { c ->
                    FilterChip(selected = ui.collectionId == c.id, onClick = { vm.setCollection(if (ui.collectionId == c.id) null else c.id) }, label = { Text("${c.name} · ${c.count}") })
                }
                TextButton(onClick = { onDialog(LibraryDialog.NewCollection(addSelection = false)) }) { Text(stringResource(R.string.lib_new_collection)) }
            }
            ui.collectionId?.let { id ->
                Row(Modifier.padding(horizontal = 12.dp)) {
                    TextButton(onClick = { onDialog(LibraryDialog.RenameCollection(id, collections.firstOrNull { it.id == id }?.name.orEmpty())) }) { Text(stringResource(R.string.lib_rename)) }
                    TextButton(onClick = { onDialog(LibraryDialog.DeleteCollection(id)) }) { Text(stringResource(R.string.lib_delete_collection)) }
                }
            }
            if (ui.search.isNotBlank() || ui.quick != QuickFilter.ALL || ui.language != null || ui.collectionId != null) {
                Row(Modifier.padding(horizontal = 12.dp)) {
                    TextButton(onClick = { onDialog(LibraryDialog.SaveSmartList) }) { Text(stringResource(R.string.list_save_smart)) }
                    TextButton(onClick = { vm.showAll() }) { Text(stringResource(R.string.lib_all_books_clear)) }
                }
            }
            Text(stringResource(R.string.lib_import_section), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 20.dp, top = 12.dp))
            ImportOptions(ui, vm, onFolder = { dismiss(); onFolder() })
            if (ui.coverBatch?.running != true) {
                TextButton(onClick = { vm.startCoverBatch(); dismiss() }, modifier = Modifier.padding(horizontal = 12.dp)) { Text(stringResource(R.string.cover_batch)) }
            }
        }
    }
}

@Composable
private fun sortLabel(s: SortField) = stringResource(
    when (s) {
        SortField.TITLE -> R.string.lib_sort_title
        SortField.AUTHOR -> R.string.lib_sort_author
        SortField.ADDED -> R.string.lib_sort_added
        SortField.LAST_PLAYED -> R.string.lib_sort_played
        SortField.PROGRESS -> R.string.lib_sort_progress
        SortField.DURATION -> R.string.lib_sort_duration
        SortField.YEAR -> R.string.lib_sort_year
        SortField.GENRE -> R.string.lib_sort_genre
        SortField.LANGUAGE -> R.string.lib_sort_language
    },
)

@Composable
private fun EmptyLibrary(onImport: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(stringResource(R.string.lib_empty_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.books_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onImport) { Text(stringResource(R.string.books_import)) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookGrid(books: LazyPagingItems<BookEntity>, ui: LibraryUi, vm: LibraryViewModel, coversOnly: Boolean, onDialog: (LibraryDialog) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(ui.coverSize.dp.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp).testTag("library_books"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(if (coversOnly) 12.dp else 16.dp),
    ) {
        items(books.itemCount, key = { i -> books.peek(i)?.id ?: i }) { i ->
            val book = books[i] ?: return@items
            val selected = book.id in ui.selection
            var menu by remember { mutableStateOf(false) }
            Column(
                Modifier.combinedClickable(
                    onClick = { if (ui.selecting) vm.toggleSelect(book.id) else vm.openDetail(book.id) },
                    onLongClick = { if (ui.selecting) vm.toggleSelect(book.id) else menu = true },
                ),
            ) {
                BookMenu(book, menu, { menu = false }, vm, onDialog)
                BookCover(book, Modifier.fillMaxWidth().aspectRatio(2f / 3f).semantics { contentDescription = book.title }, selected)
                if (!coversOnly) {
                    Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    Text(authorsOf(book), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (book.progress > 0f) LinearProgressIndicator(progress = { book.progress }, Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookList(books: LazyPagingItems<BookEntity>, ui: LibraryUi, vm: LibraryViewModel, onDialog: (LibraryDialog) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().testTag("library_books"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(books.itemCount, key = { i -> books.peek(i)?.id ?: i }) { i ->
            val book = books[i] ?: return@items
            val selected = book.id in ui.selection
            var menu by remember { mutableStateOf(false) }
            BookMenu(book, menu, { menu = false }, vm, onDialog)
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { if (ui.selecting) vm.toggleSelect(book.id) else vm.openDetail(book.id) },
                        onLongClick = { if (ui.selecting) vm.toggleSelect(book.id) else menu = true },
                    )
                    .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BookCover(book, Modifier.width(64.dp).aspectRatio(2f / 3f), selected)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(authorsOf(book), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Text(
                        "${book.format} · " + durationText(book.estimatedDurationMs) + if (book.favorite) " · ★" else "",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline,
                    )
                    if (book.progress > 0f) LinearProgressIndicator(progress = { book.progress }, Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun shelfGroupLabel(g: ShelfGroup) = stringResource(
    when (g) { ShelfGroup.AUTHOR -> R.string.lib_sort_author; ShelfGroup.GENRE -> R.string.lib_sort_genre; ShelfGroup.STATE -> R.string.lib_shelf_state; ShelfGroup.LANGUAGE -> R.string.lib_sort_language },
)

/**
 * Estantes virtuales: un estante por autor, género, estado o idioma, con las portadas en fila sobre una repisa.
 * Tocar abre la ficha; mantener apretado abre el menú del libro.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelvesView(vm: LibraryViewModel, ui: LibraryUi, onDialog: (LibraryDialog) -> Unit) {
    val books by vm.shelfBooks.collectAsStateWithLifecycle()
    val unknown = stringResource(
        when (ui.shelfGroup) { ShelfGroup.AUTHOR -> R.string.lib_shelf_no_author; ShelfGroup.GENRE -> R.string.lib_shelf_no_genre; else -> R.string.lib_shelf_no_data },
    )
    val listening = stringResource(R.string.lib_filter_listening)
    val pending = stringResource(R.string.lib_filter_pending)
    val finished = stringResource(R.string.lib_filter_finished)
    val shelves = remember(books, ui.shelfGroup, unknown) {
        Shelves.group(books, ui.shelfGroup, unknown) { when (it) { ReadingState.LISTENING -> listening; ReadingState.PENDING -> pending; ReadingState.FINISHED -> finished } }
    }
    val coverW = (ui.coverSize.dp * 0.8f).dp
    LazyColumn(Modifier.fillMaxSize().testTag("library_shelves"), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        if (books.size >= LibraryViewModel.SHELF_LIMIT) {
            item { Text(stringResource(R.string.lib_shelf_limit, LibraryViewModel.SHELF_LIMIT), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(horizontal = 16.dp)) }
        }
        items(shelves.size, key = { shelves[it].title }) { si ->
            val shelf = shelves[si]
            Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                Text(
                    shelf.title + "  ·  " + shelf.books.size,
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    items(shelf.books.size, key = { shelf.books[it].id }) { i ->
                        val book = shelf.books[i]
                        val selected = book.id in ui.selection
                        var menu by remember { mutableStateOf(false) }
                        Box(
                            Modifier.width(coverW).combinedClickable(
                                onClick = { if (ui.selecting) vm.toggleSelect(book.id) else vm.openDetail(book.id) },
                                onLongClick = { if (ui.selecting) vm.toggleSelect(book.id) else menu = true },
                            ),
                        ) {
                            BookCover(book, Modifier.fillMaxWidth().aspectRatio(2f / 3f).semantics { contentDescription = book.title }, selected)
                            BookMenu(book, menu, { menu = false }, vm, onDialog)
                        }
                    }
                }
                // Repisa: tabla dorada con sombra bajo las portadas.
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(8.dp)
                        .background(Brush.verticalGradient(listOf(KbPalette.Gold.copy(alpha = 0.55f), KbPalette.Gold.copy(alpha = 0.15f), Color.Transparent)), RoundedCornerShape(2.dp)),
                )
            }
        }
    }
}

/** Menú al mantener apretada una portada: colección, corregir título, borrar o seleccionar varios. */
@Composable
private fun BookMenu(book: BookEntity, expanded: Boolean, dismiss: () -> Unit, vm: LibraryViewModel, onDialog: (LibraryDialog) -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = dismiss, modifier = Modifier.testTag("book_menu")) {
        Text(book.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).widthIn(max = 260.dp))
        val read = LocalReadBook.current
        if (readable(book)) DropdownMenuItem(text = { Text(stringResource(R.string.reader_open)) }, onClick = { dismiss(); read(book.id) }, modifier = Modifier.testTag("menu_read"))
        DropdownMenuItem(text = { Text(stringResource(R.string.lib_add_to_collection)) }, onClick = { dismiss(); onDialog(LibraryDialog.BookToCollection(book.id)) }, modifier = Modifier.testTag("menu_collection"))
        DropdownMenuItem(text = { Text(stringResource(R.string.lib_book_rename)) }, onClick = { dismiss(); onDialog(LibraryDialog.RenameBook(book.id, book.title)) }, modifier = Modifier.testTag("menu_rename"))
        DropdownMenuItem(text = { Text(stringResource(R.string.books_delete), color = MaterialTheme.colorScheme.error) }, onClick = { dismiss(); onDialog(LibraryDialog.RemoveBook(book.id, book.title)) }, modifier = Modifier.testTag("menu_delete"))
        DropdownMenuItem(text = { Text(stringResource(R.string.lib_select_more)) }, onClick = { dismiss(); vm.toggleSelect(book.id) })
    }
}

fun authorsOf(book: BookEntity) = book.authors.split('\u001F').filter { it.isNotBlank() }.joinToString(", ")

@Composable
fun durationText(ms: Long): String {
    val minutes = (ms / 60_000).toInt()
    return if (minutes >= 60) stringResource(R.string.lib_duration_h, minutes / 60, minutes % 60) else stringResource(R.string.lib_duration_m, minutes)
}

/** Portada real o, si no hay, portada tipográfica generada (original, sin imágenes de terceros). */
@Composable
fun BookCover(book: BookEntity, modifier: Modifier, selected: Boolean = false) {
    val heightPx = with(LocalDensity.current) { 240.dp.roundToPx() }
    val image = CoverImages.rememberCover(book.coverPath, heightPx)
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .clip(shape)
            .border(if (selected) 3.dp else 0.5.dp, if (selected) KbPalette.Gold else KbPalette.Gold.copy(alpha = 0.25f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            TypographicCover(book.title, authorsOf(book))
        }
        if (book.missing) {
            Text(
                stringResource(R.string.lib_unavailable), color = KbPalette.Ivory, style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(MaterialTheme.colorScheme.error.copy(alpha = 0.85f)).padding(4.dp),
                textAlign = TextAlign.Center,
            )
        }
        if (book.favorite) {
            Text("★", color = KbPalette.Gold, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp), fontSize = 18.sp)
        }
        if (selected) {
            Box(Modifier.fillMaxSize().background(KbPalette.DeepBlack.copy(alpha = 0.35f)))
            Text("✓", color = KbPalette.Gold, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Portada generada: degradado determinista por título, filete dorado y tipografía serif. */
@Composable
fun TypographicCover(title: String, author: String) {
    val hue = (title.hashCode().absoluteValue % 360).toFloat()
    val top = Color.hsv(hue, 0.35f, 0.22f)
    val bottom = Color.hsv((hue + 30) % 360, 0.45f, 0.08f)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom))).padding(10.dp)) {
        Box(Modifier.fillMaxSize().border(0.8.dp, KbPalette.Gold.copy(alpha = 0.6f), RoundedCornerShape(4.dp)).padding(8.dp)) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    title, color = KbPalette.Champagne, style = MaterialTheme.typography.titleMedium.copy(fontFamily = MaterialTheme.typography.headlineSmall.fontFamily),
                    textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis,
                )
                Box(Modifier.width(24.dp).height(1.dp).background(KbPalette.Gold))
                Text(author, color = KbPalette.Gold, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
            }
        }
    }
}

@Composable
private fun SelectionBar(ui: LibraryUi, vm: LibraryViewModel, visibleIds: () -> List<String>, onDialog: (LibraryDialog) -> Unit) {
    var more by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 8.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val closeSelLabel = stringResource(R.string.a11y_close_selection)
            TextButton(onClick = vm::clearSelection, modifier = Modifier.semantics { contentDescription = closeSelLabel }) { Text("✕") }
            Text(
                if (ui.selection.isEmpty()) stringResource(R.string.lib_select_hint) else pluralStringResource(R.plurals.lib_selected, ui.selection.size, ui.selection.size),
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { vm.selectAll(visibleIds()) }, modifier = Modifier.testTag("select_all")) { Text(stringResource(R.string.lib_select_all)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onDialog(LibraryDialog.ConfirmRemove) },
                enabled = ui.selection.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                modifier = Modifier.testTag("delete_selected"),
            ) { Text(stringResource(R.string.books_delete)) }
            OutlinedButton(onClick = { vm.bulkFavorite(true) }, enabled = ui.selection.isNotEmpty()) { Text("★ " + stringResource(R.string.lib_filter_favorites)) }
            Box {
                TextButton(onClick = { more = true }, enabled = ui.selection.isNotEmpty()) { Text(stringResource(R.string.lib_actions) + " ▾") }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.lib_unfavorite)) }, onClick = { vm.bulkFavorite(false); more = false })
                    DropdownMenuItem(text = { Text(stringResource(R.string.lib_mark_finished)) }, onClick = { vm.bulkState(ReadingState.FINISHED); more = false })
                    DropdownMenuItem(text = { Text(stringResource(R.string.lib_mark_pending)) }, onClick = { vm.bulkState(ReadingState.PENDING); more = false })
                    DropdownMenuItem(text = { Text(stringResource(R.string.lib_add_to_collection)) }, onClick = { onDialog(LibraryDialog.AddToCollection); more = false })
                    DropdownMenuItem(text = { Text(stringResource(R.string.list_add_to)) }, onClick = { onDialog(LibraryDialog.AddToPlaylist); more = false })
                    if (ui.collectionId != null) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.lib_remove_from_collection)) }, onClick = { vm.bulkRemoveFromCollection(); more = false })
                    }
                    DropdownMenuItem(text = { Text(stringResource(R.string.lib_tag)) }, onClick = { onDialog(LibraryDialog.Tag); more = false })
                    DropdownMenuItem(text = { Text(stringResource(R.string.lib_set_genre)) }, onClick = { onDialog(LibraryDialog.Genre); more = false })
                }
            }
        }
    }
}

@Composable
private fun LibraryDialogs(d: LibraryDialog, vm: LibraryViewModel, collections: List<Pair<Long, String>>, dismiss: () -> Unit) {
    when (d) {
        is LibraryDialog.NewCollection -> TextInputDialog(stringResource(R.string.lib_new_collection), "", dismiss) { vm.createCollection(it, d.addSelection) }
        is LibraryDialog.RenameCollection -> TextInputDialog(stringResource(R.string.lib_rename), d.name, dismiss) { vm.renameCollection(d.id, it) }
        LibraryDialog.Tag -> TextInputDialog(stringResource(R.string.lib_tag), "", dismiss) { vm.bulkTag(it) }
        LibraryDialog.Genre -> TextInputDialog(stringResource(R.string.lib_set_genre), "", dismiss) { vm.bulkGenre(it) }
        is LibraryDialog.DeleteCollection -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.lib_delete_collection)) },
            text = { Text(stringResource(R.string.lib_delete_collection_note)) },
            confirmButton = { TextButton(onClick = { vm.deleteCollection(d.id); dismiss() }) { Text(stringResource(R.string.lib_delete_collection)) } },
            dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.lib_cancel)) } },
        )
        LibraryDialog.ConfirmRemove -> {
          val count = vm.ui.collectAsStateWithLifecycle().value.selection.size
          AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.books_delete)) },
            text = { Text(pluralStringResource(R.plurals.lib_delete_count, count, count) + "\n\n" + stringResource(R.string.books_delete_note)) },
            confirmButton = { TextButton(onClick = { vm.bulkRemove(); dismiss() }, modifier = Modifier.testTag("confirm_delete")) { Text(stringResource(R.string.books_delete)) } },
            dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.lib_cancel)) } },
          )
        }
        LibraryDialog.AddToPlaylist -> {
            val lists by vm.playlists.collectAsStateWithLifecycle()
            var naming by remember { mutableStateOf(false) }
            if (naming) TextInputDialog(stringResource(R.string.list_new), "", { naming = false; dismiss() }) { vm.createPlaylistWithSelection(it) }
            else AlertDialog(
                onDismissRequest = dismiss,
                title = { Text(stringResource(R.string.list_add_to)) },
                text = {
                    Column {
                        lists.filter { it.smartQuery == null }.forEach { p -> TextButton(onClick = { vm.bulkAddToPlaylist(p.id); dismiss() }) { Text(p.name) } }
                        TextButton(onClick = { dismiss() }) { Text(stringResource(R.string.lib_cancel)) }
                    }
                },
                confirmButton = { TextButton(onClick = { naming = true }) { Text(stringResource(R.string.list_new)) } },
            )
        }
        is LibraryDialog.RenameBook -> TextInputDialog(stringResource(R.string.lib_book_rename), d.title, dismiss) { vm.renameBook(d.id, it) }
        is LibraryDialog.RemoveBook -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.books_delete)) },
            text = { Text(d.title + "\n\n" + stringResource(R.string.books_delete_note)) },
            confirmButton = { TextButton(onClick = { vm.removeOne(d.id); dismiss() }, modifier = Modifier.testTag("confirm_delete")) { Text(stringResource(R.string.books_delete)) } },
            dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.lib_cancel)) } },
        )
        is LibraryDialog.BookToCollection -> {
            var naming by remember { mutableStateOf(false) }
            if (naming) TextInputDialog(stringResource(R.string.lib_new_collection), "", dismiss) { vm.createCollectionWithBook(it, d.id) }
            else AlertDialog(
                onDismissRequest = dismiss,
                title = { Text(stringResource(R.string.lib_add_to_collection)) },
                text = {
                    Column {
                        if (collections.isEmpty()) Text(stringResource(R.string.lib_no_collections), style = MaterialTheme.typography.bodyMedium)
                        collections.forEach { (id, name) -> TextButton(onClick = { vm.addBookToCollection(id, d.id); dismiss() }) { Text(name) } }
                    }
                },
                confirmButton = { TextButton(onClick = { naming = true }) { Text(stringResource(R.string.lib_new_collection)) } },
                dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.lib_cancel)) } },
            )
        }
        LibraryDialog.SaveSmartList -> TextInputDialog(stringResource(R.string.list_save_smart), "", dismiss) { vm.saveSmartList(it) }
        LibraryDialog.AddToCollection -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.lib_add_to_collection)) },
            text = {
                Column {
                    collections.forEach { (id, name) ->
                        TextButton(onClick = { vm.bulkAddToCollection(id); dismiss() }) { Text(name) }
                    }
                    TextButton(onClick = { dismiss() }) { Text(stringResource(R.string.lib_cancel)) }
                }
            },
            confirmButton = {
                var naming by remember { mutableStateOf(false) }
                if (naming) TextInputDialog(stringResource(R.string.lib_new_collection), "", { naming = false; dismiss() }) { vm.createCollection(it, addSelection = true) }
                TextButton(onClick = { naming = true }) { Text(stringResource(R.string.lib_new_collection)) }
            },
        )
    }
}

@Composable
internal fun TextInputDialog(title: String, initial: String, dismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onConfirm(text); dismiss() }, enabled = text.isNotBlank()) { Text(stringResource(R.string.books_ok)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.lib_cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookDetailSheet(vm: LibraryViewModel, onListen: (String) -> Unit) {
    val book by vm.detail.collectAsStateWithLifecycle()
    val tags by vm.detailTags.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = { vm.openDetail(null) }) {
        val b = book ?: return@ModalBottomSheet
        var title by remember(b.id) { mutableStateOf(b.title) }
        var authors by remember(b.id) { mutableStateOf(authorsOf(b)) }
        var genre by remember(b.id) { mutableStateOf(b.genre.orEmpty()) }
        var year by remember(b.id) { mutableStateOf(b.year?.toString().orEmpty()) }
        var language by remember(b.id) { mutableStateOf(b.language.orEmpty()) }
        var notes by remember(b.id) { mutableStateOf(b.notes.orEmpty()) }
        var newTag by remember(b.id) { mutableStateOf("") }
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 20.dp).testTag("book_detail"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(verticalAlignment = Alignment.Top) {
                    BookCover(b, Modifier.width(110.dp).aspectRatio(2f / 3f))
                    Column(Modifier.padding(start = 16.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(b.title, style = MaterialTheme.typography.headlineSmall)
                        Text(authorsOf(b), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${b.format} · " + pluralStringResource(R.plurals.books_chapters, b.chapterCount, b.chapterCount) + " · " +
                                stringResource(R.string.lib_estimated, durationText(b.estimatedDurationMs)),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline,
                        )
                        Button(onClick = { onListen(b.id) }) { Text(stringResource(if (b.progress > 0f) R.string.lib_continue else R.string.books_listen)) }
                        val read = LocalReadBook.current
                        if (readable(b)) OutlinedButton(onClick = { vm.openDetail(null); read(b.id) }, modifier = Modifier.testTag("detail_read")) { Text("📖 " + stringResource(R.string.reader_open)) }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { vm.saveDetail(b.copy(favorite = !b.favorite), "favorite") }) {
                        Text(if (b.favorite) "★ " + stringResource(R.string.lib_filter_favorites) else "☆ " + stringResource(R.string.lib_filter_favorites))
                    }
                    val ratingLabel = stringResource(R.string.a11y_rating, b.rating)
                    Row(Modifier.semantics { contentDescription = ratingLabel }) {
                        (1..5).forEach { n ->
                            val starLabel = stringResource(R.string.a11y_rating, n)
                            Box(
                                Modifier.size(44.dp, 48.dp).combinedClickableCompat { vm.saveDetail(b.copy(rating = if (b.rating == n) 0 else n), "rating") }
                                    .semantics { contentDescription = starLabel; selected = n <= b.rating },
                                contentAlignment = Alignment.Center,
                            ) { Text(if (n <= b.rating) "★" else "☆", fontSize = 24.sp, color = KbPalette.Gold) }
                        }
                    }
                }
            }
            if (b.missing) item { RelinkAction(b, vm) }
            if (b.format != "MP3" && b.format != "M4B") item { BookVoice(b, vm) }
            if (b.format != "MP3" && b.format != "M4B") item { PrepareAction(b, vm) }
            if (b.format != "MP3" && b.format != "M4B") item { ExportAction(b, vm) }
            item { CoverActions(b, vm) }
            b.synopsis?.let { s ->
                item {
                    Text(stringResource(R.string.lib_synopsis, b.synopsisSource ?: "—"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(s, style = MaterialTheme.typography.bodyMedium)
                }
            }
            item { Field(stringResource(R.string.lib_field_title), title) { title = it } }
            item { Field(stringResource(R.string.lib_field_authors), authors) { authors = it } }
            item { Field(stringResource(R.string.lib_field_genre), genre) { genre = it } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { Field(stringResource(R.string.lib_field_year), year, KeyboardType.Number) { year = it.filter(Char::isDigit).take(4) } }
                    Box(Modifier.weight(1f)) { Field(stringResource(R.string.lib_field_language), language) { language = it.take(8) } }
                }
            }
            item { Field(stringResource(R.string.lib_field_notes), notes, singleLine = false) { notes = it } }
            item {
                Button(onClick = {
                    vm.saveDetail(
                        b.copy(
                            title = title.trim().ifEmpty { b.title },
                            authors = authors.split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\u001F"),
                            genre = genre.trim().ifEmpty { null },
                            year = year.toIntOrNull(),
                            language = language.trim().ifEmpty { null },
                            notes = notes.trim().ifEmpty { null },
                        ),
                        "title,authors,genre,year,language,notes",
                    )
                }) { Text(stringResource(R.string.lib_save)) }
            }
            item {
                Text(stringResource(R.string.lib_tags), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(if (tags.isEmpty()) "—" else tags.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Field(stringResource(R.string.lib_tag), newTag) { newTag = it } }
                    TextButton(onClick = { vm.addTag(b.id, newTag); newTag = "" }, enabled = newTag.isNotBlank()) { Text(stringResource(R.string.lib_add)) }
                }
            }
            item {
                var confirm by remember(b.id) { mutableStateOf(false) }
                OutlinedButton(
                    onClick = { confirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("delete_book"),
                ) { Text(stringResource(R.string.books_delete)) }
                if (confirm) {
                    AlertDialog(
                        onDismissRequest = { confirm = false },
                        title = { Text(stringResource(R.string.books_delete)) },
                        text = { Text(b.title + "\n\n" + stringResource(R.string.books_delete_note)) },
                        confirmButton = { TextButton(onClick = { confirm = false; vm.removeOne(b.id) }, modifier = Modifier.testTag("confirm_delete")) { Text(stringResource(R.string.books_delete)) } },
                        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.lib_cancel)) } },
                    )
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun Field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Text, singleLine: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard), modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit) = this.then(Modifier.combinedClickable(onClick = onClick))



@Composable
private fun CoverConsentCard(vm: LibraryViewModel) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.cover_consent_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.cover_consent_body), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.answerCoverConsent(true) }) { Text(stringResource(R.string.cover_consent_yes)) }
            TextButton(onClick = { vm.answerCoverConsent(false) }) { Text(stringResource(R.string.cover_consent_no)) }
        }
    }
}

@Composable
private fun CoverBatchBanner(b: CoverBatchUi, vm: LibraryViewModel) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        if (b.running) {
            Text(stringResource(R.string.cover_batch_progress, b.done, b.total), style = MaterialTheme.typography.bodyMedium)
            if (b.total > 0) LinearProgressIndicator(progress = { b.done.toFloat() / b.total }, Modifier.fillMaxWidth())
            else LinearProgressIndicator(Modifier.fillMaxWidth())
            TextButton(onClick = vm::cancelCoverBatch) { Text(stringResource(R.string.lib_cancel)) }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cover_batch_done, b.assigned, b.review, b.notFound + b.failed), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                if (b.failed > 0) TextButton(onClick = vm::startCoverBatch) { Text(stringResource(R.string.cover_retry)) }
                TextButton(onClick = vm::dismissCoverBatch) { Text(stringResource(R.string.books_ok)) }
            }
        }
    }
}

@Composable
private fun CoverActions(b: BookEntity, vm: LibraryViewModel) {
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.useOwnCover(b.id, it) } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.cover_section), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        b.coverSource?.let { Text(stringResource(R.string.cover_source, it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.searchCover(b.id) }) { Text(stringResource(R.string.cover_search)) }
            OutlinedButton(onClick = { pickImage.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text(stringResource(R.string.cover_own)) }
            OutlinedButton(onClick = { vm.generateCover(b.id) }) { Text(stringResource(R.string.cover_generate)) }
        }
    }
}

@Composable
private fun CoverSearchDialog(s: CoverSearchUi, vm: LibraryViewModel) {
    AlertDialog(
        onDismissRequest = vm::closeCoverSearch,
        title = { Text(stringResource(R.string.cover_results)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cover_privacy_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                when {
                    s.loading || s.applying -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    s.results.isEmpty() -> Text(stringResource(R.string.cover_none))
                    else -> LazyColumn(Modifier.height(380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(s.results.size) { i ->
                            val r = s.results[i]
                            val c = r.candidate
                            Row(
                                Modifier.fillMaxWidth().combinedClickableCompat { vm.applyCover(c) }.padding(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RemoteThumb(c.coverUrl)
                                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                    Text(c.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(c.authors.joinToString(", ") + (c.year?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                    Text(
                                        c.attribution + " · " + stringResource(
                                            when (r.confidence) {
                                                com.castrolabs.kbplaybook.engine.metadata.Confidence.HIGH -> R.string.cover_conf_high
                                                com.castrolabs.kbplaybook.engine.metadata.Confidence.MEDIUM -> R.string.cover_conf_medium
                                                com.castrolabs.kbplaybook.engine.metadata.Confidence.LOW -> R.string.cover_conf_low
                                            },
                                        ),
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                            }
                        }
                    }
                }
                if (!s.includeGoogle && !s.loading) {
                    TextButton(onClick = { vm.searchCover(s.bookId, includeGoogle = true) }) { Text(stringResource(R.string.cover_include_google)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = vm::closeCoverSearch) { Text(stringResource(R.string.lib_cancel)) } },
    )
}

/** Miniatura remota (solo vista previa; no se guarda salvo que el usuario elija el resultado). */
@Composable
private fun RemoteThumb(url: String?) {
    val image by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, url) {
        value = url?.let { u ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val conn = (java.net.URL(u).openConnection() as java.net.HttpURLConnection).apply { connectTimeout = 8_000; readTimeout = 10_000 }
                    try {
                        val bytes = conn.inputStream.use { it.readBytes() }
                        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
                        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                    } finally { conn.disconnect() }
                }.getOrNull()
            }
        }
    }
    Box(Modifier.width(48.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)).background(KbPalette.Graphite), contentAlignment = Alignment.Center) {
        image?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } ?: Text("?", color = KbPalette.Gold)
    }
}


@Composable
private fun RelinkAction(b: BookEntity, vm: LibraryViewModel) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.relink(b.id, it) } }
    Column {
        Text(stringResource(R.string.lib_missing_detail), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = { pick.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.lib_relink)) }
    }
}


@Composable
private fun PrepareAction(b: BookEntity, vm: LibraryViewModel) {
    val prep by vm.prepare.collectAsStateWithLifecycle()
    val p = prep[b.id]
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.prepare_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        when {
            p == null -> {
                Text(stringResource(R.string.prepare_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { vm.prepareBook(b.id) }) { Text(stringResource(R.string.prepare_button)) }
            }
            p.second == -1 -> Text(stringResource(R.string.prepare_failed), color = MaterialTheme.colorScheme.error)
            p.second > 0 && p.first >= p.second -> Text(pluralStringResource(R.plurals.prepare_done, p.second, p.second), style = MaterialTheme.typography.bodyMedium)
            else -> {
                Text(if (p.second > 0) stringResource(R.string.prepare_progress, p.first, p.second) else stringResource(R.string.books_importing), style = MaterialTheme.typography.bodyMedium)
                if (p.second > 0) LinearProgressIndicator(progress = { p.first.toFloat() / p.second }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick = { vm.cancelPrepare(b.id) }) { Text(stringResource(R.string.lib_cancel)) }
            }
        }
    }
}


@Composable
private fun BookVoice(b: BookEntity, vm: LibraryViewModel) {
    var open by remember { mutableStateOf(false) }
    val voices = remember(b.id) { vm.installedVoices() }
    val current = voices.firstOrNull { it.id == b.voiceId }
    Column {
        Text(stringResource(R.string.book_voice), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Box {
            OutlinedButton(onClick = { open = true }) { Text(current?.let { "${it.displayName} · ${it.accentLabel}" } ?: stringResource(R.string.book_voice_global)) }
            DropdownMenu(open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.book_voice_global)) }, onClick = { vm.setBookVoice(b.id, null); open = false })
                voices.forEach { v -> DropdownMenuItem(text = { Text("${v.displayName} · ${v.accentLabel}") }, onClick = { vm.setBookVoice(b.id, v.id); open = false }) }
            }
        }
    }
}

/** Exportar la narración a archivos de audio (§16). */
@Composable
private fun ExportAction(b: BookEntity, vm: LibraryViewModel) {
    val all by vm.export.collectAsStateWithLifecycle()
    val st = all[b.id]
    androidx.compose.runtime.LaunchedEffect(b.id) { vm.watchExport(b.id) }
    var dialog by remember { mutableStateOf(false) }
    var bitrate by remember { mutableStateOf(96_000) }
    var single by remember { mutableStateOf(false) }
    var from by remember { mutableStateOf(0) }
    var to by remember { mutableStateOf((b.chapterCount - 1).coerceAtLeast(0)) }
    val folder = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.startExport(b, uri, bitrate, single, from, to)
    }
    val voice = remember(b.id, b.voiceId) { vm.exportVoice(b) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.export_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        when {
            st?.running == true -> {
                Text(stringResource(R.string.export_progress, st.done, st.total, st.file.orEmpty()), style = MaterialTheme.typography.bodyMedium)
                if (st.total > 0) LinearProgressIndicator(progress = { st.done.toFloat() / st.total }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick = { vm.cancelExport(b.id) }) { Text(stringResource(R.string.lib_cancel)) }
            }
            voice == null -> Text(stringResource(R.string.export_need_voice), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                st?.error?.let { Text(stringResource(R.string.export_failed, it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                if (st != null && st.error == null && !st.running && st.files > 0) Text(pluralStringResource(R.plurals.export_done, st.files, st.files), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.export_hint, voice.displayName), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { dialog = true }) { Text(stringResource(R.string.export_button)) }
            }
        }
    }
    if (dialog) {
        val chapters = b.chapterCount.coerceAtLeast(1)
        val fraction = (to - from + 1).toFloat() / chapters
        val est = com.castrolabs.kbplaybook.extras.ExportWorker.estimateBytes((b.estimatedDurationMs * fraction).toLong(), bitrate)
        AlertDialog(
            onDismissRequest = { dialog = false },
            title = { Text(stringResource(R.string.export_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.export_quality), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.castrolabs.kbplaybook.extras.ExportWorker.BITRATES.forEach { r -> FilterChip(bitrate == r, { bitrate = r }, label = { Text("${r / 1000}") }) }
                    }
                    Text(stringResource(R.string.export_range, from + 1, to + 1, chapters), style = MaterialTheme.typography.labelLarge)
                    androidx.compose.material3.RangeSlider(
                        value = from.toFloat()..to.toFloat(), valueRange = 0f..(chapters - 1).toFloat().coerceAtLeast(0.0001f),
                        steps = (chapters - 2).coerceAtLeast(0),
                        onValueChange = { r -> from = r.start.toInt(); to = r.endInclusive.toInt().coerceAtLeast(from) },
                        enabled = chapters > 1,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(single, { single = it })
                        Text(stringResource(R.string.export_single), style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        stringResource(R.string.export_estimate, android.text.format.Formatter.formatShortFileSize(ctx, est)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(stringResource(R.string.export_rights), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
            },
            confirmButton = { TextButton(onClick = { dialog = false; folder.launch(null) }) { Text(stringResource(R.string.export_choose_folder)) } },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text(stringResource(R.string.lib_cancel)) } },
        )
    }
}
