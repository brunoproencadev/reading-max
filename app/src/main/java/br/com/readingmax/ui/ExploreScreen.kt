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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items

@Composable
fun ExploreScreen(
    library: Library,
    catalog: (String) -> Unit,
    detail: (String) -> Unit,
    choose: (Book) -> Unit,
) {
    val picks = remember(library) { library.suggestions() }
    var hidden by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            PageHeader(stringResource(R.string.explore))
            Primary(R.string.catalog_choose, R.drawable.ic_search) { catalog("") }
        }
        item {
            Section(stringResource(R.string.catalog_selections))
            Hint(stringResource(if (library.plan?.genres.isNullOrBlank()) R.string.catalog_first else R.string.catalog_why))
        }
        items(picks.filterNot { it.book.title in hidden }.take(6), key = { it.book.title }) { suggestion ->
            val book = suggestion.book
            val open = { if (suggestion.inShelf) detail(book.id) else choose(book) }
            Column {
                Hint(when (suggestion.reason) {
                    Reason.GENRE -> stringResource(R.string.catalog_genre, book.genre)
                    Reason.AUTHOR -> stringResource(R.string.catalog_reason_author)
                    Reason.SHORT -> stringResource(R.string.catalog_reason_time)
                    Reason.WISHLIST -> stringResource(R.string.catalog_wish)
                    Reason.SELECTION -> stringResource(R.string.catalog_local)
                })
                BookLine(book, onClick = open)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = open, modifier = Modifier.weight(1f)) {
                        Text(stringResource(if (suggestion.inShelf) R.string.view_book else R.string.wishlist))
                    }
                    if (!suggestion.inShelf) ActionIcon(R.drawable.ic_search, R.string.catalog_options) {
                        catalog(book.title)
                    }
                    TextButton(onClick = { hidden = hidden + book.title }) {
                        Text(stringResource(R.string.catalog_dismiss), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider()
            }
        }
        if (hidden.isNotEmpty()) item { Secondary(R.string.catalog_show) { hidden = emptyList() } }
    }
}
