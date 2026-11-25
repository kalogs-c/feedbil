package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.data.local.entity.DownloadEntity
import com.kalogsc.feedbil.domain.model.DownloadFailure
import com.kalogsc.feedbil.domain.model.DownloadKind
import com.kalogsc.feedbil.domain.model.DownloadState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ModelManagerTest {

    private lateinit var directory: File
    private lateinit var downloads: FakeDownloadStore

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("feedbil-model-test").toFile()
        downloads = FakeDownloadStore()
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    private fun manager(expectedBytes: Long = CONTENT.length.toLong()) =
        ModelManager(directory, downloads, expectedBytes = expectedBytes)

    @Test
    fun `a validated file is ready without any download`() = runBlocking {
        val manager = manager()
        manager.modelFile.writeText(CONTENT)

        assertTrue(manager.isAvailable())
        downloads.state.value = DownloadState.Completed(manager.modelFile.path)
        val ready = withContext(kotlinx.coroutines.Dispatchers.Default) {
            withTimeout(1_000) { manager.state.first { it is ModelState.Ready } }
        }
        assertEquals(ModelState.Ready, ready)
    }

    @Test
    fun `a truncated file is deleted and the model is not ready`() = runBlocking {
        val path = manager().modelFile
        path.writeText("short")

        val restarted = manager()

        assertFalse(restarted.isAvailable())
        assertFalse(path.exists())
        assertEquals(
            ModelState.NotDownloaded,
            restarted.state.value,
        )
    }

    @Test
    fun `download enqueues one model transfer with the expected size`() = runBlocking {
        val manager = manager()

        manager.download()

        val spec = downloads.enqueued.single()
        assertEquals(DownloadEntity.MODEL_ID, spec.id)
        assertEquals(DownloadKind.MODEL, spec.kind)
        assertEquals(CONTENT.length.toLong(), spec.expectedBytes)
        assertTrue(spec.url.startsWith("https://"))
    }

    @Test
    fun `an available model does not enqueue another transfer`() = runBlocking {
        val manager = manager()
        manager.modelFile.writeText(CONTENT)

        manager.download()

        assertTrue(downloads.enqueued.isEmpty())
    }

    @Test
    fun `queued and downloading states are exposed as model progress`() = runBlocking {
        val manager = manager()
        downloads.state.value = DownloadState.Queued
        val queued = withContext(kotlinx.coroutines.Dispatchers.Default) {
            withTimeout(1_000) { manager.state.first { it is ModelState.Downloading } }
        }
        assertEquals(ModelState.Downloading(0L, CONTENT.length.toLong()), queued)

        downloads.state.value = DownloadState.Downloading(4L, CONTENT.length.toLong())
        val downloading = withContext(kotlinx.coroutines.Dispatchers.Default) {
            withTimeout(1_000) {
                manager.state.first {
                    it is ModelState.Downloading && it.bytes == 4L
                }
            }
        }
        assertEquals(ModelState.Downloading(4L, CONTENT.length.toLong()), downloading)
    }

    @Test
    fun `a failed transfer and a completed transfer map to the model states`() = runBlocking {
        val manager = manager()
        downloads.state.value = DownloadState.Failed(DownloadFailure.Network)
        val failed = withContext(kotlinx.coroutines.Dispatchers.Default) {
            withTimeout(1_000) { manager.state.first { it is ModelState.Failed } }
        }
        assertEquals(ModelState.Failed, failed)

        manager.modelFile.writeText(CONTENT)
        downloads.state.value = DownloadState.Completed(manager.modelFile.path)
        val ready = withContext(kotlinx.coroutines.Dispatchers.Default) {
            withTimeout(1_000) { manager.state.first { it is ModelState.Ready } }
        }
        assertEquals(ModelState.Ready, ready)
    }

    private companion object {
        const val CONTENT = "a-small-fake-model-file"
    }
}
