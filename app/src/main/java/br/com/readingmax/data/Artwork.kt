package br.com.readingmax.data

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import br.com.readingmax.ReadingApplication
import br.com.readingmax.data.artwork.*
import coil.network.HttpException
import coil.request.ErrorResult
import java.io.IOException
import androidx.core.graphics.drawable.toBitmap
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.catalogCoverPattern
import br.com.readingmax.domain.normalizeIsbn
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

enum class CoverOrigin { PHOTO, PUBLISHER, EDITION, ISBN, BAU, BRASIL, GOOGLE }

data class Artwork(
    val front: Bitmap? = null,
    val spine: Bitmap? = null,
    val origin: CoverOrigin? = null,
    val spineOrigin: CoverOrigin? = if (spine == null) null else CoverOrigin.PHOTO,
    val frontImage: EditionImage? = null,
    val spineImage: EditionImage? = null,
)
internal data class CoverCandidate(val origin: CoverOrigin, val url: String)

// The 0.1.0 importer could save a work's generic cover as an edition's -M image.
internal val Book.hasUnconfirmedCover get() = catalogCoverPattern.matches(coverUrl) && "-M.jpg" in coverUrl

internal fun Book.coverCandidates() = buildList {
    val publisher = publisherEditions[normalizeIsbn(isbn)]
    if (publisher != null && publisher.book.format != format) return@buildList
    publisher?.let { add(CoverCandidate(CoverOrigin.PUBLISHER, it.cover)) }
    if (catalogCoverPattern.matches(coverUrl) && !hasUnconfirmedCover) {
        add(CoverCandidate(CoverOrigin.EDITION, coverUrl))
    }
    normalizeIsbn(isbn)?.let {
        add(CoverCandidate(CoverOrigin.ISBN, "https://covers.openlibrary.org/b/isbn/$it-L.jpg?default=false"))
    }
}

// ISBN queries share a 100/5 min IP allowance. Leave headroom and always try the cache first.
internal class IsbnWindow {
    private val requests = ArrayDeque<Long>()

    @Synchronized fun reserve(now: Long): Boolean {
        while (requests.isNotEmpty() && now - requests.first() >= 300_000L) requests.removeFirst()
        if (requests.size >= 90) return false
        requests.addLast(now)
        return true
    }
}

private val isbnWindow = IsbnWindow()

private val downloads = Semaphore(2)

internal fun CoverCandidate.asImage(isbn: String) = EditionImage(isbn, ImageType.FRONT, origin, url,
    publisherEditions[isbn]?.page?.takeIf { origin == CoverOrigin.PUBLISHER }
        ?: "https://openlibrary.org/isbn/$isbn")

internal suspend fun Context.fetchImage(image: EditionImage, edge: Int, offline: Boolean = false): Bitmap? {
    if (!image.offline && offline) return null
    image.crop?.let { crop ->
        val original = fetchImage(image.copy(crop = null), 1536, offline) ?: return null
        return withContext(Dispatchers.Default) {
            val face = if (image.type == ImageType.SPINE) Face.SPINE else Face.FRONT
            if (crop.validFor(original, face)) crop.render(original, edge) else null
        }
    }
    // Inexact decoding keeps a 599 px source at its native resolution. Enlarging
    // it here would also make very small crops pass the legibility threshold.
    val decodeEdge = if (image.type == ImageType.SPINE) maxOf(edge, 768) else edge
    val builder = ImageRequest.Builder(this).data(image.url).allowHardware(false)
        .addHeader("User-Agent", USER_AGENT)
        .size(decodeEdge, decodeEdge).scale(Scale.FIT).precision(Precision.INEXACT)
    if (!image.offline) builder.diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED)
    suspend fun request(network: Boolean): Bitmap? {
        val policy = if (network) CachePolicy.ENABLED else CachePolicy.DISABLED
        val result = imageLoader.execute(builder.networkCachePolicy(policy).build())
        if (result is ErrorResult && network) {
            val error = result.throwable
            when {
                error is InvalidImage -> return null
                error is HttpException && error.response.code in setOf(404, 410) -> return null
                error is IOException -> throw error
                else -> throw IOException(error)
            }
        }
        val full = result.drawable?.toBitmap()?.takeIf { it.usableImage() } ?: return null
        val largest = maxOf(full.width, full.height)
        if (largest <= edge) return full
        return Bitmap.createScaledBitmap(full, (full.width * edge / largest).coerceAtLeast(1),
            (full.height * edge / largest).coerceAtLeast(1), true)
    }
    if (image.offline) request(false)?.let { return it }
    if (offline) return null
    return downloads.withPermit {
        if (image.offline) request(false)?.let { return@withPermit it }
        if (image.url.startsWith("https://covers.openlibrary.org/b/isbn/") &&
            !isbnWindow.reserve(SystemClock.elapsedRealtime())) throw RetryAt(System.currentTimeMillis() + 300_000)
        request(true)
    }
}

