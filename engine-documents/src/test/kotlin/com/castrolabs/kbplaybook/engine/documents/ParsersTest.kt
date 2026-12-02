package com.castrolabs.kbplaybook.engine.documents

import java.io.File
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EpubParserTest {
    @Test
    fun epub3OrdenTitulosMetadatosPortadaYNotas() {
        val book = DocumentImporter.parseText(Fixtures.epub3())
        assertEquals(DocumentFormat.EPUB, book.format)
        assertEquals(listOf("Capítulo 1: La llegada", "Capítulo 2: El regreso"), book.chapters.map { it.title })
        val c1 = book.chapters[0].text
        assertTrue(c1.contains("La tarde caía sobre la ciudad. Nadie salió."), c1)
        assertFalse(c1.contains("Nota que no se narra"), "las notas al pie no se narran")
        assertFalse(c1.contains("alert"), "los scripts no se extraen")
        assertTrue(book.chapters[1].text.contains("Fin & despedida — «adiós»."))
        assertFalse(book.chapters.any { it.text.contains("Notas al final") }, "linear=no se omite")
        with(book.metadata) {
            assertEquals("La ciudad de prueba", title)
            assertEquals(listOf("Autora Sintética"), authors)
            assertEquals("es", language)
            assertEquals("9788437604947", isbn)
            assertEquals(2024, year)
            assertEquals("Una sinopsis sintética.", description)
        }
        assertContentEquals(Fixtures.PNG, book.cover!!.bytes)
        assertTrue(book.warnings.any { it.contains("notas") })
    }

    @Test
    fun epub2ConNcxYPortadaPorMeta() {
        val book = DocumentImporter.parseText(Fixtures.epub2())
        assertEquals(listOf("Primero", "Segundo"), book.chapters.map { it.title })
        assertEquals("image/jpeg", book.cover?.mediaType)
    }

    @Test
    fun epubConDrmSeRechazaSinIntentarEludirlo() {
        val adept = Fixtures.epub3("drm1.epub", listOf("META-INF/rights.xml" to "<rights/>".toByteArray()))
        assertEquals(DocumentError.PROTECTED, assertFailsWith<DocumentException> { DocumentImporter.parseText(adept) }.error)
        val enc = Fixtures.epub3("drm2.epub", listOf("META-INF/encryption.xml" to """<encryption><EncryptedData>
<EncryptionMethod Algorithm="http://www.w3.org/2001/04/xmlenc#aes128-cbc"/><CipherData><CipherReference URI="OEBPS/text/cap2.xhtml"/></CipherData>
</EncryptedData></encryption>""".toByteArray()))
        assertEquals(DocumentError.PROTECTED, assertFailsWith<DocumentException> { DocumentImporter.parseText(enc) }.error)
    }

    @Test
    fun ofuscacionDeFuentesNoEsDrm() {
        val f = Fixtures.epub3("fuentes.epub", listOf("META-INF/encryption.xml" to """<encryption><EncryptedData>
<EncryptionMethod Algorithm="http://www.idpf.org/2008/embedding"/><CipherData><CipherReference URI="OEBPS/fonts/a.otf"/></CipherData>
</EncryptedData></encryption>""".toByteArray()))
        assertEquals(2, DocumentImporter.parseText(f).chapters.size)
    }

    @Test
    fun zipDanadoSeInformaComoCorrupto() {
        val f = File(Fixtures.dir, "roto.epub").apply { writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04) + ByteArray(100) { 7 }) }
        val e = assertFailsWith<DocumentException> { EpubParser().parse(f) }
        assertEquals(DocumentError.CORRUPT, e.error)
    }

    @Test
    fun bombaDeCompresionSeRechaza() {
        val bomb = Fixtures.zip("bomba.zip", listOf("grande.xhtml" to ByteArray(30_000_000)))
        val zip = SafeZip(bomb, SafeZip.Limits(maxRatio = 50))
        val e = assertFailsWith<DocumentException> { zip.readBytes("grande.xhtml") }
        assertEquals(DocumentError.TOO_LARGE, e.error)
        zip.close()
    }

    @Test
    fun resolucionDeRutasRelativas() {
        assertEquals("OEBPS/img/a.png", SafeZip.resolve("OEBPS/text/c.xhtml", "../img/a.png"))
        assertEquals("OEBPS/text/cap 1.xhtml", SafeZip.resolve("OEBPS/content.opf", "text/cap%201.xhtml#x"))
        assertEquals("a.png", SafeZip.resolve("x.opf", "../../../a.png"))
    }
}

