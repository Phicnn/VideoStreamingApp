package com.yourname.app.data.catalog

enum class CatalogType { MOVIE, SERIES }

data class CatalogItem(
    val id: String,
    val title: String,
    val type: CatalogType,
    val year: Int,
    val genre: String,
    val summary: String,
    val durationMinutes: Int? = null,
    val seasonCount: Int? = null
)
