package br.com.readingmax

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.lifecycle.SavedStateHandle
import br.com.readingmax.data.BookPhoto
import br.com.readingmax.data.Catalog
import br.com.readingmax.data.Face
import br.com.readingmax.domain.*
import br.com.readingmax.ui.CatalogScreen
import br.com.readingmax.ui.PhotoDraft
import br.com.readingmax.ui.ReadingTheme
import br.com.readingmax.ui.photoDraft
import java.io.File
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
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "pt-rBR-w412dp-h892dp-420dpi")
class CatalogFlowTest {
    @get:Rule val compose = createComposeRule()

    private val catalog = Catalog(OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val body = when (request.url.encodedPath) {
            "/v1/works/editions" -> """{"results":[]}"""
            "/search.json" -> """{"docs":[{"key":"/works/OL1W","title":"O vale","author_name":["Ana"],
                "editions":{"docs":[{"key":"/books/OL222M","title":"O vale","publisher":["Rio"],"isbn":["9780306406157"]}]}}]}"""
            "/books/OL222M.json" -> """{"key":"/books/OL222M","title":"O vale","number_of_pages":336,
                "isbn_13":["9780306406157"],"contributors":[
                    {"name":"Lia","role":"Translator"},{"name":"Rui"},{"name":"Luz, Ana"}]}"""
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
        compose.waitForIdle()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).performClick()
    }

