package com.kalogsc.feedbil.domain.recommendation

/**
 * Progress of the daily run for one local calendar date. [RETRYABLE] means an
 * earlier attempt produced no recommendation and may be retried before the
 * cut-off; [CLOSED] means no further attempt is allowed that day; [DONE] means a
 * selection is already persisted and must not be ranked again.
 */
enum class DailyRunState {
    NONE,
    RETRYABLE,
    DONE,
    CLOSED,
}

/** Small persistence seam; the orchestrator never touches SharedPreferences. */
interface DailyRecommendationDayStore {
    fun stateFor(localDate: String): DailyRunState
    fun mark(localDate: String, state: DailyRunState)
}
