package br.com.readingmax.data

import androidx.room.Room
import br.com.readingmax.domain.*
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryRepositoryTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val file = "reading-test.db"
    private lateinit var database: ReadingDatabase
    private lateinit var repository: LibraryRepository
    private val book = Book(title = "Água viva", isbn = "9780306406157", length = 200)
    private val reading = Reading(bookId = book.id, status = ReadingStatus.WISHLIST)
    private val day = LocalDate.now().toEpochDay()
    private val session = Session(readingId = reading.id, day = day, start = 0, end = 12, seconds = 1200)
    private val clock = ClockSample(1000L, 2, 8000L)

    @Before fun open() {
        database = Room.databaseBuilder(context, ReadingDatabase::class.java, file).build()
        repository = LibraryRepository(database)
    }

    @After fun close() {
        database.close()
        context.deleteDatabase(file)
    }

    @Test fun recoversPlanAndPausedTimerAfterReopeningDatabase() = runBlocking {
        val plan = Plan(previousBooks = 0, formats = listOf(Format.AUDIO), name = "João")
        repository.setPlan(plan)
        repository.saveBook(book, reading)
        repository.startTimer(reading.id, clock)
        val active = repository.snapshot().timer!!
        repository.changeTimer(active.id) { it.paused(clock.copy(uptime = 23000L)).copy(note = "Ideia") }
        database.close()
        open()
        val library = repository.library.first()
        assertEquals(plan, library.plan)
        assertEquals("Ideia", library.timer!!.note)
        assertEquals(22000L, library.timer.accumulatedMs)
        assertEquals(book, library.active!!.book)
        val timed = session.copy(id = active.id, timed = true, seconds = 22)
        val failed = runCatching { repository.saveSession(timed.copy(end = 201), false) }
        assertTrue(failed.isFailure)
        assertNotNull(repository.snapshot().timer)
        listOf(async { repository.saveSession(timed, false) }, async { repository.saveSession(timed, false) }).awaitAll()
        assertEquals(listOf(timed), repository.snapshot().sessions)
        assertNull(repository.snapshot().timer)
    }

    @Test fun protectsEditionsAndRecalculatesProgressAfterCorrections() = runBlocking {
        repository.saveBook(book, reading)
        val duplicate = book.copy(id = newId())
        val error = runCatching { repository.saveBook(duplicate, reading.copy(id = newId(), bookId = duplicate.id)) }
        assertEquals(Issue.DUPLICATE, (error.exceptionOrNull() as LibraryConflict).issue)
        repository.saveSession(session, false)
        val older = session.copy(id = newId(), day = day - 1, end = 5)
        repository.saveSession(older, false)
        assertEquals(12, repository.snapshot().next!!.position)
        repository.saveSession(session.copy(end = 18, seconds = 1500), false, editing = true)
        assertEquals(18, repository.snapshot().next!!.position)
        assertEquals(1500L, repository.snapshot().secondsOn(LocalDate.now()))
        repository.removeSession(session)
        assertEquals(5, repository.snapshot().next!!.position)
        repository.startTimer(reading.id, clock)
        assertTrue(runCatching { repository.removeBook(book.id) }.isFailure)
        assertEquals(book, repository.snapshot().active!!.book)
        repository.discardTimer(repository.snapshot().timer!!.id)
        repository.removeBook(book.id)
        assertTrue(repository.snapshot().sessions.isEmpty())
    }

    @Test fun rereadingPreservesCompletionAndRating() = runBlocking {
        repository.saveBook(book, reading)
        repository.saveSession(session.copy(end = 200), true)
        repository.rate(reading.id, 4, "Ótimo")
        repository.startAgain(reading.id)
        assertTrue(runCatching { repository.startAgain(reading.id) }.isFailure)
        val library = repository.snapshot()
        assertEquals(1, library.volumes.size)
        assertEquals(0, library.next!!.position)
        assertEquals(4, library.byReading.getValue(reading.id).rating)
        assertEquals(1, library.sessions.size)
        assertEquals(2, library.readings.size)
    }
}
