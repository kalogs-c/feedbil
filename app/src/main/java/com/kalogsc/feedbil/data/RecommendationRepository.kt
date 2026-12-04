package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.entity.toDomain
import com.kalogsc.feedbil.data.local.entity.toEntity
import com.kalogsc.feedbil.domain.model.Recommendation

/**
 * Stores daily recommendation attempts. One row per article id: recording the
 * same article twice leaves the first attempt untouched, so a retry cannot
 * reset delivery/open state. Article repositories keep ownership of feed data.
 */
class RecommendationRepository(
    database: FeedbilDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dao = database.recommendationDao()

    suspend fun record(recommendation: Recommendation) {
        dao.insert(recommendation.toEntity())
    }

    suspend fun get(articleId: Long): Recommendation? = dao.get(articleId)?.toDomain()

    suspend fun all(): List<Recommendation> = dao.all().map { it.toDomain() }

    suspend fun pending(): Recommendation? = dao.pending()?.toDomain()

    /** A missing row is a no-op: the article may have been pruned meanwhile. */
    suspend fun markDelivered(articleId: Long) {
        dao.markDelivered(articleId, clock())
    }

    suspend fun markOpened(articleId: Long) {
        dao.markOpened(articleId, clock())
    }

    /** Drops undelivered selections from earlier local days; returns the count. */
    suspend fun deleteUndeliveredBefore(before: Long): Int =
        dao.deleteUndeliveredBefore(before)

    /** Retires a pending row whose article was read or deleted. */
    suspend fun delete(articleId: Long) {
        dao.delete(articleId)
    }

    /** Called when a post was refused, so a same-day retry can try again. */
    suspend fun clearDelivery(articleId: Long) {
        dao.clearDelivery(articleId)
    }
}
