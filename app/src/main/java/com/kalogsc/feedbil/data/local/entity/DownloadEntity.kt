package com.kalogsc.feedbil.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One background transfer. Episode rows use their article id as the primary
 * key; model rows use fixed negative ids ([DownloadEntity.MODEL_ID] for
 * summaries, [DownloadEntity.EMBEDDING_MODEL_ID] for embeddings). Keeping the
 * key deterministic prevents duplicate downloads without a partial unique index.
 */
@Entity(
    tableName = "downloads",
    foreignKeys = [
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["articleId"])],
)
data class DownloadEntity(
    @PrimaryKey val id: Long,
    val kind: String,
    val articleId: Long?,
    val url: String,
    val title: String,
    val relativePath: String,
    val expectedBytes: Long?,
    val status: String,
    val bytes: Long = 0L,
    val total: Long? = null,
    val failure: String? = null,
    val failureDetail: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
) {
    companion object {
        const val MODEL_ID = -1L
        const val EMBEDDING_MODEL_ID = -2L
    }
}
