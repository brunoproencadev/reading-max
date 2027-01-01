package br.com.readingmax.domain

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ShelfLayoutTest {
    private val mixed = ShelfSettings(view = ShelfView.MIXED)
    private fun item(i: Int, pages: Int? = 160, status: ReadingStatus = ReadingStatus.WISHLIST,
                     spine: Float? = null, front: Float? = .64f): ShelfItem {
        val book = Book(title = "Livro $i", length = pages, addedAt = i.toLong())
        val volume = Volume(book, Reading(bookId = book.id, status = status), emptyList())
        return ShelfItem(volume, frontRatio = front, spineRatio = spine, hasFront = front != null, hasSpine = spine != null)
    }

    @Test fun aRunOfThinSpinesSurroundsTheCurrentBookWithoutAForcedCoverOnEitherEnd() {
        val items = (0..8).map { i ->
            item(i, status = if (i == 5) ReadingStatus.READING else ReadingStatus.FINISHED,
                spine = if (i == 1 || i == 7) .18f else .064f)
        }
        val row = layoutShelf(items, 370f, mixed).single()
        assertEquals(listOf(5), row.books.indices.filter { row.books[it].cover })
        assertTrue(row.books[1].width > row.books.first().width * 1.5f)
        assertTrue(row.needsPicker)
        assertEquals(0f, row.books.first().x, .001f)
        assertTrue(row.books.last().right < 367f)
    }

    @Test fun denseLayoutUsesAvailableSpaceAndKeepsOrderAcrossWidthsAndMissingImages() {
        val items = List(132) { i -> item(i, pages = if (i%4 == 0) 690 else 130,
            status = ReadingStatus.READING, front = when (i % 7) { 0 -> 1.8f; 1 -> null; else -> .68f }) }
        for (width in listOf(64f, 320f, 372f, 560f)) {
            for (mode in listOf(ShelfView.MIXED, ShelfView.COVERS, ShelfView.SPINES)) {
                val rows = layoutShelf(items, width, mixed.copy(view = mode))
                assertEquals(items.map { it.volume }, rows.flatMap { it.books.map { slot -> slot.volume } })
                rows.forEach { row ->
                    assertEquals(0f, row.books.first().x, .01f)
                    assertTrue(row.books.last().right <= width + .01f)
                    assertTrue(row.books.all { it.width > 0 && it.height <= row.height && it.height > 0 })
                    row.books.zipWithNext().forEach { (a, b) -> assertTrue(b.x - a.right in 0f..3f) }
                }
                if (mode == ShelfView.MIXED && width > 300f) {
                    assertTrue(rows.first().books.any { it.cover })
                    assertTrue(rows.first().books.any { !it.cover })
                    assertTrue(rows.take(6).map { it.books.map { it.cover } }.distinct().size > 1)
                }
            }
        }
        assertTrue(layoutShelf(listOf(items.first()), 340f, mixed).single().books.single().cover)
        assertTrue(layoutShelf(emptyList(), 340f, mixed).isEmpty())
    }

    @Test fun explicitChoicesWinAndAutomaticIsOmittedFromOldBackups() {
        val a = item(1, status = ReadingStatus.READING)
        val b = item(2, spine = .09f)
        val chosen = mixed.withFacing(a.id, Facing.SPINE).withFacing(b.id, Facing.COVER)
        val row = layoutShelf(listOf(a, b), 350f, chosen).single()
        assertEquals(listOf(false, true), row.books.map { it.cover })
        assertEquals(row, layoutShelf(listOf(a, b), 350f, chosen).single())
        assertEquals(mixed, chosen.withFacing(a.id, Facing.AUTO).withFacing(b.id, Facing.AUTO))
        assertEquals(mixed, Json.decodeFromString<ShelfSettings>("""{"view":"MIXED"}"""))
        assertTrue(runCatching { chosen.validate(setOf(a.id)) }.isFailure)
        val audio = b.copy(volume = b.volume.copy(book = b.volume.book.copy(format = Format.AUDIO)))
        assertTrue(layoutShelf(listOf(audio), 350f, mixed.withFacing(b.id, Facing.SPINE)).single().books.single().cover)
    }

    @Test fun thicknessPrioritizesPhotoThenPublisherAndKeepsMissingMetadataStable() {
        val measured = item(0, 700).copy(depthRatio = .12f)
        val photographed = measured.copy(spineRatio = .07f, hasSpine = true)
        assertEquals(.07f, photographed.thickness, .001f)
        assertEquals(.12f, measured.thickness, .001f)
        assertTrue(item(1, 690).thickness > item(1, 120).thickness)
        assertTrue(item(1, null).thickness in .075f.. .17f)
        val before = layoutShelf(listOf(photographed), 372f, mixed)
        val after = layoutShelf(listOf(photographed.copy(frontRatio = .64f)), 372f, mixed)
        assertEquals(before, after)
    }

    @Test fun aRealSpineShouldNeverBeReplacedWithABlankCoverInMixedMode() {
        val onlySides = List(16) { item(it, spine = .075f, front = null) }
        assertTrue(layoutShelf(onlySides, 320f, mixed).flatMap { it.books }.none { it.cover })
        val last = item(18, status = ReadingStatus.READING)
        assertTrue(layoutShelf(onlySides + last, 320f, mixed).last().books.last().cover)
    }

    @Test fun aFullyPhotographedCollectionStillMixesBothFacesThroughout() {
        val items = List(96) { item(it, spine = .082f) }
        val rows = layoutShelf(items, 370f, mixed)
        assertTrue(rows.dropLast(1).all { row -> row.books.any { it.cover } && row.books.count { !it.cover } > 4 })
        assertTrue(rows.flatMap { it.books }.count { it.cover } < items.size / 3)
    }

    @Test fun groupingAndReorderingOnlySwapTheVisiblePair() {
        val volumes = listOf(item(1, status = ReadingStatus.FINISHED), item(2),
            item(3, status = ReadingStatus.READING), item(4, status = ReadingStatus.FINISHED)).map { it.volume }
        val settings = mixed.copy(order = ShelfOrder.MANUAL, groupByReading = true)
        val groups = settings.groups(settings.arrange(volumes))
        assertEquals(listOf(ReadingStatus.READING, ReadingStatus.WISHLIST, ReadingStatus.FINISHED), groups.map { it.status })
        val swap = settings.swap(volumes, volumes.first().book.id, volumes.last().book.id)
        assertEquals(listOf(volumes[3], volumes[1], volumes[2], volumes[0]), swap.arrange(volumes))
        assertEquals(listOf(volumes[3], volumes[0]), swap.groups(swap.arrange(volumes)).last().volumes)
    }
}
