package com.beswatch.app.data.discovery

import com.beswatch.app.data.web.SiteDiscoveryCapability
import com.beswatch.app.data.web.WebProviderProfile
import com.beswatch.app.data.web.WebProviders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.regex.Pattern

private const val MAX_DISCOVERY_BODY = 1_500_000

private fun fetchDiscovery(url: String, accept: String = "text/html,application/xhtml+xml"): String? {
    if (!url.startsWith("https://")) return null
    val connection = runCatching { URI(url).toURL().openConnection() as HttpURLConnection }.getOrNull() ?: return null
    return try {
        connection.instanceFollowRedirects = true
        connection.connectTimeout = 5_000
        connection.readTimeout = 5_000
        connection.requestMethod = "GET"
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10; BESWatch)")
        connection.setRequestProperty("Accept", accept)
        if (connection.responseCode !in 200..299) return null
        connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val chars = CharArray(MAX_DISCOVERY_BODY)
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

private fun normalize(value: String?): String = value.orEmpty()
    .lowercase(Locale.ROOT)
    .replace(Regex("[^a-z0-9]+"), " ")
    .trim()

private fun titleMatches(request: DiscoveryRequest, title: String?, original: String?, year: String?): Boolean {
    val wanted = listOfNotNull(request.title, request.originalTitle).map(::normalize).filter { it.isNotEmpty() }.toSet()
    val got = listOfNotNull(title, original).map(::normalize).filter { it.isNotEmpty() }.toSet()
    if (wanted.isEmpty() || got.none { it in wanted }) return false
    return request.year.isNullOrBlank() || year?.take(4) == request.year.take(4)
}

/** FullHD exposes a small public autocomplete endpoint returning the already-resolved film slug. */
class FullHdDiscoveryAdapter(
    private val fetch: (String, String) -> String? = ::fetchDiscovery,
) : WebDiscoveryAdapter {
    override val id: String = "fullhd-autocomplete"
    private val profile: WebProviderProfile = WebProviders.FULLHD

    override fun allowedHosts(source: WebDiscoverySource): Set<String> = profile.pageHosts

    override suspend fun health(source: WebDiscoverySource): WebHealth =
        if (fetch(source.url, "text/html") != null) WebHealth.REACHABLE else WebHealth.UNREACHABLE

    override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit? {
        val host = profile.pageHosts.first { it.startsWith("www.") }
        val queries = listOfNotNull(request.title, request.originalTitle)
            .map { URLEncoder.encode(it, "UTF-8") }
            .distinct()
        for (query in queries) {
            val body = fetch("https://$host/autocomplete/q.php?q=$query", "application/json") ?: continue
            val array = runCatching { JSONArray(body) }.getOrNull() ?: continue
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                if (item.optString("prefix") != "film") continue
                val title = item.optString("baslik")
                val original = item.optString("altbaslik")
                val year = item.optString("yil")
                val slug = item.optString("dizilink")
                if (slug.isBlank() || !titleMatches(request, title, original, year)) continue
                val candidate = "https://$host/film/${slug.trim('/')}/"
                return DiscoveryHit(
                    title = title,
                    originalTitle = original.takeIf { it.isNotBlank() },
                    year = year,
                    requestedUrl = candidate,
                    finalUrl = candidate,
                )
            }
        }
        return null
    }
}

/** FilmDozu's public search results already expose film cards and their canonical /film/ links. */
class FilmDozuDiscoveryAdapter(
    private val fetch: (String, String) -> String? = ::fetchDiscovery,
) : WebDiscoveryAdapter {
    override val id: String = "filmdozu-html-search"
    private val profile: WebProviderProfile = WebProviders.FILMDOZU

    override fun allowedHosts(source: WebDiscoverySource): Set<String> = profile.pageHosts

    override suspend fun health(source: WebDiscoverySource): WebHealth =
        if (fetch(source.url, "text/html") != null) WebHealth.REACHABLE else WebHealth.UNREACHABLE

    override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit? {
        val host = "filmdozu.com"
        val queries = listOfNotNull(request.title, request.originalTitle).distinct()
        for (query in queries) {
            val body = fetch("https://$host/ara?q=${URLEncoder.encode(query, "UTF-8")}", "text/html") ?: continue
            val doc = Jsoup.parse(body)
            val links = doc.select("article a[href^=/film/], a[href^=/film/]")
            for (link in links) {
                val title = link.selectFirst("h3, [itemprop=name], .card-title")?.text()
                    ?: link.attr("title").takeIf { it.isNotBlank() }
                    ?: continue
                val year = link.selectFirst(".card-info span")?.text()
                    ?.let { Pattern.compile("(?:19|20)[0-9]{2}").matcher(it).let { m -> if (m.find()) m.group() else null } }
                if (!titleMatches(request, title, null, year)) continue
                val href = link.attr("href")
                if (!href.startsWith("/film/")) continue
                val candidate = "https://$host$href"
                return DiscoveryHit(
                    title = title,
                    year = year,
                    requestedUrl = candidate,
                    finalUrl = candidate,
                )
            }
        }
        return null
    }
}

