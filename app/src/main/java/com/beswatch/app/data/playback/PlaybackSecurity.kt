package com.beswatch.app.data.playback

import com.beswatch.app.data.catalog.WebSourcePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL

/** Shared URL gate for preflight and Media3 requests. */
class PlaybackUrlPolicy(
    private val allowedHosts: Set<String>,
    private val resolve: (String) -> List<String> = { host ->
        InetAddress.getAllByName(host).mapNotNull { it.hostAddress }
    },
) {
    fun shapeAllowed(raw: String): Boolean {
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", true) || !uri.rawUserInfo.isNullOrEmpty()) return false
        val host = uri.host?.lowercase()?.removeSurrounding("[", "]") ?: return false
        if (host !in allowedHosts.map { it.lowercase() }) return false
        return WebSourcePolicy.automaticHostAllowed(raw)
    }

    fun networkAllowed(raw: String): Boolean {
        if (!shapeAllowed(raw)) return false
        val host = runCatching { URI(raw.trim()).host?.lowercase()?.removeSurrounding("[", "]") }.getOrNull()
            ?: return false
        val addresses = runCatching { resolve(host) }.getOrNull().orEmpty()
        return addresses.isNotEmpty() && addresses.none(::privateAddress)
    }

    private fun privateAddress(raw: String): Boolean {
        val host = raw.substringBefore('%').trim().removeSurrounding("[", "]")
        if (host == "::1" || host == "0.0.0.0") return true
        if (host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")) return true
        val parts = host.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size != 4 || parts.any { it !in 0..255 }) return false
        return parts[0] == 10 || parts[0] == 127 || (parts[0] == 169 && parts[1] == 254) ||
            (parts[0] == 192 && parts[1] == 168) ||
            (parts[0] == 172 && parts[1] in 16..31) || parts[0] == 0
    }
}

/** Offline HLS parser. It validates every URI class without executing JavaScript. */
object HlsManifestPolicy {
    const val MAX_BYTES = 64 * 1024
    const val MAX_REDIRECTS = 3

    enum class Encryption { NONE, AES_128 }

    data class Result(val encryption: Encryption, val references: List<String>)

    fun drmProtected(body: String): Boolean = body.lineSequence().any { line ->
        val text = line.trim().uppercase()
        text.startsWith("#EXT-X-KEY:") && (
            text.contains("METHOD=SAMPLE-AES") ||
                text.contains("KEYFORMAT=\"WIDEVINE\"") ||
                text.contains("KEYFORMAT=\"PLAYREADY\"") ||
                text.contains("METHOD=UNKNOWN")
            )
    }

    fun validate(body: String, baseUrl: String, allowlist: Set<String>): Result? {
        if (body.toByteArray(Charsets.UTF_8).size > MAX_BYTES) return null
        val lines = body.removePrefix("\uFEFF").lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.firstOrNull() != "#EXTM3U") return null
        val master = lines.any { it.startsWith("#EXT-X-STREAM-INF:") }
        val media = lines.any { it.startsWith("#EXT-X-TARGETDURATION:") }
        if (!master && !media) return null
        val references = linkedSetOf<String>()
        var encryption = Encryption.NONE
        var hasEntry = false
        var index = 0
        while (index < lines.size) {
            val line = lines[index]
            if (line.startsWith("#EXT-X-KEY:") || line.startsWith("#EXT-X-SESSION-KEY:")) {
                val attrs = attributes(line.substringAfter(':'))
                val method = attrs["METHOD"]?.uppercase() ?: return null
                when (method) {
                    "NONE" -> Unit
                    "AES-128" -> {
                        if (attrs["KEYFORMAT"]?.lowercase()?.let { it != "identity" } == true) return null
                        val key = attrs["URI"] ?: return null
                        val resolved = resolve(baseUrl, key) ?: return null
                        if (!safeReference(resolved, allowlist)) return null
                        references += resolved
                        encryption = Encryption.AES_128
                    }
                    "SAMPLE-AES", "SAMPLE-AES-CTR" -> return null
                    else -> return null
                }
            } else if (line.startsWith("#EXT-X-STREAM-INF:") || line.startsWith("#EXTINF:")) {
                hasEntry = true
                val next = lines.drop(index + 1).firstOrNull { !it.startsWith('#') } ?: return null
                val resolved = resolve(baseUrl, next) ?: return null
                if (!safeReference(resolved, allowlist)) return null
                references += resolved
            }
            index++
        }
        val manifestKind = if (master) "#EXT-X-STREAM-INF:" else "#EXTINF:"
        if (!hasEntry || lines.none { it.startsWith(manifestKind) }) return null
        return Result(encryption, references.toList())
    }

    private fun safeReference(raw: String, allowlist: Set<String>): Boolean {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", true) || !uri.rawUserInfo.isNullOrEmpty()) return false
        val host = uri.host?.lowercase() ?: return false
        return host in allowlist.map { it.lowercase() } && WebSourcePolicy.automaticHostAllowed(raw)
    }

    private fun resolve(base: String, value: String): String? = runCatching {
        if (value.length > 8192) null else URI(base).resolve(value.trim()).toString()
    }.getOrNull()

    private fun attributes(text: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        var index = 0
        while (index < text.length) {
            val equals = text.indexOf('=', index)
            if (equals < 0) break
            val key = text.substring(index, equals).trim()
            var valueStart = equals + 1
            val quoted = valueStart < text.length && text[valueStart] == '"'
            if (quoted) valueStart++
            val valueEnd = if (quoted) text.indexOf('"', valueStart) else text.indexOf(',', valueStart)
            val end = if (valueEnd < 0) text.length else valueEnd
            if (key.isNotBlank()) result[key] = text.substring(valueStart, end).trim()
            index = if (end < text.length) end + 1 else text.length
        }
        return result
    }
}

