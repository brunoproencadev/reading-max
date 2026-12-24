package br.com.readingmax.domain

import org.junit.Assert.*
import org.junit.Test

class ScanCandidatesTest {
    @Test fun normalizesPrintedNumbersAndChoosesTheLegibleRotation() {
        val candidates = scanCandidates(listOf(listOf("77", "xq"), listOf(
            "Dom Casmurro", "Machado de Assis", "ISBN 85-254-0679-1", "978-85-254-0679-8")))
        assertEquals(listOf("9788525406798", "Machado de Assis", "Dom Casmurro"), candidates)
        assertTrue(scanCandidates(listOf(listOf("9788525406790"))).isEmpty())
        assertTrue(scanCandidates(emptyList()).isEmpty())
    }
}
