package br.com.readingmax.data

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class FaceSuggestion(val front: FaceCrop, val spine: FaceCrop?)

// Many publishers center a product photograph on white or transparent paper.
// Find its silhouette, then look for the two changes in slope at the fold.
// A straight top and bottom indicate a padded cover, never a second face.
// This is only an initial selection. It never constitutes approval of a face.
internal fun Bitmap.suggestFaces(): FaceSuggestion? {
    val scale = minOf(1f, 720f / maxOf(width, height))
    val w = (width * scale).roundToInt()
    val h = (height * scale).roundToInt()
    if (w < 80 || h < 160) return null
    val sample = Bitmap.createScaledBitmap(this, w, h, true)
    val pixels = IntArray(w * h)
    sample.getPixels(pixels, 0, w, 0, 0, w, h)
    val corners = listOf(0, w - 1, w * (h - 1), w * h - 1).map { pixels[it] }
    val transparent = corners.all { Color.alpha(it) < 40 }
    fun ink(x: Int, y: Int): Boolean {
        val pixel = pixels[y * w + x]
        if (Color.alpha(pixel) < 85) return false
        return transparent || minOf(Color.red(pixel), Color.blue(pixel), Color.green(pixel)) < 239
    }
    if (!transparent && corners.any { minOf(Color.red(it), Color.blue(it), Color.green(it)) < 245 }) return null
    val top = IntArray(w) { h }
    val bottom = IntArray(w)
    val left = IntArray(h) { w }
    val right = IntArray(h)
    for (y in 1 until h - 1) for (x in 1 until w - 1) {
        if (!ink(x,y) || !ink(x,y + 1) || !ink(x,y - 1)) continue
        if (top[x] == h) top[x] = y - 1
        bottom[x] = y + 2
        if (left[y] == w) left[y] = x
        right[y] = x + 1
    }
    val visible = (0 until w).filter { bottom[it] - top[it] > h * .42f }
    if (visible.size < w * .18f) return null
    val l = visible.first()
    val r = visible.last()
    val t = visible.minOf { top[it] }
    val b = visible.maxOf { bottom[it] }
    val span = r - l
    if (b - t < h * .55f || span < 54 || span.toFloat() / (b - t) !in .3f..1.18f) return null
    fun median(array: IntArray, at: Int): Int = (at - 3..at + 3).map { array[it.coerceIn(array.indices)] }.sorted()[3]
    val inset = maxOf(5, span / 55)
    val a = t + (b - t) / 8
    val z = b - (b - t) / 8
    val x1 = median(left, a)
    val x2 = median(left, z)
    val x3 = median(right, a)
    val x4 = median(right, z)
    // A tilted edge can extend past the first column that is tall enough
    // to belong to 'visible'. The row intersections remain valid there.
    if (x1 !in 0..r || x2 !in 0..r || x3 <= x1 || x4 <= x2) return null
    val tl = median(top, x1 + inset)
    val bl = median(bottom, x2 + inset)
    val tr = median(top, x3 - inset)
    val br = median(bottom, x4 - inset)
    fun crop(vararg xy: Int) = FaceCrop(xy.mapIndexed { i, v -> v.toFloat() / if (i % 2 == 0) w else h })
    // Locate the upper and lower vertices independently, accounting for tilt.
    val joint = (l + inset)..(l + span * 2 / 5)
    // At thumbnail resolution the extremum is often a flat run. Its first
    // pixel can cut the small type just inside the fold.
    fun fold(array: IntArray, at: Int): Int {
        val level = median(array, at)
        var end = at
        while (end < minOf(joint.last, at + span / 12) && median(array, end + 1) == level) end++
        return (at + end + 1) / 2
    }
    val u = fold(top, joint.minBy { median(top, it) })
    val v = fold(bottom, joint.maxBy { median(bottom, it) })
    val topY = median(top, u)
    val bottomY = median(bottom, v)
    val slant = (b - t) * .009f
    if (abs(u - v) < span * .08f && u - x1 >= 14 && v - x2 >= 14 &&
        tl - topY > slant && bottomY - bl > slant && tr - topY > slant && bottomY - br > slant) {
        val side = crop(x1 + 1, tl, u, topY, v, bottomY, x2 + 1, bl)
        val front = crop(u, topY, x3, tr, x4, br, v, bottomY)
        if (side.validFor(this, Face.SPINE) && front.validFor(this, Face.FRONT)) return FaceSuggestion(front, side)
    }
    val flat = crop(x1, t, x3, t, x4, b, x2, b)
    if (abs(tr - tl) < h * .018f && abs(br - bl) < h * .018f && flat.validFor(this, Face.FRONT)) {
        return FaceSuggestion(flat, null)
    }
    return null
}
