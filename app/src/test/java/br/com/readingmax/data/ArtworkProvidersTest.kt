package br.com.readingmax.data

import br.com.readingmax.data.artwork.*
import br.com.readingmax.domain.Format
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArtworkProvidersTest {
    private val isbn = "9788535914115"
    private val id = "01a164a2-c260-7f54-86de-b5c0577a9eab"
    private val cover = "https://public.kafka.com.br/covers/$isbn.jpg"
    private val side = "https://public.kafka.com.br/assets/$isbn/spine.png"
    private fun bau() = JSONObject("""
        {"id":"$id","isbn":"$isbn","product_form":"BC","images":[{"url":"$cover"},{"url":"$side"}],
         "assets":[{"kind":"01","mode":"03","audiences":["00"],"url":"$cover"},
          {"kind":"56","mode":"03","audiences":["00"],"url":"$side"},
          {"kind":"02","url":"https://public.kafka.com.br/assets/$isbn/back.jpg"},
          {"kind":"45","url":"https://public.kafka.com.br/assets/$isbn/placeholder.jpg"},
          {"kind":"29","url":"https://public.kafka.com.br/assets/$isbn/full.jpg"},
          {"kind":"56","audiences":["01"],"url":"https://public.kafka.com.br/assets/$isbn/restricted.jpg"}],
         "measures":[{"measure_type":"01","measurement":"22","unit":"cm"},
          {"measure_type":"03","measurement":"15","unit":"mm"}]}
    """)
    @Test fun respectsIsbnProductAudienceAndOnixFaceInsteadOfImageOrder() {
        val result = parseBau(bau(), isbn, Format.PRINT)
        assertEquals(listOf(ImageType.FRONT, ImageType.SPINE, ImageType.WRAP), result.images.map { it.type })
        assertEquals(side, result.images.single { it.type == ImageType.SPINE }.url)
        assertEquals(15f / 220f, result.spineRatio!!, .0001f)
        assertTrue(parseBau(bau(), "9788535914849", Format.PRINT).images.isEmpty())
        assertTrue(parseBau(bau(), isbn, Format.DIGITAL).images.isEmpty())
        assertTrue(parseBau(bau().put("product_form",""), isbn, Format.PRINT).images.all { it.review })
        assertTrue(parseBau(bau().put("images", null).put("assets", null), isbn, Format.PRINT).images.isEmpty())
    }

    @Test fun discardsAnUntrustedHostOrMismatchedPathEvenOnAValidRecord() {
        val wrong = listOf("http://public.kafka.com.br/covers/$isbn.jpg",
            "https://public.kafka.com.br:9443/covers/$isbn.jpg", "https://attacker@public.kafka.com.br/covers/$isbn.jpg",
            "https://public.kafka.com.br.invalid/covers/$isbn.jpg", "https://public.kafka.com.br/covers/9788525406798.jpg",
            "https://public.kafka.com.br/assets/$isbn/%2e%2e/other.jpg", "https://public.kafka.com.br/organizations/$id/logo.jpg",
            "https://public.kafka.com.br/covers/$isbn.jpg?redirect=https://example.com")
        wrong.forEach { url ->
            val item = JSONObject("""{"title":"Leite derramado","isbn":"$isbn","cover_url":"$url"}""")
            assertTrue(url, brazilianImages(item, isbn).isEmpty())
        }
        val item = JSONObject("""{"title":"Leite derramado","isbn":"$isbn","cover_url":"$cover"}""")
        assertEquals(cover, brazilianImages(item, isbn).single().url)
        assertTrue(brazilianImages(item, "9788525406798").isEmpty())
    }

    @Test fun ignoresWorkCoversAndRequiresConfirmationOfTextMatches() {
        val json = JSONObject("""{"results":[{"work":{"credits":[{"role":"A01","name":"Chico Buarque"}]},
           "editions":[{"title":"Leite derramado","isbn":"$isbn","product_form":"BC","language":"por",
           "publisher":{"name":"Companhia das Letras"},"year":2009,"images":[{"url":"$cover"}]},
           {"title":"Leite derramado","product_form":"EA","isbn":"9788525406798"}]}]}""")
        val hit = bauHits(json, Format.PRINT).single()
        assertEquals("Chico Buarque", hit.book.author)
        assertEquals("Companhia das Letras", hit.book.publisher)
        assertEquals(2009, hit.book.year)
        assertEquals(isbn, hit.book.isbn)
        assertEquals("", hit.book.coverUrl)
    }

    @Test fun googleRequiresExactIndustryIdentifierAndAttributionAndDisallowsExportAndOffline() {
        val response = JSONObject("""{"items":[{"id":"another","volumeInfo":{"industryIdentifiers":[
           {"type":"ISBN_13","identifier":"9788535914849"}],"imageLinks":{"large":"https://books.google.com/books/content?id=another&img=1"}}},
           {"id":"AbCd","volumeInfo":{"industryIdentifiers":[{"type":"ISBN_13","identifier":"$isbn"}],
           "imageLinks":{"large":"http://books.google.com/books/content?id=AbCd&img=1&zoom=3",
           "thumbnail":"https://books.google.com/books/content?id=AbCd&img=1&zoom=1"}}}]}""")
        val image = googleImages(response, isbn).single()
        assertTrue(image.url.startsWith("https://"))
        assertTrue(image.url.endsWith("zoom=3"))
        assertEquals("https://books.google.com/books?id=AbCd", image.link)
        assertFalse(image.offline)
        assertFalse(image.exportable)
        assertTrue(googleImages(response, "9788525406798").isEmpty())
    }
}
