package com.yourname.app.ui.catalog

import android.os.Parcelable
import com.yourname.app.data.catalog.CatalogItem
import com.yourname.app.data.catalog.CatalogType

internal enum class CatalogSection(val key: String, private val type: CatalogType?) {
    HOME("home", null),
    DISCOVER("discover", null),
    MOVIES("movies", CatalogType.MOVIE),
    SERIES("series", CatalogType.SERIES);

    fun itemsFrom(catalogue: List<CatalogItem>): List<CatalogItem> =
        if (type == null) catalogue else catalogue.filter { it.type == type }

    companion object {
        fun fromKey(key: String?): CatalogSection = values().firstOrNull { it.key == key } ?: HOME
    }
}

internal data class CatalogSectionState(
    var selectedId: String? = null,
    var layoutState: Parcelable? = null,
    var widthDp: Int = 0,
    var columns: Int = 0,
    var focusTarget: String = "grid"
)
