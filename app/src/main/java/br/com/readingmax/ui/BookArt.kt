package br.com.readingmax.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import br.com.readingmax.R
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.ReadingStatus
import br.com.readingmax.domain.Volume
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import br.com.readingmax.data.Artwork
import br.com.readingmax.data.withPublisherCredits

// A simple paper label identifies books that have no confirmed cover.
private data class Cloth(val base: Int, val ink: Int, val accent: Int)
private fun Canvas.rule(y: Float, color: Int, width: Float, inset: Float) {
    drawRect(inset, y, width - inset, y + 2f, Paint().apply { this.color = color })
}

fun Canvas.drawJacket(book: Book, serif: Typeface, sans: Typeface) {
    val cloth = Cloth(0xFFE8E1D5.toInt(), 0xFF35483E.toInt(), 0xFFBFB7A7.toInt())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    drawRect(0f, 0f, 400f, 600f, paint.apply { color = cloth.base })
    rule(31f, cloth.accent, 400f, 36f)
    rule(38f, cloth.accent, 400f, 36f)
    fun lines(value: String, y: Float, font: Typeface, size: Float, maxLines: Int) {
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cloth.ink
            typeface = font
            fontVariationSettings = if (font == serif) "'wght' 500" else "'wght' 600"
            textSize = size
        }
        val layout = StaticLayout.Builder.obtain(value, 0, value.length, text, 326)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false)
            .setEllipsize(TextUtils.TruncateAt.END).setMaxLines(maxLines).build()
        save()
        translate(40f, y - layout.height / 2)
        layout.draw(this)
        restore()
    }
    lines(book.title, 166f, serif, when {
        book.title.length <= 12 -> 54f
        book.title.length <= 30 -> 46f
        else -> 37f
    }, 4)
    lines(book.author.uppercase(ptBR), 546f, sans, 23f, 2)
    rule(581f, cloth.accent, 400f, 36f)
    paint.shader = LinearGradient(0f, 0f, 31f, 0f,
        intArrayOf(0x60000000, 0x33FFFFFF, 0x55000000, 0x22FFFFFF, 0x00000000),
        floatArrayOf(0f, .25f, .61f, .73f, 1f), Shader.TileMode.CLAMP)
    drawRect(0f, 0f, 32f, 600f, paint)
}

@Composable
fun BookCover(book: Book, modifier: Modifier = Modifier, art: Artwork? = rememberArtwork(book, 384, spineEdge = null)) {
    val front = art?.front
    val source = coverSourceText(art)
    Box(modifier.aspectRatio(2f / 3f).semantics { stateDescription = source }, contentAlignment = Alignment.Center) {
        if (art == null) {
            Spacer(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(1.dp)))
        } else if (front != null) {
            Image(front.asImageBitmap(), null, contentScale = ContentScale.Fit,
                modifier = Modifier.aspectRatio(front.width.toFloat() / front.height).shadow(3.dp, RoundedCornerShape(1.dp)))
        } else {
            val context = LocalContext.current
            val serif = remember(context) { context.resources.getFont(R.font.lora) }
            val sans = remember(context) { context.resources.getFont(R.font.sourcesans3) }
            Canvas(Modifier.fillMaxSize().shadow(2.dp, RoundedCornerShape(1.dp))) {
                with(drawContext.canvas.nativeCanvas) {
                    save()
                    scale(size.width / 400f, size.height / 600f)
                    drawJacket(book, serif, sans)
                    restore()
                }
            }
        }
    }
}

@Composable
internal fun InspectBook(book: Book, art: Artwork?) {
    var straight by rememberSaveable(book.id) { mutableStateOf(false) }
    val tilt by animateFloatAsState(if (straight) 0f else 1f, tween(290), label = "bookAngle")
    val context = LocalContext.current
    val fonts = remember(context) { BookFonts(context) }
    val action = stringResource(if (straight) R.string.view_3d else R.string.view_front)
    Box(Modifier.fillMaxWidth().height(282.dp)
        .semantics { contentDescription = action }
        .clickable(role = Role.Button, onClickLabel = action) { straight = !straight }) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 12.dp)) {
            drawContext.canvas.nativeCanvas.drawVolume(book, art ?: Artwork(),
                android.graphics.RectF(0f, 0f, size.width, size.height), BookPose.HERO, fonts, tilt)
        }
        Icon(painterResource(if (straight) R.drawable.ic_orbit else R.drawable.ic_book_front), null,
            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).size(23.dp),
            tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun ShelfBook(book: Book, spine: Boolean, height: Dp) {
    val edge = with(LocalDensity.current) { height.roundToPx().coerceIn(1, 768) }
    // At 81 degrees the front occupies a narrow strip. Keep the spine legible.
    val art = rememberArtwork(book, if (spine) minOf(edge, 192) else edge, spineEdge = edge)
    val context = LocalContext.current
    val fonts = remember(context) { BookFonts(context) }
    val pose = if (spine) BookPose.SPINE else BookPose.COVER
    val source = coverSourceText(art)
    Canvas(Modifier.fillMaxWidth().height(height).semantics { stateDescription = source }) {
        val inset = (if (spine) 1f else 5f).dp.toPx()
        val h = size.height
        val trim = (book.title.hashCode().ushr(1) % 11) / 100f
        val bounds = android.graphics.RectF(inset, h * trim, size.width - inset, h)
        if (!bounds.isEmpty) drawContext.canvas.nativeCanvas.drawVolume(book, art ?: Artwork(), bounds, pose, fonts)
    }
}

@Composable
fun BookLine(book: Book, volume: Volume? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(book, Modifier.width(72.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(book.title, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
            Hint(book.withPublisherCredits().author.ifBlank { stringResource(R.string.unknown_author) })
            if (volume?.reading?.status == ReadingStatus.FINISHED) {
                val rating = volume.reading.rating
                Text(if (rating == null) stringResource(R.string.finished) else
                    stringResource(R.string.named_field, stringResource(R.string.finished), stringResource(R.string.rated, rating)),
                    style = MaterialTheme.typography.bodyMedium)
            } else if (volume != null) {
                Text(stringResource(R.string.named_field, stringResource(volume.reading.status.label),
                    positionLabel(book, volume.position)), style = MaterialTheme.typography.bodyMedium)
                volume.fraction?.let { Track(it) }
            }
        }
    }
}
