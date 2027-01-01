package br.com.readingmax.data

import br.com.readingmax.data.artwork.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class ArtworkHttpTest {
    @Test fun openLibraryFollowsOnlyAnExactBookRecordFromTheIsbnEndpoint() {
        val isbn = "https://openlibrary.org/isbn/9788535902778.json".toHttpUrl()
        val edition = "https://openlibrary.org/books/OL3609103M.json".toHttpUrl()
        assertEquals(edition, editionRedirect(isbn, "/books/OL3609103M.json"))
        assertEquals(edition, editionRedirect(isbn, edition.toString()))
        assertNull(editionRedirect(edition, "/books/OL999M.json"))
        assertNull(editionRedirect(isbn, "/works/OL1W.json"))
        assertNull(editionRedirect(isbn, "https://openlibrary.org.example.org/books/OL3609103M.json"))
        assertNull(editionRedirect(isbn, "http://openlibrary.org/books/OL3609103M.json"))
        assertNull(editionRedirect("https://www.googleapis.com/isbn/9788535902778.json".toHttpUrl(), edition.toString()))
    }

    @Test fun onlyAllowsRedirectsBetweenKnownCoverHosts() {
        val open = "https://covers.openlibrary.org/b/isbn/9788525406798-L.jpg?default=false".toHttpUrl()
        assertTrue(allowedRedirect(open, "https://ia800505.us.archive.org/view_archive.php?archive=/items/cover"))
        assertTrue(allowedRedirect(open, "/b/id/123-L.jpg"))
        assertFalse(allowedRedirect(open, "http://covers.openlibrary.org/test.png"))
        assertFalse(allowedRedirect(open, "https://ia800505.us.archive.org.example.com/test.jpg"))
        assertFalse(allowedRedirect(open, "https://localhost:3000"))
        assertFalse(allowedRedirect(open, "https://public.kafka.com.br/covers/9788525406798.jpg"))
    }

    @Test fun handlesDelaySecondsAndHttpDatesWithoutMovingBackwards() {
        assertEquals(47000L, retryTime("45", 2000))
        assertEquals(90000L, retryTime("Thu, 1 Jan 1970 00:01:30 GMT", 2000))
        assertTrue(retryTime("-1", 2000) > 2000L)
        assertTrue(retryTime(null, 2000) > 2000L)
    }
}
