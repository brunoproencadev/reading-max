package br.com.readingmax.ui

import android.content.Context
import android.content.Intent
import android.content.ClipData
import android.graphics.*
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import br.com.readingmax.R
import br.com.readingmax.domain.Book
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.CachePolicy
import java.io.File
import java.io.IOException
import java.io.OutputStream

data class StoryOptions(
    val night: Boolean,
    val cover: Boolean,
    val title: Boolean,
    val rating: Int?,
    val caption: String,
    val signature: String,
)

suspend fun Context.catalogCover(book: Book, width: Int, offline: Boolean = false): Bitmap? {
    if (book.coverUrl.isBlank()) return null
    val request = ImageRequest.Builder(this).data(book.coverUrl).allowHardware(false)
        .networkCachePolicy(if (offline) CachePolicy.DISABLED else CachePolicy.ENABLED)
        .size(width, width * 3 / 2).build()
    return imageLoader.execute(request).drawable?.toBitmap()
}

fun Context.renderStory(book: Book, jacket: Bitmap?, options: StoryOptions): Bitmap {
    val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val serif = resources.getFont(R.font.lora)
    val sans = Typeface.create(resources.getFont(R.font.sourcesans3), Typeface.BOLD)
    val ink = Color.rgb(38, 61, 48)
    val paper = Color.rgb(250, 242, 225)
    val textColor = if (options.night) paper else ink
    val accent = if (options.night) Color.rgb(234, 188, 119) else Color.rgb(149, 71, 47)
    paint.shader = RadialGradient(490f, 520f, 1540f,
        if (options.night) Color.rgb(62, 89, 71) else Color.rgb(255, 252, 244),
        if (options.night) Color.rgb(18, 33, 26) else Color.rgb(224, 208, 180), Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)
    paint.shader = null
    paint.color = textColor
    paint.alpha = 68
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2f
    canvas.drawRect(52f, 52f, 1028f, 1868f, paint)
    paint.style = Paint.Style.FILL

    fun lines(value: String, font: Typeface, size: Float, count: Int, color: Int = textColor): StaticLayout? {
        if (value.isBlank()) return null
        val style = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = font
            fontVariationSettings = if (font == serif) "'wght' 500" else "'wght' 600"
            this.color = color
        }
        return StaticLayout.Builder.obtain(value, 0, value.length, style, 872)
            .setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setEllipsize(TextUtils.TruncateAt.END).setMaxLines(count).build()
    }
    fun plot(block: StaticLayout?, top: Float) {
        if (block == null) return
        canvas.save()
        canvas.translate(104f, top)
        block.draw(canvas)
        canvas.restore()
    }
    val signature = lines(options.signature, sans, 38f, 1)
    val label = lines(getString(R.string.story_heading).uppercase(ptBR), sans, 40f, 1)
    plot(label, 145f)
    val title = if (options.title) lines(book.title, serif, when {
        book.title.length <= 20 -> 84f
        book.title.length <= 44 -> 70f
        else -> 58f
    }, 3) else null
    val author = if (options.title) lines(book.author, sans, 45f, 1) else null
    val phrase = if (options.caption.isBlank()) null else {
        val quote = "“${options.caption.replace(Regex("\\s+"), " ")}”"
        listOf(44f, 40f, 36f, 32f).firstNotNullOfOrNull { size ->
            lines(quote, serif, size, 3)?.takeIf { it.getEllipsisCount(it.lineCount - 1) == 0 }
        } ?: lines(options.caption, serif, 32f, 3)
    }
    val footer = lines(getString(R.string.app_name), serif, 54f, 1)
    val textHeight = (title?.height ?: 0) + (author?.let { it.height + 14 } ?: 0) +
        (if (options.rating != null) 118 else 0) + (phrase?.let { it.height + 42 } ?: 0) +
        (signature?.let { it.height + 38 } ?: 0)
    val gap = if (options.cover && textHeight > 0) 58 else 0
    val height = if (options.cover) minOf(800, 1376 - textHeight - gap) else 0
    var top = (1896f - height - textHeight - gap) / 2f
    if (height > 0) {
        val width = height * 2f / 3
        val bounds = RectF(540f - width / 2, top, 540f + width / 2, top + height)
        paint.color = ink
        paint.setShadowLayer(44f, 0f, 22f, 0x64000000)
        canvas.drawRoundRect(bounds, 10f, 10f, paint)
        paint.clearShadowLayer()
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(bounds, 10f, 10f, Path.Direction.CW) })
        if (jacket != null) canvas.drawBitmap(jacket, null, bounds, paint)
        else {
            canvas.translate(bounds.left, bounds.top)
            canvas.scale(width / 400, height / 600f)
            canvas.drawJacket(book, serif, sans)
        }
        canvas.restore()
        top += height + gap
    }
    plot(title, top)
    top += title?.height ?: 0
    if (author != null) {
        plot(author, top + 14f)
        top += author.height + 14
    }
    options.rating?.let { rating ->
        top += 44
        for (index in 0..4) {
            val star = getDrawable(if (index < rating) R.drawable.ic_star_filled else R.drawable.ic_star)!!.mutate()
            val x = 540 + (index - 2) * 86
            star.setTint(accent)
            star.setBounds(x - 36, top.toInt(), x + 36, top.toInt() + 72)
            star.draw(canvas)
        }
        top += 74
    }
    if (phrase != null) {
        plot(phrase, top + 42f)
        top += 42 + phrase.height
    }
    plot(signature, top + 38f)
    val mark = getDrawable(R.drawable.ic_book)!!.mutate()
    mark.setTint(accent)
    mark.setBounds(509, 1675, 571, 1737)
    mark.draw(canvas)
    plot(footer, 1742f)
    return bitmap
}

fun Bitmap.writePng(stream: OutputStream?) {
    (stream ?: throw IOException("File unavailable")).use {
        if (!compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("Could not write image")
    }
}

fun Context.storyUri(bitmap: Bitmap): Uri {
    val folder = File(cacheDir, "stories").apply { mkdirs() }
    val yesterday = System.currentTimeMillis() - 86_400_000L
    folder.listFiles()?.filter { it.isFile && it.lastModified() < yesterday }?.forEach { it.delete() }
    val file = File.createTempFile("reading-max-", ".png", folder)
    bitmap.writePng(file.outputStream())
    return FileProvider.getUriForFile(this, "$packageName.files", file)
}

fun storyIntent(uri: Uri): Intent = Intent(Intent.ACTION_SEND).apply {
    type = "image/png"
    putExtra(Intent.EXTRA_STREAM, uri)
    clipData = ClipData.newRawUri("Reading Max", uri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
