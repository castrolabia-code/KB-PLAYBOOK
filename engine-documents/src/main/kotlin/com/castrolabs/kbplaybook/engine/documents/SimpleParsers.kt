package com.castrolabs.kbplaybook.engine.documents

import com.castrolabs.kbplaybook.engine.text.RawChapter
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.File
import java.util.Base64
import java.util.zip.ZipFile

private const val MAX_TEXT_FILE = 64L * 1024 * 1024

private fun readLimited(file: File): ByteArray {
    if (file.length() > MAX_TEXT_FILE) throw DocumentException(DocumentError.TOO_LARGE, "Archivo demasiado grande")
    return file.readBytes()
}

/** Texto plano con detección de codificación y de capítulos. */
object TxtParser {
    const val VERSION = "txt-1"

    fun parse(file: File, displayName: String = file.name): ParsedBook {
        val text = TextDecoding.decode(readLimited(file)).replace("\r\n", "\n")
        if (text.isBlank()) throw DocumentException(DocumentError.NO_TEXT, "El archivo está vacío")
        val title = displayName.substringBeforeLast('.').replace('_', ' ').trim()
        return ParsedBook(DocumentFormat.TXT, BookMetadata(title = title), ChapterDetector.split(text, title), extractorVersion = VERSION)
    }
}

/** HTML de un solo archivo: divide en capítulos por h1/h2 si hay varios. */
object HtmlParser {
    const val VERSION = "html-1"

    fun parse(file: File, displayName: String = file.name): ParsedBook {
        val html = TextDecoding.decode(readLimited(file))
        val doc = Jsoup.parse(html)
        val content = HtmlText.parse(html)
        if (content.paragraphs.isEmpty()) throw DocumentException(DocumentError.NO_TEXT, "El HTML no contiene texto")
        val title = doc.title().takeIf { it.isNotBlank() } ?: content.firstHeading ?: displayName.substringBeforeLast('.')
        val author = doc.selectFirst("meta[name=author]")?.attr("content")?.takeIf { it.isNotBlank() }
        val chapters = splitByHeadings(content, title)
        return ParsedBook(
            DocumentFormat.HTML,
            BookMetadata(title = title, authors = listOfNotNull(author), language = doc.selectFirst("html")?.attr("lang")?.takeIf { it.isNotBlank() }),
            chapters,
            warnings = if (content.skippedNotes > 0) listOf("Se omitieron ${content.skippedNotes} notas al pie de la narración.") else emptyList(),
            extractorVersion = VERSION,
        )
    }

    internal fun splitByHeadings(content: HtmlContent, title: String): List<RawChapter> {
        val starts = content.headings.map { it.first }.distinct()
        if (starts.size < 2) return listOf(RawChapter(title, content.paragraphs.joinToString("\n\n")))
        val out = mutableListOf<RawChapter>()
        if (starts.first() > 0) out += RawChapter(title, content.paragraphs.subList(0, starts.first()).joinToString("\n\n"))
        starts.forEachIndexed { k, s ->
            val e = starts.getOrNull(k + 1) ?: content.paragraphs.size
            val body = content.paragraphs.subList(s + 1, e).joinToString("\n\n")
            if (body.isNotBlank()) out += RawChapter(content.paragraphs[s], body)
        }
        return out
    }
}

/** DOCX (Office Open XML): párrafos de word/document.xml; los estilos de título dividen capítulos. */
object DocxParser {
    const val VERSION = "docx-1"
    private val HEADING_STYLE = Regex("^(heading|t[ií]tulo|title|ttulo)\\s*1?$", RegexOption.IGNORE_CASE)

    fun parse(file: File, displayName: String = file.name): ParsedBook = SafeZip(file).use { zip ->
        val doc = Jsoup.parse(zip.readText("word/document.xml"), "", Parser.xmlParser())
        val chapters = mutableListOf<RawChapter>()
        var title: String? = null
        val body = mutableListOf<String>()
        var chapterTitle: String? = null
        fun close() {
            if (body.isNotEmpty()) chapters += RawChapter(chapterTitle ?: title ?: displayName.substringBeforeLast('.'), body.joinToString("\n\n"))
            body.clear()
        }
        for (p in doc.select("w|p")) {
            val text = paragraphText(p).trim()
            if (text.isEmpty()) continue
            val style = p.selectFirst("w|pPr > w|pStyle")?.attr("w:val").orEmpty()
            val styleName = style.replace(Regex("[^A-Za-zÁÉÍÓÚáéíóú0-9 ]"), "")
            if (HEADING_STYLE.matches(styleName) || style.equals("Title", true)) {
                if (style.equals("Title", true) && title == null) { title = text; continue }
                close()
                chapterTitle = text
            } else {
                body += text
            }
        }
        close()
        if (chapters.isEmpty()) throw DocumentException(DocumentError.NO_TEXT, "El DOCX no contiene texto")
        val core = if (zip.exists("docProps/core.xml")) Jsoup.parse(zip.readText("docProps/core.xml"), "", Parser.xmlParser()) else null
        val meta = BookMetadata(
            title = core?.selectFirst("dc|title")?.text()?.takeIf { it.isNotBlank() } ?: title ?: displayName.substringBeforeLast('.'),
            authors = listOfNotNull(core?.selectFirst("dc|creator")?.text()?.takeIf { it.isNotBlank() }),
            language = core?.selectFirst("dc|language")?.text()?.takeIf { it.isNotBlank() },
        )
        val finalChapters = if (chapters.size == 1) ChapterDetector.split(chapters[0].text, chapters[0].title) else chapters
        ParsedBook(DocumentFormat.DOCX, meta, finalChapters, extractorVersion = VERSION)
    }

