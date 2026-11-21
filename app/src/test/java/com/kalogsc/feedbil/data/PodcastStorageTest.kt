package com.kalogsc.feedbil.data

import android.content.Context
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.articleEntity
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.feedEntity
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.domain.model.Chapter
import com.kalogsc.feedbil.domain.model.ChapterSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.atomic.AtomicInteger

/** Storage behavior for chapters and playback positions (milestone 9a). */
@RunWith(RobolectricTestRunner::class)
class PodcastStorageTest {

    private var currentTime = 1_800_000_000_000L

    private lateinit var context: Context
    private lateinit var database: FeedbilDatabase
    private lateinit var repository: ArticleRepository

    @Before
    fun setUp() {
        context = testContext()
        database = createInMemoryDatabase(context)
        repository = ArticleRepository(database) { currentTime }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun storeArticle(): Long {
        val feedId = database.feedDao().insert(feedEntity())
        return database.articleDao().insertAll(
            listOf(articleEntity(feedId = feedId, link = "https://example.com/ep", publishedAt = 1_000L)),
        ).single()
    }

    @Test
    fun `chapters are returned in playback order and replaced on refresh`() = runBlocking {
        val articleId = storeArticle()
        val intro = Chapter(articleId = articleId, startMs = 0L, title = "Introdução", source = ChapterSource.PODLOVE)
        val finale = Chapter(articleId = articleId, startMs = 5_000L, title = "Finale", source = ChapterSource.PODLOVE)
        val middle = Chapter(articleId = articleId, startMs = 2_000L, title = "Middle", source = ChapterSource.PODLOVE)

        repository.replaceChapters(articleId, listOf(finale, intro, middle))

        assertEquals(
            listOf(intro, middle, finale),
            repository.getChapters(articleId).map { it.copy(id = Chapter.UNSAVED_ID) },
        )

        val replacement = Chapter(articleId = articleId, startMs = 1_000L, title = "Only", source = ChapterSource.DESCRIPTION)
        repository.replaceChapters(articleId, listOf(replacement))

        assertEquals(listOf(replacement), repository.getChapters(articleId).map { it.copy(id = 0L) })
    }

    @Test
    fun `playback position is upserted, timestamped and never negative`() = runBlocking {
        val articleId = storeArticle()

        assertNull(repository.getPlaybackPosition(articleId))
        repository.savePlaybackPosition(articleId, 42_000L)
        assertEquals(42_000L, repository.getPlaybackPosition(articleId)?.positionMs)

        currentTime += 1_000L
        repository.savePlaybackPosition(articleId, 99_000L)
        assertEquals(99_000L, repository.getPlaybackPosition(articleId)?.positionMs)
        assertEquals(currentTime, repository.getPlaybackPosition(articleId)?.updatedAt)

        repository.savePlaybackPosition(articleId, -5L)
        assertEquals(0L, repository.getPlaybackPosition(articleId)?.positionMs)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun `saving a position does not re-emit the observed article list`() = runBlocking {
        val articleId = storeArticle()
        repository.observeAllWithFeed().first()

        val emissions = AtomicInteger()
        val job = launch(UnconfinedTestDispatcher()) {
            repository.observeAllWithFeed().collect { emissions.incrementAndGet() }
        }

        // Room dispatches the collector's first value asynchronously, so wait
        // for it before measuring whether a write causes another emission.
        kotlinx.coroutines.delay(200)
        val before = emissions.get()
        assertEquals(1, before)

        repository.savePlaybackPosition(articleId, 10_000L)
        repository.replaceChapters(
            articleId,
            listOf(Chapter(articleId = articleId, startMs = 0L, title = "Intro", source = ChapterSource.PODLOVE)),
        )
        kotlinx.coroutines.delay(200)
        assertEquals(before, emissions.get())
        job.cancel()
    }

    @Test
    fun `deleting a feed cascades to chapters and positions`() = runBlocking {
        val feedId = database.feedDao().insert(feedEntity())
        val articleId = database.articleDao().insertAll(
            listOf(articleEntity(feedId = feedId, link = "https://example.com/ep", publishedAt = 1_000L)),
        ).single()

        repository.replaceChapters(
            articleId,
            listOf(Chapter(articleId = articleId, startMs = 0L, title = "Intro", source = ChapterSource.PODLOVE)),
        )
        repository.savePlaybackPosition(articleId, 10_000L)

        database.feedDao().deleteById(feedId)

        assertEquals(emptyList<Chapter>(), repository.getChapters(articleId))
        assertNull(repository.getPlaybackPosition(articleId))
    }
}
