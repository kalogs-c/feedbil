package com.kalogsc.feedbil.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.kalogsc.feedbil.data.local.entity.ChapterEntity

@Dao
interface ChapterDao {

    @Query("SELECT * FROM chapters WHERE articleId = :articleId ORDER BY startMs ASC, id ASC")
    suspend fun getForArticle(articleId: Long): List<ChapterEntity>

    @Query(
        """
        SELECT chapters.* FROM chapters
        INNER JOIN articles ON articles.id = chapters.articleId
        WHERE articles.feedId = :feedId
        ORDER BY chapters.articleId ASC, chapters.startMs ASC, chapters.id ASC
        """,
    )
    suspend fun getForFeed(feedId: Long): List<ChapterEntity>

    @Query("DELETE FROM chapters WHERE articleId = :articleId")
    suspend fun deleteForArticle(articleId: Long)

    @Insert
    suspend fun insertAll(chapters: List<ChapterEntity>)
}
