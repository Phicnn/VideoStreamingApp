package com.yourname.app.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface HistoryDao {
    @Query("SELECT * FROM watch_history")
    suspend fun getAllHistory(): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE id = :contentId")
    suspend fun getById(contentId: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(history: WatchHistoryEntity)

    @Query("SELECT * FROM watch_history WHERE isFavorite = 1")
    suspend fun getFavorites(): List<WatchHistoryEntity>
}
