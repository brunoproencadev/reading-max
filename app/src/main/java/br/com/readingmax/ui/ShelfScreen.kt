package br.com.readingmax.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import br.com.readingmax.LocalArtworkQueue
import br.com.readingmax.R
import br.com.readingmax.data.EditionArtworkRow
import br.com.readingmax.data.Face
import br.com.readingmax.data.PhotoFiles
import br.com.readingmax.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val ReadingStatus.groupLabel get() = when (this) {
    ReadingStatus.READING, ReadingStatus.WISHLIST -> label
    ReadingStatus.FINISHED -> R.string.shelf_finished
    ReadingStatus.PAUSED -> R.string.shelf_paused
    ReadingStatus.DROPPED -> R.string.shelf_dropped
}

internal fun Volume.measurements(photos: Map<String, Float>, rows: List<EditionArtworkRow>): ShelfItem {
    val front = rows.firstOrNull { it.face == Face.FRONT && it.isbn == book.isbn && it.selection.selected != null }
    val side = rows.firstOrNull { it.face == Face.SPINE && it.isbn == book.isbn }
    val original = side?.takeIf { it.selection.selected != null }
    val coverPhoto = photos[book.frontPhoto]
    val spinePhoto = photos[book.spinePhoto]
    return ShelfItem(this, frontRatio = coverPhoto ?: front?.ratio, spineRatio = spinePhoto ?: original?.ratio,
        depthRatio = side?.ratio, hasFront = coverPhoto != null || front != null,
        hasSpine = spinePhoto != null || original != null)
}

// Read the JPEG headers off the UI thread. Reordering or filtering never decodes the collection.
@Composable
private fun photoRatios(books: List<Book>): Map<String, Float>? {
    val context = LocalContext.current
    val ids = remember(books) { books.flatMap { listOfNotNull(it.frontPhoto, it.spinePhoto) }.toSet() }
    if (ids.isEmpty()) return emptyMap()
    return key(ids) {
        val dimensions by produceState<Map<String, Float>?>(null) {
            value = withContext(Dispatchers.IO) {
                val files = PhotoFiles(context)
                ids.mapNotNull { id -> files.ratio(id)?.let { id to it } }.toMap()
            }
        }
        dimensions
    }
}

@Composable
fun ShelfScreen(
    library: Library,
    add: () -> Unit,
    open: (String) -> Unit,
    images: () -> Unit,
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
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    var picker by remember { mutableStateOf<List<Volume>?>(null) }
    val volumes = remember(library, query, status, owned) {
        library.orderedShelf.filter {
            (status == null || it.reading.status == status) && (!owned || it.book.owned) && it.book.matches(query)
        }
    }
    val photos = photoRatios(library.books)
    val records = LocalArtworkQueue.current?.index.orEmpty()
    editor?.let { objectId ->
        val all = remember(library, photos, records) {
            library.orderedShelf.map { it.measurements(photos.orEmpty(), records[it.book.id].orEmpty()) }
        }
        ShelfSceneEditor(shelf, all, objectId, { editor = null }) { scene, wood ->
            update { copy(scene = scene, theme = wood) }
            editor = null
        }
        return
    }
    if (filters) OrganizeShelf(shelf, status, owned, { status = it }, { owned = it }, images,
        { editor = "" }, { filters = false }, update)
    picker?.let { RowPicker(it, { picker = null }, open) { id -> selected = id } }
    library.byBook[selected]?.let { book ->
        FacePicker(book, shelf.facing[book.id] ?: Facing.AUTO, { selected = null }) { face ->
            update { withFacing(book.id, face).copy(view = ShelfView.MIXED) }
        }
    }
    WallSurface(shelf.wall, Modifier.fillMaxSize()) {
        val width = (maxWidth - 40.dp).value
        val groups = remember(volumes, shelf, width, photos, records) {
            shelf.groups(volumes).map { group ->
                val rows = if (mode == ShelfView.LIST || photos == null) emptyList() else layoutShelf(
                    group.volumes.map { it.measurements(photos, records[it.book.id].orEmpty()) }, width, shelf,
                )
                group to rows
            }
        }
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
                        ActionIcon(R.drawable.ic_tune, R.string.organize_shelf) { filters = true }
                    }
                    ActionIcon(R.drawable.ic_add, R.string.add_book, add)
                }
                if (library.books.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Hint(listOfNotNull(
                            stringResource(R.string.book_count, volumes.size), status?.let { stringResource(it.label) },
                            if (owned) stringResource(R.string.only_owned) else null,
                        ).joinToString(" · "), Modifier.weight(1f))
                        Row(Modifier.heightIn(min = 48.dp).selectable(true, role = Role.Button) { filters = true },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val ink = MaterialTheme.colorScheme.primary
                            Text(stringResource(mode.label), style = MaterialTheme.typography.labelLarge, color = ink)
                            Icon(painterResource(R.drawable.ic_back), null, Modifier.rotate(-90f).size(16.dp), tint = ink)
                        }
                    }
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
            if (manual && volumes.size > 1) item {
                if (mode == ShelfView.LIST) Hint(stringResource(R.string.move_hint))
                else TextButton(onClick = { update { copy(view = ShelfView.LIST) } }) {
                    Icon(painterResource(R.drawable.ic_list), null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.arrange_shelf))
                }
            }
            if (volumes.isEmpty()) item { Text(stringResource(R.string.no_match)) }
            if (photos == null && mode != ShelfView.LIST) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            for ((group, rows) in groups) {
                group.status?.let { section ->
                    item(key = "group-$section") {
                        Text(stringResource(section.groupLabel), Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge)
                    }
                }
                if (mode == ShelfView.LIST) {
                    itemsIndexed(group.volumes, key = { _, item -> item.book.id }) { index, volume ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                BookLine(volume.book, volume) { open(volume.book.id) }
                            }
                            PositionAction(volume.book) { selected = it }
                            if (manual && group.volumes.size > 1) Column {
                                for (step in listOf(-1, 1)) {
                                    val adjacent = group.volumes.getOrNull(index + step)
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
                } else items(rows, key = { "row-${it.key}" }) { row ->
                    ShelfBooks(row, open, { selected = it }, { picker = row.books.map { it.volume } },
                        editObject = { editor = it })
                    Plank(shelf.theme)
                }
            }
        }
    }
}

