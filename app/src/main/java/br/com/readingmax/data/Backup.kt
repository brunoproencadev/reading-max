package br.com.readingmax.data

import br.com.readingmax.domain.*
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val MAX_BYTES = 8 * 1024 * 1024
private val codec = Json { encodeDefaults = true }
private val cover = Regex("https://covers\\.openlibrary\\.org/b/id/[1-9][0-9]{0,9}-M\\.jpg\\?default=false")

@Serializable
data class Backup(
    val version: Int,
    val plans: List<Plan>,
    val preferences: Preferences,
    val books: List<Book>,
    val readings: List<Reading>,
    val sessions: List<Session>,
    val entries: List<Entry>,
    val attempts: List<ReviewAttempt>,
) {
    fun validate(today: LocalDate) {
        require(version == 1 && plans.isNotEmpty())
        val day = today.toEpochDay()
        val ids = mutableSetOf<String>()
        fun unique(id: String) {
            require(id.length == 36 && UUID.fromString(id).toString() == id && ids.add(id))
        }
        plans.forEach {
            unique(it.id)
            require(it.since in 0L..day && it.baselineDay in 0L..day)
            require(it.name.length <= 60 && it.genres.length <= 1000 && it.objective.length <= 200)
            it.validate()
        }
        val isbn = mutableSetOf<String>()
        books.forEach {
            unique(it.id)
            it.validate()
            require(it.isbn.isEmpty() || isbn.add(it.isbn))
            require(it.coverUrl.isEmpty() || cover.matches(it.coverUrl))
            require(it.genre.length <= 500 && it.language.length <= 500 && it.publisher.length <= 500 && it.source.length <= 100)
        }
        val byBook = books.associateBy { it.id }
        preferences.shelf?.validate(byBook.keys)
        val byReading = readings.associateBy { it.id }
        require(byBook.keys == readings.map { it.bookId }.toSet())
        readings.forEach {
            unique(it.id)
            val book = byBook.getValue(it.bookId)
            require(it.initial in 0..(book.limit ?: 1_000_000))
            require((it.status == ReadingStatus.FINISHED) == (it.finishedOn != null))
            require(it.finishedOn == null || it.finishedOn in 0L..day)
            require(it.rating == null || it.rating in 1..5)
            require(it.review.length <= 10000)
        }
        sessions.forEach {
            unique(it.id)
            val reading = byReading.getValue(it.readingId)
            it.validate(byBook.getValue(reading.bookId).limit, today)
            require(reading.finishedOn == null || it.day <= reading.finishedOn)
        }
        entries.forEach {
            unique(it.id)
            it.validate(byBook.getValue(byReading.getValue(it.readingId).bookId), day)
        }
        val byCard = entries.associateBy { it.id }
        val last = mutableMapOf<String, ReviewAttempt>()
        attempts.asReversed().forEach {
            unique(it.id)
            require(it.day <= day)
            val expected = byCard.getValue(it.cardId).answer(last[it.cardId], it.result, it.day)
            require(it.level == expected.level && it.nextDay == expected.nextDay)
            last[it.cardId] = it
        }
    }

    fun encode(): ByteArray = codec.encodeToString(serializer(), this).encodeToByteArray()
        .also { require(it.size <= MAX_BYTES) }

    companion object {
        fun read(stream: InputStream, today: LocalDate): Backup {
            val result = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = stream.read(buffer)
                if (count == -1) break
                require(count > 0 && result.size() + count <= MAX_BYTES)
                result.write(buffer, 0, count)
            }
            return codec.decodeFromString(serializer(), result.toByteArray().decodeToString(throwOnInvalidSequence = true))
                .also { it.validate(today) }
        }
    }
}

fun Library.backup() = Backup(1, plans, preferences, books, readings, sessions, entries, attempts)
