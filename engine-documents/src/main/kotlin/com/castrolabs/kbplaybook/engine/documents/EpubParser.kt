package com.castrolabs.kbplaybook.engine.documents

import com.castrolabs.kbplaybook.engine.text.RawChapter
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import java.io.File

/**
 * EPUB 2 y 3: container.xml → OPF (metadatos, manifiesto, spine) → contenido XHTML en orden de lectura.
 * Los títulos salen del índice (nav de EPUB 3 o toc.ncx de EPUB 2). Rechaza EPUB con DRM.
 */
class EpubParser(private val skipNotes: Boolean = true) {

    fun parse(file: File): ParsedBook = SafeZip(file).use { zip ->
        checkDrm(zip)
        val container = xml(zip.readText("META-INF/container.xml"))
        val opfPath = container.selectFirst("rootfile")?.attr("full-path")?.takeIf { it.isNotBlank() }
            ?: throw DocumentException(DocumentError.CORRUPT, "EPUB sin rootfile")
        val opf = xml(zip.readText(opfPath))

        val manifest = opf.select("manifest > item").associate { item ->
            item.attr("id") to ManifestItem(
                href = SafeZip.resolve(opfPath, item.attr("href")),
                mediaType = item.attr("media-type"),
                properties = item.attr("properties"),
            )
        }
        val spine = opf.select("spine > itemref")
            .filter { it.attr("linear") != "no" }
            .mapNotNull { manifest[it.attr("idref")] }
            .filter { it.mediaType.contains("html") && zip.exists(it.href) }
        if (spine.isEmpty()) throw DocumentException(DocumentError.CORRUPT, "EPUB sin contenido legible")

        val tocTitles = tocTitles(zip, opf, opfPath, manifest)
        var notes = 0
        val chapters = mutableListOf<RawChapter>()
        for ((i, item) in spine.withIndex()) {
            val content = HtmlText.parse(zip.readText(item.href), xml = false, skipNotes = skipNotes)
            notes += content.skippedNotes
            val text = content.paragraphs.joinToString("\n\n")
            if (text.isBlank()) continue
            val title = tocTitles[item.href] ?: content.firstHeading ?: "Sección ${i + 1}"
            chapters += RawChapter(title, text)
        }
        if (chapters.isEmpty()) throw DocumentException(DocumentError.NO_TEXT, "El EPUB no contiene texto")

        val warnings = buildList { if (notes > 0) add("Se omitieron $notes notas al pie de la narración.") }
        ParsedBook(
            format = DocumentFormat.EPUB,
            metadata = metadata(opf),
            chapters = chapters,
            cover = cover(zip, opf, manifest),
            warnings = warnings,
            extractorVersion = VERSION,
        )
    }

    private data class ManifestItem(val href: String, val mediaType: String, val properties: String)

    private fun xml(s: String): Document = Jsoup.parse(s, "", Parser.xmlParser())

    /**
     * EPUB con DRM: rights.xml (Adobe ADEPT, Readium LCP license.lcpl) o encryption.xml que cifra contenido
     * (la ofuscación de fuentes IDPF/Adobe está permitida y no impide leer el texto).
     */
    private fun checkDrm(zip: SafeZip) {
        if (zip.exists("META-INF/rights.xml") || zip.exists("META-INF/license.lcpl")) {
            throw DocumentException(DocumentError.PROTECTED, "EPUB protegido con DRM")
        }
        if (zip.exists("META-INF/encryption.xml")) {
            val enc = xml(zip.readText("META-INF/encryption.xml"))
            val fontObfuscation = setOf("http://www.idpf.org/2008/embedding", "http://ns.adobe.com/pdf/enc#RC")
            val encryptsContent = enc.select("EncryptedData").any { data ->
                val alg = data.selectFirst("EncryptionMethod")?.attr("Algorithm").orEmpty()
                val uri = data.selectFirst("CipherReference")?.attr("URI").orEmpty().lowercase()
                alg !in fontObfuscation || uri.endsWith("html") || uri.endsWith("htm")
            }
            if (encryptsContent) throw DocumentException(DocumentError.PROTECTED, "EPUB con contenido cifrado (DRM)")
        }
    }

