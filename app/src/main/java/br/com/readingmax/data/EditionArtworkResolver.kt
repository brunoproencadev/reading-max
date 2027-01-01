package br.com.readingmax.data

import android.graphics.Bitmap
import android.graphics.Color
import br.com.readingmax.ReadingApplication
import androidx.room.withTransaction
import br.com.readingmax.data.artwork.*
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.Format
import br.com.readingmax.domain.normalizeIsbn
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive

internal fun interface ArtworkProvider {
    suspend fun find(book: Book): ImageSet
}

internal class RetryAt(val epochMs: Long) : IOException()

internal fun ReadingApplication.editionResolver(googleKey: String? = null) =
    EditionArtworkResolver(database, primarySources(), { fetchImage(it, 1536) }, fallbackSources(googleKey), PhotoFiles(this))

private const val DAY = 86_400_000L
private const val RETRY = 60_000L

internal fun EditionArtworkRow.isDue(now: Long, force: Boolean): Boolean = when {
    selection.chosen -> false
    outcome == ImageOutcome.RETRY -> now >= checkAfter
    outcome == ImageOutcome.MISSING -> force || now >= checkAfter
    outcome == ImageOutcome.REVIEW -> force
    else -> false
}

private data class Match(val image: EditionImage, val signature: IntArray, val ratio: Float)

// Compare a grid of colours rather than file bytes. Publishers and libraries often
// resize or recompress the same cover. Never keep a batch of full-size bitmaps.
private fun Bitmap.signature(): IntArray = IntArray(6 * 9) { i ->
    getPixel((2 * (i % 6) + 1) * width / 12, (2 * (i / 6) + 1) * height / 18)
}

private fun distance(a: Int, b: Int) = abs(Color.red(a) - Color.red(b)) +
    abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))

private fun Match.sameArtwork(other: Match): Boolean =
    signature.indices.sumOf { distance(signature[it], other.signature[it]) } < 120 * signature.size

// The catalogue can license a jacket for display without permitting a Story.
// A separate permitted source must match both the exact ISBN and the artwork.
internal suspend fun Artwork.forStory(book: Book, fetch: suspend (EditionImage) -> Bitmap?): Artwork {
    val safe = if (spineImage?.exportable == false) copy(spine = null, spineImage = null, spineOrigin = null) else this
    val source = frontImage ?: return safe
    if (source.exportable) return safe
    val reference = front?.inspect(source)
    if (reference != null && source.isbn == book.isbn && book.format == Format.PRINT) {
        for (candidate in book.coverCandidates()) {
            if (candidate.url == source.url) continue
            val image = candidate.asImage(book.isbn)
            if (!image.exportable) continue
            val bitmap = try { fetch(image) } catch (_: IOException) { null } ?: continue
            val result = bitmap.inspect(image) ?: continue
            if (result.image.type == ImageType.FRONT && abs(reference.ratio - result.ratio) < .055f &&
                reference.sameArtwork(result)) {
                return safe.copy(front = bitmap, origin = candidate.origin, frontImage = image)
            }
        }
    }
    return safe.copy(front = null, origin = null, frontImage = null)
}

internal fun Bitmap.usableImage(): Boolean {
    if (width < 12 || height < 96) return false
    val grid = signature()
    return grid.count { Color.alpha(it) >= 64 } >= 12 && grid.any { distance(it, grid[0]) > 45 }
}

private fun Bitmap.inspect(image: EditionImage): Match? {
    if (!usableImage()) return null
    val ratio = width.toFloat() / height
    val verified = when (image.type) {
        ImageType.FRONT -> when {
            ratio in .38f..0.875f -> image
            ratio in .876f..2.8f -> {
                val frame = suggestFaces()
                val type = if (frame != null && frame.spine == null) ImageType.PADDED_FRONT else ImageType.PERSPECTIVE
                image.copy(type = type, review = true)
            }
            else -> return null
        }
        ImageType.SPINE -> if (ratio in .016f..0.37f) image else return null
        ImageType.PERSPECTIVE, ImageType.WRAP, ImageType.PADDED_FRONT -> image.copy(review = true)
    }
    return Match(verified, signature(), ratio)
}

