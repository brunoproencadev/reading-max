package br.com.readingmax.domain

import java.text.Collator
import java.util.Collections
import java.util.Locale
import kotlinx.serialization.Serializable

enum class ShelfView { COVERS, MIXED, SPINES, LIST }
enum class ShelfOrder { RECENT, ADDED, TITLE, AUTHOR, MANUAL }
enum class ShelfTheme { WALNUT, OAK, NIGHT }
enum class Facing { AUTO, COVER, SPINE }

data class ShelfGroup(val status: ReadingStatus?, val volumes: List<Volume>)

@Serializable
data class ShelfSettings(
    val view: ShelfView = ShelfView.COVERS,
    val order: ShelfOrder = ShelfOrder.RECENT,
    val theme: ShelfTheme = ShelfTheme.WALNUT,
    val positions: List<String> = emptyList(),
    val facing: Map<String, Facing> = emptyMap(),
    val groupByReading: Boolean = false,
) {
    fun validate(books: Set<String>) {
        require(positions.size <= books.size && positions.toSet().size == positions.size && books.containsAll(positions))
        require(books.containsAll(facing.keys))
    }

    fun withFacing(id: String, face: Facing) =
        copy(facing = if (face == Facing.AUTO) facing - id else facing + (id to face))

    fun groups(ordered: List<Volume>): List<ShelfGroup> {
        if (!groupByReading) return listOf(ShelfGroup(null, ordered))
        val byStatus = ordered.groupBy { it.reading.status }
        return listOf(ReadingStatus.READING, ReadingStatus.WISHLIST, ReadingStatus.FINISHED,
            ReadingStatus.PAUSED, ReadingStatus.DROPPED).mapNotNull { status ->
            byStatus[status]?.let { ShelfGroup(status, it) }
        }
    }

    fun arrange(volumes: List<Volume>): List<Volume> = when (order) {
        ShelfOrder.RECENT -> volumes
        ShelfOrder.ADDED -> volumes.sortedByDescending { it.book.addedAt }
        ShelfOrder.TITLE, ShelfOrder.AUTHOR -> {
            val collator = Collator.getInstance(Locale.forLanguageTag("pt-BR"))
            volumes.sortedWith(compareBy(collator) { if (order == ShelfOrder.TITLE) it.book.title else it.book.author })
        }
        ShelfOrder.MANUAL -> {
            val index = positions.withIndex().associate { it.value to it.index }
            volumes.sortedWith(compareBy<Volume> { index[it.book.id] ?: Int.MAX_VALUE }
                .thenBy { it.book.addedAt }.thenBy { it.book.id })
        }
    }

    // Swap the visible pair only. Books hidden by a filter retain their place.
    fun swap(volumes: List<Volume>, first: String, second: String): ShelfSettings {
        require(order == ShelfOrder.MANUAL)
        val ids = arrange(volumes).map { it.book.id }.toMutableList()
        val a = ids.indexOf(first)
        val b = ids.indexOf(second)
        require(a >= 0 && b >= 0)
        Collections.swap(ids, a, b)
        return copy(positions = ids)
    }
}
