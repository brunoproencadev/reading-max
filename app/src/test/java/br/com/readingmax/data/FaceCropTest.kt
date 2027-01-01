package br.com.readingmax.data

import android.graphics.*
import br.com.readingmax.data.artwork.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FaceCropTest {
    private val spine = FaceCrop(listOf(.2f, .1f, .3f, .05f, .31f, .95f, .21f, .88f))

    private fun angled(transparent: Boolean = false): Bitmap {
        val bitmap = Bitmap.createBitmap(500, 500, Bitmap.Config.ARGB_8888)
        if (!transparent) bitmap.eraseColor(Color.WHITE)
        val paint = Paint()
        val canvas = Canvas(bitmap)
        fun panel(a: Float, b: Float, c: Float, d: Float, e: Float, f: Float, g: Float, h: Float, rgb: Int) {
            val shape = Path().apply { moveTo(a,b); lineTo(c,d); lineTo(e,f); lineTo(g,h); close() }
            paint.color = rgb
            canvas.drawPath(shape, paint)
        }
        panel(100f,50f,150f,25f,155f,475f,105f,440f, Color.RED)
        panel(150f,25f,430f,64f,425f,435f,155f,475f, Color.BLUE)
        paint.color = Color.YELLOW
        canvas.drawRect(110f,202f,145f,280f,paint)
        return bitmap
    }

    @Test fun straightensOnlyTheLateralSurfaceAndKeepsItAfterRotation() {
        val original = angled()
        for (turn in listOf(0, 90, 180, 270)) {
            val raw = original.turn((360 - turn) % 360)
            val result = requireNotNull(spine.copy(rotation = turn).render(raw))
            assertTrue(result.width in 48..62 && result.height in 410..452)
            assertEquals(Color.RED, result.getPixel(result.width / 2, result.height / 8))
            assertEquals(Color.YELLOW, result.getPixel(result.width / 2, result.height / 2))
            assertEquals(Color.RED, result.getPixel(result.width / 2, result.height * 7 / 8))
        }
    }

    @Test fun invalidOrTinyPolygonsAndReversedAndCrossingEdgesAreRejected() {
        val source = angled()
        for (points in listOf(
            listOf(.3f, .1f, .3f, .05f, .29f, .95f, .3f, .88f),
            listOf(.2f, .1f, .3f, .05f, .2f, .95f, .3f, .88f),
            listOf(.2f, .1f, .2f, .95f, .3f, .88f, .3f, .05f),
            listOf(.2f, .1f, .3f, .05f, .3f, 1.1f, .2f, .88f),
            listOf(.2f, .1f, .3f, .05f, .3f, Float.NaN, .2f, .88f),
            listOf(.2f, .1f)
        )) assertNull(FaceCrop(points).render(source))
        assertNull(spine.copy(rotation = 35).render(source))
        assertFalse(FaceCrop.full.validFor(source, Face.SPINE))
        assertFalse(spine.validFor(source, Face.FRONT))
        assertTrue(spine.validFor(source, Face.SPINE))
    }

    @Test fun suggestsTwoDistinctFacesOnlyForARealPerspectiveOnWhiteOrTransparentPaper() {
        listOf(false, true).forEach { transparent ->
            val source = angled(transparent)
            val hint = requireNotNull(source.suggestFaces())
            val cover = requireNotNull(hint.front.render(source))
            val side = requireNotNull(hint.spine?.render(source))
            assertEquals(Color.BLUE, cover.getPixel(cover.width / 2, cover.height / 2))
            assertEquals(Color.YELLOW, side.getPixel(side.width / 2, side.height / 2))
            assertEquals(.2f, hint.spine!!.corners[0], .015f)
            assertEquals(.3f, hint.spine.corners[2], .015f)
        }
        val padded = angled().apply {
            eraseColor(Color.WHITE)
            Canvas(this).drawRect(100f, 10f, 400f, 490f, Paint().apply { color = Color.BLUE })
        }
        val flat = requireNotNull(padded.suggestFaces())
        assertNull(flat.spine)
        assertTrue(flat.front.validFor(padded, Face.FRONT))
        assertNull(padded.apply { eraseColor(Color.WHITE) }.suggestFaces())
    }
}
