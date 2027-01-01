package br.com.readingmax.data

import br.com.readingmax.domain.Book
import br.com.readingmax.data.artwork.BAU
import br.com.readingmax.data.artwork.CatalogHttp
import br.com.readingmax.data.artwork.bauHits
import br.com.readingmax.domain.Format
import br.com.readingmax.domain.catalogCoverPattern
import br.com.readingmax.domain.normalizeIsbn
import br.com.readingmax.domain.searchKey
import kotlinx.serialization.Serializable
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject

@Serializable
data class CatalogHit(val book: Book, val work: String? = null, val edition: String? = null)

internal fun JSONArray?.objects(): List<JSONObject> =
    (0 until (this?.length() ?: 0)).mapNotNull { this?.optJSONObject(it) }

private fun JSONArray?.strings(): List<String> =
    (0 until (this?.length() ?: 0)).mapNotNull { (this?.opt(it) as? String)?.trim()?.takeIf(String::isNotBlank) }

internal fun JSONObject.text(key: String) = (opt(key) as? String).orEmpty().trim().take(500)
private fun JSONObject.values(key: String) = optJSONArray(key).strings()
private fun yearOf(raw: String) = Regex("\\b[12][0-9]{3}\\b").find(raw)?.value?.toIntOrNull()
private fun Int.extent() = takeIf { it in 1..1_000_000 }
private val workId = Regex("/works/OL[0-9]+W")
private val editionId = Regex("/books/OL[0-9]+M")
private fun cover(id: Int): String =
    if (id > 0) "https://covers.openlibrary.org/b/id/$id-L.jpg?default=false" else ""

private fun List<String>.creditLine() =
    filter(String::isNotBlank).distinct().joinToString(", ").take(500).ifEmpty { null }

// Only explicit roles can reclassify a name from the work's author list.
private fun Book.withCredits(record: JSONObject?, authors: List<String>): Book {
    val credits = record?.optJSONArray("contributors").objects()
    if (credits.isEmpty()) return this
    fun names(vararg roles: String) = credits.filter { it.text("role").searchKey() in roles }
        .map { it.text("name") }.filter { it.isNotBlank() }.distinct()
    val translators = names("translator", "tradutor", "tradutora", "traducao")
    val illustrators = names("illustrator", "ilustrador", "ilustradora", "ilustracao")
    val explicitAuthors = names("author", "autor", "autora")
    val secondary = (translators + illustrators).toSet() - explicitAuthors.toSet()
    val primary = (authors + explicitAuthors).filterNot { it in secondary }
    val known = primary.toSet() + secondary
    return copy(
        author = primary.creditLine().orEmpty(),
        translator = translators.creditLine(),
        illustrator = illustrators.creditLine(),
        otherCredits = credits.map { it.text("name") }.filterNot { it in known }.creditLine(),
    )
}

internal fun searchHits(json: JSONObject, requestedIsbn: String?): List<CatalogHit> =
    json.optJSONArray("docs").objects().mapNotNull { work ->
        val edition = work.optJSONObject("editions")?.optJSONArray("docs").objects().firstOrNull { item ->
            requestedIsbn == null || item.values("isbn").any { normalizeIsbn(it) == requestedIsbn }
        }
        if (requestedIsbn != null && edition == null) return@mapNotNull null
        val title = edition?.text("title").orEmpty().ifBlank { work.text("title") }
        if (title.isBlank()) return@mapNotNull null
        val info = Book(
            title = title,
            author = work.values("author_name").joinToString(", ").take(500),
            isbn = requestedIsbn ?: edition?.values("isbn")?.firstNotNullOfOrNull(::normalizeIsbn).orEmpty(),
            publisher = edition?.values("publisher")?.firstOrNull().orEmpty().take(500),
            year = yearOf(edition?.values("publish_date")?.firstOrNull().orEmpty()),
            language = edition?.values("language")?.firstOrNull().orEmpty().take(50),
            length = edition?.optInt("number_of_pages")?.extent(),
            coverUrl = cover(edition?.optInt("cover_i") ?: 0),
            source = "Open Library",
        )
        CatalogHit(info.withCredits(edition, work.values("author_name")), work.text("key").takeIf(workId::matches),
            edition?.text("key")?.takeIf(editionId::matches))
    }

