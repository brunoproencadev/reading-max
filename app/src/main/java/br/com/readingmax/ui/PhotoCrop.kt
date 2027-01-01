package br.com.readingmax.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.data.*
import kotlin.math.roundToInt

@Composable
internal fun FaceChoice(value: Face, change: (Face) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        Face.entries.forEachIndexed { index, face ->
            SegmentedButton(selected = face == value, onClick = { change(face) },
                shape = SegmentedButtonDefaults.itemShape(index, Face.entries.size)) {
                Text(stringResource(if (face == Face.FRONT) R.string.front else R.string.spine))
            }
        }
    }
}

private val cropBounds = listSaver<FaceCrop, Float>(
    save = { it.corners + it.rotation.toFloat() },
    restore = { FaceCrop(it.take(8), it.last().toInt()) },
)

@Composable
internal fun PhotoCrop(source: Bitmap, initialFace: Face?, back: () -> Unit, use: (BookPhoto) -> Unit) {
    CropEditor(source, initialFace, FaceCrop.full, null, back) { face, bitmap, _ ->
        use(BookPhoto(face, bitmap))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CropEditor(
    source: Bitmap,
    initialFace: Face?,
    initial: FaceCrop,
    edition: String?,
    back: () -> Unit,
    use: (Face, Bitmap, FaceCrop) -> Unit,
) {
    val gallery = edition != null
    var face by rememberSaveable(source) { mutableStateOf(initialFace ?: Face.FRONT) }
    var bounds by rememberSaveable(source, stateSaver = cropBounds) { mutableStateOf(initial) }
    val upright = remember(source, bounds.rotation) { source.turn(bounds.rotation) }
    var fine by rememberSaveable(source) { mutableStateOf(false) }
    var corner by rememberSaveable(source) { mutableIntStateOf(0) }
    var preview by rememberSaveable(source) { mutableStateOf(false) }
    val invalid = !bounds.validFor(source, face.takeIf { gallery })
    val previous = { if (preview) preview = false else back() }
    BackHandler { previous() }
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val height = with(LocalDensity.current) { (windowHeight.toDp() * .46f).coerceIn(200.dp, 508.dp) }
    val label = stringResource(if (face == Face.FRONT) R.string.front else R.string.spine)
    Page {
        PageHeader(stringResource(when {
            !gallery -> R.string.art_crop
            face == Face.FRONT -> R.string.art_choose_front
            else -> R.string.art_choose_side
        }), previous)
        if (initialFace == null) FaceChoice(face) { face = it }
        if (edition != null) Text(edition, style = MaterialTheme.typography.titleMedium)
        if (preview && !invalid) {
            val result = remember(upright, bounds) { bounds.copy(rotation = 0).render(upright) }
            if (result != null) {
                Image(result.asImageBitmap(), label, modifier = Modifier.fillMaxWidth().height(height))
                Hint(stringResource(if (gallery) R.string.art_check_only else R.string.art_private))
                val action = when {
                    !gallery -> R.string.art_approve
                    face == Face.SPINE -> R.string.art_confirm_side
                    else -> R.string.art_confirm_front
                }
                Primary(action, R.drawable.ic_check) { use(face, result, bounds) }
            } else Text(stringResource(R.string.art_invalid), color = MaterialTheme.colorScheme.error)
            Secondary(R.string.art_undo, previous)
        } else {
            Hint(if (gallery) stringResource(R.string.art_edge_hint, label.lowercase()) else stringResource(R.string.art_crop_hint))
            Box(Modifier.fillMaxWidth().height(height).padding(10.dp), contentAlignment = Alignment.Center) {
                CropWindow(upright, bounds, corner, { corner = it }) { bounds = it }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = {
                    bounds = FaceCrop.full.copy(rotation = (bounds.rotation + 90) % 360)
                }) {
                    Icon(painterResource(R.drawable.ic_rotate), null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.art_rotate))
                }
                TextButton(onClick = {
                    bounds = if (gallery) initial else FaceCrop.full.copy(rotation = bounds.rotation)
                }) { Text(stringResource(if (gallery) R.string.art_suggested else R.string.art_reset)) }
            }
            if (invalid) Text(stringResource(if (gallery) R.string.art_mismatch else R.string.art_invalid),
                color = MaterialTheme.colorScheme.error)
            Primary(R.string.art_preview, R.drawable.ic_check, enabled = !invalid) { preview = true }
            SwitchRow(stringResource(R.string.art_precise), fine) { fine = it }
            if (fine) {
                val names = listOf(R.string.art_top_left, R.string.art_top_right,
                    R.string.art_bottom_right, R.string.art_bottom_left)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    names.forEachIndexed { i, name ->
                        Choice(stringResource(name), i == corner) { corner = i }
                    }
                }
                for (axis in 0..1) {
                    val i = corner * 2 + axis
                    val name = stringResource(if (axis == 0) R.string.art_x else R.string.art_y)
                    val description = "${stringResource(names[corner])} · $name"
                    Text(name)
                    Slider(bounds.corners[i], onValueChange = { value ->
                        bounds = bounds.copy(corners = bounds.corners.toMutableList().apply { set(i, value) })
                    }, modifier = Modifier.semantics { contentDescription = description })
                }
            }
        }
    }
}