    private fun paragraphText(p: Element): String {
        val sb = StringBuilder()
        p.select("w|t, w|tab, w|br").forEach { e ->
            when (e.tagName()) {
                "w:t" -> sb.append(e.wholeText())
                "w:tab" -> sb.append(' ')
                "w:br" -> sb.append('\n')
            }
        }
        return sb.toString()
    }
}

/** FictionBook 2 (.fb2 y .fb2.zip): secciones con título, metadatos de title-info y portada en binary. */
object Fb2Parser {
    const val VERSION = "fb2-1"

    fun parse(file: File, displayName: String = file.name): ParsedBook {
        val xml = if (FormatDetector.detect(file, displayName) == DocumentFormat.FB2 && isZip(file)) {
            SafeZip(file).use { zip ->
                val name = zip.names.firstOrNull { it.lowercase().endsWith(".fb2") }
                    ?: throw DocumentException(DocumentError.CORRUPT, "ZIP sin archivo .fb2")
                TextDecoding.decode(zip.readBytes(name))
            }
        } else {
            TextDecoding.decode(readLimited(file))
        }
        val doc = try {
            Jsoup.parse(xml, "", Parser.xmlParser())
        } catch (e: Exception) {
            throw DocumentException(DocumentError.CORRUPT, "FB2 mal formado", e)
        }
        val info = doc.selectFirst("description > title-info")
        val authors = info?.select("author")?.map { a ->
            listOf("first-name", "middle-name", "last-name").mapNotNull { a.selectFirst(it)?.text()?.trim()?.takeIf(String::isNotEmpty) }.joinToString(" ")
        }?.filter { it.isNotBlank() }.orEmpty()
        val title = info?.selectFirst("book-title")?.text()?.trim()?.takeIf { it.isNotEmpty() } ?: displayName.substringBeforeLast('.')
        val chapters = mutableListOf<RawChapter>()
        val mainBody = doc.select("body").firstOrNull { it.attr("name").isEmpty() } ?: doc.selectFirst("body")
        mainBody?.let { collectSections(it, chapters, title) }
        if (chapters.isEmpty()) throw DocumentException(DocumentError.NO_TEXT, "El FB2 no contiene texto")
        val coverId = info?.selectFirst("coverpage image")?.let { it.attr("l:href").ifEmpty { it.attr("xlink:href") } }?.removePrefix("#")
        val cover = coverId?.let { id -> doc.select("binary").firstOrNull { it.attr("id") == id } }?.let { bin ->
            runCatching { CoverImage(Base64.getMimeDecoder().decode(bin.text()), bin.attr("content-type").ifEmpty { "image/jpeg" }) }.getOrNull()
        }
        return ParsedBook(
            DocumentFormat.FB2,
            BookMetadata(
                title = title,
                authors = authors,
                language = info?.selectFirst("lang")?.text()?.takeIf { it.isNotBlank() },
                description = info?.selectFirst("annotation")?.text()?.takeIf { it.isNotBlank() },
                genres = info?.select("genre")?.map { it.text() }.orEmpty(),
            ),
            chapters,
            cover = cover,
            extractorVersion = VERSION,
        )
    }

    private fun collectSections(parent: Element, out: MutableList<RawChapter>, bookTitle: String) {
        val sections = parent.children().filter { it.tagName() == "section" }
        if (sections.isEmpty()) {
            val text = paragraphs(parent)
            if (text.isNotBlank()) out += RawChapter(parent.selectFirst("> title")?.text()?.trim()?.ifEmpty { null } ?: bookTitle, text)
            return
        }
        for (s in sections) {
            val nested = s.children().any { it.tagName() == "section" }
            if (nested) collectSections(s, out, bookTitle)
            else {
                val text = paragraphs(s)
                if (text.isNotBlank()) {
                    val t = s.children().firstOrNull { it.tagName() == "title" }?.text()?.trim()?.ifEmpty { null }
                    out += RawChapter(t ?: "Sección ${out.size + 1}", text)
                }
            }
        }
    }

    private fun paragraphs(e: Element): String = e.select("p, v, subtitle, text-author")
        .filter { p -> p.parents().none { it.tagName() == "title" } }
        .map { it.text().trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")

    private fun isZip(file: File) = runCatching { ZipFile(file).close(); true }.getOrDefault(false)
}
