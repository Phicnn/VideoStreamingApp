package com.beswatch.app.scraper

import com.beswatch.app.data.catalog.WebSourcePolicy
import com.beswatch.app.data.web.FilmPageParser
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.nodes.Document
import java.net.URI
import java.text.Normalizer
import java.util.Locale

/**
 * POC-01 generic, offline content analyzer. It reuses the existing [PlayerPageInspector] (media) and
 * [FilmPageParser] (title fallback) instead of maintaining a second parser, and performs no network
 * request or playback proof. Output is limited to [GenericHtmlStatus] candidates.
 */
class GenericHtmlContentAnalyzer {

    fun analyze(baseUrl: String, html: String): GenericHtmlResult {
        // The base URL must be a usable HTTPS document URL; anything else is a parse error, not content.
        val base = WebSourcePolicy.validHttpsUrl(baseUrl)
            ?: return GenericHtmlResult(GenericHtmlStatus.PARSE_ERROR, reason = "Geçersiz base URL.")
        if (html.isBlank()) {
            return GenericHtmlResult(GenericHtmlStatus.PARSE_ERROR, reason = "HTML gövdesi boş.")
        }
        val document = org.jsoup.Jsoup.parse(html, base)
        val jsonLd = jsonLdCandidates(document)
        val parsed = FilmPageParser.parse(html)
        val catalogLinks = jsonLd.catalogLinks

        val rawCandidates = jsonLd.candidates
        val contentCandidates = if (rawCandidates.isNotEmpty()) {
            rawCandidates.map { raw ->
                GenericContentCandidate(
                    title = raw.title,
                    year = raw.year,
                    pageUrl = safeCandidate(base, raw.pageUrl),
                )
            }.distinctBy { normalizedKey(it.title, it.year) }
        } else {
            listOfNotNull(fallbackCandidate(document, parsed, base))
        }

        val media = linkedSetOf<String>()
        PlayerPageInspector.inspect(html, base).mediaCandidates.forEach { raw ->
            safeCandidate(base, raw)?.let(media::add)
        }
        rawCandidates.flatMap { it.contentUrls }.forEach { raw ->
            safeCandidate(base, raw)?.takeIf(::isDirectMedia)?.let(media::add)
        }
        openGraphVideoUrls(document).forEach { raw ->
            safeCandidate(base, raw)?.takeIf(::isDirectMedia)?.let(media::add)
        }

        val iframes = linkedSetOf<String>()
        PlayerPageInspector.iframeCandidates(html, base).forEach { raw ->
            safeCandidate(base, raw)?.let(iframes::add)
        }
        rawCandidates.flatMap { it.embedUrls }.forEach { raw ->
            safeCandidate(base, raw)?.let(iframes::add)
        }

        val poster = posterUrl(rawCandidates, document, base)
        val torrentOnly = torrentMarker.containsMatchIn(html) && media.isEmpty() && iframes.isEmpty()

        return when {
            contentCandidates.size > 1 && catalogLinks.isEmpty() -> GenericHtmlResult(
                status = GenericHtmlStatus.AMBIGUOUS,
                candidates = contentCandidates,
                reason = "Birden fazla farklı film/içerik adayı bulundu; seçim yapılmadı.",
            )

            torrentOnly -> GenericHtmlResult(
                status = GenericHtmlStatus.UNSUPPORTED,
                reason = "Torrent/magnet bağlantıları desteklenmiyor.",
            )

            contentCandidates.size == 1 -> {
                val content = contentCandidates.single()
                if (media.isNotEmpty() || iframes.isNotEmpty()) {
                    GenericHtmlResult(
                        status = GenericHtmlStatus.MEDIA_CANDIDATE_FOUND,
                        title = content.title,
                        year = content.year,
                        posterUrl = poster,
                        mediaCandidates = media.toList(),
                        iframeCandidates = iframes.toList(),
                    )
                } else {
                    GenericHtmlResult(
                        status = GenericHtmlStatus.CONTENT_FOUND,
                        title = content.title,
                        year = content.year,
                        posterUrl = poster,
                    )
                }
            }

            catalogLinks.isNotEmpty() -> GenericHtmlResult(
                status = GenericHtmlStatus.CATALOG_FOUND,
                catalogLinks = catalogLinks,
                reason = "Katalog/liste yapısı bulundu; oynatma doğrulanmadı.",
            )

            media.isNotEmpty() || iframes.isNotEmpty() -> GenericHtmlResult(
                status = GenericHtmlStatus.MEDIA_CANDIDATE_FOUND,
                mediaCandidates = media.toList(),
                iframeCandidates = iframes.toList(),
            )

            else -> GenericHtmlResult(
                status = GenericHtmlStatus.UNSUPPORTED,
                reason = if (jsonLd.parseFailed) {
                    "JSON-LD çözümlenemedi ve desteklenen metadata bulunamadı."
                } else {
                    "Desteklenen içerik veya metadata bulunamadı."
                },
            )
        }
    }

