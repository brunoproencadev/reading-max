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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.ReadingStatus
import br.com.readingmax.domain.Volume
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import br.com.readingmax.data.Artwork

// A simple paper label identifies books that have no confirmed cover.
private data class Cloth(val base: Int, val ink: Int, val accent: Int)
private val linen = 0xFFFFF1CE.toInt()
private val inks = listOf(
    Cloth(0xFF234347.toInt(), linen, 0xFFE49954.toInt()),
    Cloth(0xFF9A3927.toInt(), linen, 0xFFE1BC7B.toInt()),
    Cloth(0xFFDFB85F.toInt(), 0xFF2A2928.toInt(), 0xFF95442A.toInt()),
    Cloth(0xFF22446B.toInt(), linen, 0xFF90BECA.toInt()),
    Cloth(0xFF473150.toInt(), linen, 0xFFECA690.toInt()),
    Cloth(0xFFEEDCBC.toInt(), 0xFF332822.toInt(), 0xFFA64D33.toInt()),
    Cloth(0xFF752B42.toInt(), linen, 0xFFED8C6B.toInt()),
    Cloth(0xFF315840.toInt(), linen, 0xFFABBA7C.toInt()),
    Cloth(0xFF252124.toInt(), linen, 0xFFA78C65.toInt()),
)

private val Book.seed get() = title.hashCode() and Int.MAX_VALUE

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
fun BookCover(book: Book, modifier: Modifier = Modifier, art: Artwork? = rememberArtwork(book, 384, false)) {
    val front = art?.front
    Box(modifier.aspectRatio(2f / 3f), contentAlignment = Alignment.Center) {
        if (front != null) {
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
fun Spine(book: Book) {
    val context = LocalContext.current
    val font = remember(context) { context.resources.getFont(R.font.lora) }
    val cloth = inks[book.seed % inks.size]
    val width = (30 + (book.length?.div(35) ?: (book.seed % 14)).coerceIn(0, 15)).dp
    val height = (154 + (book.seed / 100) % 29).dp
    Canvas(Modifier.width(width).height(height).shadow(3.dp, RoundedCornerShape(2.dp))) {
        val w = size.width
        val h = size.height
        with(drawContext.canvas.nativeCanvas) {
            save()
            scale(w / 140f, h / 680f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            drawRect(0f, 0f, 140f, 680f, paint.apply { color = cloth.base })
            for (y in listOf(18f, 26f, 602f, 650f, 658f)) rule(y, cloth.accent, 140f, 9f)
            paint.shader = LinearGradient(0f, 0f, 140f, 0f,
                intArrayOf(0x77000000, 0x25FFFFFF, 0x00FFFFFF, 0x15000000, 0x88000000.toInt()),
                floatArrayOf(0f, .18f, .38f, .84f, 1f), Shader.TileMode.CLAMP)
            drawRect(0f, 0f, 140f, 680f, paint)
            paint.shader = null
            paint.color = cloth.accent
            drawCircle(70f, 626f, 12f, paint)
            restore()
            save()
            translate(w / 2f, h * .072f)
            rotate(90f)
            val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = font
                color = cloth.ink
                textSize = 14.dp.toPx()
            }
            val title = TextUtils.ellipsize(book.title, text, h * .78f, TextUtils.TruncateAt.END)
            drawText(title.toString(), 0f, -(text.ascent() + text.descent()) / 2, text)
            restore()
        }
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
            Hint(book.author.ifBlank { stringResource(R.string.unknown_author) })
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
