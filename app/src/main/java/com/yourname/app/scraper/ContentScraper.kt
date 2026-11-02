package com.yourname.app.scraper

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URI

data class ScrapedContent(
    val title: String,
    val posterUrl: String,
    val embedUrl: String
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
    if (content.embedUrl.isBlank()) return content
    val absolute = runCatching { URI(doc.baseUri()).resolve(content.embedUrl).toString() }.getOrDefault(content.embedUrl)
    return content.copy(embedUrl = absolute)
}

internal fun parseMovieDocument(doc: Document): ScrapedContent {
    val title = doc.select("h1.film-title, h1.entry-title").text()
    val posterUrl = doc.select("div.poster img, div.film-poster img").attr("src")
    val embedUrl = doc.select("iframe.embed-player, div.player-container iframe").attr("src")

    return ScrapedContent(
        title = title.ifEmpty { "İsimsiz Film" },
        posterUrl = posterUrl,
        embedUrl = embedUrl
    )
}
