package br.com.readingmax.data.artwork

import br.com.readingmax.data.*
import br.com.readingmax.domain.*
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

internal const val BAU = "https://meta.kafka.com.br/v1"
internal const val BRAZIL = "https://brasilapi.com.br/api/isbn/v1"
internal val bauId = Regex("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}")
private val resourceName = Regex("[A-Za-z0-9_-]{1,130}\\.(?:jpe?g|png|webp)", RegexOption.IGNORE_CASE)
private val volumeId = Regex("[a-zA-Z0-9_-]{1,64}")

internal fun HttpUrl.secure() = isHttps && port == 443 && username.isEmpty() && password.isEmpty() &&
    fragment == null && toString().length <= 2048

private fun String.bauImage(isbn: String, edition: String? = null): Boolean {
    val url = toHttpUrlOrNull() ?: return false
    if (!url.secure() || url.host != "public.kafka.com.br" || url.query != null || '%' in this) return false
    val path = url.pathSegments
    if (!resourceName.matches(path.last())) return false
    return when (path.first()) {
        "covers" -> path.size == 2 && path.last().substringBefore('.') == isbn
        "assets" -> path.size == 3 && path[1] == isbn
        "editions" -> path.size == 3 && path[1] == edition && bauId.matches(path[1])
        else -> false
    }
}

private fun String.googleImage(id: String): Boolean {
    val url = toHttpUrlOrNull() ?: return false
    return url.secure() && url.host == "books.google.com" &&
        url.encodedPath in setOf("/books/content", "/books") &&
        url.queryParameterValues("id") == listOf(id) && url.queryParameter("img") == "1" &&
        url.queryParameterNames.all { it in setOf("id","printsec","img","zoom","source","edge","sig","w","h","pg","hl") }
}

internal fun brazilianImages(record: JSONObject, isbn: String): List<EditionImage> {
    if (normalizeIsbn(record.text("isbn")) != isbn) return emptyList()
    val url = record.text("cover_url")
    val eligible = url.bauImage(isbn) || (catalogCoverPattern.matches(url) && "-L.jpg" in url) ||
        url == "https://covers.openlibrary.org/b/isbn/$isbn-L.jpg?default=false"
    if (!eligible) return emptyList()
    return listOf(EditionImage(isbn, ImageType.FRONT, CoverOrigin.BRASIL, url, "$BRAZIL/$isbn"))
}

internal fun googleImages(response: JSONObject, isbn: String): List<EditionImage> =
    response.optJSONArray("items").objects().mapNotNull { item ->
        val id = item.text("id").takeIf(volumeId::matches) ?: return@mapNotNull null
        val volume = item.optJSONObject("volumeInfo") ?: return@mapNotNull null
        val identifiers = volume.optJSONArray("industryIdentifiers").objects()
        if (identifiers.none { it.text("type") in setOf("ISBN_10", "ISBN_13") &&
                normalizeIsbn(it.text("identifier")) == isbn }) return@mapNotNull null
        val links = volume.optJSONObject("imageLinks") ?: return@mapNotNull null
        val best = listOf("extraLarge", "large", "medium", "small", "thumbnail")
            .map { links.text(it).replaceFirst("http://books.google.com/", "https://books.google.com/") }
            .firstOrNull { it.googleImage(id) } ?: return@mapNotNull null
        EditionImage(isbn, ImageType.FRONT, CoverOrigin.GOOGLE, best, "https://books.google.com/books?id=$id",
            review = true)
    }.distinctBy { it.url }

private fun JSONObject.format(): Format? = when (text("product_form").firstOrNull()) {
    'B' -> Format.PRINT
    'E' -> Format.DIGITAL
    'A' -> Format.AUDIO
    else -> null
}

