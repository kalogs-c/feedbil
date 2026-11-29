package com.kalogsc.feedbil.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.kalogsc.feedbil.data.local.entity.ArticleEmbeddingEntity

@Dao
interface ArticleEmbeddingDao {

    @Query("SELECT * FROM article_embeddings")
    suspend fun all(): List<ArticleEmbeddingEntity>

    /** Only rows made by the current model and dimension are usable. */
    @Query(
        "SELECT * FROM article_embeddings WHERE modelId = :modelId AND dimension = :dimension",
    )
    suspend fun valid(modelId: String, dimension: Int): List<ArticleEmbeddingEntity>

    @Query("DELETE FROM article_embeddings WHERE modelId != :modelId OR dimension != :dimension")
    suspend fun deleteStale(modelId: String, dimension: Int)

    @Query("SELECT * FROM article_embeddings WHERE articleId = :articleId")
    suspend fun get(articleId: Long): ArticleEmbeddingEntity?

    @Upsert
    suspend fun upsert(embedding: ArticleEmbeddingEntity)
}
