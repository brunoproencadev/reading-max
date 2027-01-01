package br.com.readingmax.data

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CatalogTest {
    private val sample = JSONObject("""
        {"docs":[{"key":"/works/OL1003040W","title":"Dom Casmurro","author_name":["Machado de Assis"],
            "cover_i":647501,"editions":{"docs":[{"key":"/books/OL9157135M","title":"Dom Casmurro",
            "isbn":["8525406791"],"language":["por"],"publisher":["L&PM"],"publish_date":["2002"],
            "cover_i":10558903}]}}]}
    """)

    @Test fun usesEditionCoverAndRejectsMismatchedIsbn() {
        val hit = searchHits(sample, "9788525406798").single()
        assertEquals("L&PM", hit.book.publisher)
        assertEquals(2002, hit.book.year)
        assertEquals("9788525406798", hit.book.isbn)
        assertEquals(null, hit.book.length)
        assertEquals("https://covers.openlibrary.org/b/id/10558903-L.jpg?default=false", hit.book.coverUrl)
        assertTrue(searchHits(sample, "9780306406157").isEmpty())
        assertTrue(searchHits(JSONObject(), null).isEmpty())
    }

    @Test fun workOnlyResultsNeverPretendToHaveTheCoverOfASpecificEdition() {
        sample.getJSONArray("docs").getJSONObject(0).remove("editions")
        assertEquals("", searchHits(sample, null).single().book.coverUrl)
        val editions = editions(JSONObject("""{"entries":[
            {"title":"O vale","covers":[-1,421],"isbn_13":["9788525406798"]},
            {"title":"O vale","covers":[611],"isbn_13":["9780306406157"]}]}"""), "Ana")
        assertEquals("https://covers.openlibrary.org/b/id/421-L.jpg?default=false", editions[0].book.coverUrl)
        assertEquals("https://covers.openlibrary.org/b/id/611-L.jpg?default=false", editions[1].book.coverUrl)
    }

    @Test fun triesTheSpecificEditionThenOnlyItsExactIsbn() {
        val book = searchHits(sample, null).single().book
        assertEquals(listOf("https://covers.openlibrary.org/b/id/10558903-L.jpg?default=false",
            "https://covers.openlibrary.org/b/isbn/9788525406798-L.jpg?default=false"),
            book.coverCandidates().map { it.url })
        assertEquals(listOf(CoverOrigin.ISBN), book.copy(coverUrl = "").coverCandidates().map { it.origin })
        assertTrue(book.copy(coverUrl = "https://example.org/a.jpg", isbn = "oops").coverCandidates().isEmpty())
    }

    @Test fun exactIsbnCanMatchAnEditionOtherThanTheFirst() {
        val editions = sample.getJSONArray("docs").getJSONObject(0).getJSONObject("editions").getJSONArray("docs")
        editions.put(JSONObject("""{"title":"Outra edição","isbn":["9780306406157"],"number_of_pages":155}"""))
        val book = searchHits(sample, "9780306406157").single().book
        assertEquals("Outra edição", book.title)
        assertEquals(155, book.length)
        assertEquals("", book.coverUrl)
    }

    @Test fun handlesMissingBrazilianFieldsAndDoesNotAcceptAnArbitraryImageUrl() {
        val brazil = JSONObject("""{"isbn":"9788535902778","title":"Um livro","authors":[],"page_count":0,
            "year":null,"cover_url":"http://example.invalid/missing.jpg"}""")
        val hit = brazilianHit(brazil, "9788535902778")!!
        assertNull(hit.book.length)
        assertNull(hit.book.year)
        assertEquals("", hit.book.coverUrl)
        assertNull(brazilianHit(brazil, "9788525406798"))
    }

    @Test fun brazilianCatalogPreservesOnlyExactApprovedCoverReferences() {
        val record = JSONObject("""{"isbn":"9788535914115","title":"Leite derramado"}""")
        fun reference(url: String) = brazilianHit(record.put("cover_url", url), "9788535914115")!!.book
        val trusted = "https://covers.openlibrary.org/b/id/10558903-L.jpg?default=false"
        assertEquals(trusted, reference(trusted).coverUrl)
        assertEquals("", reference("https://covers.openlibrary.org.evil.example/b/id/1-L.jpg").coverUrl)
        assertEquals("", reference("https://covers.openlibrary.org/b/isbn/9788525406798-L.jpg").coverUrl)
        assertEquals("", reference("https://covers.openlibrary.org/b/id/789-M.jpg?default=false").coverUrl)
    }

    @Test fun preservesNamesWhenTheEditionIsTheOnlySourceOfAuthorship() {
        val item = JSONObject("""{"entries":[{"title":"O jardim","contributors":[
            {"role":"Author","name":"Ana"},{"role":"Autora","name":"Clara"},
            {"role":"Translator","name":"Clara"},{"role":"Illustrator","name":"Paula"},
            {"name":"Rui"},{"name":"Rui"},{"role":"Prefácio","name":"Maria"},{"name":""}]}]}""")
        val book = editions(item, "").single().book
        assertEquals("Ana, Clara", book.author)
        assertEquals("Clara", book.translator)
        assertEquals("Paula", book.illustrator)
        assertEquals("Rui, Maria", book.otherCredits)
        assertEquals("Ana, Clara", editions(item, "Ana, Paula").single().book.author)
    }

    @Test fun separatesOnlyExplicitlyCreditedContributors() {
        val item = JSONObject("""{"entries":[{"title":"O jardim","contributors":[
            {"role":"Translator","name":"Lia"},{"role":"Ilustração","name":"Paula"},
            {"role":"Support","name":"Rui"}]}]}""")
        val book = editions(item, "Ana, Lia, Paula, Rui").single().book
        assertEquals("Ana, Rui", book.author)
        assertNull(book.otherCredits)
        assertEquals("Lia", book.translator)
        assertEquals("Paula", book.illustrator)
        assertEquals("Ana, Lia", editions(JSONObject("""{"entries":[{"title":"O jardim"}]}"""),
            "Ana, Lia").single().book.author)
    }

    @Test fun onlyVerifiedPublisherRecordsResolveMissingCoversAndCredits() {
        val record = JSONObject("""{"isbn":"9786555114744","title":"O Leão, a Feiticeira e o Guarda-roupa",
            "publisher":"HarperCollins Brasil","authors":["C. S. Lewis", "Ronald Kyrmse", "Pauline Baynes"]}""")
        val hit = brazilianHit(record, "9786555114744")!!.book
        assertEquals("C. S. Lewis", hit.author)
        assertEquals("Ronald Kyrmse", hit.translator)
        assertEquals("Pauline Baynes", hit.illustrator)
        assertTrue(hit.coverCandidates().first().url.startsWith("https://harpercollins.com.br/cdn/shop/files/9786555114744_"))
        val other = brazilianHit(record.put("isbn", "9780306406157"), "9780306406157")!!.book
        assertEquals("C. S. Lewis, Ronald Kyrmse, Pauline Baynes", other.author)
        assertNull(other.translator)
        assertEquals(listOf(CoverOrigin.ISBN), other.coverCandidates().map { it.origin })
        assertEquals("Meu cadastro", hit.copy(author = "Meu cadastro").withPublisherCredits().author)
        assertEquals("9786555114744", publisherMatches("978-65-5511-474-4").single().book.isbn)
        assertTrue(publisherMatches("narnia").any { it.book.isbn == "9786555114744" })
        assertTrue(publisherMatches("9780306406157").isEmpty())
    }

    @Test fun existingBooksAndNewRegistrationsMatchOnlyTheirOwnVolume() {
        val mago = editionMatrix.first()
        val lion = editionMatrix[1]
        val hit = publisherMatches("978-65-6005-016-7").singleOrNull()
        assertNotNull("Missing edition", hit)
        assertEquals(208, hit!!.book.length)
        assertEquals("por", hit.book.language)
        assertEquals(mago.isbn, publisherMatches("65-6005-016-5").single().book.isbn)
        assertEquals(mago.coverCandidates(), hit.book.coverCandidates())
        assertTrue(mago.coverCandidates().first().url.contains("/9786560050167_"))
        assertTrue(lion.coverCandidates().none { it in mago.coverCandidates() })
        assertTrue(editionMatrix.takeLast(3).all { it.coverCandidates().isEmpty() })
        assertFalse(mago.copy(format = br.com.readingmax.domain.Format.DIGITAL).coverCandidates()
            .any { it.origin == CoverOrigin.PUBLISHER })
    }

    @Test fun lookupWindowDoesNotExhaustIsbnServiceWhenScrollingALargeShelf() {
        val window = IsbnWindow()
        repeat(90) { assertTrue(window.reserve(1L)) }
        assertFalse(window.reserve(300_000L))
        assertTrue(window.reserve(300_001L))
    }

    @Test fun otherEditionsPreferPortugueseWithoutAssumingTheWorkHasOneIsbn() {
        val list = editions(JSONObject("""{"entries":[{"title":"An edition","number_of_pages":280},
            {"title":"Outra edição","languages":[{"key":"/languages/por"}],"number_of_pages":300}]}"""), "Autora")
        assertEquals("Outra edição", list.first().book.title)
        assertEquals("", list.first().book.isbn)
        assertEquals(300, list.first().book.length)
    }
}
