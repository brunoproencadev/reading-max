package br.com.readingmax

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import br.com.readingmax.domain.*
import br.com.readingmax.data.BookPhoto
import br.com.readingmax.data.Face
import br.com.readingmax.data.PhotoFiles
import br.com.readingmax.ui.writePng
import br.com.readingmax.widget.widgetViews
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "pt-rBR-w412dp-h892dp-320dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val day = LocalDate.of(2026, 12, 21)
    private val books = listOf("Tempo de maré", "O último trem", "Cartas de Clara", "Caderno de estrelas",
        "Amanhã", "Casa do vento").map { Book(title = it, author = "Ana Moraes", length = 180) }
    private val attempts = books.map { Reading(bookId = it.id, status = ReadingStatus.READING) }
    private val library = Library(listOf(Plan(since = day.toEpochDay())), Preferences(), books, attempts,
        listOf(Session(readingId = attempts.first().id, day = day.toEpochDay(), start = 40, end = 72, seconds = 900)), null)

    private fun render(layout: Int, hidden: Boolean = false, data: Library = library): View {
        val views = runBlocking { app.widgetViews(layout, data, day, hidden) }
        return views.apply(app, FrameLayout(app))
    }

    private fun View.resize(width: Int, height: Int) {
        measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        layout(0, 0, width, height)
    }

    private fun View.preview(name: String, width: Int, height: Int) {
        resize(width, height)
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(image))
        val file = File("build/preview/widget-$name.png")
        file.parentFile!!.mkdirs()
        image.writePng(file.outputStream())
    }

    private val slots = listOf(R.id.cover_1, R.id.cover_2, R.id.cover_3, R.id.cover_4, R.id.cover_5, R.id.cover_6)

    @Test @Config(sdk = [26, 35])
    fun providerUsesCellCountsAndLivePreviewOnlyWhenSupported() {
        val ns = "http://schemas.android.com/apk/res/android"
        for ((id, columns, rows) in listOf(Triple(R.xml.widget_goal, 2, 2),
            Triple(R.xml.widget_book, 4, 2), Triple(R.xml.widget_shelf, 4, 4))) {
            app.resources.getXml(id).use { xml ->
                while (xml.next() != org.xmlpull.v1.XmlPullParser.START_TAG) Unit
                val cells = Build.VERSION.SDK_INT >= 31
                assertNotNull(xml.getAttributeValue(ns, "minHeight"))
                assertNotNull(xml.getAttributeValue(ns, "minWidth"))
                assertEquals(if (cells) columns else 0, xml.getAttributeIntValue(ns, "targetCellWidth", 0))
                assertEquals(if (cells) rows else 0, xml.getAttributeIntValue(ns, "targetCellHeight", 0))
                assertEquals(cells, xml.getAttributeResourceValue(ns, "previewLayout", 0) != 0)
            }
        }
    }

    @Test @Config(sdk = [26, 35])
    fun sixBooksKeepDistinctTapTargetsAfterResizing() {
        val shelf = render(R.layout.widget_shelf) as ViewGroup
        val minimum = 48 * app.resources.displayMetrics.density
        for ((width, height) in listOf(500 to 500, 800 to 500, 500 to 820)) {
            shelf.resize(width, height)
            val bounds = slots.map { id ->
                val view = shelf.findViewById<ImageView>(id)
                assertTrue(view.hasOnClickListeners())
                Rect().also {
                    view.getDrawingRect(it)
                    shelf.offsetDescendantRectToMyCoords(view, it)
                }
            }
            bounds.forEachIndexed { index, cell ->
                assertTrue(cell.width() >= minimum && cell.height() >= minimum)
                assertTrue(Rect(0, 0, width, height).contains(cell))
                assertFalse(bounds.take(index).any { Rect.intersects(it, cell) })
                if (index >= 3) {
                    assertEquals(bounds[index - 3].left, cell.left)
                    assertTrue(cell.top > bounds[index - 3].bottom)
                }
            }
        }
    }

    @Test @Config(sdk = [26, 35])
    fun reapplyingPrivacyClearsOldCoversDescriptionsAndShortcuts() {
        val shelf = render(R.layout.widget_shelf)
        val book = render(R.layout.widget_book)
        runBlocking {
            app.widgetViews(R.layout.widget_shelf, library, day, true).reapply(app, shelf)
            app.widgetViews(R.layout.widget_book, library, day, true).reapply(app, book)
        }
        slots.forEach { id ->
            val view = shelf.findViewById<ImageView>(id)
            assertEquals(View.INVISIBLE, view.visibility)
            assertNull(view.drawable)
            assertNull(view.contentDescription)
            assertFalse(view.hasOnClickListeners())
        }
        assertNull(book.findViewById<ImageView>(R.id.widget_cover).drawable)
        runBlocking { app.widgetViews(R.layout.widget_shelf, library, day, false).reapply(app, shelf) }
        assertEquals(books.first().title, shelf.findViewById<ImageView>(R.id.cover_1).contentDescription)
    }

    @Test fun offlineThumbnailKeepsTheActualCoverProportions() {
        val cover = Bitmap.createBitmap(320, 640, Bitmap.Config.ARGB_8888)
        cover.eraseColor(android.graphics.Color.BLUE)
        val key = PhotoFiles(app).write(BookPhoto(Face.FRONT, cover))
        val data = library.copy(books = books.map { it.copy(frontPhoto = key) })
        val widget = render(R.layout.widget_book, data = data)
        val image = widget.findViewById<android.widget.ImageView>(R.id.widget_cover)
        val scaled = (image.drawable as android.graphics.drawable.BitmapDrawable).bitmap
        assertEquals(108, scaled.width)
        assertEquals(216, scaled.height)
        assertTrue(android.graphics.Color.blue(scaled.getPixel(54, 120)) > 240)
    }

    @Test fun publicEditionsUseTheSameOfflineImagesOnTheLauncher() {
        val files = PhotoFiles(app)
        val editions = publicEditions().map { it.book.copy(frontPhoto = it.photo()?.let(files::write)) }
        val snapshot = library.copy(books = editions, readings = attempts.mapIndexed { index, attempt ->
            attempt.copy(bookId = editions[index].id)
        }, preferences = Preferences(shelf = ShelfSettings(order = ShelfOrder.ADDED)))
        val book = render(R.layout.widget_book, data = snapshot)
        val shelf = render(R.layout.widget_shelf, data = snapshot)
        assertEquals(editions.first().title, book.findViewById<TextView>(R.id.widget_label).text)
        slots.forEachIndexed { index, id ->
            val slot = shelf.findViewById<ImageView>(id)
            assertEquals(editions[index].title, slot.contentDescription)
            assertNotNull(slot.drawable)
        }
        book.preview("guia-livro", 640, 256)
        shelf.preview("guia-estante", 640, 600)
    }

    @Test fun goalAndPrivateLibraryUseTheSameSnapshot() {
        val goal = render(R.layout.widget_goal)
        val current = render(R.layout.widget_book)
        val shelf = render(R.layout.widget_shelf)
        assertEquals(15, goal.findViewById<ProgressBar>(R.id.widget_progress).progress)
        assertEquals("15 de 30 min", goal.findViewById<TextView>(R.id.widget_minutes).text)
        assertEquals(books.first().title, current.findViewById<TextView>(R.id.widget_label).text)
        assertEquals("Pág. 72 de 180", current.findViewById<TextView>(R.id.widget_minutes).text)
        assertEquals(books.first().title, shelf.findViewById<View>(R.id.cover_1).contentDescription)
        val ordered = ShelfSettings(order = ShelfOrder.MANUAL, positions = listOf(books.last().id))
        val custom = render(R.layout.widget_shelf, data = library.copy(preferences = Preferences(shelf = ordered)))
        assertEquals(books.last().title, custom.findViewById<View>(R.id.cover_1).contentDescription)
        assertEquals(View.GONE, render(R.layout.widget_book, true).findViewById<View>(R.id.widget_cover).visibility)
        assertEquals(View.INVISIBLE, render(R.layout.widget_shelf, true).findViewById<View>(R.id.cover_1).visibility)
        goal.preview("meta", 296, 256)
        current.preview("livro", 640, 256)
        shelf.preview("estante", 640, 600)
    }
}
