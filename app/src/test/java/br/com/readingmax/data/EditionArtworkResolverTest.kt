package br.com.readingmax.data

import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import br.com.readingmax.data.artwork.*
import br.com.readingmax.domain.*
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditionArtworkResolverTest {
    private val app = RuntimeEnvironment.getApplication()
    private val db = Room.inMemoryDatabaseBuilder(app, ReadingDatabase::class.java).build()
    private val repo = LibraryRepository(db, PhotoFiles(app))
    private val book = editionMatrix[8]
    private val isbn = book.isbn
    private val reading = Reading(bookId = book.id, status = ReadingStatus.READING)
    private val item = EditionImage(isbn, ImageType.FRONT, CoverOrigin.BAU,
        "https://public.kafka.com.br/covers/$isbn.jpg", "https://meta.kafka.com.br/v1/editions?isbn=$isbn")
    private val side = item.copy(type = ImageType.SPINE, url = "https://public.kafka.com.br/assets/$isbn/side.jpg")
    private fun bitmap(width: Int = 180, color: Int = Color.RED): Bitmap {
        val image = Bitmap.createBitmap(width, 280, Bitmap.Config.ARGB_8888)
        image.eraseColor(color)
        for (i in 0 until width) for (j in 0..100) image.setPixel(i,j, Color.BLACK)
        return image
    }

    @After fun close() = db.close()

    @Test fun approvedCutSurvivesImageCacheEvictionAndIsRemovedWithTheCopy() = runBlocking {
        val application = app as br.com.readingmax.ReadingApplication
        val store = application.repository
        val photos = PhotoFiles(application)
        val copy = book.copy(frontPhoto = null)
        store.saveBook(copy, reading, BookPhoto(Face.FRONT, bitmap()))
        val saved = store.snapshot().books.single()
        val angle = item.copy(type = ImageType.PERSPECTIVE, review = true)
        val resolver = EditionArtworkResolver(application.database, listOf(ArtworkProvider {
            ImageSet(listOf(angle))
        }), { bitmap(280) }, files = photos)
        resolver.resolve(saved, Artwork(front = bitmap(), origin = CoverOrigin.PHOTO))
        val index = application.database.artwork()
        val pending = index.forBook(saved.id).single { it.face == Face.SPINE }
        val crop = FaceCrop(listOf(.1f,.04f,.24f,.06f,.24f,.98f,.11f,.95f))
        resolver.choose(saved, pending, pending.selection.options.single(), crop)
        // The fake provider never wrote to Coil. This read can only succeed from
        // the file of the approved cut, independent of a connection or cache.
        val selection = index.forBook(saved.id).single { it.face == Face.SPINE }.selection
        val file = photos.file(requireNotNull(selection.approvedId))
        assertTrue(file.isFile)
        val art = application.loadArtwork(saved, 720, offline = true)
        assertNotNull(art.front)
        assertNotNull(art.spine)
        assertEquals(CoverOrigin.BAU, art.spineOrigin)
        assertFalse(requireNotNull(art.spineImage).exportable)
        store.removeBook(saved.id)
        assertFalse(file.exists())
    }

    @Test fun aPaddedCoverCannotBecomeALateralCandidate() = runBlocking {
        repo.saveBook(book, reading)
        val flat = bitmap(340).apply {
            eraseColor(Color.WHITE)
            android.graphics.Canvas(this).drawRect(77f, 0f, 263f, 280f, android.graphics.Paint().apply {
                color = Color.BLUE
            })
        }
        val service = EditionArtworkResolver(db, listOf(ArtworkProvider { ImageSet(listOf(item)) }), { flat })
        service.resolve(book, Artwork())
        val rows = db.artwork().forBook(book.id)
        assertEquals(ImageType.PADDED_FRONT, rows.first().selection.options.single().type)
        assertEquals(ImageOutcome.MISSING, rows.last().outcome)
    }

    @Test fun approvingOneLateralCutKeepsTheFrontAndThePermissionAndSurvivesReopening() = runBlocking {
        repo.saveBook(book, reading)
        val angled = item.copy(url = "https://public.kafka.com.br/assets/$isbn/view.png", type = ImageType.PERSPECTIVE)
        val original = bitmap(280)
        val resolver = EditionArtworkResolver(db, listOf(ArtworkProvider { ImageSet(listOf(item, angled)) }),
            { if (it == item) bitmap() else original })
        resolver.resolve(book, Artwork())
        val found = db.artwork().forBook(book.id)
        val row = found.single { it.face == Face.SPINE }
        val candidate = row.selection.options.single()
        assertTrue(runCatching { resolver.choose(book, row, candidate, FaceCrop.full) }.isFailure)
        val cut = FaceCrop(listOf(.2f, .1f, .3f, .05f, .3f, .95f, .2f, .9f))
        resolver.choose(book, row, candidate, cut)
        val reviewed = db.artwork().forBook(book.id)
        assertEquals(found.first(), reviewed.first())
        val selection = reviewed.last().selection
        assertTrue(selection.chosen)
        val saved = requireNotNull(selection.selected)
        assertEquals(ImageType.SPINE, saved.type)
        assertFalse(saved.exportable)
        assertEquals(cut, saved.crop)
        assertTrue(requireNotNull(saved.crop?.render(original)).width in 26..35)
        assertTrue(runCatching { resolver.choose(book, row, candidate, cut) }.isFailure)
        repo.saveBook(book.copy(isbn = "9788525406798"), reading)
        assertTrue(db.artwork().forBook(book.id).isEmpty())
    }

    @Test fun sharingOnlyUsesAnEligibleSourceOfTheSameCoverAndChecksEachFaceSeparately() = runBlocking {
        val art = Artwork(front = bitmap(), spine = bitmap(24), origin = item.origin,
            spineOrigin = side.origin, frontImage = item, spineImage = side)
        assertFalse(item.exportable)
        val different = art.forStory(book) { bitmap(color = Color.BLUE) }
        assertNull(different.front)
        assertNull(different.spine)
        val fromLibrary = art.forStory(book) { bitmap() }
        assertEquals(CoverOrigin.ISBN, fromLibrary.origin)
        assertNotNull(fromLibrary.front)
        assertNull(fromLibrary.spine)
        val photo = art.copy(frontImage = null, origin = CoverOrigin.PHOTO, spineImage = side.copy(social = true))
        assertEquals(photo, photo.forStory(book) { error("Do not query for a photo") })
    }

    @Test fun legacyDecisionReplacesAnOldNegativeResultOnlyForTheFront() = runBlocking {
        val existing = book.copy(coverUrl = "https://covers.openlibrary.org/b/id/987-M.jpg?default=false")
        repo.saveBook(existing, reading)
        val service = EditionArtworkResolver(db, listOf(ArtworkProvider { ImageSet() }), { null })
        service.resolve(existing, Artwork())
        val spine = db.artwork().forBook(existing.id).single { it.face == Face.SPINE }
        repo.resolveLegacyCover(existing, true)
        assertEquals(listOf(spine), db.artwork().forBook(existing.id))
    }

    @Test fun retriesAndRejectsPlaceholdersAndOtherVolumesWhileFallingThroughSources() = runBlocking {
        repo.saveBook(book, reading)
        val wrong = item.copy(isbn = "9788525406798")
        val placeholder = item.copy(url = "https://public.kafka.com.br/assets/$isbn/empty.jpg")
        val service = EditionArtworkResolver(db, listOf(
            ArtworkProvider { throw IOException("offline") },
            ArtworkProvider { ImageSet(listOf(wrong, placeholder, item, side, side), .1f) }
        ), { source ->
            when (source) {
                wrong -> fail("Different volume must never be fetched").let { null }
                placeholder -> bitmap().also { it.eraseColor(Color.WHITE) }
                item -> bitmap()
                side -> bitmap(26)
                else -> null
            }
        })
        service.resolve(book, Artwork())
        val rows = db.artwork().forBook(book.id).associateBy { it.face }
        assertEquals(item, rows[Face.FRONT]!!.selection.selected)
        assertEquals(side, rows[Face.SPINE]!!.selection.selected)
        assertTrue(rows.values.all { it.outcome == ImageOutcome.PRESENT })
        assertEquals(.1f, rows[Face.SPINE]!!.ratio!!, .01f)
        assertEquals(1, repo.snapshot().books.size)
    }

    @Test fun rateLimitSurvivesReopenButPermanentAbsenceExpiresWithinADay() = runBlocking {
        repo.saveBook(book, reading)
        val service = EditionArtworkResolver(db, listOf(ArtworkProvider { throw RetryAt(98_000L) }), { null })
        service.resolve(book, Artwork(), now = 1_000)
        val first = db.artwork().forBook(book.id)
        assertTrue(first.size == 2 && first.all { it.outcome == ImageOutcome.RETRY && it.checkAfter == 98_000L })
        val resumed = EditionArtworkResolver(db, listOf(ArtworkProvider { ImageSet() }), { null })
        resumed.resolve(book, Artwork(), now = 60_000L)
        assertEquals(first, db.artwork().forBook(book.id))
        resumed.resolve(book, Artwork(), now = 99_000L)
        val empty = db.artwork().forBook(book.id)
        assertTrue(empty.size == 2 && empty.all {
            it.outcome == ImageOutcome.MISSING && it.checkAfter - 99_000L in 1..86_400_000L
        })
    }

    @Test fun lateResultsNeverOverwriteAPhotoOrChangeTheEdition() = runBlocking {
        repo.saveBook(book, reading)
        val service = EditionArtworkResolver(db, listOf(ArtworkProvider {
            repo.setPhoto(book, Face.SPINE, bitmap(36))
            ImageSet(listOf(item, side))
        }), { bitmap() })
        service.resolve(book, Artwork())
        assertTrue(db.artwork().forBook(book.id).isEmpty())
        val updated = repo.snapshot().books.single()
        assertNotNull(updated.spinePhoto)
        val next = EditionArtworkResolver(db, listOf(ArtworkProvider {
            repo.saveBook(updated.copy(isbn = "9788525406798"), reading)
            ImageSet(listOf(item))
        }), { bitmap() })
        next.resolve(updated, Artwork(spine = bitmap(36)))
        assertTrue(db.artwork().forBook(book.id).isEmpty())
        assertEquals("9788525406798", repo.snapshot().books.single().isbn)
    }

    @Test fun conflictingFrontsAndPerspectivePhotosNeedTheReaderAndNeverCountAsASpine() = runBlocking {
        repo.saveBook(book, reading)
        val other = item.copy(origin = CoverOrigin.EDITION,
            url = "https://covers.openlibrary.org/b/id/123-L.jpg?default=false")
        val mockup = item.copy(url = "https://public.kafka.com.br/assets/$isbn/angle.png")
        val service = EditionArtworkResolver(db, listOf(ArtworkProvider { ImageSet(listOf(other, item, mockup)) }), {
            when (it) {
                other -> bitmap(color = Color.BLUE)
                item -> bitmap()
                mockup -> bitmap(280)
                else -> null
            }
        })
        service.resolve(book, Artwork())
        val rows = db.artwork().forBook(book.id)
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.outcome == ImageOutcome.REVIEW && it.selection.selected == null })
        val lateral = rows.single { it.face == Face.SPINE }
        assertEquals(ImageType.PERSPECTIVE, lateral.selection.options.single().type)
        val front = rows.single { it.face == Face.FRONT }
        assertTrue(front.selection.options.containsAll(listOf(item,other)))
        service.choose(book, front, item)
        service.resolve(book, Artwork(), force = true)
        assertEquals(item, db.artwork().forBook(book.id).first().selection.selected)
        repo.removeBook(book.id)
        assertTrue(db.artwork().forBook(book.id).isEmpty())
    }

    @Test fun noIsbnMeansNoSilentTextSearchEvenWithAMatchingTitle() = runBlocking {
        val copy = book.copy(isbn = "")
        repo.saveBook(copy, reading)
        val service = EditionArtworkResolver(db, listOf(ArtworkProvider { error("private title") }), { null })
        service.resolve(copy, Artwork())
        assertEquals(listOf(ImageOutcome.IDENTIFY, ImageOutcome.IDENTIFY), db.artwork().forBook(book.id).map { it.outcome })
    }

    @Test fun aFrontOnlyFailureDoesNotScheduleRepeatedSpineRequests() = runBlocking {
        repo.saveBook(book, reading)
        val service = EditionArtworkResolver(db, listOf(ArtworkProvider { ImageSet() }),
            { null }, listOf(ArtworkProvider { throw RetryAt(88_000L) }))
        service.resolve(book, Artwork(), now = 1000)
        val rows = db.artwork().forBook(book.id)
        assertEquals(ImageOutcome.RETRY, rows.single { it.face == Face.FRONT }.outcome)
        assertEquals(ImageOutcome.MISSING, rows.single { it.face == Face.SPINE }.outcome)
    }

    @Test fun aTemporaryOutageKeepsTheReadableEditionThatWasAlreadyCached() = runBlocking {
        repo.saveBook(book, reading)
        val service = EditionArtworkResolver(db, listOf(ArtworkProvider { throw IOException() }), { null })
        service.resolve(book, Artwork(front = bitmap(), origin = item.origin, frontImage = item))
        val front = db.artwork().forBook(book.id).first()
        assertEquals(ImageOutcome.PRESENT, front.outcome)
        assertEquals(item, front.selection.selected)
        assertEquals(CoverOrigin.BAU, front.firstOrigin)
    }

    @Test fun cancellationLeavesOnlyCommittedRowsAndResumeSkipsAlreadyCompleteBooks() = runBlocking {
        val second = editionMatrix[14]
        listOf(book, second).forEach { repo.saveBook(it, Reading(bookId = it.id, status = ReadingStatus.READING)) }
        val paused = CompletableDeferred<Unit>()
        var stop = true
        val calls = mutableListOf<String>()
        val service = EditionArtworkResolver(db, listOf(ArtworkProvider { current ->
            calls += current.isbn
            if (current == second && stop) {
                paused.complete(Unit)
                awaitCancellation()
            }
            ImageSet(listOf(item.copy(isbn = current.isbn), side.copy(isbn = current.isbn)))
        }), { bitmap(if (it.type == ImageType.FRONT) 180 else 28) })
        val progress = mutableListOf<Int>()
        val books = listOf(book, book, second)
        suspend fun fill() = service.fill(books, false, { Artwork() }, { done, _ -> progress.add(done) })
        val job = launch { fill() }
        withTimeout(3000) { paused.await() }
        job.cancelAndJoin()
        assertEquals(2, db.artwork().forBook(book.id).size)
        assertTrue(db.artwork().forBook(second.id).isEmpty())
        stop = false
        fill()
        assertEquals(listOf(book.isbn, second.isbn, second.isbn), calls)
        assertEquals(2, db.artwork().forBook(second.id).size)
        assertEquals(2, repo.snapshot().books.size)
    }
}
