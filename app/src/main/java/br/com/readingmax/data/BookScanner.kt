package br.com.readingmax.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import br.com.readingmax.domain.normalizeIsbn
import br.com.readingmax.domain.scanCandidates
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal fun ContentResolver.photo(uri: Uri): Bitmap {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
    val options = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        inSampleSize = 1
    }
    openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    val dimension = maxOf(options.outWidth, options.outHeight)
    if (dimension > 40000 || minOf(options.outWidth, options.outHeight) < 32) throw IOException("Invalid image size")
    options.inJustDecodeBounds = false
    while (dimension > 2048 * options.inSampleSize) options.inSampleSize *= 2
    return openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: throw IOException("Invalid photo")
}

suspend fun scanBook(resolver: ContentResolver, uri: Uri): List<String> = withContext(Dispatchers.IO) {
    val bitmap = resolver.photo(uri)
    try {
        val options = BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13).build()
        val codes = BarcodeScanning.getClient(options).use { scanner ->
            Tasks.await(scanner.process(InputImage.fromBitmap(bitmap, 0)))
                .mapNotNull { it.rawValue?.let(::normalizeIsbn) }.distinct()
        }
        if (codes.isNotEmpty()) return@withContext codes
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { reader ->
            val rotations = listOf(0, 90, 270, 180).map { rotation ->
                ensureActive()
                val result = Tasks.await(reader.process(InputImage.fromBitmap(bitmap, rotation)))
                result.textBlocks.flatMap { block -> block.lines.map { it.text } }
            }
            scanCandidates(rotations)
        }
    } finally {
        bitmap.recycle()
    }
}
