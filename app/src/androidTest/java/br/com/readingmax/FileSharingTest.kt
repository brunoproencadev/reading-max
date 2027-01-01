package br.com.readingmax

import android.graphics.BitmapFactory
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.readingmax.domain.Book
import br.com.readingmax.ui.StoryOptions
import br.com.readingmax.ui.renderStory
import br.com.readingmax.ui.storyUri
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FileSharingTest {
    @Test fun storyIsReadableAndPrivateFilesHaveNoShareableUri() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val image = context.renderStory(Book(title = "Meu livro"), null, StoryOptions(
            night = true, cover = true, title = true, rating = 5, caption = "", signature = ""))
        val uri = context.storyUri(image)
        assertEquals("content", uri.scheme)
        assertEquals("image/png", context.contentResolver.getType(uri))
        val result = context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
        assertEquals(1080, result.width)
        assertEquals(1920, result.height)
        assertTrue(image.sameAs(result))
        val authority = "${context.packageName}.files"
        val photo = File(context.cacheDir, "scans/test.jpg")
        assertEquals("scans", FileProvider.getUriForFile(context, authority, photo).pathSegments.first())
        assertThrows(IllegalArgumentException::class.java) {
            FileProvider.getUriForFile(context, authority, context.getDatabasePath("reading-max.db"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FileProvider.getUriForFile(context, authority, File(context.filesDir, "book-photos/private.jpg"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FileProvider.getUriForFile(context, authority, File(context.cacheDir, "photo-drafts/FRONT-private.png"))
        }
    }
}
