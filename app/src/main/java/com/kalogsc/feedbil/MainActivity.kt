package com.kalogsc.feedbil

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kalogsc.feedbil.data.download.DownloadIntents
import com.kalogsc.feedbil.data.recommendation.DailyRecommendationIntents
import com.kalogsc.feedbil.ui.FeedbilNavHost
import com.kalogsc.feedbil.ui.theme.FeedbilTheme

class MainActivity : ComponentActivity() {

    private var openedArticleId by mutableStateOf<Long?>(null)
    private var openedFromDailyRecommendation by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openedArticleId = articleIdFrom(intent)
        openedFromDailyRecommendation = DailyRecommendationIntents.isFromDailyRecommendation(intent)

        val container = (application as FeedbilApplication).container

        setContent {
            FeedbilTheme {
                FeedbilNavHost(
                    container = container,
                    initialArticleId = openedArticleId,
                    openedFromDailyRecommendation = openedFromDailyRecommendation,
                    onInitialArticleHandled = {
                        openedArticleId = null
                        openedFromDailyRecommendation = false
                        DailyRecommendationIntents.clear(intent)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openedArticleId = articleIdFrom(intent)
        openedFromDailyRecommendation = DailyRecommendationIntents.isFromDailyRecommendation(intent)
    }

    private fun articleIdFrom(intent: Intent?): Long? =
        intent?.getLongExtra(DownloadIntents.EXTRA_ARTICLE_ID, -1L)?.takeIf { it > 0L }
}
