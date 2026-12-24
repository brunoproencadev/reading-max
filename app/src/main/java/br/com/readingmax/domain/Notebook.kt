package br.com.readingmax.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.Required

enum class EntryKind { NOTE, EXCERPT, SUMMARY, CARD }
enum class Recall { FORGOT, HARD, EASY }

@Serializable
data class Entry(
    @Required val id: String = newId(),
    val readingId: String,
    val kind: EntryKind,
    val body: String,
    val question: String = "",
    val position: Int? = null,
    val day: Long,
) {
    fun validate(book: Book, today: Long) {
        require(day in 0..today)
        require(body.isNotBlank() && body.length <= 10000)
        require(position == null || position in 0..(book.limit ?: 1_000_000))
        require(question.length <= 500 && if (kind == EntryKind.CARD) question.isNotBlank() else question.isEmpty())
    }
}

@Serializable
data class ReviewAttempt(
    @Required val id: String = newId(),
    val cardId: String,
    val day: Long,
    val result: Recall,
    val level: Int,
    val nextDay: Long,
)

private val intervals = listOf(1L, 3L, 7L, 14L, 30L)

fun Entry.answer(previous: ReviewAttempt?, result: Recall, today: Long): ReviewAttempt {
    require(kind == EntryKind.CARD && today >= day)
    require(previous == null || (previous.cardId == id && previous.nextDay <= today))
    val level = when (result) {
        Recall.FORGOT -> 0
        Recall.HARD -> maxOf(0, (previous?.level ?: 0) - 1)
        Recall.EASY -> minOf(intervals.lastIndex, (previous?.level ?: -1) + 1)
    }
    val delay = if (result == Recall.HARD) maxOf(1L, intervals[level] / 2) else intervals[level]
    return ReviewAttempt(cardId = id, day = today, result = result, level = level, nextDay = today + delay)
}

fun Library.dueCards(today: Long, bookId: String? = null): List<Entry> = entries
    .filter { it.kind == EntryKind.CARD && (bookId == null || byReading[it.readingId]?.bookId == bookId) }
    .filter { (lastAnswers[it.id]?.nextDay ?: it.day) <= today }
    .sortedBy { lastAnswers[it.id]?.nextDay ?: it.day }
