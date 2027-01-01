package br.com.readingmax.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.domain.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import br.com.readingmax.LibraryViewModel
import br.com.readingmax.data.CoverOrigin
import br.com.readingmax.data.withPublisherCredits
import java.time.LocalDate

@Composable
fun BookDetail(
    library: Library,
    volume: Volume,
    model: LibraryViewModel,
    back: () -> Unit,
    edit: () -> Unit,
    artwork: () -> Unit,
    timer: () -> Unit,
    manual: () -> Unit,
    editSession: (String) -> Unit,
    story: (String) -> Unit,
    notebook: () -> Unit,
) {
    val book = volume.book
    val reading = volume.reading
    val finished = reading.status == ReadingStatus.FINISHED
    val running = volume == library.active
    var removing by rememberSaveable { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    if (removing) ConfirmDelete(
        stringResource(R.string.remove_book), stringResource(R.string.delete_book), { removing = false },
    ) {
        removing = false
        model.save(back) { removeBook(book.id) }
    }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text(stringResource(if (finished) R.string.start_over else R.string.finish_confirm)) },
        text = { Text(stringResource(if (finished) R.string.start_over_help else R.string.finish_explain)) },
        confirmButton = {
            TextButton(onClick = {
                confirming = false
                model.save {
                    if (finished) startAgain(reading.id)
                    else saveBook(book, reading.copy(status = ReadingStatus.FINISHED))
                }
            }) { Text(stringResource(if (finished) R.string.new_reading else R.string.done)) }
        },
        dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) } },
    )
    key(reading.id) {
        Page {
            PageHeader(stringResource(reading.status.label), back) {
                ActionIcon(R.drawable.ic_cards, R.string.notebook_book, notebook)
                if (!running) {
                    Box {
                        ActionIcon(R.drawable.ic_more, R.string.book_options) { menu = true }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.book_edit)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_edit), null) },
                                onClick = { menu = false; edit() },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.book_delete), color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_trash), null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; removing = true },
                            )
                        }
                    }
                }
            }
            val art = rememberArtwork(book, 960)
            InspectBook(book, art)
            val credits = book.withPublisherCredits()
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(book.title, style = MaterialTheme.typography.headlineLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(credits.author.ifBlank { stringResource(R.string.unknown_author) }, style = MaterialTheme.typography.titleMedium)
                EditionCredits(credits)
                Hint(listOf(stringResource(book.format.label), book.genre, book.publisher, book.year?.toString().orEmpty(),
                    book.language).filter(String::isNotBlank).joinToString(" · "))
                if (book.isbn.isNotEmpty()) Hint(stringResource(R.string.named_field, stringResource(R.string.isbn), book.isbn))
                if (book.source.isNotEmpty()) Hint(stringResource(R.string.edition_source, book.source))
                CoverSource(art)
                if (book.format == Format.PRINT && art != null) Hint(stringResource(when (art.spineOrigin) {
                    CoverOrigin.PHOTO -> R.string.spine_photo
                    null -> R.string.spine_missing
                    else -> R.string.spine_original
                }))
                TextButton(onClick = artwork) {
                    Icon(painterResource(R.drawable.ic_photo), null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(when {
                        art != null && art.front == null -> R.string.add_cover
                        book.format == Format.PRINT -> R.string.artwork
                        else -> R.string.front
                    }))
                }
            }
            HorizontalDivider()
            if (finished) {
                reading.finishedOn?.let { Text(stringResource(R.string.completed_date, LocalDate.ofEpochDay(it).label())) }
                Review(reading, { story(reading.id) }) { stars, note -> model.save { rate(reading.id, stars, note) } }
                Secondary(R.string.new_reading) { confirming = true }
            } else {
                Section(stringResource(R.string.book_progress))
                Text(positionLabel(book, volume.position))
                volume.fraction?.let { Track(it) }
                SessionActions(library, volume, timer, manual)
                if (!running) Secondary(R.string.finish_book) { confirming = true }
            }
            Secondary(R.string.notebook, notebook)
            HorizontalDivider()
            Section(stringResource(R.string.reading_history))
            if (volume.sessions.isEmpty() && !finished) Hint(stringResource(R.string.note_empty))
            else {
                Text(stringResource(R.string.named_field, stringResource(R.string.reading_duration),
                    duration(volume.sessions.sumOf { it.seconds.toLong() })))
                if (volume.sessions.isNotEmpty()) Hint(stringResource(R.string.session_tip))
                volume.sessions.forEach { session -> SessionLine(book, session) { editSession(session.id) } }
            }
            val previous = library.readings.filter { it.bookId == book.id && it.id != reading.id }
            if (previous.isNotEmpty()) {
                Section(stringResource(R.string.previous_reads))
                previous.forEach { old ->
                    old.finishedOn?.let { Text(stringResource(R.string.completed_date, LocalDate.ofEpochDay(it).label())) }
                    old.rating?.let { Hint(stringResource(R.string.rated, it)) }
                    if (old.review.isNotBlank()) Text(old.review)
                    Secondary(R.string.story) { story(old.id) }
                    library.sessions.filter { it.readingId == old.id }.forEach { session ->
                        SessionLine(book, session) { editSession(session.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Review(reading: Reading, story: () -> Unit, save: (Int?, String) -> Unit) {
    var stars by rememberSaveable(reading.rating) { mutableStateOf(reading.rating) }
    var review by rememberSaveable(reading.review) { mutableStateOf(reading.review) }
    Section(stringResource(R.string.rating))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        (1..5).forEach { index ->
            val active = (stars ?: 0) >= index
            IconButton(
                onClick = { stars = if (stars == index) null else index },
                modifier = Modifier.semantics { selected = index == stars },
            ) {
                Icon(painterResource(if (active) R.drawable.ic_star_filled else R.drawable.ic_star),
                    stringResource(R.string.stars, index), Modifier.size(32.dp),
                    tint = if (active) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline)
            }
        }
    }
    Field(review, R.string.review, max = 10000, lines = 3) { review = it }
    if (stars != reading.rating || review != reading.review) {
        Primary(R.string.rating_save, R.drawable.ic_check) { save(stars, review) }
        Hint(stringResource(R.string.story_resave))
    } else Primary(R.string.story, R.drawable.ic_share, onClick = story)
}

@Composable
fun SessionLine(book: Book, session: Session, onClick: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(stringResource(R.string.named_field, LocalDate.ofEpochDay(session.day).label(),
            duration(session.seconds.toLong())), style = MaterialTheme.typography.titleSmall)
        Hint(stringResource(R.string.page_history, positionLabel(book, session.start), positionLabel(book, session.end)))
        if (session.note.isNotBlank()) Text(session.note)
    }
}
