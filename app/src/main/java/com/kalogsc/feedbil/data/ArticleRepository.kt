package com.kalogsc.feedbil.data

import androidx.room.withTransaction
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.entity.toDomain
import com.kalogsc.feedbil.data.local.entity.toEntity
import com.kalogsc.feedbil.domain.ArticleIdentity
import com.kalogsc.feedbil.domain.RetentionPolicy
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleListItem
import com.kalogsc.feedbil.domain.model.Chapter
import com.kalogsc.feedbil.domain.model.ChapterDraft
import com.kalogsc.feedbil.domain.model.PlaybackPosition
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Stores articles and enforces retention. Callers never touch the database
 * directly, so the "insert then prune in one transaction" rule cannot be
 * bypassed by accident.
 */
class ArticleRepository(
    private val database: FeedbilDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val articleDao = database.articleDao()
    private val chapterDao = database.chapterDao()
    private val playbackPositionDao = database.playbackPositionDao()

    /**
     * Stores [articles] for [feedId] and applies retention to that feed in the
     * same transaction. Existing rows are left untouched; duplicates are
     * ignored. Returns the number of newly stored articles.
     *
     * Retention runs even when [articles] is empty: a successful refresh that
     * yields no storable entries must still expire old articles for that feed.
     * [chaptersByIdentity] is keyed by `guid ?: link` and replaces each article's
     * chapter list, even when the article itself already existed.
     */
    suspend fun store(
        feedId: Long,
        articles: List<Article>,
        chaptersByIdentity: Map<String, List<ChapterDraft>> = emptyMap(),
    ): Int {
        require(articles.all { it.feedId == feedId }) {
            "Every article must belong to feed $feedId"
        }

        return database.withTransaction {
            val rowIds = if (articles.isEmpty()) {
                emptyList()
            } else {
                articleDao.insertAll(articles.map { it.toEntity() })
            }
            pruneFeed(feedId)
            refreshArticleMetadata(feedId, articles, chaptersByIdentity)
            rowIds.count { it != ROW_ID_REJECTED }
        }
    }

    /**
     * Chapters, the audio URL and the image URL are feed-provided metadata, so
     * all three are re-read on every refresh — including for articles already
     * stored. An empty chapter list clears a set the publisher removed.
     */
    private suspend fun refreshArticleMetadata(
        feedId: Long,
        articles: List<Article>,
        chaptersByIdentity: Map<String, List<ChapterDraft>>,
    ) {
        if (articles.isEmpty()) return
        val rows = articleDao.findIdLinkAndGuidByFeed(feedId)
        val idsByGuid = rows.mapNotNull { row -> row.guid?.let { it to row.id } }.toMap()
        val idsByLink = rows.mapNotNull { row -> row.link?.let { it to row.id } }.toMap()
        articles.forEach { article ->
            // Guid is the primary identity; the link only identifies entries
            // whose feed omitted a guid.
            val articleId = article.guid?.let(idsByGuid::get)
                ?: article.link?.let(idsByLink::get)
                ?: return@forEach
            articleDao.updateAudioUrl(articleId, article.audioUrl)
            articleDao.updateImageUrl(articleId, article.imageUrl)
            chapterDao.deleteForArticle(articleId)
            val identity = ArticleIdentity.of(article.guid, article.link) ?: return@forEach
            val drafts = chaptersByIdentity[identity].orEmpty()
            if (drafts.isNotEmpty()) {
                chapterDao.insertAll(drafts.map { it.toEntity(articleId) })
            }
        }
    }

    /**
     * Applies both retention rules to every feed. Called after each refresh and
     * once at app startup so expired articles disappear even when the app was
     * closed for longer than the retention window.
     */
    suspend fun pruneAll() {
        database.withTransaction {
            articleDao.deleteExpiredEverywhere(RetentionPolicy.cutoffEpochMillis(clock()))
            articleDao.feedIdsWithArticles().forEach { feedId ->
                articleDao.trimToLimit(feedId, RetentionPolicy.MAX_ARTICLES_PER_FEED)
            }
        }
    }

    suspend fun getByFeed(feedId: Long): List<Article> =
        articleDao.getByFeed(feedId).map { it.toDomain() }

    /** Loads one article for the detail screen; `null` when it no longer exists. */
    suspend fun getById(articleId: Long): Article? = articleDao.findById(articleId)?.toDomain()

    /**
     * Combined list across all feeds, newest first. Re-emits when articles or
     * feed names change, so refresh, read state, renames, and deletes all show
     * up without a manual reload.
     */
    fun observeAllWithFeed(): Flow<List<ArticleListItem>> =
        articleDao.observeAllWithFeed().map { rows -> rows.map { it.toDomain() } }

    suspend fun countByFeed(feedId: Long): Int = articleDao.countByFeed(feedId)

    suspend fun markRead(articleId: Long) = articleDao.markRead(articleId, clock())

    /**
     * Cached AI summary for the detail screen. Generation is expensive, so a
     * stored summary is reused instead of running inference on every open.
     */
    suspend fun getSummary(articleId: Long): String? = articleDao.getSummary(articleId)

    /** Stores a newly generated summary for an article. */
    suspend fun saveSummary(articleId: Long, summary: String) =
        articleDao.saveSummary(articleId, summary)

    /**
     * One-shot read of an article's chapters in playback order, or an empty
     * list. A refresh can replace the list while the screen is open; if live
     * updates are needed later, expose a Flow from the chapters DAO instead.
     */
    suspend fun getChapters(articleId: Long): List<Chapter> =
        chapterDao.getForArticle(articleId).map { it.toDomain() }

    /**
     * Replaces an article's chapter list. Fetching a feed again may produce a
     * different list, so the old rows are removed in the same transaction.
     */
    suspend fun replaceChapters(articleId: Long, chapters: List<Chapter>) {
        require(chapters.all { it.articleId == articleId }) {
            "Every chapter must belong to article $articleId"
        }
        database.withTransaction {
            chapterDao.deleteForArticle(articleId)
            if (chapters.isNotEmpty()) chapterDao.insertAll(chapters.map { it.toEntity() })
        }
    }

    /** Last saved playback offset, or `null` for an article never played. */
    suspend fun getPlaybackPosition(articleId: Long): PlaybackPosition? =
        playbackPositionDao.get(articleId)?.toDomain()

    /** Saves an offset with the current time as its update timestamp. */
    suspend fun savePlaybackPosition(articleId: Long, positionMs: Long) {
        playbackPositionDao.upsert(
            PlaybackPosition(
                articleId = articleId,
                positionMs = positionMs.coerceAtLeast(0L),
                updatedAt = clock(),
            ).toEntity(),
        )
    }

    private suspend fun pruneFeed(feedId: Long) {
        articleDao.deleteExpired(feedId, RetentionPolicy.cutoffEpochMillis(clock()))
        articleDao.trimToLimit(feedId, RetentionPolicy.MAX_ARTICLES_PER_FEED)
    }

    private companion object {
        const val ROW_ID_REJECTED = -1L
    }
}
