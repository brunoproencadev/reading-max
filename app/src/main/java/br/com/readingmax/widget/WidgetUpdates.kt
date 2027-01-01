package br.com.readingmax.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import br.com.readingmax.R
import br.com.readingmax.ReadingApplication
import br.com.readingmax.domain.Library
import br.com.readingmax.domain.Preferences
import java.time.LocalDate
import kotlinx.coroutines.*

internal data class WidgetSize(val width: Int, val height: Int)
internal data class WidgetTicket(val generation: Long, val hidden: Boolean)

// Changes to the setting and delivery to the launcher must be ordered together.
// Receiver work can outlive the activity that first requested a thumbnail.
internal class WidgetPublications(context: Context) {
    private val preferences = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    val hidden get() = preferences.getBoolean(HIDE_BOOKS, false)
    private var generation = 0L

    @Synchronized fun start(privacy: Boolean? = null): WidgetTicket {
        if (privacy != null) preferences.edit().putBoolean(HIDE_BOOKS, privacy).apply()
        return WidgetTicket(++generation, hidden)
    }

    @Synchronized fun publish(ticket: WidgetTicket, submit: () -> Unit) {
        if (ticket.generation == generation && ticket.hidden == hidden) submit()
    }
}

@Suppress("DEPRECATION")
private fun Bundle.sizes() = if (Build.VERSION.SDK_INT >= 31) {
    getParcelableArrayList<android.util.SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        .orEmpty().filter { it.width >= 1f && it.height >= 1f }.distinct().take(16)
} else emptyList()

internal fun Bundle.widgetSizes(layout: Int): List<WidgetSize> {
    val sizes = sizes()
    if (sizes.isNotEmpty()) return sizes.map { WidgetSize(it.width.toInt(), it.height.toInt()) }
    fun dimension(name: String, default: Int) = getInt(name).takeIf { it > 0 } ?: default
    val width = dimension(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, if (layout == R.layout.widget_goal) 110 else 250)
    val height = dimension(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, if (layout == R.layout.widget_shelf) 250 else 110)
    return listOf(WidgetSize(width, height), WidgetSize(dimension(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width),
        dimension(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height))).distinct()
}

internal suspend fun Context.responsiveWidget(
    layout: Int, data: Library, day: LocalDate, hidden: Boolean, options: Bundle,
): RemoteViews {
    // Share references between size variants to stay within the launcher's bitmap budget.
    val covers = mutableMapOf<String, android.graphics.Bitmap>()
    val layouts = options.widgetSizes(layout).map { widgetViews(layout, data, day, hidden, it, covers) }
    if (layouts.size == 1) return layouts.first()
    if (Build.VERSION.SDK_INT >= 31) {
        val exact = options.sizes()
        if (exact.isNotEmpty()) return RemoteViews(exact.zip(layouts).toMap())
    }
    return RemoteViews(layouts[1], layouts[0])
}

internal class WidgetUpdates(private val app: ReadingApplication) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val publications = WidgetPublications(app)
    val hidden get() = publications.hidden
    private var job: Job? = null
    private val providers = listOf(
        ShelfWidget::class.java to R.layout.widget_shelf,
        BookWidget::class.java to R.layout.widget_book,
        TodayWidget::class.java to R.layout.widget_goal,
    )

    @Synchronized fun refresh(
        data: Library? = null,
        privacy: Boolean? = null,
        requested: Class<out ReaderWidget>? = null,
        ids: IntArray = intArrayOf(),
        options: Bundle? = null,
    ): Job {
        val ticket = publications.start(privacy)
        job?.cancel()
        return scope.launch {
            val manager = AppWidgetManager.getInstance(app) ?: return@launch
            val day = LocalDate.now()
            var snapshot = data
            val blank = Library(emptyList(), Preferences(), emptyList(), emptyList(), emptyList(), null)
            for ((provider, layout) in providers) {
                val instances = try {
                    manager.getAppWidgetIds(ComponentName(app, provider)).toMutableSet()
                } catch (_: RuntimeException) { mutableSetOf() }
                if (provider == requested) instances.addAll(ids.toList())
                for (id in instances) try {
                    ensureActive()
                    // Even if the database is unavailable, clear a previously visible cover.
                    val actual = if (ticket.hidden && layout != R.layout.widget_goal) blank
                        else snapshot ?: app.repository.snapshot().also { snapshot = it }
                    val bounds = options?.takeIf { provider == requested && id in ids }
                        ?: manager.getAppWidgetOptions(id) ?: Bundle.EMPTY
                    val views = app.responsiveWidget(layout, actual, day, ticket.hidden, bounds)
                    ensureActive()
                    publications.publish(ticket) { manager.updateAppWidget(id, views) }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    android.util.Log.w("ReadingWidget", "Widget update failed")
                }
            }
        }.also { job = it }
    }
}
