package br.com.readingmax.ui

import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import br.com.readingmax.R
import br.com.readingmax.data.Artwork
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.Format
import kotlin.math.max
import kotlin.math.min
import kotlin.math.atan2

internal class BookFonts(context: Context) {
    val serif: Typeface = context.resources.getFont(R.font.lora)
    val sans: Typeface = context.resources.getFont(R.font.sourcesans3)
}

private val Bitmap.aspect get() = width.toFloat() / height
private const val H = 1000f

internal fun Canvas.drawVolume(
    book: Book, art: Artwork, area: RectF, pose: BookPose, fonts: BookFonts, tilt: Float = 1f,
): BookProjection {
    val aspect = art.front?.aspect ?: 2f / 3f
    val geometry = projectBook(area, aspect, book.length.takeIf { book.format == Format.PRINT },
        art.spine?.aspect, pose, tilt)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG or Paint.FILTER_BITMAP_FLAG)
    groundShadow(geometry, pose, paint)
    val base = bindingColor(art.front)
    val side = geometry.side
    if (geometry.top.height > .4f) onFace(geometry.top, 600f) { w ->
        paint.color = 0xffe6ddca.toInt()
        drawRect(0f, 0f, w, H, paint)
    }
    if (side.width > .45f) {
        val width = (H * (art.spine?.aspect ?: (side.width / side.height))).coerceIn(3f, 560f)
        onFace(side, width) { w ->
            if (geometry.spineVisible) {
                binding(book, art.spine, base, w, fonts, pose, paint)
            } else {
                paperEdges(base, w, paint)
            }
        }
    }
    onFace(geometry.front, aspect * H) { w ->
        val bounds = RectF(0f, 0f, w, H)
        if (art.front != null) {
            val corners = Path().apply { addRoundRect(bounds, 6f, 6f, Path.Direction.CW) }
            clipPath(corners)
            drawBitmap(art.front, null, bounds, paint)
        } else {
            save()
            scale(w / 400f, H / 600f)
            drawJacket(book, fonts.serif, fonts.sans)
            restore()
        }
        if (tilt > 0) {
            // Pressed hinge, narrow roll of light at the binding, then a nearly unlit print.
            val hinge = min(56f, w * .105f)
            paint.shader = LinearGradient(0f, 0f, hinge, 0f,
                intArrayOf(0x55000000, 0x23ffffff, 0x0affffff, 0x2d000000, 0x20ffffff, 0x00ffffff),
                floatArrayOf(0f, .09f, .34f, .48f, .56f, 1f), Shader.TileMode.CLAMP)
            paint.alpha = (tilt * 255).toInt().coerceIn(0, 255)
            drawRect(0f, 0f, hinge, H, paint)
            paint.shader = LinearGradient(0f, 0f, w, H,
                intArrayOf(0x0cffffff, 0x00ffffff, 0x00000000, 0x0c000000),
                floatArrayOf(0f, .27f, .73f, 1f), Shader.TileMode.CLAMP)
            drawRect(bounds, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.2f
            paint.color = Color.argb((tilt * 52).toInt(), 255, 252, 243)
            drawRoundRect(bounds, 6f, 6f, paint)
            paint.style = Paint.Style.FILL
        }
    }
    return geometry
}

// A homography preserves straight edges and maps every texture corner to the same projected vertex.
private inline fun Canvas.onFace(face: BookFace, width: Float, draw: Canvas.(Float) -> Unit) {
    val matrix = Matrix()
    if (!matrix.setPolyToPoly(floatArrayOf(0f, 0f, width, 0f, width, H, 0f, H), 0, face.points(), 0, 4)) return
    val checkpoint = save()
    concat(matrix)
    draw(width)
    restoreToCount(checkpoint)
}

private fun bindingColor(image: Bitmap?): Int {
    if (image == null) return 0xffc9bda5.toInt()
    // Sample the binding edge, never stretch a strip of the front across the spine.
    var red = 0
    var green = 0
    var blue = 0
    for (i in 1..9) {
        val sample = image.getPixel(image.width / 32, image.height * i / 10)
        red += Color.red(sample)
        green += Color.green(sample)
        blue += Color.blue(sample)
    }
    return Color.rgb(red / 9, green / 9, blue / 9)
}

