package br.com.readingmax

import android.graphics.BitmapFactory
import br.com.readingmax.data.BookPhoto
import br.com.readingmax.data.Face
import br.com.readingmax.domain.Book

// Test-only scans. Provenance and rights statements are listed in docs/preview/credits.md.
internal data class PublicEdition(val book: Book, val image: String?) {
    fun photo(): BookPhoto? = image?.let { name ->
        val bitmap = requireNotNull(javaClass.getResourceAsStream("/editions/$name.jpg"))
            .use { requireNotNull(BitmapFactory.decodeStream(it)) }
        BookPhoto(Face.FRONT, bitmap)
    }
}

internal fun publicEditions(): List<PublicEdition> {
    val now = System.currentTimeMillis()
    return listOf(
        PublicEdition(Book(title = "Paulicea Desvairada", author = "Mário de Andrade",
            year = 1922, length = 143, genre = "Poesia", addedAt = now), "paulicea"),
        PublicEdition(Book(title = "The Jungle Book", author = "Rudyard Kipling",
            year = 1894, publisher = "The Century Co.", addedAt = now - 1), "jungle"),
        PublicEdition(Book(title = "The Wonderful Wizard of Oz", author = "L. Frank Baum",
            year = 1900, illustrator = "W. W. Denslow", addedAt = now - 2), "oz"),
        PublicEdition(Book(title = "Negrinha", author = "Monteiro Lobato", year = 1920, addedAt = now - 3), "negrinha"),
        PublicEdition(Book(title = "Cartas de Clara", author = "Ana Moraes", addedAt = now - 4), null),
        PublicEdition(Book(title = "Viagens aventurosas de Felício e Felizarda ao Brasil",
            author = "Ana de Castro Osório", addedAt = now - 5), "viagens"),
    )
}
