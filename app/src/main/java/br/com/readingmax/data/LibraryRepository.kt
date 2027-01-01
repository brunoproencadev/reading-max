package br.com.readingmax.data

import androidx.room.withTransaction
import br.com.readingmax.domain.*
import java.time.LocalDate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import android.graphics.Bitmap

enum class Issue { DUPLICATE, ACTIVE_TIMER, OUTDATED, FORMAT_LOCKED, EXTENT_TOO_SHORT, IMPORT_CONFLICT }
class LibraryConflict(val issue: Issue) : IllegalStateException(issue.name)

class LibraryRepository(private val db: ReadingDatabase, private val photos: PhotoFiles) {
    private val dao = db.library()

    // Linking an unidentified copy never edits its reading, photos or active session.
    suspend fun identify(expected: Book, selected: Book) = db.withTransaction {
        require(expected.isbn.isBlank() && selected.format == expected.format)
        val isbn = requireNotNull(normalizeIsbn(selected.isbn))
        if (dao.book(expected.id)?.book != expected) throw LibraryConflict(Issue.OUTDATED)
        if (dao.books().any { it.book.isbn == isbn }) throw LibraryConflict(Issue.DUPLICATE)
        val updated = expected.copy(
            isbn = isbn,
            author = expected.author.ifBlank { selected.author },
            publisher = expected.publisher.ifBlank { selected.publisher },
            language = expected.language.ifBlank { selected.language },
            year = expected.year ?: selected.year,
            translator = expected.translator ?: selected.translator,
            illustrator = expected.illustrator ?: selected.illustrator,
            coverUrl = selected.coverUrl, source = selected.source,
        )
        updated.validate()
        db.artwork().clear(expected.id)
        dao.saveBook(BookRow(updated))
    }

    val library = db.invalidationTracker
        .createFlow("plans", "preferences", "books", "readings", "sessions", "timer", "entries", "attempts")
        .map { snapshot() }

    suspend fun snapshot(): Library = db.withTransaction {
        Library(
            dao.plans().map { it.plan },
            dao.preferences()?.preferences ?: Preferences(),
            dao.books().map { it.book },
            dao.readings().map { it.reading },
            dao.sessions().map { it.session },
            dao.timer()?.timer,
            dao.entries().map { it.entry },
            dao.attempts().map { it.attempt },
        )
    }

    suspend fun setPlan(plan: Plan, start: Reading? = null) = db.withTransaction {
        plan.validate()
        require(start == null || start.bookId == plan.preferredBook)
        if (plan.preferredBook != null) {
            val current = dao.readings().firstOrNull { it.reading.bookId == plan.preferredBook }?.reading
            if (start != null) {
                if (current != start) throw LibraryConflict(Issue.OUTDATED)
                dao.saveReading(ReadingRow(start.beginForPlan()))
            } else if (current?.status != ReadingStatus.READING) throw LibraryConflict(Issue.OUTDATED)
        }
        dao.addPlan(PlanRow(plan))
    }

    suspend fun updatePreferences(change: Preferences.() -> Preferences) = db.withTransaction {
        val current = dao.preferences()?.preferences ?: Preferences()
        val updated = current.change()
        if (updated.shelf != current.shelf) {
            updated.shelf?.validate(dao.books().mapTo(mutableSetOf()) { it.book.id })
        }
        dao.savePreferences(PreferenceRow(updated))
    }

    // Complete the database/file hand-off even if the activity closes during a write.
    internal suspend fun changePhotos(photo: BookPhoto?, change: suspend (String?) -> List<String>) =
        withContext(Dispatchers.IO + NonCancellable) {
            val added = photo?.let(photos::write)
            val obsolete = try {
                db.withTransaction { change(added) }
            } catch (failure: Throwable) {
                added?.let { photos.file(it).delete() }
                throw failure
            }
            obsolete.forEach { photos.file(it).delete() }
        }

