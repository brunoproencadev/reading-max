package br.com.readingmax.data.artwork

import br.com.readingmax.data.*
import br.com.readingmax.domain.*
import okhttp3.HttpUrl.Companion.toHttpUrl

private suspend fun bau(book: Book): ImageSet {
    val isbn = book.isbn
    val summary = CatalogHttp.json("$BAU/editions?isbn=$isbn".toHttpUrl())
        .optJSONArray("results").objects().singleOrNull { normalizeIsbn(it.text("isbn")) == isbn }
        ?: return ImageSet()
    val id = summary.text("id").takeIf(bauId::matches) ?: return ImageSet()
    val details = CatalogHttp.json("$BAU/editions/$id".toHttpUrl())
    if (details.text("id") != id) return ImageSet()
    return parseBau(details, isbn, book.format)
}

private suspend fun harper(book: Book): ImageSet {
    val isbn = book.isbn
    if (isbn in publisherEditions || book.format != Format.PRINT ||
        !book.publisher.searchKey().replace(" ", "").contains("harpercollins")) return ImageSet()
    val host = "https://harpercollins.com.br"
    val search = "$host/search/suggest.json".toHttpUrl().newBuilder()
        .addQueryParameter("q", isbn).addQueryParameter("resources[type]", "product").build()
    val item = CatalogHttp.json(search).optJSONObject("resources")?.optJSONObject("results")
        ?.optJSONArray("products").objects().firstOrNull() ?: return ImageSet()
    val slug = item.text("handle").takeIf { it.matches(Regex("[a-z0-9-]{1,250}")) } ?: return ImageSet()
    val link = "$host/products/$slug"
    val record = CatalogHttp.json("$link.js".toHttpUrl())
    if (record.optJSONArray("variants").objects().none {
        normalizeIsbn(it.text("sku")) == isbn && normalizeIsbn(it.text("barcode")) == isbn
    }) return ImageSet()
    val image = record.text("featured_image").removePrefix("https:")
    if (!image.matches(Regex("//cdn\\.shopify\\.com/s/files/1/0529/5125/3158/(files|products)/$isbn" +
            "([_-][0-9a-f-]+)?\\.(jpg|png|webp)(\\?v=[0-9]+)?"))) return ImageSet()
    return ImageSet(listOf(EditionImage(isbn, ImageType.FRONT, CoverOrigin.PUBLISHER, "https:$image", link)))
}

private suspend fun openEdition(book: Book): ImageSet {
    if (book.format != Format.PRINT) return ImageSet()
    val isbn = book.isbn
    val url = "https://openlibrary.org/isbn/$isbn.json".toHttpUrl()
    val record = CatalogHttp.json(url)
    val exact = listOf("isbn_13", "isbn_10").any { key ->
        val ids = record.optJSONArray(key) ?: return@any false
        (0 until ids.length()).any { normalizeIsbn(ids.optString(it)) == isbn }
    }
    val ids = record.optJSONArray("covers")
    val cover = (0 until (ids?.length() ?: 0)).firstNotNullOfOrNull { ids?.optInt(it)?.takeIf { id -> id > 0 } }
    if (!exact || cover == null) return ImageSet()
    return ImageSet(listOf(EditionImage(isbn, ImageType.FRONT, CoverOrigin.EDITION,
        "https://covers.openlibrary.org/b/id/$cover-L.jpg?default=false", "https://openlibrary.org/isbn/$isbn")))
}

// Typed sources can disagree. Compare those first, then try mirrors in order only
// if no direct front survived. Never send the book's title, notes or local photos.
internal fun primarySources() = listOf(
    ArtworkProvider { book ->
        ImageSet(book.coverCandidates().filter { it.origin != CoverOrigin.ISBN }.map { it.asImage(book.isbn) })
    },
    ArtworkProvider(::harper),
    ArtworkProvider(::bau),
)

internal fun fallbackSources(googleKey: String?) = buildList {
    add(ArtworkProvider(::openEdition))
    add(ArtworkProvider { book ->
        val isbn = book.isbn
        val record = CatalogHttp.json("$BRAZIL/$isbn".toHttpUrl())
        ImageSet(brazilianImages(record, isbn).map { it.copy(review = book.format != Format.PRINT) })
    })
    add(ArtworkProvider { book ->
        ImageSet(book.coverCandidates().filter { it.origin == CoverOrigin.ISBN }
            .map { it.asImage(book.isbn).copy(review = book.format != Format.PRINT) })
    })
    if (!googleKey.isNullOrBlank()) add(ArtworkProvider { book ->
        val url = "https://www.googleapis.com/books/v1/volumes".toHttpUrl().newBuilder()
            .addQueryParameter("q", "isbn:${book.isbn}").addQueryParameter("maxResults", "5")
            .addQueryParameter("fields", "items(id,volumeInfo(industryIdentifiers,imageLinks))").build()
        ImageSet(googleImages(CatalogHttp.json(url, googleKey), book.isbn))
    })
}
