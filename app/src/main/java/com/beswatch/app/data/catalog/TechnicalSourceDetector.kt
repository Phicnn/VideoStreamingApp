package com.beswatch.app.data.catalog

import com.beswatch.app.data.archive.ArchiveSource
import com.beswatch.app.data.archive.ArchiveSourceMatch
import com.beswatch.app.data.archive.M3uCatalogRepository
import com.beswatch.app.data.web.WebProviders
import java.net.HttpURLConnection
import java.net.URI

enum class DetectedSourceKind { WEB, M3U, HLS, ARCHIVE, UNKNOWN }

/**
 * Detects the internal technical kind without presenting it as a user category. URL extensions are
 * only one signal; ambiguous HTTPS URLs are sniffed for a playlist/HTML body.
 */
object TechnicalSourceDetector {
    fun detect(raw: String, fetch: (String) -> String? = ::fetchHead): DetectedSourceKind {
        val url = raw.trim()
        if (ArchiveSource.classify(url) == ArchiveSourceMatch.SUPPORTED) return DetectedSourceKind.ARCHIVE
        val uri = runCatching { URI(url) }.getOrNull() ?: return DetectedSourceKind.UNKNOWN
        if (!uri.scheme.equals("https", true) || uri.host.isNullOrBlank()) return DetectedSourceKind.UNKNOWN
        val host = uri.host.lowercase()
        if (WebProviders.all.any { profile -> host in profile.pageHosts.map { it.lowercase() } }) {
            return DetectedSourceKind.WEB
        }
        val path = uri.path.orEmpty().lowercase()
        if (path.endsWith(".m3u8")) return DetectedSourceKind.HLS
        if (path.endsWith(".m3u")) return DetectedSourceKind.M3U
        val body = fetch(url) ?: return DetectedSourceKind.UNKNOWN
        val head = body.take(4096)
        if (head.trimStart().startsWith("#EXTM3U")) {
            return if (head.contains("#EXT-X-")) DetectedSourceKind.HLS else DetectedSourceKind.M3U
        }
        if (head.contains("<html", true) || head.contains("<!doctype html", true)) return DetectedSourceKind.WEB
        return DetectedSourceKind.UNKNOWN
    }

    private fun fetchHead(url: String): String? {
        val connection = runCatching { URI(url).toURL().openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            connection.instanceFollowRedirects = true
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10) BESWatch")
            connection.setRequestProperty("Accept", "text/html,application/xhtml+xml,audio/x-mpegurl,application/vnd.apple.mpegurl")
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(8192)
                val count = reader.read(buffer)
                if (count <= 0) null else String(buffer, 0, count)
            }
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