@Composable
internal fun ShelfBooks(
    row: ShelfRow, open: (String) -> Unit, position: (String) -> Unit, pick: () -> Unit,
    editObject: (String) -> Unit, preview: Boolean = false,
) {
    val choose = stringResource(R.string.shelf_pick, row.books.size)
    val single = row.books.singleOrNull()?.volume?.book
    val tap: () -> Unit = { if (single == null) pick() else open(single.id) }
    val currentTap by rememberUpdatedState(tap)
    val currentOpen by rememberUpdatedState(open)
    val narrow = if (!row.needsPicker || preview) Modifier else Modifier
        .semantics {
            if (single == null) contentDescription = choose
            onClick { tap(); true }
        }
        .pointerInput(row) { detectTapGestures { currentTap() } }
    Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(row.height.dp).then(narrow)) {
        for (slot in row.objects) key(slot.item.id) {
            val model = checkNotNull(slot.item.model)
            val label = stringResource(if (model == ShelfObject.PLANT) R.string.scene_plant_edit else R.string.scene_clock_edit)
            ShelfObjectImage(model, slot.item.angle, slot.width.dp, Modifier.align(Alignment.BottomStart)
                .offset(x = slot.x.dp).clickable(role = Role.Button) { editObject(slot.item.id) }
                .semantics { contentDescription = label })
        }
        for (slot in row.books) key(slot.volume.book.id) {
            val book = slot.volume.book
            val title = stringResource(R.string.book_label, book.title,
                book.author.ifBlank { stringResource(R.string.unknown_author) }, stringResource(slot.volume.reading.status.label))
            val faceAction = stringResource(R.string.shelf_position, book.title)
            val detail = stringResource(R.string.open_detail)
            val interaction = if (preview) Modifier.pointerInput(book.id) {
                detectTapGestures { currentOpen(book.id) }
            } else if (slot.width < 48f) Modifier.semantics(mergeDescendants = true) {
                onClick(detail) { open(book.id); true }
                onLongClick(faceAction) { position(book.id); true }
            } else Modifier.combinedClickable(
                role = Role.Button, onClickLabel = detail, onClick = { open(book.id) },
                onLongClickLabel = faceAction,
                onLongClick = if (book.format == Format.PRINT) ({ position(book.id) }) else null,
            )
            Box(Modifier.align(Alignment.BottomStart).offset(x = slot.x.dp).size(slot.width.dp, slot.height.dp)
                .then(interaction).semantics { contentDescription = title }) {
                ShelfBook(book, !slot.cover, slot.height.dp)
            }
        }
    }
}

@Composable
internal fun Backdrop(theme: ShelfTheme, dark: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (theme == ShelfTheme.WALNUT) {
            val light = if (dark) Color(0xff35483e) else Color(0xfffaf2e2)
            val shade = if (dark) Color(0xff151e19) else Color(0xffdeceb4)
            drawRect(Brush.radialGradient(listOf(light, shade), center = Offset(.3f * w, h * .18f), radius = h))
        } else if (theme == ShelfTheme.NIGHT) {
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
internal fun Plank(theme: ShelfTheme) {
    Canvas(Modifier.fillMaxWidth().height(15.dp)) {
        val bottom = 6.dp.toPx()
        val wood = when (theme) {
            ShelfTheme.WALNUT -> listOf(Color(0xFFAD7B54), Color(0xFF80543C), Color(0xFF563728))
            ShelfTheme.OAK -> listOf(Color(0xFFEABF85), Color(0xFFC79052), Color(0xFF91623A))
            ShelfTheme.NIGHT -> listOf(Color(0xFFA7663C), Color(0xFF744229), Color(0xFF522D1F))
        }
        drawRect(Brush.verticalGradient(listOf(Color(0x68200E06), Color.Transparent)))
        for (x in listOf(.09f, .91f)) {
            val edge = size.width * x
            val inner = edge + (if (x < .5) 12.dp.toPx() else -12.dp.toPx())
            drawPath(Path().apply {
                moveTo(edge, bottom)
                lineTo(inner, bottom)
                lineTo(edge, size.height)
                close()
            }, wood.last())
        }
        drawRoundRect(
            Brush.verticalGradient(wood, endY = bottom), size = Size(size.width, bottom),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
        )
        for (i in 1..9) {
            val y = bottom * (i / 10f)
            val grain = Path().apply {
                moveTo(4f, y)
                cubicTo(size.width * .3f, y + i % 4, size.width * .72f, y - i % 5, size.width - 4f, y)
            }
            drawPath(grain, if (i % 3 == 0) Color(0x22FFF0BF) else Color(0x222E1A0E),
                style = androidx.compose.ui.graphics.drawscope.Stroke(.35.dp.toPx()))
        }
        drawLine(Color(0x99FFDC9B), Offset(4f, 1f), Offset(size.width - 4f, 1f), 2f)
    }
}
