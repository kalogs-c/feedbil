package com.kalogsc.feedbil.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.kalogsc.feedbil.data.local.entity.ArticleEmbeddingEntity
import com.kalogsc.feedbil.data.local.entity.ArticleEntity
import com.kalogsc.feedbil.data.local.entity.ChapterEntity
import com.kalogsc.feedbil.data.local.entity.DownloadEntity
import com.kalogsc.feedbil.data.local.entity.FeedEntity
import com.kalogsc.feedbil.data.local.entity.FeedTagEntity
import com.kalogsc.feedbil.data.local.entity.PlaybackPositionEntity
import com.kalogsc.feedbil.data.local.entity.RecommendationEntity
import com.kalogsc.feedbil.data.local.entity.TagEntity

/**
 * Local-only database. There is intentionally no destructive fallback: a schema
 * change must ship a migration, and exported schemas live in `app/schemas`.
 */
@Database(
    entities = [
        FeedEntity::class,
        ArticleEntity::class,
        ChapterEntity::class,
        PlaybackPositionEntity::class,
        TagEntity::class,
        FeedTagEntity::class,
        DownloadEntity::class,
        RecommendationEntity::class,
        ArticleEmbeddingEntity::class,
    ],
    version = 11,
    exportSchema = true,
)
abstract class FeedbilDatabase : RoomDatabase() {
    abstract fun feedDao(): FeedDao

    abstract fun articleDao(): ArticleDao

    abstract fun chapterDao(): ChapterDao

    abstract fun playbackPositionDao(): PlaybackPositionDao

    abstract fun tagDao(): TagDao

    abstract fun downloadDao(): DownloadDao

    abstract fun recommendationDao(): RecommendationDao

    abstract fun articleEmbeddingDao(): ArticleEmbeddingDao
}
