package com.yourname.app.data.archive

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArchiveRepositorySearchTest {
    private val filters = "collection:feature_films AND mediatype:movies AND licenseurl:*"

    @Test fun normalizationCollapsesWhitespaceAndControlsPreservingUnicode() {
        assertEquals("İstanbul Türkçe Film", ArchiveRepository.normalizeTitleQuery(" \tİstanbul\u0000Türkçe\n Film\u007f "))
        assertEquals("", ArchiveRepository.normalizeTitleQuery("\r\n\t\u0000"))
        assertEquals("İ".repeat(160), ArchiveRepository.normalizeTitleQuery("İ".repeat(161)))
        assertEquals("x".repeat(159), ArchiveRepository.normalizeTitleQuery("x".repeat(159) + " yz"))
    }

    @Test fun titleOperatorsQuotesAndBackslashesStayInsideOneLiteralPhrase() {
        val uri = ArchiveRepository.searchUri(1, "  A\\B\" OR title:* (İstanbul)\nFilm  ")
        val expected = filters + " AND title:\"A\\\\B\\\" OR title:* (İstanbul) Film\""
        assertEquals(expected, uri.getQueryParameter("q"))
        assertEquals(listOf(expected), uri.getQueryParameters("q"))
        assertFalse(uri.toString().contains("İstanbul"))
        assertEquals("https", uri.scheme)
        assertEquals("archive.org", uri.authority)
        assertEquals("/advancedsearch.php", uri.path)
        assertNull(uri.fragment)
    }

    @Test fun blankTitleKeepsDefaultFiltersAndBoundedPageRequest() {
        for (page in 1..5) {
            val uri = ArchiveRepository.searchUri(page, " \n ")
            assertEquals(filters, uri.getQueryParameter("q"))
            assertEquals("20", uri.getQueryParameter("rows"))
            assertEquals(page.toString(), uri.getQueryParameter("page"))
            assertEquals("json", uri.getQueryParameter("output"))
            assertEquals(listOf("identifier", "title", "year", "date"), uri.getQueryParameters("fl[]"))
            assertEquals(listOf("downloads desc", "identifier asc"), uri.getQueryParameters("sort[]"))
            assertEquals(setOf("q", "fl[]", "sort[]", "rows", "page", "output"), uri.queryParameterNames)
        }
    }

    @Test fun requestUsesTheSameNormalizedAndBoundedTitleAsTheUi() {
        val uri = ArchiveRepository.searchUri(1, " a\t" + "b".repeat(200))
        assertEquals(filters + " AND title:\"a " + "b".repeat(158) + "\"", uri.getQueryParameter("q"))
    }

    @Test fun pagesOutsideTheFivePageBoundaryFailBeforeARequestExists() {
        for (page in listOf(Int.MIN_VALUE, -1, 0, 6, Int.MAX_VALUE)) {
            try {
                ArchiveRepository.searchUri(page, "film")
                fail("Accepted page $page")
            } catch (failure: ArchiveFailure) {
                assertEquals(ArchiveErrorKind.UNAVAILABLE, failure.kind)
            }
        }
    }
}
