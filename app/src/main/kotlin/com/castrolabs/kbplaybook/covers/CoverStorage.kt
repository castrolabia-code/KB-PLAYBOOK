package com.castrolabs.kbplaybook.covers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withTranslation
import kotlin.math.absoluteValue

/**
 * Guarda portadas en `filesDir/covers/<libro>.jpg`: recortadas a 2:3 al centro y reducidas a 800 px de
 * alto (suficiente para pantallas grandes, liviano para miles de libros).
 */
class CoverStorage(private val context: Context) {
    private val dir = File(context.filesDir, "covers").apply { mkdirs() }

    fun fileFor(bookId: String): File {
        require(bookId.matches(Regex("[0-9a-f]{64}"))) { "Id inválido" }
        return File(dir, "$bookId.jpg")
    }

    /** Descarga desde HTTPS (máx. 8 MB), valida que sea imagen y la guarda normalizada. */
    fun download(bookId: String, url: String): File {
        require(url.startsWith("https://")) { "Solo HTTPS" }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 20_000; instanceFollowRedirects = true
        }
        val bytes = try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_IMAGE_BYTES) throw IOException("Imagen demasiado grande")
                }
                out.toByteArray()
            }
        } finally { conn.disconnect() }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("No es una imagen válida")
        // Open Library devuelve una imagen de 1×1 cuando no hay portada.
        if (bmp.width < 40 || bmp.height < 40) throw IOException("Portada vacía")
        return save(bookId, bmp)
    }

    /** Imagen elegida por el usuario (selector de fotos). */
    fun fromUri(bookId: String, uri: Uri): File {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("No se pudo leer la imagen")
        if (bytes.size > MAX_IMAGE_BYTES * 4) throw IOException("Imagen demasiado grande")
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("No es una imagen válida")
        return save(bookId, bmp)
    }

    fun fromBytes(bookId: String, bytes: ByteArray): File? =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { save(bookId, it) }

    /** Genera y guarda una portada tipográfica original (sin imágenes de terceros). */
    fun generate(bookId: String, title: String, author: String): File {
        val w = 800; val h = 1200
        val bmp = createBitmap(w, h)
        val c = Canvas(bmp)
        val hue = (title.hashCode().absoluteValue % 360).toFloat()
        val top = android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.35f, 0.22f))
        val bottom = android.graphics.Color.HSVToColor(floatArrayOf((hue + 30) % 360, 0.45f, 0.08f))
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), top, bottom, Shader.TileMode.CLAMP) })
        val gold = android.graphics.Color.rgb(0xC9, 0xA4, 0x5C)
        c.drawRoundRect(RectF(36f, 36f, w - 36f, h - 36f), 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = gold })
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(0xE9, 0xD4, 0xA1); textSize = 72f; typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL) }
        val layout = StaticLayout.Builder.obtain(title, 0, title.length, titlePaint, w - 160).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(6).build()
        c.withTranslation(80f, 260f) { layout.draw(this) }
        c.drawRect(w / 2f - 40, 860f, w / 2f + 40, 863f, Paint().apply { color = gold })
        val authorPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = gold; textSize = 40f; letterSpacing = 0.12f }
        val a = author.uppercase()
        val al = StaticLayout.Builder.obtain(a, 0, a.length, authorPaint, w - 160).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(2).build()
        c.withTranslation(80f, 920f) { al.draw(this) }
        return save(bookId, bmp)
    }

    private fun save(bookId: String, src: Bitmap): File {
        // Recorte central a proporción 2:3 y reducción a 800 px de alto como máximo.
        val targetRatio = 2f / 3f
        val ratio = src.width.toFloat() / src.height
        val cropped = if (kotlin.math.abs(ratio - targetRatio) < 0.08f) src else if (ratio > targetRatio) {
            val nw = (src.height * targetRatio).toInt()
            Bitmap.createBitmap(src, (src.width - nw) / 2, 0, nw, src.height)
        } else {
            val nh = (src.width / targetRatio).toInt()
            Bitmap.createBitmap(src, 0, (src.height - nh) / 2, src.width, nh)
        }
        val scaled = if (cropped.height > 800) cropped.scale((cropped.width * 800f / cropped.height).toInt(), 800) else cropped
        val f = fileFor(bookId)
        val tmp = File(dir, "$bookId.tmp")
        tmp.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        return f
    }

    companion object {
        private const val MAX_IMAGE_BYTES = 8 * 1024 * 1024
    }
}
