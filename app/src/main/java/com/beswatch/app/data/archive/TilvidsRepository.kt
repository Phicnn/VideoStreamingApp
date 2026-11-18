package com.beswatch.app.data.archive

import kotlinx.coroutines.*
import org.json.JSONObject
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URI
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

data class TilvidsVideo(val uuid: String, val title: String, val posterUrl: String? = null)
data class TilvidsPage(val items: List<TilvidsVideo>, val hasMore: Boolean)

class TilvidsRepository(private val timeoutMillis: Long = 20000,
    private val connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }) {
    suspend fun list(page: Int): TilvidsPage {
        require(page in 0..4)
        val body = request("https://tilvids.com/api/v1/videos?start="+(page * PAGE_SIZE)+"&count=20&sort=-publishedAt", 512 * 1024)
        return parsePage(body, page)
    }
    suspend fun playback(uuid: String): String {
        require(validUuid(uuid))
        return parsePlayback(request("https://tilvids.com/api/v1/videos/"+uuid.lowercase(Locale.ROOT), 1024 * 1024), uuid)
    }
    /**
     * Text search over the instance catalogue (PeerTube `/api/v1/search/videos`).
     * The query is percent-encoded and bounded like any other title query; the page shape matches [list].
     */
    suspend fun search(query: String, page: Int): TilvidsPage {
        require(page in 0..4)
        val text = query.trim().take(ArchiveRepository.MAX_TITLE_QUERY_LENGTH)
        require(text.isNotEmpty())
        val encoded = java.net.URLEncoder.encode(text, "UTF-8")
        val body = request("https://tilvids.com/api/v1/search/videos?search=$encoded&start="+(page * PAGE_SIZE)+"&count=20", 512 * 1024)
        return parsePage(body, page)
    }
    private suspend fun request(url: String, maxBytes: Int): String = withContext(Dispatchers.IO) {
        try {
            withTimeout(timeoutMillis) {
                coroutineScope {
                    val active = AtomicReference<HttpURLConnection?>()
                    val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
                        try { awaitCancellation() } finally { runCatching { active.get()?.disconnect() } }
                    }
                    try {
                        val connection = connectionFactory(URL(url)); active.set(connection)
                        connection.instanceFollowRedirects = false; connection.useCaches = false
                        connection.connectTimeout = 10000; connection.readTimeout = 10000
                        connection.setRequestProperty("Accept", "application/json")
                        currentCoroutineContext().ensureActive()
                        when (connection.responseCode) {
                            in 200..299 -> Unit
                            401, 403 -> throw ArchiveFailure(ArchiveErrorKind.ACCESS)
                            404, 410 -> throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                            429 -> throw ArchiveFailure(ArchiveErrorKind.RATE_LIMIT,
                                connection.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1, 3600) ?: 30)
                            else -> throw ArchiveFailure(ArchiveErrorKind.NETWORK)
                        }
                        if (connection.contentLengthLong > maxBytes) throw ArchiveFailure(ArchiveErrorKind.PARSE)
                        val bytes = ByteArrayOutputStream()
                        connection.inputStream.use { input ->
                            val buffer = ByteArray(8192)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                if (bytes.size() + count > maxBytes) throw ArchiveFailure(ArchiveErrorKind.PARSE)
                                bytes.write(buffer, 0, count)
                            }
                        }
                        currentCoroutineContext().ensureActive()
                        bytes.toString("UTF-8")
                    } finally { watcher.cancel(); runCatching { active.get()?.disconnect() } }
                }
            }
        } catch (_: TimeoutCancellationException) { throw ArchiveFailure(ArchiveErrorKind.TIMEOUT) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: ArchiveFailure) { throw failure }
        catch (_: SocketTimeoutException) { currentCoroutineContext().ensureActive(); throw ArchiveFailure(ArchiveErrorKind.TIMEOUT) }
        catch (_: IOException) { currentCoroutineContext().ensureActive(); throw ArchiveFailure(ArchiveErrorKind.NETWORK) }
    }
    companion object {
        const val PAGE_SIZE = 20
        const val MAX_ITEMS = 100
        fun supports(url: String): Boolean = runCatching {
            val uri = URI(url.trim())
            uri.scheme.equals("https", true) && uri.host?.lowercase(Locale.ROOT) in setOf("tilvids.com", "www.tilvids.com") &&
                uri.port in setOf(-1, 443) && uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null && uri.rawPath.orEmpty() in setOf("", "/")
        }.getOrDefault(false)
        internal fun validUuid(value: String) = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}").matches(value)
        internal fun thumbnailUrl(value: Any?): String? = runCatching {
            val path = value as? String ?: return@runCatching null
            if (path.isBlank() || path.length > 8192) return@runCatching null
            val uri = URI("https://tilvids.com/").resolve(path)
            if (!uri.scheme.equals("https", true) || !uri.host.equals("tilvids.com", true) ||
                uri.port !in setOf(-1, 443) || uri.rawUserInfo != null || uri.rawFragment != null) null
            else uri.toString()
        }.getOrNull()
        private fun text(value: Any?): String = (value as? String)?.map { if (it.isISOControl()) ' ' else it }?.joinToString("")?.trim()?.take(240).orEmpty()
        internal fun parsePage(body: String, page: Int): TilvidsPage = parse {
            val json = JSONObject(body)
            val total = json.get("total") as? Number ?: throw IllegalArgumentException()
            require(total.toLong() >= 0 && total.toDouble() == total.toLong().toDouble())
            val data = json.getJSONArray("data")
            require(data.length() <= PAGE_SIZE)
            val items = (0 until data.length()).mapNotNull { index ->
                val row = data.getJSONObject(index)
                val uuid = row.get("uuid") as? String ?: throw IllegalArgumentException()
                val title = text(row.get("name"))
                require(validUuid(uuid) && title.isNotEmpty() && row.get("isLive") is Boolean)
                if (row.getBoolean("isLive")) null else TilvidsVideo(uuid.lowercase(Locale.ROOT), title, thumbnailUrl(row.opt("thumbnailPath")))
            }.distinctBy { it.uuid }
            TilvidsPage(items, page < 4 && data.length() == PAGE_SIZE && (page + 1) * PAGE_SIZE < total.toLong())
        }
        internal fun parsePlayback(body: String, expectedUuid: String): String = parse {
            val json = JSONObject(body)
            require((json.get("uuid") as? String)?.equals(expectedUuid, true) == true)
            val privacy = json.getJSONObject("privacy").get("id") as? Number
            if (privacy?.toDouble() != 1.0 || json.opt("isLive") != false ||
                listOf("requiresPassword", "blacklisted", "isBlacklisted").any { key -> json.has(key) && json.opt(key) != false })
                throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
            val playlists = json.optJSONArray("streamingPlaylists") ?: JSONArray()
            for (index in 0 until playlists.length()) {
                val value = playlists.getJSONObject(index).opt("playlistUrl") as? String ?: continue
                val safe = SubmittedUrlHistoryStore.validUrl(value)
                if (safe != null && URI(safe).path.orEmpty().endsWith(".m3u8", true)) return@parse safe
            }
            val files = json.optJSONArray("files") ?: JSONArray()
            for (index in 0 until files.length()) {
                val value = files.getJSONObject(index).opt("fileUrl") as? String ?: continue
                val safe = SubmittedUrlHistoryStore.validUrl(value)
                if (safe != null && URI(safe).path.orEmpty().endsWith(".mp4", true)) return@parse safe
            }
            throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        }
        private fun <T> parse(action: () -> T): T = try { action() }
            catch (failure: ArchiveFailure) { throw failure }
            catch (_: Exception) { throw ArchiveFailure(ArchiveErrorKind.PARSE) }
    }
}
