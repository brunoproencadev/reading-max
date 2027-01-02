package br.com.readingmax.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.domain.*
import kotlinx.serialization.json.Json

private val sceneSaver = Saver<ShelfScene, String>(
    save = { Json.encodeToString(ShelfScene.serializer(), it) },
    restore = { Json.decodeFromString(ShelfScene.serializer(), it) },
)

private enum class Panel(val label: Int) {
    WALLS(R.string.scene_walls), WOOD(R.string.scene_wood), OBJECTS(R.string.scene_objects)
}

private val ShelfWall.label get() = when (this) {
    ShelfWall.WALNUT -> R.string.walnut
    ShelfWall.OAK -> R.string.oak
    ShelfWall.NIGHT -> R.string.night_library
    ShelfWall.WOOD -> R.string.scene_wooden
    ShelfWall.PLASTER -> R.string.scene_plaster
    ShelfWall.LINEN -> R.string.scene_linen
    ShelfWall.STUDY -> R.string.scene_study
    ShelfWall.PLAIN -> R.string.scene_plain
}

private val ShelfWall.matchingWood get() = when (this) {
    ShelfWall.OAK, ShelfWall.PLASTER -> ShelfTheme.OAK
    ShelfWall.NIGHT, ShelfWall.WOOD -> ShelfTheme.NIGHT
    else -> ShelfTheme.WALNUT
}

private val ShelfObject.label get() = if (this == ShelfObject.PLANT) R.string.scene_plant else R.string.scene_clock

@Composable
internal fun ShelfSceneEditor(
    saved: ShelfSettings, items: List<ShelfItem>, selected: String, close: () -> Unit,
    save: (ShelfScene, ShelfTheme) -> Unit,
) {
    BackHandler(onBack = close)
    var draft by rememberSaveable(stateSaver = sceneSaver) { mutableStateOf(saved.scene.copy(wall = saved.wall.name)) }
    var wood by rememberSaveable { mutableStateOf(saved.theme) }
    var customWood by rememberSaveable { mutableStateOf(saved.theme != saved.wall.matchingWood) }
    var panel by rememberSaveable { mutableStateOf(if (selected.isEmpty()) Panel.WALLS else Panel.OBJECTS) }
    var selectedId by rememberSaveable { mutableStateOf(selected) }
    var page by rememberSaveable { mutableIntStateOf(-1) }
    val view = if (saved.view == ShelfView.LIST) ShelfView.MIXED else saved.view
    val shelf = saved.copy(scene = draft, theme = wood, view = view)
    val active = draft.objects.firstOrNull { it.id == selectedId && it.model != null }
    val groups = remember(items, shelf.groupByReading) {
        val byId = items.associateBy { it.id }
        shelf.groups(items.map { it.volume }).map { group -> group.volumes.map { byId.getValue(it.book.id) } }
    }
    val ids = remember(groups) { groups.flatten().map { it.id } }

    fun select(id: String) {
        selectedId = id
        page = -1
        panel = Panel.OBJECTS
    }
    fun change(updated: ShelfDecoration) {
        draft = draft.withObject(updated)
        select(updated.id)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = (maxWidth - 40.dp).value
        val rows = remember(shelf, groups, width) { groups.flatMap { layoutShelf(it, width, shelf) } }
        val selectedRow = rows.indexOfFirst { row -> row.objects.any { it.item.id == selectedId } }
        val index = (if (page >= 0) page else selectedRow).coerceIn(0, rows.lastIndex.coerceAtLeast(0))
        val row = rows.getOrNull(index)
        val largeText = LocalDensity.current.fontScale > 1.25f || maxWidth < 340.dp
        val compact = maxHeight < 485.dp || (largeText && maxHeight < 615.dp)
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().then(if (compact) Modifier.verticalScroll(scroll) else Modifier)) {
            if (largeText) Text(stringResource(R.string.personalize),
                Modifier.fillMaxWidth().padding(top = 6.dp).semantics { heading() },
                textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).heightIn(min = 58.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = close) { Text(stringResource(R.string.cancel)) }
                if (!largeText) Text(stringResource(R.string.personalize), Modifier.weight(1f).semantics { heading() },
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { save(draft, wood) }) { Text(stringResource(R.string.save)) }
            }
            if (row != null) {
                WallSurface(shelf.wall, Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 6.dp)) {
                        Box(Modifier.fillMaxWidth().heightIn(min = if (view == ShelfView.COVERS) 182.dp else 146.dp),
                            contentAlignment = Alignment.BottomStart) {
                            ShelfBooks(row, open = { id -> if (active != null) change(active.copy(anchor = id, after = true)) },
                                position = {}, pick = {}, editObject = ::select, preview = true)
                        }
                        Plank(wood)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center) {
                            EditorIcon(R.drawable.ic_back, R.string.scene_previous_row, index > 0) { page = index - 1 }
                            Text(stringResource(R.string.scene_row, index + 1, rows.size), Modifier.weight(1f),
                                textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                            EditorIcon(R.drawable.ic_back, R.string.scene_next_row, index < rows.lastIndex, 180f) { page = index + 1 }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 12.dp)) {
                Panel.entries.forEach { option ->
                    val chosen = panel == option
                    val color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(Modifier.weight(1f).selectable(chosen, role = Role.Tab) { panel = option },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.heightIn(min = 50.dp), contentAlignment = Alignment.Center) {
                            Text(stringResource(option.label), color = color, style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.fillMaxWidth(.62f).height(2.dp).background(if (chosen) color else Color.Transparent))
                    }
                }
            }
            HorizontalDivider()
            key(panel) {
                val body = if (compact) Modifier else Modifier.weight(1f).verticalScroll(rememberScrollState())
                Column(body.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (panel) {
                        Panel.WALLS -> WallOptions(shelf.wall, if (width >= 512) 4 else 2) { wall ->
                            draft = draft.copy(wall = wall.name)
                            if (!customWood) wood = wall.matchingWood
                        }
                        Panel.WOOD -> WoodOptions(wood) {
                            customWood = true
                            wood = it
                        }
                        Panel.OBJECTS -> {
                            val book = items.firstOrNull { it.id == active?.anchor }?.volume?.book
                            if (active != null && book != null) {
                                ObjectControls(active, book, ids, ::change) {
                                    draft = draft.withoutObject(active.id)
                                    selectedId = ""
                                    page = index
                                }
                                HorizontalDivider()
                            }
                            if (draft.objects.size < ShelfScene.MAX_OBJECTS && ids.isNotEmpty()) {
                                if (active == null) Hint(stringResource(R.string.scene_tip))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    for (model in ShelfObject.entries) {
                                        val label = stringResource(model.label)
                                        Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                                            .background(MaterialTheme.colorScheme.surface)
                                            .clickable(role = Role.Button) {
                                                val near = row?.books?.firstOrNull()?.volume?.book?.id
                                                    ?: row?.objects?.firstOrNull()?.item?.anchor ?: ids.first()
                                                change(ShelfDecoration(kind = model.name, anchor = near))
                                            }.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            ShelfObjectImage(model, 1, 58.dp)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(label, style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                    }
                                }
                            } else Hint(stringResource(R.string.scene_limit))
                        }
                    }
                    if (saved.view == ShelfView.LIST) Hint(stringResource(R.string.scene_list_hint))
                }
            }
        }
    }
}

