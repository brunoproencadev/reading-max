package br.com.readingmax.domain

import org.junit.Assert.*
import org.junit.Test

class SuggestionsTest {
    @Test fun prioritizesMatchingQueueAndExcludesOtherEditionsAlreadyRead() {
        val known = Book(title = "Dom Casmurro")
        val next = Book(title = "Cartas antigas", genre = "Filosofia", length = 85)
        val library = Library(
            listOf(Plan(genres = "Filosofia", minutes = List(7) { 15 })), Preferences(), listOf(known, next),
            listOf(Reading(bookId = known.id, status = ReadingStatus.FINISHED, finishedOn = 5),
                Reading(bookId = next.id, status = ReadingStatus.WISHLIST)), emptyList(), null)
        val picks = library.suggestions()
        assertEquals(next.id, picks.first().book.id)
        assertEquals(Reason.GENRE, picks.first().reason)
        assertFalse(picks.any { it.book.title == known.title })
        assertEquals("Sobre a brevidade da vida", picks[1].book.title)
    }
}
