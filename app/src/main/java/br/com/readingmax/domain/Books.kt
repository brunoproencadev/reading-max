package br.com.readingmax.domain

import java.text.Normalizer

private val accents = Regex("\\p{M}+")
fun String.searchKey(): String = Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD)
    .replace(accents, "")

fun Book.matches(query: String): Boolean {
    val key = query.searchKey()
    if (key.isEmpty()) return true
    val digits = key.filter(Char::isDigit)
    return title.searchKey().contains(key) || author.searchKey().contains(key) ||
        genre.searchKey().contains(key) || (isbn.isNotEmpty() &&
        (normalizeIsbn(query) == isbn || (digits.isNotEmpty() && digits in isbn && key.all { it in "0123456789- " })))
}
