package com.beswatch.app.data.archive

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.Locale

class ArchiveRepository {
    suspend fun search(page: Int, titleQuery: String = "", year: Int? = null, sort: ArchiveSort = ArchiveSort.POPULAR): ArchivePage {
        val json = requestJson(searchUri(page, titleQuery, year, sort), 512 * 1024)
        return withContext(Dispatchers.IO) {
            try {
                val response = json.getJSONObject("response")
                val docs = response.getJSONArray("docs")
                val entries = (0 until minOf(docs.length(), ArchiveSource.PAGE_SIZE)).mapNotNull { index ->
                    val doc = docs.optJSONObject(index) ?: return@mapNotNull null
                    val id = doc.text("identifier")
                    if (!ArchiveSource.validIdentifier(id)) return@mapNotNull null
                    ArchiveEntry(id, clean(doc.text("title"), 240).ifBlank { id }, date(doc))
                }.distinctBy { it.identifier }
                ArchivePage(entries, docs.length() > 0 && page < ArchiveSource.MAX_PAGES &&
                    page.toLong() * ArchiveSource.PAGE_SIZE < response.optLong("numFound", 0))
            } catch (_: JSONException) { throw ArchiveFailure(ArchiveErrorKind.PARSE) }
        }
    }

    suspend fun details(identifier: String): ArchiveDetails {
        if (!ArchiveSource.validIdentifier(identifier)) throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        val json = requestJson(ArchiveSource.metadataUri(identifier), 4 * 1024 * 1024)
        return withContext(Dispatchers.IO) {
            val metadata = json.optJSONObject("metadata") ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
            val entry = ArchiveEntry(identifier, clean(metadata.text("title"), 240).ifBlank { identifier }, date(metadata))
            val restrictedKeys = listOf("is_dark", "is_restricted", "is_private", "private", "access-restricted-item", "requires_login")
            val restricted = restrictedKeys.any { json.flag(it) || metadata.flag(it) }
            val correctCollection = metadata.text("mediatype") == "movies" &&
                metadata.values("collection").contains("feature_films")
            val files = json.optJSONArray("files") ?: JSONArray()
            val videos = if (restricted || !correctCollection) emptyList() else (0 until files.length()).mapNotNull { index ->
                currentCoroutineContext().ensureActive()
                val file = files.optJSONObject(index) ?: return@mapNotNull null
                val name = file.text("name")
                if (!ArchiveSource.validVideoFilename(name) || file.flag("private") || file.flag("is_dark")) return@mapNotNull null
                ArchiveVideo(name, file.text("format"), file.text("size").toLongOrNull() ?: Long.MAX_VALUE,
                    file.text("length").toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 })
            }.sortedWith(compareBy<ArchiveVideo> { if (it.format.equals("h.264", true)) 0 else 1 }.thenBy { it.size })
            val availability = when {
                restricted -> ArchiveAvailability.RESTRICTED
                !correctCollection -> ArchiveAvailability.OUTSIDE_COLLECTION
                videos.isEmpty() -> ArchiveAvailability.NO_MP4
                else -> ArchiveAvailability.AVAILABLE
            }
            val runtime = clean(metadata.text("runtime"), 64).ifBlank {
                videos.firstOrNull()?.lengthSeconds?.toLong()?.let { seconds ->
                    String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
                }.orEmpty()
            }
            ArchiveDetails(entry, clean(metadata.text("description"), 6000).ifBlank { null }, runtime.ifBlank { null },
                clean(metadata.text("licenseurl"), 512).ifBlank { null }, videos, availability)
        }
    }

    suspend fun resolvePlayback(identifier: String): PlaybackDescriptor {
        val details = details(identifier)
        val video = details.videos.firstOrNull() ?: throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
        return PlaybackDescriptor(ArchiveSource.downloadUri(identifier, video.filename).toString(), "video/mp4", details.entry.title, details.entry.date)
    }

    private suspend fun requestJson(uri: Uri, maxBytes: Int): JSONObject = withContext(Dispatchers.IO) {
        coroutineScope {
            currentCoroutineContext().ensureActive()
            val connection = URL(uri.toString()).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "BESWatch/1.0 (Android; Internet Archive feature_films browser)")
            val cancellation = launch(start = CoroutineStart.UNDISPATCHED) {
                try { awaitCancellation() } finally { runCatching { connection.disconnect() } }
            }
            val started = System.nanoTime()
            try {
                when (connection.responseCode) {
                    in 200..299 -> Unit
                    401, 403 -> throw ArchiveFailure(ArchiveErrorKind.ACCESS)
                    404, 410 -> throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                    429 -> throw ArchiveFailure(ArchiveErrorKind.RATE_LIMIT,
                        connection.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1, 3600))
                    in 300..399 -> throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                    else -> throw ArchiveFailure(ArchiveErrorKind.NETWORK)
                }
                if (connection.contentLengthLong > maxBytes) throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                val bytes = ByteArrayOutputStream()
                connection.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        if ((System.nanoTime() - started) / 1_000_000 > 25_000) throw ArchiveFailure(ArchiveErrorKind.TIMEOUT)
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (bytes.size() + count > maxBytes) throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                        bytes.write(buffer, 0, count)
                    }
                }
                currentCoroutineContext().ensureActive()
                JSONObject(bytes.toString("UTF-8"))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SocketTimeoutException) {
                currentCoroutineContext().ensureActive()
                throw ArchiveFailure(ArchiveErrorKind.TIMEOUT)
            } catch (_: IOException) {
                currentCoroutineContext().ensureActive()
                throw ArchiveFailure(ArchiveErrorKind.NETWORK)
            } catch (_: JSONException) {
                throw ArchiveFailure(ArchiveErrorKind.PARSE)
            } finally {
                cancellation.cancel()
                runCatching { connection.disconnect() }
            }
        }
    }

    private fun JSONObject.text(key: String): String = values(key).firstOrNull().orEmpty()
    private fun JSONObject.values(key: String): List<String> = when (val value = opt(key)) {
        is JSONArray -> (0 until value.length()).mapNotNull { value.optString(it).takeIf { text -> text.isNotBlank() && text != "null" } }
        null, JSONObject.NULL -> emptyList()
        else -> listOf(value.toString())
    }
    private fun JSONObject.flag(key: String) = text(key).lowercase(Locale.ROOT) in setOf("true", "1", "yes")
    private fun date(json: JSONObject): String? = clean(json.text("year").ifBlank { json.text("date").take(10) }, 32).ifBlank { null }
    private fun clean(value: String, limit: Int) = Jsoup.parse(value.take(32_768)).text().replace(Regex("\\s+"), " ").trim().take(limit)

    companion object {
        const val MAX_TITLE_QUERY_LENGTH = 160

        internal fun searchUri(page: Int, titleQuery: String, year: Int? = null, sort: ArchiveSort = ArchiveSort.POPULAR): Uri {
            if (page !in 1..ArchiveSource.MAX_PAGES || year != null && year !in 1000..9999) throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
            val title = normalizeTitleQuery(titleQuery)
            val titleFilter = titleClause(title)
            val yearFilter = if (year == null) "" else " AND date:[$year-01-01T00:00:00Z TO $year-12-31T23:59:59.999Z]"
            val query = "collection:feature_films AND mediatype:movies AND licenseurl:*" + titleFilter + yearFilter
            return Uri.Builder().scheme("https").authority("archive.org").path("advancedsearch.php")
                .appendQueryParameter("q", query)
                .appendQueryParameter("fl[]", "identifier").appendQueryParameter("fl[]", "title")
                .appendQueryParameter("fl[]", "year").appendQueryParameter("fl[]", "date")
                .appendQueryParameter("sort[]", sort.queryValue).appendQueryParameter("sort[]", "identifier asc")
                .appendQueryParameter("rows", ArchiveSource.PAGE_SIZE.toString())
                .appendQueryParameter("page", page.toString()).appendQueryParameter("output", "json").build()
        }

        fun parseYearFilter(value: String): Int? {
            val text = value.trim()
            if (text.isEmpty()) return null
            require(Regex("[0-9]{4}").matches(text) && text.toInt() in 1000..9999)
            return text.toInt()
        }

        /**
         * Title search that matches how people type: every word must appear in the title (any order) and
         * the last word may be a prefix, so "dresse" or "kill dressed" still find "Dressed to Kill".
         * Tokens are reduced to letters/digits (injection-safe) and Lucene operators are dropped so a
         * typed "OR" cannot change the query.
         */
        internal fun titleClause(query: String): String {
            val tokens = query.split(Regex("\\s+"))
                .map { token -> token.filter { it.isLetterOrDigit() } }
                .filter { it.isNotEmpty() && it.uppercase(Locale.ROOT) !in setOf("AND", "OR", "NOT", "TO") }
            if (tokens.isEmpty()) return ""
            val clause = tokens.mapIndexed { index, token ->
                if (index == tokens.lastIndex && token.length >= 2) "$token*" else token
            }.joinToString(" AND ")
            return " AND title:($clause)"
        }        fun normalizeTitleQuery(value: String): String = value.map {
            if (it.isWhitespace() || it.isISOControl()) ' ' else it
        }.joinToString("").trim().replace(Regex(" +"), " ").take(MAX_TITLE_QUERY_LENGTH).trimEnd()
    }
}
