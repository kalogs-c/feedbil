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

    @Query("SELECT * FROM tags WHERE id = :id")
    suspend fun findById(id: Long): TagEntity?

    /** Returns the rows changed, so a deleted tag is reported as zero. */
    @Query("UPDATE tags SET name = :name, color = :color WHERE id = :id")
    suspend fun update(id: Long, name: String, color: String): Int

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Used by rename: the tag's own row must not conflict with itself. */
    @Query("SELECT COUNT(*) FROM tags WHERE name = :name AND id != :exceptId")
    suspend fun countByNameExcept(name: String, exceptId: Long): Int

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

    /** The tag-centric view used by the attach-to-feeds picker. */
    @Query("SELECT feedId FROM feed_tags WHERE tagId = :tagId")
    suspend fun getFeedIdsForTag(tagId: Long): List<Long>

    @Query("DELETE FROM feed_tags WHERE tagId = :tagId")
    suspend fun deleteTagFeeds(tagId: Long)
}
