package com.kalogsc.feedbil.data.local.entity

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleEmbedding
import com.kalogsc.feedbil.domain.model.ArticleListItem
import com.kalogsc.feedbil.domain.model.Chapter
import com.kalogsc.feedbil.domain.model.ChapterDraft
import com.kalogsc.feedbil.domain.model.ChapterSource
import com.kalogsc.feedbil.domain.model.VectorCodec
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.domain.model.PlaybackPosition
import com.kalogsc.feedbil.domain.model.Recommendation
import com.kalogsc.feedbil.domain.model.Tag

fun FeedEntity.toDomain(): Feed = Feed(
    id = id,
    name = name,
    url = url,
    addedAt = addedAt,
    lastFetchedAt = lastFetchedAt,
)

fun Feed.toEntity(): FeedEntity = FeedEntity(
    id = id,
    name = name,
    url = url,
    addedAt = addedAt,
    lastFetchedAt = lastFetchedAt,
)

fun TagEntity.toDomain(): Tag = Tag(
    id = id,
    name = name,
    colorHex = color,
)

fun ArticleEntity.toDomain(): Article = Article(
    id = id,
    feedId = feedId,
    guid = guid,
    link = link,
    title = title,
    description = description,
    contentHtml = contentHtml,
    author = author,
    publishedAt = publishedAt,
    lastReadAt = lastReadAt,
    audioUrl = audioUrl,
    imageUrl = imageUrl,
)

fun Article.toEntity(): ArticleEntity = ArticleEntity(
    id = id,
    feedId = feedId,
    guid = guid,
    link = link,
    title = title,
    description = description,
    contentHtml = contentHtml,
    author = author,
    publishedAt = publishedAt,
    lastReadAt = lastReadAt,
    audioUrl = audioUrl,
    imageUrl = imageUrl,
)

fun ArticleWithFeedEntity.toDomain(): ArticleListItem = ArticleListItem(
    article = article.toDomain(),
    feedName = feedName,
    tags = tags.map { it.toDomain() },
)

fun ChapterEntity.toDomain(): Chapter = Chapter(
    id = id,
    articleId = articleId,
    startMs = startMs,
    title = title,
    source = ChapterSource.entries.find { it.name == source } ?: ChapterSource.UNKNOWN,
)

fun Chapter.toEntity(): ChapterEntity = ChapterEntity(
    id = id,
    articleId = articleId,
    startMs = startMs,
    title = title,
    source = source.name,
)

fun ChapterDraft.toEntity(articleId: Long): ChapterEntity = ChapterEntity(
    articleId = articleId,
    startMs = startMs,
    title = title,
    source = source.name,
)

fun PlaybackPositionEntity.toDomain(): PlaybackPosition = PlaybackPosition(
    articleId = articleId,
    positionMs = positionMs,
    updatedAt = updatedAt,
)

fun PlaybackPosition.toEntity(): PlaybackPositionEntity = PlaybackPositionEntity(
    articleId = articleId,
    positionMs = positionMs,
    updatedAt = updatedAt,
)

fun RecommendationEntity.toDomain(): Recommendation = Recommendation(
    articleId = articleId,
    selectedAt = selectedAt,
    deliveredAt = deliveredAt,
    openedAt = openedAt,
    explanation = explanation,
    score = score,
    skipReason = skipReason,
)

fun Recommendation.toEntity(): RecommendationEntity = RecommendationEntity(
    articleId = articleId,
    selectedAt = selectedAt,
    deliveredAt = deliveredAt,
    openedAt = openedAt,
    explanation = explanation,
    score = score,
    skipReason = skipReason,
)

/** Null when the stored BLOB is malformed, so the cache can treat it as missing. */
fun ArticleEmbeddingEntity.toDomain(): ArticleEmbedding? =
    VectorCodec.decode(vector, dimension)?.let { decoded ->
        ArticleEmbedding(
            articleId = articleId,
            modelId = modelId,
            dimension = dimension,
            vector = decoded,
            createdAt = createdAt,
        )
    }

fun ArticleEmbedding.toEntity(): ArticleEmbeddingEntity = ArticleEmbeddingEntity(
    articleId = articleId,
    modelId = modelId,
    dimension = dimension,
    vector = VectorCodec.encode(vector),
    createdAt = createdAt,
)
