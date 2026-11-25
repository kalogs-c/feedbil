package com.kalogsc.feedbil.ui.articles

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.ai.FakeModelManager
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.data.download.DownloadPreferenceStore
import com.kalogsc.feedbil.data.download.DownloadSpec
import com.kalogsc.feedbil.data.download.EpisodeDownloadStore
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.DownloadKind
import com.kalogsc.feedbil.domain.model.DownloadState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ArticleDownloadViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val downloads = FakeDownloads()
    private val preferences = FakePreferences()

    private fun viewModel() = ArticleDetailViewModel(
        loadArticle = { article },
        markRead = {},
        articleId = ARTICLE_ID,
        downloads = downloads,
        downloadPreferences = preferences,
    )

    @Test
    fun `first download shows a rationale before requesting permission`() {
        val viewModel = viewModel()

        viewModel.requestEpisodeDownload()

        assertTrue(viewModel.uiState.value.showDownloadRationale)
        assertTrue(downloads.enqueued.isEmpty())
    }

    @Test
    fun `allowing the rationale requests permission and enqueues after the result`() = runBlocking {
        val viewModel = viewModel()
        viewModel.requestEpisodeDownload()

        viewModel.onDownloadRationaleAllowed()
        assertTrue(preferences.shown)

        viewModel.onNotificationPermissionResult(granted = true)

        assertEquals(1, downloads.enqueued.size)
        assertEquals(DownloadKind.EPISODE, downloads.enqueued.single().kind)
        assertFalse(viewModel.uiState.value.showDownloadRationale)
    }

    @Test
    fun `denying notification permission still starts the download`() = runBlocking {
        val viewModel = viewModel()
        preferences.markNotificationRationaleShown()
        viewModel.requestEpisodeDownload()

        viewModel.onNotificationPermissionResult(granted = false)

        assertEquals(1, downloads.enqueued.size)
        assertTrue(viewModel.uiState.value.downloadPermissionDenied)
    }

    @Test
    fun `dismissing the rationale does not start a download`() {
        val viewModel = viewModel()
        viewModel.requestEpisodeDownload()

        viewModel.dismissDownloadRationale()

        assertFalse(viewModel.uiState.value.showDownloadRationale)
        assertTrue(downloads.enqueued.isEmpty())
    }

    @Test
    fun `a completed download becomes the playback location`() {
        val viewModel = viewModel()
        downloads.state.value = DownloadState.Completed("/data/user/0/feedbil/episode.bin")

        val location = viewModel.uiState.value.audioLocation

        assertTrue(location!!.startsWith("file:"))
        assertTrue(location.contains("episode.bin"))
    }

    @Test
    fun `without a download the streamed audio url is used`() {
        assertEquals(AUDIO_URL, viewModel().uiState.value.audioLocation)
    }

    @Test
    fun `cancelling before permission does not enqueue the model later`() {
        val viewModel = ArticleDetailViewModel(
            loadArticle = { article },
            markRead = {},
            articleId = ARTICLE_ID,
            modelManager = FakeModelManager(ModelState.NotDownloaded),
            downloads = downloads,
            downloadPreferences = preferences,
        )
        viewModel.downloadModel()

        viewModel.cancelModelDownload()
        viewModel.onDownloadRationaleAllowed()
        viewModel.onNotificationPermissionResult(granted = true)

        assertTrue(downloads.enqueued.isEmpty())
    }

    private class FakeDownloads : EpisodeDownloadStore {
        val state = MutableStateFlow<DownloadState>(DownloadState.NotDownloaded)
        val enqueued = mutableListOf<DownloadSpec>()
        val cancelled = mutableListOf<Long>()

        override fun observe(id: Long): Flow<DownloadState> = state
        override suspend fun enqueue(spec: DownloadSpec) {
            enqueued.add(spec)
        }
        override suspend fun cancel(id: Long) {
            cancelled.add(id)
        }
        override suspend fun removeCompleted(id: Long) {
            cancelled.add(id)
        }
        override suspend fun completedPath(id: Long): String? = null
    }

    private class FakePreferences : DownloadPreferenceStore {
        var shown = false
        override fun shouldShowNotificationRationale() = !shown
        override fun markNotificationRationaleShown() {
            shown = true
        }
    }

    private companion object {
        const val ARTICLE_ID = 7L
        const val AUDIO_URL = "https://example.com/episode.mp3"
        val article = Article(
            id = ARTICLE_ID,
            feedId = 1L,
            guid = null,
            link = "https://example.com/post",
            title = "Episódio",
            description = null,
            contentHtml = null,
            author = null,
            publishedAt = 1_000L,
            lastReadAt = null,
            audioUrl = AUDIO_URL,
            imageUrl = null,
        )
    }
}
