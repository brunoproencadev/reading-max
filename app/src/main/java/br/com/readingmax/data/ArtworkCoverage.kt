package br.com.readingmax.data

import android.content.Context
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.Format

internal data class BookImages(
    val book: Book,
    val front: CoverOrigin?,
    val spine: Boolean,
    val records: List<EditionArtworkRow> = emptyList(),
    val side: CoverOrigin? = if (spine) CoverOrigin.PHOTO else null,
) {
    fun needs(face: Face) = when (face) {
        Face.FRONT -> front == null
        Face.SPINE -> book.format == Format.PRINT && !spine
    }

    val incomplete get() = needs(Face.FRONT) || needs(Face.SPINE)
    val needsEdition get() = book.isbn.isEmpty() && incomplete
}

internal class ArtworkCoverage(val entries: List<BookImages>) {
    private val printed = entries.filter { it.book.format == Format.PRINT }
    val printCount = printed.size
    val withoutFront = printed.count { it.needs(Face.FRONT) }
    val withoutSpine = printed.count { it.needs(Face.SPINE) }
    val both = printed.count { !it.incomplete }
    val missingDigital = entries.count { it.book.format != Format.PRINT && it.needs(Face.FRONT) }
    val pending = entries.filter { it.incomplete }
    private val sources = entries.flatMap { entry ->
        Face.entries.mapNotNull { face ->
            val origin = if (face == Face.FRONT) entry.front else entry.side.takeIf { entry.book.format == Format.PRINT }
            val chosen = entry.records.any { it.face == face && it.selection.chosen }
            origin?.let { it to (it == CoverOrigin.PHOTO || chosen) }
        }
    }
    val manual = sources.count { it.second }
    val automatic = sources.size - manual
    val bySource = sources.filterNot { it.second }.groupingBy { it.first }.eachCount()
}

// Count existing copies even when the shelf is filtered. A URL or a missing file
// cannot prove that we have usable artwork. Keep only the result of decoding.
internal suspend fun Context.artworkCoverage(books: List<Book>) = ArtworkCoverage(books.map { inspectImages(it) })

internal suspend fun Context.inspectImages(book: Book, records: List<EditionArtworkRow> = emptyList()): BookImages {
    val art = loadArtwork(book, 240, offline = true, spineEdge = 768.takeIf { book.format == Format.PRINT })
    return BookImages(book, art.origin.takeIf { art.front != null }, art.spine != null, records, art.spineOrigin)
}
