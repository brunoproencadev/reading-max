package br.com.readingmax.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.LocalArtworkQueue
import br.com.readingmax.data.*
import br.com.readingmax.data.artwork.EditionImage
import br.com.readingmax.domain.Book

@Composable
internal fun rememberArtwork(book: Book, frontEdge: Int, spineEdge: Int? = frontEdge): Artwork? {
    val queue = LocalArtworkQueue.current
    val records = queue?.index?.get(book.id)
    val offline = queue != null && (queue.paused || (queue.contains(book) && book.isbn.isNotBlank() && records == null))
    return key(book.id, book.frontPhoto, book.spinePhoto, book.coverUrl, book.isbn, frontEdge, spineEdge, records, offline) {
        val context = LocalContext.current
        val art by produceState<Artwork?>(null) {
            val decoded = context.loadArtwork(book, frontEdge, offline, spineEdge)
            // Publish completed images together before the frame that redraws the shelf.
            withFrameNanos { value = decoded }
        }
        art
    }
}

@Composable
internal fun coverSourceText(art: Artwork?) = stringResource(when (art?.origin) {
    CoverOrigin.PHOTO -> R.string.art_photo
    CoverOrigin.PUBLISHER -> R.string.art_publisher
    CoverOrigin.ISBN -> R.string.art_isbn
    CoverOrigin.EDITION -> R.string.art_edition
    CoverOrigin.BAU -> R.string.art_bau
    CoverOrigin.BRASIL -> R.string.art_brasil
    CoverOrigin.GOOGLE -> R.string.art_google
    null -> if (art == null) R.string.art_loading else R.string.art_none
})

@Composable
internal fun CoverSource(art: Artwork?, modifier: Modifier = Modifier) {
    Hint(coverSourceText(art), modifier)
}

@Composable
internal fun ArtworkScreen(
    book: Book,
    back: () -> Unit,
    resolve: (Boolean) -> Unit,
    choose: (EditionArtworkRow, EditionImage, () -> Unit) -> Unit,
    change: (Face, Bitmap?, () -> Unit) -> Unit,
) {
    var face by rememberSaveable(book.id) { mutableStateOf(Face.FRONT) }
    val draft = photoDraft("artwork")
    var removing by remember { mutableStateOf(false) }
    if (draft.waitForPhoto()) return
    val source = draft.source
    if (source != null) {
        PhotoCrop(source, face, draft::clear) { crop ->
            change(crop.face, crop.image, draft::clear)
        }
        return
    }
    val art = rememberArtwork(book, 960)
    if (removing) ConfirmDelete(stringResource(R.string.art_delete_title),
        stringResource(R.string.art_delete_hint), { removing = false }) {
        removing = false
        change(face, null) {}
    }
    Page {
        PageHeader(stringResource(R.string.artwork), back)
        FaceChoice(face) { face = it }
        val front = face == Face.FRONT
        val image = if (front) art?.front else art?.spine
        when {
            image != null -> Image(image.asImageBitmap(), book.title, Modifier.fillMaxWidth().height(238.dp))
            art == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            !front -> Hint(stringResource(R.string.art_spine_none))
        }
        if (front) CoverSource(art)
        else if (image != null) Hint(stringResource(
            if (art?.spineOrigin == CoverOrigin.PHOTO) R.string.spine_photo else R.string.spine_original))
        val selected = if (front) art?.frontImage else art?.spineImage
        selected?.let { SourceLink(it) }
        val entry = LocalArtworkQueue.current?.index?.get(book.id)?.firstOrNull { it.face == face }
        if (entry != null && book.photo(face) == null) ImageReview(book, entry) { choice ->
            choose(entry, choice) {}
        }
        if (front && book.hasUnconfirmedCover && book.frontPhoto == null) LegacyCover(book, resolve)
        Text(stringResource(if (front) R.string.art_front_hint else R.string.art_spine_hint))
        PhotoInput(draft::start)
        Hint(stringResource(R.string.art_private))
        if (book.photo(face) != null) {
            TextButton(onClick = { removing = true }) {
                Text(stringResource(R.string.art_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ColumnScope.LegacyCover(book: Book, resolve: (Boolean) -> Unit) {
    val context = LocalContext.current
    var loaded by remember(book.coverUrl) { mutableStateOf(false) }
    val previous by produceState<Bitmap?>(null, book.coverUrl) {
        value = context.legacyCover(book)
        loaded = true
    }
    Hint(stringResource(R.string.art_pending))
    val image = previous
    if (image != null) {
        Image(image.asImageBitmap(), book.title, Modifier.height(180.dp).align(Alignment.CenterHorizontally))
        Secondary(R.string.art_legacy_yes) { resolve(true) }
    } else if (loaded) Hint(stringResource(R.string.art_legacy_error))
    else LinearProgressIndicator(Modifier.fillMaxWidth())
    TextButton(onClick = { resolve(false) }) { Text(stringResource(R.string.art_legacy_no)) }
    HorizontalDivider()
}
