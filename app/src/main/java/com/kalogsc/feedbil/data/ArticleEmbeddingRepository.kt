package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.entity.toDomain
import com.kalogsc.feedbil.data.local.entity.toEntity
import com.kalogsc.feedbil.domain.model.ArticleEmbedding

/** Stores reusable article vectors; malformed BLOBs are treated as missing. */
class ArticleEmbeddingRepository(
    database: FeedbilDatabase,
) {
    private val dao = database.articleEmbeddingDao()

    suspend fun all(): List<ArticleEmbedding> = dao.all().mapNotNull { it.toDomain() }

    /** Callers that consume vectors must use this, never [all]. */
    suspend fun valid(modelId: String, dimension: Int): List<ArticleEmbedding> =
        dao.valid(modelId, dimension).mapNotNull { it.toDomain() }

    /** Removes vectors from a different model or dimension in one pass. */
    suspend fun deleteStale(modelId: String, dimension: Int) {
        dao.deleteStale(modelId, dimension)
    }

    suspend fun get(articleId: Long): ArticleEmbedding? = dao.get(articleId)?.toDomain()

    suspend fun save(embedding: ArticleEmbedding) {
        dao.upsert(embedding.toEntity())
    }
}
