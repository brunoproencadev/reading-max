package br.com.readingmax.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.RemoteViews
import br.com.readingmax.MainActivity
import br.com.readingmax.R
import br.com.readingmax.ReadingApplication
import br.com.readingmax.domain.*
import br.com.readingmax.data.loadArtwork
import br.com.readingmax.ui.drawJacket
import br.com.readingmax.ui.positionText
import java.time.LocalDate
import kotlinx.coroutines.*

class TodayWidget : ReaderWidget()
class BookWidget : ReaderWidget()
class ShelfWidget : ReaderWidget()

abstract class ReaderWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        val app = context.applicationContext as ReadingApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(app, app.repository.snapshot())
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                android.util.Log.w("ReadingWidget", "Widget data unavailable")
            } finally {
                pending.finish()
            }
        }
    }
}

const val WIDGET_TARGET = "br.com.readingmax.WIDGET_TARGET"
const val HIDE_BOOKS = "widget_privacy"

internal fun Context.openReader(target: String): PendingIntent {
    val intent = Intent(this, MainActivity::class.java)
        .setAction("$packageName.widget.$target")
        .putExtra(WIDGET_TARGET, target)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

private suspend fun Context.thumbnail(book: Book): Bitmap {
    val cached = loadArtwork(book, 216, offline = true, spineEdge = null).front
    if (cached != null) {
        val scale = minOf(144f / cached.width, 216f / cached.height)
        return Bitmap.createScaledBitmap(cached, (cached.width * scale).toInt().coerceAtLeast(1),
            (cached.height * scale).toInt().coerceAtLeast(1), true)
    }
    val bitmap = Bitmap.createBitmap(144, 216, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        scale(.36f, .36f)
        drawJacket(book, resources.getFont(R.font.lora), resources.getFont(R.font.sourcesans3))
    }
    return bitmap
}

internal suspend fun Context.widgetViews(
    layout: Int, library: Library, today: LocalDate, privateBooks: Boolean,
): RemoteViews = RemoteViews(packageName, layout).apply {
    val book = library.next
    val goal = library.plan?.minutesOn(today) ?: 0
    val minutes = (library.secondsOn(today) / 60L).toInt()
    val label = when {
        library.plan == null -> getString(R.string.widget_start_plan)
        goal == 0 -> getString(R.string.widget_read_value, minutes)
        else -> getString(R.string.widget_progress, minutes, goal)
    }
    val route = when (layout) {
        R.layout.widget_goal -> "today"
        R.layout.widget_book -> book?.book?.id ?: "shelf"
        else -> "shelf"
    }
    setOnClickPendingIntent(R.id.widget_root, openReader(route))
    if (layout != R.layout.widget_shelf) {
        setTextViewText(R.id.widget_minutes, label)
        setProgressBar(R.id.widget_progress, maxOf(goal, 1), minutes.coerceAtMost(goal), false)
        setViewVisibility(R.id.widget_progress, if (goal > 0) View.VISIBLE else View.GONE)
    }
    when (layout) {
        R.layout.widget_goal -> {
            val subtitle = when {
                library.plan == null -> R.string.app_name
                goal == 0 -> R.string.widget_rest
                minutes >= goal -> R.string.widget_goal_done
                else -> R.string.widget_day
            }
            setTextViewText(R.id.widget_label, getString(subtitle))
        }
        R.layout.widget_book -> {
            val title = when {
                privateBooks -> getString(R.string.widget_hidden)
                book == null -> getString(R.string.widget_no_book)
                else -> book.book.title
            }
            setTextViewText(R.id.widget_label, title)
            setViewVisibility(R.id.widget_cover, if (book == null || privateBooks) View.GONE else View.VISIBLE)
            if (!privateBooks && book != null) {
                setImageViewBitmap(R.id.widget_cover, thumbnail(book.book))
                setTextViewText(R.id.widget_minutes, positionText(book.book, book.position))
                val limit = book.book.limit
                setViewVisibility(R.id.widget_progress, if (limit == null) View.GONE else View.VISIBLE)
                if (limit != null) setProgressBar(R.id.widget_progress, limit, book.position, false)
            } else {
                setImageViewResource(R.id.widget_cover, 0)
            }
        }
        R.layout.widget_shelf -> {
            val covers = listOf(R.id.cover_1, R.id.cover_2, R.id.cover_3, R.id.cover_4, R.id.cover_5, R.id.cover_6)
            setTextViewText(R.id.widget_label, when {
                privateBooks -> getString(R.string.widget_hidden)
                library.volumes.isEmpty() -> getString(R.string.widget_no_book)
                else -> getString(R.string.widget_books_count, library.books.size)
            })
            val volumes = if (privateBooks) emptyList() else library.orderedShelf
            covers.forEachIndexed { index, id ->
                val entry = volumes.getOrNull(index)?.book
                setViewVisibility(id, if (entry != null) View.VISIBLE else View.INVISIBLE)
                if (entry != null) {
                    setImageViewBitmap(id, thumbnail(entry))
                    setContentDescription(id, entry.title)
                    setOnClickPendingIntent(id, openReader(entry.id))
                } else {
                    // Launchers may reapply actions to a view holding an older snapshot.
                    setImageViewResource(id, 0)
                    setContentDescription(id, null)
                    setOnClickPendingIntent(id, null)
                }
            }
        }
    }
}

suspend fun updateWidgets(context: Context, data: Library) = withContext(Dispatchers.IO) {
    val manager = AppWidgetManager.getInstance(context) ?: return@withContext
    val layouts = listOf(TodayWidget::class.java to R.layout.widget_goal, BookWidget::class.java to R.layout.widget_book,
        ShelfWidget::class.java to R.layout.widget_shelf)
    val hidden = context.getSharedPreferences("widgets", Context.MODE_PRIVATE).getBoolean(HIDE_BOOKS, false)
    for ((provider, layout) in layouts) {
        val ids = manager.getAppWidgetIds(ComponentName(context, provider))
        if (ids.isNotEmpty()) {
            try {
                val views = context.widgetViews(layout, data, LocalDate.now(), hidden)
                ensureActive()
                manager.updateAppWidget(ids, views)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                android.util.Log.w("ReadingWidget", "Widget update failed")
            }
        }
    }
}
