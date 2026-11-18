package com.beswatch.app.data.web

import com.beswatch.app.data.tmdb.TmdbMovie
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.text.Normalizer
import java.util.Locale

data class FilmPageMetadata(
    val title: String?,
    val originalTitle: String?,
    val year: String?,
)

data class FilmSourceValidation(
    val ok: Boolean,
    val metadata: FilmPageMetadata? = null,
    val message: String,
)

/**
 * Verifies only the film identity of a provider page. This is not a playback claim and does not
 * inspect cross-origin frame DOM or media URLs.
 */
class FilmSourceValidator(
    private val fetch: (URL, Set<String>) -> String? = ::fetchFilmPage,
) {
    fun validate(
        movie: TmdbMovie,
        profile: WebProviderProfile,
        rawUrl: String,
    ): FilmSourceValidation {
        val pageUrl = profile.sanitizePageUrl(rawUrl)
            ?: return FilmSourceValidation(false, message = "URL sağlayıcının HTTPS film yoluyla eşleşmiyor.")
        val html = runCatching { fetch(URL(pageUrl), profile.pageHosts) }.getOrNull()
            ?: return FilmSourceValidation(false, message = "Sayfa okunamadı.")
        val metadata = FilmPageParser.parse(html)
        if (!FilmPageParser.matches(movie, metadata)) {
            return FilmSourceValidation(false, metadata, "Sayfadaki film adı/yılı TMDb kaydıyla eşleşmiyor.")
        }
        return FilmSourceValidation(true, metadata, "FILM_MATCH_VERIFIED")
    }
}

private const val MAX_HTML_BYTES = 2_000_000

private fun fetchFilmPage(url: URL, pageHosts: Set<String>): String? {
    if (url.protocol != "https") return null
    val connection = url.openConnection() as HttpURLConnection
    return try {
        connection.instanceFollowRedirects = true
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.requestMethod = "GET"
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10) BESWatch")
        connection.setRequestProperty("Accept", "text/html,application/xhtml+xml")
        val finalHost = runCatching {
            URI(connection.url.toString()).host?.lowercase(Locale.ROOT)
        }.getOrNull()
        if (finalHost !in pageHosts) return null
        if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
        val length = connection.contentLengthLong
        if (length > MAX_HTML_BYTES) return null
        connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val chars = CharArray(MAX_HTML_BYTES)
            var read = 0
            while (read < chars.size) {
                val count = reader.read(chars, read, chars.size - read)
                if (count <= 0) break
                read += count
            }
            if (read >= chars.size) null else String(chars, 0, read)
        }
    } catch (_: Exception) {
        null
    } finally {
        connection.disconnect()
    }
}

object FilmPageParser {
    fun parse(html: String): FilmPageMetadata {
        val doc = Jsoup.parse(html)
        val title = firstText(
            doc,
            "h1.hero-title",
            "h1[itemprop=name]",
            "h1",
            "[itemprop=name]",
            "meta[property=og:title]",
        )
        val subtitle = firstText(doc, ".hero-sub", ".original-title", ".movie-original-title")
        val year = listOf(
            subtitle,
            firstText(doc, "[itemprop=datePublished]", "meta[property=video:release_date]"),
            firstText(doc, "title"),
            html.take(20_000),
        ).firstNotNullOfOrNull { extractYear(it) }
        return FilmPageMetadata(
            title = title,
            originalTitle = subtitle?.takeIf { it.isNotBlank() },
            year = year,
        )
    }

    fun matches(movie: TmdbMovie, metadata: FilmPageMetadata): Boolean {
        if (metadata.year != movie.year) return false
        val expected = listOf(movie.title, movie.originalTitle).map(::normalizeTitle).filter { it.isNotEmpty() }.toSet()
        val actual = listOfNotNull(metadata.title, metadata.originalTitle)
            .flatMap { splitTitleAndYear(it) }
            .map(::normalizeTitle)
            .filter { it.isNotEmpty() }
            .toSet()
        return actual.any { it in expected }
    }

    private fun firstText(doc: Document, vararg selectors: String): String? {
        selectors.forEach { selector ->
            doc.selectFirst(selector)?.let { element ->
                val value = if (element.tagName() == "meta") element.attr("content") else element.text()
                if (value.isNotBlank()) return value.trim()
            }
        }
        return null
    }

    private fun extractYear(value: String?): String? = value
        ?.let { Regex("(?:19|20)[0-9]{2}").find(it)?.value }

    private fun splitTitleAndYear(value: String): List<String> {
        val withoutYear = value.replace(Regex("[0-9]{4}"), " ").trim()
        return listOf(value, withoutYear)
    }

    private fun normalizeTitle(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{Nd}]+"), " ")
        .trim()
}
