package br.com.readingmax.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.readingmax.LibraryViewModel
import br.com.readingmax.R
import br.com.readingmax.domain.Library
import br.com.readingmax.domain.ReadingStatus
import br.com.readingmax.domain.matches

@Composable
internal fun PlanBookPicker(
    library: Library,
    model: LibraryViewModel,
    close: () -> Unit,
    pick: (String) -> Unit,
) {
    var catalog by rememberSaveable { mutableStateOf(library.books.isEmpty()) }
    var query by rememberSaveable { mutableStateOf("") }
    var added by rememberSaveable { mutableStateOf(false) }
    val back = {
        if (catalog && library.books.isNotEmpty()) catalog = false else close()
    }
    BackHandler(onBack = back)
    if (catalog) {
        CatalogScreen(library, model.catalog, query, back, detail = pick,
            save = { book, reading, photo ->
                model.save(after = {
                    if (reading.status == ReadingStatus.READING) pick(book.id)
                    else {
                        // An explicit status on a new book takes precedence over the plan.
                        query = ""
                        added = true
                        catalog = false
                    }
                }) { saveBook(book, reading, photo) }
            },
            notice = R.string.plan_added,
        )
        return
    }
    val books = remember(library, query) { library.orderedShelf.filter { it.book.matches(query) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PageHeader(stringResource(R.string.plan_shelf_pick), close) }
        if (added) item { Hint(stringResource(R.string.plan_choose_active)) }
        item { Field(query, R.string.plan_search, max = 200) { query = it } }
        item { Secondary(R.string.add_book) { catalog = true } }
        if (books.isEmpty()) item { Hint(stringResource(R.string.no_match)) }
        items(books, key = { it.book.id }) { volume ->
            BookLine(volume.book, volume) { pick(volume.book.id) }
            HorizontalDivider()
        }
    }
}
