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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.data.*
import kotlin.math.abs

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

private val whole = Rect(0f, 0f, 1f, 1f)
private val cropBounds = listSaver<Rect, Float>(
    save = { listOf(it.left, it.top, it.right, it.bottom) },
    restore = { Rect(it[0], it[1], it[2], it[3]) },
)

@Composable
internal fun PhotoCrop(source: Bitmap, initialFace: Face?, back: () -> Unit, use: (BookPhoto) -> Unit) {
    var face by rememberSaveable(source) { mutableStateOf(initialFace ?: Face.FRONT) }
    var rotation by rememberSaveable(source) { mutableIntStateOf(0) }
    val image = remember(source, rotation) { source.turn(rotation) }
    var bounds by rememberSaveable(image, stateSaver = cropBounds) { mutableStateOf(whole) }
    var fine by rememberSaveable(source) { mutableStateOf(false) }
    var preview by rememberSaveable(image) { mutableStateOf(false) }
    val invalid = bounds.width * image.width < 16 || bounds.height * image.height < 32
    val previous = { if (preview) preview = false else back() }
    BackHandler { previous() }
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val height = with(LocalDensity.current) { (windowHeight.toDp() * .43f).coerceIn(210.dp, 470.dp) }
    Page {
        PageHeader(stringResource(R.string.art_crop), previous)
        if (initialFace == null) FaceChoice(face) { face = it }
        if (preview && !invalid) {
            val result = remember(image, bounds) { image.crop(bounds.left, bounds.top, bounds.right, bounds.bottom) }
            Image(result.asImageBitmap(), stringResource(if (face == Face.FRONT) R.string.front else R.string.spine),
                modifier = Modifier.fillMaxWidth().height(height))
            Hint(stringResource(R.string.art_private))
            Primary(R.string.art_approve, R.drawable.ic_check) { use(BookPhoto(face, result)) }
            Secondary(R.string.art_undo, previous)
        } else {
            Hint(stringResource(R.string.art_crop_hint))
            Box(Modifier.fillMaxWidth().height(height).padding(8.dp), contentAlignment = Alignment.Center) {
                CropWindow(image, bounds) { bounds = it }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { rotation = (rotation + 90) % 360 }) {
                    Icon(painterResource(R.drawable.ic_rotate), null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.art_rotate))
                }
                TextButton(onClick = { bounds = whole }) { Text(stringResource(R.string.art_reset)) }
            }
            if (invalid) Text(stringResource(R.string.art_invalid), color = MaterialTheme.colorScheme.error)
            Primary(R.string.art_preview, R.drawable.ic_photo, enabled = !invalid) {
                preview = true
            }
            SwitchRow(stringResource(R.string.art_precise), fine) { fine = it }
            if (fine) {
                Text(stringResource(R.string.art_horizontal))
                RangeSlider(bounds.left..bounds.right, onValueChange = {
                    bounds = bounds.copy(left = it.start, right = it.endInclusive)
                })
                Text(stringResource(R.string.art_vertical))
                RangeSlider(bounds.top..bounds.bottom, onValueChange = {
                    bounds = bounds.copy(top = it.start, bottom = it.endInclusive)
                })
            }
        }
    }
}

@Composable
private fun CropWindow(image: Bitmap, bounds: Rect, change: (Rect) -> Unit) {
    val latest by rememberUpdatedState(bounds)
    val picture = remember(image) { image.asImageBitmap() }
    Canvas(Modifier.aspectRatio(image.width.toFloat() / image.height).pointerInput(image) {
        var origin = Offset.Zero
        var start = whole
        var side = 0
        var vertical = 0
        val radius = 27.dp.toPx()
        fun edge(at: Float, from: Float, to: Float): Int = when {
            abs(at - from) <= radius && abs(at - from) < abs(at - to) -> -1
            abs(at - to) <= radius -> 1
            else -> 0
        }
        detectDragGestures(onDragStart = {
            origin = it
            start = latest
            side = edge(it.x, start.left * size.width, start.right * size.width)
            vertical = edge(it.y, start.top * size.height, start.bottom * size.height)
        }) { event, _ ->
            event.consume()
            val dx = (event.position.x - origin.x) / size.width
            val dy = (event.position.y - origin.y) / size.height
            if (side == 0 && vertical == 0) {
                change(start.translate(Offset(dx.coerceIn(-start.left, 1f - start.right),
                    dy.coerceIn(-start.top, 1f - start.bottom))))
            } else {
                change(Rect(
                    if (side == -1) (start.left + dx).coerceIn(0f, (start.right - .01f).coerceAtLeast(0f)) else start.left,
                    if (vertical == -1) (start.top + dy).coerceIn(0f, (start.bottom - .01f).coerceAtLeast(0f)) else start.top,
                    if (side == 1) (start.right + dx).coerceIn((start.left + .01f).coerceAtMost(1f), 1f) else start.right,
                    if (vertical == 1) (start.bottom + dy).coerceIn((start.top + .01f).coerceAtMost(1f), 1f) else start.bottom,
                ))
            }
        }
    }) {
        drawImage(picture, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()))
        val r = Rect(bounds.left * size.width, bounds.top * size.height, bounds.right * size.width, bounds.bottom * size.height)
        val veil = Color.Black.copy(alpha = .62f)
        drawRect(veil, size = Size(size.width, r.top))
        drawRect(veil, Offset(0f, r.bottom), Size(size.width, size.height - r.bottom))
        drawRect(veil, Offset(0f, r.top), Size(r.left, r.height))
        drawRect(veil, Offset(r.right, r.top), Size(size.width - r.right, r.height))
        drawRect(Color.White, r.topLeft, r.size, style = Stroke(1.5.dp.toPx()))
        listOf(r.topLeft, r.topRight, r.bottomLeft, r.bottomRight).forEach { point ->
            drawCircle(Ink, 8.dp.toPx(), point)
            drawCircle(Color.White, 6.dp.toPx(), point)
        }
    }
}
