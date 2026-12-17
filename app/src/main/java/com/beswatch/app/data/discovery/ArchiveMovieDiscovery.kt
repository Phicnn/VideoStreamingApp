package com.beswatch.app.data.discovery

import com.beswatch.app.data.archive.ArchiveAvailability
import com.beswatch.app.data.archive.ArchiveDetails
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.archive.ArchiveFailure
import com.beswatch.app.data.archive.ArchivePage
import com.beswatch.app.data.archive.ArchiveRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import java.text.Normalizer
import java.util.Locale

/** POC-02C.1 Archive discovery states. PLAYER_FOUND is reserved; it is never emitted. */
enum class ArchiveDiscoveryState {
    SEARCHING,
    FILM_FOUND,
    MEDIA_UNRESOLVED,
    NO_MATCH,
    AMBIGUOUS_MATCH,
    TIMEOUT,
    ERROR,
    UNAVAILABLE,
    PLAYER_FOUND,
}

enum class ArchiveMatchBand { STRONG, CONFIRMATION, REJECT }

data class ArchiveDiscoveryMovie(
    val tmdbId: Int,
    val title: String,
    val originalTitle: String,
    val year: Int?,
    val sourceRevision: String = SOURCE_REVISION,
) {
    companion object {
        const val SOURCE_REVISION = "archive-feature-films-v1"
    }
}

data class ArchiveDiscoveryCandidate(
    val identifier: String,
    val title: String,
    val year: Int?,
    val score: Int,
    val band: ArchiveMatchBand,
    val availability: ArchiveAvailability,
    val playableFilename: String?,
    val license: String?,
    val yearMismatch: Boolean = false,
    /** True only when Archive metadata/details were fetched for this candidate. */
    val detailsFetched: Boolean = false,
) {
    val playable: Boolean get() = band != ArchiveMatchBand.REJECT && playableFilename != null

    /** Only an explicit user tap may act on a candidate. */
    val actionable: Boolean get() = playable
}

data class ArchiveDiscoveryResult(
    val state: ArchiveDiscoveryState,
    val candidates: List<ArchiveDiscoveryCandidate> = emptyList(),
    val rejected: List<ArchiveDiscoveryCandidate> = emptyList(),
    val notes: List<String> = emptyList(),
    val fromCache: Boolean = false,
)

/** Matcher: Turkish/diacritic/punctuation normalization plus The/A/An removal. */
object ArchiveTitleMatcher {
    private val leadingArticles = setOf("the", "a", "an")

    fun normalize(value: String): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFKD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
        val folded = buildString {
            decomposed.forEach { character ->
                append(
                    when (character) {
                        'ı' -> 'i'
                        'ş' -> 's'
                        'ğ' -> 'g'
                        'ç' -> 'c'
                        'ö' -> 'o'
                        'ü' -> 'u'
                        else -> character
                    },
                )
            }
        }
        val tokens = folded.replace(Regex("[^a-z0-9]+"), " ").trim()
            .split(' ')
            .filter { it.isNotEmpty() }
        val withoutArticle = if (tokens.size > 1 && tokens.first() in leadingArticles) tokens.drop(1) else tokens
        return withoutArticle.joinToString(" ")
    }

    fun year(value: String?): Int? = value?.trim()?.take(4)?.toIntOrNull()?.takeIf { it in 1000..9999 }

    data class ResolvedCandidateTitle(val title: String, val year: Int?)

    /**
     * Archive docs sometimes carry the release year only in the title (e.g. "The General 1926")
     * with an empty date/year field. A clearly trailing/parenthesized 1900–2099 year is extracted
     * and stripped for title comparison; arbitrary inner numbers are never treated as a year.
     */
    fun resolveCandidateTitle(rawTitle: String, date: String?): ResolvedCandidateTitle {
        val stripped = extractTrailingYear(rawTitle)
        val title = stripped?.title ?: rawTitle
        // A real metadata date wins over the title-embedded year, but the title is still stripped
        // for comparison ("Metropolis (1927)" compares as "Metropolis").
        val yearValue = year(date) ?: stripped?.year
        return ResolvedCandidateTitle(title, yearValue)
    }

    private fun extractTrailingYear(rawTitle: String): ResolvedCandidateTitle? {
        val trimmed = rawTitle.trim()
        val parenthesized = Regex("""^(.*?)\s*[\(\[\{]\s*((?:19|20)\d{2})\s*[\)\]\}]\s*$""")
            .find(trimmed)
        val bare = Regex("""^(.*?)[\s\-–—]+((?:19|20)\d{2})\s*$""").find(trimmed)
        val match = parenthesized ?: bare ?: return null
        val title = match.groupValues[1].trim()
        val yearValue = match.groupValues[2].toIntOrNull()?.takeIf { it in 1900..2099 }
        if (title.isEmpty() || yearValue == null) return null
        return ResolvedCandidateTitle(title, yearValue)
    }

    fun match(
        title: String,
        originalTitle: String,
        movieYear: Int?,
        candidateTitle: String,
        candidateYear: Int?,
    ): ArchiveMatch {
        val candidate = normalize(candidateTitle)
        if (candidate.isEmpty()) return ArchiveMatch(0, ArchiveMatchBand.REJECT, false)
        val targets = listOf(normalize(title), normalize(originalTitle)).filter { it.isNotEmpty() }
        if (targets.isEmpty()) return ArchiveMatch(0, ArchiveMatchBand.REJECT, false)
        val exact = targets.any { it == candidate }
        if (!exact) return ArchiveMatch(0, ArchiveMatchBand.REJECT, false)
        val diff = if (movieYear == null || candidateYear == null) null else candidateYear - movieYear
        val yearMismatch = diff != null && kotlin.math.abs(diff) > 1
        val base = when {
            diff == 0 -> 100
            diff == null -> 70
            kotlin.math.abs(diff) <= 1 -> 72
            else -> 40
        }
        if (yearMismatch) return ArchiveMatch(base, ArchiveMatchBand.REJECT, true)
        return ArchiveMatch(base, bandFor(base), false)
    }

    private fun bandFor(score: Int): ArchiveMatchBand = when {
        score >= 75 -> ArchiveMatchBand.STRONG
        score >= 50 -> ArchiveMatchBand.CONFIRMATION
        else -> ArchiveMatchBand.REJECT
    }

    data class ArchiveMatch(val score: Int, val band: ArchiveMatchBand, val yearMismatch: Boolean)
}

