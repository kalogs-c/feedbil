package com.kalogsc.feedbil.data.download

import com.kalogsc.feedbil.ai.ModelSpec
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.entity.DownloadEntity
import com.kalogsc.feedbil.domain.model.DownloadKind
import com.kalogsc.feedbil.domain.model.DownloadState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
class DownloadRepositoryTest {

    private lateinit var directory: File
    private lateinit var repository: DownloadRepository
    private lateinit var scheduler: FakeScheduler

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("feedbil-repo-test").toFile()
        scheduler = FakeScheduler()
        val database = createInMemoryDatabase(org.robolectric.RuntimeEnvironment.getApplication())
        runBlocking {
            val feedId = database.feedDao().insert(
                com.kalogsc.feedbil.data.local.feedEntity(),
            )
            database.articleDao().insertAll(
                listOf(7L, 8L).map { id ->
                    com.kalogsc.feedbil.data.local.articleEntity(
                        feedId = feedId,
                        link = "https://example.com/post-$id",
                        publishedAt = 1_000L,
                    ).copy(id = id)
                },
            )
        }
        repository = DownloadRepository(
            dao = database.downloadDao(),
            filesDir = directory,
            scheduler = scheduler,
            clock = { 1_000L },
        )
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    private fun spec(id: Long = 7L, articleId: Long? = 7L) = DownloadSpec(
        id = id,
        kind = DownloadKind.EPISODE,
        articleId = articleId,
        url = "https://example.com/episode.mp3",
        title = "Episódio",
    )

    @Test
    fun `enqueue stores the row before scheduling the work`() = runBlocking {
        repository.enqueue(spec())

        assertEquals(listOf(7L), scheduler.enqueued)
        assertEquals(DownloadState.Queued, repository.observe(7L).first())
    }

    @Test
    fun `progress and completion are observable`() = runBlocking {
        repository.enqueue(spec())

        repository.updateProgress(7L, 50L, 100L)
        assertEquals(DownloadState.Downloading(50L, 100L), repository.observe(7L).first())

        repository.complete(7L, 100L)
        val state = repository.observe(7L).first()
        assertTrue(state is DownloadState.Completed)
        assertEquals(File(directory, DownloadRepository.episodePath(7L)).path, (state as DownloadState.Completed).path)
    }

    @Test
    fun `cancel removes the work row and stored file`() = runBlocking {
        repository.enqueue(spec())
        val file = File(directory, DownloadRepository.episodePath(7L))
        file.parentFile?.mkdirs()
        file.writeText("audio")
        File(file.parentFile, "${file.name}.part").writeText("partial")

        repository.cancel(7L)

        assertEquals(listOf(7L), scheduler.cancelled)
        assertFalse(file.exists())
        assertFalse(File(file.parentFile, "${file.name}.part").exists())
        assertEquals(DownloadState.NotDownloaded, repository.observe(7L).first())
    }

    @Test
    fun `interruption keeps the row and bytes for a later resume`() = runBlocking {
        repository.enqueue(spec())

        repository.markInterrupted(7L, 42L)

        assertEquals(DownloadState.Queued, repository.observe(7L).first())
        assertEquals(42L, repository.get(7L)?.bytes)
    }

    @Test
    fun `pruning removes orphaned episode files but keeps the model file`() = runBlocking {
        val live = spec(id = 7L, articleId = 7L)
        repository.enqueue(live)
        repository.enqueue(
            DownloadSpec(
                id = DownloadEntity.MODEL_ID,
                kind = DownloadKind.MODEL,
                articleId = null,
                url = "https://example.com/model.litertlm",
                title = "Modelo de IA",
            ),
        )
        val liveFile = File(directory, DownloadRepository.episodePath(7L))
        liveFile.parentFile?.mkdirs()
        liveFile.writeText("audio")
        val orphanFile = File(directory, DownloadRepository.episodePath(2L))
        orphanFile.writeText("audio")
        val modelFile = File(directory, DownloadRepository.MODEL_FILE_NAME)
        modelFile.writeText("model")

        repository.pruneOrphanedFiles { id -> id == 7L }

        assertTrue(liveFile.exists())
        assertFalse(orphanFile.exists())
        assertTrue(modelFile.exists())
        assertTrue(repository.get(7L) != null)
        assertTrue(repository.get(DownloadEntity.MODEL_ID) != null)
    }

    @Test
    fun `pruning keeps the partial file of an unfinished live download`() = runBlocking {
        repository.enqueue(spec())
        val partial = File(directory, "${DownloadRepository.episodePath(7L)}.part")
        partial.parentFile?.mkdirs()
        partial.writeText("partial")
        val metadata = File(directory, "${DownloadRepository.episodePath(7L)}.part.meta")
        metadata.writeText("https://example.com/episode.mp3")

        repository.pruneOrphanedFiles { true }

        assertTrue(partial.exists())
        assertTrue(metadata.exists())
    }

    @Test
    fun `resumeInterrupted re-enqueues only unfinished rows`() = runBlocking {
        repository.enqueue(spec())
        repository.updateProgress(7L, 5L, 10L)
        repository.enqueue(spec(id = 8L))
        repository.complete(8L, 10L)

        repository.resumeInterrupted()

        assertEquals(listOf(7L, 8L, 7L), scheduler.enqueued)
    }

    @Test
    fun `two model specs use distinct private files`() = runBlocking {
        repository.enqueue(
            DownloadSpec(
                id = DownloadEntity.MODEL_ID,
                kind = DownloadKind.MODEL,
                articleId = null,
                url = "https://example.com/gemma.litertlm",
                title = "Resumo",
                expectedBytes = 10L,
                fileName = ModelSpec.GEMMA.fileName,
            ),
        )
        repository.enqueue(
            DownloadSpec(
                id = DownloadEntity.EMBEDDING_MODEL_ID,
                kind = DownloadKind.MODEL,
                articleId = null,
                url = "https://example.com/embedding.litertlm",
                title = "Embeddings",
                expectedBytes = 20L,
                fileName = ModelSpec.EMBEDDING.fileName,
            ),
        )

        assertEquals(ModelSpec.GEMMA.fileName, repository.get(DownloadEntity.MODEL_ID)?.relativePath)
        assertEquals(
            ModelSpec.EMBEDDING.fileName,
            repository.get(DownloadEntity.EMBEDDING_MODEL_ID)?.relativePath,
        )
    }

    private class FakeScheduler : DownloadScheduler {
        val enqueued = mutableListOf<Long>()
        val cancelled = mutableListOf<Long>()
        override fun enqueue(id: Long) {
            enqueued.add(id)
        }
        override fun cancel(id: Long) {
            cancelled.add(id)
        }
    }
}
