package br.com.readingmax.domain

private val printedIsbn = Regex("""(?<![0-9])(?:97[89][ -]?)?(?:[0-9][ -]?){9}[0-9Xx](?![0-9])""")

fun scanCandidates(rotations: List<List<String>>): List<String> {
    val lines = rotations.flatten().map { it.trim() }.filter { it.isNotBlank() }
    val codes = lines.flatMap { line ->
        printedIsbn.findAll(line).mapNotNull { normalizeIsbn(it.value) }
    }.distinct()
    val candidates = rotations.map { group ->
        group.map { it.trim() }.filter { it.length in 3..200 && it.count(Char::isLetter) >= 3 }
            .filterNot { printedIsbn.containsMatchIn(it) }
    }.maxByOrNull { group -> group.sumOf { it.count(Char::isLetter) } }.orEmpty().distinctBy { it.searchKey() }
    val joined = candidates.take(3).joinToString(" ").takeIf { candidates.size > 1 && it.length <= 200 }
    return (codes + listOfNotNull(joined) + candidates.sortedByDescending { it.length })
        .distinctBy { it.searchKey() }.take(10)
}
