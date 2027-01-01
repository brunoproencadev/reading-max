package br.com.readingmax.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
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
import okio.buffer
import okio.source

internal fun ContentResolver.photo(uri: Uri): Bitmap {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
    val bytes = openInputStream(uri)?.source()?.buffer()?.use {
        if (it.request(24L * 1024 * 1024 + 1)) throw IOException("Image too large")
        it.readByteArray()
    } ?: throw IOException("Invalid photo")
    val options = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        inSampleSize = 1
    }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    val dimension = maxOf(options.outWidth, options.outHeight)
    if (dimension > 40000 || minOf(options.outWidth, options.outHeight) < 32) throw IOException("Invalid image size")
    options.inJustDecodeBounds = false
    while (dimension > 2048 * options.inSampleSize) options.inSampleSize *= 2
    val image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: throw IOException("Invalid photo")
    val orientation = try {
        ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
    } catch (_: IOException) { 1 }
    return when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> image.turn(0, true)
        ExifInterface.ORIENTATION_ROTATE_180 -> image.turn(180)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> image.turn(180, true)
        ExifInterface.ORIENTATION_TRANSPOSE -> image.turn(90, true)
        ExifInterface.ORIENTATION_ROTATE_90 -> image.turn(90)
        ExifInterface.ORIENTATION_TRANSVERSE -> image.turn(270, true)
        ExifInterface.ORIENTATION_ROTATE_270 -> image.turn(270)
        else -> image
    }.also { if (it !== image) image.recycle() }
}

suspend fun scanBook(resolver: ContentResolver, uri: Uri): List<String> = withContext(Dispatchers.IO) {
    val bitmap = resolver.photo(uri)
    try {
        scanBook(bitmap)
    } finally {
        bitmap.recycle()
    }
}

internal suspend fun scanBook(bitmap: Bitmap): List<String> = withContext(Dispatchers.IO) {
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
}
