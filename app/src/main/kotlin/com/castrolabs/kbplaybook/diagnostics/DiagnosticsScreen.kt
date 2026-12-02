package com.castrolabs.kbplaybook.diagnostics

import android.text.format.Formatter
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.castrolabs.kbplaybook.engine.documents.DocumentError
import com.castrolabs.kbplaybook.library.BookStore
import com.castrolabs.kbplaybook.library.StoredBook
import androidx.compose.foundation.Canvas
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.castrolabs.kbplaybook.engine.voicepack.CommercialUse
import com.castrolabs.kbplaybook.engine.voicepack.VoiceCatalog
import com.castrolabs.kbplaybook.engine.voicepack.VoicePack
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.core.design.KbPalette

@Composable
fun DiagnosticsScreen(vm: DiagnosticsViewModel) {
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
            item { BooksCard(state, vm) }
            item { PlayerCard(state, vm) }
            item { SourceSelector(state, vm) }
            if (state.source == VoiceSource.NEURAL) {
                item { NeuralVoicesCard(state, vm) }
            } else {
                item { EngineCard(state, vm) }
                item { VoiceCard(state, vm) }
            }
            if (state.activeBookId == null) item { TextCard(state, vm) }
            itemsIndexed(state.segments) { index, seg ->
                SegmentRow(index, seg.text, active = state.narration.currentIndex == index && (state.narration.playing || state.narration.buffering))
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
private fun BooksCard(state: LabState, vm: DiagnosticsViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> vm.importBooks(uris) }
    KbCard(stringResource(R.string.books_section)) {
        Text(stringResource(R.string.books_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val imp = state.importing
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { picker.launch(BookStore.IMPORT_MIME_TYPES) }, enabled = imp?.running != true) {
                Text(stringResource(R.string.books_import))
            }
            if (state.activeBookId != null) {
                TextButton(onClick = vm::useSampleText) { Text(stringResource(R.string.books_use_sample)) }
            }
        }
        if (imp != null) {
            when {
                imp.running && imp.totalPages > 0 -> {
                    Text(
                        stringResource(if (imp.ocr) R.string.books_ocr_pages else R.string.books_reading_pages, imp.page, imp.totalPages),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LinearProgressIndicator(progress = { imp.page.toFloat() / imp.totalPages }, modifier = Modifier.fillMaxWidth())
                }
                imp.running -> {
                    Text(stringResource(R.string.books_importing), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                imp.error != null -> Column {
                    Text(importErrorText(imp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (imp.canRetryWithOcr) Button(onClick = vm::retryWithOcr) { Text(stringResource(R.string.books_ocr_retry)) }
                        TextButton(onClick = vm::dismissImportError) { Text(stringResource(R.string.books_ok)) }
                    }
                }
            }
        }
        state.books.forEach { book ->
            BookRow(book, state, vm)
        }
    }
}

@Composable
private fun importErrorText(imp: ImportUi): String = when (imp.errorKind) {
    DocumentError.PROTECTED -> stringResource(R.string.books_error_protected)
    DocumentError.NO_TEXT -> stringResource(R.string.books_error_no_text)
    DocumentError.CORRUPT -> stringResource(R.string.books_error_corrupt)
    DocumentError.TOO_LARGE -> stringResource(R.string.books_error_too_large)
    DocumentError.UNSUPPORTED -> stringResource(R.string.books_error_unsupported, imp.error.orEmpty())
    null -> stringResource(R.string.lab_failed, imp.error.orEmpty())
}

@Composable
private fun BookRow(book: StoredBook, state: LabState, vm: DiagnosticsViewModel) {
    val open = state.openBookId == book.id
    val active = state.activeBookId == book.id
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                MaterialTheme.shapes.medium,
            )
            .clickable { vm.openBook(if (open) null else book.id) }
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverThumb(book)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                if (book.authors.isNotEmpty()) {
                    Text(book.authors.joinToString(", "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "${book.format.name} · " + pluralStringResource(R.plurals.books_chapters, book.chapterCount, book.chapterCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
        if (open) {
            book.warnings.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.narrateBook(book.id) }, enabled = state.canNarrateBook) { Text(stringResource(R.string.books_listen)) }
                TextButton(onClick = { vm.deleteBook(book.id) }) { Text(stringResource(R.string.books_delete)) }
            }
            Text(stringResource(R.string.books_delete_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            state.openBookChapters.forEachIndexed { i, title ->
                Text(
                    "${i + 1}. $title",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = state.canNarrateBook) { vm.narrateBook(book.id, i) }
                        .padding(vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun CoverThumb(book: StoredBook) {
    val bitmap = remember(book.coverFile) {
        book.coverFile?.let { f ->
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, bounds)
                var sample = 1
                while (bounds.outHeight / (sample * 2) >= 240) sample *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(
        Modifier
            .size(width = 56.dp, height = 84.dp)
            .background(KbPalette.Graphite, MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(MaterialTheme.shapes.small))
        } else {
            Text(book.title.take(1).uppercase(), style = MaterialTheme.typography.headlineMedium, color = KbPalette.Gold)
        }
    }
}

@Composable
private fun SourceSelector(state: LabState, vm: DiagnosticsViewModel) {
    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = state.source == VoiceSource.NEURAL,
            onClick = { vm.setSource(VoiceSource.NEURAL) },
            label = { Text(stringResource(R.string.lab_source_neural)) },
        )
        FilterChip(
            selected = state.source == VoiceSource.SYSTEM,
            onClick = { vm.setSource(VoiceSource.SYSTEM) },
            label = { Text(stringResource(R.string.lab_source_system)) },
        )
    }
}

@Composable
private fun NeuralVoicesCard(state: LabState, vm: DiagnosticsViewModel) {
    KbCard(stringResource(R.string.lab_neural_section)) {
        Text(
            stringResource(R.string.lab_neural_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        VoiceCatalog.voices.forEach { voice ->
            val pack = VoiceCatalog.pack(voice.packId) ?: return@forEach
            val status = state.packStatus[pack.id] ?: PackStatus.NotInstalled
            val installed = status == PackStatus.Installed
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), MaterialTheme.shapes.medium)
                    .selectable(
                        selected = voice.id == state.selectedNeuralVoiceId,
                        enabled = installed,
                        onClick = { vm.selectNeuralVoice(voice) },
                        role = Role.RadioButton,
                    )
                    .padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = voice.id == state.selectedNeuralVoiceId, onClick = null, enabled = installed)
                    Column(Modifier.padding(start = 8.dp).weight(1f)) {
                        Text("${voice.displayName} · ${voice.accentLabel}", style = MaterialTheme.typography.titleMedium)
                        if (voice.id == VoiceCatalog.DEFAULT_VOICE_ID) {
                            Text(stringResource(R.string.lab_recommended), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(
                            licenseLabel(pack.commercialUse) + " · " + stringResource(R.string.lab_size_mb, (pack.sizeBytes / 1_000_000).toInt()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (pack.commercialUse == CommercialUse.ALLOWED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (VoiceCatalog.voices.count { it.packId == pack.id } > 1) {
                            Text(stringResource(R.string.lab_shared_pack), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
                PackActions(pack, status, vm)
            }
        }
    }
}

@Composable
private fun licenseLabel(use: CommercialUse): String = stringResource(
    when (use) {
        CommercialUse.ALLOWED -> R.string.lab_license_allowed
        CommercialUse.CONDITIONAL -> R.string.lab_license_conditional
        CommercialUse.RESTRICTED -> R.string.lab_license_restricted
        CommercialUse.UNVERIFIED -> R.string.lab_license_unverified
    },
)

@Composable
private fun PackActions(pack: VoicePack, status: PackStatus, vm: DiagnosticsViewModel) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (status) {
            PackStatus.NotInstalled -> Button(onClick = { vm.download(pack) }) { Text(stringResource(R.string.lab_download)) }
            is PackStatus.Paused -> Button(onClick = { vm.download(pack) }) { Text(stringResource(R.string.lab_resume_download)) }
            is PackStatus.Failed -> {
                Text(stringResource(R.string.lab_failed, status.message), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Button(onClick = { vm.download(pack) }) { Text(stringResource(R.string.lab_resume_download)) }
            }
            is PackStatus.Downloading -> {
                val fraction = if (status.total > 0) status.bytes.toFloat() / status.total else 0f
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.lab_downloading, (fraction * 100).toInt()), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
                OutlinedButton(onClick = { vm.cancelDownload(pack) }) { Text(stringResource(R.string.lab_cancel)) }
            }
            PackStatus.Installing -> {
                Text(stringResource(R.string.lab_installing), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                LinearProgressIndicator(modifier = Modifier.weight(1f))
            }
            PackStatus.Installed -> TextButton(onClick = { vm.deletePack(pack) }) { Text(stringResource(R.string.lab_delete)) }
        }
    }
}

@Composable
private fun PlayerCard(state: LabState, vm: DiagnosticsViewModel) {
    val n = state.narration
    val total = state.segments.size
    val active = n.playing || n.buffering || (n.currentIndex >= 0 && !n.finished && n.preparedUntil >= 0)
    KbCard(stringResource(R.string.lab_player_section)) {
        if (!state.canNarrate && !active) {
            Text(stringResource(R.string.lab_select_voice_first), style = MaterialTheme.typography.bodyMedium)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val prevLabel = stringResource(R.string.lab_previous)
            OutlinedButton(onClick = vm::previous, enabled = active, modifier = Modifier.semantics { contentDescription = prevLabel }) {
                Text("‹‹", fontWeight = FontWeight.Bold)
            }
            PlayPauseButton(
                playing = n.playing,
                enabled = state.canNarrate,
                onClick = { if (active) vm.togglePlayPause() else vm.narrate() },
                label = stringResource(if (n.playing) R.string.lab_pause else R.string.lab_play),
            )
            val nextLabel = stringResource(R.string.lab_next)
            OutlinedButton(onClick = vm::next, enabled = active, modifier = Modifier.semantics { contentDescription = nextLabel }) {
                Text("››", fontWeight = FontWeight.Bold)
            }
        }
        Text(
            when {
                n.error != null -> stringResource(R.string.lab_status_error, n.error)
                n.finished -> stringResource(R.string.lab_status_finished)
                n.buffering -> stringResource(R.string.lab_status_buffering)
                n.playing -> stringResource(R.string.lab_status_playing, n.currentIndex + 1, total)
                active -> stringResource(R.string.lab_status_paused, n.currentIndex + 1, total)
                !state.canNarrate -> ""
                else -> stringResource(R.string.lab_status_idle)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = if (n.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            stringResource(
                R.string.lab_metrics,
                (n.bufferedAheadMs / 1000).toInt(),
                n.averageRtf?.let { stringResource(R.string.lab_rtf_value, it) } ?: stringResource(R.string.lab_rtf_none),
                n.underruns,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(R.string.lab_speed, state.playbackSpeed))
        Slider(value = state.playbackSpeed, onValueChange = vm::setPlaybackSpeed, valueRange = 0.5f..3.0f, steps = 9)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = vm::stop, enabled = active) { Text(stringResource(R.string.lab_stop)) }
            TextButton(onClick = vm::restartFromBeginning, enabled = state.canNarrate) { Text(stringResource(R.string.lab_restart)) }
        }
        if (state.source == VoiceSource.NEURAL && state.selectedNeuralVoiceId != null) {
            HorizontalDivider()
            PrepareSection(state, vm)
        }
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.lab_cache, Formatter.formatShortFileSize(LocalContext.current, state.cacheBytes)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = vm::clearAudioCache) { Text(stringResource(R.string.lab_clear_cache)) }
        }
    }
}

@Composable
private fun PrepareSection(state: LabState, vm: DiagnosticsViewModel) {
    val p = state.prepare
    Text(stringResource(R.string.lab_prepare_title), style = MaterialTheme.typography.titleMedium)
    Text(
        when {
            p.error != null -> stringResource(R.string.lab_failed, p.error)
            p.running && p.total > 0 -> stringResource(R.string.lab_prepare_progress, p.done, p.total)
            p.running -> stringResource(R.string.lab_installing)
            p.finished -> pluralStringResource(R.plurals.lab_prepare_done, p.total, p.total)
            else -> stringResource(R.string.lab_prepare_hint)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = if (p.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (p.running && p.total > 0) {
        LinearProgressIndicator(progress = { p.done.toFloat() / p.total }, modifier = Modifier.fillMaxWidth())
    }
    if (p.running) {
        OutlinedButton(onClick = vm::cancelPrepare) { Text(stringResource(R.string.lab_cancel)) }
    } else {
        OutlinedButton(onClick = vm::prepareAll, enabled = state.segments.isNotEmpty()) { Text(stringResource(R.string.lab_prepare_button)) }
    }
}

/** Botón principal dorado con el icono dibujado (sin dependencias de iconos). */
@Composable
private fun PlayPauseButton(playing: Boolean, enabled: Boolean, onClick: () -> Unit, label: String) {
    val gold = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onPrimary
    Box(
        Modifier
            .size(72.dp)
            .background(if (enabled) gold else gold.copy(alpha = 0.3f), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp)) {
            if (playing) {
                val w = size.width * 0.3f
                drawRect(ink, topLeft = Offset(size.width * 0.12f, 0f), size = Size(w, size.height))
                drawRect(ink, topLeft = Offset(size.width * 0.58f, 0f), size = Size(w, size.height))
            } else {
                val path = Path().apply {
                    moveTo(size.width * 0.18f, 0f)
                    lineTo(size.width, size.height / 2f)
                    lineTo(size.width * 0.18f, size.height)
                    close()
                }
                drawPath(path, ink)
            }
        }
    }
}

@Composable
private fun EngineCard(state: LabState, vm: DiagnosticsViewModel) {
    KbCard(stringResource(R.string.diag_engine_section)) {
        when (val s = state.systemStatus) {
            EngineStatus.Initializing -> Text(stringResource(R.string.diag_engine_initializing))
            is EngineStatus.Error -> Text(stringResource(R.string.diag_engine_error, s.message), color = MaterialTheme.colorScheme.error)
            EngineStatus.Ready -> if (state.systemEngines.isEmpty()) {
                Text(stringResource(R.string.diag_no_engines))
            } else {
                state.systemEngines.forEach { engine ->
                    FilterChip(
                        selected = engine.packageName == state.selectedSystemEngine,
                        onClick = { vm.selectSystemEngine(engine.packageName) },
                        label = { Text(engine.label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceCard(state: LabState, vm: DiagnosticsViewModel) {
    if (state.systemStatus != EngineStatus.Ready) return
    val offline = state.systemVoices.count { !it.requiresNetwork }
    val visible = state.systemVoices.filter { state.showAllLanguages || it.languageTag.startsWith("es") }
    KbCard(stringResource(R.string.diag_voice_section)) {
        Text(
            stringResource(R.string.diag_voices_count, offline, state.systemVoices.size - offline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.diag_show_all_languages), modifier = Modifier.weight(1f))
            Switch(checked = state.showAllLanguages, onCheckedChange = vm::setShowAllLanguages)
        }
        if (visible.isEmpty()) Text(stringResource(R.string.diag_no_spanish_voices), style = MaterialTheme.typography.bodyMedium)
        visible.take(MAX_VISIBLE_VOICES).forEach { voice ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(selected = voice.id == state.selectedSystemVoiceId, onClick = { vm.selectSystemVoice(voice) }, role = Role.RadioButton)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = voice.id == state.selectedSystemVoiceId, onClick = null)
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
        Text(stringResource(R.string.diag_pitch, state.pitch))
        Slider(value = state.pitch, onValueChange = vm::setPitch, valueRange = 0.5f..2.0f, steps = 5)
    }
}

@Composable
private fun TextCard(state: LabState, vm: DiagnosticsViewModel) {
    KbCard(stringResource(R.string.diag_text_section)) {
        OutlinedTextField(
            value = state.text,
            onValueChange = vm::updateText,
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            maxLines = 10,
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
