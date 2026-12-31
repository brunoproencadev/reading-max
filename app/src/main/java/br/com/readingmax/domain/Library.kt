package br.com.readingmax.domain

import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.Required

enum class Format { PRINT, DIGITAL, AUDIO }
enum class ReadingStatus { WISHLIST, READING, PAUSED, FINISHED, DROPPED }
enum class Shift { MORNING, AFTERNOON, EVENING }
enum class Appearance { SYSTEM, LIGHT, DARK }

fun newId(): String = UUID.randomUUID().toString()

@Serializable
data class Plan(
    @Required val id: String = newId(),
    val since: Long = LocalDate.now().toEpochDay(),
    val minutes: List<Int> = listOf(30, 30, 30, 30, 30, 0, 0),
    val shift: Shift = Shift.EVENING,
    val previousBooks: Int? = null,
    val baselineDay: Long = since,
    val genres: String = "",
    val objective: String = "",
    val formats: List<Format> = Format.entries.toList(),
    val name: String = "",
    val preferredBook: String? = null,
    val catchUp: List<Int> = List(7) { 0 },
) {
    fun minutesOn(day: LocalDate): Int {
        val offset = day.toEpochDay() - since
        val extra = if (offset in 0..6) catchUp[offset.toInt()] else 0
        return minutes[day.dayOfWeek.value - 1] + extra
    }

    fun validate() {
        require(minutes.size == 7 && minutes.all { it in 0..1440 })
        require(previousBooks == null || previousBooks in 0..9999)
        require(formats.isNotEmpty() && formats.distinct() == formats)
        require(catchUp.size == 7 && catchUp.all { it in 0..1440 })
        require((0L..6L).all { minutesOn(LocalDate.ofEpochDay(since + it)) <= 1440 })
    }
}

@Serializable
data class Preferences(
    val appearance: Appearance = Appearance.SYSTEM,
    val showWeek: Boolean = true,
    val showForecast: Boolean = true,
    val showNotes: Boolean = true,
    val bookFirst: Boolean = false,
    val shelf: ShelfSettings? = null,
)

@Serializable
data class Book(
    @Required val id: String = newId(),
    val title: String,
    val author: String = "",
    val format: Format = Format.PRINT,
    val length: Int? = null,
    val isbn: String = "",
    val publisher: String = "",
    val year: Int? = null,
    val language: String = "",
    val genre: String = "",
    val owned: Boolean = true,
    val coverUrl: String = "",
    val source: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    val translator: String? = null,
    val illustrator: String? = null,
    val otherCredits: String? = null,
    @kotlinx.serialization.Transient val frontPhoto: String? = null,
    @kotlinx.serialization.Transient val spinePhoto: String? = null,
) {
    val limit: Int? get() = if (format == Format.DIGITAL) 100 else length

    fun validate() {
        require(title.isNotBlank() && title.length <= 500 && author.length <= 500)
        require(listOfNotNull(translator, illustrator, otherCredits).all { it.length <= 500 })
        require(length == null || length in 1..1_000_000)
        require(year == null || year in 1..9999)
        require(isbn.isEmpty() || isbn == normalizeIsbn(isbn))
        require(coverUrl.isEmpty() || catalogCoverPattern.matches(coverUrl))
    }

    fun withoutPhotos() = copy(frontPhoto = null, spinePhoto = null)
}

internal val catalogCoverPattern = Regex("https://covers\\.openlibrary\\.org/b/id/[1-9][0-9]{0,9}-[ML]\\.jpg\\?default=false")

@Serializable
data class Reading(
    @Required val id: String = newId(),
    val bookId: String,
    val status: ReadingStatus,
    val initial: Int = 0,
    val startedAt: Long = System.currentTimeMillis(),
    val finishedOn: Long? = null,
    val rating: Int? = null,
    val review: String = "",
)

@Serializable
data class Session(
    @Required val id: String = newId(),
    val readingId: String,
    val day: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val start: Int,
    val end: Int,
    val seconds: Int,
    val note: String = "",
    val timed: Boolean = false,
) {
    val delta: Int get() = end - start

    fun validate(limit: Int?, today: LocalDate) {
        require(day in 0..today.toEpochDay())
        require(seconds in 1..86400)
        require(start in 0..(limit ?: 1_000_000) && end in 0..(limit ?: 1_000_000))
        require(note.length <= 10000)
    }
}

data class ClockSample(val uptime: Long, val boot: Int, val wall: Long)

