package br.com.readingmax.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.OutputStream

fun Bitmap.writePng(stream: OutputStream?) {
    (stream ?: throw IOException("File unavailable")).use {
        if (!compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("Could not write image")
    }
}

internal fun Context.cacheStory(bitmap: Bitmap): File {
    val folder = File(cacheDir, "stories").apply { mkdirs() }
    val yesterday = System.currentTimeMillis() - 86_400_000L
    folder.listFiles()?.filter { it.isFile && it.lastModified() < yesterday }?.forEach { it.delete() }
    val file = File.createTempFile("reading-max-", ".png", folder)
    try {
        bitmap.writePng(file.outputStream())
        return file
    } catch (e: IOException) {
        file.delete()
        throw e
    }
}

fun Context.storyUri(bitmap: Bitmap): Uri =
    FileProvider.getUriForFile(this, "$packageName.files", cacheStory(bitmap))

fun storyIntent(uri: Uri): Intent = Intent(Intent.ACTION_SEND).apply {
    type = "image/png"
    putExtra(Intent.EXTRA_STREAM, uri)
    clipData = ClipData.newRawUri("Reading Max", uri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
