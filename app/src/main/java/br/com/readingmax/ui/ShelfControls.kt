package br.com.readingmax.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.domain.*

internal val ShelfView.label get() = when (this) {
    ShelfView.COVERS -> R.string.covers
    ShelfView.MIXED -> R.string.mixed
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

internal val ShelfTheme.label get() = when (this) {
    ShelfTheme.WALNUT -> R.string.walnut
    ShelfTheme.OAK -> R.string.oak
    ShelfTheme.NIGHT -> R.string.night_library
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShelfSheet(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                TextButton(onClick = close) { Text(stringResource(R.string.close)) }
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OrganizeShelf(
    shelf: ShelfSettings, status: ReadingStatus?, owned: Boolean,
    onStatus: (ReadingStatus?) -> Unit, onOwned: (Boolean) -> Unit,
    images: () -> Unit, close: () -> Unit, update: (ShelfSettings.() -> ShelfSettings) -> Unit,
) {
    ShelfSheet(stringResource(R.string.organize_shelf), close) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.shelf_view), style = MaterialTheme.typography.titleLarge)
            FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ShelfView.entries.forEach { option ->
                    Choice(stringResource(option.label), option == shelf.view) { update { copy(view = option) } }
                }
            }
            if (shelf.view == ShelfView.MIXED) Hint(stringResource(R.string.shelf_hint))
            SwitchRow(stringResource(R.string.shelf_group), shelf.groupByReading) { update { copy(groupByReading = it) } }
            HorizontalDivider()
            Section(stringResource(R.string.sort_by))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ShelfOrder.entries.forEach { option ->
                    Choice(stringResource(option.label), option == shelf.order) { update { copy(order = option) } }
                }
            }
            Section(stringResource(R.string.status))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf(null) + ReadingStatus.entries).forEach { option ->
                    Choice(stringResource(option?.label ?: R.string.all), option == status) { onStatus(option) }
                }
            }
            SwitchRow(stringResource(R.string.only_owned), owned, onOwned)
            HorizontalDivider()
            Section(stringResource(R.string.shelf_theme))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ShelfTheme.entries.forEach { option ->
                    Choice(stringResource(option.label), option == shelf.theme) { update { copy(theme = option) } }
                }
            }
            TextButton(onClick = { close(); images() }) {
                Icon(painterResource(R.drawable.ic_photo), null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.complete_images))
            }
        }
    }
}

@Composable
internal fun PositionAction(book: Book, select: (String) -> Unit) {
    if (book.format == Format.PRINT) IconButton(onClick = { select(book.id) }) {
        Icon(painterResource(R.drawable.ic_more), stringResource(R.string.shelf_position, book.title))
    }
}

@Composable
internal fun RowPicker(
    volumes: List<Volume>, close: () -> Unit, open: (String) -> Unit, select: (String) -> Unit,
) {
    ShelfSheet(stringResource(R.string.shelf_books), close) {
        LazyColumn {
            items(volumes, key = { it.book.id }) { volume ->
                val book = volume.book
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).heightIn(min = 64.dp).clickable { close(); open(book.id) }
                        .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        BookCover(book, Modifier.width(38.dp))
                        Column {
                            Text(book.title, style = MaterialTheme.typography.titleMedium)
                            if (book.author.isNotBlank()) Hint(book.author)
                        }
                    }
                    PositionAction(book) { close(); select(it) }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
internal fun FacePicker(book: Book, current: Facing, close: () -> Unit, choose: (Facing) -> Unit) {
    ShelfSheet(book.title, close) {
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
            Hint(stringResource(R.string.shelf_position_hint))
            Spacer(Modifier.height(8.dp))
            Facing.entries.forEach { face ->
                val selected = face == current
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .selectable(selected, role = Role.RadioButton) { choose(face); close() },
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selected, onClick = null)
                    Spacer(Modifier.width(14.dp))
                    Text(stringResource(when (face) {
                        Facing.AUTO -> R.string.shelf_auto
                        Facing.COVER -> R.string.shelf_front
                        Facing.SPINE -> R.string.shelf_side
                    }))
                }
            }
        }
    }
}
