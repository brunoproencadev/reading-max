package br.com.readingmax.data

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.core.graphics.drawable.toBitmap
import br.com.readingmax.domain.Book
import br.com.readingmax.domain.catalogCoverPattern
import br.com.readingmax.domain.normalizeIsbn
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class CoverOrigin { PHOTO, PUBLISHER, EDITION, ISBN }

data class Artwork(val front: Bitmap? = null, val spine: Bitmap? = null, val origin: CoverOrigin? = null)
internal data class CoverCandidate(val origin: CoverOrigin, val url: String)

// The 0.1.0 importer could save a work's generic cover as an edition's -M image.
internal val Book.hasUnconfirmedCover get() = catalogCoverPattern.matches(coverUrl) && "-M.jpg" in coverUrl

internal fun Book.coverCandidates() = buildList {
    publisherEditions[isbn]?.let { add(CoverCandidate(CoverOrigin.PUBLISHER, it.cover)) }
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

private suspend fun Context.loadRemote(candidate: CoverCandidate, edge: Int, offline: Boolean): Bitmap? {
    val builder = ImageRequest.Builder(this).data(candidate.url).allowHardware(false)
        .addHeader("User-Agent", "ReadingMax/0.2 (https://github.com/brunoproencadev/reading-max)")
        .size(edge, edge).scale(Scale.FIT)
    suspend fun request(policy: CachePolicy) =
        imageLoader.execute(builder.networkCachePolicy(policy).build()).drawable?.toBitmap()
            ?.takeIf { it.width >= 16 && it.height >= 32 }
    if (offline) return request(CachePolicy.DISABLED)
    if (candidate.origin == CoverOrigin.ISBN) {
        request(CachePolicy.DISABLED)?.let { return it }
        if (!isbnWindow.reserve(SystemClock.elapsedRealtime())) return null
    }
    return request(CachePolicy.ENABLED)
}

internal suspend fun Context.legacyCover(book: Book): Bitmap? {
    if (!book.hasUnconfirmedCover) return null
    return loadRemote(CoverCandidate(CoverOrigin.EDITION, book.coverUrl), 720, false)
}

internal suspend fun Context.loadArtwork(
    book: Book,
    edge: Int,
    offline: Boolean = false,
    includeSpine: Boolean = true,
): Artwork = withContext(Dispatchers.IO) {
    require(edge in 1..2048)
    val files = PhotoFiles(this@loadArtwork)
    val spine = if (includeSpine) files.read(book.spinePhoto, edge) else null
    val front = files.read(book.frontPhoto, edge)
    if (front != null) return@withContext Artwork(front, spine, CoverOrigin.PHOTO)
    for (candidate in book.coverCandidates()) {
        val bitmap = loadRemote(candidate, edge, offline)
        if (bitmap != null) return@withContext Artwork(bitmap, spine, candidate.origin)
    }
    Artwork(spine = spine)
}
