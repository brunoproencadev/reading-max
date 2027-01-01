package br.com.readingmax.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import br.com.readingmax.ArtworkQueue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.data.*
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.Format

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CoverageScreen(
    books: List<Book>,
    queue: ArtworkQueue,
    back: () -> Unit,
    identify: (String) -> Unit,
    edit: (String) -> Unit,
    start: (ImageFilter) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf(ImageFilter.ALL) }
    val context = LocalContext.current
    val index = queue.index
    val inspected = remember(books) { mutableMapOf<String, BookImages>() }
    val coverage by produceState<ArtworkCoverage?>(null, books, index) {
        value = ArtworkCoverage(books.map { book ->
            inspected[book.id]?.takeIf { it.records == index[book.id].orEmpty() }
                ?: context.inspectImages(book, index[book.id].orEmpty()).also { inspected[book.id] = it }
        })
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
            Hint(stringResource(R.string.images_stats, report.automatic, report.manual))
            if (report.bySource.isNotEmpty()) Hint(report.bySource.entries.joinToString("   ·   ") { (name, n) ->
                "${name.label()} $n"
            })
            if (report.printCount < books.size) {
                Hint(stringResource(R.string.digital_missing_count, report.missingDigital))
            }
        }
        item { SearchControls(queue, books.any { it.isbn.isNotBlank() }) }
        val shown = report.pending.filter(filter::includes)
        if (report.pending.isNotEmpty()) item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ImageFilter.entries.forEach { option ->
                    Choice(stringResource(option.label), option == filter) { filter = option }
                }
            }
            if (shown.isNotEmpty() && filter != ImageFilter.IDENTIFY) {
                Secondary(R.string.images_sequence) { start(filter) }
            }
        }
        if (shown.isEmpty()) item {
            Text(stringResource(if (report.pending.isEmpty()) R.string.images_complete else R.string.images_no_match))
        }
        items(shown, key = { it.book.id }) { entry ->
            Column {
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))
                Text(entry.book.title, style = MaterialTheme.typography.titleMedium)
                for (face in Face.entries) if (entry.needs(face)) {
                    val label = stringResource(if (face == Face.FRONT) R.string.missing_cover else R.string.missing_spine)
                    val state = entry.records.firstOrNull { it.face == face }?.outcome
                    val reason = when (state) {
                        ImageOutcome.REVIEW -> R.string.images_review
                        ImageOutcome.RETRY -> R.string.images_retry
                        ImageOutcome.MISSING -> R.string.images_missing
                        ImageOutcome.PRESENT -> R.string.images_uncached
                        else -> if (entry.needsEdition) R.string.images_no_isbn else null
                    }
                    Hint(if (reason != null) "$label · ${stringResource(reason)}" else label)
                }
                FlowRow {
                    if (entry.needsEdition) TextButton(onClick = { identify(entry.book.id) }) {
                        Text(stringResource(R.string.identify_action))
                    }
                    TextButton(onClick = { edit(entry.book.id) }) {
                        Text(stringResource(if (entry.book.format == Format.PRINT) R.string.artwork else R.string.front))
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchControls(queue: ArtworkQueue, enabled: Boolean) {
    val progress = queue.progress
    var google by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (queue.failed) Hint(stringResource(R.string.images_error))
        if (progress != null) {
            Text(stringResource(R.string.images_searching, progress.done, progress.total))
            LinearProgressIndicator(progress = { progress.done.toFloat() / progress.total }, modifier = Modifier.fillMaxWidth())
            Secondary(R.string.images_cancel, queue::pause)
        } else {
            Hint(stringResource(R.string.images_info))
            Primary(if (queue.paused) R.string.images_resume else R.string.images_search, enabled = enabled || queue.paused) {
                queue.resume()
            }
            if (enabled) TextButton(onClick = { google = true }) { Text(stringResource(R.string.images_key)) }
        }
    }
    if (google) AlertDialog(
        onDismissRequest = { key = ""; google = false },
        title = { Text(stringResource(R.string.images_key)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.images_google_note))
                OutlinedTextField(key, { value ->
                    if (value.length <= 160 && value.all { it in '!'..'~' }) key = value
                }, label = { Text(stringResource(R.string.images_google_key)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            }
        },
        confirmButton = {
            TextButton(enabled = key.isNotBlank(), onClick = {
                queue.resume(key)
                key = ""
                google = false
            }) { Text(stringResource(R.string.images_google_search)) }
        },
        dismissButton = {
            TextButton(onClick = { key = ""; google = false }) { Text(stringResource(R.string.close)) }
        }
    )
}