@Composable
private fun WallOptions(current: ShelfWall, columns: Int, select: (ShelfWall) -> Unit) {
    val walls = listOf(ShelfWall.PLASTER, ShelfWall.WOOD, ShelfWall.LINEN, ShelfWall.STUDY,
        ShelfWall.WALNUT, ShelfWall.OAK, ShelfWall.NIGHT, ShelfWall.PLAIN)
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (group in walls.chunked(columns)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (wall in group) {
                    val chosen = wall == current
                    val shape = RoundedCornerShape(12.dp)
                    Column(Modifier.weight(1f).selectable(chosen, role = Role.RadioButton) { select(wall) }) {
                        val stroke = if (chosen) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                        else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                        Box(Modifier.fillMaxWidth().height(65.dp).then(stroke).clip(shape)) {
                            WallSurface(wall, Modifier.fillMaxSize()) {
                                Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Plank(wall.matchingWood)
                                }
                            }
                            if (chosen) Icon(painterResource(R.drawable.ic_check), null,
                                Modifier.align(Alignment.TopEnd).padding(6.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape).padding(4.dp).size(16.dp),
                                tint = MaterialTheme.colorScheme.onPrimary)
                        }
                        Text(stringResource(wall.label), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun WoodOptions(current: ShelfTheme, select: (ShelfTheme) -> Unit) {
    Column(Modifier.selectableGroup()) {
        for (wood in ShelfTheme.entries) {
            val selected = wood == current
            val label = when (wood) {
                ShelfTheme.WALNUT -> R.string.scene_walnut
                ShelfTheme.OAK -> R.string.scene_oak
                ShelfTheme.NIGHT -> R.string.scene_mahogany
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 66.dp).selectable(selected, role = Role.RadioButton) { select(wood) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.width(90.dp)) { Plank(wood) }
                Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                RadioButton(selected, onClick = null)
            }
        }
    }
}

@Composable
private fun ObjectControls(
    item: ShelfDecoration, book: Book, ids: List<String>,
    change: (ShelfDecoration) -> Unit, remove: () -> Unit,
) {
    val size = listOf(R.string.scene_small, R.string.scene_medium, R.string.scene_large)[item.scale]
    val facing = listOf(R.string.scene_left_view, R.string.scene_front_view, R.string.scene_right_view)[item.angle]
    val model = checkNotNull(item.model)
    val description = stringResource(R.string.scene_orientation,
        stringResource(model.label), stringResource(size), stringResource(facing))
    val position = item.position(ids)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ShelfObjectImage(model, item.angle, 42.dp)
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(description, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (item.after) R.string.scene_after else R.string.scene_before, book.title),
                maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        EditorIcon(R.drawable.ic_trash, R.string.scene_remove, onClick = remove)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        EditorIcon(R.drawable.ic_back, R.string.scene_left, position > 0) { change(item.move(ids, -1)) }
        EditorIcon(R.drawable.ic_back, R.string.scene_right, position < ids.size, 180f) { change(item.move(ids, 1)) }
        EditorIcon(R.drawable.ic_rotate, R.string.scene_rotate) { change(item.copy(angle = (item.angle + 1) % 3)) }
        EditorIcon(R.drawable.ic_minus, R.string.scene_shrink, item.scale > 0) { change(item.copy(scale = item.scale - 1)) }
        EditorIcon(R.drawable.ic_add, R.string.scene_grow, item.scale < 2) { change(item.copy(scale = item.scale + 1)) }
    }
    Hint(stringResource(R.string.scene_add_hint))
}

@Composable
private fun EditorIcon(icon: Int, label: Int, enabled: Boolean = true, degrees: Float = 0f, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(painterResource(icon), stringResource(label), Modifier.rotate(degrees))
    }
}