/** Public Archive.org JSON APIs only; no HTML parsing, tokens or request bodies. */
interface ArchiveDiscoverySource {
    val host: String get() = "archive.org"
    suspend fun search(titleQuery: String, year: Int?): ArchivePage
    suspend fun details(identifier: String): ArchiveDetails
}

class ArchiveRepositoryDiscoverySource(
    private val repository: ArchiveRepository = ArchiveRepository(),
) : ArchiveDiscoverySource {
    override suspend fun search(titleQuery: String, year: Int?): ArchivePage =
        repository.search(1, titleQuery, year)

    override suspend fun details(identifier: String): ArchiveDetails = repository.details(identifier)
}

/** In-memory LRU metadata cache with TTL; keyed by movie identity + source revision. */
class ArchiveDiscoveryCache(
    private val maxEntries: Int = MAX_ENTRIES,
    private val ttlMillis: Long = TTL_MILLIS,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private data class Key(
        val tmdbId: Int,
        val title: String,
        val originalTitle: String,
        val year: Int?,
        val sourceRevision: String,
    )

    private data class Entry(val result: ArchiveDiscoveryResult, val storedAt: Long)

    private val entries = object : LinkedHashMap<Key, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Entry>?) = size > maxEntries
    }

    fun get(movie: ArchiveDiscoveryMovie): ArchiveDiscoveryResult? = synchronized(entries) {
        val key = keyOf(movie) ?: return null
        val entry = entries[key] ?: return null
        if (clock() - entry.storedAt > ttlMillis) {
            entries.remove(key)
            return null
        }
        entry.result.copy(fromCache = true)
    }

    fun put(movie: ArchiveDiscoveryMovie, result: ArchiveDiscoveryResult) = synchronized(entries) {
        val key = keyOf(movie) ?: return
        entries[key] = Entry(result.copy(fromCache = false), clock())
    }

    fun invalidate(tmdbId: Int) = synchronized(entries) {
        entries.keys.filter { it.tmdbId == tmdbId }.forEach(entries::remove)
    }

    fun invalidateAll() = synchronized(entries) { entries.clear() }

    private fun keyOf(movie: ArchiveDiscoveryMovie): Key? {
        val title = ArchiveTitleMatcher.normalize(movie.title)
        val original = ArchiveTitleMatcher.normalize(movie.originalTitle)
        if (title.isEmpty() && original.isEmpty()) return null
        return Key(movie.tmdbId, title, original, movie.year, movie.sourceRevision)
    }

    private companion object {
        const val MAX_ENTRIES = 32
        const val TTL_MILLIS = 10 * 60 * 1_000L
    }
}

