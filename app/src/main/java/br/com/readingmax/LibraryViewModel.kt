package br.com.readingmax

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.readingmax.data.Issue
import br.com.readingmax.data.Catalog
import br.com.readingmax.domain.Book
import br.com.readingmax.data.LibraryConflict
import br.com.readingmax.data.LibraryRepository
import br.com.readingmax.domain.Library
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class LibraryViewModel(private val app: ReadingApplication) : ViewModel() {
    val catalog by lazy { Catalog() }
    var draft: Book? = null
    private val state = MutableStateFlow<Library?>(null)
    val library = state.asStateFlow()
    private var observer: Job? = null

    var error by mutableStateOf<Int?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    init { observe() }

    fun now() = app.sample()

    fun observe() {
        observer?.cancel()
        error = null
        observer = viewModelScope.launch {
            app.repository.library
                .catch { error = R.string.load_error }
                .collect { state.value = it }
        }
    }

    fun dismissError() { error = null }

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
