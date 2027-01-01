package br.com.readingmax.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.data.Catalog
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.normalizeIsbn
import java.io.IOException
import kotlinx.coroutines.launch

@Composable
internal fun IdentifyScreen(book: Book, catalog: Catalog, back: () -> Unit, accept: (Book) -> Unit) {
    var text by rememberSaveable(book.id) { mutableStateOf(book.title.take(200)) }
    var results by remember { mutableStateOf(emptyList<Book>()) }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PageHeader(stringResource(R.string.check_edition), back) }
        item {
            Text(book.title, style = MaterialTheme.typography.titleLarge)
            Hint(listOf(book.author, book.publisher).filter(String::isNotBlank).joinToString(" · "))
            Hint(stringResource(R.string.identify_copy_details))
        }
        item {
            Field(text, R.string.catalog_label, max = 200) {
                text = it
                message = null
                results = emptyList()
            }
            Hint(stringResource(R.string.identify_query))
        }
        item {
            Primary(R.string.catalog_go, enabled = !searching && text.isNotBlank()) {
                val query = text
                message = null
                results = emptyList()
                searching = true
                scope.launch {
                    try {
                        val hits = catalog.identify(book, query).map { it.book }
                        if (query == text) {
                            results = hits
                            if (hits.isEmpty()) message = R.string.catalog_none
                        }
                    } catch (_: IOException) {
                        if (query == text) message = R.string.catalog_error
                    } finally {
                        searching = false
                    }
                }
            }
        }
        if (searching) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        message?.let { label ->
            item {
                Hint(stringResource(label))
                // Even when catalogs are unavailable, an explicitly confirmed
                // checksum-valid ISBN is sufficient to resume the search later.
                normalizeIsbn(text)?.let { isbn ->
                    Secondary(R.string.identify_by_code) {
                        accept(book.copy(isbn = isbn, coverUrl = "", source = ""))
                    }
                }
            }
        }
        items(results, key = { it.isbn }) { edition ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HorizontalDivider()
                BookLine(edition)
                Text(stringResource(R.string.named_field, stringResource(R.string.isbn), edition.isbn))
                Hint(listOfNotNull(edition.publisher, edition.year?.toString(), edition.language, edition.source)
                    .filter(String::isNotBlank).joinToString(" · "))
                Secondary(R.string.identify_confirm) { accept(edition) }
            }
        }
    }
}
