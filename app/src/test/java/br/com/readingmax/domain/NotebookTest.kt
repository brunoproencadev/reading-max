package br.com.readingmax.domain

import org.junit.Assert.*
import org.junit.Test

class NotebookTest {
    @Test fun reviewProgressesOnlyWhenDueAndForgettingRestartsIntervals() {
        val card = Entry(readingId = newId(), kind = EntryKind.CARD, body = "O começo", question = "O que mudou?", day = 20L)
        var answer = card.answer(null, Recall.EASY, 20L)
        assertEquals(21L, answer.nextDay)
        assertThrows(IllegalArgumentException::class.java) { card.answer(answer, Recall.EASY, 20L) }
        listOf(3L, 7L, 14L, 30L, 30L).forEach { days ->
            val next = card.answer(answer, Recall.EASY, answer.nextDay)
            assertEquals(days, next.nextDay - next.day)
            answer = next
        }
        val hard = card.answer(answer, Recall.HARD, answer.nextDay)
        assertTrue(hard.nextDay - hard.day < 30)
        val reset = card.answer(hard, Recall.FORGOT, hard.nextDay)
        assertEquals(1L, reset.nextDay - reset.day)
        assertEquals(0, reset.level)
    }
}