@Composable
private fun CropWindow(
    image: Bitmap, crop: FaceCrop, selected: Int, select: (Int) -> Unit, change: (FaceCrop) -> Unit,
) {
    val latest by rememberUpdatedState(crop)
    var dragging by remember { mutableStateOf(false) }
    val picture = remember(image) { image.asImageBitmap() }
    val focus = MaterialTheme.colorScheme.primary
    Canvas(Modifier.aspectRatio(image.width.toFloat() / image.height).pointerInput(image) {
        var origin = Offset.Zero
        var start = FaceCrop.full
        var handle: Int? = null
        val radius = 26.dp.toPx()
        detectDragGestures(onDragStart = { at ->
            origin = at
            start = latest
            fun distance(i: Int): Float {
                val point = Offset(start.corners[2*i] * size.width, start.corners[2*i+1] * size.height)
                return (point - at).getDistance()
            }
            handle = (0..3).minBy(::distance).takeIf { distance(it) <= radius }
            handle?.let(select)
            dragging = handle != null
        }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false }) { event, _ ->
            event.consume()
            val delta = event.position - origin
            val points = start.corners
            val dx = delta.x / size.width
            val dy = delta.y / size.height
            fun movement(axis: Int, value: Float): Float {
                val values = (axis..7 step 2).map { points[it] }
                return value.coerceIn(-values.min(), 1f - values.max())
            }
            val offset = Offset(movement(0, dx), movement(1, dy))
            change(start.copy(corners = points.mapIndexed { i, value ->
                when {
                    handle == null -> value + if (i % 2 == 0) offset.x else offset.y
                    i / 2 != handle -> value
                    else -> (value + if (i % 2 == 0) dx else dy).coerceIn(0f, 1f)
                }.coerceIn(0f, 1f)
            }))
        }
    }) {
        drawImage(picture, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
        val corners = crop.corners.chunked(2).map { Offset(it[0] * size.width, it[1] * size.height) }
        val frame = Path().apply {
            moveTo(corners[0].x, corners[0].y)
            corners.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        clipPath(frame, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = .56f)) }
        drawPath(frame, Ink.copy(alpha = .72f), style = Stroke(2.7.dp.toPx()))
        drawPath(frame, Color.White, style = Stroke(1.3.dp.toPx()))
        corners.forEachIndexed { i, point ->
            drawCircle(Ink, 7.dp.toPx(), point)
            drawCircle(Color.White, 5.8.dp.toPx(), point)
            if (i == selected) drawCircle(focus, 3.8.dp.toPx(), point)
        }
        if (dragging && size.width > 110.dp.toPx()) {
            val point = corners[selected]
            val r = 46.dp.toPx()
            val lens = Offset(if (point.x < center.x) size.width - r else r, if (point.y < center.y) size.height - r else r)
            clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(lens, r)) }) {
                drawRect(Ink)
                val origin = lens - point * 3f
                drawImage(picture, dstOffset = IntOffset(origin.x.roundToInt(), origin.y.roundToInt()),
                    dstSize = IntSize((size.width * 3).roundToInt(), (size.height * 3).roundToInt()))
                drawCircle(Color.White, 5.dp.toPx(), lens, style = Stroke(2.dp.toPx()))
                drawCircle(Ink, 6.dp.toPx(), lens, style = Stroke(1.dp.toPx()))
            }
            drawCircle(Color.White, r, lens, style = Stroke(2.dp.toPx()))
        }
    }
}
