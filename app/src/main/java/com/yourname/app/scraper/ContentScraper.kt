package com.yourname.app.scraper

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

data class ScrapedContent(
    val title: String,
    val posterUrl: String,
    val embedUrl: String
)

class ContentScraper {

    suspend fun scrapeMoviePage(targetUrl: String): ScrapedContent? = withContext(Dispatchers.IO) {
        try {
            val doc = Jsoup.connect(targetUrl)
                .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .timeout(10000)
                .get()

            val content = parseMovieDocument(doc)
            val title = doc.select("h1.film-title, h1.entry-title").text()
            val embedUrl = content.embedUrl

            Log.d("Scraper", "Bulunan Film: $title -> Embed: $embedUrl")

            return@withContext content
        } catch (e: Exception) {
            Log.e("Scraper", "Hata oluştu: ${e.localizedMessage}")
            return@withContext null
        }
    }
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
