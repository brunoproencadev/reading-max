package br.com.readingmax

import android.graphics.BitmapFactory
import android.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShelfAssetsTest {
    private val assets get() = RuntimeEnvironment.getApplication().assets

    @Test fun wallsFitTheOfflineBudget() {
        val bytes = listOf("wood", "linen", "plaster").sumOf { id ->
            val data = assets.open("shelf/$id.webp").use { it.readBytes() }
            val image = checkNotNull(BitmapFactory.decodeByteArray(data, 0, data.size))
            assertEquals(1024, image.width)
            assertEquals(1024, image.height)
            image.recycle()
            data.size
        }
        assertTrue(bytes <= 2_000_000)
    }

    @Test fun sixDistinctPosesStandOnTheShelfWithTransparentCorners() {
        val poses = mutableSetOf<Int>()
        for (kind in listOf("plant", "clock")) for (angle in 0..2) {
            val data = assets.open("shelf/$kind-$angle.webp").use { it.readBytes() }
            poses += data.contentHashCode()
            val image = checkNotNull(BitmapFactory.decodeByteArray(data, 0, data.size))
            assertEquals(400, image.width)
            assertEquals(480, image.height)
            assertTrue(image.hasAlpha())
            assertEquals(0, Color.alpha(image.getPixel(0, 0)))
            assertTrue((0 until image.width).any { Color.alpha(image.getPixel(it, image.height - 5)) > 128 })
            image.recycle()
        }
        assertEquals(6, poses.size)
    }
}
