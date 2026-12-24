package br.com.readingmax.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class InsightsTest {
    @Test fun periodsRespectLocalMondayAndDoNotCombineFormatsOrCountCorrectionsAsNewPages() {
        val today = LocalDate.of(2026, 12, 22)
        val day = today.toEpochDay()
        val books = Format.entries.map { Book(title = "Maré", format = it) }
        val attempts = (books + books[0]).map {
            Reading(bookId = it.id, status = ReadingStatus.FINISHED, finishedOn = day)
        }
        fun log(index: Int, whenRead: Long, end: Int) = Session(
            readingId = attempts[index].id, day = whenRead, seconds = 600, start = 20, end = end)
        val logs = listOf(log(0, day, 30), log(1, day, 70), log(2, day, 40),
            log(3, day - 1, 12), log(0, day - 2, 25))
        val library = Library(emptyList(), Preferences(), books, attempts, logs, null)
        val stats = library.insights(Period.WEEK, today)
        assertEquals(4, stats.readings)
        assertEquals(3, stats.uniqueBooks)
        assertEquals(2400L, stats.time)
        assertEquals(2, stats.activeDays)
        assertEquals(600L, stats.digitalTime)
        assertEquals(1200L, stats.printTime)
        assertEquals(600L, stats.listeningTime)
        assertEquals(stats.time, stats.printTime + stats.digitalTime + stats.listeningTime)
        assertEquals(20L, stats.audio)
        assertEquals(10L, stats.pages)
        assertEquals(15L, library.insights(Period.MONTH, today).pages)
        assertTrue(books[0].matches("MARE"))
    }
}
