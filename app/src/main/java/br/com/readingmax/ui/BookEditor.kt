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
import androidx.annotation.StringRes

@get:StringRes
val Format.initialLabel: Int get() = when (this) {
    Format.PRINT -> R.string.initial_page
    Format.DIGITAL -> R.string.initial_percent
    Format.AUDIO -> R.string.initial_minute
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookEditor(
    library: Library,
    editing: Volume?,
    back: () -> Unit,
    draft: Book? = null,
    save: (Book, Reading) -> Unit,
) {
    val original = remember { editing?.book ?: draft ?: Book(title = "") }
    val reading = remember { editing?.reading ?: Reading(bookId = original.id,
        status = if (original.owned) ReadingStatus.READING else ReadingStatus.WISHLIST) }
    var title by rememberSaveable { mutableStateOf(original.title) }
    var author by rememberSaveable { mutableStateOf(original.author) }
    var translator by rememberSaveable { mutableStateOf(original.translator.orEmpty()) }
    var illustrator by rememberSaveable { mutableStateOf(original.illustrator.orEmpty()) }
    var otherCredits by rememberSaveable { mutableStateOf(original.otherCredits.orEmpty()) }
    var format by rememberSaveable { mutableStateOf(original.format) }
    var status by rememberSaveable { mutableStateOf(reading.status) }
    var owned by rememberSaveable { mutableStateOf(original.owned) }
    var length by rememberSaveable { mutableStateOf(original.length?.toString().orEmpty()) }
    var initial by rememberSaveable { mutableStateOf(reading.initial.takeIf { it != 0 }?.toString().orEmpty()) }
    var isbn by rememberSaveable { mutableStateOf(original.isbn) }
    var publisher by rememberSaveable { mutableStateOf(original.publisher) }
    var year by rememberSaveable { mutableStateOf(original.year?.toString().orEmpty()) }
    var genre by rememberSaveable { mutableStateOf(original.genre) }
    var language by rememberSaveable { mutableStateOf(original.language) }
    var expanded by rememberSaveable { mutableStateOf(editing != null) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val extent = if (format == Format.DIGITAL) null else length.toIntOrNull()
    val invalidExtent = format != Format.DIGITAL && length.isNotEmpty() && extent !in 1..1_000_000
    val limit = if (format == Format.DIGITAL) 100 else extent ?: 1_000_000
    val start = initial.toIntOrNull() ?: 0
    val invalidStart = start !in 0..limit
    val normalized = normalizeIsbn(isbn)
    val invalidIsbn = isbn.isNotBlank() && normalized == null
    val invalidYear = year.isNotBlank() && year.toIntOrNull() !in 1..9999
    val others = library.books.filterNot { it.id == original.id }
    val repeated = others.any { it.isbn == normalized }
    val editionChanged = editing != null && (normalized.orEmpty() != original.isbn || format != original.format)
    val formatLocked = editing != null &&
        (editing.sessions.isNotEmpty() || library.readings.count { it.bookId == original.id } > 1 ||
            library.entries.any { it.readingId == reading.id })
    fun submit() {
        save(
            original.copy(title = title.trim(), author = author.trim(), genre = genre.trim(),
                translator = translator.trim().ifEmpty { null }, illustrator = illustrator.trim().ifEmpty { null },
                otherCredits = otherCredits.trim().ifEmpty { null },
                format = format, length = extent, isbn = normalized.orEmpty(), publisher = publisher.trim(),
                year = year.toIntOrNull(), language = language.trim(), owned = owned,
                source = if (editionChanged) "" else original.source,
                coverUrl = if (editionChanged) "" else original.coverUrl),
            reading.copy(status = status, initial = start),
        )
    }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text(stringResource(R.string.edition_change)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(if (original.isbn.isEmpty() && format == original.format)
                    R.string.identify_copy_details else R.string.edition_change_details))
                Text(listOf(stringResource(format.label), normalized.orEmpty(),
                    positionLabel(original.copy(format = format, length = extent),
                        if (editing?.sessions.isNullOrEmpty()) start else editing!!.position))
                    .filter(String::isNotBlank).joinToString(" · "))
            }
        },
        confirmButton = {
            TextButton(onClick = { confirming = false; submit() }) { Text(stringResource(R.string.edition_confirm_change)) }
        },
        dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) } },
    )
    Page {
        PageHeader(stringResource(if (editing == null) R.string.add_book else R.string.book_edit), back)
        if (original.source.isNotBlank()) {
            BookLine(original)
            Hint(stringResource(R.string.edition_source, original.source))
        }
        Field(title, R.string.book_title) { title = it }
        if (others.any { it.title.equals(title.trim(), ignoreCase = true) }) Hint(stringResource(R.string.maybe_duplicate))
        Field(author, R.string.author) { author = it }
        Section(stringResource(R.string.format))
        if (formatLocked) {
            Text(stringResource(format.label))
            Hint(stringResource(R.string.format_lock))
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Format.entries.forEach { option ->
                    Choice(stringResource(option.label), option == format) {
                        if (format != option) {
                            format = option
                            initial = ""
                            length = if (option == original.format) original.length?.toString().orEmpty() else ""
                        }
                    }
                }
            }
        }
        if (format != Format.DIGITAL) {
            Field(length, if (format == Format.PRINT) R.string.length else R.string.length_audio, number = true, max = 7,
                error = if (invalidExtent) stringResource(R.string.extent_error) else null) { length = it }
            if (extent == null && !invalidExtent) {
                val missing = original.source.isNotBlank() && original.length == null && format == Format.PRINT
                Hint(stringResource(if (missing) R.string.catalog_pages_missing else R.string.length_optional))
            }
        }
        Section(stringResource(R.string.status))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReadingStatus.entries.forEach { option ->
                Choice(stringResource(option.label), option == status) { status = option }
            }
        }
        if (editing?.sessions.isNullOrEmpty() && (status != ReadingStatus.WISHLIST || initial.isNotEmpty())) {
            Field(initial, format.initialLabel, number = true, max = 7,
                error = if (invalidStart) stringResource(R.string.position_error, limit) else null) { initial = it }
            if (initial.isEmpty()) Hint(stringResource(R.string.initial_help))
        }
        SwitchRow(stringResource(R.string.owned), owned) { owned = it }
        Field(genre, R.string.genre) { genre = it }
        Field(isbn, R.string.isbn, max = 32, error = when {
            invalidIsbn -> stringResource(R.string.invalid_isbn)
            repeated -> stringResource(R.string.book_conflict)
            else -> null
        }) { isbn = it }
        SwitchRow(stringResource(R.string.edition), expanded) { expanded = it }
        if (expanded || invalidYear) {
            Field(publisher, R.string.publisher) { publisher = it }
            Field(year, R.string.year, number = true, max = 4,
                error = if (invalidYear) stringResource(R.string.invalid_year) else null) { year = it }
            Field(language, R.string.language) { language = it }
            Field(translator, R.string.book_translator) { translator = it }
            Field(illustrator, R.string.book_illustrator) { illustrator = it }
            Field(otherCredits, R.string.book_other_credits) { otherCredits = it }
        }
        Primary(R.string.save, R.drawable.ic_check, enabled = title.isNotBlank() &&
            !invalidExtent && !invalidStart && !invalidYear && !invalidIsbn && !repeated) {
            if (editionChanged) confirming = true else submit()
        }
    }
}
