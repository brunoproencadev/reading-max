package br.com.readingmax.domain

/** Source proportions are available before a view requests any bitmap. */
internal data class ShelfItem(
    val volume: Volume,
    val frontRatio: Float? = null,
    val spineRatio: Float? = null,
    val depthRatio: Float? = null,
    val hasFront: Boolean = false,
    val hasSpine: Boolean = false,
) {
    val id get() = volume.book.id
    val thickness: Float get() {
        fun Float?.valid() = this?.takeIf { it.isFinite() && it in .008f.. .55f }
        val pages = volume.book.length
        return spineRatio.valid() ?: depthRatio.valid()
            ?: pages?.let { (.025f + it * .000245f).coerceIn(.055f, .29f) } ?: .115f
    }
}

internal data class ShelfSlot(
    val volume: Volume,
    val cover: Boolean,
    val x: Float,
    val width: Float,
    val height: Float,
) {
    val right get() = x + width
}

internal data class DecorationSlot(val item: ShelfDecoration, val x: Float, val width: Float) {
    val height = width * 1.2f
}

internal data class ShelfRow(val books: List<ShelfSlot>, val objects: List<DecorationSlot> = emptyList()) {
    val key = books.firstOrNull()?.volume?.book?.id ?: "decor-${objects.first().item.id}"
    val height = maxOf(books.maxOfOrNull { it.height } ?: 0f, objects.maxOfOrNull { it.height } ?: 0f)
    val needsPicker = books.any { it.width < 48f }
}

private data class Dimensions(
    val item: ShelfItem, val height: Float, val cover: Float, val spine: Float, val forced: Facing,
) {
    val priority: Int get() = when {
        forced != Facing.AUTO -> -1
        item.hasFront && item.volume.reading.status == ReadingStatus.READING -> if (item.hasSpine) 5 else 6
        item.hasFront && !item.hasSpine -> 4
        item.hasFront -> 3
        !item.hasSpine -> 1
        else -> 0
    }
}

private fun ShelfItem.measure(height: Float, settings: ShelfSettings): Dimensions {
    val book = volume.book
    val facing = when {
        settings.view == ShelfView.COVERS || book.format != Format.PRINT -> Facing.COVER
        settings.view == ShelfView.SPINES -> Facing.SPINE
        else -> settings.facing[id] ?: Facing.AUTO
    }
    // Keep the edition's silhouette stable while images decode. Most trim
    // sizes differ only slightly. Never let very wide art crowd out a row.
    val aspect = frontRatio?.takeIf { it.isFinite() }?.coerceIn(.48f, .85f) ?: .66f
    val trim = ((book.isbn.ifEmpty { book.title }.hashCode().ushr(1) % 10) / 100f)
    val h = height * (1f - trim)
    val width = h * aspect + minOf(2.4f, thickness * h * .14f)
    val side = (h * thickness).coerceIn(if (hasSpine) 10f else 13f, h * .36f)
    return Dimensions(this, h, width, side, facing)
}

// Pick one focal volume per physical span of bindings. Explicit fronts consume
// that span. A good original spine stays visible unless this is the active read
// or it is the only way to offer a cover in this group.
private fun highlights(books: List<Dimensions>, width: Float): Set<Int> {
    val picks = mutableSetOf<Int>()
    val explicit = books.any { it.forced == Facing.COVER }
    var previous = -2
    val span = (width * .29f).coerceIn(90f, 128f)
    var used = 0f
    var best = -1
    var alreadyHighlighted = false
    for (i in books.indices) {
        val book = books[i]
        // A run of labels can give up more space for the real fronts than
        // a run of photographed bindings. Use actual widths, never column numbers.
        used += book.spine * if (book.item.hasFront && !book.item.hasSpine) 1.45f else 1f
        if (book.forced == Facing.COVER) alreadyHighlighted = true
        if (book.priority > 0 && (best == -1 || book.priority > books[best].priority ||
                (book.priority == books[best].priority && book.cover > books[best].cover))) best = i
        if (used >= span || i == books.lastIndex) {
            if (!alreadyHighlighted && best >= 0) {
                val candidate = books[best]
                val needsFirst = picks.isEmpty() && !explicit
                val fullRun = used >= span * (if (candidate.priority >= 4) .44f else .82f)
                if (needsFirst || (candidate.priority >= 3 && fullRun && best - previous > 1)) {
                    picks += best
                    previous = best
                }
            }
            used = 0f
            alreadyHighlighted = false
            best = -1
        }
    }
    return picks
}

internal fun layoutShelf(items: List<ShelfItem>, widthDp: Float, settings: ShelfSettings): List<ShelfRow> {
    if (items.isEmpty() || !widthDp.isFinite() || widthDp <= 0f) return emptyList()
    val coverMode = settings.view == ShelfView.COVERS
    val height = if (coverMode) {
        val columns = (widthDp / 102f).toInt().coerceIn(1, 5)
        (widthDp / columns * 1.45f).coerceIn(128f, 185f)
    } else (widthDp * .365f).coerceIn(116f, 154f)
    val books = items.map { it.measure(height, settings) }
    val picks = if (settings.view == ShelfView.MIXED) highlights(books, widthDp) else emptySet()
    val rows = mutableListOf<ShelfRow>()
    val decorations = settings.scene.objects.filter { it.model != null }.groupBy { it.anchor }
    var slots = mutableListOf<ShelfSlot>()
    var objects = mutableListOf<DecorationSlot>()
    val gap = if (coverMode) 2.5f else .65f
    var cursor = 0f

    fun finishRow() {
        if (slots.isEmpty() && objects.isEmpty()) return
        rows += ShelfRow(slots, objects)
        slots = mutableListOf()
        objects = mutableListOf()
        cursor = 0f
    }

    fun reserve(width: Float): Float {
        if (cursor + width > widthDp) finishRow()
        val start = cursor
        cursor += width + gap
        return start
    }

    fun decorate(neighbors: List<ShelfDecoration>, after: Boolean) {
        for (item in neighbors) if (item.after == after) {
            val factor = if (item.model == ShelfObject.PLANT) .72f else .53f
            val width = (height * factor * (.82f + item.scale * .18f)).coerceAtLeast(48f).coerceAtMost(widthDp)
            val x = reserve(width)
            objects += DecorationSlot(item, x, width)
        }
    }

    for ((i, book) in books.withIndex()) {
        val neighbors = decorations[book.item.id].orEmpty()
        decorate(neighbors, after = false)
        val cover = book.forced == Facing.COVER || i in picks
        val natural = if (cover) book.cover else book.spine
        val width = minOf(widthDp, natural)
        val x = reserve(width)
        slots += ShelfSlot(book.item.volume, cover, x, width, book.height * (width / natural))
        decorate(neighbors, after = true)
    }
    finishRow()
    return rows
}
