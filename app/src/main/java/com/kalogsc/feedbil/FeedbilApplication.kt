package com.kalogsc.feedbil

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import com.kalogsc.feedbil.data.download.FeedbilWorkerFactory
import com.kalogsc.feedbil.domain.recommendation.DailySchedulePolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FeedbilApplication : Application(), Configuration.Provider {

    lateinit var container: AppContainer
        private set

    /** Lives as long as the process; nothing needs to cancel it. */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * WorkManager reads this during AndroidX Startup, before onCreate. The
     * factory therefore resolves the container lazily when a worker is made.
     */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(FeedbilWorkerFactory(this))
            .build()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this, applicationScope = applicationScope)
        // KEEP makes every launch idempotent: pending per-slot work is untouched.
        // Enqueuing touches WorkManager's database, so keep it off the main thread.
        applicationScope.launch {
            // Re-read after dispatch: the user may have switched the feature
            // off between onCreate and this coroutine actually running.
            if (!container.dailyRecommendationSettingsStore.isEnabled()) return@launch
            runCatching { container.dailyRecommendationScheduler.sync() }
                .onFailure { Log.w(TAG, "Daily schedule check failed", it) }
        }
        applicationScope.launch {
            runCatching {
                container.articleRepository.pruneAll()
                container.downloadRepository.pruneOrphanedFiles { id ->
                    container.articleRepository.getById(id) != null
                }
                container.downloadRepository.resumeInterrupted()
                // A pending selection older than the retry window can never be
                // delivered; drop it so its article can be considered again.
                container.recommendationRepository.deleteUndeliveredBefore(
                    container.clock() - DailySchedulePolicy.RETRY_WINDOW_MILLIS,
                )
            }.onFailure { Log.e(TAG, "Startup retention failed", it) }
        }
    }

    private companion object {
        const val TAG = "FeedbilApplication"
    }
}