private fun Canvas.binding(book: Book, image: Bitmap?, base: Int, w: Float, fonts: BookFonts, pose: BookPose, paint: Paint) {
    if (image != null) drawBitmap(image, null, RectF(0f, 0f, w, H), paint)
    else {
        paint.color = base
        drawRect(0f, 0f, w, H, paint)
        if (pose == BookPose.SPINE) {
            // A readable shelf label for missing spines, without invented publisher marks.
            val label = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(fonts.sans, Typeface.BOLD)
                fontVariationSettings = "'wght' 650"
                textSize = min(86f, w * .72f)
                color = if (Color.luminance(base) < .18f) 0xfffffaed.toInt() else 0xff0e1d15.toInt()
            }
            val text = TextUtils.ellipsize(book.title, label, H - 108f, TextUtils.TruncateAt.END)
            save()
            translate(w / 2f, 54f)
            rotate(90f)
            drawText(text.toString(), 0f, -(label.ascent() + label.descent()) / 2f, label)
            val free = H - 156f - label.measureText(text.toString())
            if (book.author.isNotBlank() && free > 245f) {
                label.textSize *= .72f
                label.typeface = fonts.sans
                label.fontVariationSettings = "'wght' 500"
                label.textAlign = Paint.Align.RIGHT
                val author = TextUtils.ellipsize(book.author, label, free, TextUtils.TruncateAt.END)
                drawText(author.toString(), H - 108f, -(label.ascent() + label.descent()) / 2f, label)
            }
            restore()
        }
    }
    paint.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(0x72000000, 0x18000000, 0x27ffffff,
        0x08ffffff, 0x15000000, 0x59000000), floatArrayOf(0f, .09f, .26f, .52f, .85f, 1f), Shader.TileMode.CLAMP)
    paint.alpha = 255
    drawRect(0f, 0f, w, H, paint)
    paint.shader = null
}

private fun Canvas.paperEdges(base: Int, w: Float, paint: Paint) {
    paint.color = base
    drawRect(0f, 0f, w, H, paint)
    val inset = min(3.5f, w * .12f)
    paint.shader = LinearGradient(0f, 0f, w, 0f,
        intArrayOf(0xff82765f.toInt(), 0xffcbbfa6.toInt(), 0xffeee6d4.toInt(), 0xffded4bc.toInt(), 0xff958973.toInt()),
        floatArrayOf(0f, .1f, .34f, .85f, 1f), Shader.TileMode.CLAMP)
    drawRect(inset, 6f, w - inset, H - 6f, paint)
    paint.shader = null
    val lines = (w / 2.1f).toInt().coerceIn(2, 72)
    paint.strokeWidth = .8f
    for (i in 1 until lines) {
        val x = inset + (w - 2 * inset) * i / lines
        paint.color = if (i % 3 == 0) 0x60ffffff else 0x352b2114
        drawLine(x, 7f, x, H - 7f, paint)
    }
    paint.shader = LinearGradient(0f, 0f, 0f, H,
        intArrayOf(0x33000000, 0x00ffffff, 0x00000000, 0x41000000),
        floatArrayOf(0f, .19f, .75f, 1f), Shader.TileMode.CLAMP)
    paint.alpha = 255
    drawRect(0f, 0f, w, H, paint)
    paint.shader = null
}

private fun Canvas.groundShadow(geometry: BookProjection, pose: BookPose, paint: Paint) {
    val rect = geometry.bounds
    val w = rect.width()
    val h = rect.height()
    val hero = pose == BookPose.HERO
    // Soft contact and ambient occlusion use gradients that also work on hardware-backed Canvas.
    fun ellipse(x: Float, y: Float, rx: Float, ry: Float, alpha: Int) {
        save()
        translate(x, y)
        scale(rx, max(ry, .5f))
        paint.shader = RadialGradient(0f, 0f, 1f, Color.argb(alpha, 17, 11, 7), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        drawCircle(0f, 0f, 1f, paint)
        restore()
    }
    val face = geometry.front
    if (!hero) {
        val side = pose == BookPose.SPINE
        ellipse(rect.centerX() + h * .016f, rect.centerY(), max(w * .84f, h * .115f), h * .59f, if (side) 32 else 54)
        ellipse(rect.right, rect.centerY(), h * .065f, h * .52f, if (side) 32 else 48)
    }
    ellipse(rect.centerX() + .04f * w, rect.bottom, w * .79f, h * (if (hero) .05f else .024f), 80)
    fun contact(face: BookFace) {
        if (face.width <= .5f) return
        val a = face.bottomLeft
        val b = face.bottomRight
        save()
        translate((a.x + b.x) / 2, (a.y + b.y) / 2)
        rotate(Math.toDegrees(atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())).toFloat())
        ellipse(0f, 0f, face.width * .74f, h * (if (hero) .034f else .027f), 107)
        ellipse(0f, 0f, face.width * .66f, h * .011f, 204)
        restore()
    }
    contact(face)
    contact(geometry.side)
    paint.shader = null
    if (!hero) {
        val outline = Path().apply {
            moveTo(face.bottomLeft.x, face.bottomLeft.y)
            lineTo(face.topLeft.x, face.topLeft.y)
            lineTo(face.topRight.x, face.topRight.y)
            lineTo(face.bottomRight.x, face.bottomRight.y)
            close()
        }
        for (step in 1..5) {
            save()
            translate(h * .018f, h * .003f)
            val spread = h * .012f * step
            scale(1f + spread / w, 1f + spread / h, rect.centerX(), rect.centerY())
            paint.color = 0x04251a10
            drawPath(outline, paint)
            restore()
        }
    }
    paint.color = Color.WHITE
}
