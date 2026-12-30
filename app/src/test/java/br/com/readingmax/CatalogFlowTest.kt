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
                "editions":{"docs":[{"title":"O vale","publisher":["Rio"],"isbn":["9780306406157"]}]}}]}"""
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

    @Test fun changingEditionDoesNotAddTheFirstResultOrDuplicateAnExistingIsbn() {
        val known = Book(title = "O vale", isbn = "9788535902778")
        val library = Library(listOf(Plan()), Preferences(), listOf(known),
            listOf(Reading(bookId = known.id, status = ReadingStatus.READING)), emptyList(), null)
        var opened: String? = null
        val added = mutableListOf<Book>()
        compose.setContent {
            ReadingTheme(false) {
                CatalogScreen(library, catalog, "O vale", {}, { opened = it }) { book, _ -> added += book }
            }
        }
        compose.onNodeWithText("Buscar").performClick()
        result("Usar esta edição")
        compose.onNodeWithText("Confira a edição").assertExists()
        compose.onNodeWithText("Autor ou autora").assertDoesNotExist()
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
