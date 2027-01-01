package br.com.readingmax

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.appwidget.AppWidgetManager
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
import br.com.readingmax.widget.*
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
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

    private val empty = library.copy(books = emptyList(), readings = emptyList(), sessions = emptyList())

    private fun View.follow(): String? {
        assertTrue(performClick())
        return shadowOf(app).nextStartedActivity?.getStringExtra(WIDGET_TARGET)
    }

    @Test @Config(sdk = [26, 35])
    fun privateWidgetsExplainHowToChangePrivacyAndCannotOpenThePreviousBook() {
        for (layout in listOf(R.layout.widget_shelf, R.layout.widget_book)) {
            val view = render(layout) as ViewGroup
            runBlocking { app.widgetViews(layout, library, day, true).reapply(app, view) }
            view.preview("privado-$layout", 640, if (layout == R.layout.widget_shelf) 600 else 256)
            assertEquals("Conteúdo privado", view.findViewById<TextView>(R.id.widget_label).text)
            assertEquals("settings", view.follow())
            assertEquals(View.VISIBLE, view.findViewById<View>(R.id.widget_symbol).visibility)
            if (layout == R.layout.widget_shelf) {
                assertEquals(View.GONE, view.findViewById<View>(R.id.shelf_first).visibility)
                assertEquals(View.GONE, view.findViewById<View>(R.id.shelf_second).visibility)
            }
            runBlocking { app.widgetViews(layout, library, day, false).reapply(app, view) }
            assertEquals(if (layout == R.layout.widget_shelf) "shelf" else books.first().id, view.follow())
        }
    }

    @Test @Config(sdk = [26, 35])
    fun resizingAnExistingShelfClearsUnusedClicksAndKeepsItsTouchTargets() {
        val root = render(R.layout.widget_shelf) as ViewGroup
        for ((size, count) in listOf(WidgetSize(160, 110) to 2, WidgetSize(250, 110) to 3,
            WidgetSize(160, 250) to 4, WidgetSize(250, 250) to 6)) {
            runBlocking { app.widgetViews(R.layout.widget_shelf, library, day, false, size).reapply(app, root) }
            root.preview("estante-${size.width}-${size.height}", size.width * 2, size.height * 2)
            val label = root.findViewById<TextView>(R.id.widget_label)
            if (label.visibility == View.VISIBLE) assertEquals(1, label.lineCount)
            val bounds = mutableListOf<Rect>()
            slots.sortedBy { root.findViewById<View>(it).visibility != View.VISIBLE }.forEachIndexed { index, id ->
                val cell = root.findViewById<ImageView>(id)
                if (index < count) {
                    assertEquals(books[index].title, cell.contentDescription)
                    assertEquals(books[index].id, cell.follow())
                    val rect = Rect().also { cell.getDrawingRect(it); root.offsetDescendantRectToMyCoords(cell, it) }
                    assertTrue("$size $index $rect", rect.width() >= 96 && rect.height() >= 96)
                    assertTrue(Rect(0, 0, root.width, root.height).contains(rect))
                    assertFalse(bounds.any { Rect.intersects(it, rect) })
                    bounds += rect
                } else {
                    assertNull(cell.drawable)
                    assertNull(cell.contentDescription)
                    assertFalse(cell.hasOnClickListeners())
                }
            }
        }
    }

    @Test fun aResizeAndPrivacyChangeInvalidatePreviouslyStartedUpdates() {
        val gate = WidgetPublications(app)
        val original = gate.start(false)
        val resized = gate.start()
        val hidden = gate.start(true)
        val delivered = mutableListOf<Boolean>()
        fun deliver(ticket: WidgetTicket) = gate.publish(ticket) { delivered += ticket.hidden }
        deliver(hidden)
        deliver(resized)
        deliver(original)
        assertEquals(listOf(true), delivered)
        assertTrue(WidgetPublications(app).start().hidden)
        val reopened = gate.start(false)
        deliver(hidden)
        deliver(reopened)
        deliver(original)
        assertEquals(listOf(true, false), delivered)
    }

    @Test fun perInstanceOptionsUseExactSizesAndPreserveTheLegacyPortraitRange() {
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 250)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 320)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
        }
        assertEquals(listOf(WidgetSize(160, 250), WidgetSize(320, 110)), options.widgetSizes(R.layout.widget_shelf))
        options.putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(
            android.util.SizeF(160f, 110f), android.util.SizeF(250f, 250f)))
        assertEquals(listOf(WidgetSize(160, 110), WidgetSize(250, 250)), options.widgetSizes(R.layout.widget_shelf))
    }

    @Test @Config(sdk = [26, 35])
    fun aRestoredInstanceUsesTheSavedPrivacyAndARecoveredCoverWithTheSameTitle() {
        val manager = AppWidgetManager.getInstance(app)
        val host = shadowOf(manager)
        val updates = (app as ReadingApplication).widgets
        val provider = ShelfWidget()
        val old = host.createWidget(ShelfWidget::class.java, R.layout.widget_shelf)
        val restored = host.createWidget(ShelfWidget::class.java, R.layout.widget_shelf)
        val bounds = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
        }
        runBlocking {
            updates.refresh(library, privacy = true).join()
            provider.onRestored(app, intArrayOf(old), intArrayOf(restored))
            updates.refresh(library, requested = ShelfWidget::class.java, ids = intArrayOf(restored), options = bounds).join()
            val privateView = host.getViewFor(restored)
            assertEquals("Conteúdo privado", privateView.findViewById<TextView>(R.id.widget_label).text)
            assertNull(privateView.findViewById<ImageView>(R.id.cover_1).drawable)
            if (Build.VERSION.SDK_INT >= 30) {
                assertTrue(manager.getAppWidgetOptions(restored).getBoolean(AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED))
            }
            updates.refresh(library, privacy = false, requested = ShelfWidget::class.java,
                ids = intArrayOf(restored), options = bounds).join()
            assertNull(host.getViewFor(restored).findViewById<ImageView>(R.id.cover_3).drawable)
            assertNotNull(host.getViewFor(old).findViewById<ImageView>(R.id.cover_3).drawable)
            val before = host.getViewFor(restored).findViewById<ImageView>(R.id.cover_1)
            assertEquals(books.first().title, before.contentDescription)
            val photo = Bitmap.createBitmap(120, 180, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLUE) }
            val photoId = PhotoFiles(app).write(BookPhoto(Face.FRONT, photo))
            val recovered = library.copy(books = listOf(books.first().copy(frontPhoto = photoId)) + books.drop(1))
            updates.refresh(recovered).join()
            for (id in listOf(old, restored)) {
                val slot = host.getViewFor(id).findViewById<ImageView>(R.id.cover_1)
                val bitmap = (slot.drawable as android.graphics.drawable.BitmapDrawable).bitmap
                assertEquals(books.first().title, slot.contentDescription)
                assertTrue(android.graphics.Color.blue(bitmap.getPixel(50, 50)) > 245)
            }
        }
    }

    @Test fun responsiveVariantsCanBeSentThroughTheAndroidParcel() {
        val options = Bundle().apply {
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES,
                arrayListOf(android.util.SizeF(160f, 110f), android.util.SizeF(250f, 250f)))
        }
        val parcel = android.os.Parcel.obtain()
        try {
            val views = runBlocking { app.responsiveWidget(R.layout.widget_shelf, library, day, false, options) }
            views.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            val copy = android.widget.RemoteViews.CREATOR.createFromParcel(parcel)
            val view = copy.apply(app, FrameLayout(app))
            assertEquals(books.first().title, view.findViewById<ImageView>(R.id.cover_1).contentDescription)
        } finally {
            parcel.recycle()
        }
    }

    @Test fun emptyContentLeadsToTheCatalogAndRecoversWithoutReinstalling() {
        for (layout in listOf(R.layout.widget_shelf, R.layout.widget_book)) {
            val view = render(layout, data = empty)
            assertEquals("Adicionar primeiro livro", view.findViewById<TextView>(R.id.widget_label).text)
            assertEquals("add", view.follow())
            runBlocking { app.widgetViews(layout, library, day, false).reapply(app, view) }
            val id = if (layout == R.layout.widget_shelf) R.id.cover_1 else R.id.widget_cover
            assertEquals(View.VISIBLE, view.findViewById<ImageView>(id).visibility)
            assertNotNull(view.findViewById<ImageView>(id).drawable)
        }
    }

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
                assertTrue(xml.getAttributeResourceValue(ns, "previewImage", 0) != 0)
                assertNotNull(xml.getAttributeValue(ns, "minResizeHeight"))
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
            assertNotEquals(View.VISIBLE, view.visibility)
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
        book.preview("previa-livro", 500, 220)
        shelf.preview("previa-estante", 420, 420)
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
        assertNotEquals(View.VISIBLE, render(R.layout.widget_shelf, true).findViewById<View>(R.id.cover_1).visibility)
        goal.preview("meta", 296, 256)
        current.preview("livro", 640, 256)
        shelf.preview("estante", 640, 600)
    }
}
