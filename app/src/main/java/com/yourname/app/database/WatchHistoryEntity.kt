package com.yourname.app.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val posterUrl: String,
    val currentPosition: Long,
    val seasonIndex: Int,
    val episodeIndex: Int,
    val isFavorite: Boolean
)
