package br.com.readingmax.data

import android.os.Looper
import br.com.readingmax.ui.StoryOptions
import br.com.readingmax.ui.renderStory
import br.com.readingmax.ui.writePng
import coil.imageLoader
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// Opt-in with -PliveCatalog=true. No saved user data, photos or API credentials.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveCatalogTest {
    @Test fun publicSampleWithExistingIsbns() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val output = File("build/preview/matrix").apply { mkdirs() }
        val run = async(Dispatchers.IO) {
            editionMatrix.forEachIndexed { index, book ->
                val art = app.loadArtwork(book, 720)
                val file = File(output, "$index.png")
                if (art.front != null) art.front.writePng(file.outputStream()) else file.delete()
                app.imageLoader.memoryCache?.clear()
                val cached = app.loadArtwork(book, 192, offline = true)
                if (book.isbn.isBlank()) assertNull(art.front)
                println("MATRIX $index ${book.isbn} front=${art.origin} spine=${art.spine != null} offline=${cached.front != null}")
                delay(1200)
            }
        }
        while (!run.isCompleted) {
            shadowOf(Looper.getMainLooper()).idle()
            delay(25)
        }
        run.await()
    }

    @Test fun exactEditionsKeepTheirCoversOfflineAndRenderDistinctStories() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val catalog = Catalog()
        val expected = linkedMapOf(
            "9786560050167" to 208,
            "9786555114744" to 208,
            "9788595084742" to 336,
            "9788595086081" to 320,
            "9788525406798" to null,
        )
        val output = File("build/preview/live").apply { mkdirs() }
        val results = async(Dispatchers.IO) {
            expected.mapValues { (isbn, pages) ->
                withTimeout(60_000) {
                    val hit = catalog.search(isbn).firstOrNull { it.book.isbn == isbn }
                    val book = catalog.complete(requireNotNull(hit) { "No edition for $isbn" })
                    assertEquals(isbn, book.isbn)
                    if (pages != null) assertEquals(isbn, pages, book.length)
                    val art = app.loadArtwork(book, 1280, spineEdge = null)
                    val image = requireNotNull(art.front) { "No cover for $isbn" }
                    assertTrue(art.origin in setOf(CoverOrigin.PUBLISHER, CoverOrigin.EDITION, CoverOrigin.ISBN))
                    val card = app.renderStory(book, image, StoryOptions(true, true, true, 5, "", ""))
                    card.writePng(File(output, "$isbn.png").outputStream())
                    app.imageLoader.memoryCache?.clear()
                    val cached = app.loadArtwork(book, 384, offline = true, spineEdge = null)
                    assertEquals(isbn, art.origin, cached.origin)
                    val thumbnail = requireNotNull(cached.front) { "Missing offline thumbnail for $isbn" }
                    println("$isbn ${book.title} pages=${book.length} source=${art.origin} " +
                        "front=${image.width}x${image.height} offline=${thumbnail.width}x${thumbnail.height}")
                    thumbnail
                }
            }
        }
        // Coil schedules lifecycle work on Robolectric's paused Android main thread.
        while (!results.isCompleted) {
            shadowOf(Looper.getMainLooper()).idle()
            delay(25)
        }
        val covers = results.await()
        assertFalse(covers.getValue("9786560050167").sameAs(covers.getValue("9786555114744")))
        assertFalse(covers.getValue("9788595084742").sameAs(covers.getValue("9788595086081")))
    }
}