class SimpleParsersTest {
    @Test
    fun txtWindows1252ConCapitulos() {
        val text = "Prefacio breve.\r\n\r\nCAPÍTULO I\r\n\r\nEl niño soñó con España.\r\n\r\nCapítulo 2\r\n\r\nFin del sueño.\r\n"
        val f = File(Fixtures.dir, "cuento_viejo.txt").apply { writeBytes(text.toByteArray(charset("windows-1252"))) }
        val book = DocumentImporter.parseText(f)
        assertEquals(listOf("cuento viejo", "CAPÍTULO I", "Capítulo 2"), book.chapters.map { it.title })
        assertTrue(book.chapters[1].text.contains("niño") && book.chapters[1].text.contains("España"))
    }

    @Test
    fun txtUtf8ConBomSinCapitulos() {
        val f = File(Fixtures.dir, "nota.txt").apply { writeBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Hola, ¿qué tal?".toByteArray()) }
        val book = DocumentImporter.parseText(f)
        assertEquals(1, book.chapters.size)
        assertEquals("Hola, ¿qué tal?", book.chapters[0].text)
    }

    @Test
    fun txtVacioNoTieneTexto() {
        val f = File(Fixtures.dir, "vacio.txt").apply { writeText("   \n ") }
        assertEquals(DocumentError.NO_TEXT, assertFailsWith<DocumentException> { DocumentImporter.parseText(f) }.error)
    }

    @Test
    fun docxConTitulosYMetadatos() {
        val book = DocumentImporter.parseText(Fixtures.docx())
        assertEquals(DocumentFormat.DOCX, book.format)
        assertEquals(listOf("Introducción", "Desarrollo"), book.chapters.map { it.title })
        assertEquals("Primer párrafo con dos partes.", book.chapters[0].text)
        assertEquals("Segundo capítulo.", book.chapters[1].text)
        assertEquals("Manual sintético", book.metadata.title)
        assertEquals(listOf("Equipo de Pruebas"), book.metadata.authors)
    }

    @Test
    fun htmlConCapitulosPorEncabezados() {
        val f = File(Fixtures.dir, "pagina.html").apply {
            writeText("""<html lang="es"><head><title>Relatos</title><meta name="author" content="A. Prueba"><script>x()</script></head>
<body><nav>menú</nav><h2>Primero</h2><p>Uno.</p><h2>Segundo</h2><p>Dos &amp; tres.</p></body></html>""")
        }
        val book = DocumentImporter.parseText(f)
        assertEquals(listOf("Primero", "Segundo"), book.chapters.map { it.title })
        assertEquals("Dos & tres.", book.chapters[1].text)
        assertEquals("Relatos", book.metadata.title)
        assertEquals("es", book.metadata.language)
        assertFalse(book.chapters.any { it.text.contains("menú") })
    }

    @Test
    fun fb2ConSeccionesYPortada() {
        val png = Base64.getEncoder().encodeToString(Fixtures.PNG)
        val f = File(Fixtures.dir, "cuento.fb2").apply {
            writeText("""<?xml version="1.0" encoding="UTF-8"?>
<FictionBook xmlns:l="http://www.w3.org/1999/xlink"><description><title-info><genre>prose</genre>
<author><first-name>Ana</first-name><last-name>Sintética</last-name></author><book-title>Cuentos FB2</book-title><lang>es</lang>
<coverpage><image l:href="#tapa"/></coverpage></title-info></description>
<body><section><title><p>Uno</p></title><p>Primer cuento.</p></section><section><title><p>Dos</p></title><p>Segundo cuento.</p></section></body>
<body name="notes"><section><p>nota</p></section></body>
<binary id="tapa" content-type="image/png">$png</binary></FictionBook>""")
        }
        val book = DocumentImporter.parseText(f)
        assertEquals(DocumentFormat.FB2, book.format)
        assertEquals(listOf("Uno", "Dos"), book.chapters.map { it.title })
        assertEquals("Primer cuento.", book.chapters[0].text)
        assertEquals(listOf("Ana Sintética"), book.metadata.authors)
        assertContentEquals(Fixtures.PNG, book.cover!!.bytes)
    }

    @Test
    fun deteccionDeFormatoPorContenido() {
        assertEquals(DocumentFormat.EPUB, FormatDetector.detect(Fixtures.epub3("sin_extension.bin")))
        assertEquals(DocumentFormat.DOCX, FormatDetector.detect(Fixtures.docx()))
        val pdf = File(Fixtures.dir, "x.dat").apply { writeBytes("%PDF-1.7\n".toByteArray()) }
        assertEquals(DocumentFormat.PDF, FormatDetector.detect(pdf))
        val mp3 = File(Fixtures.dir, "a.mp3").apply { writeBytes(byteArrayOf(0x49, 0x44, 0x33, 4, 0)) }
        assertEquals(DocumentFormat.MP3, FormatDetector.detect(mp3))
        val m4b = File(Fixtures.dir, "a.m4b").apply { writeBytes(byteArrayOf(0, 0, 0, 0x20) + "ftypM4B ".toByteArray()) }
        assertEquals(DocumentFormat.M4B, FormatDetector.detect(m4b))
    }

    @Test
    fun isbnValidaDigitoDeControl() {
        assertEquals("9788437604947", Isbn.extract("ISBN 978-84-376-0494-7"))
        assertEquals(null, Isbn.extract("978-84-376-0494-8"))
        assertEquals("843760494X", Isbn.extract("84-376-0494-X"))
    }

    @Test
    fun idiomaPorPalabrasFuncionales() {
        assertEquals("es", LanguageGuess.guess("El niño caminó por la calle y se detuvo en la esquina, como si buscara algo que no había perdido. Por eso la gente lo miraba con una sonrisa para que se sintiera mejor en el barrio."))
        assertEquals("en", LanguageGuess.guess("The boy walked down the street and stopped at the corner, as if he was looking for something that he had not lost. It was late and the city was quiet with lights on."))
        assertEquals(null, LanguageGuess.guess("corto"))
    }
}

class PdfTextCleanerTest {
    private fun page(n: Int, vararg body: String) = listOf("MI LIBRO DE PRUEBA", "") + body.toList() + listOf("", "$n")

