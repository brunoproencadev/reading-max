package br.com.readingmax.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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

private val ShelfView.label get() = when (this) {
    ShelfView.COVERS -> R.string.covers
    ShelfView.SPINES -> R.string.spines
    ShelfView.LIST -> R.string.as_list
}

private val ShelfOrder.label get() = when (this) {
    ShelfOrder.RECENT -> R.string.recent_order
    ShelfOrder.ADDED -> R.string.added_order
    ShelfOrder.TITLE -> R.string.title_order
    ShelfOrder.AUTHOR -> R.string.author_order
    ShelfOrder.MANUAL -> R.string.manual_order
}

private val ShelfTheme.label get() = when (this) {
    ShelfTheme.WALNUT -> R.string.walnut
    ShelfTheme.OAK -> R.string.oak
    ShelfTheme.NIGHT -> R.string.night_library
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShelfScreen(
    library: Library,
    add: () -> Unit,
    open: (String) -> Unit,
    update: (ShelfSettings.() -> ShelfSettings) -> Unit,
) {
    val shelf = library.shelf
    val mode = shelf.view
    val manual = shelf.order == ShelfOrder.MANUAL
    var status by rememberSaveable { mutableStateOf<ReadingStatus?>(null) }
    var owned by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filters by rememberSaveable { mutableStateOf(false) }
    val volumes = remember(library, query, status, owned) {
        library.orderedShelf.filter {
            (status == null || it.reading.status == status) && (!owned || it.book.owned) && it.book.matches(query)
        }
    }
    if (filters) AlertDialog(
        onDismissRequest = { filters = false },
        title = { Text(stringResource(R.string.filters)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Section(stringResource(R.string.shelf_theme))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShelfTheme.entries.forEach { option ->
                        Choice(stringResource(option.label), option == shelf.theme) { update { copy(theme = option) } }
                    }
                }
                Section(stringResource(R.string.sort_by))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShelfOrder.entries.forEach { option ->
                        Choice(stringResource(option.label), option == shelf.order) { update { copy(order = option) } }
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
        },
        confirmButton = { TextButton(onClick = { filters = false }) { Text(stringResource(R.string.close)) } },
    )
    ShelfWall(shelf.theme) {
        val columns = ((maxWidth - 40.dp) / (if (mode == ShelfView.COVERS) 108.dp else 50.dp)).toInt().coerceAtLeast(1)
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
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
            item {
                Hint(listOfNotNull(
                    stringResource(R.string.book_count, volumes.size), status?.let { stringResource(it.label) },
                    if (owned) stringResource(R.string.only_owned) else null,
                ).joinToString(" · "))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShelfView.entries.forEach { option ->
                        Choice(stringResource(option.label), option == mode) { update { copy(view = option) } }
                    }
                }
                if (manual && volumes.size > 1) {
                    if (mode == ShelfView.LIST) Hint(stringResource(R.string.move_hint))
                    else TextButton(onClick = { update { copy(view = ShelfView.LIST) } }) {
                        Icon(painterResource(R.drawable.ic_list), null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.arrange_shelf))
                    }
                }
            }
            when {
                volumes.isEmpty() -> item { Text(stringResource(R.string.no_match)) }
                mode == ShelfView.LIST -> itemsIndexed(volumes, key = { _, item -> item.book.id }) { index, volume ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            BookLine(volume.book, volume) { open(volume.book.id) }
                        }
                        if (manual && volumes.size > 1) Column {
                            for (step in listOf(-1, 1)) {
                                val adjacent = volumes.getOrNull(index + step)
                                val label = if (step < 0) R.string.move_up else R.string.move_down
                                IconButton(enabled = adjacent != null, onClick = {
                                    if (adjacent != null) update { swap(library.volumes, volume.book.id, adjacent.book.id) }
                                }) {
                                    Icon(painterResource(R.drawable.ic_arrow_up), stringResource(label, volume.book.title),
                                        Modifier.rotate(if (step < 0) 0f else 180f))
                                }
                            }
                        }
                    }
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
                                if (mode == ShelfView.COVERS) {
                                    BookCover(book, Modifier.padding(horizontal = 6.dp).widthIn(max = 124.dp).fillMaxWidth())
                                } else Spine(book)
                            }
                        }
                        if (row.size < columns) Spacer(Modifier.weight((columns - row.size).toFloat()))
                    }
                    Plank(shelf.theme)
                }
            }
        }
    }
}

@Composable
private fun ShelfWall(theme: ShelfTheme, content: @Composable BoxWithConstraintsScope.() -> Unit) {
    val dark = theme == ShelfTheme.NIGHT || MaterialTheme.colorScheme.background.luminance() < .5f
    ReadingTheme(dark) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                if (theme != ShelfTheme.WALNUT) Backdrop(theme, dark)
                content()
            }
        }
    }
}

@Composable
private fun Backdrop(theme: ShelfTheme, dark: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (theme == ShelfTheme.NIGHT) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF172320), Color(0xFF241C1A), Color(0xFF161716))))
            drawRect(Brush.radialGradient(listOf(Color(0x637B4224), Color.Transparent),
                center = Offset(.9f * w, .32f * h), radius = w))
            drawRect(Brush.radialGradient(listOf(Color(0x55553F26), Color.Transparent),
                center = Offset(.05f * w, .82f * h), radius = .86f * w))
        } else {
            if (!dark) drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF6E3), Color(0xFFE9D1AD))))
            val grain = if (dark) Color(0x0FFFF1C8) else Color(0x0C79431D)
            for (i in 1..60) {
                val x = w * i / 61f
                val bend = (i * 71 % 37 - 18).dp.toPx()
                val line = Path().apply {
                    moveTo(x, 0f)
                    cubicTo(x - bend, h * .2f, x + bend, h * .7f, x, h)
                }
                drawPath(line, grain, style = androidx.compose.ui.graphics.drawscope.Stroke((.5f + i % 3).dp.toPx()))
            }
        }
    }
}

@Composable
private fun Plank(theme: ShelfTheme) {
    Canvas(Modifier.fillMaxWidth().height(22.dp)) {
        val bottom = 8.dp.toPx()
        val wood = when (theme) {
            ShelfTheme.WALNUT -> listOf(Color(0xFFAD7B54), Color(0xFF80543C), Color(0xFF563728))
            ShelfTheme.OAK -> listOf(Color(0xFFEABF85), Color(0xFFC79052), Color(0xFF91623A))
            ShelfTheme.NIGHT -> listOf(Color(0xFFA7663C), Color(0xFF744229), Color(0xFF522D1F))
        }
        drawRect(Brush.verticalGradient(listOf(Color(0x52000000), Color.Transparent)))
        for (x in listOf(.09f, .91f)) {
            val edge = size.width * x
            val inner = edge + (if (x < .5) 16.dp.toPx() else -16.dp.toPx())
            drawPath(Path().apply {
                moveTo(edge, bottom)
                lineTo(inner, bottom)
                lineTo(edge, size.height)
                close()
            }, wood.last())
        }
        drawRoundRect(
            Brush.verticalGradient(wood, endY = bottom), size = Size(size.width, bottom),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
        )
        drawLine(Color(0x99FFDC9B), Offset(4f, 1f), Offset(size.width - 4f, 1f), 2f)
    }
}
