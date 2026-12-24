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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.text.Collator

private enum class ViewMode(val label: Int) {
    COVERS(R.string.covers), SPINES(R.string.spines), LIST(R.string.as_list)
}
private enum class Order(val label: Int) {
    RECENT(R.string.recent_order), ADDED(R.string.added_order), TITLE(R.string.title_order), AUTHOR(R.string.author_order)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShelfScreen(
    library: Library,
    add: () -> Unit,
    open: (String) -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(ViewMode.COVERS) }
    var order by rememberSaveable { mutableStateOf(Order.RECENT) }
    var status by rememberSaveable { mutableStateOf<ReadingStatus?>(null) }
    var owned by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filters by rememberSaveable { mutableStateOf(false) }
    val volumes = remember(library, order, query, status, owned) {
        val filtered = library.volumes.filter {
            (status == null || it.reading.status == status) && (!owned || it.book.owned) && it.book.matches(query)
        }
        val collator = Collator.getInstance(ptBR)
        when (order) {
            Order.TITLE -> filtered.sortedWith(compareBy(collator) { it.book.title })
            Order.AUTHOR -> filtered.sortedWith(compareBy(collator) { it.book.author })
            Order.ADDED -> filtered.sortedByDescending { it.book.addedAt }
            Order.RECENT -> filtered
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        val columns = (maxWidth / (if (mode == ViewMode.COVERS) 108.dp else 50.dp)).toInt().coerceAtLeast(1)
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                PageHeader(stringResource(R.string.shelf)) {
                    if (library.books.isNotEmpty()) {
                        ActionIcon(R.drawable.ic_search, R.string.search_library) {
                            searching = !searching
                            if (!searching) query = ""
                        }
                        ActionIcon(R.drawable.ic_tune, R.string.filters) { filters = !filters }
                    }
                    ActionIcon(R.drawable.ic_add, R.string.add_book, add)
                }
            }
            if (library.books.isEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Image(painterResource(R.drawable.reading_corner), null, Modifier.fillMaxWidth().aspectRatio(320f / 176f))
                        Text(stringResource(R.string.empty_library), style = MaterialTheme.typography.headlineMedium)
                        Hint(stringResource(R.string.empty_hint))
                        Primary(R.string.add_book, R.drawable.ic_add, onClick = add)
                    }
                }
                return@LazyColumn
            }
            if (searching) item { Field(query, R.string.search_books) { query = it } }
            if (filters) item {
                Column {
                    Section(stringResource(R.string.sort_by))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Order.entries.forEach { option ->
                            Choice(stringResource(option.label), option == order) { order = option }
                        }
                    }
                    Section(stringResource(R.string.status))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (listOf(null) + ReadingStatus.entries).forEach { option ->
                            Choice(stringResource(option?.label ?: R.string.all), option == status) { status = option }
                        }
                    }
                    SwitchRow(stringResource(R.string.only_owned), owned) { owned = it }
                }
            }
            item {
                Hint(listOfNotNull(
                    stringResource(R.string.book_count, volumes.size), status?.let { stringResource(it.label) },
                    if (owned) stringResource(R.string.only_owned) else null,
                ).joinToString(" · "))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ViewMode.entries.forEach { option ->
                        Choice(stringResource(option.label), option == mode) { mode = option }
                    }
                }
            }
            when {
                volumes.isEmpty() -> item { Text(stringResource(R.string.no_match)) }
                mode == ViewMode.LIST -> items(volumes, key = { it.book.id }) { volume ->
                    BookLine(volume.book, volume) { open(volume.book.id) }
                    HorizontalDivider()
                }
                else -> items(volumes.chunked(columns)) { row ->
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.Bottom) {
                        for (volume in row) {
                            val book = volume.book
                            val description = stringResource(R.string.book_label, book.title,
                                book.author.ifBlank { stringResource(R.string.unknown_author) }, stringResource(volume.reading.status.label))
                            Box(Modifier.weight(1f).semantics { contentDescription = description }
                                .clickable(onClickLabel = stringResource(R.string.open_detail)) { open(book.id) },
                                contentAlignment = Alignment.BottomCenter) {
                                if (mode == ViewMode.COVERS) {
                                    BookCover(book, Modifier.padding(horizontal = 6.dp).widthIn(max = 124.dp).fillMaxWidth())
                                } else Spine(book)
                            }
                        }
                        if (row.size < columns) Spacer(Modifier.weight((columns - row.size).toFloat()))
                    }
                    Plank()
                }
            }
        }
    }
}

@Composable
private fun Plank() {
    Canvas(Modifier.fillMaxWidth().height(22.dp)) {
        val bottom = 8.dp.toPx()
        val wood = Color(0xFF563728)
        drawRect(Brush.verticalGradient(listOf(Color(0x34000000), Color.Transparent)))
        for (x in listOf(.09f, .91f)) {
            val edge = size.width * x
            val inner = edge + (if (x < .5) 16.dp.toPx() else -16.dp.toPx())
            drawPath(Path().apply {
                moveTo(edge, bottom)
                lineTo(inner, bottom)
                lineTo(edge, size.height)
                close()
            }, wood)
        }
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFFAD7B54), Color(0xFF80543C), wood), endY = bottom),
            size = Size(size.width, bottom),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
        )
        drawLine(Color(0xFFD3A074), Offset(4f, 1f), Offset(size.width - 4f, 1f), 2f)
    }
}
