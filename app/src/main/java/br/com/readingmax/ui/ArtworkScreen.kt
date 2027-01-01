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
import br.com.readingmax.LibraryViewModel
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.Format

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
    model: LibraryViewModel,
    step: CaptureStep? = null,
) {
    var face by rememberSaveable(book.id) { mutableStateOf(step?.face ?: Face.FRONT) }
    val draft = photoDraft("artwork", clearOnExit = step != null)
    val next = {
        draft.clear()
        step?.next?.invoke()
        Unit
    }
    var removing by remember { mutableStateOf(false) }
    var galleryUrl by rememberSaveable(book.id, face) { mutableStateOf<String?>(null) }
    val entry = LocalArtworkQueue.current?.index?.get(book.id)?.firstOrNull { it.face == face }
    val gallery = entry?.selection?.options?.find { it.url == galleryUrl }
    if (gallery != null) {
        GalleryEditor(book, face, gallery, { galleryUrl = null }) { bounds ->
            model.selectArtwork(book, entry, gallery, bounds) {
                galleryUrl = null
                next()
            }
        }
        return
    }
    if (draft.waitForPhoto()) return
    val source = draft.source
    if (source != null) {
        PhotoCrop(source, face, draft::clear) { crop ->
            model.save(next) { setPhoto(book, crop.face, crop.image) }
        }
        return
    }
    val art = rememberArtwork(book, 960)
    if (removing) ConfirmDelete(stringResource(R.string.art_delete_title),
        stringResource(R.string.art_delete_hint), { removing = false }) {
        removing = false
        model.save { setPhoto(book, face, null) }
    }
    Page {
        val front = face == Face.FRONT
        val image = if (front) art?.front else art?.spine
        if (step == null) {
            val printed = book.format == Format.PRINT
            PageHeader(stringResource(if (printed) R.string.artwork else R.string.front), back)
            if (printed) FaceChoice(face) { face = it }
        } else {
            val label = stringResource(if (front) R.string.front else R.string.spine)
            PageHeader(stringResource(R.string.images_step, label, step.number, step.total), back)
            Text(book.title, style = MaterialTheme.typography.headlineLarge)
            Hint(listOf(book.author, book.publisher, book.isbn).filter(String::isNotBlank).joinToString(" · "))
            if (image != null) {
                Hint(stringResource(R.string.images_resolved))
                Primary(R.string.images_next, onClick = next)
                return@Page
            }
        }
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
        if (entry != null && book.photo(face) == null) ImageReview(book, entry, { galleryUrl = it.url }) { choice ->
            model.selectArtwork(book, entry, choice, null, next)
        }
        if (front && book.hasUnconfirmedCover && book.frontPhoto == null) LegacyCover(book) { accepted ->
            model.save { resolveLegacyCover(book, accepted) }
        }
        Text(stringResource(if (front) R.string.art_front_hint else R.string.art_spine_hint))
        PhotoInput(draft::start)
        if (step != null) Secondary(R.string.images_skip, next)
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
