package com.beswatch.app.data.archive

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArchiveRepositorySearchTest {
    private val filters = "collection:feature_films AND mediatype:movies AND licenseurl:*"

    @Test fun yearParserAcceptsOnlyBlankOrFourAsciiDigitsInSupportedRange() {
        assertNull(ArchiveRepository.parseYearFilter(" \t "))
        for (year in listOf(1000, 1940, 9999)) assertEquals(year, ArchiveRepository.parseYearFilter(" $year "))
        for (value in listOf("0999", "10000", "194", "-1940", "1940.0", "１９４０", "1940 OR date:*")) {
            assertTrue(value, runCatching { ArchiveRepository.parseYearFilter(value) }.isFailure)
        }
    }

    @Test fun everySortUsesDocumentedFieldAndIdentifierTieWithExactCalendarYearRange() {
        for (year in listOf(1000, 1940, 9999)) for (sort in ArchiveSort.values()) {
            val uri = ArchiveRepository.searchUri(2, "", year, sort)
            assertEquals(filters + " AND date:[$year-01-01T00:00:00Z TO $year-12-31T23:59:59.999Z]", uri.getQueryParameter("q"))
            assertEquals(listOf(sort.queryValue, "identifier asc"), uri.getQueryParameters("sort[]"))
            assertEquals("2", uri.getQueryParameter("page"))
            assertEquals("20", uri.getQueryParameter("rows"))
            assertFalse(uri.getQueryParameters("sort[]").any { it.startsWith("year") })
        }
    }

    @Test fun yearAndSortCannotMakeTitleOperatorsEscapeTheirLiteral() {
        val title = "A\\B\" OR date:[* TO *]"
        val escaped = "A\\\\B\\\" OR date:[* TO *]"
        for (sort in ArchiveSort.values()) {
            val uri = ArchiveRepository.searchUri(1, title, 1940, sort)
            assertEquals(filters + " AND title:(AB AND date*) AND date:[1940-01-01T00:00:00Z TO 1940-12-31T23:59:59.999Z]", uri.getQueryParameter("q"))
            assertFalse(uri.getQueryParameter("q")!!.contains("date:[* TO *]"))
            assertEquals(listOf("q", "fl[]", "sort[]", "rows", "page", "output").toSet(), uri.queryParameterNames)
        }
    }

    @Test fun invalidNumericYearsFailBeforeARequestExists() {
        for (year in listOf(Int.MIN_VALUE, 999, 10000, Int.MAX_VALUE)) {
            try { ArchiveRepository.searchUri(1, "", year, ArchiveSort.DATE_NEWEST); fail("Accepted $year") }
            catch (failure: ArchiveFailure) { assertEquals(ArchiveErrorKind.UNAVAILABLE, failure.kind) }
        }
    }

    @Test fun normalizationCollapsesWhitespaceAndControlsPreservingUnicode() {
        assertEquals("İstanbul Türkçe Film", ArchiveRepository.normalizeTitleQuery(" \tİstanbul\u0000Türkçe\n Film\u007f "))
        assertEquals("", ArchiveRepository.normalizeTitleQuery("\r\n\t\u0000"))
        assertEquals("İ".repeat(160), ArchiveRepository.normalizeTitleQuery("İ".repeat(161)))
        assertEquals("x".repeat(159), ArchiveRepository.normalizeTitleQuery("x".repeat(159) + " yz"))
    }

    @Test fun titleOperatorsQuotesAndBackslashesStayInsideOneLiteralPhrase() {
        val uri = ArchiveRepository.searchUri(1, "  A\\B\" OR title:* (İstanbul)\nFilm  ")
        val query = uri.getQueryParameter("q")!!
        assertTrue(query.startsWith(filters + " AND title:("))
        assertEquals(listOf(query), uri.getQueryParameters("q"))
        assertTrue(query.endsWith("Film*)"))
        assertFalse(query.contains("title:*"))
        assertFalse(query.contains("[* TO *]"))
        assertFalse(query.contains(" OR "))
        assertFalse(uri.toString().contains("İstanbul"))
        assertEquals("https", uri.scheme)
        assertEquals("archive.org", uri.authority)
        assertEquals("/advancedsearch.php", uri.path)
        assertNull(uri.fragment)
    }

    @Test fun blankTitleKeepsDefaultFiltersAndBoundedPageRequest() {
        for (page in 1..ArchiveSource.MAX_PAGES) {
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
        assertEquals(filters + " AND title:(a AND " + "b".repeat(158) + "*)", uri.getQueryParameter("q"))
    }

    @Test fun pagesOutsideTheArchivePageBoundaryFailBeforeARequestExists() {
        for (page in listOf(Int.MIN_VALUE, -1, 0, ArchiveSource.MAX_PAGES + 1, Int.MAX_VALUE)) {
            try {
                ArchiveRepository.searchUri(page, "film")
                fail("Accepted page $page")
            } catch (failure: ArchiveFailure) {
                assertEquals(ArchiveErrorKind.UNAVAILABLE, failure.kind)
            }
        }
    }
}
