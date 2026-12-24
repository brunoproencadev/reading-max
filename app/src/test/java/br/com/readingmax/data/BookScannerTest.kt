package br.com.readingmax.data

import android.graphics.Bitmap
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BookScannerTest {
    private val resolver get() = RuntimeEnvironment.getApplication().contentResolver
    private val uri = Uri.parse("content://reading.test/spine.png")

    @Test fun opensSmallAndLargePhotosAndKeepsTheLongEdgeWithinTheOcrLimit() {
        for (width in listOf(600, 4096, 4097)) {
            val bitmap = Bitmap.createBitmap(width, 320, Bitmap.Config.ARGB_8888)
            val buffer = ByteArrayOutputStream()
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, buffer))
            bitmap.recycle()
            val png = buffer.toByteArray()
            shadowOf(resolver).registerInputStreamSupplier(uri) { png.inputStream() }
            val photo = resolver.photo(uri)
            assertTrue(photo.width in 1..2048)
            assertTrue(photo.height in 1..320)
            if (width == 600) assertEquals(600, photo.width)
            photo.recycle()
        }
    }

    @Test fun rejectsInvalidStreamsAndNonContentUrisBeforeOcr() {
        shadowOf(resolver).registerInputStreamSupplier(uri) { "invalid".byteInputStream() }
        assertThrows(IOException::class.java) { resolver.photo(uri) }
        assertThrows(IllegalArgumentException::class.java) { resolver.photo(Uri.parse("https://example.invalid/photo")) }
    }
}
