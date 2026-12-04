package com.kalogsc.feedbil.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.kalogsc.feedbil.data.local.entity.RecommendationEntity

@Dao
interface RecommendationDao {

    @Query("SELECT * FROM recommendations WHERE articleId = :articleId")
    suspend fun get(articleId: Long): RecommendationEntity?

    @Query("SELECT * FROM recommendations ORDER BY selectedAt DESC")
    suspend fun all(): List<RecommendationEntity>

    /** A selected record whose delivery and open times have not been set yet. */
    @Query(
        "SELECT * FROM recommendations WHERE deliveredAt IS NULL AND openedAt IS NULL " +
            "ORDER BY selectedAt DESC LIMIT 1",
    )
    suspend fun pending(): RecommendationEntity?

    /** Duplicate article ids are ignored: the first attempt must keep its state. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(recommendation: RecommendationEntity): Long

    @Query(
        "UPDATE recommendations SET deliveredAt = :at " +
            "WHERE articleId = :articleId AND deliveredAt IS NULL",
    )
    suspend fun markDelivered(articleId: Long, at: Long)

    @Query(
        "UPDATE recommendations SET openedAt = :at " +
            "WHERE articleId = :articleId AND openedAt IS NULL",
    )
    suspend fun markOpened(articleId: Long, at: Long)

    /**
     * A selection that was never delivered or opened cannot be recovered once
     * its local day is over. Keep delivered history (and its unique article id)
     * so the same article is never recommended twice.
     */
    @Query(
        "DELETE FROM recommendations WHERE deliveredAt IS NULL AND openedAt IS NULL " +
            "AND explanation IS NOT NULL AND TRIM(explanation) != '' AND selectedAt < :before",
    )
    suspend fun deleteUndeliveredBefore(before: Long): Int

    /** Undo a delivery mark when the platform refused the notification. */
    @Query(
        "UPDATE recommendations SET deliveredAt = NULL " +
            "WHERE articleId = :articleId AND deliveredAt IS NOT NULL AND openedAt IS NULL",
    )
    suspend fun clearDelivery(articleId: Long)

    /** Retires a pending row whose article was read or deleted. */
    @Query("DELETE FROM recommendations WHERE articleId = :articleId")
    suspend fun delete(articleId: Long)
}
