package br.com.readingmax.domain

import java.text.Collator
import java.util.Collections
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.Serializable

enum class ShelfView { COVERS, MIXED, SPINES, LIST }
enum class ShelfOrder { RECENT, ADDED, TITLE, AUTHOR, MANUAL }
enum class ShelfTheme { WALNUT, OAK, NIGHT }
enum class ShelfWall { WALNUT, OAK, NIGHT, PLASTER, WOOD, LINEN, STUDY, PLAIN }
enum class ShelfObject { PLANT, CLOCK }
enum class Facing { AUTO, COVER, SPINE }

data class ShelfGroup(val status: ReadingStatus?, val volumes: List<Volume>)

// Keep catalog IDs as strings on disk. Only known entries may select an asset.
@Serializable
data class ShelfDecoration(
    val id: String = UUID.randomUUID().toString(),
    val kind: String,
    val anchor: String,
    val after: Boolean = true,
    val angle: Int = 1,
    val scale: Int = 1,
) {
    val model get() = ShelfObject.entries.firstOrNull { it.name == kind }

    fun position(ids: List<String>) = ids.indexOf(anchor) + if (after) 1 else 0

    fun move(ids: List<String>, offset: Int): ShelfDecoration {
        if (ids.isEmpty() || anchor !in ids) return this
        val index = (position(ids) + offset).coerceIn(0, ids.size)
        return if (index == 0) copy(anchor = ids.first(), after = false)
        else copy(anchor = ids[index - 1], after = true)
    }
}

@Serializable
data class ShelfScene(val wall: String = "", val objects: List<ShelfDecoration> = emptyList()) {
    fun withObject(item: ShelfDecoration) = copy(objects = if (objects.any { it.id == item.id }) {
        objects.map { if (it.id == item.id) item else it }
    } else objects + item)

    fun withoutObject(id: String) = copy(objects = objects.filterNot { it.id == id })

    fun validate(books: Set<String>) {
        require(wall.length <= 64 && objects.size <= MAX_OBJECTS)
        require(objects.distinctBy { it.id }.size == objects.size)
        objects.forEach {
            require(it.id.length == 36 && UUID.fromString(it.id).toString() == it.id)
            require(it.kind.length <= 64 && it.anchor in books && it.angle in 0..2 && it.scale in 0..2)
        }
    }

    companion object {
        const val MAX_OBJECTS = 64
    }
}

@Serializable
data class ShelfSettings(
    val view: ShelfView = ShelfView.COVERS,
    val order: ShelfOrder = ShelfOrder.RECENT,
    val theme: ShelfTheme = ShelfTheme.WALNUT,
    val positions: List<String> = emptyList(),
    val facing: Map<String, Facing> = emptyMap(),
    val groupByReading: Boolean = false,
    val scene: ShelfScene = ShelfScene(),
) {
    val wall get() = ShelfWall.entries.firstOrNull { it.name == scene.wall } ?: ShelfWall.valueOf(theme.name)

    fun validate(books: Set<String>) {
        require(positions.size <= books.size && positions.toSet().size == positions.size && books.containsAll(positions))
        require(books.containsAll(facing.keys))
        scene.validate(books)
    }

    fun withoutBook(id: String, ordered: List<Volume>): ShelfSettings {
        if (id !in positions && id !in facing && scene.objects.none { it.anchor == id }) return this
        val ids = groups(ordered).flatMap { group -> group.volumes.map { it.book.id } }
        val index = ids.indexOf(id)
        val next = ids.getOrNull(index + 1)
        val previous = ids.getOrNull(index - 1)
        val objects = scene.objects.mapNotNull { item ->
            when {
                item.anchor != id -> item
                next != null -> item.copy(anchor = next, after = false)
                previous != null -> item.copy(anchor = previous, after = true)
                else -> null
            }
        }
        return copy(positions = positions - id, facing = facing - id, scene = scene.copy(objects = objects))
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
