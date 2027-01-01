package br.com.readingmax.data.artwork

import android.graphics.BitmapFactory
import br.com.readingmax.data.RetryAt
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.*
import org.json.JSONException
import org.json.JSONObject

internal const val USER_AGENT = "ReadingMax/0.3 (https://github.com/brunoproencadev/reading-max)"
private const val MAX_IMAGE = 8L * 1024 * 1024
private val archive = Regex("""(?:ia\d+(?:\.[a-z]+)?\.)?archive\.org""")
private val imageHosts = setOf("covers.openlibrary.org", "harpercollins.com.br", "cdn.shopify.com",
    "public.kafka.com.br", "books.google.com", "books.googleusercontent.com")

internal fun allowedRedirect(from: HttpUrl, location: String): Boolean {
    val target = from.resolve(location) ?: return false
    if (!target.secure()) return false
    if (from.host == target.host) return target.host in imageHosts || archive.matches(target.host)
    return when (from.host) {
        "covers.openlibrary.org" -> archive.matches(target.host)
        "harpercollins.com.br" -> target.host == "cdn.shopify.com"
        "books.google.com" -> target.host == "books.googleusercontent.com"
        else -> archive.matches(from.host) && archive.matches(target.host)
    }
}

internal fun retryTime(header: String?, now: Long): Long {
    val seconds = header?.trim()?.toLongOrNull()
    if (seconds != null && seconds in 0..(Long.MAX_VALUE - now) / 1000) return now + seconds.coerceAtLeast(1) * 1000L
    val date = header?.let {
        runCatching { ZonedDateTime.parse(it, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
    }
    return date?.takeIf { it > now } ?: now + 60_000L
}

private val blockedUntil = ConcurrentHashMap<String, Long>()
private fun checkAvailable(host: String) {
    blockedUntil[host]?.let { if (System.currentTimeMillis() < it) throw RetryAt(it) }
}

private fun Response.checkRate() {
    val host = request.url.host
    if (code == 429 || code == 503 || (code == 403 && host == "covers.openlibrary.org")) {
        val now = System.currentTimeMillis()
        val until = if (code == 403) now + 300_000L else retryTime(header("Retry-After"), now)
        blockedUntil.merge(host, until, ::maxOf)
        throw RetryAt(until)
    }
}

internal class InvalidImage : IOException("Invalid edition artwork")

// Validate each redirect before OkHttp follows it. Bound both the encoded file and
// its dimensions before Coil allocates an image, including chunked responses.
internal fun artworkClient(): OkHttpClient = OkHttpClient.Builder()
    .callTimeout(18, TimeUnit.SECONDS).retryOnConnectionFailure(false)
    .addInterceptor { chain ->
        val url = chain.request().url
        if (!url.secure() || url.host !in imageHosts) throw InvalidImage()
        checkAvailable(url.host)
        chain.proceed(chain.request().newBuilder().header("Accept-Encoding", "identity").build())
    }
    .addNetworkInterceptor { chain ->
        val response = chain.proceed(chain.request())
        try {
            response.checkRate()
            if (response.isRedirect && !allowedRedirect(response.request.url, response.header("Location").orEmpty())) {
                throw InvalidImage()
            }
            if (response.isSuccessful) {
                val type = response.body?.contentType()?.let { "${it.type}/${it.subtype}" }
                if (type !in setOf("image/jpeg", "image/png", "image/webp") ||
                    (response.body?.contentLength() ?: -1L) > MAX_IMAGE) throw InvalidImage()
                val bytes = response.peekBody(MAX_IMAGE + 1).bytes()
                if (bytes.size > MAX_IMAGE) throw InvalidImage()
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                if (options.outWidth !in 12..8192 || options.outHeight !in 96..8192 ||
                    options.outWidth.toLong() * options.outHeight > 24_000_000L ||
                    options.outMimeType !in setOf("image/jpeg","image/png","image/webp")) throw InvalidImage()
            }
            response
        } catch (e: IOException) {
            response.close()
            throw e
        }
    }.build()

private class RequestWindow(private val interval: Long, private val hourly: Int = Int.MAX_VALUE) {
    private val calls = ArrayDeque<Long>()
    private val lock = Mutex()
    suspend fun acquire(host: String) = lock.withLock {
        checkAvailable(host)
        val now = System.currentTimeMillis()
        while (calls.isNotEmpty() && now - calls.first() >= 3600000) calls.removeFirst()
        if (calls.size >= hourly) throw RetryAt(calls.first() + 3600000)
        calls.lastOrNull()?.let { delay((it + interval - now).coerceIn(0L, interval)) }
        calls.addLast(System.currentTimeMillis())
    }
}

// /isbn/<ISBN>.json normally responds with a 302 to /books/<edition>.json.
// No other catalog endpoint should forward query parameters or credentials.
internal fun editionRedirect(from: HttpUrl, location: String): HttpUrl? {
    if (from.host != "openlibrary.org" || !from.encodedPath.matches(Regex("""/isbn/\d{13}\.json"""))) return null
    return from.resolve(location)?.takeIf {
        it.secure() && it.host == from.host && it.query == null &&
            it.encodedPath.matches(Regex("""/books/OL\d{1,16}M\.json"""))
    }
}

private class EditionLocation(val target: HttpUrl) : IOException()

internal object CatalogHttp {
    private val client = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).followRedirects(false).build()
    private val windows = mapOf(
        "meta.kafka.com.br" to RequestWindow(550, 490),
        "brasilapi.com.br" to RequestWindow(1050),
        "openlibrary.org" to RequestWindow(1050),
        "harpercollins.com.br" to RequestWindow(1100),
        "www.googleapis.com" to RequestWindow(1050),
    )

    suspend fun json(url: HttpUrl, key: String? = null, http: OkHttpClient = client): JSONObject {
        require(url.secure() && (key == null || url.host == "www.googleapis.com"))
        return try {
            load(url, key, http)
        } catch (location: EditionLocation) {
            load(location.target, null, http)
        }
    }

    private suspend fun load(url: HttpUrl, key: String?, http: OkHttpClient): JSONObject {
        windows.getValue(url.host).acquire(url.host)
        val request = Request.Builder().url(url).header("Accept", "application/json")
            .header("User-Agent", USER_AGENT).apply {
                if (key != null) header("X-Goog-Api-Key", key)
            }.build()
        return suspendCancellableCoroutine { continuation ->
            val call = http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resumeWith(Result.failure(e))
                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            it.checkRate()
                            if (it.code == 404) return@use JSONObject()
                            if (it.isRedirect) {
                                val next = editionRedirect(url, it.header("Location").orEmpty())
                                if (next != null) throw EditionLocation(next)
                            }
                            if (!it.isSuccessful) throw IOException("Catalog HTTP ${it.code}")
                            val body = it.body ?: throw IOException("Empty catalog response")
                            if (body.source().request(2_000_001L)) throw IOException("Catalog response too large")
                            try { JSONObject(body.string()) } catch (e: JSONException) { throw IOException(e) }
                        }
                    }
                    continuation.resumeWith(result)
                }
            })
        }
    }
}
