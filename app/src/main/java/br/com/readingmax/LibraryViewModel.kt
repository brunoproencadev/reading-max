package br.com.readingmax

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.readingmax.data.Issue
import br.com.readingmax.data.Catalog
import br.com.readingmax.data.LibraryConflict
import br.com.readingmax.data.LibraryRepository
import br.com.readingmax.data.EditionArtworkRow
import br.com.readingmax.data.FaceCrop
import br.com.readingmax.data.artwork.EditionImage
import br.com.readingmax.data.editionResolver
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.Library
import br.com.readingmax.domain.Plan
import br.com.readingmax.domain.Reading
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class LibraryViewModel(private val app: ReadingApplication) : ViewModel() {
    val catalog by lazy { Catalog() }
    private val state = MutableStateFlow<Library?>(null)
    val library = state.asStateFlow()
    private var observer: Job? = null
    var privateWidgets by mutableStateOf(app.widgets.hidden)
        private set
    internal val artwork = ArtworkQueue(app, viewModelScope) { state.value?.let { app.widgets.refresh(it) } }

    internal fun selectArtwork(book: Book, row: EditionArtworkRow, image: EditionImage, crop: FaceCrop?, done: () -> Unit) {
        save(done) { app.editionResolver().choose(book, row, image, crop) }
    }

    fun setWidgetPrivacy(hidden: Boolean) {
        app.widgets.refresh(state.value, privacy = hidden)
        privateWidgets = hidden
    }

    var error by mutableStateOf<Int?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    init { observe() }

    fun now() = app.sample()

    fun checkpointTimer() {
        val timer = state.value?.timer?.takeIf { it.running } ?: return
        val sample = now()
        save(exclusive = false) { checkpointTimer(timer.id, sample) }
    }

    fun observe() {
        observer?.cancel()
        error = null
        observer = viewModelScope.launch {
            app.repository.library
                .catch { error = R.string.load_error }
                .collect {
                    state.value = it
                    artwork.update(it.books)
                    app.widgets.refresh(it)
                }
        }
    }

    fun dismissError() { error = null }

    // Wait for Room to publish the committed plan. A reread gets a new reading ID.
    internal data class PlanConfirmation(val planId: String, val logBookId: String?)
    internal var confirmedPlan by mutableStateOf<PlanConfirmation?>(null)
        private set

    internal fun confirmPlan(plan: Plan, start: Reading?, logBookId: String? = null) {
        save(after = { confirmedPlan = PlanConfirmation(plan.id, logBookId) }) { setPlan(plan, start) }
    }

    internal fun planHandled() { confirmedPlan = null }

    fun save(after: () -> Unit = {}, exclusive: Boolean = true, action: suspend LibraryRepository.() -> Unit) {
        if (exclusive && saving) return
        if (exclusive) saving = true
        viewModelScope.launch {
            try {
                app.repository.action()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                error = when ((failure as? LibraryConflict)?.issue) {
                    Issue.DUPLICATE -> R.string.book_conflict
                    Issue.ACTIVE_TIMER -> R.string.timer_conflict
                    Issue.OUTDATED -> R.string.outdated
                    Issue.FORMAT_LOCKED -> R.string.locked_format
                    Issue.EXTENT_TOO_SHORT -> R.string.length_too_short
                    Issue.IMPORT_CONFLICT -> R.string.archive_conflict
                    null -> R.string.save_error
                }
                return@launch
            } finally {
                if (exclusive) saving = false
            }
            after()
        }
    }
}