private fun JSONObject.bindingRatio(): Float? {
    val measures = optJSONArray("measures").objects()
    fun length(type: String): Float? {
        val item = measures.firstOrNull { it.text("measure_type") == type } ?: return null
        val value = item.text("measurement").toFloatOrNull() ?: return null
        return value * when (item.text("unit").lowercase()) {
            "mm" -> 1f
            "cm" -> 10f
            "in" -> 25.4f
            "m" -> 1000f
            else -> return null
        }
    }
    // Some records transpose height and width. Use the longer axis for upright books.
    val height = maxOf(length("01") ?: return null, length("02") ?: 0f)
    val depth = length("03") ?: return null
    return (depth / height).takeIf { height in 65f..650f && it in .008f..0.42f }
}

internal fun parseBau(record: JSONObject, isbn: String, format: Format): ImageSet {
    val edition = record.text("id")
    val kind = record.format()
    if (!bauId.matches(edition) || normalizeIsbn(record.text("isbn")) != isbn ||
        (kind != null && kind != format)) return ImageSet()
    val link = "$BAU/editions/$edition"
    val assets = record.optJSONArray("assets").objects()
    val images = assets.mapNotNull { asset ->
        val type = when (asset.text("kind")) {
            "01" -> ImageType.FRONT
            "56" -> ImageType.SPINE
            "29" -> ImageType.WRAP
            "03", "07" -> ImageType.PERSPECTIVE
            else -> return@mapNotNull null
        }
        if (type != ImageType.FRONT && format != Format.PRINT) return@mapNotNull null
        if (asset.text("mode") !in setOf("", "03")) return@mapNotNull null
        val audience = asset.optJSONArray("audiences")
        val codes = (0 until (audience?.length() ?: 0)).map { audience!!.optString(it) }
        if (codes.isNotEmpty() && codes.none { it == "00" || it == "03" }) return@mapNotNull null
        val url = asset.text("url").takeIf { it.bauImage(isbn, edition) } ?: return@mapNotNull null
        EditionImage(isbn, type, CoverOrigin.BAU, url, link, review = kind == null, social = "10" in codes)
    }
    // A gallery has no reliable order. Never promote the second image to a spine.
    val documented = assets.map { it.text("url") }.toSet()
    val gallery = record.optJSONArray("images").objects().mapNotNull { item ->
        val url = item.text("url")
        if (url in documented || !url.bauImage(isbn, edition)) return@mapNotNull null
        val alt = item.text("alt").searchKey()
        val front = alt.startsWith("capa de ") && alt.removePrefix("capa de ") == record.text("title").searchKey()
        EditionImage(isbn, if (front) ImageType.FRONT else ImageType.PERSPECTIVE,
            CoverOrigin.BAU, url, link, review = !front || kind == null)
    }
    return ImageSet((images + gallery).distinctBy { it.url }, record.bindingRatio())
}

internal fun bauHits(json: JSONObject, format: Format?): List<CatalogHit> =
    json.optJSONArray("results").objects().flatMap { result ->
        val work = result.optJSONObject("work")
        result.optJSONArray("editions").objects().mapNotNull { item ->
            val isbn = normalizeIsbn(item.text("isbn")) ?: return@mapNotNull null
            val title = item.text("title").ifBlank { return@mapNotNull null }
            val kind = item.format() ?: return@mapNotNull null
            if (format != null && kind != format) return@mapNotNull null
            val credits = work?.optJSONArray("credits").objects() + item.optJSONArray("credits").objects()
            fun people(role: String) = credits.filter { it.text("role") == role }
                .map { it.text("name") }.filter { it.isNotBlank() }.distinct().joinToString(", ").take(500)
            CatalogHit(Book(title = title, isbn = isbn, author = people("A01"),
                translator = people("B06").ifBlank { null }, illustrator = people("A12").ifBlank { null },
                year = item.optInt("year").takeIf { it in 1..9999 }, format = kind,
                publisher = item.optJSONObject("publisher")?.text("name").orEmpty(),
                language = item.text("language"), source = "BAU"))
        }
    }.distinctBy { it.book.isbn }.take(24)
