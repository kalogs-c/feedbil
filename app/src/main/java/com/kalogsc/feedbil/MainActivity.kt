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
import com.kalogsc.feedbil.ui.FeedbilNavHost
import com.kalogsc.feedbil.ui.theme.FeedbilTheme

class MainActivity : ComponentActivity() {

    private var openedArticleId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openedArticleId = articleIdFrom(intent)

        val container = (application as FeedbilApplication).container

        setContent {
            FeedbilTheme {
                FeedbilNavHost(
                    container = container,
                    initialArticleId = openedArticleId,
                    onInitialArticleHandled = {
                        openedArticleId = null
                        intent.removeExtra(DownloadIntents.EXTRA_ARTICLE_ID)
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
    }

    private fun articleIdFrom(intent: Intent?): Long? =
        intent?.getLongExtra(DownloadIntents.EXTRA_ARTICLE_ID, -1L)?.takeIf { it > 0L }
}
