package br.com.readingmax.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.newId
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.roundToInt

enum class Face { FRONT, SPINE }
data class BookPhoto(val face: Face, val image: Bitmap)

fun Book.photo(face: Face) = if (face == Face.FRONT) frontPhoto else spinePhoto

internal fun Book.withPhoto(face: Face, id: String?) =
    if (face == Face.FRONT) copy(frontPhoto = id) else copy(spinePhoto = id)

internal fun Bitmap.turn(degrees: Int, mirror: Boolean = false): Bitmap {
    if (degrees % 360 == 0 && !mirror) return this
    val matrix = Matrix().apply {
        setRotate(degrees.toFloat())
        if (mirror) postScale(-1f, 1f)
    }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}

internal fun Bitmap.crop(left: Float, top: Float, right: Float, bottom: Float): Bitmap {
    require(left in 0f..right && top in 0f..bottom && right <= 1f && bottom <= 1f)
    val x = (left * width).roundToInt()
    val y = (top * height).roundToInt()
    val w = (right * width).roundToInt() - x
    val h = (bottom * height).roundToInt() - y
    require(w >= 16 && h >= 32)
    return Bitmap.createBitmap(this, x, y, w, h)
}

// The database only points to a new immutable file after its stream closed successfully.
class PhotoFiles(context: Context) {
    private val directory = File(context.filesDir, "book-photos")

    internal fun file(id: String): File {
        require(id.length == 36 && UUID.fromString(id).toString() == id)
        return File(directory, "$id.jpg")
    }

    internal fun write(photo: BookPhoto): String {
        val image = photo.image
        require(image.width in 16..2048 && image.height in 32..2048)
        directory.mkdirs()
        val id = newId()
        val file = file(id)
        try {
            file.outputStream().buffered().use {
                if (!image.compress(Bitmap.CompressFormat.JPEG, 94, it)) throw IOException("Invalid photo")
            }
            if (file.length() !in 1..6_291_456L) throw IOException("Invalid photo size")
        } catch (error: Throwable) {
            file.delete()
            throw error
        }
        return id
    }

    private fun bounds(file: File): BitmapFactory.Options? {
        if (file.length() !in 1..6_291_456L) return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            file.inputStream().use { BitmapFactory.decodeStream(it, null, options) }
        } catch (_: IOException) { return null }
        return options.takeIf { it.outWidth in 1..2048 && it.outHeight in 1..2048 }
    }

    internal fun ratio(id: String): Float? = bounds(file(id))?.run { outWidth.toFloat() / outHeight }

    internal fun read(id: String?, edge: Int): Bitmap? {
        require(edge in 1..2048)
        val file = id?.let(::file) ?: return null
        val options = bounds(file) ?: return null
        val dimension = maxOf(options.outWidth, options.outHeight)
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (dimension / (options.inSampleSize * 2) >= edge) options.inSampleSize *= 2
        // JPEG subsampling only accepts powers of two. Keep the smaller, exact
        // thumbnail instead of retaining an image up to four times its area.
        val sampled = try {
            file.inputStream().use { BitmapFactory.decodeStream(it, null, options) }
        } catch (_: IOException) { null } ?: return null
        val longest = maxOf(sampled.width, sampled.height)
        if (longest <= edge) return sampled
        val ratio = edge.toFloat() / longest
        val width = (sampled.width * ratio).roundToInt().coerceAtLeast(1)
        val height = (sampled.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(sampled, width, height, true).also { sampled.recycle() }
    }
}
