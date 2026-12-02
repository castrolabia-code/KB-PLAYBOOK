package com.castrolabs.kbplaybook.engine.documents

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser

/** Texto extraído de un documento HTML/XHTML. */
data class HtmlContent(
    /** Párrafos en orden de lectura. */
    val paragraphs: List<String>,
    /** Primer encabezado (h1–h3), útil como título de capítulo. */
    val firstHeading: String?,
    /** Encabezados con el índice del párrafo donde empiezan (para dividir un HTML largo en capítulos). */
    val headings: List<Pair<Int, String>>,
    val skippedNotes: Int,
)

/**
 * Convierte HTML/XHTML en párrafos legibles para narración. No ejecuta scripts ni carga recursos:
 * jsoup solo analiza el texto. Omite scripts, estilos, navegación y notas al pie marcadas (epub:type
 * footnote/endnote/note o role doc-footnote/doc-endnote), que interrumpirían la lectura.
 */
object HtmlText {
    private val BLOCK = setOf(
        "p", "div", "section", "article", "blockquote", "li", "dd", "dt", "pre", "tr", "figcaption",
        "h1", "h2", "h3", "h4", "h5", "h6", "header", "footer", "aside", "main", "body", "td", "th", "caption",
    )
    private val SKIP = setOf("script", "style", "head", "nav", "noscript", "svg", "math", "template", "iframe", "object")
    private val NOTE_TYPES = setOf("footnote", "endnote", "note", "rearnote", "footnotes", "endnotes", "rearnotes")

    fun parse(html: String, xml: Boolean = false, skipNotes: Boolean = true): HtmlContent {
        val doc = if (xml) Jsoup.parse(html, "", Parser.xmlParser()) else Jsoup.parse(html)
        val root = doc.body().takeIf { !xml } ?: doc.selectFirst("body") ?: doc
        val paragraphs = mutableListOf<String>()
        val headings = mutableListOf<Pair<Int, String>>()
        var notes = 0
        val current = StringBuilder()

        fun flush() {
            val t = current.toString().replace(WS, " ").trim()
            if (t.isNotEmpty()) paragraphs += t
            current.setLength(0)
        }

        fun isNote(e: Element): Boolean {
            val type = (e.attr("epub:type") + " " + e.attr("role")).lowercase()
            return NOTE_TYPES.any { type.contains(it) } || type.contains("doc-footnote") || type.contains("doc-endnote")
        }

        fun walk(node: Node) {
            when (node) {
                is TextNode -> current.append(node.wholeText)
                is Element -> {
                    val tag = node.normalName().substringAfter(':')
                    if (tag in SKIP) return
                    if (skipNotes && isNote(node)) { notes++; return }
                    if (skipNotes && tag == "sup" && node.selectFirst("a") != null) return // llamada a nota: "¹"
                    if (tag == "br") { current.append('\n'); return }
                    if (tag == "img") { node.attr("alt").takeIf { it.isNotBlank() && it.length < 200 }?.let { current.append(' ').append(it).append(' ') }; return }
                    val block = tag in BLOCK
                    if (block) flush()
                    if (tag.length == 2 && tag[0] == 'h' && tag[1] in '1'..'6') {
                        val text = node.text().replace(WS, " ").trim()
                        if (text.isNotEmpty()) {
                            headings += paragraphs.size to text
                            paragraphs += text
                        }
                        return
                    }
                    node.childNodes().forEach(::walk)
                    if (block) flush()
                }
            }
        }
        walk(root)
        flush()
        return HtmlContent(paragraphs, headings.firstOrNull { it.second.isNotBlank() }?.second, headings, notes)
    }

    private val WS = Regex("[\\s ]+")
}
