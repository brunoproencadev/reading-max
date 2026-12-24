package br.com.readingmax

import android.content.Intent
import android.graphics.BitmapFactory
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
}
