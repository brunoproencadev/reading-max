package br.com.readingmax.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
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

class TodayWidget : ReaderWidget()
class BookWidget : ReaderWidget()
class ShelfWidget : ReaderWidget()

abstract class ReaderWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context, ids, null)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        refresh(context, intArrayOf(id), Bundle(newOptions))
    }

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        // No preferences are keyed by widget id. Android immediately follows with onUpdate(newIds).
        if (Build.VERSION.SDK_INT >= 30) {
            val options = Bundle().apply { putBoolean(AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED, true) }
            val manager = AppWidgetManager.getInstance(context)
            newIds.forEach { manager.updateAppWidgetOptions(it, options) }
        }
    }

    private fun refresh(context: Context, ids: IntArray, options: Bundle?) {
        val app = context.applicationContext as ReadingApplication
        val pending = goAsync()
        app.widgets.refresh(requested = javaClass, ids = ids, options = options).invokeOnCompletion { pending?.finish() }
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
    size: WidgetSize = Bundle.EMPTY.widgetSizes(layout).first(),
    thumbnails: MutableMap<String, Bitmap> = mutableMapOf(),
): RemoteViews = RemoteViews(packageName, layout).apply {
    val compact = size.height < 150
    val scale = resources.configuration.fontScale
    // The launcher inflates framework ImageViews outside the AppCompat theme.
    setInt(R.id.widget_symbol, "setColorFilter", 0xfff0c990.toInt())
    fun visible(id: Int, show: Boolean) = setViewVisibility(id, if (show) View.VISIBLE else View.GONE)
    fun textSize(id: Int, value: Float) = setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, value)
    suspend fun cover(book: Book) = thumbnails[book.id] ?: thumbnail(book).also { thumbnails[book.id] = it }
    if (layout == R.layout.widget_goal) {
        val goal = library.plan?.minutesOn(today) ?: 0
        val minutes = (library.secondsOn(today) / 60L).toInt()
        val label = when {
            library.plan == null -> getString(R.string.widget_start_plan)
            goal == 0 -> getString(R.string.widget_read_value, minutes)
            else -> getString(R.string.widget_progress, minutes, goal)
        }
        val subtitle = when {
            library.plan == null -> R.string.app_name
            goal == 0 -> R.string.widget_rest
            minutes >= goal -> R.string.widget_goal_done
            else -> R.string.widget_day
        }
        setOnClickPendingIntent(R.id.widget_root, openReader("today"))
        setTextViewText(R.id.widget_label, getString(subtitle))
        setTextViewText(R.id.widget_minutes, label)
        visible(R.id.widget_symbol, !compact || size.height >= 134 && scale <= 1.1f)
        visible(R.id.widget_label, !compact || scale < 1.45f)
        textSize(R.id.widget_minutes, if (size.width < 150) 15f else 18f)
        setProgressBar(R.id.widget_progress, maxOf(goal, 1), minutes.coerceAtMost(goal), false)
        visible(R.id.widget_progress, goal > 0)
        return@apply
    }
    val shelf = layout == R.layout.widget_shelf
    val book = library.next.takeUnless { privateBooks }
    val empty = library.volumes.isEmpty()
    val content = !privateBooks && (if (shelf) !empty else book != null)
    val route = when {
        privateBooks -> "settings"
        empty -> "add"
        shelf || book == null -> "shelf"
        else -> book.book.id
    }
    val title = when {
        privateBooks -> getString(R.string.widget_hidden)
        empty -> getString(R.string.widget_add_first)
        shelf -> getString(R.string.book_count, library.books.size)
        book == null -> getString(R.string.widget_no_book)
        else -> book.book.title
    }
    val action = when {
        privateBooks -> R.string.widget_change_privacy
        empty -> R.string.widget_open_catalog
        else -> R.string.widget_pick_current
    }
    setOnClickPendingIntent(R.id.widget_root, openReader(route))
    setTextViewText(R.id.widget_label, title)
    val small = size.width < 215 || compact && scale > 1.2f
    textSize(R.id.widget_label, when {
        small -> 14f
        content && shelf -> 16f
        else -> 18f
    })
    setImageViewResource(R.id.widget_symbol, if (privateBooks) R.drawable.ic_private else R.drawable.ic_book)
    visible(R.id.widget_symbol, !content)
    if (!shelf) {
        visible(R.id.widget_cover, content)
        if (content && book != null) {
            setImageViewBitmap(R.id.widget_cover, cover(book.book))
            setTextViewText(R.id.widget_minutes, positionText(book.book, book.position))
            val limit = book.book.limit
            visible(R.id.widget_progress, limit != null)
            if (limit != null) setProgressBar(R.id.widget_progress, limit, book.position, false)
        } else {
            setImageViewResource(R.id.widget_cover, 0)
            setTextViewText(R.id.widget_minutes, getString(action))
            visible(R.id.widget_progress, false)
            setProgressBar(R.id.widget_progress, 1, 0, false)
        }
        visible(R.id.widget_minutes, !compact || scale < 1.5f)
        return@apply
    }
    val covers = listOf(R.id.cover_1, R.id.cover_2, R.id.cover_3, R.id.cover_4, R.id.cover_5, R.id.cover_6)
    setTextViewText(R.id.widget_hint, if (content) null else getString(action))
    visible(R.id.widget_hint, !content && !compact)
    visible(R.id.widget_label, !content || !compact || !small && scale <= 1.1f)
    val columns = ((size.width - 24) / 60).coerceIn(1, 3)
    val volumes = if (content) library.orderedShelf else emptyList()
    val twoRows = size.height >= 190 && volumes.size > columns
    visible(R.id.shelf_first, content)
    visible(R.id.shelf_second, twoRows)
    for ((index, id) in covers.withIndex()) {
        val column = index % 3
        val row = index / 3
        val allowed = content && column < columns && (row == 0 || twoRows)
        val entry = if (allowed) volumes.getOrNull(row * columns + column)?.book else null
        if (entry != null) {
            visible(id, true)
            setImageViewBitmap(id, cover(entry))
            setContentDescription(id, entry.title)
            setOnClickPendingIntent(id, openReader(entry.id))
        } else {
            // Reapply must clear every old shortcut, even inside a hidden row.
            setViewVisibility(id, if (allowed && twoRows) View.INVISIBLE else View.GONE)
            setImageViewResource(id, 0)
            setContentDescription(id, null)
            setOnClickPendingIntent(id, null)
        }
    }
}
