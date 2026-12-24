package br.com.readingmax.domain

data class Suggestion(
    val book: Book,
    val reason: Reason,
    val inShelf: Boolean,
    val score: Int,
)

enum class Reason { GENRE, WISHLIST, AUTHOR, SHORT, SELECTION }

private data class Pick(val title: String, val author: String, val genre: String, val short: Boolean = false)

private val selections = listOf(
    Pick("Dom Casmurro", "Machado de Assis", "Romance"),
    Pick("Sobre a brevidade da vida", "Sêneca", "Filosofia", true),
    Pick("O Hobbit", "J. R. R. Tolkien", "Fantasia"),
    Pick("Quarto de despejo", "Carolina Maria de Jesus", "Biografia"),
    Pick("O mundo assombrado pelos demônios", "Carl Sagan", "Ciência"),
    Pick("Brasil: uma biografia", "Lilia Schwarcz e Heloisa Starling", "História"),
    Pick("A psicologia financeira", "Morgan Housel", "Negócios"),
    Pick("Em busca de sentido", "Viktor E. Frankl", "Psicologia"),
    Pick("A hora da estrela", "Clarice Lispector", "Romance", true),
    Pick("Meditações", "Marco Aurélio", "Filosofia"),
    Pick("O mágico de Oz", "L. Frank Baum", "Fantasia"),
    Pick("Eu sei por que o pássaro canta na gaiola", "Maya Angelou", "Biografia"),
    Pick("Sete breves lições de física", "Carlo Rovelli", "Ciência", true),
    Pick("1808", "Laurentino Gomes", "História"),
    Pick("A estratégia do oceano azul", "W. Chan Kim e Renée Mauborgne", "Negócios"),
    Pick("Rápido e devagar", "Daniel Kahneman", "Psicologia"),
)

fun Library.suggestions(): List<Suggestion> {
    val plan = plan ?: return emptyList()
    val preferences = plan.genres.split(",").map { it.searchKey() }.filter { it.isNotBlank() }
    val goal = plan.objective.searchKey()
    val favorites = readings.filter { (it.rating ?: 0) >= 4 }.map {
        byBook.getValue(it.bookId).author.searchKey()
    }.filter { it.isNotBlank() }.toSet()
    val shortDays = plan.minutes.filter { it > 0 }.average() <= 20
    val existing = books.map { it.title.searchKey() }.toSet()
    val completed = readings.filter { it.finishedOn != null }.map { byBook.getValue(it.bookId).title.searchKey() }.toSet()
    fun candidate(book: Book, shelf: Boolean, short: Boolean): Suggestion {
        val genre = book.genre.searchKey()
        val matches = genre.isNotEmpty() && (genre in preferences || genre in goal)
        val favorite = book.author.searchKey() in favorites
        val compact = short && shortDays
        var points = if (shelf) 3 else 0
        if (shelf && book.owned) points += 2
        if (shelf && book.format in plan.formats) points += 1
        if (matches) points += 5
        if (favorite) points += 4
        if (compact) points += 2
        val reason = when {
            matches -> Reason.GENRE
            favorite -> Reason.AUTHOR
            shelf -> Reason.WISHLIST
            compact -> Reason.SHORT
            else -> Reason.SELECTION
        }
        return Suggestion(book, reason, shelf, points)
    }
    val queued = volumes.filter {
        it.reading.status == ReadingStatus.WISHLIST && it.book.title.searchKey() !in completed
    }.map { candidate(it.book, true, it.book.format == Format.PRINT && (it.book.length ?: Int.MAX_VALUE) <= 140) }
    val other = selections.filter { it.title.searchKey() !in existing }.map {
        candidate(Book(title = it.title, author = it.author, genre = it.genre,
            format = plan.formats.first(), owned = false), false, it.short)
    }
    return (queued + other).sortedByDescending { it.score }.distinctBy { it.book.title.searchKey() }
}
