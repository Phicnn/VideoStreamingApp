package com.beswatch.app.scraper

import org.jsoup.Jsoup
import java.net.URI

enum class PlayerKind { JW_PLAYER, HTML5_VIDEO, JS_CONFIG, UNKNOWN }

enum class StreamTypeHint { HLS, MP4, UNKNOWN }

enum class PlayerResolutionStatus { MEDIA_FOUND, MEDIA_UNRESOLVED, NO_PLAYER }

data class PlayerInspection(
    val playerKind: PlayerKind,
    val streamTypeHint: StreamTypeHint,
    val resolutionStatus: PlayerResolutionStatus,
    val mediaCandidates: List<String> = emptyList(),
    val subtitleLabels: List<String> = emptyList(),
    val reason: String? = null,
)

/**
 * Offline classification of a player page. It never executes JavaScript, resolves av()/opaque
 * values, or performs network requests; it only reads the supplied HTML text.
 */
object PlayerPageInspector {

    private val jwMarkers = listOf("jwplayer", "window._p8", "jwsetup")
    private val directMedia = Regex("""(?i)https?://[^\s"'<>\\]+?\.(?:m3u8|mp4)(?:\?[^\s"'<>\\]*)?""")
    private val hlsType = Regex("""(?i)["']?type["']?\s*[:=]\s*["']hls["']""")
    private val tracksBlock = Regex("""(?s)jwSetup\.tracks\s*=\s*\[(.*?)]""")
    private val trackLabel = Regex("""(?i)["']label["']\s*:\s*["']((?:[^"'\\]|\\.)*)["']""")
    private val unicodeEscape = Regex("""\\u([0-9a-fA-F]{4})""")

    fun inspect(html: String, baseUri: String = ""): PlayerInspection {
        val normalized = html.replace("\\/", "/")
        val doc = Jsoup.parse(html, baseUri)
        val lower = normalized.lowercase()
        val hasJw = jwMarkers.any(lower::contains)
        val hasHtml5 = doc.select("video, video source").isNotEmpty()
        val hasIframe = doc.select("iframe").isNotEmpty()
        val opaque = hasJw && (lower.contains("av(") || lower.contains("file: av"))

        val media = linkedSetOf<String>()
        for (element in doc.select("video[src], video source[src]")) {
            val raw = element.attr("src").trim()
            if (raw.isNotBlank()) media += resolve(baseUri, raw)
        }
        for (match in directMedia.findAll(normalized)) {
            media += match.value.trimEnd('.', ',', ';', ')')
        }

        val hls = hlsType.containsMatchIn(normalized) || media.any { it.contains(".m3u8", true) }
        val mp4 = media.any { it.contains(".mp4", true) }
        val kind = when {
            hasJw -> PlayerKind.JW_PLAYER
            hasHtml5 -> PlayerKind.HTML5_VIDEO
            media.isNotEmpty() -> PlayerKind.JS_CONFIG
            else -> PlayerKind.UNKNOWN
        }
        val stream = when {
            hls -> StreamTypeHint.HLS
            mp4 -> StreamTypeHint.MP4
            else -> StreamTypeHint.UNKNOWN
        }
        val status = when {
            media.isNotEmpty() -> PlayerResolutionStatus.MEDIA_FOUND
            hasJw || hasHtml5 || hasIframe -> PlayerResolutionStatus.MEDIA_UNRESOLVED
            else -> PlayerResolutionStatus.NO_PLAYER
        }
        val labels = if (hasJw) subtitleLabels(normalized) else emptyList()
        val reason = when {
            media.isNotEmpty() -> null
            opaque -> "opaque JavaScript/JW configuration; media value is not a direct URL"
            hasJw -> "JW Player without an explicit media URL"
            hasHtml5 -> "HTML5 player without a direct media URL"
            hasIframe -> "iframe-only player; no direct media URL"
            else -> "no player markup"
        }
        return PlayerInspection(kind, stream, status, media.toList(), labels, reason)
    }

    /**
     * Reads only iframe URL attributes (`src`, `data-src`, `data-lazy-src`, `data-url`), resolved
     * against [baseUri]. Shares [inspect]'s offline contract: no JavaScript, no network.
     */
    fun iframeCandidates(html: String, baseUri: String = ""): List<String> {
        val doc = Jsoup.parse(html, baseUri)
        return doc.select("iframe").mapNotNull { frame ->
            val raw = URL_ATTRIBUTES.firstNotNullOfOrNull { attribute ->
                frame.attr(attribute).trim().takeIf { it.isNotBlank() }
            } ?: return@mapNotNull null
            resolve(baseUri, raw)
        }.distinct()
    }

    private fun subtitleLabels(html: String): List<String> {
        val block = tracksBlock.find(html)?.groupValues?.getOrNull(1) ?: return emptyList()
        return trackLabel.findAll(block).map { decodeUnicode(it.groupValues[1]) }.distinct().toList()
    }

    private fun decodeUnicode(value: String): String =
        unicodeEscape.replace(value) { match ->
            match.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: match.value
        }

    private fun resolve(baseUri: String, raw: String): String =
        runCatching { URI(baseUri).resolve(raw).toString() }.getOrDefault(raw)

    private val URL_ATTRIBUTES = listOf("src", "data-src", "data-lazy-src", "data-url")
}
