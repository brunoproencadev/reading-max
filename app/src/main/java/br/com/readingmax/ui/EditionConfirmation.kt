package br.com.readingmax.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.domain.*
import br.com.readingmax.data.*

@Composable
internal fun EditionCredits(book: Book) {
    book.translator?.let { Hint(stringResource(R.string.named_field, stringResource(R.string.book_translator), it)) }
    book.illustrator?.let { Hint(stringResource(R.string.named_field, stringResource(R.string.book_illustrator), it)) }
    book.otherCredits?.let { Hint(stringResource(R.string.named_field, stringResource(R.string.book_other_credits), it)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditionConfirmation(
    library: Library,
    book: Book,
    back: () -> Unit,
    other: () -> Unit,
    photo: BookPhoto? = null,
    loading: Boolean = false,
    skip: () -> Unit = {},
    save: (Book, Reading) -> Unit,
) {
    var pages by rememberSaveable(book.id) { mutableStateOf("") }
    var status by rememberSaveable(book.id) {
        mutableStateOf(if (book.owned) ReadingStatus.READING else ReadingStatus.WISHLIST)
    }
    var owned by rememberSaveable(book.id) { mutableStateOf(book.owned) }
    val invalid = pages.isNotEmpty() && pages.toIntOrNull() !in 1..1_000_000
    val duplicate = book.isbn.isNotBlank() && library.books.any { it.isbn == book.isbn }
    Page {
        PageHeader(stringResource(R.string.catalog_pick), back)
        val artwork = if (photo?.face == Face.FRONT) Artwork(photo.image, origin = CoverOrigin.PHOTO)
            else rememberArtwork(book, 960)?.copy(spine = photo?.image)
        InspectBook(book, artwork)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(book.title, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
            if (book.author.isNotBlank()) Text(book.author, style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center)
            EditionCredits(book)
            val metadata = listOfNotNull(book.publisher, book.year?.toString(), book.language,
                book.length?.let { stringResource(R.string.catalog_pages, it) }).filter(String::isNotBlank)
            if (metadata.isNotEmpty()) Hint(metadata.joinToString(" · "))
            if (book.isbn.isNotEmpty()) Hint(stringResource(R.string.named_field, stringResource(R.string.isbn), book.isbn))
            if (book.source.isNotEmpty()) Hint(stringResource(R.string.edition_source, book.source))
            if (metadata.isEmpty() && book.isbn.isBlank()) Hint(stringResource(R.string.catalog_no_edition))
        }
        if (duplicate) Text(stringResource(R.string.book_conflict), color = MaterialTheme.colorScheme.error)
        else if (library.books.any { it.title.equals(book.title, ignoreCase = true) }) {
            Hint(stringResource(R.string.maybe_duplicate))
        }
        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            TextButton(onClick = skip) { Text(stringResource(R.string.catalog_skip)) }
        } else if (book.format == Format.PRINT && book.length == null) {
            Field(pages, R.string.length, number = true, max = 7,
                error = if (invalid) stringResource(R.string.extent_error) else null) { pages = it }
            if (pages.isEmpty()) Hint(stringResource(R.string.length_optional))
        }
        Column {
            Section(stringResource(R.string.catalog_personal))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ReadingStatus.READING, ReadingStatus.WISHLIST, ReadingStatus.FINISHED).forEach { option ->
                    Choice(stringResource(option.label), option == status) { status = option }
                }
            }
            SwitchRow(stringResource(R.string.owned), owned) { owned = it }
        }
        Primary(R.string.catalog_confirm, R.drawable.ic_shelf, !loading && !invalid && !duplicate) {
            val edition = book.copy(owned = owned, length = book.length ?: pages.toIntOrNull())
            save(edition, Reading(bookId = edition.id, status = status))
        }
        Secondary(R.string.catalog_alternative, other)
    }
}
