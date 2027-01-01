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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
internal fun ImageReview(book: Book, row: EditionArtworkRow, crop: (EditionImage) -> Unit, accept: (EditionImage) -> Unit) {
    val context = LocalContext.current
    val paused = LocalArtworkQueue.current?.paused == true
    val options = row.selection.options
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
            else if (image.type == ImageType.FRONT || image.type == ImageType.SPINE) {
                Secondary(R.string.images_choice) { accept(image) }
            } else {
                Secondary(if (row.face == Face.SPINE) R.string.art_choose_side else R.string.art_choose_front) {
                    crop(image)
                }
            }
        } else if (loaded) Hint(stringResource(R.string.art_legacy_error))
        else LinearProgressIndicator(Modifier.fillMaxWidth())
        HorizontalDivider()
    }
}

@Composable
internal fun GalleryEditor(
    book: Book, face: Face, image: EditionImage, back: () -> Unit, accept: (FaceCrop) -> Unit,
) {
    val context = LocalContext.current
    val paused = LocalArtworkQueue.current?.paused == true
    var failed by remember(image, paused) { mutableStateOf(false) }
    val content by produceState<Pair<Bitmap, FaceCrop>?>(null, image, face, paused) {
        val bitmap = try { context.fetchImage(image, 1536, offline = paused) } catch (_: IOException) { null }
        if (bitmap == null) {
            failed = true
            return@produceState
        }
        val suggestion = withContext(Dispatchers.Default) { bitmap.suggestFaces() }
        val initial = if (face == Face.FRONT) suggestion?.front ?: FaceCrop.full
        else suggestion?.spine ?: run {
            val x = if (image.type == ImageType.WRAP) .50f else .25f
            FaceCrop(listOf(x-.04f,.05f, x+.04f,.05f, x+.04f,.95f, x-.04f,.95f))
        }
        value = bitmap to initial
    }
    val result = content
    if (result == null) Page {
        PageHeader(stringResource(R.string.art_crop), back)
        if (failed) Hint(stringResource(R.string.art_legacy_error)) else LinearProgressIndicator(Modifier.fillMaxWidth())
    } else CropEditor(result.first, face, result.second, book.title, back) { _, _, bounds -> accept(bounds) }
}
