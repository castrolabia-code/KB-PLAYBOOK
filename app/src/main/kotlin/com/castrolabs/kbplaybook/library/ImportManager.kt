package com.castrolabs.kbplaybook.library

import android.net.Uri
import com.castrolabs.kbplaybook.engine.documents.DocumentError
import com.castrolabs.kbplaybook.engine.documents.DocumentException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Estado de una importación en curso o terminada con error. */
data class ImportUi(
    val running: Boolean,
    val current: Int = 0,
    val count: Int = 0,
    val page: Int = 0,
    val totalPages: Int = 0,
    val ocr: Boolean = false,
    val error: String? = null,
    val errorKind: DocumentError? = null,
    /** El documento que falló puede reintentarse con OCR. */
    val canRetryWithOcr: Boolean = false,
    val imported: Int = 0,
)

/**
 * Importación compartida por toda la app (biblioteca, laboratorio, "Compartir"). Corre en el ámbito de la
 * aplicación: cambiar de pantalla no la interrumpe. Importación masiva: procesa la lista en orden y
 * continúa con el siguiente archivo si uno falla.
 */
class ImportManager(
    private val scope: CoroutineScope,
    private val library: LibraryRepository,
    private val onImported: (String) -> Unit = {},
) {
    private val _state = MutableStateFlow<ImportUi?>(null)
    val state: StateFlow<ImportUi?> = _state.asStateFlow()
    private val _imported = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** Ids de libros importados (o duplicados reconocidos). */
    val imported: SharedFlow<String> = _imported.asSharedFlow()

    private var failedUri: Uri? = null
    @Volatile private var cancelled = false

    /** Modo de almacenamiento elegido por el usuario (null = automático). */
    @Volatile var mode: com.castrolabs.kbplaybook.core.database.StorageMode? = null

    fun import(uris: List<Uri>, allowOcr: Boolean = false) = importJobs(uris.map { ImportJob.Document(it) }, allowOcr)

    fun importFolder(scanner: FolderScanner, tree: Uri) {
        if (_state.value?.running == true) return
        _state.value = ImportUi(running = true)
        scope.launch {
            val jobs = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { scanner.scan(tree) } }.getOrElse {
                _state.value = ImportUi(running = false, error = it.message ?: "error"); return@launch
            }
            _state.value = null
            if (jobs.isEmpty()) { _state.value = ImportUi(running = false, count = 0, imported = 0, error = "La carpeta no contiene libros compatibles."); return@launch }
            importJobs(jobs, false)
        }
    }

    fun importJobs(jobs: List<ImportJob>, allowOcr: Boolean = false) {
        val uris = jobs
        if (uris.isEmpty() || _state.value?.running == true) return
        cancelled = false
        scope.launch {
            var ok = 0
            var lastError: ImportUi? = null
            uris.forEachIndexed { i, job ->
                if (cancelled) return@forEachIndexed
                _state.value = ImportUi(running = true, current = i + 1, count = uris.size, imported = ok)
                val uri = (job as? ImportJob.Document)?.uri
                runCatching {
                    if (job is ImportJob.AudioGroup) library.importAudioGroup(job.uris, job.title, mode)
                    else library.import(uri!!, allowOcr, mode) { p ->
                        val base = _state.value ?: return@import
                        _state.value = when (p) {
                            is ImportProgress.ReadingPages -> base.copy(page = p.page, totalPages = p.total, ocr = false)
                            is ImportProgress.Recognizing -> base.copy(page = p.page, totalPages = p.total, ocr = true)
                            else -> base
                        }
                    }
                }.onSuccess {
                    ok++
                    _imported.tryEmit(it.id)
                    onImported(it.id)
                }.onFailure { e ->
                    val kind = (e as? DocumentException)?.error
                    failedUri = uri ?: failedUri
                    lastError = ImportUi(
                        running = false, error = e.message ?: "error", errorKind = kind,
                        canRetryWithOcr = kind == DocumentError.NO_TEXT && !allowOcr && uris.size == 1, imported = ok,
                    )
                }
            }
            _state.value = lastError?.copy(imported = ok, count = uris.size) ?: if (uris.size > 1) ImportUi(running = false, imported = ok, count = uris.size) else null
        }
    }

    fun retryWithOcr() { failedUri?.let { import(listOf(it), allowOcr = true) } }

    fun cancel() { cancelled = true }

    fun dismiss() { _state.value = null }
}
