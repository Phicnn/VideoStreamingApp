package com.beswatch.app.data.web

import android.content.res.Resources
import com.beswatch.app.R
import com.beswatch.app.data.tmdb.TmdbMovie
import java.net.URI
import java.util.Locale

/**
 * A verified, explicit TMDb-movie -> provider-page mapping. There is deliberately no title-only or
 * fuzzy lookup: the exact TMDb id plus the expected release year and canonical title/original title
 * must all agree before the Play path is enabled.
 */
data class VerifiedWebPage(
    val tmdbId: Int,
    val title: String,
    val year: String,
    val pageUrl: String,
) {
    fun matches(movie: TmdbMovie): Boolean {
        if (movie.id != tmdbId) return false
        if (movie.year != year) return false
        return normalizeWebPageTitle(title).isNotEmpty() &&
            (normalizeWebPageTitle(movie.title) == normalizeWebPageTitle(title) ||
                normalizeWebPageTitle(movie.originalTitle) == normalizeWebPageTitle(title))
    }
}

private fun normalizeWebPageTitle(value: String): String = java.text.Normalizer
    .normalize(value, java.text.Normalizer.Form.NFKD)
    .replace(Regex("\\p{M}+"), "")
    .lowercase(Locale.ROOT)
    .replace(Regex("[^\\p{L}\\p{Nd}]+"), " ")
    .trim()

object WebPageCatalog {
    private val allowedPageHosts = setOf(
        "www.fullhdfilmizlesene.now",
        "fullhdfilmizlesene.now",
    )

    fun fromResources(resources: Resources): List<VerifiedWebPage> {
        val ids = resources.obtainTypedArray(R.array.web_page_tmdb_ids)
        val titles = resources.getStringArray(R.array.web_page_titles)
        val years = resources.getStringArray(R.array.web_page_years)
        val urls = resources.getStringArray(R.array.web_page_urls)
        try {
            if (ids.length() != titles.size || titles.size != years.size || years.size != urls.size) {
                return emptyList()
            }
            return (0 until ids.length()).mapNotNull { index ->
                build(
                    id = ids.getInt(index, 0),
                    title = titles[index],
                    year = years[index],
                    pageUrl = urls[index],
                )
            }
        } finally {
            ids.recycle()
        }
    }

    fun find(resources: Resources, movie: TmdbMovie): VerifiedWebPage? =
        fromResources(resources).firstOrNull { it.matches(movie) }

    fun findByTmdbId(resources: Resources, tmdbId: Int): VerifiedWebPage? =
        fromResources(resources).firstOrNull { it.tmdbId == tmdbId }

    fun build(id: Int, title: String, year: String, pageUrl: String): VerifiedWebPage? {
        if (id <= 0) return null
        if (!year.matches(Regex("[0-9]{4}"))) return null
        if (title.isBlank()) return null
        val uri = runCatching { URI(pageUrl.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", true)) return null
        if (uri.rawUserInfo != null) return null
        if (uri.port != -1 && uri.port != 443) return null
        if (uri.host?.lowercase(Locale.ROOT) !in allowedPageHosts) return null
        if (uri.rawQuery != null || uri.rawFragment != null) return null
        if (!uri.path.orEmpty().startsWith("/film/")) return null
        return VerifiedWebPage(id, title.trim(), year, uri.toString())
    }
}