internal fun editions(json: JSONObject, author: String): List<CatalogHit> =
    json.optJSONArray("entries").objects().mapNotNull { item ->
        val title = item.text("title")
        if (title.isBlank()) return@mapNotNull null
        val isbn = (item.values("isbn_13") + item.values("isbn_10")).firstNotNullOfOrNull(::normalizeIsbn)
        val language = item.optJSONArray("languages").objects().firstOrNull()?.text("key")?.substringAfterLast("/")
        CatalogHit(Book(
            title = title, author = author, isbn = isbn.orEmpty(), language = language.orEmpty(),
            publisher = item.values("publishers").firstOrNull().orEmpty().take(500),
            year = yearOf(item.text("publish_date")), length = item.optInt("number_of_pages").extent(),
            coverUrl = item.optJSONArray("covers")?.let { ids ->
                (0 until ids.length()).firstNotNullOfOrNull { i -> cover(ids.optInt(i)).ifBlank { null } }
            }.orEmpty(),
            source = "Open Library",
        ).withCredits(item, author.split(", ")))
    }.sortedByDescending { it.book.language == "por" }

internal fun brazilianHit(json: JSONObject, isbn: String): CatalogHit? {
    if (normalizeIsbn(json.text("isbn")) != isbn || json.text("title").isBlank()) return null
    return CatalogHit(Book(
        title = json.text("title"), author = json.values("authors").joinToString(", ").take(500),
        isbn = isbn, publisher = json.text("publisher"), length = json.optInt("page_count").extent(),
        year = json.optInt("year").takeIf { it in 1..9999 },
        coverUrl = json.text("cover_url").takeIf { catalogCoverPattern.matches(it) && "-L.jpg" in it }.orEmpty(),
        source = "BrasilAPI",
    ).withPublisherCredits())
}

