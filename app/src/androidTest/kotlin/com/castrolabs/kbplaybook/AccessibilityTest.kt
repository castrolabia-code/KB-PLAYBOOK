package com.castrolabs.kbplaybook

import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Auditoría de accesibilidad (fase 9) en la app real: en cada pantalla, todo lo que se puede tocar
 * debe tener un nombre para TalkBack (texto o descripción) y una zona táctil de al menos 48 × 48 dp
 * (pauta de Android y WCAG 2.5.8). Con libros sintéticos para que la biblioteca no esté vacía.
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityTest {
    @get:org.junit.Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph get() = (ctx.applicationContext as KbApp).graph
    private val ids = mutableListOf<String>()
    private val problems = linkedSetOf<String>()
    private var checked = 0

    @After
    fun cleanup(): Unit = runBlocking { graph.library.remove(ids.filter { graph.library.book(it) != null }) }

    private fun epub(title: String): File {
        val f = File(ctx.cacheDir, "a11y-${System.nanoTime()}.epub")
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"c.opf\"/></rootfiles></container>")
            put("c.opf", """<package><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>$title</dc:title><dc:creator>Castro Labs Pruebas</dc:creator><dc:language>es</dc:language></metadata>
<manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/></spine></package>""")
            put("a.xhtml", "<html><body><h1>Uno</h1><p>Texto sintético de prueba de accesibilidad.</p></body></html>")
        }
        return f
    }

    private fun label(n: SemanticsNode): String {
        val c = n.config
        return listOfNotNull(
            c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" "),
            c.getOrNull(SemanticsProperties.Text)?.joinToString(" "),
            c.getOrNull(SemanticsProperties.EditableText)?.text,
            c.getOrNull(SemanticsActions.OnClick)?.label,
        ).joinToString(" ").trim()
    }

    /** Revisa los controles tocables que están en pantalla ahora. */
    private fun audit(screen: String) {
        compose.waitForIdle()
        val min = 48f * ctx.resources.displayMetrics.density - 1f
        compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { n ->
            if (!n.layoutInfo.isPlaced) return@forEach
            checked++
            val name = label(n)
            val tag = n.config.getOrNull(SemanticsProperties.TestTag).orEmpty()
            val id = "$screen · ${name.ifEmpty { "(sin nombre)" }.take(40)}${if (tag.isNotEmpty()) " [$tag]" else ""}"
            if (name.isEmpty()) problems += "$id: sin nombre para TalkBack"
            // Zona táctil real (la que usan TalkBack y el sistema de toques): Compose la extiende a 48 dp
            // aunque el control se dibuje más chico. Solo se mide si el control se ve entero en pantalla.
            val visible = n.boundsInRoot
            val entero = visible.width >= n.size.width - 1 && visible.height >= n.size.height - 1
            val touch = n.touchBoundsInRoot
            val w = touch.width; val h = touch.height
            if (entero && (w < min || h < min)) {
                val d = ctx.resources.displayMetrics.density
                problems += "$id: zona táctil ${(w / d).toInt()}×${(h / d).toInt()} dp (dibujo ${(n.size.width / d).toInt()}×${(n.size.height / d).toInt()} dp)"
            }
        }
    }

    /** Recorre una lista desplazable entera, auditando cada tramo visible. */
    private fun auditScrolling(screen: String) {
        audit(screen)
        val lists = compose.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes()
        if (lists.isEmpty()) return
        val rows = lists.first().config.getOrNull(SemanticsProperties.CollectionInfo)?.rowCount ?: return
        val node = compose.onAllNodes(hasScrollToIndexAction()).onFirst()
        var i = 4
        while (i < rows) { node.performScrollToIndex(i); audit(screen); i += 4 }
    }

    private fun tab(es: String, en: String) {
        val t = if (compose.onAllNodesWithText(es).fetchSemanticsNodes().isNotEmpty()) es else en
        compose.onAllNodesWithText(t).onFirst().performClick()
        compose.waitForIdle()
        Thread.sleep(500)
    }

    @Test
    fun controlesConNombreYZonaTactilSuficiente() {
        listOf("Alfa accesible sintético", "Beta accesible sintético").forEach { t ->
            ids += runBlocking { graph.library.import(Uri.fromFile(epub(t)), false, null) {} }.id
        }
        compose.waitForIdle()
        auditScrolling("Inicio")

        tab("Biblioteca", "Library")
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Alfa accesible sintético", substring = true).fetchSemanticsNodes().isNotEmpty() }
        listOf("view_COVERS", "view_GRID", "view_LIST", "shelf_AUTHOR").forEach { v ->
            compose.onNodeWithTag("view_menu").performScrollTo().performClick()
            compose.waitForIdle()
            audit("Biblioteca menú Ver")
            compose.onNodeWithTag(v).performClick()
            audit("Biblioteca $v")
        }

        tab("Voice Lab", "Voice Lab")
        auditScrolling("Voice Lab")
        tab("Ajustes", "Settings")
        auditScrolling("Ajustes")

        // Al final, la hoja de Filtros (queda abierta: no hace falta cerrarla).
        tab("Biblioteca", "Library")
        compose.onNodeWithTag("filters").performScrollTo().performClick()
        Thread.sleep(800)
        audit("Biblioteca Filtros")

        val report = buildString {
            appendLine("controles_revisados=$checked problemas=${problems.size}")
            problems.forEach { appendLine(it) }
        }
        Evidence.text("accesibilidad.txt", report)
        assertTrue(report, problems.isEmpty())
    }
}