    suspend fun setPhoto(expected: Book, face: Face, image: Bitmap?) =
        changePhotos(image?.let { BookPhoto(face, it) }) { id ->
            if (dao.book(expected.id)?.book != expected) throw LibraryConflict(Issue.OUTDATED)
            dao.saveBook(BookRow(expected.withPhoto(face, id)))
            listOfNotNull(expected.photo(face))
        }

    suspend fun resolveLegacyCover(expected: Book, accept: Boolean) = changePhotos(null) {
        if (!expected.hasUnconfirmedCover || dao.book(expected.id)?.book != expected) throw LibraryConflict(Issue.OUTDATED)
        val url = if (accept) expected.coverUrl.replace("-M.jpg", "-L.jpg") else ""
        val old = db.artwork().forBook(expected.id).firstOrNull { it.face == Face.FRONT }
        if (accept) db.artwork().clearFace(expected.id, Face.FRONT)
        dao.saveBook(BookRow(expected.copy(coverUrl = url)))
        if (accept) listOfNotNull(old?.selection?.approvedId) else emptyList()
    }

    suspend fun saveBook(book: Book, reading: Reading, photo: BookPhoto? = null) = changePhotos(photo) { file ->
        book.validate()
        require(book.id == reading.bookId)
        require(reading.initial in 0..(book.limit ?: 1_000_000))
        val state = snapshot()
        val previous = state.volumes.find { it.book.id == book.id }
        if (book.isbn.isNotEmpty() && state.books.any { it.id != book.id && it.isbn == book.isbn }) {
            throw LibraryConflict(Issue.DUPLICATE)
        }
        if (previous != null) {
            if (previous.reading.id != reading.id) throw LibraryConflict(Issue.OUTDATED)
            if (state.active?.book?.id == book.id) throw LibraryConflict(Issue.ACTIVE_TIMER)
            val earlier = state.readings.filter { it.bookId == book.id }
            val entries = state.entries.filter { state.byReading[it.readingId]?.bookId == book.id }
            if (previous.book.format != book.format && (previous.sessions.isNotEmpty() || earlier.size > 1 || entries.isNotEmpty())) {
                throw LibraryConflict(Issue.FORMAT_LOCKED)
            }
            val limit = book.limit
            if (limit != null && (earlier.any { it.id != reading.id && it.initial > limit } ||
                state.sessions.any { state.bookFor(it).id == book.id && maxOf(it.start, it.end) > limit } ||
                entries.any { (it.position ?: 0) > limit })
            ) throw LibraryConflict(Issue.EXTENT_TOO_SHORT)
        } else {
            require(state.byReading[reading.id] == null)
        }
        val old = previous?.book
        val changedEdition = old != null && (old.format != book.format ||
            (old.isbn.isNotBlank() && old.isbn != book.isbn))
        var updated = when {
            changedEdition -> book.withoutPhotos().copy(coverUrl = "", source = "")
            old == null -> book.withoutPhotos()
            else -> book.copy(frontPhoto = old.frontPhoto, spinePhoto = old.spinePhoto)
        }
        if (photo != null) updated = updated.withPhoto(photo.face, file)
        val oldSelections = if (old != null && (old.isbn != updated.isbn || old.format != updated.format ||
                old.coverUrl != updated.coverUrl)) {
            val ids = db.artwork().forBook(book.id).mapNotNull { it.selection.approvedId }
            db.artwork().clear(book.id)
            ids
        } else emptyList()
        dao.saveBook(BookRow(updated))
        dao.saveReading(ReadingRow(reading.withStatus(reading.status)))
        oldSelections + listOfNotNull(old?.frontPhoto, old?.spinePhoto).filterNot { it == updated.frontPhoto || it == updated.spinePhoto }
    }

    private fun Reading.withStatus(status: ReadingStatus) = copy(
        status = status,
        finishedOn = if (status == ReadingStatus.FINISHED) finishedOn ?: LocalDate.now().toEpochDay() else null,
    )

