package br.com.readingmax.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.readingmax.LocalArtworkQueue
import br.com.readingmax.R
import br.com.readingmax.data.*
import br.com.readingmax.data.artwork.*
import br.com.readingmax.domain.Book
import java.io.IOException

internal fun CoverOrigin.label() = when (this) {
    CoverOrigin.PUBLISHER -> "HarperCollins Brasil"
    CoverOrigin.EDITION, CoverOrigin.ISBN -> "Open Library"
    CoverOrigin.BAU -> "BAU"
    CoverOrigin.GOOGLE -> "Google Books"
    CoverOrigin.BRASIL -> "BrasilAPI"
    CoverOrigin.PHOTO -> "Minha foto"
}

@Composable
internal fun SourceLink(image: EditionImage) {
    val handler = LocalUriHandler.current
    var unavailable by remember(image) { mutableStateOf(false) }
    TextButton(onClick = {
        try { handler.openUri(image.link) } catch (_: IllegalArgumentException) { unavailable = true }
    }) { Text(stringResource(R.string.images_source, image.origin.label())) }
    if (unavailable) Hint(image.link)
}

@Composable
internal fun ImageReview(book: Book, row: EditionArtworkRow, accept: (EditionImage) -> Unit) {
    val context = LocalContext.current
    val paused = LocalArtworkQueue.current?.paused == true
    val options = row.selection.options.filter { it.type == ImageType.FRONT || it.type == ImageType.SPINE }
    if (options.isEmpty()) return
    Hint(stringResource(R.string.images_compare, book.isbn))
    for (image in options) key(image, paused) {
        var loaded by remember { mutableStateOf(false) }
        val sample by produceState<Bitmap?>(null) {
            value = try { context.fetchImage(image, 720, offline = paused) } catch (_: IOException) { null }
            loaded = true
        }
        val bitmap = sample
        SourceLink(image)
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), book.title, Modifier.fillMaxWidth().height(206.dp))
            if (image.origin == CoverOrigin.GOOGLE) Hint(stringResource(R.string.google_reference))
            else Secondary(R.string.images_choice) { accept(image) }
        } else if (loaded) Hint(stringResource(R.string.art_legacy_error))
        else LinearProgressIndicator(Modifier.fillMaxWidth())
        HorizontalDivider()
    }
}
