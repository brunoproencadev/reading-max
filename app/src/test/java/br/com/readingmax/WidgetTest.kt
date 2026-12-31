package br.com.readingmax

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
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

    private fun View.preview(name: String, width: Int, height: Int) {
        measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        layout(0, 0, width, height)
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(image))
        val file = File("build/preview/widget-$name.png")
        file.parentFile!!.mkdirs()
        image.writePng(file.outputStream())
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
