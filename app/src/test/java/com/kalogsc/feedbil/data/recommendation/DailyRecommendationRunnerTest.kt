package com.kalogsc.feedbil.data.recommendation

import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyRecommendationRunnerTest {

    private val ready = DailyRecommendationResult.Ready(
        articleId = 42L,
        body = "Pode interessar pelo tema.",
        score = 0.9,
    )

    @Test
    fun `a disabled feature does not run`() = runBlocking {
        var runs = 0
        val runner = runner(enabled = { false }, run = { runs++; ready })

        assertNull(runner.runIfEnabled())
        assertEquals(0, runs)
    }

    @Test
    fun `missing notification permission does not run`() = runBlocking {
        var runs = 0
        val runner = runner(permission = { false }, run = { runs++; ready })

        assertNull(runner.runIfEnabled())
        assertEquals(0, runs)
    }

    @Test
    fun `an enabled feature runs and delivers the result`() = runBlocking {
        val delivered = mutableListOf<DailyRecommendationResult>()
        val runner = runner(deliver = { delivered.add(it); true })

        runner.runIfEnabled()?.join()

        assertEquals(listOf(ready), delivered)
    }

    @Test
    fun `a failed run is logged and does not deliver`() = runBlocking {
        val delivered = mutableListOf<DailyRecommendationResult>()
        val runner = runner(
            run = { error("offline") },
            deliver = { delivered.add(it); true },
        )

        runner.runIfEnabled()?.join()

        assertEquals(emptyList<DailyRecommendationResult>(), delivered)
    }

    private fun runner(
        enabled: () -> Boolean = { true },
        permission: () -> Boolean = { true },
        run: suspend () -> DailyRecommendationResult = { ready },
        deliver: suspend (DailyRecommendationResult) -> Boolean = { true },
    ) = DailyRecommendationRunner(
        isEnabled = enabled,
        hasNotificationPermission = permission,
        run = run,
        deliver = deliver,
        scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob()),
    )
}