class Catalog(
    private val http: OkHttpClient = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).followRedirects(false).build(),
) {
    private val lock = Mutex()
    private val recent = LinkedHashMap<String, Pair<Long, List<CatalogHit>>>()

    suspend fun search(text: String): List<CatalogHit> {
        val query = text.trim()
        var unavailable = false
        val first = try { primarySearch(query) } catch (_: IOException) {
            unavailable = true
            emptyList()
        }
        val isbn = normalizeIsbn(query)
        if (isbn != null && first.isNotEmpty()) return first
        val regional = try { regional(query, isbn, null) } catch (failure: IOException) {
            if (first.isEmpty()) throw failure
            emptyList()
        }
        if (unavailable && regional.isEmpty()) throw IOException("Catalog unavailable")
        val known = first.map { it.book.isbn }.toSet()
        return first + regional.filterNot { it.book.isbn in known }
    }

    private suspend fun primarySearch(query: String): List<CatalogHit> {
        require(query.length in 1..200)
        val isbn = normalizeIsbn(query)
        val verified = publisherMatches(query)
        if (isbn != null && verified.isNotEmpty()) return verified
        val url = "https://openlibrary.org/search.json".toHttpUrl().newBuilder()
            .addQueryParameter("q", if (isbn == null) query else "isbn:$isbn")
            .addQueryParameter("lang", "pt").addQueryParameter("limit", "12")
            .addQueryParameter("fields", "key,title,author_name,cover_i,editions,editions.key,editions.title," +
                "editions.isbn,editions.cover_i,editions.publisher,editions.language,editions.number_of_pages,editions.publish_date")
            .build()
        return cached(url.toString()) {
            val hits = try {
                searchHits(fetch(url), isbn)
            } catch (e: IOException) {
                if (isbn == null && verified.isEmpty()) throw e
                emptyList()
            }
            if (isbn == null || hits.isNotEmpty()) verified + hits.filterNot { item -> verified.any { it.book.isbn == item.book.isbn } }
            else listOfNotNull(brazilianHit(fetch("https://brasilapi.com.br/api/isbn/v1/$isbn".toHttpUrl()), isbn))
        }
    }

    // Called only after the reader explicitly submits the search field. Additional
    // private metadata is used to order the results on the device.
    suspend fun identify(original: Book, text: String): List<CatalogHit> {
        val query = text.trim()
        require(query.length in 1..200)
        val isbn = normalizeIsbn(query)
        val verified = publisherMatches(query).filter { it.book.format == original.format }
        if (isbn != null && verified.isNotEmpty()) return verified
        var unavailable = false
        val regional = try {
            regional(query, isbn, original.format)
        } catch (_: IOException) { unavailable = true; emptyList() }
        val other = if (original.format != Format.PRINT || (isbn != null && regional.isNotEmpty())) emptyList()
            else try { primarySearch(query) } catch (e: IOException) {
                if (regional.isEmpty() && verified.isEmpty()) throw e
                emptyList()
            }
        fun matches(a: String, b: String) = a.isNotBlank() && a.searchKey() == b.searchKey()
        val results = (verified + regional + other).filter { it.book.isbn.isNotBlank() }
            .distinctBy { it.book.isbn }.sortedByDescending { (candidate) ->
                listOf(matches(original.title, candidate.title), matches(original.author, candidate.author),
                    matches(original.publisher, candidate.publisher), matches(original.language, candidate.language),
                    original.year != null && original.year == candidate.year).count { it }
            }
        if (unavailable && results.isEmpty()) throw IOException("No edition service available")
        return results
    }

    private suspend fun regional(query: String, isbn: String?, format: Format?): List<CatalogHit> {
        val url = if (isbn == null) "$BAU/works/editions".toHttpUrl().newBuilder()
            .addQueryParameter("q", query).addQueryParameter("size", "8").build()
        else "$BAU/editions?isbn=$isbn".toHttpUrl()
        return cached("$url|$format") {
            val response = try { fetch(url) } catch (pending: RetryAt) {
                // A fresh text query can return SearchPending while its index
                // is built. Wait once, but don't hold the screen for a long quota.
                val remaining = pending.epochMs - System.currentTimeMillis()
                if (isbn != null || remaining > 5_000L) throw pending
                delay(remaining.coerceAtLeast(0L) + 25L)
                fetch(url)
            }
            val nested = if (isbn == null) response else JSONObject().put("results",
                JSONArray().put(JSONObject().put("editions", response.optJSONArray("results"))))
            bauHits(nested, format).filter { isbn == null || it.book.isbn == isbn }
        }
    }

    // Search often omits page counts and credits. Only request the selected record.
    suspend fun complete(hit: CatalogHit): Book {
        val id = hit.edition?.takeIf(editionId::matches) ?: return hit.book
        val url = "https://openlibrary.org$id.json".toHttpUrl()
        val original = hit.book
        val details = cached(url.toString() + "|" + original.author) {
            val record = fetch(url)
            if (record.text("key") != id) emptyList()
            else editions(JSONObject().put("entries", JSONArray().put(record)), original.author)
        }.firstOrNull()?.book ?: return original
        if (original.isbn.isNotBlank() && details.isbn.isNotBlank() && original.isbn != details.isbn) return original
        // Display names may be in "surname, given name" order. Merge complete lines.
        val translator = listOfNotNull(original.translator, details.translator).creditLine()
        val illustrator = listOfNotNull(original.illustrator, details.illustrator).creditLine()
        val classified = listOfNotNull(details.author, translator, illustrator)
        return original.copy(
            length = original.length ?: details.length,
            isbn = original.isbn.ifBlank { details.isbn },
            coverUrl = original.coverUrl.ifBlank { details.coverUrl },
            publisher = original.publisher.ifBlank { details.publisher },
            year = original.year ?: details.year,
            language = original.language.ifBlank { details.language },
            author = details.author,
            translator = translator,
            illustrator = illustrator,
            otherCredits = listOfNotNull(original.otherCredits, details.otherCredits)
                .filterNot { it in classified }.creditLine(),
        )
    }

    suspend fun otherEditions(hit: CatalogHit): List<CatalogHit> {
        val work = requireNotNull(hit.work)
        require(workId.matches(work))
        val url = "https://openlibrary.org$work/editions.json?limit=50".toHttpUrl()
        return cached(url.toString()) { editions(fetch(url), hit.book.author) }
    }

    private suspend fun cached(key: String, load: suspend () -> List<CatalogHit>) = withContext(Dispatchers.IO) {
        lock.withLock {
            val previous = recent[key]
            if (previous != null && System.currentTimeMillis() - previous.first in 0..600_000L) previous.second
            else load().also { result ->
                if (recent.size >= 20) recent.remove(recent.keys.first())
                recent[key] = System.currentTimeMillis() to result
            }
        }
    }

    private suspend fun fetch(url: HttpUrl) = CatalogHttp.json(url, http = http)
}
