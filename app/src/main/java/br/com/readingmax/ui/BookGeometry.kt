package br.com.readingmax.ui

import android.graphics.PointF
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal enum class BookPose { HERO, COVER, SPINE }

internal data class BookFace(
    val topLeft: PointF, val topRight: PointF, val bottomRight: PointF, val bottomLeft: PointF,
) {
    val width get() = ((topRight.x - topLeft.x) + (bottomRight.x - bottomLeft.x)) * .5f
    val height get() = ((bottomLeft.y - topLeft.y) + (bottomRight.y - topRight.y)) * .5f
    val center get() = PointF((topLeft.x + bottomRight.x) / 2, (topLeft.y + bottomRight.y) / 2)
    fun points() = floatArrayOf(topLeft.x, topLeft.y, topRight.x, topRight.y,
        bottomRight.x, bottomRight.y, bottomLeft.x, bottomLeft.y)
}

internal data class BookProjection(
    val front: BookFace,
    val side: BookFace,
    val top: BookFace,
    val spineVisible: Boolean,
    val bounds: RectF,
)

// Project the eight corners of a volume whose height is one unit. A measured spine takes
// precedence over the thickness estimate (paper stock varies considerably across editions).
internal fun projectBook(
    area: RectF, aspect: Float, pages: Int?, spineAspect: Float?, pose: BookPose, tilt: Float = 1f,
): BookProjection {
    require(aspect.isFinite() && aspect > 0f && !area.isEmpty)
    val binding = spineAspect != null || pose == BookPose.SPINE
    val thickness = spineAspect?.coerceIn(.025f, .55f)
        ?: (if (pages == null) .142f else .045f + .00034f * pages).coerceIn(.076f, .27f)
    val angle = when (pose) {
        BookPose.HERO -> if (binding) 30f else -26f
        BookPose.COVER -> if (binding) 6f else -6f
        BookPose.SPINE -> 89.75f
    }
    val yaw = Math.toRadians((angle * tilt).toDouble())
    val pitch = Math.toRadians((when (pose) {
        BookPose.HERO -> if (binding) 1.0 else 4.0
        BookPose.COVER -> .7
        BookPose.SPINE -> .15
    }) * tilt)
    val c = cos(yaw).toFloat()
    val s = sin(yaw).toFloat()
    val cp = cos(pitch).toFloat()
    val sp = sin(pitch).toFloat()
    val distance = when (pose) {
        BookPose.SPINE -> 46f
        BookPose.COVER -> maxOf(18f, aspect * 1.6f)
        BookPose.HERO -> maxOf(2.65f, aspect * 1.6f)
    }
    fun vertex(x: Float, y: Float, z: Float): PointF {
        val depth = x * s + z * c
        val scale = distance / (distance + depth * cp + y * sp)
        return PointF((x * c - z * s) * scale, (y * cp - depth * sp) * scale)
    }
    fun plane(z: Float) = BookFace(vertex(-aspect / 2, -.5f, z), vertex(aspect / 2, -.5f, z),
        vertex(aspect / 2, .5f, z), vertex(-aspect / 2, .5f, z))
    val front = plane(-thickness / 2)
    val back = plane(thickness / 2)
    val corners = listOf(front.topLeft, front.topRight, front.bottomLeft, front.bottomRight,
        back.topLeft, back.topRight, back.bottomLeft, back.bottomRight)
    val left = corners.minOf { it.x }
    val top = corners.minOf { it.y }
    val width = corners.maxOf { it.x } - left
    val height = corners.maxOf { it.y } - top
    val scale = min(area.width() / width, area.height() / height)
    // Shelf slots already include the trim and binding. Decoding a new image must
    // never move a neighbour, shorten the book or leave a gap at its foot.
    val bounds = if (pose == BookPose.HERO) RectF(
        area.centerX() - width * scale / 2f, area.centerY() - height * scale / 2f,
        area.centerX() + width * scale / 2f, area.centerY() + height * scale / 2f,
    ) else RectF(area)
    corners.forEach {
        it.set(bounds.left + (it.x - left) * bounds.width() / width,
            bounds.top + (it.y - top) * bounds.height() / height)
    }
    val side = if (binding) BookFace(back.topLeft, front.topLeft, front.bottomLeft, back.bottomLeft)
        else BookFace(front.topRight, back.topRight, back.bottomRight, front.bottomRight)
    return BookProjection(front, side, BookFace(back.topLeft, back.topRight, front.topRight, front.topLeft),
        binding, bounds)
}
