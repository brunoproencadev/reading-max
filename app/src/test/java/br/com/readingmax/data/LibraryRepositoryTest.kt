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
        repository = LibraryRepository(database, PhotoFiles(context))
    }

    @After fun close() {
        database.close()
        context.deleteDatabase(file)
    }

    @Test fun identifyingAnExistingCopyPreservesBothPhotosAndTheReading() = runBlocking {
        val initial = book.copy(isbn = "", title = "Minha cópia")
        val image = android.graphics.Bitmap.createBitmap(100, 150, android.graphics.Bitmap.Config.ARGB_8888)
        repository.saveBook(initial, reading, BookPhoto(Face.SPINE, image))
        repository.setPhoto(repository.snapshot().books.single(), Face.FRONT, image)
        repository.saveSession(session, false)
        val before = repository.snapshot()
        val volume = before.volumes.single()
        repository.saveBook(volume.book.copy(isbn = book.isbn), volume.reading)
        val after = repository.snapshot()
        assertEquals(volume.book.copy(isbn = book.isbn), after.books.single())
        assertEquals(before.sessions, after.sessions)
        assertEquals(before.readings, after.readings)
    }

    @Test fun confirmingTheEditionChangesNeitherTheReaderTitleNorThePageCountOrActiveTimer() = runBlocking {
        val original = book.copy(isbn = "", title = "Minha edição", publisher = "")
        repository.saveBook(original, reading.copy(status = ReadingStatus.READING))
        repository.saveSession(session, false)
        repository.startTimer(reading.id, clock)
        val before = repository.snapshot()
        val selected = publisherMatches("9786560050167").single().book
        repository.identify(original, selected)
        val updated = repository.snapshot()
        assertEquals(before.sessions, updated.sessions)
        assertEquals(before.timer, updated.timer)
        assertEquals(before.readings, updated.readings)
        assertEquals(200, updated.books.single().length)
        assertEquals(original.title, updated.books.single().title)
        assertEquals(selected.publisher, updated.books.single().publisher)
        assertEquals(selected.isbn, updated.books.single().isbn)
        assertTrue(runCatching { repository.identify(original, editionMatrix[6]) }.isFailure)
    }

    @Test fun explicitPlanPriorityCanResumeAndRereadButRejectsStaleSelection() = runBlocking {
        repository.saveBook(book, reading)
        val preferred = Plan(preferredBook = book.id)
        assertTrue(runCatching { repository.setPlan(preferred) }.isFailure)
        repository.setPlan(preferred, reading)
        val started = repository.snapshot().next!!
        assertEquals(ReadingStatus.READING, started.reading.status)
        assertEquals(reading.id, started.reading.id)
        repository.saveSession(session, finish = true)
        repository.rate(reading.id, 4, "Anotação anterior")
        val completed = repository.snapshot()
        val previous = completed.volumes.single().reading
        val plan = preferred.copy(id = newId())
        assertTrue(runCatching { repository.setPlan(plan, reading) }.isFailure)
        assertEquals(completed, repository.snapshot())
        repository.setPlan(plan, previous)
        val again = repository.snapshot()
        assertEquals(previous, again.byReading[reading.id])
        assertEquals(2, again.readings.size)
        assertEquals(0, again.next!!.position)
        assertEquals(plan, again.plan)
    }

    private fun legacyDatabase(version: Int, fill: (android.database.sqlite.SQLiteDatabase) -> Unit) {
        database.close()
        val schema = org.json.JSONObject(java.io.File(
            "schemas/br.com.readingmax.data.ReadingDatabase/$version.json").readText()).getJSONObject("database")
        context.openOrCreateDatabase(file, android.content.Context.MODE_PRIVATE, null).use { db ->
            val tables = schema.getJSONArray("entities")
            for (index in 0 until tables.length()) {
                val table = tables.getJSONObject(index)
                fun create(item: org.json.JSONObject) {
                    db.execSQL(item.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName")))
                }
                create(table)
                table.optJSONArray("indices")?.let { indices ->
                    for (i in 0 until indices.length()) create(indices.getJSONObject(i))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            fill(db)
            db.version = version
        }
        open()
    }

    @Test fun migrateV5KeepsBothPhotoIdsAndCreditsOnTheSameEdition() = runBlocking {
        val front = newId()
        val spine = newId()
        legacyDatabase(5) { db ->
            db.execSQL("""INSERT INTO books VALUES (?, 'O vale', 'Ana', 'PRINT', 200, '', '', NULL,
                '', '', 1, '', 'Open Library', 123, 'Lia', 'Paula', ?, ?)""", arrayOf(book.id, front, spine))
            db.execSQL("INSERT INTO readings VALUES (?, ?, 'READING', 0, 45, NULL, NULL, '')",
                arrayOf(reading.id, book.id))
        }
        val edition = repository.snapshot().next!!.book
        assertEquals(book.id, edition.id)
        assertEquals(front, edition.frontPhoto)
        assertEquals(spine, edition.spinePhoto)
        assertEquals("Lia", edition.translator)
        assertEquals("Paula", edition.illustrator)
        assertNull(edition.otherCredits)
    }

    @Test fun migrateV6KeepsBooksPhotosAndProgressAndStartsWithAnEmptyArtworkIndex() = runBlocking {
        val side = newId()
        legacyDatabase(6) { db ->
            db.execSQL("""INSERT INTO books (id,title,author,format,length,isbn,publisher,year,language,genre,owned,
                coverUrl,source,addedAt,spinePhoto) VALUES (?, 'O vale', 'Ana', 'PRINT', 160, '9788525406798',
                '', NULL, '', '', 1, 'https://covers.openlibrary.org/b/id/123-L.jpg?default=false', 'Open Library',
                123, ?)""", arrayOf(book.id, side))
            db.execSQL("INSERT INTO readings VALUES (?, ?, 'READING', 42, 45, NULL, NULL, '')",
                arrayOf(reading.id, book.id))
        }
        val current = repository.snapshot().next!!
        assertEquals(side, current.book.spinePhoto)
        assertEquals(42, current.position)
        assertEquals(CoverOrigin.EDITION, current.book.coverCandidates().first().origin)
        val sql = database.openHelper.readableDatabase
        assertEquals(7, sql.version)
        sql.query("SELECT * FROM edition_artwork").use { assertEquals(0, it.count) }
    }

    @Test fun oldLibraryKeepsProgressAndLegacyArtworkNeedsConfirmation() = runBlocking {
        val legacy = "https://covers.openlibrary.org/b/id/123-M.jpg?default=false"
        legacyDatabase(3) { sqlite ->
            sqlite.execSQL("INSERT INTO books VALUES (?, 'Água viva', '', 'PRINT', 200, '', '', NULL, '', '', 1, ?, 'Open Library', 123)",
                arrayOf(book.id, legacy))
            sqlite.execSQL("INSERT INTO readings VALUES (?, ?, 'READING', 0, 45, NULL, NULL, '')",
                arrayOf(reading.id, book.id))
            sqlite.execSQL("INSERT INTO sessions VALUES (?, ?, 1, 55, 0, 12, 1200, 'teste', 0)",
                arrayOf(session.id, reading.id))
        }
        val state = repository.snapshot()
        assertEquals(12, state.next!!.position)
        assertEquals("teste", state.sessions.single().note)
        assertEquals(book.id, state.books.single().id)
        assertEquals(legacy, state.books.single().coverUrl)
        assertNull(state.books.single().otherCredits)
        assertTrue(state.books.single().hasUnconfirmedCover)
        assertTrue(state.books.single().coverCandidates().isEmpty())
        val archive = state.backup().copy(plans = listOf(Plan()))
        val old = org.json.JSONObject(archive.encode().decodeToString())
        old.getJSONArray("books").getJSONObject(0).apply {
            remove("translator")
            remove("illustrator")
            remove("otherCredits")
        }
        assertEquals(archive, Backup.read(old.toString().byteInputStream(), LocalDate.now()))
        repository.resolveLegacyCover(state.books.single(), true)
        assertEquals("https://covers.openlibrary.org/b/id/123-L.jpg?default=false",
            repository.snapshot().books.single().coverCandidates().first().url)
    }

    @Test fun editionCreditsSurviveReopenAndBackupWithoutPromotingContributors() = runBlocking {
        val edition = book.copy(author = "Ana", translator = "Lia", illustrator = "Paula", otherCredits = "Rui, Clara")
        repository.setPlan(Plan())
        repository.saveBook(edition, reading)
        database.close()
        open()
        val state = repository.snapshot()
        assertEquals(edition, state.books.single())
        val archive = state.backup()
        assertEquals(edition, Backup.read(archive.encode().inputStream(), LocalDate.now()).books.single())
        assertTrue(runCatching { edition.copy(otherCredits = "X".repeat(501)).validate() }.isFailure)
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun localArtworkIsPrivateAndSurvivesReopenAndBackupMerge() = runBlocking {
        val files = PhotoFiles(context)
        val front = android.graphics.Bitmap.createBitmap(384, 620, android.graphics.Bitmap.Config.ARGB_8888)
        front.eraseColor(android.graphics.Color.RED)
        val spine = android.graphics.Bitmap.createBitmap(77, 620, android.graphics.Bitmap.Config.ARGB_8888)
        spine.eraseColor(android.graphics.Color.BLUE)
        repository.setPlan(Plan())
        repository.saveBook(book, reading, BookPhoto(Face.FRONT, front))
        repository.saveSession(session, finish = true)
        repository.rate(reading.id, 5, "Gostei")
        val withFront = repository.snapshot().books.single()
        repository.setPhoto(withFront, Face.SPINE, spine)
        assertTrue(runCatching { repository.setPhoto(withFront, Face.FRONT, null) }.isFailure)
        database.close()
        open()
        val state = repository.snapshot()
        val current = state.books.single()
        val coverFile = files.file(current.frontPhoto!!)
        val spineFile = files.file(current.spinePhoto!!)
        assertTrue(coverFile.isFile && spineFile.isFile)
        val art = context.loadArtwork(current, 720, offline = true)
        assertEquals(CoverOrigin.PHOTO, art.origin)
        assertEquals(384, art.front!!.width)
        assertEquals(77, art.spine!!.width)
        assertTrue(android.graphics.Color.red(art.front.getPixel(32, 32)) > 240)
        assertTrue(android.graphics.Color.blue(art.spine.getPixel(32, 32)) > 240)
        val bytes = state.backup().encode()
        assertFalse(bytes.decodeToString().contains(current.frontPhoto))
        assertFalse(bytes.decodeToString().contains("spinePhoto"))
        repository.restore(Backup.read(bytes.inputStream(), LocalDate.now()), emptyShelf = false)
        assertEquals(state, repository.snapshot())
        repository.setPhoto(current, Face.FRONT, null)
        assertNull(repository.snapshot().books.single().frontPhoto)
        assertFalse(coverFile.exists())
        val updated = repository.snapshot().volumes.single()
        assertTrue(spineFile.exists())
        assertEquals(5, updated.reading.rating)
        assertEquals(listOf(session), updated.sessions)
        repository.saveBook(updated.book.copy(isbn = "9788525406798"), updated.reading)
        assertNull(repository.snapshot().books.single().spinePhoto)
        assertFalse(spineFile.exists())
        repository.setPhoto(repository.snapshot().books.single(), Face.FRONT, front)
        val last = files.file(repository.snapshot().books.single().frontPhoto!!)
        repository.removeBook(book.id)
        assertFalse(last.exists())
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

    @Test fun runningTimerKeepsItsLastCheckpointAndRejectsLateWrites() = runBlocking {
        repository.saveBook(book, reading)
        repository.startTimer(reading.id, clock)
        val id = repository.snapshot().timer!!.id
        val tick = clock.copy(uptime = 61_000L)
        repository.changeTimer(id) { it.copy(note = "Lembrar") }
        repository.checkpointTimer(id, tick)
        database.close()
        open()
        val current = repository.snapshot().timer!!
        assertEquals("Lembrar", current.note)
        assertTrue(current.running)
        val next = tick.copy(uptime = 91_000L)
        assertEquals(90_000L, current.resumed(next).elapsed(next))
        val reboot = clock.copy(boot = 3)
        repository.checkpointTimer(id, reboot)
        assertTrue(repository.snapshot().timer!!.needsReview(reboot))
        assertEquals(60_000L, current.elapsed(reboot))
        repository.changeTimer(id) { it.paused(reboot) }
        repository.checkpointTimer(id, next)
        assertFalse(repository.snapshot().timer!!.running)
        repository.discardTimer(id)
        repository.startTimer(reading.id, reboot)
        repository.checkpointTimer(id, reboot.copy(uptime = 20_000L))
        assertEquals(0L, repository.snapshot().timer!!.accumulatedMs)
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

    @Test fun migrateV1KeepsSessionAndAcceptsReviewCards() = runBlocking {
        legacyDatabase(1) { db ->
            db.execSQL("INSERT INTO books VALUES (?, 'Um livro', '', 'PRINT', 100, '', '', NULL, '', '', 1, '', '', 0)",
                arrayOf(book.id))
            db.execSQL("INSERT INTO readings VALUES (?, ?, 'READING', 0, 0, NULL, NULL, '')",
                arrayOf(reading.id, book.id))
            db.execSQL("INSERT INTO sessions VALUES (?, ?, ?, 0, 0, 10, 600, 'Ideia', 0)",
                arrayOf<Any>(session.id, reading.id, day))
            db.execSQL("INSERT INTO preferences VALUES (1, 'DARK', 1, 1, 0, 0)")
        }
        val current = repository.snapshot()
        assertEquals(Preferences(appearance = Appearance.DARK, showNotes = false), current.preferences)
        assertEquals(ShelfSettings(), current.shelf)
        assertEquals(10, current.next!!.position)
        assertEquals("Ideia", current.sessions.single().note)
        val card = Entry(readingId = reading.id, kind = EntryKind.CARD, question = "Por quê?", body = "Porque sim.", day = day)
        repository.saveEntry(card, editing = false)
        assertEquals(listOf(card), repository.snapshot().dueCards(day))
        repository.review(card, Recall.EASY)
        assertTrue(repository.snapshot().dueCards(day).isEmpty())
        assertTrue(runCatching { repository.review(card, Recall.HARD) }.isFailure)
        assertEquals(1, repository.snapshot().attempts.size)
        repository.removeBook(book.id)
        val after = repository.snapshot()
        assertTrue(after.entries.isEmpty() && after.attempts.isEmpty())
    }

    @Test fun shelfOrderSurvivesReopenDeletionAndBackupWithoutChangingReadingPriority() = runBlocking {
        repository.setPlan(Plan())
        val books = listOf("Água", "Vento", "Casa").mapIndexed { index, title ->
            Book(title = title, addedAt = index.toLong())
        }
        for (item in books) repository.saveBook(item, Reading(bookId = item.id, status = ReadingStatus.READING))
        val original = repository.snapshot()
        val shelf = ShelfSettings(ShelfView.SPINES, ShelfOrder.MANUAL, ShelfTheme.NIGHT)
            .swap(original.volumes, books.first().id, books.last().id)
            .withFacing(books[1].id, Facing.COVER).withFacing(books.first().id, Facing.SPINE)
            .copy(groupByReading = true)
        repository.updatePreferences { copy(shelf = shelf) }
        database.close()
        open()
        val saved = repository.snapshot()
        assertEquals(books.reversed(), saved.orderedShelf.map { it.book })
        assertEquals(original.next, saved.next)
        assertEquals(listOf("Água", "Casa", "Vento"), shelf.copy(order = ShelfOrder.TITLE)
            .arrange(saved.volumes).map { it.book.title })
        assertEquals(shelf, Backup.read(saved.backup().encode().inputStream(), LocalDate.now()).preferences.shelf)
        val badShelf = shelf.copy(positions = listOf(books.first().id, books.first().id))
        assertTrue(runCatching { repository.updatePreferences { copy(shelf = badShelf) } }.isFailure)
        assertTrue(runCatching { saved.backup().copy(preferences = Preferences(shelf = badShelf))
            .validate(LocalDate.now()) }.isFailure)
        repository.removeBook(books[1].id)
        val after = repository.snapshot()
        assertEquals(listOf(books[2].id, books[0].id), after.shelf.positions)
        assertEquals(mapOf(books[0].id to Facing.SPINE), after.shelf.facing)
        assertTrue(after.shelf.groupByReading)
        after.backup().validate(LocalDate.now())
    }

    @Test fun shelfSceneSurvivesBackupAndReanchorsOnDeletionEvenWithoutManualSorting() = runBlocking {
        repository.setPlan(Plan())
        repository.saveBook(book, reading)
        val other = Book(title = "Vizinho")
        repository.saveBook(other, Reading(bookId = other.id, status = ReadingStatus.READING))
        val item = ShelfDecoration(kind = "PLANT", anchor = book.id, angle = 2)
        val wall = ShelfScene("LINEN", listOf(item))
        repository.updatePreferences { copy(shelf = ShelfSettings(scene = wall)) }
        val backup = repository.snapshot().backup()
        val saved = Backup.read(backup.encode().inputStream(), LocalDate.now())
        close()
        open()
        repository.restore(saved, emptyShelf = true)
        assertEquals(wall, repository.snapshot().shelf.scene)
        repository.removeBook(book.id)
        val changed = repository.snapshot()
        assertEquals(other.id, changed.shelf.scene.objects.single().anchor)
        changed.backup().validate(LocalDate.now())
        repository.removeBook(other.id)
        assertTrue(repository.snapshot().shelf.scene.objects.isEmpty())
    }

    @Test fun restoreDuringOnboardingKeepsTheAddedBookAndImportsTheMissingPlan() = runBlocking {
        repository.saveBook(book, reading)
        val imported = Book(title = "Outro exemplar")
        val saved = Plan(previousBooks = 4)
        val archive = Backup(1, listOf(saved), Preferences(appearance = Appearance.DARK),
            listOf(imported), listOf(Reading(bookId = imported.id, status = ReadingStatus.READING)),
            emptyList(), emptyList(), emptyList())
        repository.restore(archive, emptyShelf = false)
        val library = repository.snapshot()
        assertEquals(saved, library.plan)
        assertEquals(Appearance.DARK, library.preferences.appearance)
        assertEquals(setOf(imported.id, book.id), library.byBook.keys)
        assertEquals(reading, library.byReading[reading.id])
    }

    @Test fun backupRoundTripIsIdempotentAndRejectsCorruptionOrPartialConflicts() = runBlocking {
        val card = Entry(readingId = reading.id, kind = EntryKind.CARD, body = "A ideia", question = "Qual?", day = day)
        val data = Backup(1, listOf(Plan(name = "Bruno", previousBooks = 6)), Preferences(appearance = Appearance.DARK),
            listOf(book), listOf(reading), listOf(session), listOf(card), listOf(card.answer(null, Recall.EASY, day)))
        val decoded = Backup.read(data.encode().inputStream(), LocalDate.now())
        repository.restore(decoded, emptyShelf = true)
        assertEquals(data, repository.snapshot().backup())
        repository.restore(decoded, emptyShelf = false)
        assertEquals(1, repository.snapshot().sessions.size)
        val additional = Book(title = "Não deve ser salvo")
        val conflict = data.copy(books = listOf(book, additional),
            readings = listOf(reading, Reading(bookId = additional.id, status = ReadingStatus.WISHLIST)),
            sessions = listOf(session.copy(note = "Divergência")))
        val failure = runCatching { repository.restore(conflict, emptyShelf = false) }
        assertEquals(Issue.IMPORT_CONFLICT, (failure.exceptionOrNull() as LibraryConflict).issue)
        assertEquals(data, repository.snapshot().backup())
        for (invalid in listOf(data.copy(version = 999), data.copy(sessions = listOf(session.copy(seconds = 0))),
            data.copy(books = listOf(book.copy(coverUrl = "https://example.invalid/image"))),
            data.copy(readings = emptyList()), data.copy(books = listOf(book, book)))) {
            assertTrue(runCatching { Backup.read(invalid.encode().inputStream(), LocalDate.now()) }.isFailure)
        }
        assertTrue(runCatching { Backup.read("{}".byteInputStream(), LocalDate.now()) }.isFailure)
    }
}