    suspend fun removeBook(bookId: String) = changePhotos(null) {
        val state = snapshot()
        if (state.active?.book?.id == bookId) throw LibraryConflict(Issue.ACTIVE_TIMER)
        if (bookId in state.shelf.positions || bookId in state.shelf.facing) {
            val settings = state.shelf.copy(positions = state.shelf.positions - bookId, facing = state.shelf.facing - bookId)
            dao.savePreferences(PreferenceRow(state.preferences.copy(shelf = settings)))
        }
        val selections = db.artwork().forBook(bookId).mapNotNull { it.selection.approvedId }
        dao.removeBook(bookId)
        val book = state.byBook[bookId]
        selections + listOfNotNull(book?.frontPhoto, book?.spinePhoto)
    }

    suspend fun startAgain(readingId: String) = db.withTransaction {
        val current = snapshot().volumes.firstOrNull { it.reading.id == readingId }
        if (current?.reading?.status != ReadingStatus.FINISHED) throw LibraryConflict(Issue.OUTDATED)
        dao.saveReading(ReadingRow(Reading(bookId = current.book.id, status = ReadingStatus.READING)))
    }

    suspend fun rate(readingId: String, rating: Int?, review: String) = db.withTransaction {
        require(rating == null || rating in 1..5)
        require(review.length <= 10000)
        val reading = snapshot().byReading[readingId] ?: throw LibraryConflict(Issue.OUTDATED)
        require(reading.status == ReadingStatus.FINISHED)
        dao.saveReading(ReadingRow(reading.copy(rating = rating, review = review)))
    }

    suspend fun saveSession(session: Session, finish: Boolean, editing: Boolean = false) = db.withTransaction {
        val state = snapshot()
        val old = state.sessions.firstOrNull { it.id == session.id }
        if (!editing && old == session) return@withTransaction
        if (editing != (old != null) || old != null && old.readingId != session.readingId) {
            throw LibraryConflict(Issue.OUTDATED)
        }
        val reading = state.byReading[session.readingId] ?: throw LibraryConflict(Issue.OUTDATED)
        session.validate(state.byBook.getValue(reading.bookId).limit, LocalDate.now())
        if (!editing && session.timed) {
            val timer = state.timer
            if (timer == null || timer.id != session.id || timer.readingId != session.readingId || timer.running) {
                throw LibraryConflict(Issue.OUTDATED)
            }
            dao.clearTimer(timer.id)
        } else if (state.timer?.readingId == reading.id) {
            throw LibraryConflict(Issue.ACTIVE_TIMER)
        }
        if (!editing) {
            if (reading.status == ReadingStatus.FINISHED) throw LibraryConflict(Issue.OUTDATED)
            val updated = if (finish) {
                val last = state.sessions.firstOrNull { it.readingId == reading.id }
                reading.copy(status = ReadingStatus.FINISHED, finishedOn = maxOf(last?.day ?: session.day, session.day))
            } else reading.withStatus(ReadingStatus.READING)
            dao.saveReading(ReadingRow(updated))
        } else if (reading.finishedOn != null && session.day > reading.finishedOn) {
            dao.saveReading(ReadingRow(reading.copy(finishedOn = session.day)))
        }
        dao.saveSession(SessionRow(session))
    }

    suspend fun removeSession(session: Session) = db.withTransaction {
        if (dao.timer()?.timer?.readingId == session.readingId) throw LibraryConflict(Issue.ACTIVE_TIMER)
        dao.removeSession(session.id)
    }

    suspend fun startTimer(readingId: String, now: ClockSample) = db.withTransaction {
        val state = snapshot()
        if (state.timer != null) throw LibraryConflict(Issue.ACTIVE_TIMER)
        val volume = state.volumes.firstOrNull { it.reading.id == readingId }
            ?: throw LibraryConflict(Issue.OUTDATED)
        if (volume.reading.status == ReadingStatus.FINISHED) throw LibraryConflict(Issue.OUTDATED)
        val timer = Timer(
            readingId = readingId, start = volume.position, resumedAt = now.uptime,
            boot = now.boot, wallAtResume = now.wall,
        )
        dao.saveTimer(TimerRow(timer))
        dao.saveReading(ReadingRow(volume.reading.withStatus(ReadingStatus.READING)))
    }

