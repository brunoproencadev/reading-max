package br.com.readingmax

import android.graphics.*
import br.com.readingmax.data.Artwork
import br.com.readingmax.domain.Book
import br.com.readingmax.ui.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BookRendererTest {
    private val area = RectF(100f, 70f, 740f, 930f)

    @Test fun packedSlotsStayFlushAcrossThumbnailChanges() {
        for (pose in listOf(BookPose.SPINE, BookPose.COVER)) {
            val slot = RectF(10f, 5f, if (pose == BookPose.SPINE) 31f else 210f, 305f)
            for (ratio in listOf(.49f, .66f, .8f)) {
                val view = projectBook(slot, ratio, 200, .07f, pose)
                assertEquals(slot.left, view.bounds.left, .01f)
                assertEquals(slot.right, view.bounds.right, .01f)
                assertEquals(slot.top, view.bounds.top, .01f)
                assertEquals(slot.bottom, view.bounds.bottom, .01f)
                if (pose == BookPose.SPINE) assertTrue(view.side.width > slot.width() * .91f)
            }
        }
    }

    @Test fun projectionFitsEveryCornerAndUsesPagesOnlyForUnknownThickness() {
        val thin = projectBook(area, .68f, 80, null, BookPose.HERO)
        val thick = projectBook(area, .68f, 680, null, BookPose.HERO)
        assertFalse(thin.spineVisible)
        assertTrue(thick.side.width > thin.side.width * 1.6f)
        val withSpine = projectBook(area, .68f, 80, .13f, BookPose.HERO)
        assertTrue(withSpine.spineVisible)
        assertEquals(withSpine.side.width, projectBook(area, .68f, 680, .13f, BookPose.HERO).side.width, .01f)
        assertTrue(withSpine.front.topLeft.y < withSpine.front.topRight.y)
        for (aspect in listOf(.3f, .66f, 1.15f, 1.9f)) {
            val straight = projectBook(area, aspect, 370, null, BookPose.HERO, 0f)
            assertEquals(aspect, straight.front.width / straight.front.height, .001f)
            for (pose in BookPose.entries) {
                val view = projectBook(area, aspect, 370, null, pose)
                assertTrue(view.bounds.left >= area.left - .1f && view.bounds.right <= area.right + .1f)
                assertTrue(view.bounds.top >= area.top - .1f && view.bounds.bottom <= area.bottom + .1f)
                if (pose != BookPose.HERO) assertEquals(area.bottom, view.bounds.bottom, .1f)
            }
        }
    }

    @Test fun frontAndSpineTexturesStayOnSeparateFacesAndCastAShadow() {
        val front = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val side = Bitmap.createBitmap(95, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val output = Bitmap.createBitmap(840, 1000, Bitmap.Config.ARGB_8888)
        val geometry = Canvas(output).drawVolume(Book(title = "Teste", length = 250), Artwork(front, side),
            area, BookPose.HERO, BookFonts(RuntimeEnvironment.getApplication()))
        val center = geometry.front.center
        val binding = geometry.side.center
        val red = output.getPixel(center.x.toInt(), center.y.toInt())
        val blue = output.getPixel(binding.x.toInt(), binding.y.toInt())
        assertTrue(Color.red(red) > 220 && Color.blue(red) < 20)
        assertTrue(Color.blue(blue) > 160 && Color.red(blue) < 75)
        assertTrue(Color.alpha(output.getPixel(420, geometry.bounds.bottom.toInt() + 3)) > 0)
        assertEquals(0, Color.alpha(output.getPixel(0, 0)))
    }
}
