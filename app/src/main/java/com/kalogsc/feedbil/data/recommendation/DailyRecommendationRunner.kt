package com.kalogsc.feedbil.data.recommendation

import android.util.Log
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Temporary app-start trigger until Step 10 installs the 08:30 WorkManager
 * chain. It is idempotent within the day because the service owns the day state;
 * it does not post anything itself.
 */
class DailyRecommendationRunner(
    private val isEnabled: () -> Boolean,
    private val hasNotificationPermission: () -> Boolean,
    private val run: suspend () -> DailyRecommendationResult,
    private val deliver: suspend (DailyRecommendationResult) -> Boolean,
    private val scope: CoroutineScope,
) {
    fun runIfEnabled(): Job? {
        if (!isEnabled() || !hasNotificationPermission()) return null
        return scope.launch {
            runCatching { deliver(run()) }
                .onFailure { Log.w(TAG, "Daily recommendation failed", it) }
        }
    }

    private companion object {
        const val TAG = "DailyRecommendationRunner"
    }
}