    @Test
    fun quitaEncabezadosNumerosYUneParrafosYGuiones() {
        val pages = listOf(
            page(1, "Capítulo 1", "", "La tarde caía lentamente sobre la ciudad y las luces de", "los cafés se encendían una a una mientras la gente vol-", "vía a sus casas."),
            page(2, "Ana abrió la ventana para mirar la calle desierta y", "pensó en su hermano, que llegaría al día siguiente.", "Nadie la vio."),
            page(3, "Capítulo 2", "", "Al día siguiente salió el sol y el pueblo entero se", "reunió en la plaza para recibir al viajero."),
        )
        val r = PdfTextCleaner().clean(pages, "Mi libro")
        assertEquals(listOf("Capítulo 1", "Capítulo 2"), r.chapters.map { it.title })
        val c1 = r.chapters[0].text
        assertTrue(c1.contains("mientras la gente volvía a sus casas."), c1)
        assertTrue(c1.contains("Ana abrió la ventana para mirar la calle desierta y pensó en su hermano"), "párrafo que cruza la página: $c1")
        assertFalse(r.chapters.any { it.text.contains("MI LIBRO DE PRUEBA") })
        assertTrue(r.removedHeaderFooterLines >= 3)
        assertEquals(3, r.removedPageNumbers)
        assertFalse(c1.contains("\n2\n"))
    }

    @Test
    fun filtrosDesactivables() {
        val pages = (1..4).map { page(it, "Texto de la página $it con suficientes caracteres para no parecer escaneada.") }
        val r = PdfTextCleaner(PdfTextCleaner.Options(removeRepeatedHeadersFooters = false, removePageNumbers = false)).clean(pages, "T")
        assertTrue(r.chapters.single().text.contains("MI LIBRO DE PRUEBA"))
    }

    @Test
    fun pdfEscaneadoRequiereOcr() {
        val pages = (1..10).map { listOf("", "3") }
        val e = assertFailsWith<DocumentException> { PdfTextCleaner().clean(pages, "Escaneado") }
        assertEquals(DocumentError.NO_TEXT, e.error)
    }
}

class ChapterDetectorTest {
    @Test
    fun reconoceTitulosPeroNoParrafosQueEmpiezanIgual() {
        listOf("Capítulo 1", "CAPÍTULO XII", "Capítulo tres: La huida", "Chapter 4", "Prólogo", "Epílogo: el final", "Parte segunda")
            .forEach { assertTrue(ChapterDetector.isHeading(it), it) }
        listOf("Prefacio breve.", "Prólogo de la obra que el autor escribió en su juventud.", "El capítulo 3 explica todo,")
            .forEach { assertFalse(ChapterDetector.isHeading(it), it) }
    }
}
