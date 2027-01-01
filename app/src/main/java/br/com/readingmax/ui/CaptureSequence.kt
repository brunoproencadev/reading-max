package br.com.readingmax.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import br.com.readingmax.LibraryViewModel
import br.com.readingmax.R
import br.com.readingmax.data.*
import br.com.readingmax.domain.Book

internal enum class ImageFilter(val label: Int, val face: Face? = null) {
    ALL(R.string.images_all),
    COVER(R.string.missing_cover, Face.FRONT),
    SIDE(R.string.missing_spine, Face.SPINE),
    IDENTIFY(R.string.check_edition);

    fun includes(item: BookImages) = when {
        this == IDENTIFY -> item.needsEdition
        face == null -> item.incomplete
        else -> item.needs(face)
    }
}

internal data class ImageTask(val book: Book, val face: Face) {
    val token get() = "${book.id}/${face.name}"
}

internal fun ArtworkCoverage.sequence(filter: ImageFilter): List<ImageTask> =
    pending.filter(filter::includes).flatMap { item ->
        Face.entries.filter { (filter.face == null || it == filter.face) && item.needs(it) }
            .map { ImageTask(item.book, it) }
    }

internal data class CaptureStep(val face: Face, val number: Int, val total: Int, val next: () -> Unit)

@Composable
internal fun CaptureSequence(
    books: List<Book>, filter: ImageFilter, model: LibraryViewModel, back: () -> Unit,
) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("artwork-sequence", Context.MODE_PRIVATE) }
    // Freeze the order for one pass. Recompute missing faces when the screen
    // reopens. Only a local cursor survives, never the photos or the book list.
    val tasks by produceState<List<ImageTask>?>(null, filter) {
        value = context.artworkCoverage(books).sequence(filter)
    }
    val items = tasks
    if (items == null) {
        Page {
            PageHeader(stringResource(R.string.images_sequence), back)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        return
    }
    var index by remember(items) {
        val cursor = preferences.getString(filter.name, null)
        mutableIntStateOf(items.indexOfFirst { it.token == cursor }.coerceAtLeast(0))
    }
    fun advance() {
        if (index + 1 >= items.size) {
            preferences.edit().remove(filter.name).apply()
            back()
        } else index++
    }
    val task = items.getOrNull(index)
    if (task == null) {
        Page {
            PageHeader(stringResource(R.string.images_sequence), back)
            Text(stringResource(R.string.images_no_match))
        }
        return
    }
    val current = books.firstOrNull { it.id == task.book.id }
    if (current == null || current.isbn != task.book.isbn || current.format != task.book.format) {
        LaunchedEffect(task) { advance() }
        return
    }
    key(task.token) {
        LaunchedEffect(task) { preferences.edit().putString(filter.name, task.token).apply() }
        ArtworkScreen(current, back, model, CaptureStep(task.face, index + 1, items.size, ::advance))
    }
}
