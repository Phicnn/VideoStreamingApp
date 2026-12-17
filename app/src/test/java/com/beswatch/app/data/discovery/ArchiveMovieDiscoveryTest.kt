package com.beswatch.app.data.discovery

import com.beswatch.app.data.archive.ArchiveAvailability
import com.beswatch.app.data.archive.ArchiveDetails
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.archive.ArchiveFailure
import com.beswatch.app.data.archive.ArchivePage
import com.beswatch.app.data.archive.ArchiveVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ArchiveMovieDiscoveryTest {

    private fun movie(
        title: String = "Aşkın Kanunu",
        originalTitle: String = "The Law of Love",
        year: Int? = 1969,
        revision: String = ArchiveDiscoveryMovie.SOURCE_REVISION,
    ) = ArchiveDiscoveryMovie(tmdbId = 42, title = title, originalTitle = originalTitle, year = year,
        sourceRevision = revision)

    private fun entry(identifier: String, title: String, year: Int?) =
        ArchiveEntry(identifier, title, year?.toString())

    private fun detail(
        identifier: String,
        title: String,
        year: Int?,
        availability: ArchiveAvailability = ArchiveAvailability.AVAILABLE,
        videos: List<ArchiveVideo> = listOf(ArchiveVideo("$identifier.mp4", "h.264", 1_000, 90.0)),
    ) = ArchiveDetails(
        entry = entry(identifier, title, year),
        summary = null,
        runtime = null,
        license = "https://creativecommons.org/publicdomain/mark/1.0/",
        videos = videos,
        availability = availability,
    )

    private class FakeSource : ArchiveDiscoverySource {
        var searchResults: List<ArchiveEntry> = emptyList()
        var detailsById: Map<String, ArchiveDetails> = emptyMap()
        var searchDelayMillis: Long = 0
        var detailsDelayMillis: Long = 0
        var searchFailure: Exception? = null
        var failOnYearQuery: Boolean = false
        var detailsFailure: Exception? = null
        val searchQueries = mutableListOf<Pair<String, Int?>>()
        val detailRequests = mutableListOf<String>()
        val active = AtomicInteger()
        val maxActive = AtomicInteger()
        val maxGlobal = AtomicInteger()

        override suspend fun search(titleQuery: String, year: Int?): ArchivePage {
            searchQueries += titleQuery to year
            if (failOnYearQuery && year != null) {
                throw ArchiveFailure(com.beswatch.app.data.archive.ArchiveErrorKind.PARSE)
            }
            searchFailure?.let { throw it }
            if (searchDelayMillis > 0) delay(searchDelayMillis)
            return ArchivePage(searchResults, hasMore = false)
        }

        override suspend fun details(identifier: String): ArchiveDetails {
            detailRequests += identifier
            val now = active.incrementAndGet()
            maxActive.updateAndGet { maxOf(it, now) }
            maxGlobal.updateAndGet { maxOf(it, now) }
            try {
                detailsFailure?.let { throw it }
                if (detailsDelayMillis > 0) delay(detailsDelayMillis)
                return detailsById[identifier]
                    ?: throw ArchiveFailure(com.beswatch.app.data.archive.ArchiveErrorKind.UNAVAILABLE)
            } finally {
                active.decrementAndGet()
            }
        }
    }

    private fun discovery(
        source: FakeSource,
        enabled: Boolean = true,
        deadlineMillis: Long = 15_000,
        cache: ArchiveDiscoveryCache = ArchiveDiscoveryCache(),
    ) = ArchiveMovieDiscovery(
        source = source,
        enabled = { enabled },
        deadlineMillis = deadlineMillis,
        cache = cache,
    )

    @Test fun matcherNormalizesTurkishDiatricsArticlesAndBands() {
        assertEquals("askin kanunu", ArchiveTitleMatcher.normalize("Aşkın Kanunu"))
        assertEquals("law of love", ArchiveTitleMatcher.normalize("The Law of Love"))
        assertEquals("film", ArchiveTitleMatcher.normalize("  THE  Film! "))

        val strong = ArchiveTitleMatcher.match("Aşkın Kanunu", "The Law of Love", 1969, "Aşkın Kanunu", 1969)
        assertEquals(ArchiveMatchBand.STRONG, strong.band)
        assertEquals(100, strong.score)

        val nearYear = ArchiveTitleMatcher.match("Film", "The Film", 1969, "Film", 1970)
        assertEquals(ArchiveMatchBand.CONFIRMATION, nearYear.band)
        assertTrue(nearYear.score in 50..74)

        val missingYear = ArchiveTitleMatcher.match("Film", "The Film", 1969, "Film", null)
        assertEquals(ArchiveMatchBand.CONFIRMATION, missingYear.band)

        val remake = ArchiveTitleMatcher.match("Film", "The Film", 1969, "Film", 1999)
        assertEquals(ArchiveMatchBand.REJECT, remake.band)
        assertTrue(remake.yearMismatch)

        val other = ArchiveTitleMatcher.match("Film", "The Film", 1969, "Başka Film", 1969)
        assertEquals(ArchiveMatchBand.REJECT, other.band)

        val resolvedBare = ArchiveTitleMatcher.resolveCandidateTitle("The General 1926", null)
        assertEquals("The General", resolvedBare.title)
        assertEquals(1926, resolvedBare.year)
        val resolvedParen = ArchiveTitleMatcher.resolveCandidateTitle("The General (1926)", "")
        assertEquals("The General", resolvedParen.title)
        assertEquals(1926, resolvedParen.year)
        // A real metadata date wins over a title-embedded number, but the title is still stripped.
        assertEquals(1927, ArchiveTitleMatcher.resolveCandidateTitle("The General 1926", "1927").year)
        assertEquals(
            "Metropolis",
            ArchiveTitleMatcher.resolveCandidateTitle("Metropolis (1927)", "1927").title,
        )
        // Leading numbers are not treated as a trailing year.
        assertEquals("2001 A Space Odyssey", ArchiveTitleMatcher.resolveCandidateTitle("2001 A Space Odyssey", null).title)
    }

    @Test fun strongMatchWithAvailableMediaIsFilmFoundWithoutPlaybackProof() = runBlocking {
        val source = FakeSource().apply {
            searchResults = listOf(entry("ask", "Aşkın Kanunu", 1969))
            detailsById = mapOf("ask" to detail("ask", "Aşkın Kanunu", 1969))
        }
        val result = discovery(source).discover(movie())

        assertEquals(ArchiveDiscoveryState.FILM_FOUND, result.state)
        val candidate = result.candidates.single()
        assertTrue(candidate.playable)
        assertEquals(ArchiveMatchBand.STRONG, candidate.band)
        assertEquals("ask.mp4", candidate.playableFilename)
        assertEquals(listOf("Aşkın Kanunu" to null, "The Law of Love" to null), source.searchQueries)
    }

    @Test fun matchedFilmWithoutPlayableMediaIsMediaUnresolved() = runBlocking {
        val source = FakeSource().apply {
            searchResults = listOf(entry("ask", "Aşkın Kanunu", 1969))
            detailsById = mapOf("ask" to detail("ask", "Aşkın Kanunu", 1969, ArchiveAvailability.NO_MP4, emptyList()))
        }
        val result = discovery(source).discover(movie())
        assertEquals(ArchiveDiscoveryState.MEDIA_UNRESOLVED, result.state)
        assertFalse(result.candidates.single().playable)
    }

    @Test fun emptySearchIsNoMatchAndYearMismatchIsNeverSilent() = runBlocking {
        val empty = FakeSource()
        assertEquals(ArchiveDiscoveryState.NO_MATCH, discovery(empty).discover(movie()).state)

        val remake = FakeSource().apply {
            searchResults = listOf(entry("remake", "Aşkın Kanunu", 1999))
        }
        val result = discovery(remake).discover(movie())
        assertEquals(ArchiveDiscoveryState.NO_MATCH, result.state)
        assertTrue(result.notes.any { it.contains("farklı yıl") })
        assertTrue(result.rejected.single().yearMismatch)
        assertFalse(result.rejected.single().actionable)
    }

    @Test fun twoStrongCandidatesAreAmbiguousWithFetchedPlayableDetails() = runBlocking {
        val source = FakeSource().apply {
            searchResults = listOf(
                entry("a", "Aşkın Kanunu", 1969),
                entry("b", "Aşkın Kanunu", 1969),
            )
            detailsById = mapOf(
                "a" to detail("a", "Aşkın Kanunu", 1969),
                "b" to detail("b", "Aşkın Kanunu", 1969),
            )
        }
        val result = discovery(source).discover(movie())
        assertEquals(ArchiveDiscoveryState.AMBIGUOUS_MATCH, result.state)
        assertEquals(2, result.candidates.size)
        assertTrue("ambiguous candidates must carry fetched details", result.candidates.all { it.detailsFetched })
        assertTrue("ambiguous candidates must expose playable media", result.candidates.all { it.playable })
        assertEquals(2, source.detailRequests.size)
        assertTrue(result.candidates.any { it.actionable })
    }

    @Test fun theGeneral1926RemainsStrongPlayableInsideAmbiguousList() = runBlocking {
        val source = FakeSource().apply {
            searchResults = listOf(
                entry("TheGeneral1926", "The General 1926", null),
                entry("TheGeneral1926Copy", "The General 1926", null),
            )
            detailsById = mapOf(
                "TheGeneral1926" to detail("TheGeneral1926", "The General 1926", null),
                "TheGeneral1926Copy" to detail("TheGeneral1926Copy", "The General 1926", null),
            )
        }
        val general = ArchiveDiscoveryMovie(961, "The General", "The General", 1926)
        val result = discovery(source).discover(general)

        assertEquals(ArchiveDiscoveryState.AMBIGUOUS_MATCH, result.state)
        val target = result.candidates.first { it.identifier == "TheGeneral1926" }
        assertEquals(ArchiveMatchBand.STRONG, target.band)
        assertEquals(1926, target.year)
        assertTrue(target.playable)
        assertTrue(target.detailsFetched)
        assertTrue("no silent auto-selection", result.candidates.none { it.identifier == "" })
    }

    @Test fun deadlineTimeoutAndSourceFailuresAreIndependentStates() = runBlocking {
        val slow = FakeSource().apply { searchDelayMillis = 2_000 }
        assertEquals(ArchiveDiscoveryState.TIMEOUT, discovery(slow, deadlineMillis = 150).discover(movie()).state)

        val failing = FakeSource().apply { searchFailure = java.io.IOException("network") }
        assertEquals(ArchiveDiscoveryState.ERROR, discovery(failing).discover(movie()).state)

        val disabled = FakeSource()
        assertEquals(ArchiveDiscoveryState.UNAVAILABLE, discovery(disabled, enabled = false).discover(movie()).state)
        assertTrue(disabled.searchQueries.isEmpty())
    }

    @Test fun yearQueryFailureCannotAbortDeterministicTitleOnlyDiscovery() = runBlocking {
        val source = FakeSource().apply {
            failOnYearQuery = true
            searchResults = listOf(entry("general", "The General", 1926))
            detailsById = mapOf("general" to detail("general", "The General", 1926))
        }
        val general = ArchiveDiscoveryMovie(
            tmdbId = 961,
            title = "The General",
            originalTitle = "The General",
            year = 1926,
        )
        val result = discovery(source).discover(general)

        assertEquals(ArchiveDiscoveryState.FILM_FOUND, result.state)
        val candidate = result.candidates.single()
        assertEquals(ArchiveMatchBand.STRONG, candidate.band)
        assertTrue(candidate.playable)
        assertTrue("discovery must not send a year filter", source.searchQueries.all { it.second == null })
    }

    @Test fun duneLikeNoMatchIsNoMatchNotErrorAndNeverFalseMatches() = runBlocking {
        val source = FakeSource().apply {
            failOnYearQuery = true
            // Unrelated Archive result must not be treated as a Dune match.
            searchResults = listOf(entry("general", "The General", 1926))
        }
        val dune = ArchiveDiscoveryMovie(
            tmdbId = 438631,
            title = "Dune",
            originalTitle = "Dune",
            year = 2021,
        )
        val result = discovery(source).discover(dune)

        assertEquals(ArchiveDiscoveryState.NO_MATCH, result.state)
        assertTrue(result.candidates.isEmpty())
        assertTrue(result.rejected.none { it.playable })
        assertTrue("discovery must not send a year filter", source.searchQueries.all { it.second == null })
    }

    @Test fun titleEmbeddedYearMakesTheGeneral1926StrongFilmFound() = runBlocking {
        val source = FakeSource().apply {
            searchResults = listOf(entry("TheGeneral1926", "The General 1926", null))
            detailsById = mapOf("TheGeneral1926" to detail("TheGeneral1926", "The General 1926", null))
        }
        val general = ArchiveDiscoveryMovie(
            tmdbId = 961,
            title = "The General",
            originalTitle = "The General",
            year = 1926,
        )
        val result = discovery(source).discover(general)

        assertEquals(ArchiveDiscoveryState.FILM_FOUND, result.state)
        val candidate = result.candidates.single()
        assertEquals(ArchiveMatchBand.STRONG, candidate.band)
        assertEquals(1926, candidate.year)
        assertEquals("The General", candidate.title)
        assertTrue(candidate.playable)
        assertTrue(candidate.detailsFetched)
    }

    @Test fun titleYear1927StaysConfirmationAndFarYearIsExplicitMismatch() = runBlocking {
        val nearSource = FakeSource().apply {
            searchResults = listOf(
                entry("TheGeneral1926", "The General 1926", null),
                entry("TheGeneral1927", "The General (1927)", null),
            )
            detailsById = mapOf(
                "TheGeneral1926" to detail("TheGeneral1926", "The General 1926", null),
                "TheGeneral1927" to detail("TheGeneral1927", "The General (1927)", null),
            )
        }
        val general = ArchiveDiscoveryMovie(961, "The General", "The General", 1926)
        val near = discovery(nearSource).discover(general)
        assertEquals(ArchiveDiscoveryState.FILM_FOUND, near.state)
        assertEquals(1926, near.candidates.first { it.band == ArchiveMatchBand.STRONG }.year)
        assertEquals(1927, near.candidates.first { it.band == ArchiveMatchBand.CONFIRMATION }.year)
        assertTrue(near.candidates.first { it.band == ArchiveMatchBand.STRONG }.playable)

        val farSource = FakeSource().apply {
            searchResults = listOf(entry("general1999", "The General (1999)", null))
        }
        val far = discovery(farSource).discover(general)
        assertEquals(ArchiveDiscoveryState.NO_MATCH, far.state)
        assertTrue(far.notes.any { it.contains("farklı yıl") })
        assertTrue(far.rejected.single().yearMismatch)
    }

    @Test fun archiveHostConcurrencyIsOne() = runBlocking {
        val source = FakeSource().apply {
            searchResults = (1..4).map { entry("id$it", "Aşkın Kanunu", 1970) }
            detailsById = (1..4).associate { id ->
                "id$id" to detail("id$id", "Aşkın Kanunu", 1970)
            }
            detailsDelayMillis = 40
        }
        val result = discovery(source).discover(movie())
        assertEquals(ArchiveDiscoveryState.FILM_FOUND, result.state)
        assertEquals(4, source.detailRequests.size)
        assertEquals("archive.org host requests must serialize", 1, source.maxActive.get())
    }

    @Test fun cancellationPropagatesWithoutResult() = runBlocking {
        val source = FakeSource().apply {
            searchResults = listOf(entry("ask", "Aşkın Kanunu", 1969))
            detailsById = mapOf("ask" to detail("ask", "Aşkın Kanunu", 1969))
            detailsDelayMillis = 5_000
        }
        val job = launch { discovery(source).discover(movie()) }
        delay(100)
        job.cancel()
        job.join()
        assertTrue(job.isCancelled)
        assertTrue(source.active.get() <= 1)
    }

    @Test fun cacheReturnsSecondResultAndInvalidationRefetches() = runBlocking {
        var now = 1_000L
        val cache = ArchiveDiscoveryCache(clock = { now })
        val source = FakeSource().apply {
            searchResults = listOf(entry("ask", "Aşkın Kanunu", 1969))
            detailsById = mapOf("ask" to detail("ask", "Aşkın Kanunu", 1969))
        }
        val subject = discovery(source, cache = cache)
        val first = subject.discover(movie())
        assertFalse(first.fromCache)
        val second = subject.discover(movie())
        assertTrue(second.fromCache)
        assertEquals(2, source.searchQueries.size)

        subject.invalidateCache(42)
        val third = subject.discover(movie())
        assertFalse(third.fromCache)
        assertEquals(4, source.searchQueries.size)

        now += 11 * 60 * 1_000
        val expired = subject.discover(movie())
        assertFalse(expired.fromCache)
        assertEquals(6, source.searchQueries.size)

        val otherRevision = subject.discover(movie(revision = "archive-v2"))
        assertFalse(otherRevision.fromCache)
        assertEquals(8, source.searchQueries.size)
    }
}