    private class RawCandidate(
        val title: String,
        val year: String?,
        val pageUrl: String?,
        val contentUrls: List<String>,
        val embedUrls: List<String>,
        val images: List<String>,
    )

    private class JsonLdScan(
        val candidates: List<RawCandidate>,
        val catalogLinks: List<String>,
        val parseFailed: Boolean,
    )

    private fun jsonLdCandidates(document: Document): JsonLdScan {
        val nodes = mutableListOf<JSONObject>()
        var parseFailed = false
        val scripts = document.select("script").toList()
            .filter { it.attr("type").equals("application/ld+json", true) }
        for (script in scripts) {
            val value = runCatching { JSONTokener(script.data()).nextValue() }.getOrNull()
            if (value == null) {
                parseFailed = true
                continue
            }
            walk(value, nodes)
        }
        val candidates = nodes.mapNotNull(::rawCandidate)
        val catalogLinks = catalogItemLinks(nodes, document.baseUri().ifBlank { null })
        return JsonLdScan(candidates, catalogLinks, parseFailed)
    }

    /**
     * Explicit catalog evidence only: at least two VALID, DISTINCT HTTPS item links survive
     * resolution against the page base and the shared security filter. Duplicate entries, invalid
     * URLs, the same resolved URL with different labels, or a single surviving link are NOT a
     * catalog (the analyzer then falls through to content/ambiguity/unsupported handling).
     * Arbitrary HTML without an ItemList is never treated as a catalog.
     */
    private fun catalogItemLinks(nodes: List<JSONObject>, base: String?): List<String> {
        val pageBase = base?.takeIf { WebSourcePolicy.validHttpsUrl(it) != null } ?: return emptyList()
        val links = linkedSetOf<String>()
        for (node in nodes) {
            if ("itemlist" !in nodeTypes(node)) continue
            val items = node.optJSONArray("itemListElement") ?: continue
            for (index in 0 until items.length()) {
                val raw = itemUrl(items.opt(index)) ?: continue
                safeCandidate(pageBase, raw)?.let(links::add)
            }
        }
        return if (links.size >= 2) links.toList() else emptyList()
    }

    private fun itemUrl(value: Any?): String? = when (value) {
        is String -> value.takeIf { it.isNotBlank() }
        is JSONObject -> {
            val item = value.opt("item")
            listOf(
                value.optString("url"),
                value.optString("@id"),
                (item as? JSONObject)?.optString("url").orEmpty(),
                (item as? JSONObject)?.optString("@id").orEmpty(),
                item as? String,
            ).firstOrNull { it is String && it.isNotBlank() } as? String
        }
        else -> null
    }

