package com.castrolabs.kbplaybook.engine.documents

import java.io.File
import java.nio.file.Files
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Generadores de documentos sintéticos para pruebas (contenido propio, sin derechos de terceros). */
object Fixtures {
    val dir: File = Files.createTempDirectory("kbdocs").toFile()

    fun zip(name: String, entries: List<Pair<String, ByteArray>>, storedMimetype: Boolean = false): File {
        val f = File(dir, name)
        ZipOutputStream(f.outputStream()).use { z ->
            for ((n, data) in entries) {
                val e = ZipEntry(n)
                if (storedMimetype && n == "mimetype") {
                    e.method = ZipEntry.STORED; e.size = data.size.toLong(); e.compressedSize = data.size.toLong()
                    e.crc = CRC32().apply { update(data) }.value
                }
                z.putNextEntry(e); z.write(data); z.closeEntry()
            }
        }
        return f
    }

    private fun xhtml(title: String, body: String) = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>$title</title>
<style>p{color:red}</style><script>alert('x')</script></head><body>$body</body></html>""".toByteArray()

    val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)

    fun epub3(name: String = "libro3.epub", extra: List<Pair<String, ByteArray>> = emptyList()): File = zip(
        name,
        listOf(
            "mimetype" to "application/epub+zip".toByteArray(),
            "META-INF/container.xml" to """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
<rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""".toByteArray(),
            "OEBPS/content.opf" to """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
<metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
<dc:title>La ciudad de prueba</dc:title><dc:creator>Autora Sintética</dc:creator><dc:language>es</dc:language>
<dc:identifier id="id">urn:isbn:978-84-376-0494-7</dc:identifier><dc:publisher>Castro Labs Pruebas</dc:publisher>
<dc:date>2024-05-01</dc:date><dc:description>&lt;p&gt;Una sinopsis &lt;b&gt;sintética&lt;/b&gt;.&lt;/p&gt;</dc:description>
</metadata>
<manifest>
<item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
<item id="cover" href="img/portada.png" media-type="image/png" properties="cover-image"/>
<item id="c0" href="text/portada.xhtml" media-type="application/xhtml+xml"/>
<item id="c1" href="text/cap%201.xhtml" media-type="application/xhtml+xml"/>
<item id="c2" href="text/cap2.xhtml" media-type="application/xhtml+xml"/>
<item id="notes" href="text/notas.xhtml" media-type="application/xhtml+xml"/>
</manifest>
<spine><itemref idref="c0"/><itemref idref="c1"/><itemref idref="c2"/><itemref idref="notes" linear="no"/></spine>
</package>""".toByteArray(),
            "OEBPS/nav.xhtml" to xhtml("Índice", """<nav epub:type="toc"><ol>
<li><a href="text/cap%201.xhtml">Capítulo 1: La llegada</a></li><li><a href="text/cap2.xhtml#inicio">Capítulo 2: El regreso</a></li></ol></nav>"""),
            "OEBPS/img/portada.png" to PNG,
            "OEBPS/text/portada.xhtml" to xhtml("Portada", """<div><img src="../img/portada.png" alt=""/></div>"""),
            "OEBPS/text/cap 1.xhtml" to xhtml("c1", """<h1>Uno</h1><p>La tarde caía sobre la ciudad.<sup><a href="notas.xhtml#n1">1</a></sup> Nadie salió.</p>
<p>Ana abrió la ventana<br/>y miró la calle.</p><aside epub:type="footnote" id="n1"><p>Nota que no se narra.</p></aside>"""),
            "OEBPS/text/cap2.xhtml" to xhtml("c2", """<section><h2 id="inicio">Dos</h2><p>Al día siguiente salió el sol.</p><p>Fin &amp; despedida — «adiós».</p></section>"""),
            "OEBPS/text/notas.xhtml" to xhtml("Notas", "<p>Notas al final.</p>"),
        ) + extra,
        storedMimetype = true,
    )

    fun epub2(): File = zip(
        "libro2.epub",
        listOf(
            "mimetype" to "application/epub+zip".toByteArray(),
            "META-INF/container.xml" to """<container><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>""".toByteArray(),
            "content.opf" to """<package version="2.0"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Libro dos</dc:title>
<meta name="cover" content="img1"/></metadata><manifest>
<item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/><item id="img1" href="cover.jpg" media-type="image/jpeg"/>
<item id="a" href="a.html" media-type="application/xhtml+xml"/><item id="b" href="b.html" media-type="application/xhtml+xml"/></manifest>
<spine toc="ncx"><itemref idref="a"/><itemref idref="b"/></spine></package>""".toByteArray(),
            "toc.ncx" to """<ncx><navMap><navPoint><navLabel><text>Primero</text></navLabel><content src="a.html"/></navPoint>
<navPoint><navLabel><text>Segundo</text></navLabel><content src="b.html"/></navPoint></navMap></ncx>""".toByteArray(),
            "cover.jpg" to byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1),
            "a.html" to xhtml("a", "<p>Texto del primero.</p>"),
            "b.html" to xhtml("b", "<p>Texto del segundo.</p>"),
        ),
    )

    fun docx(): File = zip(
        "documento.docx",
        listOf(
            "[Content_Types].xml" to "<Types/>".toByteArray(),
            "word/document.xml" to """<?xml version="1.0"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>
<w:p><w:pPr><w:pStyle w:val="Title"/></w:pPr><w:r><w:t>Manual sintético</w:t></w:r></w:p>
<w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Introducción</w:t></w:r></w:p>
<w:p><w:r><w:t xml:space="preserve">Primer párrafo </w:t></w:r><w:r><w:t>con dos partes.</w:t></w:r></w:p>
<w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Desarrollo</w:t></w:r></w:p>
<w:p><w:r><w:t>Segundo</w:t><w:tab/><w:t>capítulo.</w:t></w:r></w:p>
</w:body></w:document>""".toByteArray(),
            "docProps/core.xml" to """<cp:coreProperties xmlns:cp="x" xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Manual sintético</dc:title><dc:creator>Equipo de Pruebas</dc:creator></cp:coreProperties>""".toByteArray(),
        ),
    )
}