private suspend fun Context.loadRemote(image: EditionImage, edge: Int, offline: Boolean): Bitmap? = try {
    fetchImage(image, edge, offline)
} catch (_: IOException) { null }

internal suspend fun Context.legacyCover(book: Book): Bitmap? {
    if (!book.hasUnconfirmedCover) return null
    return loadRemote(CoverCandidate(CoverOrigin.EDITION, book.coverUrl).asImage(book.isbn), 720, false)
}

private val photoDecodes = Semaphore(2)

internal suspend fun Context.loadArtwork(
    book: Book,
    frontEdge: Int,
    offline: Boolean = false,
    spineEdge: Int? = frontEdge,
): Artwork = withContext(Dispatchers.IO) {
    require(frontEdge in 1..2048)
    val files = PhotoFiles(this@loadArtwork)
    suspend fun photo(id: String?, edge: Int): Bitmap? =
        if (id == null) null else photoDecodes.withPermit { files.read(id, edge) }

    val localSpine = spineEdge?.let { photo(book.spinePhoto, it) }
    val localFront = photo(book.frontPhoto, frontEdge)
    if (localFront != null && (spineEdge == null || localSpine != null || book.isbn.isBlank())) {
        return@withContext Artwork(localFront, localSpine, CoverOrigin.PHOTO)
    }
    val app = applicationContext as? ReadingApplication
    val rows = if (book.isbn.isBlank()) emptyMap() else app?.database?.artwork()?.forBook(book.id)
        .orEmpty().filter { it.isbn == book.isbn }.associateBy { it.face }
    val sideSource = rows[Face.SPINE]?.selection?.selected?.takeIf { localSpine == null && spineEdge != null }
    val spine = localSpine ?: sideSource?.let {
        val edge = requireNotNull(spineEdge)
        photo(rows[Face.SPINE]?.selection?.approvedId, edge) ?: loadRemote(it, edge, offline)
    }
    val art = Artwork(localFront, spine, localFront?.let { CoverOrigin.PHOTO },
        if (localSpine != null) CoverOrigin.PHOTO else spine?.let { sideSource?.origin }, spineImage = sideSource)
    if (localFront != null) return@withContext art
    val entry = rows[Face.FRONT]
    val source = entry?.selection?.selected
    if (source != null) photo(entry.selection.approvedId, frontEdge)?.let {
        return@withContext art.copy(front = it, origin = source.origin, frontImage = source)
    }
    // Never fall through to an unconfirmed alternative after a conflict or while
    // the reader's explicitly chosen image is unavailable.
    val candidates = when {
        source != null -> listOf(source)
        entry?.outcome in setOf(ImageOutcome.REVIEW, ImageOutcome.MISSING, ImageOutcome.RETRY) -> emptyList()
        else -> book.coverCandidates().map { it.asImage(book.isbn) }
    }
    for (candidate in candidates) {
        val bitmap = loadRemote(candidate, frontEdge, offline) ?: continue
        if (bitmap.width.toFloat() / bitmap.height !in .38f..0.875f) continue
        return@withContext art.copy(front = bitmap, origin = candidate.origin, frontImage = candidate)
    }
    art
}
