package com.kalogsc.feedbil.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * A global tag. The case-insensitive name index makes "Tech" and "tech" the
 * same label; [color] is a `#RRGGBB` value from the fixed palette.
 */
@Entity(
    tableName = "tags",
    indices = [Index(value = ["name"], unique = true)],
)
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val color: String,
)

/** Assignment of a tag to a feed. Both sides cascade so no link is orphaned. */
@Entity(
    tableName = "feed_tags",
    primaryKeys = ["feedId", "tagId"],
    foreignKeys = [
        ForeignKey(
            entity = FeedEntity::class,
            parentColumns = ["id"],
            childColumns = ["feedId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tagId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["tagId"])],
)
data class FeedTagEntity(
    val feedId: Long,
    val tagId: Long,
)

@Entity(
    tableName = "feeds",
    indices = [Index(value = ["url"], unique = true)],
)
data class FeedEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val url: String,
    val addedAt: Long,
    val lastFetchedAt: Long? = null,
)

/**
 * Stored article. Duplicate detection is enforced per feed by the unique
 * `(feedId, guid)` and `(feedId, link)` indexes. An entry is identified by its
 * guid, or by its link when the feed omits the guid. SQLite treats `NULL` values
 * as distinct in unique indexes, so linkless articles with distinct guids can
 * coexist within the same feed.
 */
@Entity(
    tableName = "articles",
    foreignKeys = [
        ForeignKey(
            entity = FeedEntity::class,
            parentColumns = ["id"],
            childColumns = ["feedId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["feedId", "link"], unique = true),
        Index(value = ["feedId", "guid"], unique = true),
        Index(value = ["feedId", "publishedAt"]),
    ],
)
data class ArticleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val feedId: Long,
    val guid: String?,
    val link: String?,
    val title: String?,
    val description: String?,
    val contentHtml: String?,
    val author: String?,
    val publishedAt: Long,
    val lastReadAt: Long?,
    /** AI-generated summary cache; never supplied by the feed. */
    val summary: String? = null,
    /** Validated audio enclosure URL; null for text-only entries. */
    val audioUrl: String? = null,
    /** Validated feed-provided image URL; null when the entry has no image. */
    val imageUrl: String? = null,
)

/** A chapter marker belonging to one article; removed with that article. */
@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["articleId", "startMs"])],
)
data class ChapterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val articleId: Long,
    val startMs: Long,
    val title: String,
    /** Name of a ChapterSource value; unrecognized names map to UNKNOWN. */
    val source: String,
)

/**
 * Playback offset for one article. Its own table keeps frequent writes from
 * invalidating the observed article list; the cascade keeps it in step with
 * retention and feed deletion.
 */
@Entity(
    tableName = "playback_positions",
    foreignKeys = [
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlaybackPositionEntity(
    @PrimaryKey val articleId: Long,
    val positionMs: Long,
    val updatedAt: Long,
)

/**
 * One daily recommendation attempt. The unique article id prevents repeats and
 * the cascade keeps history aligned with retention and feed deletion.
 */
@Entity(
    tableName = "recommendations",
    foreignKeys = [
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RecommendationEntity(
    @PrimaryKey val articleId: Long,
    val selectedAt: Long,
    val deliveredAt: Long? = null,
    val openedAt: Long? = null,
    val explanation: String? = null,
    val score: Double? = null,
    val skipReason: String? = null,
)

/** Reusable semantic vector for one article; removed with that article. */
@Entity(
    tableName = "article_embeddings",
    foreignKeys = [
        ForeignKey(
            entity = ArticleEntity::class,
            parentColumns = ["id"],
            childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ArticleEmbeddingEntity(
    @PrimaryKey val articleId: Long,
    val modelId: String,
    val dimension: Int,
    val vector: ByteArray,
    val createdAt: Long,
)

/**
 * Read model for the combined article list: the article, its feed name, and
 * the tags attached to that feed. The relation is re-queried when either
 * `tags` or `feed_tags` changes, so the filter stays in step with edits.
 */
data class ArticleWithFeedEntity(
    @Embedded val article: ArticleEntity,
    val feedName: String,
    @Relation(
        parentColumn = "feedId",
        entityColumn = "id",
        associateBy = Junction(
            value = FeedTagEntity::class,
            parentColumn = "feedId",
            entityColumn = "tagId",
        ),
    )
    val tags: List<TagEntity> = emptyList(),
)
