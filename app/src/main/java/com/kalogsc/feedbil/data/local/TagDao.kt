package com.kalogsc.feedbil.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.kalogsc.feedbil.data.local.entity.FeedTagEntity
import com.kalogsc.feedbil.data.local.entity.TagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {

    /** Alphabetical order, matching the picker and the filter accordion. */
    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE ASC, id ASC")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE ASC, id ASC")
    suspend fun getAll(): List<TagEntity>

    /** The column already has NOCASE collation, so this lookup ignores case. */
    @Query("SELECT * FROM tags WHERE name = :name")
    suspend fun findByName(name: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(tag: TagEntity): Long

    @Query(
        """
        SELECT tags.* FROM tags
        INNER JOIN feed_tags ON feed_tags.tagId = tags.id
        WHERE feed_tags.feedId = :feedId
        ORDER BY tags.name COLLATE NOCASE ASC, tags.id ASC
        """,
    )
    suspend fun getByFeed(feedId: Long): List<TagEntity>

    @Query("DELETE FROM feed_tags WHERE feedId = :feedId")
    suspend fun deleteFeedTags(feedId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFeedTags(links: List<FeedTagEntity>)
}
