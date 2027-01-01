package br.com.readingmax

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import br.com.readingmax.domain.Book
import br.com.readingmax.ui.*
import java.io.File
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
class StoryTest {
    @Test fun cachedPngIsPrivateAndUnchangedWhileWaitingForThePicker() {
        val app = RuntimeEnvironment.getApplication()
        val bit = Bitmap.createBitmap(30, 30, Bitmap.Config.ARGB_8888)
        val file = app.cacheStory(bit)
        assertEquals(File(app.cacheDir, "stories"), file.parentFile)
        assertTrue(file.inputStream().use { bit.sameAs(BitmapFactory.decodeStream(it)) })
    }

    @Test fun rendersBothTemplatesAndOnlySharesThePngWithReadAccess() {
        val app = RuntimeEnvironment.getApplication()
        val book = Book(title = "Caderno de estrelas", author = "Maria Campos")
        val draft = StoryOptions(true, true, true, 4, "Uma história que eu leria de novo.", "")
        val card = app.renderStory(book, null, draft)
        val file = File("build/preview/story.png")
        file.parentFile!!.mkdirs()
        card.writePng(file.outputStream())
        val decoded = BitmapFactory.decodeFile(file.path)
        assertEquals(1080, decoded.width)
        assertEquals(1920, decoded.height)
        assertTrue("PNG and preview differ", card.sameAs(decoded))
        val uri = Uri.parse("content://${app.packageName}.files/stories/${file.name}")
        val share = storyIntent(uri)
        assertEquals("image/png", share.type)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.flags)
        assertEquals(uri, share.clipData!!.getItemAt(0).uri)
        assertFalse(share.hasExtra(Intent.EXTRA_TEXT))
        val alternate = app.renderStory(book.copy(title = "Histórias de outros lugares ".repeat(12)), null,
            draft.copy(night = false, signature = "Bruno", caption = "Muito bom! ".repeat(14)))
        assertNotEquals(card.getPixel(0, 0), alternate.getPixel(0, 0))
        alternate.writePng(File("build/preview/story-editorial.png").outputStream())
    }

    @Test fun missingCoverProducesATextStoryWithoutInventedArt() {
        val app = RuntimeEnvironment.getApplication()
        val book = Book(title = "O vale dos girassóis", author = "Maria Campos")
        val draft = StoryOptions(true, true, true, 5, "", "")
        val withoutPhoto = app.renderStory(book, null, draft)
        assertTrue(withoutPhoto.sameAs(app.renderStory(book, null, draft.copy(cover = false))))
        assertTrue(withoutPhoto.sameAs(app.renderStory(book, sampleCover("absent.jpg"), draft.copy(cover = false))))
    }

    @Config(sdk = [26, 35])
    @Test fun photoUsesPerspectiveAndSafeMarginsInBothThemes() {
        val app = RuntimeEnvironment.getApplication()
        val book = Book(title = "A casa", author = "Maria Campos", length = 352)
        val jacket = Bitmap.createBitmap(560, 840, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        for (night in listOf(true, false)) {
            val draft = StoryOptions(night, true, true, 5, "", "")
            val card = app.renderStory(book, jacket, draft)
            fun topAt(x: Int, image: Bitmap = card) = (0 until image.height).first {
                val pixel = image.getPixel(x, it)
                Color.red(pixel) > 205 && Color.green(pixel) < 65 && Color.blue(pixel) < 65
            }
            assertTrue(topAt(360) - topAt(720) > 16)
            assertTrue("Top margin is less than 250px", topAt(720) >= 250)
            assertTrue(topAt(720) < 420)
            assertFalse(draft.opening)
            val withHeading = app.renderStory(book, jacket, draft.copy(opening = true))
            assertTrue(topAt(720, withHeading) > topAt(720) + 32)
        }
    }

    @Test fun aRealSpineChangesTheVisibleFaceAndAllLayoutsStayWithinTheSafeArea() {
        val app = RuntimeEnvironment.getApplication()
        val book = Book(title = "O Leão, a Feiticeira e o Guarda-roupa", author = "C. S. Lewis", length = 208)
        val jacket = sampleCover("narnia-publisher.jpg")
        val spine = sampleSpine() ?: Bitmap.createBitmap(60, 720, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.YELLOW)
        }
        val draft = StoryOptions(true, true, true, 5, "", "")
        val night = app.renderStory(book, jacket, draft, spine)
        val edges = app.renderStory(book, jacket, draft)
        assertFalse(night.sameAs(edges))
        val crowded = draft.copy(caption = "Muito bom! ".repeat(14), signature = "Bruno  ·  25 dez 2026", opening = true)
        val long = book.copy(title = "A extraordinária história do último guardião das montanhas e das florestas do sul ".repeat(3))
        for ((name, card) in listOf(
            "story-narnia" to night, "story-paginas" to edges,
            "story-narnia-frase" to app.renderStory(book, jacket, draft.copy(opening = true), spine),
            "story-editorial-foto" to app.renderStory(book, jacket, draft.copy(night = false), spine),
            "story-longo" to app.renderStory(long, jacket, crowded, spine),
            "story-editorial-longo" to app.renderStory(long, jacket, crowded.copy(night = false), spine),
        )) {
            val file = File("build/preview/$name.png")
            file.parentFile!!.mkdirs()
            card.writePng(file.outputStream())
            Bitmap.createScaledBitmap(card, 405, 720, true).writePng(File("build/preview/$name-small.png").outputStream())
            assertTrue(card.sameAs(BitmapFactory.decodeFile(file.path)))
            // The first/last rows are background, without lines, frames, or text.
            for (y in listOf(75, 155, 220, 240, 1651, 1657, 1740, 1820)) for (x in 10 until 1080 step 10) {
                assertTrue("Intrusion on row $y of $name",
                    kotlin.math.abs(Color.green(card.getPixel(x, y)) - Color.green(card.getPixel(x - 10, y))) < 8)
            }
            for (x in listOf(84, 90, 95, 985, 990, 996)) for (y in 255..1650 step 5) {
                assertTrue("Intrusion on column $x of $name",
                    kotlin.math.abs(Color.green(card.getPixel(x, y)) - Color.green(card.getPixel(x, y - 5))) < 8)
            }
        }
    }
}
