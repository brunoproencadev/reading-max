package br.com.readingmax.data

import android.graphics.Bitmap
import android.os.Looper
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.Format
import br.com.readingmax.domain.newId
import br.com.readingmax.ui.ImageFilter
import br.com.readingmax.ui.ImageTask
import br.com.readingmax.ui.sequence
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArtworkCoverageTest {
    @Test fun aMixedQueueHasOneTaskPerMissingPhysicalFaceAndOnlyFrontsForDigitalBooks() {
        val print = editionMatrix.first()
        val local = Book(title = "Um conto", frontPhoto = newId())
        val digital = Book(title = "Histórias", format = Format.DIGITAL)
        val complete = editionMatrix[4]
        val report = ArtworkCoverage(listOf(
            BookImages(print, null, false),
            BookImages(local, CoverOrigin.PHOTO, false),
            BookImages(digital, null, true),
            BookImages(complete, CoverOrigin.EDITION, true),
        ))
        assertEquals(listOf(ImageTask(print, Face.FRONT), ImageTask(print, Face.SPINE),
            ImageTask(local, Face.SPINE), ImageTask(digital, Face.FRONT)), report.sequence(ImageFilter.ALL))
        assertEquals(listOf(print, local), report.sequence(ImageFilter.SIDE).map { it.book })
        assertEquals(listOf(local, digital), report.pending.filter(ImageFilter.IDENTIFY::includes).map { it.book })
        assertEquals(2, report.manual)
        assertEquals(1, report.automatic)
    }

    @Test fun countsOnlyReadableFacesAcrossTheFullCollection() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val files = PhotoFiles(app)
        fun photo(face: Face) = files.write(BookPhoto(face, Bitmap.createBitmap(
            if (face == Face.FRONT) 100 else 20, 176, Bitmap.Config.ARGB_8888)))
        val front = photo(Face.FRONT)
        val spine = photo(Face.SPINE)
        val books = editionMatrix.mapIndexed { index, book ->
            when (index) {
                0 -> book.copy(frontPhoto = front, spinePhoto = spine)
                1 -> book.copy(frontPhoto = front)
                2 -> book.copy(spinePhoto = spine)
                3 -> book.copy(frontPhoto = newId(), spinePhoto = newId())
                4 -> book.copy(coverUrl = "https://covers.openlibrary.org/b/id/123-M.jpg?default=false")
                else -> book
            }
        } + Book(title = "Áudio", format = Format.AUDIO, frontPhoto = front)
        books.forEach { it.validate() }
        // Coil posts lifecycle checks to Robolectric's paused main looper even on cache misses.
        val scan = async(Dispatchers.IO) { app.artworkCoverage(books) }
        val coverage = withTimeout(15_000L) {
            while (!scan.isCompleted) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(10)
            }
            scan.await()
        }
        assertEquals(23, coverage.printCount)
        assertEquals(21, coverage.withoutFront)
        assertEquals(21, coverage.withoutSpine)
        assertEquals(1, coverage.both)
        assertEquals(5, coverage.manual)
        assertEquals(0, coverage.automatic)
        assertEquals(1, coverage.missingDigital)
        assertEquals(23, coverage.pending.size)
        assertTrue(coverage.pending.none { it.book.id == books[0].id })
        assertTrue(coverage.pending.single { it.book == books[1] }.needs(Face.SPINE))
        assertFalse(coverage.pending.single { it.book == books[23] }.needs(Face.SPINE))
        assertEquals(2, coverage.pending.count { it.needsEdition && it.book.format == Format.PRINT })
    }
}
