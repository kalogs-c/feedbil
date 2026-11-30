package com.kalogsc.feedbil.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.kalogsc.feedbil.data.local.entity.PlaybackPositionEntity

@Dao
interface PlaybackPositionDao {

    @Query("SELECT * FROM playback_positions WHERE articleId = :articleId")
    suspend fun get(articleId: Long): PlaybackPositionEntity?

    @Query("SELECT * FROM playback_positions")
    suspend fun all(): List<PlaybackPositionEntity>

    @Upsert
    suspend fun upsert(position: PlaybackPositionEntity)
}