/** Bounded preflight. STREAM_VERIFIED is not playback confirmation. */
class ResolvedStreamVerifier(
    private val timeoutMillis: Long = 6_000,
    private val resolve: (String) -> List<String> = { host -> InetAddress.getAllByName(host).mapNotNull { it.hostAddress } },
) {
    private var lastHttpStatus = 0

    suspend fun verify(playback: ResolvedPlayback): PlaybackState = withContext(Dispatchers.IO) {
        try {
            withTimeout(timeoutMillis) {
                lastHttpStatus = 0
                val policy = PlaybackUrlPolicy(playback.allowedHosts, resolve)
                if (!policy.networkAllowed(playback.uri)) return@withTimeout PlaybackState.PLAYBACK_FAILED
                val isHls = playback.mimeType == "application/vnd.apple.mpegurl" ||
                    playback.mimeType == "application/x-mpegURL" || playback.uri.substringBefore('?').endsWith(".m3u8", true)
                if (isHls) {
                    val fetched = fetch(policy, playback.uri, body = true)
                    if (fetched == null) return@withTimeout statusState()
                    if (HlsManifestPolicy.drmProtected(fetched.body.orEmpty())) return@withTimeout PlaybackState.DRM_REQUIRED
                    val manifest = HlsManifestPolicy.validate(fetched.body.orEmpty(), fetched.url, playback.allowedHosts)
                        ?: return@withTimeout PlaybackState.PLAYBACK_FAILED
                    if (manifest.references.isEmpty()) PlaybackState.PLAYBACK_FAILED else PlaybackState.STREAM_VERIFIED
                } else {
                    val fetched = fetch(policy, playback.uri, body = false)
                        ?: return@withTimeout statusState()
                    if (fetched.contentType.lowercase().contains("text/html") ||
                        fetched.contentType.lowercase().contains("application/json")
                    ) PlaybackState.PLAYBACK_FAILED else PlaybackState.STREAM_VERIFIED
                }
            }
        } catch (_: TimeoutCancellationException) {
            PlaybackState.PLAYBACK_FAILED
        } catch (_: IOException) {
            PlaybackState.PLAYBACK_FAILED
        } catch (_: IllegalArgumentException) {
            PlaybackState.PLAYBACK_FAILED
        }
    }

    private fun statusState(): PlaybackState = when (lastHttpStatus) {
        401, 403 -> PlaybackState.AUTH_REQUIRED
        429 -> PlaybackState.PLAYBACK_FAILED
        else -> PlaybackState.PLAYBACK_FAILED
    }

    private data class Fetched(val url: String, val body: String?, val contentType: String)

    private fun fetch(policy: PlaybackUrlPolicy, initialUrl: String, body: Boolean): Fetched? {
        var current = initialUrl
        repeat(HlsManifestPolicy.MAX_REDIRECTS + 1) {
            if (!policy.networkAllowed(current)) return null
            val connection = URL(current).openConnection() as HttpURLConnection
            connection.connectTimeout = 3_000
            connection.readTimeout = 3_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", "BESWatch/1.0 (Android)")
            connection.setRequestProperty("Accept", if (body) "application/vnd.apple.mpegurl, application/x-mpegURL, text/plain" else "video/*, application/octet-stream")
            if (!body) connection.setRequestProperty("Range", "bytes=0-0")
            try {
                lastHttpStatus = connection.responseCode
                when (connection.responseCode) {
                    in 200..299 -> {
                        val contentType = connection.contentType.orEmpty()
                        if (!body) return Fetched(current, null, contentType)
                        if (connection.contentLengthLong > HlsManifestPolicy.MAX_BYTES) return null
                        val bytes = ByteArrayOutputStream()
                        connection.inputStream.use { input ->
                            val buffer = ByteArray(4096)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                if (bytes.size() + count > HlsManifestPolicy.MAX_BYTES) return null
                                bytes.write(buffer, 0, count)
                            }
                        }
                        return Fetched(current, bytes.toString("UTF-8"), contentType)
                    }
                    in 300..399 -> {
                        val location = connection.getHeaderField("Location") ?: return null
                        val next = runCatching { URI(current).resolve(location).toString() }.getOrNull() ?: return null
                        if (URI(current).scheme.equals("https", true) && !URI(next).scheme.equals("https", true)) return null
                        current = next
                    }
                    else -> return null
                }
            } finally {
                connection.disconnect()
            }
        }
        return null
    }
}
