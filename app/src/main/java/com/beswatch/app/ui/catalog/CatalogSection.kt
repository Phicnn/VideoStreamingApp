package com.beswatch.app.ui.catalog

import android.os.Parcelable
import com.beswatch.app.data.catalog.ContentKind
import com.beswatch.app.data.catalog.HomeSourceItem

/**
 * The three content filters plus Home. A section accepts a verified row when it either ignores the kind
 * (Keşfet) or the row's own identity declares that kind. Nothing is re-classified: no provider can produce
 * a SERIES today, so Diziler is legitimately empty rather than padded with untyped videos.
 */
internal enum class CatalogSection(val key: String, val kind: ContentKind?) {
    HOME("home", null),
    DISCOVER("discover", null),
    MOVIES("movies", ContentKind.MOVIE),
    SERIES("series", ContentKind.SERIES),
    /** TMDb's Diziler destination in the shared shell; SERIES remains the source-catalogue filter. */
    TMDB_SERIES("tmdb_series", null),
    /** Anime is an independent content category. Provider/IMDb/TMDb conversion is never inferred. */
    ANIME("anime", null);

    fun accepts(item: HomeSourceItem): Boolean = kind == null || item.identity.kind == kind

    companion object {
        fun fromKey(key: String?): CatalogSection = values().firstOrNull { it.key == key } ?: HOME
    }
}

internal data class CatalogSectionState(
    var selectedId: String? = null,
    var layoutState: Parcelable? = null,
    var widthDp: Int = 0,
    var columns: Int = 0,
    var focusTarget: String = "grid",
    var genreId: Int? = null,
    var kind: ContentKind? = null
)
