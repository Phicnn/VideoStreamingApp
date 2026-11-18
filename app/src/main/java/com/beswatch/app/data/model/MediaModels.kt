package com.beswatch.app.data.model

data class Series(
    val id: String,
    val title: String,
    val posterUrl: String,
    val seasons: List<Season>
)

data class Season(
    val seasonNumber: Int,
    val episodes: List<Episode>
)

data class Episode(
    val id: String,
    val episodeNumber: Int,
    val title: String,
    val streamUrls: List<String>
)
