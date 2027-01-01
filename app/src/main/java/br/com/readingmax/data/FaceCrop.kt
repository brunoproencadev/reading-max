package br.com.readingmax.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** Clockwise corners in the upright image. Fractions survive decoding at another size. */
@Serializable
data class FaceCrop(val corners: List<Float>, val rotation: Int = 0) {
    companion object {
        val full = FaceCrop(listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f))
    }

    private fun points(source: Bitmap): FloatArray? {
        if (corners.size != 8 || corners.any { it !in 0f..1f } ||
            rotation !in listOf(0, 90, 180, 270)) return null
        val w = if (rotation % 180 == 0) source.width else source.height
        val h = if (rotation % 180 == 0) source.height else source.width
        val values = FloatArray(8) { i -> corners[i] * if (i % 2 == 0) w else h }
        for (i in 0..6 step 2) {
            val j = (i + 2) % 8
            val k = (i + 4) % 8
            val dx = values[j] - values[i]
            val dy = values[j + 1] - values[i + 1]
            val cross = dx * (values[k + 1] - values[j + 1]) - dy * (values[k] - values[j])
            if (cross <= 0f || hypot(dx, dy) < (if (i % 4 == 0) 16f else 32f)) return null
        }
        return values
    }

    private fun dimensions(points: FloatArray): Pair<Float, Float> {
        fun edge(a: Int, b: Int) = hypot(points[a] - points[b], points[a + 1] - points[b + 1])
        return (edge(0, 2) + edge(6, 4)) / 2 to (edge(2, 4) + edge(0, 6)) / 2
    }

    fun validFor(source: Bitmap, face: Face? = null): Boolean {
        val (w, h) = dimensions(points(source) ?: return false)
        return when (face) {
            Face.FRONT -> h >= 160 && w / h in .34f..0.95f
            Face.SPINE -> h >= 160 && w / h in .016f..0.37f
            null -> true
        }
    }

    fun render(source: Bitmap, maxEdge: Int = 2048): Bitmap? {
        val src = points(source) ?: return null
        val (w, h) = dimensions(src)
        val scale = minOf(1f, maxEdge.coerceIn(1, 2048) / maxOf(w, h))
        val width = (w * scale).roundToInt().coerceAtLeast(1)
        val height = (h * scale).roundToInt().coerceAtLeast(1)
        val rotated = source.turn(rotation)
        if (corners == full.corners && scale == 1f) return rotated
        val transform = Matrix()
        val x = width.toFloat()
        val y = height.toFloat()
        if (!transform.setPolyToPoly(src, 0, floatArrayOf(0f,0f,x,0f,x,y,0f,y), 0, 4)) return null
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawBitmap(rotated, transform, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
    }
}