/**
 * Bounded Archive.org discovery for a TMDb movie. Uses only the existing public search/details
 * JSON APIs, a 15 s total deadline, global concurrency ≤ 4 with at most 1 request per archive.org
 * host, cancellable coroutines and an in-memory metadata cache. It never emits playback proof.
 */
class ArchiveMovieDiscovery(
    private val source: ArchiveDiscoverySource = ArchiveRepositoryDiscoverySource(),
    private val enabled: () -> Boolean = { true },
    private val deadlineMillis: Long = TOTAL_DEADLINE_MILLIS,
    private val globalConcurrency: Int = 4,
    private val hostConcurrency: Int = 1,
    private val maxCandidates: Int = 6,
    private val cache: ArchiveDiscoveryCache = ArchiveDiscoveryCache(),
) {
    private val globalPermits = Semaphore(globalConcurrency.coerceIn(1, 4))
    private val hostPermits = Semaphore(hostConcurrency.coerceAtLeast(1))

    suspend fun discover(movie: ArchiveDiscoveryMovie): ArchiveDiscoveryResult {
        if (!enabled()) {
            cache.invalidateAll()
            return ArchiveDiscoveryResult(ArchiveDiscoveryState.UNAVAILABLE)
        }
        cache.get(movie)?.let { return it }
        val result = try {
            withTimeout(deadlineMillis) { discoverWithinDeadline(movie) }
        } catch (timeout: TimeoutCancellationException) {
            ArchiveDiscoveryResult(ArchiveDiscoveryState.TIMEOUT)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: ArchiveFailure) {
            when (failure.kind) {
                com.beswatch.app.data.archive.ArchiveErrorKind.TIMEOUT ->
                    ArchiveDiscoveryResult(ArchiveDiscoveryState.TIMEOUT)
                com.beswatch.app.data.archive.ArchiveErrorKind.UNAVAILABLE ->
                    ArchiveDiscoveryResult(ArchiveDiscoveryState.UNAVAILABLE)
                else -> ArchiveDiscoveryResult(ArchiveDiscoveryState.ERROR)
            }
        } catch (_: Exception) {
            ArchiveDiscoveryResult(ArchiveDiscoveryState.ERROR)
        }
        if (result.state in CACHEABLE_STATES) cache.put(movie, result)
        return result
    }

    fun invalidateCache(tmdbId: Int) = cache.invalidate(tmdbId)

    private data class ScoredEntry(
        val entry: ArchiveEntry,
        val resolved: ArchiveTitleMatcher.ResolvedCandidateTitle,
        val match: ArchiveTitleMatcher.ArchiveMatch,
    )

    private suspend fun discoverWithinDeadline(movie: ArchiveDiscoveryMovie): ArchiveDiscoveryResult {
        val entries = search(movie)
        if (entries.isEmpty()) return ArchiveDiscoveryResult(ArchiveDiscoveryState.NO_MATCH)
        val scored = entries.map { entry ->
            val resolved = ArchiveTitleMatcher.resolveCandidateTitle(entry.title, entry.date)
            ScoredEntry(
                entry = entry,
                resolved = resolved,
                match = ArchiveTitleMatcher.match(
                    title = movie.title,
                    originalTitle = movie.originalTitle,
                    movieYear = movie.year,
                    candidateTitle = resolved.title,
                    candidateYear = resolved.year,
                ),
            )
        }
        val rejected = scored.filter { it.match.band == ArchiveMatchBand.REJECT }
        val sameTitleDifferentYear = scored.count { it.match.yearMismatch }
        val matches = scored.filter { it.match.band != ArchiveMatchBand.REJECT }
            .sortedByDescending { it.match.score }
            .take(maxCandidates)
        if (matches.isEmpty()) {
            return ArchiveDiscoveryResult(
                state = ArchiveDiscoveryState.NO_MATCH,
                rejected = rejected.map { candidate(it, null) },
                notes = noteYearMismatch(rejected),
            )
        }
        // Details are always fetched before any ambiguity decision, so AMBIGUOUS rows carry real
        // playable media instead of null-detail "no media" placeholders.
        val details = fetchDetails(matches)
        val candidates = details.map { (scoredEntry, detail) -> candidate(scoredEntry, detail) }
        val strongCandidates = candidates.filter { it.band == ArchiveMatchBand.STRONG }
        val strongPlayable = strongCandidates.filter { it.playable }
        val playable = candidates.filter { it.playable }
        val ambiguous = strongCandidates.size >= 2 || sameTitleDifferentYear > 0
        if (ambiguous) {
            return ArchiveDiscoveryResult(
                state = ArchiveDiscoveryState.AMBIGUOUS_MATCH,
                candidates = candidates,
                rejected = rejected.map { candidate(it, null) },
                notes = noteYearMismatch(rejected),
            )
        }
        return when {
            strongPlayable.size == 1 && playable.size == 1 -> ArchiveDiscoveryResult(
                state = ArchiveDiscoveryState.FILM_FOUND,
                candidates = candidates,
                rejected = rejected.map { candidate(it, null) },
                notes = noteYearMismatch(rejected),
            )
            playable.isNotEmpty() -> ArchiveDiscoveryResult(
                state = ArchiveDiscoveryState.FILM_FOUND,
                candidates = candidates,
                rejected = rejected.map { candidate(it, null) },
                notes = noteYearMismatch(rejected),
            )
            else -> ArchiveDiscoveryResult(
                state = ArchiveDiscoveryState.MEDIA_UNRESOLVED,
                candidates = candidates,
                rejected = rejected.map { candidate(it, null) },
                notes = noteYearMismatch(rejected),
            )
        }
    }

    private suspend fun search(movie: ArchiveDiscoveryMovie): List<ArchiveEntry> {
        // Archive advancedsearch's year date filter is malformed server-side and returns HTTP 200
        // with an error body; discovery therefore searches title-only (deterministic) and keeps the
        // TMDb year locally for matching. 15 s deadline/host limits/cache/cancellation are unchanged.
        val queries = buildList {
            if (movie.title.isNotBlank()) add(movie.title.trim())
            if (movie.originalTitle.isNotBlank() && movie.originalTitle != movie.title) {
                add(movie.originalTitle.trim())
            }
        }.distinct()
        val seen = LinkedHashMap<String, ArchiveEntry>()
        for (title in queries) {
            currentCoroutineContext().ensureActive()
            val page = source.search(title, null)
            page.entries.forEach { entry -> seen.putIfAbsent(entry.identifier, entry) }
            if (seen.size >= MAX_SEARCH_ENTRIES) break
        }
        return seen.values.take(MAX_SEARCH_ENTRIES)
    }

    private suspend fun fetchDetails(
        matches: List<ScoredEntry>,
    ): List<Pair<ScoredEntry, ArchiveDetails?>> = coroutineScope {
        matches.map { scoredEntry ->
            async {
                val detail = try {
                    globalPermits.withPermit {
                        hostPermits.withPermit {
                            currentCoroutineContext().ensureActive()
                            source.details(scoredEntry.entry.identifier)
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                scoredEntry to detail
            }
        }.awaitAll()
    }

    private fun candidate(
        scoredEntry: ScoredEntry,
        detail: ArchiveDetails?,
    ): ArchiveDiscoveryCandidate {
        val playable = detail != null && detail.availability == ArchiveAvailability.AVAILABLE &&
            detail.videos.isNotEmpty()
        return ArchiveDiscoveryCandidate(
            identifier = scoredEntry.entry.identifier,
            title = scoredEntry.resolved.title,
            year = scoredEntry.resolved.year,
            score = scoredEntry.match.score,
            band = scoredEntry.match.band,
            availability = detail?.availability ?: ArchiveAvailability.OUTSIDE_COLLECTION,
            playableFilename = detail?.videos?.firstOrNull()?.filename?.takeIf { playable },
            license = detail?.license,
            yearMismatch = scoredEntry.match.yearMismatch,
            detailsFetched = detail != null,
        )
    }

    private fun noteYearMismatch(rejected: List<ScoredEntry>): List<String> {
        val rows = rejected.filter { it.match.yearMismatch }
        if (rows.isEmpty()) return emptyList()
        return listOf(
            "Aynı başlık farklı yıl: " + rows.take(3).joinToString(", ") { scoredEntry ->
                "${scoredEntry.resolved.title} (${scoredEntry.resolved.year ?: "?"})"
            },
        )
    }

    private companion object {
        const val TOTAL_DEADLINE_MILLIS = 15_000L
        const val MAX_SEARCH_ENTRIES = 20
        val CACHEABLE_STATES = setOf(
            ArchiveDiscoveryState.FILM_FOUND,
            ArchiveDiscoveryState.MEDIA_UNRESOLVED,
            ArchiveDiscoveryState.NO_MATCH,
            ArchiveDiscoveryState.AMBIGUOUS_MATCH,
        )
    }
}
