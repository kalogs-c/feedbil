package com.kalogsc.feedbil.data

import android.util.Log
import com.kalogsc.feedbil.ai.ArticleSummarizer
import com.kalogsc.feedbil.ai.EmbeddingCacheResult
import com.kalogsc.feedbil.ai.ExplanationResult
import com.kalogsc.feedbil.ai.ExplanationSkipReason
import com.kalogsc.feedbil.ai.RecommendationExplanation
import com.kalogsc.feedbil.ai.RecommendationPromptBuilder
import com.kalogsc.feedbil.ai.SummaryResult
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleEmbedding
import com.kalogsc.feedbil.domain.model.PlaybackPosition
import com.kalogsc.feedbil.domain.model.Recommendation
import com.kalogsc.feedbil.domain.recommendation.ArticleVectorProvider
import com.kalogsc.feedbil.domain.recommendation.DailyFailureReason
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationDayStore
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationResult
import com.kalogsc.feedbil.domain.recommendation.DailyRunState
import com.kalogsc.feedbil.domain.recommendation.DailySkipReason
import com.kalogsc.feedbil.domain.recommendation.InterestProfileBuilder
import com.kalogsc.feedbil.domain.recommendation.RankingResult
import com.kalogsc.feedbil.domain.recommendation.RecentInteractions
import com.kalogsc.feedbil.domain.recommendation.RecommendationRanker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * One UI-independent daily run. The service never posts notifications and has
 * no WorkManager dependency: it only produces a typed result and, on success, a
 * persisted pending recommendation that the delivery step can recover.
 *
 * Failures before the cut-off hour leave the day retryable; after it the day is
 * closed. A successful selection always closes the day so it is never ranked
 * twice. Everything is serialized by [mutex], so overlapping triggers from the
 * worker and the UI cannot double-run a day.
 */
