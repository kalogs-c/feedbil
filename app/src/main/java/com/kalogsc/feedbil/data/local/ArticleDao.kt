package com.kalogsc.feedbil.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.kalogsc.feedbil.data.local.entity.ArticleEntity
import com.kalogsc.feedbil.data.local.entity.ArticleWithFeedEntity
import kotlinx.coroutines.flow.Flow

/** Lightweight stored state used to reconcile feed-provided article metadata. */
data class ArticleRefreshState(
    val id: Long,
    val link: String?,
    val guid: String?,
    val audioUrl: String?,
    val imageUrl: String?,
)

@Dao
interface ArticleDao {

    /**
     * Inserts the batch, skipping rows that collide with the unique
     * `(feedId, guid)` or `(feedId, link)` indexes. Returns the generated row
     * ids, with `-1` for every skipped duplicate.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(articles: List<ArticleEntity>): List<Long>

    /** All retained articles, newest first; used by the embedding cache. */
    @Query("SELECT * FROM articles ORDER BY publishedAt DESC, id DESC")
    suspend fun all(): List<ArticleEntity>

    @Query("SELECT * FROM articles WHERE feedId = :feedId ORDER BY publishedAt DESC, id DESC")
    suspend fun getByFeed(feedId: Long): List<ArticleEntity>

    /** Combined list across feeds, newest first, with the current feed name. */
    @Query(
        """
        SELECT articles.*, feeds.name AS feedName
        FROM articles
        INNER JOIN feeds ON feeds.id = articles.feedId
        ORDER BY articles.publishedAt DESC, articles.id DESC
        """,
    )
    @Transaction
    fun observeAllWithFeed(): Flow<List<ArticleWithFeedEntity>>

    @Query("SELECT * FROM articles WHERE id = :id")
    suspend fun findById(id: Long): ArticleEntity?

    /**
     * Loads feed-scoped identity and feed-provided metadata for refresh diffs.
     * Returns the whole feed instead of an `IN (:links)` list: the incoming
     * batch can be large enough to hit SQLite's bind-parameter limit.
     */
    @Query("SELECT id, link, guid, audioUrl, imageUrl FROM articles WHERE feedId = :feedId")
    suspend fun findRefreshStateByFeed(feedId: Long): List<ArticleRefreshState>

    /** Cached AI summary, or `null` when the article has none (or is gone). */
    @Query("SELECT summary FROM articles WHERE id = :id")
    suspend fun getSummary(id: Long): String?

    @Query("UPDATE articles SET summary = :summary WHERE id = :id")
    suspend fun saveSummary(id: Long, summary: String)

    /** Called when the active model changes, so old output is never shown as new. */
    @Query("UPDATE articles SET summary = NULL WHERE summary IS NOT NULL")
    suspend fun clearSummaries()

    @Query("SELECT COUNT(*) FROM articles WHERE feedId = :feedId")
    suspend fun countByFeed(feedId: Long): Int

    @Query("SELECT DISTINCT feedId FROM articles")
    suspend fun feedIdsWithArticles(): List<Long>

    @Query("DELETE FROM articles WHERE feedId = :feedId AND publishedAt < :cutoffEpochMillis")
    suspend fun deleteExpired(feedId: Long, cutoffEpochMillis: Long): Int

    @Query("DELETE FROM articles WHERE publishedAt < :cutoffEpochMillis")
    suspend fun deleteExpiredEverywhere(cutoffEpochMillis: Long): Int

    /**
     * Deletes everything beyond the newest [maxArticles] of a feed, ordered by
     * [publishedAt] and then row id. Read state does not affect which articles
     * are kept; an article still served by the feed can be reinserted as a new
     * row if it was previously trimmed.
     */
    @Query(
        """
        DELETE FROM articles
        WHERE feedId = :feedId
          AND id NOT IN (
              SELECT id
              FROM articles
              WHERE feedId = :feedId
              ORDER BY publishedAt DESC,
                       id DESC
              LIMIT :maxArticles
          )
        """,
    )
    suspend fun trimToLimit(feedId: Long, maxArticles: Int): Int

    @Query("UPDATE articles SET lastReadAt = :readAtEpochMillis WHERE id = :id")
    suspend fun markRead(id: Long, readAtEpochMillis: Long)

    /**
     * Feed metadata updates use `IS NOT` so a null-safe comparison keeps a
     * refresh that changed nothing from re-emitting the observed article list.
     */
    @Query("UPDATE articles SET audioUrl = :audioUrl WHERE id = :id AND audioUrl IS NOT :audioUrl")
    suspend fun updateAudioUrl(id: Long, audioUrl: String?)

    @Query("UPDATE articles SET imageUrl = :imageUrl WHERE id = :id AND imageUrl IS NOT :imageUrl")
    suspend fun updateImageUrl(id: Long, imageUrl: String?)
}
