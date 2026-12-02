package com.castrolabs.kbplaybook.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.castrolabs.kbplaybook.R
import com.castrolabs.kbplaybook.engine.documents.DocumentError

/** Mensaje claro para el usuario según el tipo de error de importación. */
@Composable
fun importErrorText(imp: ImportUi): String = when (imp.errorKind) {
    DocumentError.PROTECTED -> stringResource(R.string.books_error_protected)
    DocumentError.NO_TEXT -> stringResource(R.string.books_error_no_text)
    DocumentError.CORRUPT -> stringResource(R.string.books_error_corrupt)
    DocumentError.TOO_LARGE -> stringResource(R.string.books_error_too_large)
    DocumentError.UNSUPPORTED -> stringResource(R.string.books_error_unsupported, imp.error.orEmpty())
    null -> stringResource(R.string.lab_failed, imp.error.orEmpty())
}

