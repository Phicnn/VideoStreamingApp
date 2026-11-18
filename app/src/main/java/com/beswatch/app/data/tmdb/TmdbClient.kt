package com.beswatch.app.data.tmdb

import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder

internal enum class TmdbFailure { NETWORK, TIMEOUT, HTTP, RATE_LIMIT, INVALID_RESPONSE }
/** Deliberately excludes URL, credentials, response body and underlying exception. */
internal class TmdbRequestFailure(
    val kind: TmdbFailure,
    val status: Int? = null,
    val retryAfterSeconds: Long? = null,
) : Exception(kind.name)

internal class TmdbClient(
    private val token: String,
    private val apiKey: String,
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
    private val deadlineMillis: Long = 12_000
) {
    val configured: Boolean get() = (token.isNotBlank() || apiKey.isNotBlank()) &&
        (if (token.isNotBlank()) token else apiKey).none { it.isISOControl() }

    suspend fun get(path: String, parameters: Map<String, String>): JSONObject {
        if (!configured || !ALLOWED_PATHS.matches(path))
            throw TmdbRequestFailure(TmdbFailure.INVALID_RESPONSE)
        return try {
            withContext(Dispatchers.IO) {
                withTimeoutOrNull(deadlineMillis) {
                    val query = parameters.toMutableMap()
                    if (token.isBlank()) query["api_key"] = apiKey
                    val url = URL("https://api.themoviedb.org/3/$path?" + query.entries.joinToString("&") {
                        URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
                    })
                    coroutineScope {
                        val connection = open(url)
                        connection.instanceFollowRedirects = false
                        connection.connectTimeout = 5_000
                        connection.readTimeout = 5_000
                        connection.useCaches = false
                        connection.setRequestProperty("Accept", "application/json")
                        if (token.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
                        val cancelled = launch(start = CoroutineStart.UNDISPATCHED) {
                            try { awaitCancellation() } finally { runCatching { connection.disconnect() } }
                        }
                        try {
                            when (connection.responseCode) {
                                200 -> Unit
                                429 -> throw TmdbRequestFailure(TmdbFailure.RATE_LIMIT, 429, retryAfterSeconds(connection))
                                else -> throw TmdbRequestFailure(TmdbFailure.HTTP, connection.responseCode)
                            }
                            if (connection.contentLengthLong > MAX_BYTES) throw TmdbRequestFailure(TmdbFailure.INVALID_RESPONSE)
                            val bytes = ByteArrayOutputStream()
                            connection.inputStream.use { input ->
                                val buffer = ByteArray(8192)
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    if (bytes.size() + count > MAX_BYTES) throw TmdbRequestFailure(TmdbFailure.INVALID_RESPONSE)
                                    bytes.write(buffer, 0, count)
                                }
                            }
                            currentCoroutineContext().ensureActive()
                            JSONObject(bytes.toString("UTF-8"))
                        } finally {
                            cancelled.cancel()
                            runCatching { connection.disconnect() }
                        }
                    }
                } ?: throw TmdbRequestFailure(TmdbFailure.TIMEOUT)
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: TmdbRequestFailure) { currentCoroutineContext().ensureActive(); throw failure }
        catch (_: SocketTimeoutException) { currentCoroutineContext().ensureActive(); throw TmdbRequestFailure(TmdbFailure.TIMEOUT) }
        catch (_: org.json.JSONException) { currentCoroutineContext().ensureActive(); throw TmdbRequestFailure(TmdbFailure.INVALID_RESPONSE) }
        catch (_: Exception) { currentCoroutineContext().ensureActive(); throw TmdbRequestFailure(TmdbFailure.NETWORK) }
    }

    private fun retryAfterSeconds(connection: HttpURLConnection): Long? =
        connection.getHeaderField("Retry-After")?.trim()?.toLongOrNull()?.takeIf { it in 0..3_600 }

    private companion object {
        const val MAX_BYTES = 1024 * 1024
        val ALLOWED_PATHS = Regex(
            "(?:search/movie|movie/(?:popular|now_playing|upcoming|[1-9][0-9]{0,9})|" +
                "discover/movie|trending/movie/(?:day|week)|" +
                "search/tv|tv/popular|tv/(?:[1-9][0-9]{0,9})(?:/season/(?:0|[1-9][0-9]{0,9})" +
                "(?:/episode/(?:0|[1-9][0-9]{0,9}))?)?|" +
                "discover/tv|trending/tv/(?:day|week))"
        )
    }
}
