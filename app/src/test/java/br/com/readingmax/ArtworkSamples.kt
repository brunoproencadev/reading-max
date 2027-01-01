package br.com.readingmax

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import java.io.File
import br.com.readingmax.data.crop

internal fun sampleSpine(): Bitmap? {
    val local = File("../.local/visual-reference/narnia-story.png")
    if (!local.isFile) return null
    val photo = local.inputStream().use { BitmapFactory.decodeStream(it) } ?: return null
    if (photo.width != 482 || photo.height != 848) return null
    return photo.crop(125f / 482, 290f / 848, 157f / 482, 679f / 848)
}

// Optional private references for visual inspection. Tests run offline without distributing retail covers.
internal fun sampleCover(name: String, index: Int = 0): Bitmap {
    val local = File("../.local/visual-reference", name)
    if (local.isFile) local.inputStream().use { return requireNotNull(BitmapFactory.decodeStream(it)) }
    val colors = intArrayOf(0xff193d47.toInt(), 0xffb55c34.toInt(), 0xffe2bb63.toInt(), 0xff375841.toInt())
    return Bitmap.createBitmap(350 + 45 * (index % 4), 680, Bitmap.Config.ARGB_8888).apply {
        eraseColor(colors[index % 4])
        val ink = Paint().apply { color = 0xfffbf6e7.toInt() }
        Canvas(this).drawRect(0f, 30f, width.toFloat(), 92f, ink)
    }
}
