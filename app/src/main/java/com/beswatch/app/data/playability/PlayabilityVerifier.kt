package com.beswatch.app.data.playability

import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.archive.ArchiveFailure
import com.beswatch.app.data.archive.ArchiveRepository
import com.beswatch.app.data.archive.ArchiveSource
import com.beswatch.app.data.archive.M3uCatalogRepository
import com.beswatch.app.data.archive.PlaybackDescriptor
import com.beswatch.app.data.archive.SubmittedUrlHistoryStore
import com.beswatch.app.data.archive.TilvidsRepository
import com.beswatch.app.data.catalog.ContentProvider
import com.beswatch.app.data.catalog.HomeProvider
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.util.concurrent.atomic.AtomicReference

fun interface PlayabilityVerifier {
    suspend fun verify(source: HomeSource, item: HomeSourceItem): PlayabilityRecord
}

/**
 * One probe envelope: the two socket budgets and the deadline that bounds a whole redirect chain.
 * The catalogue gets a short envelope so a card cannot hold the shelf hostage; other callers keep
 * the original, more patient budget.
 */
data class ProbeBudget(val connectMillis: Int, val readMillis: Int, val totalMillis: Long) {
    companion object {
        /** The original probe envelope (10 s connect, 10 s read, 15 s overall). */
        val DEFAULT = ProbeBudget(10_000, 10_000, 15_000)
        /** Catalogue-time probing: reveal or drop a card quickly instead of waiting a full budget. */
        val CATALOGUE = ProbeBudget(3_000, 3_000, 6_000)
    }
}

/**
 * Provider-aware verifier. Resolution is delegated to the existing repositories, so no parser or
 * availability rule is duplicated here; only a small bounded probe lives in this class.
 *
 * [archivePlayback] and [tilvidsPlayback] are injection seams for hermetic tests; the defaults call
 * the real repositories.
 */
