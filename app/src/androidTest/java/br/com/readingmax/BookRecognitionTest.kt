package br.com.readingmax

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.readingmax.data.scanBook
import br.com.readingmax.ui.writePng
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookRecognitionTest {
    private fun recognize(width: Int, height: Int, draw: Canvas.() -> Unit): List<String> {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(app.cacheDir, "scans").apply { mkdirs() }
        val file = File.createTempFile("fixture-", ".png", dir)
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            Canvas(image).apply { drawColor(Color.WHITE); draw() }
            image.writePng(file.outputStream())
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", file)
            return runBlocking { scanBook(app.contentResolver, uri) }
        } finally {
            image.recycle()
            file.delete()
        }
    }

    @Test fun readsAnEan13WithNoPrintedDigits() {
        // 9788525406798 encoded as 95 EAN-13 modules with a quiet zone on both sides.
        val bars = "10101110110001001000100101100010011011011000101010101110011100101010000100010011101001001000101"
        val recognized = recognize(1190, 480) {
            val ink = Paint().apply { color = Color.BLACK }
            bars.forEachIndexed { index, bit ->
                val x = 120f + index * 10f
                if (bit == '1') drawRect(x, 50f, x + 10f, 430f, ink)
            }
        }
        assertEquals(listOf("9788525406798"), recognized)
    }

    @Test fun readsTitleOnAVerticalSpine() {
        val recognized = recognize(240, 1600) {
            rotate(90f)
            drawText("DOM CASMURRO", 100f, -75f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 144f
            })
        }
        assertTrue(recognized.toString(), recognized.any { it.equals("Dom Casmurro", ignoreCase = true) })
    }
}
