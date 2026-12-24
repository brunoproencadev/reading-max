package br.com.readingmax.data

import androidx.room.*
import br.com.readingmax.domain.*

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

class PlanConverters {
    @TypeConverter fun minutes(value: List<Int>) = value.joinToString(",")
    @TypeConverter fun parseMinutes(value: String) = value.split(",").map(String::toInt)
    @TypeConverter fun formats(value: List<Format>) = value.joinToString(",")
    @TypeConverter fun parseFormats(value: String) = value.split(",").map(Format::valueOf)
}

@Database(
    entities = [BookRow::class, ReadingRow::class, SessionRow::class, TimerRow::class,
        PlanRow::class, PreferenceRow::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(PlanConverters::class)
abstract class ReadingDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao
}

@Dao
interface LibraryDao {
    @Query("SELECT * FROM plans ORDER BY rowid DESC")
    suspend fun plans(): List<PlanRow>

    @Query("SELECT * FROM preferences WHERE slot = 1")
    suspend fun preferences(): PreferenceRow?

    @Query("SELECT * FROM books ORDER BY addedAt DESC, rowid DESC")
    suspend fun books(): List<BookRow>

    @Query("SELECT * FROM readings ORDER BY rowid DESC")
    suspend fun readings(): List<ReadingRow>

    @Query("SELECT * FROM sessions ORDER BY day DESC, createdAt DESC, rowid DESC")
    suspend fun sessions(): List<SessionRow>

    @Query("SELECT * FROM timer WHERE slot = 1")
    suspend fun timer(): TimerRow?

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
