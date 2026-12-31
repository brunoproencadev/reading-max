package br.com.readingmax.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PlannerTest {
    private val today = LocalDate.of(2026, 12, 23)
    private val day = today.toEpochDay()
    private val plan = Plan(since = day, previousBooks = 8)
    private val book = Book(title = "Ensaio", length = 240)
    private val reading = Reading(bookId = book.id, status = ReadingStatus.READING)
    private val log = Session(readingId = reading.id, day = day, start = 0, end = 15, seconds = 1800)

    private fun library(routine: Plan = plan, logs: List<Session> = listOf(log)) =
        Library(listOf(routine), Preferences(), listOf(book), listOf(reading), logs, null)

    @Test fun validatesAndConvertsIsbn() {
        assertEquals("9780306406157", normalizeIsbn("0-306-40615-2"))
        assertEquals("9780804429573", normalizeIsbn("0-8044-2957-x"))
        assertEquals("9780306406157", normalizeIsbn("978 0 306 40615 7"))
        listOf("", "0000", "9780306406156", "0000000000000", "X123456789").forEach {
            assertNull(normalizeIsbn(it))
        }
    }

    @Test fun respectsWeekendsAndCapsLastDay() {
        val volume = Volume(book.copy(length = 50), reading, listOf(log))
        val goal = plan.goal(volume, today, 1800)
        assertEquals(0, goal.units)
        assertEquals(today.plusDays(5), goal.completion)
        assertEquals(5, plan.goal(volume.copy(book = book.copy(length = 20)), today, 0).units)
        assertNull(plan.goal(volume.copy(sessions = emptyList()), today, 0).completion)
        assertNull(plan.copy(minutes = List(7) { 0 }).goal(volume, today, 0).completion)
    }

    @Test fun missingHistoryIsDifferentFromZeroAndRequiresCalibration() {
        assertNull(library(logs = emptyList()).forecast(today))
        assertEquals(13, library().forecast(today)!!.center)
        assertEquals(16, library(plan.copy(previousBooks = null)).forecast(today)!!.center)
        assertEquals(10, library(plan.copy(previousBooks = 0)).forecast(today)!!.center)
        assertEquals(0, library(plan.copy(minutes = List(7) { 0 })).forecast(today)!!.center)
    }

    @Test fun correctionsAndOldSamplesDoNotInflateSpeed() {
        val reverse = log.copy(start = 10, end = 1)
        val volume = Volume(book, reading, listOf(reverse, log, log.copy(day = day - 30, end = 180)))
        assertEquals(0.5, plan.goal(volume, today, 0).rate!!, 0.001)
        assertNull(library(logs = listOf(reverse)).forecast(today))
    }

    @Test fun plannedPagesUseMeasuredPrintSpeedAndOnlyReadingDays() {
        val volume = library().next!!
        assertEquals(15..15, plan.pagesPerDay(volume, today))
        val varied = plan.copy(minutes = listOf(10, 20, 0, 0, 0, 40, 0))
        assertEquals(5..20, varied.pagesPerDay(volume, today))
        assertNull(plan.copy(minutes = List(7) { 0 }).pagesPerDay(volume, today))
        assertNull(varied.pagesPerDay(volume.copy(book = book.copy(format = Format.DIGITAL)), today))
        assertNull(varied.pagesPerDay(volume.copy(book = book.copy(format = Format.AUDIO)), today))
        assertNull(varied.pagesPerDay(volume.copy(sessions = emptyList()), today))
        assertNull(varied.pagesPerDay(volume, today.plusDays(30)))
    }

    @Test fun confirmedRereadHasNoOldPaceAndKeepsPreviousSessionsInThePreview() {
        val finished = reading.copy(status = ReadingStatus.FINISHED, finishedOn = day, rating = 5)
        val original = library().copy(readings = listOf(finished))
        val next = plan.copy(preferredBook = book.id)
        val preview = original.previewPlan(next, finished)
        assertNull(original.next)
        assertEquals(next, preview.plan)
        assertEquals(2, preview.readings.size)
        assertEquals(finished, preview.byReading[reading.id])
        assertTrue(preview.next!!.sessions.isEmpty())
        assertNull(next.pagesPerDay(preview.next!!, today))
        assertEquals(listOf(log), preview.sessions)
        assertEquals(8, original.referenceHistory(today))
        val older = original.copy(plans = listOf(plan.copy(baselineDay = day - 366)))
        assertEquals(1, older.referenceHistory(today))
        assertEquals(0, older.referenceHistory(today.plusYears(1)))
    }

    @Test fun missingChaptersDoNotCountAsACompleteReadingTime() {
        val complete = reading.copy(status = ReadingStatus.FINISHED, finishedOn = day)
        val last = log.copy(id = newId(), start = 230, end = 240)
        val withGap = library(logs = listOf(last, log)).copy(readings = listOf(complete))
        assertNull(withGap.forecast(today))
        val continuous = withGap.copy(sessions = listOf(last.copy(start = 15), log))
        assertTrue(continuous.forecast(today)!!.measured)
    }

    @Test fun catchUpIsOptionalFiniteAndPreservesRestDays() {
        val routine = plan.copy(since = day - 2)
        val library = library(routine, listOf(log.copy(day = day - 1, seconds = 600)))
        val suggestion = library.adjustment(today)!!
        assertEquals(50, suggestion.missed)
        assertEquals(listOf(10, 10, 10, 0, 0, 10, 10), suggestion.extras)
        assertEquals(30, routine.minutesOn(today))
        val accepted = routine.copy(since = day, catchUp = suggestion.extras)
        assertEquals(40, accepted.minutesOn(today))
        assertEquals(30, accepted.minutesOn(today.plusWeeks(1)))
        assertNull(library(accepted).adjustment(today))
    }

    @Test fun pausesAreExcludedAndRebootKeepsConfirmedIntervals() {
        val tick = ClockSample(2000, 1, 2200)
        val timer = Timer(readingId = reading.id, start = 0, resumedAt = 1000, boot = 1, wallAtResume = 1200)
        val resumed = timer.paused(tick).resumed(tick.copy(uptime = 5000))
        assertEquals(3000L, resumed.elapsed(tick.copy(uptime = 7000)))
        assertTrue(resumed.needsReview(tick.copy(boot = 2)))
        assertEquals(1000L, resumed.elapsed(tick.copy(boot = 2)))
        assertFalse(resumed.needsReview(tick.copy(uptime = 7000, wall = 0)))
    }
}
