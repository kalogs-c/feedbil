package com.kalogsc.feedbil.data

import android.content.Context
import androidx.room.Room
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.articleEntity
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.entity.ChapterEntity
import com.kalogsc.feedbil.data.local.feedEntity
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.domain.ArticleIdentity
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.Chapter
import com.kalogsc.feedbil.domain.model.ChapterDraft
import com.kalogsc.feedbil.domain.model.ChapterSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.atomic.AtomicInteger

/** Storage behavior for chapters and playback positions (podcast Step 1, schema v4). */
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
        repository = ArticleRepository(
            database,
            clock = { currentTime },
            retentionSettings = FakeRetentionSettingsStore(),
        )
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
        val middle = Chapter(articleId = articleId, startMs = 2_000L, title = "Middle", source = ChapterSource.PODLOVE)
        val jsonChapter = Chapter(articleId = articleId, startMs = 3_000L, title = "Json", source = ChapterSource.PODCAST_INDEX)
        val finale = Chapter(articleId = articleId, startMs = 5_000L, title = "Finale", source = ChapterSource.PODLOVE)

        repository.replaceChapters(articleId, listOf(finale, jsonChapter, intro, middle))

        assertEquals(
            listOf(intro, middle, jsonChapter, finale),
            repository.getChapters(articleId).map { it.copy(id = Chapter.UNSAVED_ID) },
        )

        val replacement = Chapter(articleId = articleId, startMs = 1_000L, title = "Only", source = ChapterSource.DESCRIPTION)
        repository.replaceChapters(articleId, listOf(replacement))

        assertEquals(
            listOf(replacement),
            repository.getChapters(articleId).map { it.copy(id = Chapter.UNSAVED_ID) },
        )
    }

    @Test
    fun `an unrecognized stored source maps to UNKNOWN`() = runBlocking {
        val articleId = storeArticle()
        database.chapterDao().insertAll(
            listOf(
                ChapterEntity(
                    articleId = articleId,
                    startMs = 0L,
                    title = "From a future version",
                    source = "FUTURE_SOURCE",
                ),
            ),
        )

        assertEquals(ChapterSource.UNKNOWN, repository.getChapters(articleId).single().source)
    }

    @Test
    fun `replaceChapters rejects a chapter belonging to another article`() = runBlocking {
        val articleId = storeArticle()
        val foreign = Chapter(
            articleId = articleId + 1,
            startMs = 0L,
            title = "Foreign",
            source = ChapterSource.PODLOVE,
        )

        val result = runCatching { repository.replaceChapters(articleId, listOf(foreign)) }
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(emptyList<Chapter>(), repository.getChapters(articleId))
    }

    @Test
    fun `store refreshes chapters for existing articles and clears them when absent`() = runBlocking {
        val feedId = database.feedDao().insert(feedEntity())
        val article = Article(
            feedId = feedId,
            guid = null,
            link = "https://example.com/ep",
            title = "Ep",
            description = null,
            contentHtml = null,
            author = null,
            publishedAt = currentTime,
        )
        val first = ChapterDraft(0L, "Intro", ChapterSource.PODLOVE)
        val second = ChapterDraft(5_000L, "Added later", ChapterSource.PODCAST_INDEX)

        repository.store(feedId, listOf(article), mapOf(ArticleIdentity.of(article.guid, article.link)!! to listOf(first)))
        val articleId = database.articleDao().findRefreshStateByFeed(feedId).single().id
        assertEquals(listOf(first), repository.getChapters(articleId).map { it.toDraft() })

        repository.store(feedId, listOf(article), mapOf(ArticleIdentity.of(article.guid, article.link)!! to listOf(second)))
        assertEquals(listOf(second), repository.getChapters(articleId).map { it.toDraft() })

        repository.store(feedId, listOf(article), emptyMap())
        assertEquals(emptyList<Chapter>(), repository.getChapters(articleId))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `unchanged store does not re-emit articles or rewrite chapters`() =
        runRoomInvalidationTest { scopedDatabase, scopedRepository ->
            val feedId = scopedDatabase.feedDao().insert(feedEntity())
            val article = Article(
                feedId = feedId,
                guid = "guid-unchanged",
                link = "https://example.com/ep",
                title = "Ep",
                description = null,
                contentHtml = null,
                author = null,
                publishedAt = currentTime,
                audioUrl = "https://media.example.com/ep.mp3",
                imageUrl = "https://img.example.com/ep.jpg",
            )
            val identity = ArticleIdentity.of(article.guid, article.link)!!
            val drafts = listOf(ChapterDraft(0L, "Intro", ChapterSource.PODLOVE))
            scopedRepository.store(feedId, listOf(article), mapOf(identity to drafts))
            val articleId = scopedDatabase.articleDao().findRefreshStateByFeed(feedId).single().id
            val chapterIds = scopedDatabase.chapterDao().getForArticle(articleId).map { it.id }

            // Observe the DAO directly: repository-level distinctUntilChanged()
            // must not be able to hide an actual article-table invalidation.
            val emissions = AtomicInteger()
            val job = launch {
                scopedDatabase.articleDao().observeAllWithFeed().collect { emissions.incrementAndGet() }
            }
            advanceUntilIdle()
            assertEquals(1, emissions.get())

            val result = scopedRepository.storeTracking(
                feedId,
                listOf(article),
                mapOf(identity to drafts),
            )
            advanceUntilIdle()

            assertEquals(0, result.insertedCount)
            assertEquals(emptyList<Long>(), result.survivingNewIds)
            assertEquals(1, emissions.get())
            assertEquals(chapterIds, scopedDatabase.chapterDao().getForArticle(articleId).map { it.id })
            job.cancel()
            job.join()
        }

    @Test
    fun `store backfills the audio url for an existing article`() = runBlocking {
        val feedId = database.feedDao().insert(feedEntity())
        val article = Article(
            feedId = feedId,
            guid = "guid-audio",
            link = "https://example.com/ep",
            title = "Ep",
            description = null,
            contentHtml = null,
            author = null,
            publishedAt = currentTime,
        )
        repository.store(feedId, listOf(article))
        val articleId = database.articleDao().findRefreshStateByFeed(feedId).single().id
        assertNull(database.articleDao().findById(articleId)?.audioUrl)

        repository.store(feedId, listOf(article.copy(audioUrl = "https://media.example.com/ep.mp3")))
        assertEquals("https://media.example.com/ep.mp3", database.articleDao().findById(articleId)?.audioUrl)

        // A refresh without audio clears the previous value, like chapters do.
        repository.store(feedId, listOf(article))
        assertNull(database.articleDao().findById(articleId)?.audioUrl)
    }

    @Test
    fun `store resolves chapters by guid when the existing article link changed`() = runBlocking {
        val feedId = database.feedDao().insert(feedEntity())
        val original = Article(
            feedId = feedId,
            guid = "guid-1",
            link = "https://example.com/old",
            title = "Ep",
            description = null,
            contentHtml = null,
            author = null,
            publishedAt = currentTime,
        )
        repository.store(feedId, listOf(original))
        val articleId = database.articleDao().findRefreshStateByFeed(feedId).single().id

        val changedLink = original.copy(link = "https://example.com/new")
        val draft = ChapterDraft(5_000L, "Added later", ChapterSource.PODCAST_INDEX)
        repository.store(feedId, listOf(changedLink), mapOf(ArticleIdentity.of(changedLink.guid, changedLink.link)!! to listOf(draft)))

        assertEquals(1, database.articleDao().findRefreshStateByFeed(feedId).size)
        assertEquals(listOf(draft), repository.getChapters(articleId).map { it.toDraft() })
    }

    @Test
    fun `store refreshes chapters for a guid-only article`() = runBlocking {
        val feedId = database.feedDao().insert(feedEntity())
        val article = Article(
            feedId = feedId,
            guid = "guid-only",
            link = null,
            title = "Ep",
            description = null,
            contentHtml = null,
            author = null,
            publishedAt = currentTime,
        )
        val draft = ChapterDraft(5_000L, "Sem link", ChapterSource.DESCRIPTION)

        repository.store(feedId, listOf(article), mapOf(ArticleIdentity.of(article.guid, article.link)!! to listOf(draft)))
        val articleId = database.articleDao().findRefreshStateByFeed(feedId).single().id

        assertEquals(listOf(draft), repository.getChapters(articleId).map { it.toDraft() })
    }

    @Test
    fun `a link supplied by a later refresh does not overwrite a null link`() = runBlocking {
        val feedId = database.feedDao().insert(feedEntity())
        val article = Article(
            feedId = feedId,
            guid = "guid-only",
            link = null,
            title = "Ep",
            description = null,
            contentHtml = null,
            author = null,
            publishedAt = currentTime,
        )

        repository.store(feedId, listOf(article))
        val articleId = database.articleDao().findRefreshStateByFeed(feedId).single().id
        assertNull(database.articleDao().findById(articleId)?.link)

        repository.store(feedId, listOf(article.copy(link = "https://example.com/later")))

        assertEquals(1, database.articleDao().countByFeed(feedId))
        assertNull(database.articleDao().findById(articleId)?.link)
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

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `saving a position does not re-emit the observed article list`() =
        runRoomInvalidationTest { scopedDatabase, scopedRepository ->
            val feedId = scopedDatabase.feedDao().insert(feedEntity())
            val articleId = scopedDatabase.articleDao().insertAll(
                listOf(articleEntity(feedId = feedId, link = "https://example.com/ep", publishedAt = 1_000L)),
            ).single()

            val emissions = AtomicInteger()
            val job = launch {
                scopedDatabase.articleDao().observeAllWithFeed().collect { emissions.incrementAndGet() }
            }
            advanceUntilIdle()
            assertEquals(1, emissions.get())

            scopedRepository.savePlaybackPosition(articleId, 10_000L)
            scopedRepository.replaceChapters(
                articleId,
                listOf(Chapter(articleId = articleId, startMs = 0L, title = "Intro", source = ChapterSource.PODLOVE)),
            )
            advanceUntilIdle()
            assertEquals(1, emissions.get())

            job.cancel()
            job.join()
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

    /** Pins Room's executors to the test scheduler so no-emission checks are deterministic. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun runRoomInvalidationTest(
        block: suspend TestScope.(FeedbilDatabase, ArticleRepository) -> Unit,
    ) = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val scopedDatabase = Room.inMemoryDatabaseBuilder(testContext(), FeedbilDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(dispatcher.asExecutor())
            .setTransactionExecutor(dispatcher.asExecutor())
            .build()
        val scopedRepository = ArticleRepository(
            scopedDatabase,
            clock = { currentTime },
            retentionSettings = FakeRetentionSettingsStore(),
        )
        try {
            block(scopedDatabase, scopedRepository)
        } finally {
            scopedDatabase.close()
        }
    }

    private fun Chapter.toDraft(): ChapterDraft = ChapterDraft(startMs, title, source)
}
