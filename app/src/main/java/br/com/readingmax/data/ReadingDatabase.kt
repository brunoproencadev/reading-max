package br.com.readingmax.data

import androidx.room.*
import br.com.readingmax.domain.*
import kotlinx.serialization.json.Json

@Entity(tableName = "plans", primaryKeys = ["id"])
data class PlanRow(@Embedded val plan: Plan)

@Entity(tableName = "preferences")
data class PreferenceRow(@Embedded val preferences: Preferences, @PrimaryKey val slot: Int = 1)

@Entity(tableName = "books", primaryKeys = ["id"])
data class BookRow(@Embedded val book: Book)

@Entity(
    tableName = "readings",
    primaryKeys = ["id"],
    foreignKeys = [ForeignKey(BookRow::class, ["id"], ["bookId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("bookId")],
)
data class ReadingRow(@Embedded val reading: Reading)

@Entity(
    tableName = "sessions",
    primaryKeys = ["id"],
    foreignKeys = [ForeignKey(ReadingRow::class, ["id"], ["readingId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("readingId")],
)
data class SessionRow(@Embedded val session: Session)

@Entity(
    tableName = "timer",
    foreignKeys = [ForeignKey(ReadingRow::class, ["id"], ["readingId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("readingId")],
)
data class TimerRow(@Embedded val timer: Timer, @PrimaryKey val slot: Int = 1)

@Entity(
    tableName = "entries", primaryKeys = ["id"],
    foreignKeys = [ForeignKey(ReadingRow::class, ["id"], ["readingId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("readingId")],
)
data class EntryRow(@Embedded val entry: Entry)

@Entity(
    tableName = "attempts", primaryKeys = ["id"],
    foreignKeys = [ForeignKey(EntryRow::class, ["id"], ["cardId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["cardId", "day"], unique = true)],
)
data class AttemptRow(@Embedded val attempt: ReviewAttempt)

class PlanConverters {
    @TypeConverter fun minutes(value: List<Int>) = value.joinToString(",")
    @TypeConverter fun parseMinutes(value: String) = value.split(",").map(String::toInt)
    @TypeConverter fun formats(value: List<Format>) = value.joinToString(",")
    @TypeConverter fun parseFormats(value: String) = value.split(",").map(Format::valueOf)
    @TypeConverter fun shelf(value: ShelfSettings): String = Json.encodeToString(value)
    @TypeConverter fun parseShelf(value: String): ShelfSettings = Json.decodeFromString(value)
}

@Database(
    entities = [BookRow::class, ReadingRow::class, SessionRow::class, TimerRow::class,
        PlanRow::class, PreferenceRow::class, EntryRow::class, AttemptRow::class, EditionArtworkRow::class],
    version = 7,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7)],
    exportSchema = true,
)
@TypeConverters(PlanConverters::class, ImageConverters::class)
abstract class ReadingDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao
    abstract fun artwork(): ArtworkIndex
}

@Dao
interface LibraryDao {
    @Query("SELECT * FROM plans ORDER BY rowid DESC")
    suspend fun plans(): List<PlanRow>

    @Query("SELECT * FROM preferences WHERE slot = 1")
    suspend fun preferences(): PreferenceRow?

    @Query("SELECT * FROM books ORDER BY addedAt DESC, rowid DESC")
    suspend fun books(): List<BookRow>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun book(id: String): BookRow?

    @Query("SELECT * FROM readings ORDER BY rowid DESC")
    suspend fun readings(): List<ReadingRow>

    @Query("SELECT * FROM sessions ORDER BY day DESC, createdAt DESC, rowid DESC")
    suspend fun sessions(): List<SessionRow>

    @Query("SELECT * FROM timer WHERE slot = 1")
    suspend fun timer(): TimerRow?

    @Query("SELECT * FROM entries ORDER BY day DESC, rowid DESC")
    suspend fun entries(): List<EntryRow>

    @Query("SELECT * FROM attempts ORDER BY day DESC, rowid DESC")
    suspend fun attempts(): List<AttemptRow>

    @Upsert suspend fun saveEntry(row: EntryRow)
    @Insert suspend fun addAttempt(row: AttemptRow)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun removeEntry(id: String)

    @Insert suspend fun addPlan(row: PlanRow)
    @Upsert suspend fun savePreferences(row: PreferenceRow)
    @Upsert suspend fun saveBook(row: BookRow)
    @Upsert suspend fun saveReading(row: ReadingRow)
    @Upsert suspend fun saveSession(row: SessionRow)
    @Upsert suspend fun saveTimer(row: TimerRow)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun removeBook(id: String)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun removeSession(id: String)

    @Query("DELETE FROM timer WHERE id = :id")
    suspend fun clearTimer(id: String)
}
