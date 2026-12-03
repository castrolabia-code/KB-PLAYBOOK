package com.castrolabs.kbplaybook

import android.net.Uri
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.hasSetTextAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Biblioteca: elegir vista y orden, seleccionar libros con el botón visible y borrarlos (uno y varios). Datos sintéticos. */
@RunWith(AndroidJUnit4::class)
class LibraryManageTest {
    @get:org.junit.Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val graph get() = (ctx.applicationContext as KbApp).graph
    private val ids = mutableListOf<String>()

    private fun epub(title: String): File {
        val f = File(ctx.cacheDir, "lib-${System.nanoTime()}.epub")
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", "<container><rootfiles><rootfile full-path=\"c.opf\"/></rootfiles></container>")
            put("c.opf", """<package><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>$title</dc:title><dc:creator>Castro Labs Pruebas</dc:creator><dc:language>es</dc:language></metadata>
<manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/></spine></package>""")
            put("a.xhtml", "<html><body><h1>Uno</h1><p>Texto sintético de prueba para la biblioteca.</p></body></html>")
        }
        return f
    }

    @After
    fun cleanup(): Unit = runBlocking { graph.library.remove(ids.filter { graph.library.book(it) != null }) }

    private fun text(es: String, en: String) =
        if (compose.onAllNodesWithText(es).fetchSemanticsNodes().isNotEmpty()) es else en

    @Test
    fun verOrdenarSeleccionarYBorrar() {
        listOf("Zeta sintético de prueba", "Alfa sintético de prueba", "Beta sintético de prueba").forEach { t ->
            ids += runBlocking { graph.library.import(Uri.fromFile(epub(t)), false, null) {} }.id
        }
        compose.waitForIdle()
        compose.onAllNodesWithText(text("Biblioteca", "Library")).onFirst().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Alfa sintético de prueba", substring = true).fetchSemanticsNodes().isNotEmpty() }

        // Filtrar a los libros sintéticos de esta prueba (otras pruebas pueden dejar libros en la biblioteca).
        compose.onNode(hasSetTextAction()).performTextInput("sintético de prueba")
        compose.waitForIdle()

        // Vistas: solo portadas, cuadrícula y lista se eligen con un toque.
        compose.onNodeWithTag("view_menu").performScrollTo().performClick()
        compose.onNodeWithTag("view_COVERS").performClick()
        compose.onNodeWithContentDescription("Alfa sintético de prueba").assertExists()
        Evidence.screenshot("lib_portadas")
        // Estantes por autor: un estante con los tres libros sintéticos.
        compose.onNodeWithTag("view_menu").performScrollTo().performClick()
        compose.onNodeWithTag("shelf_AUTHOR").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Castro Labs Pruebas", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Castro Labs Pruebas  ·  3").onFirst().assertExists()
        Evidence.screenshot("lib_estantes")
        compose.onNodeWithTag("view_menu").performScrollTo().performClick()
        compose.onNodeWithTag("view_LIST").performClick()
        compose.waitForIdle()
        Evidence.screenshot("lib_lista")

        // Orden: por título y dirección explícita.
        compose.onNodeWithTag("sort_menu").performScrollTo().performClick()
        compose.onAllNodesWithText(text("Título", "Title"), substring = true).onFirst().performClick()
        compose.waitForIdle()

        // Seleccionar con el botón visible (sin pulsación larga) y borrar dos libros.
        compose.onNodeWithTag("select_mode").performScrollTo().performClick()
        compose.onNodeWithTag("library_books").performScrollToNode(hasText("Zeta sintético de prueba"))
        compose.onAllNodesWithText("Zeta sintético de prueba").onFirst().performClick()
        compose.onNodeWithTag("library_books").performScrollToNode(hasText("Beta sintético de prueba"))
        compose.onAllNodesWithText("Beta sintético de prueba").onFirst().performClick()
        Evidence.screenshot("lib_seleccion")
        compose.onNodeWithTag("delete_selected").performClick()
        compose.onNodeWithTag("confirm_delete").performClick()
        compose.waitUntil(10_000) { runBlocking { graph.library.book(ids[0]) == null && graph.library.book(ids[2]) == null } }
        assertEquals("Alfa sigue en la biblioteca", "Alfa sintético de prueba", runBlocking { graph.library.book(ids[1]) }?.title)

        // Mantener apretada la portada: menú con colección, corregir título y borrar.
        compose.onNodeWithTag("library_books").performScrollToNode(hasText("Alfa sintético de prueba"))
        compose.onAllNodesWithText("Alfa sintético de prueba").onFirst().performTouchInput { longClick() }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("menu_rename").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("menu_collection").assertExists()
        compose.onNodeWithTag("menu_delete").assertExists()
        Evidence.screenshot("lib_menu_portada")
        compose.onNodeWithTag("menu_rename").performClick()
        compose.onNode(hasSetTextAction() and hasText("Alfa sintético de prueba")).performTextReplacement("Alfa sintético corregido")
        compose.onAllNodesWithText(text("Entendido", "OK")).onFirst().performClick()
        compose.waitUntil(10_000) { runBlocking { graph.library.book(ids[1]) }?.title == "Alfa sintético corregido" }

        // «Todos mis libros» quita filtros y deja buscar.
        compose.onNodeWithTag("all_books").performScrollTo().performClick()
        compose.onNodeWithTag("library_search").performTextInput("corregido")
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Alfa sintético corregido").fetchSemanticsNodes().isNotEmpty() }

        // Borrar uno solo desde su ficha.
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("delete_selected").fetchSemanticsNodes().isEmpty() }
        compose.onAllNodesWithText("Alfa sintético corregido").onFirst().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("book_detail").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("book_detail").performScrollToNode(hasTestTag("delete_book"))
        compose.onNodeWithTag("delete_book").performClick()
        compose.onNodeWithTag("confirm_delete").performClick()
        compose.waitUntil(10_000) { runBlocking { graph.library.book(ids[1]) == null } }
        assertNull(runBlocking { graph.library.book(ids[1]) })
        Evidence.text("library_manage.txt", "vistas=ok orden=ok borrado_multiple=2 borrado_individual=1\n")
    }
}
