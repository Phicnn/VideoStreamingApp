package com.beswatch.app.scraper

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.select.Elements
import java.net.URI

data class ScrapedContent(
    val title: String,
    val posterUrl: String,
    val embedUrl: String,
    /** Title actually found in a recognised heading; null when the page has no usable title. */
    val parsedTitle: String? = null,
    val year: String? = null,
    val iframeCandidates: List<String> = emptyList(),
    val playerPageUrl: String? = null,
    val playerKindHint: String? = null,
)

class ContentScraper {

    suspend fun scrapeMoviePage(targetUrl: String): ScrapedContent = withContext(Dispatchers.IO) {
        val doc = Jsoup.connect(targetUrl)
            .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .timeout(10000)
            .get()
        parseFetchedMovieDocument(doc)
    }
}

internal fun parseFetchedMovieDocument(doc: Document): ScrapedContent {
    val content = parseMovieDocument(doc)
    if (content.posterUrl.isBlank() && content.iframeCandidates.isEmpty() && content.embedUrl.isBlank()) {
        return content
    }
    val resolved = content.iframeCandidates.map { resolve(doc, it) }
    return content.copy(
        posterUrl = content.posterUrl.takeIf { it.isNotBlank() }?.let { resolve(doc, it) }.orEmpty(),
        embedUrl = content.embedUrl.takeIf { it.isNotBlank() }?.let { resolve(doc, it) }.orEmpty(),
        iframeCandidates = resolved,
        playerPageUrl = content.playerPageUrl?.let { resolve(doc, it) },
    )
}

internal fun parseMovieDocument(doc: Document): ScrapedContent {
    val parsedTitle = titleOf(doc)
    val legacyTitle = doc.select("h1.film-title, h1.entry-title").text()
    val candidates = iframeCandidates(doc)
    val embed = primaryEmbed(doc)
    return ScrapedContent(
        // Preserve the historical concatenated heading text for existing callers/tests.
        title = legacyTitle.ifBlank { parsedTitle ?: "İsimsiz Film" },
        posterUrl = posterOf(doc),
        embedUrl = embed,
        parsedTitle = parsedTitle,
        year = yearOf(doc),
        iframeCandidates = candidates,
        playerPageUrl = embed.takeIf { it.isNotBlank() },
        playerKindHint = embed.takeIf { it.isNotBlank() }?.let { "IFRAME" },
    )
}

/**
 * Title preference: explicit film-title/entry-title heading, then a generic h1 that carries a
 * link (the fixture's h1 wraps its title in <a>). A plain unrelated h1 stays display-only fallback.
 */
private fun titleOf(doc: Document): String? {
    val explicit = doc.selectFirst("h1.film-title, h1.entry-title")?.text()?.trim()
    if (!explicit.isNullOrBlank()) return explicit
    return doc.select("h1").firstOrNull { it.selectFirst("a") != null && it.text().isNotBlank() }
        ?.text()?.trim()?.takeIf { it.isNotBlank() }
}

private fun posterOf(doc: Document): String {
    val legacy = doc.select("div.poster img, div.film-poster img")
    if (legacy.isNotEmpty()) {
        legacyAttributeUrl(legacy)?.let { return it }
    }
    val picture = doc.selectFirst("picture img") ?: return ""
    return attributeUrl(picture).orEmpty()
}

/** Year comes from the visible /yil/ breadcrumb; schema datePublished is deliberately ignored. */
private fun yearOf(doc: Document): String? {
    for (link in doc.select("a[href*=/yil/]")) {
        val fromHref = Regex("""/yil/(\d{4})""").find(link.attr("href"))?.groupValues?.getOrNull(1)
        if (fromHref != null) return fromHref
        val fromText = Regex("""\b(19|20)\d{2}\b""").find(link.text())?.value
        if (fromText != null) return fromText
    }
    return null
}

private fun primaryEmbed(doc: Document): String {
    val legacy = doc.select("iframe.embed-player, div.player-container iframe")
    if (legacy.isNotEmpty()) {
        legacyAttributeUrl(legacy)?.let { return it }
    }
    val plx = doc.selectFirst("#plx iframe") ?: return ""
    return attributeUrl(plx).orEmpty()
}

private fun iframeCandidates(doc: Document): List<String> {
    val ordered = mutableListOf<Element>()
    ordered += doc.select("#plx iframe")
    ordered += doc.select("iframe.embed-player")
    ordered += doc.select("div.player-container iframe")
    val seen = mutableSetOf<Element>()
    val result = linkedSetOf<String>()
    for (element in ordered) {
        if (!seen.add(element)) continue
        attributeUrl(element)?.let(result::add)
    }
    return result.toList()
}

private fun legacyAttributeUrl(elements: Elements): String? {
    for ((index, attribute) in URL_ATTRIBUTES.withIndex()) {
        val element = elements.firstOrNull { it.hasAttr(attribute) } ?: continue
        val value = element.attr(attribute)
        if (value.isNotBlank()) return value
        // An explicitly blank src blocks later elements, but must not mask a lazy URL on the same element.
        for (fallback in URL_ATTRIBUTES.drop(index + 1)) {
            val candidate = element.attr(fallback)
            if (candidate.isNotBlank()) return candidate
        }
        return value
    }
    return null
}

private fun attributeUrl(element: Element): String? {
    for (attribute in URL_ATTRIBUTES) {
        val value = element.attr(attribute).trim()
        if (value.isBlank()) continue
        if (value.startsWith("javascript:", ignoreCase = true) || value.startsWith("data:", ignoreCase = true)) continue
        return value
    }
    return null
}

private val URL_ATTRIBUTES = listOf("src", "data-src", "data-lazy-src", "data-url")

private fun resolve(doc: Document, raw: String): String =
    runCatching { URI(doc.baseUri()).resolve(raw).toString() }.getOrDefault(raw)