    @Test fun newBookSearchWaitsOnceForABrazilianEditionAndSkipsDuplicateIsbns() = kotlinx.coroutines.runBlocking {
        var calls = 0
        val service = Catalog(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val reply = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            val body = when (request.url.encodedPath) {
                "/search.json" -> """{"docs":[]}"""
                "/v1/works/editions" -> {
                    if (++calls == 1) return@addInterceptor reply.code(503).message("Pending")
                        .header("Retry-After", "1").body("""{"error":"SearchPending"}""".toResponseBody()).build()
                    """{"results":[{"work":{"credits":[{"name":"Ana","role":"A01"}]},"editions":[
                        {"isbn":"9788535914115","title":"O vale","product_form":"BA"},
                        {"isbn":"9788535914115","title":"Duplicado","product_form":"BA"}]}]}"""
                }
                else -> error("Unexpected request")
            }
            reply.code(200).message("OK").body(body.toResponseBody()).build()
        }.build())
        val hit = service.search("O vale").single()
        assertEquals("9788535914115", hit.book.isbn)
        assertEquals("Ana", hit.book.author)
        assertEquals(listOf(hit), service.search("O vale"))
        assertEquals(2, calls)
    }

    @Test fun photoNeedsApprovalAndCanBeReframedWithoutChangingTheChosenFace() {
        val bitmap = Bitmap.createBitmap(512, 74, Bitmap.Config.ARGB_8888)
        var selected: BookPhoto? = null
        val restore = StateRestorationTester(compose)
        restore.setContent {
            ReadingTheme { br.com.readingmax.ui.PhotoCrop(bitmap, null, {}) { selected = it } }
        }
        fun click(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()
        click("Lombada")
        click("Girar 90°")
        click("Conferir recorte")
        assertNull(selected)
        restore.emulateSavedInstanceStateRestore()
        click("Voltar ao recorte")
        click("Conferir recorte")
        click("Usar esta foto")
        val result = requireNotNull(selected)
        assertEquals(Face.SPINE, result.face)
        assertEquals(74, result.image.width)
        assertEquals(512, result.image.height)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun fourCornersStayOnTheChosenFaceAcrossAPreviewAndRotation() {
        val photo = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLUE)
            android.graphics.Canvas(this).drawRect(74f, 330f, 108f, 400f, android.graphics.Paint().apply {
                color = android.graphics.Color.YELLOW
            })
        }
        val cut = br.com.readingmax.data.FaceCrop(listOf(.17f,.05f,.28f,.035f,.28f,.98f,.17f,.95f))
        var approved: br.com.readingmax.data.FaceCrop? = null
        val restore = StateRestorationTester(compose)
        restore.setContent {
            ReadingTheme(false) {
                br.com.readingmax.ui.CropEditor(photo, Face.SPINE, cut, "A edição", {}) { _, _, value ->
                    approved = value
                }
            }
        }
        fun click(label: String) = compose.onNodeWithText(label).performScrollTo().performClick()
        click("Ajuste fino")
        click("Inferior direito")
        click("Conferir recorte")
        assertNull(approved)
        restore.emulateSavedInstanceStateRestore()
        click("Voltar ao recorte")
        click("Conferir recorte")
        click("Confirmar lombada")
        assertEquals(cut, approved)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun anApprovedScanStaysAttachedWhileConfirmingAnEditionAfterRecreation() {
        val library = Library(listOf(Plan()), Preferences(), emptyList(), emptyList(), emptyList(), null)
        val restore = StateRestorationTester(compose)
        lateinit var draft: PhotoDraft
        var saved: BookPhoto? = null
        restore.setContent {
            ReadingTheme(false) {
                draft = photoDraft("catalog")
                CatalogScreen(library, catalog, "O vale", {}, {}) { _, _, photo -> saved = photo }
            }
        }
        compose.runOnIdle { draft.start(Bitmap.createBitmap(75, 550, Bitmap.Config.ARGB_8888)) }
        compose.onNodeWithText("Lombada").performClick()
        compose.onNodeWithText("Conferir recorte").performScrollTo().performClick()
        compose.onNodeWithText("Usar esta foto").performScrollTo().performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Foto pronta para a lombada").fetchSemanticsNodes().isNotEmpty() }
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Foto pronta para a lombada").assertExists()
        compose.onNodeWithText("Buscar").performClick()
        result("Usar esta edição")
        compose.waitUntil(6000) { compose.onAllNodesWithText("Tradução · Lia").fetchSemanticsNodes().isNotEmpty() }
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Adicionar à estante").performScrollTo().performClick()
        assertEquals(Face.SPINE, saved?.face)
        assertEquals(550, saved?.image?.height)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun savedStateOnlyHoldsATemporaryReferenceAndWarnsWhenTheFileExpires() {
        val folder = File(org.robolectric.RuntimeEnvironment.getApplication().cacheDir, "draft-test")
        val state = SavedStateHandle()
        val draft = PhotoDraft(state, folder)
        val raw = Bitmap.createBitmap(120, 540, Bitmap.Config.ARGB_8888)
        raw.eraseColor(android.graphics.Color.YELLOW)
        compose.runOnIdle { draft.start(raw) }
        assertTrue(folder.listFiles().isNullOrEmpty())
        assertTrue(PhotoDraft(state, folder).missing)
        compose.runOnIdle { draft.approve(BookPhoto(Face.SPINE, Bitmap.createBitmap(raw, 5, 20, 50, 510))) }
        compose.waitUntil(5000) { compose.runOnIdle { !draft.loading } }
        val token = state.get<String>(state.keys().single())
        assertEquals(folder.listFiles()!!.single().name, token)
        val restored = compose.runOnIdle { PhotoDraft(state, folder) }
        compose.waitUntil(5000) { compose.runOnIdle { !restored.loading } }
        val result = requireNotNull(restored.approved)
        assertEquals(Face.SPINE, result.face)
        assertEquals(50, result.image.width)
        assertEquals(510, result.image.height)
        assertEquals(android.graphics.Color.YELLOW, result.image.getPixel(0, 0))
        compose.runOnIdle { restored.clear() }
        assertTrue(folder.listFiles()!!.isEmpty())
        assertTrue(state.keys().isEmpty())
        val expired = compose.runOnIdle { PhotoDraft(SavedStateHandle(mapOf("photo" to token)), folder) }
        compose.waitUntil(5000) { compose.runOnIdle { !expired.loading } }
        assertTrue(expired.missing)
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
        compose.onNodeWithText("Outros créditos · Rui, Luz, Ana").assertExists()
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