data class Timer(
    val id: String = newId(),
    val readingId: String,
    val start: Int,
    val accumulatedMs: Long = 0,
    val resumedAt: Long?,
    val boot: Int,
    val wallAtResume: Long,
    val note: String = "",
) {
    val running: Boolean get() = resumedAt != null

    fun needsReview(now: ClockSample): Boolean {
        val resume = resumedAt ?: return false
        return now.boot != boot || now.uptime < resume ||
            (boot < 0 && kotlin.math.abs((now.wall - wallAtResume) - (now.uptime - resume)) > 60000)
    }

    fun elapsed(now: ClockSample): Long {
        val resume = resumedAt ?: return accumulatedMs
        return if (needsReview(now)) accumulatedMs else accumulatedMs + now.uptime - resume
    }

    fun paused(now: ClockSample) = copy(accumulatedMs = elapsed(now), resumedAt = null)

    fun resumed(now: ClockSample) = if (running) this else
        copy(resumedAt = now.uptime, boot = now.boot, wallAtResume = now.wall)

    fun checkpoint(now: ClockSample): Timer =
        if (!running || needsReview(now)) this else paused(now).resumed(now)
}

data class Volume(val book: Book, val reading: Reading, val sessions: List<Session>) {
    val position: Int get() = sessions.firstOrNull()?.end ?: reading.initial
    val remaining: Int? get() = book.limit?.let { (it - position).coerceAtLeast(0) }
    val fraction: Float? get() = book.limit?.let { (position.toFloat() / it).coerceIn(0f, 1f) }
    val lastActivity: Long get() = sessions.firstOrNull()?.createdAt ?: reading.startedAt
}

data class Library(
    val plans: List<Plan>,
    val preferences: Preferences,
    val books: List<Book>,
    val readings: List<Reading>,
    val sessions: List<Session>,
    val timer: Timer?,
    val entries: List<Entry> = emptyList(),
    val attempts: List<ReviewAttempt> = emptyList(),
) {
    val lastAnswers = attempts.distinctBy { it.cardId }.associateBy { it.cardId }
    val byBook = books.associateBy { it.id }
    val byReading = readings.associateBy { it.id }
    private val sessionsByReading = sessions.groupBy { it.readingId }
    val volumes = readings.distinctBy { it.bookId }.map { reading ->
        Volume(byBook.getValue(reading.bookId), reading, sessionsByReading[reading.id].orEmpty())
    }.sortedByDescending { it.lastActivity }
    val shelf = preferences.shelf ?: ShelfSettings()
    val orderedShelf by lazy { shelf.arrange(volumes) }
    val current = volumes.filter { it.reading.status == ReadingStatus.READING }
    val plan = plans.firstOrNull()?.let { saved ->
        if (saved.preferredBook == null || current.any { it.book.id == saved.preferredBook }) saved
        else saved.copy(preferredBook = null)
    }
    val active = volumes.firstOrNull { it.reading.id == timer?.readingId }
    val next = active ?: current.firstOrNull { it.book.id == plan?.preferredBook } ?: current.firstOrNull()
    fun planOn(day: LocalDate) = plans.firstOrNull { it.since <= day.toEpochDay() }
    fun secondsOn(day: LocalDate) = sessions.filter { it.day == day.toEpochDay() }.sumOf { it.seconds.toLong() }
    fun bookFor(session: Session) = byBook.getValue(byReading.getValue(session.readingId).bookId)
}

fun Shift.forTime(time: LocalTime): Boolean = when (this) {
    Shift.MORNING -> time.hour in 5..11
    Shift.AFTERNOON -> time.hour in 12..17
    Shift.EVENING -> time.hour >= 18 || time.hour < 5
}

fun normalizeIsbn(raw: String): String? {
    val key = raw.filterNot { it == '-' || it.isWhitespace() }.uppercase()
    val digits = when {
        key.matches(Regex("[0-9]{9}[0-9X]")) -> {
            val check = key.mapIndexed { i, c -> (10 - i) * (if (c == 'X') 10 else c.digitToInt()) }.sum()
            if (check % 11 != 0) return null
            "978" + key.take(9)
        }
        key.matches(Regex("97[89][0-9]{10}")) -> key.take(12)
        else -> return null
    }
    val weighted = digits.mapIndexed { i, c -> c.digitToInt() * if (i % 2 == 0) 1 else 3 }.sum()
    val normalized = digits + (10 - weighted % 10) % 10
    return normalized.takeIf { key.length == 10 || it == key }
}
