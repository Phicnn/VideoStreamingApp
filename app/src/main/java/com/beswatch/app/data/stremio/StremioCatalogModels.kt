package com.beswatch.app.data.stremio

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

data class StremioResource(
    val name: String,
    val types: List<String>? = null,
    val idPrefixes: List<String>? = null,
)

data class StremioCatalogExtra(
    val name: String,
    val options: List<String> = emptyList(),
    val isRequired: Boolean = false,
)

data class StremioCatalogDefinition(
    val id: String,
    val type: String,
    val name: String,
    val extras: List<StremioCatalogExtra> = emptyList(),
) {
    fun extra(name: String): StremioCatalogExtra? = extras.firstOrNull { it.name == name }

    /** A catalog needing an opaque provider-specific value cannot be browsed by this generic UI. */
    val isBrowsable: Boolean get() = extras.filter { it.isRequired }.all { it.name == "search" }
}

data class StremioCatalogItem(
    val id: String,
    val type: String,
    val name: String,
    val releaseInfo: String? = null,
    val poster: String? = null,
    val animeType: String? = null,
)

data class StremioCatalogPage(
    val items: List<StremioCatalogItem>,
    val requestedSkip: Int,
    val responseCount: Int,
) {
    // Skip pages are offset-based. An empty response is exhausted; a short non-empty page
    // is not mistaken for exhaustion because no fixed provider page size is assumed.
    val nextSkip: Int? = if (responseCount > 0) requestedSkip + responseCount else null
    val hasMore: Boolean get() = nextSkip != null
}

data class StremioMetaVideo(
    val id: String?,
    val title: String?,
    val season: Int?,
    val episode: Int?,
    val overview: String?,
    val runtime: String?,
    val thumbnail: String? = null,
)

data class StremioMeta(
    val id: String,
    val type: String,
    val name: String,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val poster: String? = null,
    val background: String? = null,
    val releaseInfo: String? = null,
    val imdbRating: String? = null,
    val runtime: String? = null,
    val videos: List<StremioMetaVideo> = emptyList(),
    val imdbId: String? = null, // Display only; never substituted for the opaque source ID.
)

internal object StremioCatalogParser {
    fun page(json: JSONObject, skip: Int): StremioCatalogPage {
        val array = json.optJSONArray("metas")
        val responseCount = array?.length() ?: 0
        val ids = linkedSetOf<String>()
        val items = buildList {
            if (array != null) {
                for (index in 0 until array.length()) {
                    val value = array.optJSONObject(index) ?: continue
                    val id = value.text("id") ?: continue
                    val type = value.text("type") ?: continue
                    val name = value.text("name") ?: continue
                    if (!ids.add(id)) continue
                    add(StremioCatalogItem(id, type, name, value.text("releaseInfo") ?: value.text("year"),
                        https(value.text("poster")), value.text("animeType")))
                }
            }
        }
        return StremioCatalogPage(items, skip, responseCount)
    }

    fun meta(json: JSONObject, requestedType: String, requestedId: String): StremioMeta {
        val value = json.optJSONObject("meta") ?: throw StremioException("Meta yaniti yok")
        val id = value.text("id") ?: throw StremioException("Meta kimligi yok")
        val type = value.text("type") ?: throw StremioException("Meta turu yok")
        if (id != requestedId || type != requestedType) throw StremioException("Meta kimligi eslesmiyor")
        val name = value.text("name") ?: throw StremioException("Meta adi yok")
        val videos = value.optJSONArray("videos").let { array ->
            if (array == null) emptyList() else buildList {
                for (index in 0 until array.length()) {
                    val video = array.optJSONObject(index) ?: continue
                    add(StremioMetaVideo(
                        id = video.text("id"),
                        title = video.text("title"),
                        season = video.optionalInt("season"),
                        episode = video.optionalInt("episode"),
                        overview = video.text("overview"),
                        runtime = video.text("runtime"),
                        // Optional artwork is never an episode identity or a reason to drop a row.
                        thumbnail = (video.opt("thumbnail") as? String)?.takeIf {
                            // Legacy text parsing stays compatible, but normalized/foreign raw
                            // identities cannot gain network authority through optional artwork.
                            value.opt("id") == id && value.opt("type") == type &&
                                video.opt("id") is String && video.opt("id") == video.text("id")
                        }?.let {
                            com.beswatch.app.data.archive.EpisodeArtworkPolicy.publicUrl(it)?.toString()
                        },
                    ))
                }
            }
        }
        return StremioMeta(
            id = id,
            type = type,
            name = name,
            description = value.text("description"),
            genres = value.optJSONArray("genres").stringValues(),
            poster = https(value.text("poster")),
            background = https(value.text("background")),
            releaseInfo = value.text("releaseInfo") ?: value.text("year"),
            imdbRating = value.text("imdbRating"),
            runtime = value.text("runtime"),
            videos = videos,
            imdbId = value.text("imdb_id"),
        )
    }

    fun catalog(value: JSONObject): StremioCatalogDefinition? {
        val id = value.text("id") ?: return null
        val type = value.text("type") ?: return null
        val name = value.text("name") ?: id
        val extras = linkedMapOf<String, StremioCatalogExtra>()
        value.optJSONArray("extraSupported")?.let { array ->
            for (index in 0 until array.length()) {
                array.optString(index).takeIf { it.isNotBlank() }?.let { extras[it] = StremioCatalogExtra(it) }
            }
        }
        value.optJSONArray("extra")?.let { array ->
            for (index in 0 until array.length()) {
                val extra = when (val item = array.opt(index)) {
                    is String -> StremioCatalogExtra(item)
                    is JSONObject -> {
                        val extraName = item.text("name") ?: continue
                        StremioCatalogExtra(extraName, item.optJSONArray("options").stringValues(), item.optBoolean("isRequired", false))
                    }
                    else -> null
                } ?: continue
                // Object descriptors carry options/required flags and take precedence over strings.
                extras[extra.name] = extra
            }
        }
        return StremioCatalogDefinition(id, type, name, extras.values.toList())
    }

    private fun JSONObject.text(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return opt(key)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun JSONObject.optionalInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return when (val value = opt(key)) {
            is Number -> value.toInt()
            is String -> value.toIntOrNull()
            else -> null
        }
    }

    private fun JSONArray?.stringValues(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (index in 0 until length()) {
                if (isNull(index)) continue
                opt(index)?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
    }

    private fun https(value: String?): String? {
        val uri = value?.let { runCatching { URI(it) }.getOrNull() } ?: return null
        return value.takeIf { uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.rawUserInfo == null }
    }
}
