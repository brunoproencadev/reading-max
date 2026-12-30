package br.com.readingmax

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import br.com.readingmax.data.Catalog
import br.com.readingmax.domain.*
import br.com.readingmax.ui.CatalogScreen
import br.com.readingmax.ui.ReadingTheme
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "pt-rBR-w412dp-h892dp-420dpi")
class CatalogFlowTest {
    @get:Rule val compose = createComposeRule()

    private val catalog = Catalog(OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val body = when (request.url.encodedPath) {
            "/search.json" -> """{"docs":[{"key":"/works/OL1W","title":"O vale","author_name":["Ana"],
                "editions":{"docs":[{"key":"/books/OL222M","title":"O vale","publisher":["Rio"],"isbn":["9780306406157"]}]}}]}"""
            "/books/OL222M.json" -> """{"key":"/books/OL222M","title":"O vale","number_of_pages":336,
                "isbn_13":["9780306406157"],"contributors":[{"name":"Lia","role":"Translator"}]}"""
            "/works/OL1W/editions.json" -> """{"entries":[
                {"title":"O vale","publishers":["Serra"],"number_of_pages":263,"isbn_13":["9788525406798"]},
                {"title":"O vale","publishers":["Sul"],"isbn_13":["9788535902778"]}]}"""
            else -> error("Unexpected request")
        }
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(200).message("OK").body(body.toResponseBody()).build()
    }.build())

    private fun result(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Resultados").fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).performClick()
    }

    @Test fun photoNeedsApprovalAndCanBeReframedWithoutChangingTheChosenFace() {
        val bitmap = android.graphics.Bitmap.createBitmap(512, 74, android.graphics.Bitmap.Config.ARGB_8888)
        var selected: br.com.readingmax.data.BookPhoto? = null
        compose.setContent {
            ReadingTheme { br.com.readingmax.ui.PhotoCrop(bitmap, null, {}) { selected = it } }
        }
        fun click(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
        click("Lombada")
        click("Girar 90°")
        click("Conferir recorte")
        assertNull(selected)
        click("Voltar ao recorte")
        click("Conferir recorte")
        click("Usar esta foto")
        val result = requireNotNull(selected)
        assertEquals(br.com.readingmax.data.Face.SPINE, result.face)
        assertEquals(74, result.image.width)
        assertEquals(512, result.image.height)
    }

    @Test fun changingEditionDoesNotAddTheFirstResultOrDuplicateAnExistingIsbn() {
        val known = Book(title = "O vale", isbn = "9788535902778")
        val library = Library(listOf(Plan()), Preferences(), listOf(known),
            listOf(Reading(bookId = known.id, status = ReadingStatus.READING)), emptyList(), null)
        var opened: String? = null
        val added = mutableListOf<Book>()
        compose.setContent {
            ReadingTheme(false) {
                CatalogScreen(library, catalog, "O vale", {}, { opened = it }) { book, _, _ -> added += book }
            }
        }
        compose.onNodeWithText("Buscar").performClick()
        result("Usar esta edição")
        compose.onNodeWithText("Confira a edição").assertExists()
        compose.onNodeWithText("Autor ou autora").assertDoesNotExist()
        compose.waitUntil(6000) { compose.onAllNodesWithText("336 pág.", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Tradução · Lia").assertExists()
        compose.onNodeWithText("Total de páginas").assertDoesNotExist()
        compose.onNodeWithText("Escolher outra edição").performScrollTo().performClick()
        result("Já na estante")
        assertEquals(known.id, opened)
        assertTrue(added.isEmpty())
        result("Usar esta edição")
        compose.onNodeWithText("Total de páginas").assertDoesNotExist()
        compose.onNodeWithText("Adicionar à estante").performScrollTo().performClick()
        val book = added.single()
        assertEquals("Serra", book.publisher)
        assertEquals("9788525406798", book.isbn)
        assertEquals(263, book.length)
        assertEquals("Ana", book.author)
    }
}
