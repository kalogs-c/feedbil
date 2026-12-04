package com.kalogsc.feedbil.data

import android.util.Log
import com.kalogsc.feedbil.ai.ArticleSummarizer
import com.kalogsc.feedbil.ai.EmbeddingCacheResult
import com.kalogsc.feedbil.ai.ExplanationResult
import com.kalogsc.feedbil.ai.ExplanationSkipReason
import com.kalogsc.feedbil.ai.RecommendationExplanation
import com.kalogsc.feedbil.ai.RecommendationPromptBuilder
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleEmbedding
import com.kalogsc.feedbil.domain.model.PlaybackPosition
import com.kalogsc.feedbil.domain.model.Recommendation
import com.kalogsc.feedbil.domain.recommendation.ArticleVectorProvider
import com.kalogsc.feedbil.domain.recommendation.DailyFailureReason
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationResult
import com.kalogsc.feedbil.domain.recommendation.DailySchedulePolicy
import com.kalogsc.feedbil.domain.recommendation.DailySkipReason
import com.kalogsc.feedbil.domain.recommendation.InterestProfileBuilder
import com.kalogsc.feedbil.domain.recommendation.RankingResult
import com.kalogsc.feedbil.domain.recommendation.RecentInteractions
import com.kalogsc.feedbil.domain.recommendation.RecommendationRanker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * One UI-independent run for one schedule occurrence. The service never posts
 * notifications and has no WorkManager dependency: it only produces a typed
 * result and, on success, a persisted pending recommendation that the delivery
 * step can recover.
 *
 * Progress is derived from the recommendation rows inside the slot window
 * `[slotTarget, slotEnd)`, not from a separate day store. A pending selection
 * whose article was read or deleted is retired so it cannot block this or a
 * later slot. Everything is serialized by [mutex], so overlapping slot workers
 * cannot double-run or recommend the same article twice.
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
    private val delete: suspend (Long) -> Unit,
    private val ensureEmbeddings: suspend () -> EmbeddingCacheResult,
    private val summarizer: ArticleSummarizer,
    private val hasSummaryModel: () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
    private val refreshTimeoutMillis: Long = 30_000L,
) {
    private val mutex = Mutex()

    init {
        require(refreshTimeoutMillis > 0L) { "refreshTimeoutMillis must be positive" }
    }

    suspend fun run(
        slotTargetEpochMillis: Long,
        slotEndEpochMillis: Long,
    ): DailyRecommendationResult {
        // Capture before waiting on the mutex: a slow earlier slot must not
        // push this attempt's timestamp outside its own window.
        val attemptStart = clock()
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                runOnce(slotTargetEpochMillis, slotEndEpochMillis, attemptStart)
            }
        }
    }

    private suspend fun runOnce(
        slotTargetEpochMillis: Long,
        slotEndEpochMillis: Long,
        now: Long,
    ): DailyRecommendationResult {
        require(slotEndEpochMillis > slotTargetEpochMillis) {
            "slotEndEpochMillis must be after the slot target"
        }
        val existing = recommendations().toMutableList()

        // A slot that exhausted its retries leaves an undeliverable row behind
        // in a long-lived process. Retire it before ranking so its article can
        // be recommended again.
        val staleCutoff = now - DailySchedulePolicy.RETRY_WINDOW_MILLIS
        val stalePending = existing.filter { row ->
            row.deliveredAt == null &&
                row.openedAt == null &&
                !row.explanation.isNullOrBlank() &&
                row.selectedAt < staleCutoff
        }
        stalePending.forEach { row ->
            delete(row.articleId)
            existing.remove(row)
        }

        // A process may die after the selection was marked but before the
        // notification was posted. Returning the same row is idempotent.
        val pending = existing.firstOrNull { row ->
            row.deliveredAt == null &&
                row.openedAt == null &&
                row.selectedAt >= slotTargetEpochMillis &&
                row.selectedAt < slotEndEpochMillis &&
                row.selectedAt <= now &&
                !row.explanation.isNullOrBlank()
        }
        if (pending != null) {
            val selected = article(pending.articleId)
            if (selected != null && !selected.isRead) {
                return DailyRecommendationResult.Ready(
                    articleId = pending.articleId,
                    body = pending.explanation.orEmpty(),
                    score = pending.score ?: 0.0,
                )
            }
            // The article was read or deleted after selection. Retire the row
            // so it cannot block a fresh recommendation for this slot.
            delete(pending.articleId)
            existing.remove(pending)
        }

        val alreadyProcessed = existing.any { row ->
            (row.deliveredAt != null || row.openedAt != null) &&
                row.selectedAt >= slotTargetEpochMillis &&
                row.selectedAt < slotEndEpochMillis &&
                row.selectedAt <= now
        }
        if (alreadyProcessed) {
            return DailyRecommendationResult.Skipped(
                DailySkipReason.ALREADY_PROCESSED_FOR_SLOT,
            )
        }

        refreshBestEffort()

        if (ensureEmbeddings() is EmbeddingCacheResult.Failed) {
            return DailyRecommendationResult.Failed(DailyFailureReason.EMBEDDING_FAILED)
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
                return DailyRecommendationResult.Skipped(DailySkipReason.from(ranking.reason))
            is RankingResult.Selected -> ranking
        }

        val selectedArticle = article(selected.articleId)
            ?: return DailyRecommendationResult.Skipped(DailySkipReason.ARTICLE_UNAVAILABLE)
        if (selectedArticle.isRead) {
            return DailyRecommendationResult.Skipped(DailySkipReason.ARTICLE_ALREADY_READ)
        }

        // D10: a typed skip, never a silent large download or an aggressive
        // retry for an absent summary model.
        if (!hasSummaryModel()) {
            return DailyRecommendationResult.Skipped(DailySkipReason.SUMMARY_MODEL_UNAVAILABLE)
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
        ) ?: return DailyRecommendationResult.Skipped(DailySkipReason.NO_PROMPT_CONTENT)

        val explanationResult = summarizer.summarize(prompt).lastOrNull()
            ?.let(RecommendationExplanation::from)
            ?: return DailyRecommendationResult.Skipped(DailySkipReason.NO_EXPLANATION)
        val explanation = when (explanationResult) {
            is ExplanationResult.Ready -> explanationResult
            is ExplanationResult.Skipped -> return mapExplanation(explanationResult.reason)
        }

        // Persist before returning Ready so a process death before delivery is
        // recoverable from the pending row, not a fresh ranking. The timestamp
        // is the start of this attempt, which stays inside the slot window even
        // when a long run finishes after the next slot begins.
        record(
            Recommendation(
                articleId = selectedArticle.id,
                selectedAt = now,
                explanation = explanation.text,
                score = selected.total,
            ),
        )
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

    private companion object {
        const val TAG = "DailyRecommendationService"
    }
}
