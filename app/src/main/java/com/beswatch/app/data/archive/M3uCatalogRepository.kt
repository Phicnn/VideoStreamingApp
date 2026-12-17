package com.beswatch.app.data.archive

import com.beswatch.app.data.catalog.WyzieMediaIdentity
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/** One card in a remote M3U movie/series catalogue. Logos are metadata only, never fetched here. */
data class M3uCatalogItem(val title: String, val videoUrl: String, val posterUrl: String? = null,
    val resumeId: String? = null, val subtitleIdentity: WyzieMediaIdentity? = null,
    /** Optional raw logical binding identity; presentation equality alone must not preserve a holder. */
    val bindingId: String? = null)

/** Ordinary .m3u catalogues; .m3u8 entries remain whole HLS streams. DASH is not installed. */
class M3uCatalogRepository(private val timeoutMillis: Long = 30_000,
    private val connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }) {
    companion object {
        internal const val MAX_PLAYLIST_BYTES = 2 * 1024 * 1024
        const val MAX_ITEMS = 2000
        private val videoExtensions = setOf("mp4", "m4v", "mov", "webm", "mkv", "m3u8", "ts")
        private val logoPattern = Regex("tvg-logo\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        private val attributePattern = Regex("(?:^|\\s)([A-Za-z][A-Za-z0-9_-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')")
        private val entryIdPattern = Regex("[A-Za-z0-9][A-Za-z0-9_.-]{0,119}")
        internal fun validEntryId(value: String) = entryIdPattern.matches(value)
        internal fun validHlsManifest(body: String, url: String): Boolean {
            if (body.toByteArray(Charsets.UTF_8).size > 64 * 1024) return false
            val lines = body.removePrefix("\uFEFF").lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            if (lines.firstOrNull() != "#EXTM3U") return false
            val master = lines.any { it.startsWith("#EXT-X-STREAM-INF:") }
            val media = lines.any { it.startsWith("#EXT-X-TARGETDURATION:") && it.substringAfter(':').toIntOrNull()?.let { value -> value > 0 } == true }
            if (!master && !media) return false
            val tags = if (master) "#EXT-X-STREAM-INF:" else "#EXTINF:"
            val entries = lines.indices.filter { lines[it].startsWith(tags) }
            return entries.isNotEmpty() && entries.all { index ->
                val next = lines.subList(index + 1, lines.size).asSequence().takeWhile { !it.startsWith(tags) }.firstOrNull { !it.startsWith('#') }
                next != null && resolveHttpUrl(URI(url), next) != null
            }
        }
        fun supports(url: String): Boolean = safeHttpUri(url)?.path?.endsWith(".m3u", true) == true
        fun isHls(url: String): Boolean = safeHttpUri(url)?.path?.endsWith(".m3u8", true) == true
        private fun safeHttpUri(text: String): URI? = SubmittedUrlHistoryStore.validUrl(text)?.let { URI(it) }
        private fun resolveHttpUrl(base: URI, text: String): String? = runCatching {
            if (text.length > 8192) null else SubmittedUrlHistoryStore.validUrl(base.resolve(text.trim()).toString())
        }.getOrNull()
        private fun titleDelimiter(metadata: String): Int {
            var quote: Char? = null
            for ((index, character) in metadata.withIndex()) {
                if (quote != null) { if (character == quote) quote = null }
                else if (character == '\"' || character == '\'') quote = character
                else if (character == ',') return index
            }
            return -1
        }

        private fun subtitleIdentity(attributes: Map<String, List<String>>): WyzieMediaIdentity? {
            val type = attributes["filmhub-content-type"]?.singleOrNull()
            val tmdb = attributes["filmhub-tmdb-id"]
            val imdb = attributes["filmhub-imdb-id"]
            val id = when {
                tmdb != null && imdb == null -> tmdb.singleOrNull()?.takeIf(WyzieMediaIdentity::validTmdb)
                imdb != null && tmdb == null -> imdb.singleOrNull()?.takeIf(WyzieMediaIdentity::validImdb)
                else -> null
            } ?: return null
            val season = attributes["filmhub-season"]
            val episode = attributes["filmhub-episode"]
            return when (type) {
                "movie" -> if (season == null && episode == null) WyzieMediaIdentity.from(id) else null
                "episode" -> {
                    val seasonValue = season?.singleOrNull() ?: return null
                    val episodeValue = episode?.singleOrNull() ?: return null
                    WyzieMediaIdentity.from(id, seasonValue, episodeValue)
                }
                else -> null
            }
        }

        fun parse(playlistText: String, playlistUrl: String): List<M3uCatalogItem> {
            val base = safeHttpUri(playlistUrl) ?: return emptyList()
            require(playlistText.toByteArray(Charsets.UTF_8).size <= MAX_PLAYLIST_BYTES) { "Playlist too large" }
            require(!playlistText.lineSequence().any { it.trim().removePrefix("\uFEFF").startsWith("#EXT-X", true) }) { "HLS manifests are not catalogues" }
            val entries = ArrayList<M3uCatalogItem>()
            val seen = HashSet<String>()
            val seenIds = HashSet<String>()
            val duplicateIds = HashSet<String>()
            var pendingTitle: String? = null
            var pendingPoster: String? = null
            var pendingId: String? = null
            var pendingSubtitle: WyzieMediaIdentity? = null
            for (raw in playlistText.lineSequence()) {
                val line = raw.trim().removePrefix("\uFEFF")
                if (line.startsWith("#EXTINF:", true)) {
                    val metadata = line.substringAfter(':')
                    val delimiter = titleDelimiter(metadata)
                    pendingTitle = if (delimiter < 0) null else metadata.substring(delimiter + 1)
                        .map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().take(240).ifBlank { null }
                    pendingPoster = logoPattern.find(metadata)?.groupValues?.getOrNull(1)
                    val attributes = if (delimiter < 0) emptyMap() else attributePattern.findAll(metadata.substring(0, delimiter))
                        .groupBy({ it.groupValues[1].lowercase(Locale.ROOT) }, { it.groupValues[2].ifEmpty { it.groupValues[3] } })
                    val ids = attributes["tvg-id"].orEmpty()
                    ids.filter(::validEntryId).forEach { if (!seenIds.add(it)) duplicateIds.add(it) }
                    pendingId = ids.singleOrNull()?.takeIf(::validEntryId)
                    pendingSubtitle = subtitleIdentity(attributes)
                    continue
                }
                if (line.isBlank() || line.startsWith('#')) continue
                // An ID repeated beyond the display ceiling is still ambiguous.
                if (entries.size >= MAX_ITEMS) continue
                val video = resolveHttpUrl(base, line)
                if (video != null && URI(video).path.orEmpty().substringAfterLast('.', "").lowercase(Locale.ROOT) in videoExtensions && seen.add(video)) {
                    entries.add(M3uCatalogItem(pendingTitle ?: "Video "+(entries.size + 1), video,
                        pendingPoster?.let { resolveHttpUrl(base, it) }, pendingId, pendingSubtitle))
                }
                pendingTitle = null; pendingPoster = null; pendingId = null; pendingSubtitle = null
            }
            return entries.map { if (it.resumeId in duplicateIds) it.copy(resumeId = null) else it }
        }
    }
    suspend fun load(playlistUrl: String): List<M3uCatalogItem> {
        require(supports(playlistUrl)) { "A .m3u catalogue URL is required" }
        val (body, url) = readPlaylist(playlistUrl, MAX_PLAYLIST_BYTES)
        return withContext(Dispatchers.IO) { parse(body, url) }
    }
    suspend fun validateHls(playlistUrl: String) {
        require(isHls(playlistUrl))
        val (body, url) = readPlaylist(playlistUrl, 64 * 1024)
        withContext(Dispatchers.IO) { require(validHlsManifest(body, url)) { "Invalid HLS manifest" } }
    }
    private suspend fun readPlaylist(playlistUrl: String, maxBytes: Int): Pair<String, String> = withContext(Dispatchers.IO) {
        try {
            withTimeout(timeoutMillis) {
                coroutineScope {
                    val active = AtomicReference<HttpURLConnection?>()
                    val cancellation = launch(start = CoroutineStart.UNDISPATCHED) {
                        try { awaitCancellation() } finally { runCatching { active.get()?.disconnect() } }
                    }
                    try {
                        var current = URI(requireNotNull(SubmittedUrlHistoryStore.validUrl(playlistUrl)))
                        var redirects = 0
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val connection = connectionFactory(current.toURL())
                            active.set(connection)
                            connection.connectTimeout = 10_000; connection.readTimeout = 10_000
                            connection.instanceFollowRedirects = false; connection.useCaches = false
                            connection.setRequestProperty("Accept", "audio/x-mpegurl, application/vnd.apple.mpegurl, text/plain")
                            connection.setRequestProperty("User-Agent", "BESWatch/1.0 (Android)")
                            try {
                                currentCoroutineContext().ensureActive()
                                val status = connection.responseCode
                                if (status in listOf(301, 302, 303, 307, 308)) {
                                    check(redirects++ < 5) { "Too many redirects" }
                                    val next = resolveHttpUrl(current, connection.getHeaderField("Location") ?: throw IOException("Missing redirect"))
                                        ?: throw IOException("Invalid redirect")
                                    val uri = URI(next)
                                    if (current.scheme.equals("https", true) && uri.scheme.equals("http", true)) throw IOException("Unsafe redirect")
                                    current = uri
                                    continue
                                }
                                if (status !in 200..299) throw IOException("Playlist unavailable (HTTP "+status+")")
                                if (connection.contentLengthLong > maxBytes) throw IOException("Playlist too large")
                                val bytes = ByteArrayOutputStream()
                                connection.inputStream.use { input ->
                                    val buffer = ByteArray(8192)
                                    while (true) {
                                        currentCoroutineContext().ensureActive()
                                        val count = input.read(buffer)
                                        if (count < 0) break
                                        if (bytes.size() + count > maxBytes) throw IOException("Playlist too large")
                                        bytes.write(buffer, 0, count)
                                    }
                                }
                                currentCoroutineContext().ensureActive()
                                return@coroutineScope bytes.toString("UTF-8") to current.toString()
                            } finally { runCatching { connection.disconnect() } }
                        }
                        @Suppress("UNREACHABLE_CODE") ("" to "")
                    } finally { cancellation.cancel(); runCatching { active.get()?.disconnect() } }
                }
            }
        } catch (_: TimeoutCancellationException) { throw SocketTimeoutException("Playlist deadline exceeded") }
    }
}