class DefaultPlayabilityVerifier(
    private val connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
    private val archivePlayback: suspend (String) -> PlaybackDescriptor = { ArchiveRepository().resolvePlayback(it) },
    private val tilvidsPlayback: suspend (String) -> String = { TilvidsRepository(connectionFactory = connectionFactory).playback(it) },
    private val budget: ProbeBudget = ProbeBudget.DEFAULT,
    private val nowMillis: () -> Long = System::currentTimeMillis
) : PlayabilityVerifier {

    override suspend fun verify(source: HomeSource, item: HomeSourceItem): PlayabilityRecord {
        val contentKey = contentKey(item)
        return try {
            // The budget covers the whole item, not just the socket probe: Archive/Tilvids resolution
            // (metadata/detail fetch) must not hold a coordinator permit beyond the same deadline.
            val evidence = withTimeout(budget.totalMillis) {
                when (source.provider) {
                    HomeProvider.ARCHIVE -> probeStream(resolvedArchiveUri(item))
                    HomeProvider.TILVIDS -> probe(tilvidsUri(item))
                    HomeProvider.M3U -> probe(item.playbackUrl ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE))
                    HomeProvider.HLS -> probe(item.playbackUrl ?: source.url)
                    HomeProvider.WEB -> throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                }
            }
            PlayabilityRecord(source.key, source.provider, contentKey, PlayabilityState.VERIFIED, evidence,
                nowMillis(), PlayabilityTtl.of(source.provider))
        } catch (_: TimeoutCancellationException) {
            failed(source, contentKey, ArchiveErrorKind.TIMEOUT)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: ArchiveFailure) {
            failed(source, contentKey, failure.kind, failure.retryAfterSeconds)
        } catch (_: SocketTimeoutException) {
            failed(source, contentKey, ArchiveErrorKind.TIMEOUT)
        } catch (_: IOException) {
            failed(source, contentKey, ArchiveErrorKind.NETWORK)
        } catch (_: IllegalArgumentException) {
            // Repository guards (e.g. an identifier rejected before any request) mean "not playable".
            failed(source, contentKey, ArchiveErrorKind.UNAVAILABLE)
        }
    }

    private fun failed(source: HomeSource, contentKey: String, kind: ArchiveErrorKind, retryAfterSeconds: Long? = null): PlayabilityRecord =
        PlayabilityRecord(source.key, source.provider, contentKey, PlayabilityState.FAILED, null,
            nowMillis(), 0L, failure = kind, retryAfterSeconds = retryAfterSeconds)

    private suspend fun resolvedArchiveUri(item: HomeSourceItem): String {
        val identifier = item.identity.providerLocalId?.takeIf { item.identity.provider == ContentProvider.ARCHIVE } ?: item.id
        if (!ArchiveSource.validIdentifier(identifier)) throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        return archivePlayback(identifier).uri
    }

    private suspend fun tilvidsUri(item: HomeSourceItem): String {
        val uuid = item.identity.providerLocalId?.takeIf { item.identity.provider == ContentProvider.TILVIDS } ?: item.id
        if (!TilvidsRepository.validUuid(uuid)) throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        return tilvidsPlayback(uuid)
    }

    /** HLS URLs are manifest-probed; everything else is probed as a media stream. */
    private suspend fun probe(rawUrl: String): PlayabilityEvidence {
        val url = SubmittedUrlHistoryStore.validUrl(rawUrl) ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        if (!M3uCatalogRepository.isHls(url)) {
            probeStream(url)
            return PlayabilityEvidence.STREAM_PROBE
        }
        val fetched = fetch(url, readBody = true)
        if (!M3uCatalogRepository.validHlsManifest(requireNotNull(fetched.body), fetched.url))
            throw ArchiveFailure(ArchiveErrorKind.PARSE)
        return PlayabilityEvidence.MANIFEST_PROBE
    }

    /** A range/status probe only: the media body is never read or downloaded. */
    private suspend fun probeStream(rawUrl: String): PlayabilityEvidence {
        val url = SubmittedUrlHistoryStore.validUrl(rawUrl) ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        fetch(url, readBody = false)
        return PlayabilityEvidence.STREAM_PROBE
    }

    private class Fetched(val body: String?, val url: String)

    private suspend fun fetch(initialUrl: String, readBody: Boolean): Fetched = withContext(Dispatchers.IO) {
        try {
            withTimeout(budget.totalMillis) {
                coroutineScope {
                    val active = AtomicReference<HttpURLConnection?>()
                    val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
                        try { awaitCancellation() } finally { runCatching { active.get()?.disconnect() } }
                    }
                    try {
                        var current = URI(initialUrl)
                        var redirects = 0
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val connection = connectionFactory(current.toURL())
                            active.set(connection)
                            connection.connectTimeout = budget.connectMillis
                            connection.readTimeout = budget.readMillis
                            connection.instanceFollowRedirects = false
                            connection.useCaches = false
                            connection.setRequestProperty("User-Agent", "BESWatch/1.0 (Android)")
                            if (readBody) {
                                connection.setRequestProperty("Accept", "application/vnd.apple.mpegurl, application/x-mpegURL, text/plain")
                            } else {
                                connection.setRequestProperty("Range", "bytes=0-0")
                                connection.setRequestProperty("Accept", "video/*, application/octet-stream")
                            }
                            try {
                                currentCoroutineContext().ensureActive()
                                when (val status = connection.responseCode) {
                                    200, 206 -> {
                                        if (!readBody) return@coroutineScope Fetched(null, current.toString())
                                        if (connection.contentLengthLong > MAX_MANIFEST_BYTES)
                                            throw ArchiveFailure(ArchiveErrorKind.PARSE)
                                        val bytes = ByteArrayOutputStream()
                                        connection.inputStream.use { input ->
                                            val buffer = ByteArray(4096)
                                            while (true) {
                                                currentCoroutineContext().ensureActive()
                                                val count = input.read(buffer)
                                                if (count < 0) break
                                                if (bytes.size() + count > MAX_MANIFEST_BYTES)
                                                    throw ArchiveFailure(ArchiveErrorKind.PARSE)
                                                bytes.write(buffer, 0, count)
                                            }
                                        }
                                        currentCoroutineContext().ensureActive()
                                        return@coroutineScope Fetched(bytes.toString("UTF-8"), current.toString())
                                    }
                                    in REDIRECTS -> {
                                        if (redirects++ >= MAX_REDIRECTS) throw ArchiveFailure(ArchiveErrorKind.NETWORK)
                                        val next = resolveRedirect(current, connection.getHeaderField("Location"))
                                            ?: throw ArchiveFailure(ArchiveErrorKind.NETWORK)
                                        current = URI(next)
                                    }
                                    else -> throw statusFailure(status, connection)
                                }
                            } finally {
                                runCatching { connection.disconnect() }
                            }
                        }
                        @Suppress("UNREACHABLE_CODE") Fetched(null, current.toString())
                    } finally {
                        watcher.cancel()
                        runCatching { active.get()?.disconnect() }
                    }
                }
            }
        } catch (_: TimeoutCancellationException) {
            throw ArchiveFailure(ArchiveErrorKind.TIMEOUT)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: ArchiveFailure) {
            throw failure
        } catch (_: SocketTimeoutException) {
            currentCoroutineContext().ensureActive()
            throw ArchiveFailure(ArchiveErrorKind.TIMEOUT)
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            throw ArchiveFailure(ArchiveErrorKind.NETWORK)
        }
    }

    private fun resolveRedirect(current: URI, location: String?): String? {
        val target = location?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val next = runCatching { SubmittedUrlHistoryStore.validUrl(current.resolve(target).toString()) }.getOrNull() ?: return null
        if (current.scheme.equals("https", true) && URI(next).scheme.equals("http", true)) return null
        return next
    }

    private fun statusFailure(status: Int, connection: HttpURLConnection): ArchiveFailure = when (status) {
        401, 403 -> ArchiveFailure(ArchiveErrorKind.ACCESS)
        404, 410 -> ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        429 -> ArchiveFailure(ArchiveErrorKind.RATE_LIMIT,
            connection.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1, 3600) ?: 30)
        in 300..399 -> ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        else -> ArchiveFailure(ArchiveErrorKind.NETWORK)
    }

    /** A durable content key when one exists; provider-local id otherwise. Never a title or row index. */
    private fun contentKey(item: HomeSourceItem): String =
        item.identity.content?.id?.toString() ?: item.identity.providerLocalId ?: item.id

    companion object {
        internal const val MAX_MANIFEST_BYTES = 64 * 1024
        internal const val MAX_REDIRECTS = 5
        private val REDIRECTS = setOf(301, 302, 303, 307, 308)
    }
}
