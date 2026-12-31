package br.com.readingmax.data

import android.graphics.Bitmap
import android.net.Uri
import br.com.readingmax.domain.Book
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.runBlocking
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

    @Test fun shelfThumbnailsRespectTheirPixelBudgetAndLeaveTheOriginalIntact() {
        val files = PhotoFiles(RuntimeEnvironment.getApplication())
        val original = Bitmap.createBitmap(1536, 2048, Bitmap.Config.ARGB_8888)
        val id = files.write(BookPhoto(Face.FRONT, original))
        original.recycle()
        val edges = listOf(540, 420, 384, 192, 960, 1536, 2048)
        val dimensions = edges.map { edge ->
            val image = requireNotNull(files.read(id, edge))
            println("edge=$edge actual=${image.width}x${image.height} allocated=${image.allocationByteCount}")
            val measured = image.width to image.height
            assertTrue(image.allocationByteCount <= edge * edge * 3)
            image.recycle()
            measured
        }
        assertEquals(edges.map { it * 3 / 4 to it }, dimensions)
        files.file(id).delete()
    }

    @Test fun spineModeKeepsThePrintedSideSharpWithoutKeepingAFullFront() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val files = PhotoFiles(context)
        fun photo(face: Face, width: Int): String {
            val bitmap = Bitmap.createBitmap(width, 2048, Bitmap.Config.ARGB_8888)
            return files.write(BookPhoto(face, bitmap)).also { bitmap.recycle() }
        }
        val book = Book(title = "Coleção", frontPhoto = photo(Face.FRONT, 1536), spinePhoto = photo(Face.SPINE, 240))
        val result = context.loadArtwork(book, 192, offline = true, spineEdge = 420)
        val front = requireNotNull(result.front)
        val spine = requireNotNull(result.spine)
        println("spineView=${front.allocationByteCount + spine.allocationByteCount}")
        assertEquals(192, front.height)
        assertEquals(420, spine.height)
        assertEquals(49, spine.width)
        assertTrue(front.allocationByteCount + spine.allocationByteCount < 200_000)
        val widget = context.loadArtwork(book, 216, offline = true, spineEdge = null)
        assertEquals(216, widget.front?.height)
        assertNull(widget.spine)
        files.file(requireNotNull(book.frontPhoto)).delete()
        files.file(requireNotNull(book.spinePhoto)).delete()
        Unit
    }

    @Test fun respectsCameraRotationWithoutPersistingTheOriginalMetadata() {
        val file = java.io.File.createTempFile("rotated", ".jpg", RuntimeEnvironment.getApplication().cacheDir)
        val original = Bitmap.createBitmap(220, 160, Bitmap.Config.ARGB_8888)
        file.outputStream().use { assertTrue(original.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
        android.media.ExifInterface(file).apply {
            setAttribute(android.media.ExifInterface.TAG_ORIENTATION, "6")
            saveAttributes()
        }
        shadowOf(resolver).registerInputStreamSupplier(uri) { file.inputStream() }
        val oriented = resolver.photo(uri)
        assertEquals(160, oriented.width)
        assertEquals(220, oriented.height)
    }

    @Test fun rejectsInvalidStreamsAndNonContentUrisBeforeOcr() {
        shadowOf(resolver).registerInputStreamSupplier(uri) { "invalid".byteInputStream() }
        assertThrows(IOException::class.java) { resolver.photo(uri) }
        assertThrows(IllegalArgumentException::class.java) { resolver.photo(Uri.parse("https://example.invalid/photo")) }
    }

    @Test fun approvedCropUsesOnlyTheSelectedPixelsAfterRotation() {
        val source = Bitmap.createBitmap(400, 220, Bitmap.Config.ARGB_8888)
        source.eraseColor(android.graphics.Color.BLUE)
        source.setPixel(100, 164, android.graphics.Color.RED)
        val upright = source.turn(90)
        val result = upright.crop(.25f, .25f, .75f, .95f)
        assertEquals(110, result.width)
        assertEquals(280, result.height)
        assertEquals(android.graphics.Color.RED, result.getPixel(0, 0))
        assertThrows(IllegalArgumentException::class.java) { upright.crop(0f, 0f, .01f, 1f) }
        assertThrows(IllegalArgumentException::class.java) { upright.crop(-1f, 0f, 1f, 1f) }
        assertThrows(IllegalArgumentException::class.java) { PhotoFiles(RuntimeEnvironment.getApplication()).file("../oops") }
    }

    @Test fun compressedSourceLargerThan24MiBIsRejected() {
        shadowOf(resolver).registerInputStreamSupplier(uri) { ByteArray(24 * 1024 * 1024 + 1).inputStream() }
        assertThrows(IOException::class.java) { resolver.photo(uri) }
    }
}