class DailyRecommendationService(
    private val refresh: suspend () -> Unit,
    private val articles: suspend () -> List<Article>,
    private val article: suspend (Long) -> Article?,
    private val vectors: suspend () -> List<ArticleEmbedding>,
    private val recommendations: suspend () -> List<Recommendation>,
    private val playbackPositions: suspend () -> List<PlaybackPosition>,
    private val feedNames: suspend () -> Map<Long, String>,
    private val record: suspend (Recommendation) -> Unit,
    private val ensureEmbeddings: suspend () -> EmbeddingCacheResult,
    private val summarizer: ArticleSummarizer,
    private val hasSummaryModel: () -> Boolean,
    private val dayStore: DailyRecommendationDayStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val refreshTimeoutMillis: Long = 30_000L,
    private val retryCutoffHour: Int = 11,
) {
    private val mutex = Mutex()

    init {
        require(refreshTimeoutMillis > 0L) { "refreshTimeoutMillis must be positive" }
        require(retryCutoffHour in 1..23) { "retryCutoffHour must be between 1 and 23" }
    }

    suspend fun run(): DailyRecommendationResult = mutex.withLock {
        withContext(Dispatchers.IO) { runOnce() }
    }

    private suspend fun runOnce(): DailyRecommendationResult {
        val now = clock()
        val localDate = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        val dateKey = localDate.toString()

        // Pending recovery comes before every short-circuit, including DONE:
        // a process may die after the selection was marked but before the
        // notification was posted. Returning it again is idempotent because no
        // new ranking or record happens here.
        val existing = recommendations()
        val pending = existing.firstOrNull {
            it.deliveredAt == null && it.openedAt == null &&
                !it.explanation.isNullOrBlank() && isSameDay(it.selectedAt, localDate)
        }
        if (pending != null) {
            val body = pending.explanation
            if (!body.isNullOrBlank()) {
                dayStore.mark(dateKey, DailyRunState.DONE)
                return DailyRecommendationResult.Ready(
                    articleId = pending.articleId,
                    body = body,
                    score = pending.score ?: 0.0,
                )
            }
        }

        when (dayStore.stateFor(dateKey)) {
            DailyRunState.DONE -> return DailyRecommendationResult.Skipped(
                DailySkipReason.ALREADY_PROCESSED_TODAY,
            )
            DailyRunState.CLOSED -> return DailyRecommendationResult.Skipped(
                DailySkipReason.DAY_WINDOW_CLOSED,
            )
            DailyRunState.NONE, DailyRunState.RETRYABLE -> Unit
        }

        if (!canRetry(now)) {
            dayStore.mark(dateKey, DailyRunState.CLOSED)
            return DailyRecommendationResult.Skipped(DailySkipReason.DAY_WINDOW_CLOSED)
        }

        refreshBestEffort()

        when (ensureEmbeddings()) {
            is EmbeddingCacheResult.Failed ->
                return finish(dateKey, now, DailyRecommendationResult.Failed(
                    DailyFailureReason.EMBEDDING_FAILED,
                ))
            else -> Unit
        }

        val allArticles = articles()
        val articlesById = allArticles.associateBy { it.id }
        val vectorMap = vectors().associate { it.articleId to it.vector }
        val interactions = RecentInteractions.collect(
            articles = allArticles,
            recommendations = existing,
            playbackPositions = playbackPositions(),
        )
        val ranking = RecommendationRanker.rank(
            nowEpochMillis = now,
            candidates = DailyRecommendationInputBuilder.candidates(allArticles, vectorMap),
            profileResult = InterestProfileBuilder.build(
                nowEpochMillis = now,
                interactions = interactions,
                vectors = ArticleVectorProvider { vectorMap[it] },
            ),
            // One row per article for the whole retained history (D4).
            recentlyRecommendedIds = existing.map { it.articleId }.toSet(),
        )
        val selected = when (ranking) {
            is RankingResult.Skipped ->
                return finish(dateKey, now, DailyRecommendationResult.Skipped(
                    DailySkipReason.from(ranking.reason),
                ))
            is RankingResult.Selected -> ranking
        }

        val selectedArticle = article(selected.articleId)
            ?: return finish(dateKey, now, DailyRecommendationResult.Skipped(
                DailySkipReason.ARTICLE_UNAVAILABLE,
            ))
        if (selectedArticle.isRead) {
            return finish(dateKey, now, DailyRecommendationResult.Skipped(
                DailySkipReason.ARTICLE_ALREADY_READ,
            ))
        }

        // D10: a typed skip, never a silent large download or an aggressive
        // retry for an absent summary model.
        if (!hasSummaryModel()) {
            return finish(dateKey, now, DailyRecommendationResult.Skipped(
                DailySkipReason.SUMMARY_MODEL_UNAVAILABLE,
            ))
        }

        val prompt = RecommendationPromptBuilder.build(
            title = selectedArticle.title,
            excerpt = DailyRecommendationInputBuilder.excerpt(selectedArticle),
            interests = RecentInteractions.interestLabels(
                nowEpochMillis = now,
                interactions = interactions,
                articlesById = articlesById,
                feedNames = feedNames(),
                limit = RecommendationPromptBuilder.MAX_INTEREST_ITEMS,
            ),
        ) ?: return finish(dateKey, now, DailyRecommendationResult.Skipped(
            DailySkipReason.NO_PROMPT_CONTENT,
        ))

        var mapped: ExplanationResult? = null
        summarizer.summarize(prompt).collect { result ->
            if (result !is SummaryResult.InProgress) {
                mapped = RecommendationExplanation.from(result)
            }
        }
        val explanation = when (val result = mapped) {
            is ExplanationResult.Ready -> result
            is ExplanationResult.Skipped ->
                return finish(dateKey, now, mapExplanation(result.reason))
            null -> return finish(dateKey, now, DailyRecommendationResult.Skipped(
                DailySkipReason.NO_EXPLANATION,
            ))
        }

        // Persist before returning Ready so a process death before delivery is
        // recoverable from the pending row, not a fresh ranking.
        record(
            Recommendation(
                articleId = selectedArticle.id,
                selectedAt = now,
                explanation = explanation.text,
                score = selected.total,
            ),
        )
        dayStore.mark(dateKey, DailyRunState.DONE)
        return DailyRecommendationResult.Ready(
            articleId = selectedArticle.id,
            body = explanation.text,
            score = selected.total,
        )
    }

    private suspend fun refreshBestEffort() {
        try {
            withTimeout(refreshTimeoutMillis) { refresh() }
        } catch (timeout: TimeoutCancellationException) {
            // D5: a slow refresh must not prevent ranking stored articles.
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            // Offline and partial feed failures are not daily-run failures, but
            // a genuine refresh bug must still be diagnosable.
            Log.w(TAG, "Best-effort daily refresh failed", error)
        }
    }

    private fun finish(
        dateKey: String,
        now: Long,
        result: DailyRecommendationResult,
    ): DailyRecommendationResult {
        // Only Ready may close the day as DONE, and that path marks it directly
        // after persisting the selection instead of going through here.
        require(result !is DailyRecommendationResult.Ready)
        dayStore.mark(
            dateKey,
            if (canRetry(now)) DailyRunState.RETRYABLE else DailyRunState.CLOSED,
        )
        return result
    }

    private fun mapExplanation(reason: ExplanationSkipReason): DailyRecommendationResult =
        when (reason) {
            ExplanationSkipReason.MODEL_UNAVAILABLE ->
                DailyRecommendationResult.Skipped(DailySkipReason.SUMMARY_MODEL_UNAVAILABLE)
            ExplanationSkipReason.INFERENCE_FAILED ->
                DailyRecommendationResult.Failed(DailyFailureReason.INFERENCE_FAILED)
            ExplanationSkipReason.NO_CONTENT,
            ExplanationSkipReason.EMPTY_OUTPUT,
            ExplanationSkipReason.OVERLONG_OUTPUT,
            -> DailyRecommendationResult.Skipped(DailySkipReason.NO_EXPLANATION)
        }

    private fun canRetry(now: Long): Boolean =
        Instant.ofEpochMilli(now).atZone(zoneId).hour < retryCutoffHour

    private fun isSameDay(epochMillis: Long, date: LocalDate): Boolean =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate() == date

    private companion object {
        const val TAG = "DailyRecommendationService"
    }
}