    /** Walks arrays, `@graph` and nested objects; JSON has no cycles, so recursion is bounded by input. */
    private fun walk(value: Any?, out: MutableList<JSONObject>) {
        when (value) {
            is JSONArray -> (0 until value.length()).forEach { walk(value.opt(it), out) }
            is JSONObject -> {
                out += value
                val keys = value.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key == "@context") continue
                    walk(value.opt(key), out)
                }
            }
        }
    }

    private fun rawCandidate(node: JSONObject): RawCandidate? {
        val types = nodeTypes(node)
        if (types.none { it == "movie" || it == "videoobject" }) return null
        val title = listOf(node.optString("name"), node.optString("headline"))
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?: return null
        return RawCandidate(
            title = title,
            year = yearOfDate(node.opt("datePublished")),
            pageUrl = strings(node.opt("url")).firstOrNull(),
            contentUrls = strings(node.opt("contentUrl")),
            embedUrls = strings(node.opt("embedUrl")),
            images = strings(node.opt("image")),
        )
    }

    private fun nodeTypes(node: JSONObject): Set<String> {
        val value = node.opt("@type") ?: return emptySet()
        return strings(value)
            .map { it.substringAfterLast('/').substringAfterLast(':') }
            .map { it.lowercase(Locale.ROOT) }
            .toSet()
    }

    private fun strings(value: Any?): List<String> = when (value) {
        is String -> listOf(value)
        is JSONArray -> (0 until value.length()).flatMap { strings(value.opt(it)) }
        is JSONObject -> strings(value.opt("url")).ifEmpty { strings(value.opt("contentUrl")) }
        else -> emptyList()
    }

    /**
     * Year only from an explicit date field. The loose [FilmPageParser] year scan is deliberately
     * not reused here: a decorative 4-digit number must never become an invented release year.
     */
    private fun yearOfDate(value: Any?): String? =
        strings(value).asSequence().mapNotNull(::yearOf).firstOrNull()

    private fun yearOf(text: String): String? =
        YEAR.find(text)?.value

    private fun fallbackCandidate(
        document: Document,
        parsed: com.beswatch.app.data.web.FilmPageMetadata,
        base: String,
    ): GenericContentCandidate? {
        val title = listOf(
            parsed.title,
            openGraphTitle(document),
        ).firstOrNull { !it.isNullOrBlank() }?.trim() ?: return null
        return GenericContentCandidate(
            title = title,
            year = explicitYear(document),
            pageUrl = base,
        )
    }

    private fun explicitYear(document: Document): String? {
        val dated = document.select("[itemprop=datePublished]")
            .mapNotNull { element ->
                listOf(element.attr("datetime"), element.attr("content"), element.text())
                    .firstOrNull { it.isNotBlank() }
            }
        val metas = document.select("meta").toList()
            .filter { it.attr("property") in YEAR_META_PROPERTIES || it.attr("itemprop") == "datePublished" }
            .map { it.attr("content") }
        return (dated + metas).asSequence().mapNotNull(::yearOf).firstOrNull()
    }

    private fun openGraphTitle(document: Document): String? = metaProperty(document, "og:title")

    private fun openGraphImage(document: Document): String? =
        metaProperty(document, "og:image") ?: metaProperty(document, "og:image:secure_url")

    private fun openGraphVideoUrls(document: Document): List<String> =
        OPEN_GRAPH_VIDEO_PROPERTIES.mapNotNull { property -> metaProperty(document, property) }

    private fun metaProperty(document: Document, property: String): String? =
        document.select("meta").firstOrNull { it.attr("property") == property }?.attr("content")?.trim()?.takeIf(String::isNotBlank)

    private fun posterUrl(rawCandidates: List<RawCandidate>, document: Document, base: String): String? {
        if (rawCandidates.size > 1) return null
        val raw = rawCandidates.singleOrNull()?.images?.firstOrNull() ?: openGraphImage(document)
        return safeCandidate(base, raw)
    }

    /**
     * Resolves against [base] and accepts only public HTTPS URLs; `http`, `javascript:`, `data:`,
     * credentials, non-default ports and private/link-local hosts are rejected.
     */
    private fun safeCandidate(base: String, raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val resolved = runCatching { URI(base).resolve(text).toString() }.getOrNull() ?: return null
        val valid = WebSourcePolicy.validHttpsUrl(resolved) ?: return null
        return valid.takeIf(WebSourcePolicy::automaticHostAllowed)
    }

    private fun isDirectMedia(url: String): Boolean {
        val path = runCatching { URI(url).path }.getOrNull().orEmpty().lowercase(Locale.ROOT)
        return path.endsWith(".mp4") || path.endsWith(".m3u8")
    }

    private fun normalizedKey(title: String, year: String?): String = buildString {
        append(Normalizer.normalize(title, Normalizer.Form.NFKD).replace(MARKS, "").lowercase(Locale.ROOT))
        append('|')
        append(year.orEmpty())
    }

    private companion object {
        private val YEAR = Regex("(?:19|20)[0-9]{2}")
        private val MARKS = Regex("\\p{M}+")
        private val OPEN_GRAPH_VIDEO_PROPERTIES =
            listOf("og:video", "og:video:url", "og:video:secure_url")
        private val YEAR_META_PROPERTIES = setOf(
            "video:release_date",
            "og:video:release_date",
            "article:published_time",
        )
        private val torrentMarker = Regex("""magnet:\?xt=|\.torrent(?=["'\s>])""", RegexOption.IGNORE_CASE)
    }
}
