package br.com.readingmax

import android.content.Context
import androidx.compose.runtime.*
import br.com.readingmax.data.*
import br.com.readingmax.domain.Book
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal data class FillProgress(val done: Int, val total: Int)

internal val LocalArtworkQueue = staticCompositionLocalOf<ArtworkQueue?> { null }

// The same queue handles the first launch after an upgrade, new ISBNs and an
// explicit rescan. Completion is committed per copy, so reopening can resume it.
internal class ArtworkQueue(
    private val app: ReadingApplication,
    private val scope: CoroutineScope,
    private val changed: () -> Unit,
) {
    private val preferences = app.getSharedPreferences("artwork", Context.MODE_PRIVATE)
    private var books: List<Book> = emptyList()
    fun contains(book: Book) = book in books
    private var job: Job? = null
    var paused by mutableStateOf(preferences.getBoolean("paused", false))
        private set
    var progress by mutableStateOf<FillProgress?>(null)
        private set
    var failed by mutableStateOf(false)
        private set
    var index by mutableStateOf<Map<String, List<EditionArtworkRow>>>(emptyMap())
        private set

    init {
        scope.launch {
            app.database.artwork().observe().distinctUntilChanged().collect { rows ->
                index = rows.groupBy { it.bookId }
                changed()
            }
        }
    }

    fun update(items: List<Book>) {
        if (books == items) return
        books = items
        if (!paused) run(false)
    }

    fun pause() {
        job?.cancel()
        paused = true
        progress = null
        preferences.edit().putBoolean("paused", true).apply()
    }

    fun resume(key: String? = null) {
        val force = !paused || key != null
        paused = false
        preferences.edit().putBoolean("paused", false).apply()
        run(force, key)
    }

    private fun run(force: Boolean, key: String? = null) {
        job?.cancel()
        failed = false
        val targets = books.filter { it.isbn.isNotBlank() }
        progress = null
        if (targets.isEmpty()) return
        job = scope.launch {
            try {
                var rescan = force
                do {
                    val service = app.editionResolver(if (rescan) key else null)
                    service.fill(targets, rescan,
                        load = { app.loadArtwork(it, 240, offline = true, spineEdge = 768) },
                        progress = { done, total -> progress = FillProgress(done, total).takeIf { done < total } })
                    rescan = false
                    val retry = app.database.artwork().observe().first()
                        .filter { it.outcome == ImageOutcome.RETRY }
                        .minOfOrNull { it.checkAfter } ?: break
                    delay((retry - System.currentTimeMillis()).coerceAtLeast(5_000L))
                } while (isActive)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally {
                if (isActive) progress = null
            }
        }
    }
}
