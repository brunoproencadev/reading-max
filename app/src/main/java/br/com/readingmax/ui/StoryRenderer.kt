package br.com.readingmax.ui

import android.content.Context
import android.graphics.*
import android.graphics.text.LineBreaker
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import br.com.readingmax.data.Artwork
import androidx.core.content.ContextCompat
import br.com.readingmax.R
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.Format

data class StoryOptions(
    val night: Boolean,
    val cover: Boolean,
    val title: Boolean,
    val rating: Int?,
    val caption: String,
    val signature: String,
    val opening: Boolean = false,
)

// design/tokens.json reserves x=96..984 and y=250..1650, including the signature.
private const val SAFE_TOP = 250f
private const val CONTENT_BOTTOM = 1550f
private const val CENTER = 540f

private fun textBlock(
    text: String, type: Typeface, color: Int, weight: Int, size: Int, lines: Int,
    minimum: Int = size, width: Int = 880, tracking: Float = 0f,
): StaticLayout {
    val value = text.trim().replace(Regex("\\s+"), " ")
    var current = size
    while (true) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.color = color
            typeface = type
            fontVariationSettings = "'wght' $weight"
            textSize = current.toFloat()
            letterSpacing = tracking
        }
        val result = StaticLayout.Builder.obtain(value, 0, value.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false)
            .apply { if (Build.VERSION.SDK_INT >= 29) setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED) }
            .setEllipsize(TextUtils.TruncateAt.END).setMaxLines(lines).build()
        if (current <= minimum || result.getEllipsisCount(result.lineCount - 1) == 0) return result
        current = maxOf(minimum, current - 4)
    }
}

private fun Canvas.backdrop(night: Boolean, y: Float) {
    val light = if (night) intArrayOf(0xff516543.toInt(), 0xff263e33.toInt(), 0xff142522.toInt(), 0xff0b1414.toInt())
        else intArrayOf(0xfffffcf2.toInt(), 0xfff9efda.toInt(), 0xffeee0c8.toInt(), 0xffe8d7bc.toInt())
    val paint = Paint(Paint.DITHER_FLAG).apply {
        shader = RadialGradient(485f, y, 1130f, light, floatArrayOf(0f, .41f, .76f, 1f), Shader.TileMode.CLAMP)
    }
    drawPaint(paint)
    if (night) {
        paint.shader = LinearGradient(0f, 1090f, 0f, 1890f, 0x0003070a, 0x9903070a.toInt(), Shader.TileMode.CLAMP)
        drawPaint(paint)
    }
}

fun Context.renderStory(book: Book, jacket: Bitmap?, options: StoryOptions, spine: Bitmap? = null): Bitmap {
    val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val fonts = BookFonts(this)
    val front = jacket.takeIf { options.cover }
    val night = options.night
    val ink = if (night) 0xfffafaf6.toInt() else 0xff183b2d.toInt()
    val muted = if (night) 0xffc5d1c8.toInt() else 0xff49574b.toInt()
    val accent = if (night) 0xffedc36d.toInt() else 0xff9b4f30.toInt()
    val heading = if (options.opening) textBlock(
        getString(R.string.story_heading).uppercase(ptBR), fonts.sans, accent, 600, 34, 1, tracking = .12f,
    ) else null
    val title = if (options.title) textBlock(
        book.title, if (night && front != null) fonts.sans else fonts.serif, ink,
        if (night && front != null) 690 else 560, if (front == null) 94 else if (night) 68 else 62, 3, 46,
    ) else null
    val author = if (options.title && book.author.isNotBlank()) {
        textBlock(book.author, fonts.sans, muted, 500, if (front == null) 48 else 40, 2, 32)
    } else null
    val phrase = if (options.caption.isNotBlank()) {
        textBlock("“${options.caption.trim()}”", fonts.serif, ink, 440, 42, 4, 32, width = 866)
    } else null
    val signature = if (options.signature.isNotBlank()) {
        textBlock(options.signature, fonts.sans, muted, 500, 36, 1, 30)
    } else null

    // Compose the actual visible blocks. No hidden element contributes a gap.
    val headingHeight = heading?.let { it.height + 48 } ?: 0
    val textHeight = (title?.height ?: 0) + (author?.let { it.height + 10 } ?: 0) +
        (if (options.rating != null) 103 else 0) + (phrase?.let { it.height + 36 } ?: 0) +
        (signature?.let { it.height + 24 } ?: 0)
    val gap = if (front != null && textHeight > 0) 52 else 0
    val available = CONTENT_BOTTOM - SAFE_TOP - headingHeight - textHeight - gap
    val height = if (front == null) 0f else {
        val limit = RectF(104f, 0f, 976f, minOf(1060f, available))
        projectBook(limit, front.width.toFloat() / front.height, book.length.takeIf { book.format == Format.PRINT },
            spine?.let { it.width.toFloat() / it.height }, BookPose.HERO).bounds.height()
    }
    var y = SAFE_TOP + (available - height) / 2f
    canvas.backdrop(night, if (front != null) y + headingHeight + height * .48f else 835f)
    fun plot(block: StaticLayout?, margin: Float = 0f) {
        if (block == null) return
        y += margin
        canvas.save()
        canvas.translate(CENTER - block.width / 2f, y)
        block.draw(canvas)
        canvas.restore()
        y += block.height
    }
    if (heading != null) {
        plot(heading)
        y += 48f
    }
    if (front != null) {
        canvas.drawVolume(book, Artwork(front, spine), RectF(104f, y, 976f, y + height), BookPose.HERO, fonts)
        y += height + gap
    }
    plot(title)
    plot(author, 10f)
    options.rating?.let { rating ->
        y += 31
        repeat(5) { index ->
            val icon = if (index < rating) R.drawable.ic_star_filled else R.drawable.ic_star
            val star = requireNotNull(ContextCompat.getDrawable(this, icon)).mutate()
            val x = 540 + (index - 2) * 86
            star.setTint(accent)
            star.setBounds(x - 36, y.toInt(), x + 36, y.toInt() + 72)
            star.draw(canvas)
        }
        y += 72
    }
    plot(phrase, 36f)
    plot(signature, 24f)
    val brand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = muted
        alpha = 190
        typeface = fonts.serif
        fontVariationSettings = "'wght' 500"
        textSize = 36f
    }
    val name = getString(R.string.app_name)
    val x = (CENTER - (brand.measureText(name) + 58f) / 2).toInt()
    val mark = requireNotNull(ContextCompat.getDrawable(this, R.drawable.ic_book)).mutate()
    mark.setTint(brand.color)
    mark.setBounds(x, 1598, x + 44, 1642)
    mark.draw(canvas)
    canvas.drawText(name, x + 58f, 1632f, brand)
    return bitmap
}