    suspend fun changeTimer(id: String, change: (Timer) -> Timer) = db.withTransaction {
        val current = dao.timer()?.timer ?: throw LibraryConflict(Issue.OUTDATED)
        if (current.id != id) throw LibraryConflict(Issue.OUTDATED)
        val next = change(current)
        require(next.id == id && next.readingId == current.readingId && next.note.length <= 10000)
        if (next != current) dao.saveTimer(TimerRow(next))
    }

    suspend fun discardTimer(id: String) = dao.clearTimer(id)

    suspend fun checkpointTimer(id: String, now: ClockSample) = db.withTransaction {
        // A queued checkpoint may arrive after a pause, discard or new session.
        val current = dao.timer()?.timer?.takeIf { it.id == id } ?: return@withTransaction
        val updated = current.checkpoint(now)
        if (updated != current) dao.saveTimer(TimerRow(updated))
    }

    suspend fun saveEntry(entry: Entry, editing: Boolean) = db.withTransaction {
        val state = snapshot()
        val reading = state.byReading[entry.readingId] ?: throw LibraryConflict(Issue.OUTDATED)
        val old = state.entries.find { it.id == entry.id }
        if ((old != null) != editing || old != null && (old.readingId != entry.readingId || old.kind != entry.kind)) {
            throw LibraryConflict(Issue.OUTDATED)
        }
        entry.validate(state.byBook.getValue(reading.bookId), LocalDate.now().toEpochDay())
        dao.saveEntry(EntryRow(entry))
    }

    suspend fun deleteEntry(id: String) = dao.removeEntry(id)

    suspend fun review(card: Entry, result: Recall) = db.withTransaction {
        val state = snapshot()
        val day = LocalDate.now().toEpochDay()
        if (card !in state.dueCards(day)) throw LibraryConflict(Issue.OUTDATED)
        dao.addAttempt(AttemptRow(card.answer(state.lastAnswers[card.id], result, day)))
    }

    suspend fun restore(backup: Backup, emptyShelf: Boolean) = db.withTransaction {
        val state = snapshot()
        if (state.timer != null) throw LibraryConflict(Issue.ACTIVE_TIMER)
        if (emptyShelf != state.books.isEmpty()) throw LibraryConflict(Issue.OUTDATED)
        backup.validate(LocalDate.now())
        fun conflict(): Nothing = throw LibraryConflict(Issue.IMPORT_CONFLICT)
        suspend fun <T : Any> merge(old: List<T>, imported: List<T>, id: (T) -> String, insert: suspend (T) -> Unit) {
            val current = old.associateBy(id)
            // DAO queries sort equal dates by descending rowid. Restore the oldest records first.
            for (item in imported.asReversed()) {
                val same = current[id(item)]
                if (same == null) insert(item)
                else if (same != item) conflict()
            }
        }
        if (emptyShelf || state.plan == null) {
            merge(state.plans, backup.plans, Plan::id) { dao.addPlan(PlanRow(it)) }
            dao.savePreferences(PreferenceRow(backup.preferences))
        }
        val isbn = state.books.map { it.isbn }.filter(String::isNotEmpty).toSet()
        merge(state.books.map(Book::withoutPhotos), backup.books, Book::id) {
            if (it.isbn in isbn) conflict()
            dao.saveBook(BookRow(it))
        }
        merge(state.readings, backup.readings, Reading::id) { dao.saveReading(ReadingRow(it)) }
        merge(state.sessions, backup.sessions, Session::id) { dao.saveSession(SessionRow(it)) }
        merge(state.entries, backup.entries, Entry::id) { dao.saveEntry(EntryRow(it)) }
        val answered = state.attempts.map { it.cardId to it.day }.toSet()
        merge(state.attempts, backup.attempts, ReviewAttempt::id) {
            if (it.cardId to it.day in answered) conflict()
            dao.addAttempt(AttemptRow(it))
        }
        try {
            snapshot().backup().validate(LocalDate.now())
        } catch (_: IllegalArgumentException) {
            conflict()
        }
    }
}
