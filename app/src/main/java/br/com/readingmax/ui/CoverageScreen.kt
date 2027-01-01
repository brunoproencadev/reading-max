package br.com.readingmax.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.data.*
import br.com.readingmax.domain.Book

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CoverageScreen(
    books: List<Book>,
    back: () -> Unit,
    identify: (String) -> Unit,
    edit: (String) -> Unit,
) {
    val context = LocalContext.current
    val coverage by produceState<ArtworkCoverage?>(null, books) {
        value = context.artworkCoverage(books)
    }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeader(stringResource(R.string.image_inventory), back) }
        val report = coverage
        if (report == null) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            return@LazyColumn
        }
        item {
            Section(stringResource(R.string.physical_count, report.printCount))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.missing_cover_count, report.withoutFront))
                Text(stringResource(R.string.missing_spine_count, report.withoutSpine))
                Text(stringResource(R.string.both_count, report.both))
            }
            if (report.printCount < books.size) {
                Hint(stringResource(R.string.digital_missing_count, report.missingDigital))
            }
        }
        if (report.pending.isEmpty()) item { Text(stringResource(R.string.images_complete)) }
        items(report.pending, key = { it.book.id }) { entry ->
            Column {
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))
                Text(entry.book.title, style = MaterialTheme.typography.titleMedium)
                Hint(listOfNotNull(
                    entry.book.isbn.ifBlank { null },
                    if (entry.needs(Face.FRONT)) stringResource(R.string.missing_cover) else null,
                    if (entry.needs(Face.SPINE)) stringResource(R.string.missing_spine) else null,
                ).joinToString(" · "))
                FlowRow {
                    if (entry.needsEdition) TextButton(onClick = { identify(entry.book.id) }) {
                        Text(stringResource(R.string.check_edition))
                    }
                    TextButton(onClick = { edit(entry.book.id) }) { Text(stringResource(R.string.artwork)) }
                }
            }
        }
    }
}
