package br.com.readingmax.data

import br.com.readingmax.domain.Book
import br.com.readingmax.domain.normalizeIsbn
import br.com.readingmax.domain.searchKey

// Curated edition metadata. Cover URLs are reviewed here, never loaded from a backup or arbitrary API field.
internal data class PublisherEdition(
    val book: Book,
    val cover: String,
    val series: String,
    val page: String,
)

// Checked 2027-01-01. The gallery for the hardcover editions provides front artwork.
// An alternate view of the same front is not a spine.
private val records = listOf(
    PublisherEdition(
        Book(title = "O Leão, a Feiticeira e o Guarda-roupa", author = "C. S. Lewis",
            translator = "Ronald Kyrmse", illustrator = "Pauline Baynes",
            length = 208, year = 2023, language = "por", isbn = "9786555114744",
            publisher = "HarperCollins Brasil", source = "HarperCollins Brasil", genre = "Fantasia"),
        "https://harpercollins.com.br/cdn/shop/files/9786555114744_1200x1200.jpg?v=1792684224",
        "As Crônicas de Nárnia",
        "https://harpercollins.com.br/products/as-cronicas-de-narnia-colecao-de-luxo-o-leao-a-feiticeira-e-o-guarda-roupa-cs-lewis",
    ),
    PublisherEdition(
        Book(title = "O Sobrinho do Mago", author = "C. S. Lewis",
            translator = "Ronald Kyrmse", illustrator = "Pauline Baynes",
            length = 208, year = 2023, language = "por", isbn = "9786560050167",
            publisher = "HarperCollins Brasil", source = "HarperCollins Brasil", genre = "Fantasia"),
        "https://harpercollins.com.br/cdn/shop/files/9786560050167_1200x1200.jpg?v=1792676977",
        "As Crônicas de Nárnia",
        "https://harpercollins.com.br/products/as-cronicas-de-narnia-edicao-de-luxo-o-sobrinho-do-mago-cs-lewis",
    ),
)

internal val publisherEditions = records.associateBy { it.book.isbn }

internal fun publisherMatches(query: String): List<CatalogHit> {
    val isbn = normalizeIsbn(query)
    val key = query.searchKey()
    return records.filter { (book, _, series) ->
        if (isbn != null) isbn == book.isbn else key.length >= 4 &&
            (key in book.title.searchKey() || key in book.author.searchKey() || key in series.searchKey())
    }.map { CatalogHit(it.book) }
}

internal fun Book.withPublisherCredits(): Book {
    val record = publisherEditions[isbn]?.book ?: return this
    val combined = listOfNotNull(record.author, record.translator, record.illustrator).joinToString(", ")
    if (source != "BrasilAPI" || author != combined || translator != null || illustrator != null) return this
    return copy(author = record.author, translator = record.translator, illustrator = record.illustrator)
}