internal class EditionArtworkResolver(
    private val db: ReadingDatabase,
    private val providers: List<ArtworkProvider>,
    private val fetch: suspend (EditionImage) -> Bitmap?,
    private val fallbacks: List<ArtworkProvider> = emptyList(),
    private val files: PhotoFiles? = null,
) {
    private val index = db.artwork()

    suspend fun fill(
        books: List<Book>, force: Boolean, load: suspend (Book) -> Artwork,
        progress: (Int, Int) -> Unit,
    ) {
        val now = System.currentTimeMillis()
        val pending = books.distinctBy { normalizeIsbn(it.isbn) ?: it.id }.filter { book ->
            val records = index.forBook(book.id)
            records.size < (if (book.format == Format.PRINT) 2 else 1) ||
                records.any { it.isDue(now, force) ||
                    (book.photo(it.face) != null && it.outcome != ImageOutcome.PRESENT) ||
                    (it.outcome == ImageOutcome.PRESENT && !it.selection.chosen &&
                        (force || (it.selection.selected == null && book.photo(it.face) == null))) }
        }
        progress(0, pending.size)
        for ((i, book) in pending.withIndex()) {
            currentCoroutineContext().ensureActive()
            resolve(book, load(book), force = force)
            progress(i + 1, pending.size)
        }
    }

    // Network and decoding always finish outside Room's write transaction.
    suspend fun resolve(book: Book, current: Artwork, now: Long = System.currentTimeMillis(), force: Boolean = false) {
        val initial = index.forBook(book.id)
        val previous = initial.associateBy { it.face }
        val faces = if (book.format == Format.PRINT) Face.entries else listOf(Face.FRONT)
        fun origin(face: Face) = if (face == Face.FRONT) current.origin else current.spineOrigin
        val pending = faces.filter { face ->
            val row = previous[face]
            when {
                row == null -> true
                origin(face) == CoverOrigin.PHOTO -> row.outcome != ImageOutcome.PRESENT
                else -> row.isDue(now, force) ||
                    (row.outcome == ImageOutcome.PRESENT && origin(face) == null && !row.selection.chosen)
            }
        }
        if (pending.isEmpty()) return
        val valid = normalizeIsbn(book.isbn) != null
        val wanted = pending.filter { valid && origin(it) != CoverOrigin.PHOTO }
        val found = mutableListOf<Match>()
        val tried = mutableSetOf<String>()
        fun cached(face: Face, image: EditionImage?, bitmap: Bitmap?) {
            if (face !in wanted || image == null || image.isbn != book.isbn) return
            val match = bitmap?.inspect(image) ?: return
            found.add(match)
            tried.add(image.url)
        }
        cached(Face.FRONT, current.frontImage, current.front)
        cached(Face.SPINE, current.spineImage, current.spine)
        val retries = mutableMapOf<Face, Long>()
        var ratio: Float? = null
        suspend fun <T> request(affected: List<Face>, call: suspend () -> T): T? = try {
            currentCoroutineContext().ensureActive()
            call()
        } catch (failure: IOException) {
            val after = (failure as? RetryAt)?.epochMs ?: now + RETRY
            affected.forEach { retries[it] = maxOf(retries[it] ?: 0L, after) }
            null
        }
        suspend fun lookup(provider: ArtworkProvider, affected: List<Face>) {
            val result = request(affected) { provider.find(book) } ?: return
            ratio = ratio ?: result.spineRatio
            for (image in result.images.take(10)) {
                if (image.isbn != book.isbn || !tried.add(image.url)) continue
                if (image.type == ImageType.SPINE && Face.SPINE !in wanted) continue
                if (image.type == ImageType.FRONT && Face.FRONT !in wanted && image.origin != CoverOrigin.BAU) continue
                val imageFaces = when (image.type) {
                    ImageType.FRONT -> listOf(Face.FRONT)
                    ImageType.SPINE -> listOf(Face.SPINE)
                    else -> affected
                }
                val raw = request(imageFaces) { fetch(image) } ?: continue
                val match = withContext(Dispatchers.Default) { raw.inspect(image) } ?: continue
                found.add(match)
            }
        }
        if (wanted.isNotEmpty()) {
            for (provider in providers) lookup(provider, wanted)
            if (Face.FRONT in wanted) for (provider in fallbacks) {
                if (found.any { it.image.type == ImageType.FRONT && !it.image.review }) break
                lookup(provider, listOf(Face.FRONT))
            }
        }
        val rows = pending.map { face ->
            val old = previous[face]
            val retry = retries[face] ?: 0L
            val expected = if (face == Face.FRONT) ImageType.FRONT else ImageType.SPINE
            val matches = found.filter { it.image.type == expected && !it.image.review }
            val best = matches.firstOrNull()
            val conflict = best != null && matches.any { !best.sameArtwork(it) }
            val options = found.map { it.image }.filter {
                it.type == ImageType.PERSPECTIVE || it.type == ImageType.WRAP ||
                    (it.type == ImageType.PADDED_FRONT && face == Face.FRONT) ||
                    (it.type == expected && (conflict || it.review))
            }
            val local = origin(face) == CoverOrigin.PHOTO
            val chosen = if (local || conflict) null else best
            val outcome = when {
                local || chosen != null -> ImageOutcome.PRESENT
                !valid -> ImageOutcome.IDENTIFY
                options.isNotEmpty() -> ImageOutcome.REVIEW
                retry > now -> ImageOutcome.RETRY
                else -> ImageOutcome.MISSING
            }
            val next = when (outcome) {
                ImageOutcome.MISSING -> now + DAY
                ImageOutcome.RETRY -> retry
                else -> 0L
            }
            EditionArtworkRow(book.id, book.isbn, face, outcome,
                if (old != null) old.firstOrigin else origin(face),
                ImageSelection(chosen?.image, if (outcome == ImageOutcome.REVIEW) options else emptyList()),
                next, chosen?.ratio ?: if (face == Face.SPINE) ratio ?: old?.ratio else null)
        }
        db.withTransaction {
            if (db.library().book(book.id)?.book == book && index.forBook(book.id) == initial) index.save(rows)
        }
    }

    suspend fun choose(book: Book, row: EditionArtworkRow, image: EditionImage, crop: FaceCrop? = null) {
        require(image.isbn == book.isbn && image in row.selection.options)
        require(row.bookId == book.id && image.offline)
        val type = if (row.face == Face.FRONT) ImageType.FRONT else ImageType.SPINE
        val raw = fetch(image) ?: throw IOException("Unavailable image")
        val accepted = if (crop == null) {
            require(image.type == type)
            raw
        } else {
            require(image.type in setOf(ImageType.WRAP, ImageType.PERSPECTIVE) ||
                (image.type == ImageType.PADDED_FRONT && row.face == Face.FRONT))
            require(crop.validFor(raw, row.face))
            withContext(Dispatchers.Default) { requireNotNull(crop.render(raw)) }
        }
        val selected = image.copy(type = type, crop = crop)
        val check = requireNotNull(accepted.inspect(selected))
        require(check.image.type == type)
        suspend fun commit(id: String?) {
            if (db.library().book(book.id)?.book != book || row !in index.forBook(book.id)) {
                throw LibraryConflict(Issue.OUTDATED)
            }
            index.save(listOf(row.copy(outcome = ImageOutcome.PRESENT,
                selection = ImageSelection(selected, chosen = true, approvedId = id), checkAfter = 0, ratio = check.ratio)))
        }
        if (files == null) db.withTransaction { commit(null) }
        else LibraryRepository(db, files).changePhotos(BookPhoto(row.face, accepted)) { id ->
            commit(id)
            listOfNotNull(row.selection.approvedId)
        }
    }
}
