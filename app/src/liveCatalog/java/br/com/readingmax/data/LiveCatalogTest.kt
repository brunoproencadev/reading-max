package br.com.readingmax.data

import android.os.Looper
import br.com.readingmax.ReadingApplication
import br.com.readingmax.domain.*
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
    @Test fun realGalleryAfterExplicitApprovalOpensBothLateralTexturesOffline() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as ReadingApplication
        val folder = File("build/preview/laterals").apply { mkdirs() }
        val job = async(Dispatchers.IO) {
            val resolver = app.editionResolver()
            val samples = editionMatrix.take(2)
            val sides = samples.map { book ->
                app.repository.saveBook(book, Reading(bookId = book.id, status = ReadingStatus.WISHLIST))
                resolver.resolve(book, app.loadArtwork(book, 360, offline = true))
                val entry = app.database.artwork().forBook(book.id).single { it.face == Face.SPINE }
                assertEquals(ImageOutcome.REVIEW, entry.outcome)
                val photo = entry.selection.options.first()
                val full = requireNotNull(app.fetchImage(photo, 1536, offline = true))
                val hints = requireNotNull(full.suggestFaces())
                val crop = requireNotNull(hints.spine)
                println("CROP ${book.isbn} ${crop.corners}")
                resolver.choose(book, entry, photo, crop)
                app.imageLoader.memoryCache?.clear()
                val art = app.loadArtwork(book, 960, offline = true)
                assertEquals(CoverOrigin.PUBLISHER, art.origin)
                assertEquals(CoverOrigin.BAU, art.spineOrigin)
                val texture = requireNotNull(art.spine)
                assertTrue(texture.width in 21..55)
                assertTrue(texture.height >= 480)
                assertFalse(requireNotNull(art.spineImage).exportable)
                texture.writePng(File(folder, "${book.isbn}.png").outputStream())
                texture
            }
            assertFalse(sides.first().sameAs(sides.last()))
            assertEquals(2, app.artworkCoverage(samples).both)
        }
        while (!job.isCompleted) {
            shadowOf(Looper.getMainLooper()).idle()
            delay(20)
        }
        job.await()
    }

    @Test fun completesExistingBooksAndRetainsTheirFacesOffline() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as ReadingApplication
        val dir = File("build/preview/resolved").apply { mkdirs() }
        val result = async(Dispatchers.IO) {
            val resolver = app.editionResolver()
            val before = app.artworkCoverage(editionMatrix)
            editionMatrix.forEachIndexed { index, book ->
                app.repository.saveBook(book, Reading(bookId = book.id, status = ReadingStatus.WISHLIST))
                val initial = app.loadArtwork(book, 240, offline = true)
                resolver.resolve(book, initial)
                app.imageLoader.memoryCache?.clear()
                val cached = app.loadArtwork(book, 420, offline = true)
                val file = File(dir, "$index.png")
                if (cached.front == null) file.delete() else cached.front.writePng(file.outputStream())
                val states = app.database.artwork().forBook(book.id).joinToString { row ->
                    "${row.face}=${row.outcome}(${row.selection.selected?.origin ?: row.selection.options.map { it.type }})"
                }
                println("RESOLVED $index ${book.isbn} offline=${cached.origin} side=${cached.spineOrigin} $states")
                if (book.isbn.isEmpty()) assertNull(cached.front)
            }
            val after = app.artworkCoverage(editionMatrix)
            println("PRINT before=${before.withoutFront} after=${after.withoutFront} side=${after.withoutSpine} both=${after.both}")
            assertEquals(24, app.repository.snapshot().books.size)
            assertTrue("Expected additional covers", after.withoutFront < 7)
            assertEquals(CoverOrigin.BAU, after.entries[8].front)
            assertEquals(CoverOrigin.BAU, after.entries[14].front)
            assertEquals(CoverOrigin.PUBLISHER, after.entries.first().front)
            assertEquals(1, after.missingDigital)
        }
        while (!result.isCompleted) {
            shadowOf(Looper.getMainLooper()).idle()
            delay(15)
        }
        result.await()
    }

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