    private fun tocTitles(zip: SafeZip, opf: Document, opfPath: String, manifest: Map<String, ManifestItem>): Map<String, String> {
        val titles = LinkedHashMap<String, String>()
        // EPUB 3: documento nav con epub:type="toc".
        manifest.values.firstOrNull { it.properties.split(' ').contains("nav") }?.let { nav ->
            runCatching {
                val doc = Jsoup.parse(zip.readText(nav.href))
                val tocNav = doc.select("nav").firstOrNull { it.attr("epub:type").contains("toc") } ?: doc.selectFirst("nav")
                tocNav?.select("a[href]")?.forEach { a ->
                    val href = SafeZip.resolve(nav.href, a.attr("href"))
                    val t = a.text().trim()
                    if (t.isNotEmpty()) titles.putIfAbsent(href, t)
                }
            }
        }
        if (titles.isNotEmpty()) return titles
        // EPUB 2: toc.ncx referenciado desde el spine.
        val ncxId = opf.selectFirst("spine")?.attr("toc")
        val ncx = manifest[ncxId] ?: manifest.values.firstOrNull { it.mediaType == "application/x-dtbncx+xml" } ?: return titles
        runCatching {
            xml(zip.readText(ncx.href)).select("navPoint").forEach { np ->
                val src = np.selectFirst("content")?.attr("src") ?: return@forEach
                val t = np.selectFirst("navLabel > text")?.text()?.trim().orEmpty()
                if (t.isNotEmpty()) titles.putIfAbsent(SafeZip.resolve(ncx.href, src), t)
            }
        }
        return titles
    }

    private fun metadata(opf: Document): BookMetadata {
        fun dc(name: String) = opf.select("metadata > dc|$name, metadata > $name").map { it.text().trim() }.filter { it.isNotEmpty() }
        val identifiers = dc("identifier")
        return BookMetadata(
            title = dc("title").firstOrNull(),
            authors = dc("creator"),
            language = dc("language").firstOrNull(),
            publisher = dc("publisher").firstOrNull(),
            year = dc("date").firstOrNull()?.let { Regex("\\b(1[5-9]|20)\\d{2}\\b").find(it)?.value?.toIntOrNull() },
            isbn = identifiers.firstNotNullOfOrNull(Isbn::extract),
            description = dc("description").firstOrNull()?.let { Jsoup.parse(it).text() },
            genres = dc("subject"),
        )
    }

    private fun cover(zip: SafeZip, opf: Document, manifest: Map<String, ManifestItem>): CoverImage? {
        val item = manifest.values.firstOrNull { it.properties.split(' ').contains("cover-image") }
            ?: opf.select("metadata > meta[name=cover]").firstOrNull()?.attr("content")?.let { manifest[it] }
            ?: manifest.values.firstOrNull { it.mediaType.startsWith("image/") && it.href.lowercase().contains("cover") }
        return item?.takeIf { it.mediaType.startsWith("image/") && zip.exists(it.href) }
            ?.let { runCatching { CoverImage(zip.readBytes(it.href), it.mediaType) }.getOrNull() }
    }

    companion object {
        const val VERSION = "epub-1"
    }
}

/** Utilidades de ISBN (validación de dígito de control). */
object Isbn {
    fun extract(raw: String): String? {
        val digits = raw.uppercase().replace(Regex("[^0-9X]"), "")
        return when {
            digits.length == 13 && isValid13(digits) -> digits
            digits.length == 10 && isValid10(digits) -> digits
            else -> Regex("97[89][0-9]{10}").find(digits)?.value?.takeIf(::isValid13)
        }
    }

    fun isValid13(s: String): Boolean = s.length == 13 && s.all { it.isDigit() } &&
        s.mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum() % 10 == 0

    fun isValid10(s: String): Boolean = s.length == 10 && s.take(9).all { it.isDigit() } &&
        (s[9].isDigit() || s[9] == 'X') &&
        s.mapIndexed { i, c -> (if (c == 'X') 10 else c - '0') * (10 - i) }.sum() % 11 == 0
}
