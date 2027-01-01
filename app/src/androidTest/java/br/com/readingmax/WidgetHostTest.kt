package br.com.readingmax

import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.readingmax.domain.*
import br.com.readingmax.widget.WidgetSize
import br.com.readingmax.widget.widgetViews
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

// Exercise framework RemoteViews without touching the installed user's library or preferences.
@RunWith(AndroidJUnit4::class)
class WidgetHostTest {
    @Test fun aRecycledWidgetClearsOldContentAndRestoresOnlyTheVisibleSlots() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val day = LocalDate.now()
        val books = (1..6).map { Book(title = "Livro $it", length = 240) }
        val library = Library(listOf(Plan(since = day.toEpochDay())), Preferences(), books,
            books.map { Reading(bookId = it.id, status = ReadingStatus.READING) }, emptyList(), null)
        val empty = library.copy(books = emptyList(), readings = emptyList())
        for (layout in listOf(R.layout.widget_goal, R.layout.widget_book, R.layout.widget_shelf)) {
            val normal = runBlocking { context.widgetViews(layout, library, day, false) }
            val hidden = runBlocking { context.widgetViews(layout, library, day, true) }
            val vacant = runBlocking { context.widgetViews(layout, empty, day, false) }
            val compact = runBlocking { context.widgetViews(layout, library, day, false, WidgetSize(160, 110)) }
            instrumentation.runOnMainSync {
                val view = normal.apply(context, FrameLayout(context))
                val label = view.findViewById<TextView>(R.id.widget_label)
                val cover = view.findViewById<ImageView>(if (layout == R.layout.widget_book) R.id.widget_cover else R.id.cover_1)
                assertTrue(view.hasOnClickListeners())
                hidden.reapply(context, view)
                if (layout != R.layout.widget_goal) {
                    assertEquals(context.getString(R.string.widget_hidden), label.text.toString())
                    assertNull(cover.drawable)
                    assertNull(cover.contentDescription)
                    assertFalse(cover.hasOnClickListeners())
                }
                vacant.reapply(context, view)
                if (layout != R.layout.widget_goal) {
                    assertEquals(context.getString(R.string.widget_add_first), label.text.toString())
                }
                compact.reapply(context, view)
                if (layout != R.layout.widget_goal) assertNotNull(cover.drawable)
                if (layout == R.layout.widget_shelf) {
                    assertEquals(View.GONE, view.findViewById<View>(R.id.shelf_second).visibility)
                    assertNull(view.findViewById<ImageView>(R.id.cover_3).drawable)
                    assertFalse(view.findViewById<ImageView>(R.id.cover_3).hasOnClickListeners())
                    normal.reapply(context, view)
                    assertNotNull(view.findViewById<ImageView>(R.id.cover_6).drawable)
                }
            }
        }
    }
}
