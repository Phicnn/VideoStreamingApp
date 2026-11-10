package com.yourname.app.data.archive

import android.net.Uri
import java.net.URI
import java.util.Locale

enum class ArchiveSourceMatch { SUPPORTED, INVALID_ARCHIVE, OTHER }

object ArchiveSource {
    const val CANONICAL_URL = "https://archive.org/details/feature_films"
    // Archive search pages are 20 rows each; 20 pages keep a busy source browsable without one huge request.
    const val MAX_PAGES = 20
    const val PAGE_SIZE = 20
    private val identifierPattern = Regex("[A-Za-z0-9][A-Za-z0-9_.-]{0,199}")

    fun classify(input: String): ArchiveSourceMatch {
        val text = input.trim()
        val knownBareHost = Regex("^(?:www\\.)?archive\\.org(?=[:/?#]|$)", RegexOption.IGNORE_CASE)
        val candidate = if (knownBareHost.containsMatchIn(text)) "https://$text" else text
        val uri = try { URI(candidate) } catch (_: Exception) {
            return if (text.contains("archive.org", true)) ArchiveSourceMatch.INVALID_ARCHIVE else ArchiveSourceMatch.OTHER
        }
        val host = uri.host?.lowercase(Locale.ROOT)
        val looksLikeArchive = host?.contains("archive.org") == true ||
            uri.rawAuthority?.contains("archive.org", true) == true ||
            (uri.host == null && text.startsWith("archive.org", true)) ||
            (uri.host == null && text.startsWith("www.archive.org", true))
        if (!looksLikeArchive) return ArchiveSourceMatch.OTHER
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        val defaultPort = if (scheme == "http") 80 else 443
        val valid = host in setOf("archive.org", "www.archive.org") &&
            scheme in setOf("http", "https") && uri.rawUserInfo == null &&
            (uri.port == -1 || uri.port == defaultPort) &&
            uri.path.orEmpty().trimEnd('/') in setOf("", "/details/feature_films") &&
            uri.rawQuery == null && uri.rawFragment == null
        return if (valid) ArchiveSourceMatch.SUPPORTED else ArchiveSourceMatch.INVALID_ARCHIVE
    }

    fun validIdentifier(identifier: String) = identifierPattern.matches(identifier)

    fun validVideoFilename(name: String): Boolean = name.length in 1..255 &&
        name.endsWith(".mp4", true) && name.none { it == '/' || it == '\\' || it.code < 32 || it.code == 127 }

    fun metadataUri(identifier: String): Uri = endpoint("metadata", identifier)

    fun downloadUri(identifier: String, filename: String): Uri = endpoint("download", identifier, filename)

    private fun endpoint(vararg segments: String): Uri = Uri.Builder().scheme("https").authority("archive.org")
        .apply { segments.forEach { appendPath(it) } }.build()
}
