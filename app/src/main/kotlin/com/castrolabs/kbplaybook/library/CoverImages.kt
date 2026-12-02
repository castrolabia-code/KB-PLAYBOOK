package com.castrolabs.kbplaybook.library

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Carga diferida de portadas con caché en memoria (1/16 de la memoria de la app) y decodificación
 * reducida al tamaño de la miniatura: fluida con miles de libros y sin agotar RAM en equipos de 3 GB.
 */
object CoverImages {
    private val cache = object : LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 16 / 1024).toInt()) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 / 1024
    }

    fun decode(path: String, targetHeightPx: Int): ImageBitmap? {
        val key = "$path@$targetHeightPx"
        cache.get(key)?.let { return it }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outHeight / (sample * 2) >= targetHeightPx) sample *= 2
        val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        return bmp.asImageBitmap().also { cache.put(key, it) }
    }

    @Composable
    fun rememberCover(path: String?, targetHeightPx: Int): ImageBitmap? {
        val image by produceState<ImageBitmap?>(null, path, targetHeightPx) {
            value = path?.let { withContext(Dispatchers.IO) { runCatching { decode(it, targetHeightPx) }.getOrNull() } }
        }
        return image
    }
}