/** Diziyou search exposes series and exact episode links; title alone is never enough. */
class DiziyouDiscoveryAdapter(
    private val fetch: (String, String) -> String? = ::fetchDiscovery,
) : WebDiscoveryAdapter {
    override val id: String = "diziyou-html-search"
    private val profile: WebProviderProfile = WebProviders.DIZIYOU
    private val episodePattern = Pattern.compile(
        "(\\d+)\\s*\\.?\\s*Sezon\\s*(\\d+)\\s*\\.?\\s*Bölüm",
        Pattern.CASE_INSENSITIVE,
    )
    private val host = "https://www.diziyou.one"

    override fun allowedHosts(source: WebDiscoverySource): Set<String> = profile.pageHosts

    override suspend fun health(source: WebDiscoverySource): WebHealth =
        if (withContext(Dispatchers.IO) { fetch("$host/", "text/html") } != null) {
            WebHealth.REACHABLE
        } else {
            WebHealth.UNREACHABLE
        }

    override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit? {
        val queries = if (request.episode != null) {
            listOfNotNull(request.originalTitle, request.title)
        } else {
            listOfNotNull(request.title, request.originalTitle)
        }.map { URLEncoder.encode(it, "UTF-8") }.distinct()
        for (query in queries) {
            val body = withContext(Dispatchers.IO) { fetch("$host/search/$query/", "text/html") } ?: continue
            val doc = Jsoup.parse(body)
            val requestedEpisode = request.episode
            for (link in doc.select("a[href]")) {
                val href = link.attr("href")
                if (!href.startsWith("$host/") || href.contains("/player/")) continue
                val title = link.attr("aria-label").ifBlank { link.attr("title") }
                    .ifBlank { link.text() }
                    .replace(Regex("\\s+"), " ").trim()
                if (title.isBlank()) continue
                val episodeMatch = episodePattern.matcher(title)
                if (requestedEpisode != null) {
                    if (!episodeMatch.find()) continue
                    val season = episodeMatch.group(1).toIntOrNull() ?: continue
                    val episode = episodeMatch.group(2).toIntOrNull() ?: continue
                    val baseTitle = title.substring(0, episodeMatch.start()).trim()
                    if (season != requestedEpisode.seasonNumber ||
                        episode != requestedEpisode.episodeNumber
                    ) continue
                    val wanted = listOfNotNull(request.title, request.originalTitle)
                        .map(::normalize).filter { it.isNotEmpty() }
                    val got = normalize(baseTitle)
                    if (wanted.none { got.contains(it) || it.contains(got) }) continue
                    val canonical = "$host/${href.substringAfter("$host/").trim('/')}/"
                    return DiscoveryHit(
                        title = baseTitle,
                        requestedUrl = canonical,
                        finalUrl = canonical,
                        mediaType = DiscoveryMediaType.SERIES_EPISODE,
                        seasonNumber = season,
                        episodeNumber = episode,
                    )
                } else {
                    if (episodeMatch.find()) continue
                    if (!titleMatches(request, title, null, null)) continue
                    val canonical = "$host/${href.substringAfter("$host/").trim('/')}/"
                    return DiscoveryHit(
                        title = title,
                        requestedUrl = canonical,
                        finalUrl = canonical,
                    )
                }
            }
        }
        return null
    }
}

object SiteDiscoveryAdapters {
    val all: List<WebDiscoveryAdapter> = listOf(
        FullHdDiscoveryAdapter(),
        FilmDozuDiscoveryAdapter(),
        DiziyouDiscoveryAdapter(),
    )

    fun capabilityFor(profile: WebProviderProfile?): SiteDiscoveryCapability =
        profile?.discoveryCapability ?: SiteDiscoveryCapability.UNSUPPORTED
}
