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
        assertTrue("10558903" in hit.book.coverUrl)
        assertTrue(searchHits(sample, "9780306406157").isEmpty())
        assertTrue(searchHits(JSONObject(), null).isEmpty())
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

    @Test fun separatesOnlyExplicitlyCreditedContributors() {
        val item = JSONObject("""{"entries":[{"title":"O jardim","contributors":[
            {"role":"Translator","name":"Lia"},{"role":"Ilustração","name":"Paula"},
            {"role":"Support","name":"Rui"}]}]}""")
        val book = editions(item, "Ana, Lia, Paula, Rui").single().book
        assertEquals("Ana, Rui", book.author)
        assertEquals("Lia", book.translator)
        assertEquals("Paula", book.illustrator)
        assertEquals("Ana, Lia", editions(JSONObject("""{"entries":[{"title":"O jardim"}]}"""),
            "Ana, Lia").single().book.author)
    }

    @Test fun otherEditionsPreferPortugueseWithoutAssumingTheWorkHasOneIsbn() {
        val list = editions(JSONObject("""{"entries":[{"title":"An edition","number_of_pages":280},
            {"title":"Outra edição","languages":[{"key":"/languages/por"}],"number_of_pages":300}]}"""), "Autora")
        assertEquals("Outra edição", list.first().book.title)
        assertEquals("", list.first().book.isbn)
        assertEquals(300, list.first().book.length)
    }
}
