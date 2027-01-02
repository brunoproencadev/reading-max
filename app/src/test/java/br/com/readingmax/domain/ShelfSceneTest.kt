package br.com.readingmax.domain

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ShelfSceneTest {
    private val books = List(18) { index ->
        val b = Book(title = "Volume $index", length = 180)
        ShelfItem(Volume(b, Reading(bookId = b.id, status = ReadingStatus.READING), emptyList()), hasFront = true)
    }
    private val ids = books.map { it.id }
    private val plant = ShelfDecoration(kind = "PLANT", anchor = ids.first(), after = false)
    private val clock = ShelfDecoration(kind = "CLOCK", anchor = ids[5])
    private val settings = ShelfSettings(view = ShelfView.MIXED, theme = ShelfTheme.OAK,
        scene = ShelfScene(wall = "STUDY", objects = listOf(plant, clock)))

    @Test fun oldAndFutureSettingsFallBackWithoutInterpretingNamesAsFiles() {
        val old = Json.decodeFromString<ShelfSettings>("""{"theme":"NIGHT","view":"SPINES"}""")
        assertEquals(ShelfWall.NIGHT, old.wall)
        assertEquals(ShelfWall.STUDY, settings.wall)
        val future = settings.copy(scene = ShelfScene("UNKNOWN", listOf(plant.copy(kind = "../path"))))
        assertEquals(ShelfWall.OAK, future.wall)
        assertTrue(layoutShelf(books, 320f, future).flatMap { it.objects }.isEmpty())
        settings.validate(ids.toSet())
        fun invalid(vararg decorations: ShelfDecoration) = runCatching {
            settings.copy(scene = settings.scene.copy(objects = decorations.toList())).validate(ids.toSet())
        }.isFailure
        assertTrue(invalid(plant, plant))
        assertTrue(invalid(clock.copy(angle = 3)))
        assertTrue(invalid(plant.copy(scale = -1)))
        assertTrue(invalid(plant.copy(anchor = "missing")))
    }

    @Test fun propsAndBooksDoNotOverlapEvenAcrossRowsOrWithOnlyPropsOnOneRow() {
        for (width in listOf(42f, 320f, 560f)) for (mode in listOf(ShelfView.COVERS, ShelfView.MIXED, ShelfView.SPINES)) {
            val rows = layoutShelf(books, width, settings.copy(view = mode))
            assertEquals(ids, rows.flatMap { it.books }.map { it.volume.book.id })
            assertEquals(listOf(plant, clock), rows.flatMap { it.objects }.map { it.item })
            assertEquals(0f, rows.first().objects.first().x, .001f)
            assertEquals(rows.size, rows.map { it.key }.distinct().size)
            if (width == 42f) assertTrue(rows.any { it.books.isEmpty() })
            for (row in rows) {
                val slots = row.books.map { it.x to it.width } + row.objects.map { it.x to it.width }
                assertTrue(row.height > 0 && slots.all { it.second > 0 && it.first + it.second <= width + .001f })
                slots.sortedBy { it.first }.zipWithNext().forEach { (a, b) -> assertTrue(a.first + a.second < b.first) }
            }
        }
    }

    @Test fun aTemporaryFilterHidesTheAnchoredPropAndMovingOrScalingDoesNotChangeTheSavedOrder() {
        val filtered = layoutShelf(books.drop(1), 320f, settings).flatMap { it.objects }
        assertEquals(listOf(clock), filtered.map { it.item })
        val moved = plant.move(ids, 2)
        assertEquals(ids[1], moved.anchor)
        assertTrue(moved.after)
        assertEquals(plant, moved.move(ids, -2))
        assertEquals(plant, plant.move(ids, -1))
        assertTrue(clock.move(ids, 1000).after)
        assertEquals(ids.last(), clock.move(ids, 1000).anchor)
        val original = layoutShelf(books, 320f, settings).first().objects.first()
        val changed = settings.copy(scene = settings.scene.withObject(moved.copy(scale = 2)))
        val rows = layoutShelf(books, 320f, changed)
        assertEquals(ids, rows.flatMap { it.books }.map { it.volume.book.id })
        assertTrue(rows.flatMap { it.objects }.first().width > original.width)
        assertEquals(plant, settings.scene.objects.first())
    }
}
