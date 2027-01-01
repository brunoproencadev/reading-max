package br.com.readingmax.data

import androidx.room.*
import br.com.readingmax.data.artwork.EditionImage
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class ImageOutcome { PRESENT, REVIEW, MISSING, RETRY, IDENTIFY }

// References live outside Book, so neither network responses nor pending reviews
// enter backups. The file IDs for the reader's own photos stay in the books table.
@Serializable
data class ImageSelection(
    val selected: EditionImage? = null,
    val options: List<EditionImage> = emptyList(),
    val chosen: Boolean = false,
    val approvedId: String? = null,
)

class ImageConverters {
    @TypeConverter fun encode(value: ImageSelection): String = Json.encodeToString(value)
    @TypeConverter fun decode(value: String): ImageSelection = Json.decodeFromString(value)
}

@Entity(
    tableName = "edition_artwork", primaryKeys = ["bookId", "face"],
    foreignKeys = [ForeignKey(BookRow::class, ["id"], ["bookId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("isbn", "face")],
)
data class EditionArtworkRow(
    val bookId: String,
    val isbn: String,
    val face: Face,
    val outcome: ImageOutcome,
    val firstOrigin: CoverOrigin?,
    val selection: ImageSelection = ImageSelection(),
    val checkAfter: Long = 0,
    val ratio: Float? = null,
)

@Dao
interface ArtworkIndex {
    @Query("SELECT * FROM edition_artwork ORDER BY bookId, face")
    fun observe(): Flow<List<EditionArtworkRow>>

    @Query("SELECT * FROM edition_artwork WHERE bookId = :id ORDER BY face")
    suspend fun forBook(id: String): List<EditionArtworkRow>

    @Upsert suspend fun save(rows: List<EditionArtworkRow>)

    @Query("DELETE FROM edition_artwork WHERE bookId = :id")
    suspend fun clear(id: String)

    @Query("DELETE FROM edition_artwork WHERE bookId = :id AND face = :face")
    suspend fun clearFace(id: String, face: Face)
}
