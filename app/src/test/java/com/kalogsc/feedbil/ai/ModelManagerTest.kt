package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.data.FakeModelSelectionStore
import com.kalogsc.feedbil.data.local.entity.DownloadEntity
import com.kalogsc.feedbil.domain.model.DownloadFailure
import com.kalogsc.feedbil.domain.model.DownloadKind
import com.kalogsc.feedbil.domain.model.DownloadState
import com.kalogsc.feedbil.domain.model.ModelSelection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

    private fun manager(
        expectedBytes: Long = CONTENT.length.toLong(),
        selectionStore: FakeModelSelectionStore? = null,
        onChanged: suspend () -> Unit = {},
    ) = ModelManager(
        filesDir = directory,
        downloads = downloads,
        expectedBytes = expectedBytes,
        selectionStore = selectionStore,
        onActiveModelChanged = onChanged,
        embeddingSpec = ModelSpec.EMBEDDING.copy(expectedBytes = CONTENT.length.toLong()),
    )

    private suspend fun awaitState(
        manager: ModelManager,
        predicate: (ModelState) -> Boolean,
    ): ModelState = withContext(Dispatchers.Default) {
        withTimeout(1_000) { manager.state.first(predicate) }
    }

    private suspend fun awaitSelection(
        manager: ModelManager,
        predicate: (ModelSelection) -> Boolean,
    ) = withContext(Dispatchers.Default) {
        withTimeout(1_000) { manager.selection.first(predicate) }
    }

    private suspend fun awaitEmbedding(
        manager: ModelManager,
        predicate: (ModelState) -> Boolean,
    ): ModelState = withContext(Dispatchers.Default) {
        withTimeout(1_000) { manager.embeddingState.first(predicate) }
    }

    @Test
    fun `a validated file is ready without any download`() = runBlocking {
        val manager = manager()
        manager.modelFile.writeText(CONTENT)

        assertTrue(manager.isAvailable())
        downloads.state.value = DownloadState.Completed(manager.modelFile.path)

        assertEquals(ModelState.Ready, awaitState(manager) { it is ModelState.Ready })
    }

    @Test
    fun `a truncated file is deleted and the model is not ready`() = runBlocking {
        val path = manager().modelFile
        path.writeText("short")

        val restarted = manager()

        assertFalse(restarted.isAvailable())
        assertFalse(path.exists())
        assertEquals(ModelState.NotDownloaded, restarted.state.value)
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

        assertEquals(
            ModelState.Downloading(0L, CONTENT.length.toLong()),
            awaitState(manager) { it is ModelState.Downloading },
        )

        downloads.state.value = DownloadState.Downloading(4L, CONTENT.length.toLong())

        assertEquals(
            ModelState.Downloading(4L, CONTENT.length.toLong()),
            awaitState(manager) { it is ModelState.Downloading && it.bytes == 4L },
        )
    }

    @Test
    fun `a failed transfer and a completed transfer map to the model states`() = runBlocking {
        val manager = manager()
        downloads.state.value = DownloadState.Failed(DownloadFailure.Network)

        assertEquals(ModelState.Failed, awaitState(manager) { it is ModelState.Failed })

        manager.modelFile.writeText(CONTENT)
        downloads.state.value = DownloadState.Completed(manager.modelFile.path)

        assertEquals(ModelState.Ready, awaitState(manager) { it is ModelState.Ready })
    }

    @Test
    fun `imported file becomes active with its own path and state`() = runBlocking {
        val store = FakeModelSelectionStore()
        val manager = manager(selectionStore = store)
        val custom = ModelSelection.Custom("custom.litertlm", CONTENT.length.toLong())
        manager.customModelFile.writeText(CONTENT)

        manager.activateCustom(custom)

        assertEquals(custom, manager.selection.value)
        assertEquals(custom, manager.customModel.value)
        assertEquals(manager.customModelFile.path, manager.activePath)
        assertEquals(ModelState.Ready, awaitState(manager) { it is ModelState.Ready })
    }

    @Test
    fun `a real switch clears summaries once and a repeated choice does not`() = runBlocking {
        var clears = 0
        val manager = manager(onChanged = { clears++ })
        val custom = ModelSelection.Custom("custom.litertlm", CONTENT.length.toLong())

        manager.activateCustom(custom)
        manager.activateCustom(custom)
        manager.download()
        manager.download()

        assertEquals(2, clears)

        manager.modelFile.writeText(CONTENT)
        downloads.state.value = DownloadState.Completed(manager.modelFile.path)
        awaitSelection(manager) { it == ModelSelection.Gemma }
        withTimeout(1_000) {
            while (clears < 3) kotlinx.coroutines.delay(10)
        }

        assertEquals(3, clears)
    }

    @Test
    fun `Gemma becomes active only after its download completes`() = runBlocking {
        val store = FakeModelSelectionStore()
        val manager = manager(selectionStore = store)
        val custom = ModelSelection.Custom("custom.litertlm", CONTENT.length.toLong())
        manager.customModelFile.writeText(CONTENT)
        manager.activateCustom(custom)

        manager.download()

        assertEquals(custom, manager.selection.value)
        assertEquals(custom, manager.customModel.value)
        assertTrue(manager.customModelFile.isFile)

        manager.modelFile.writeText(CONTENT)
        downloads.state.value = DownloadState.Completed(manager.modelFile.path)
        awaitSelection(manager) { it == ModelSelection.Gemma }

        assertEquals(ModelSelection.Gemma, manager.selection.value)
        assertTrue(manager.customModelFile.isFile)
    }

    @Test
    fun `cancelling a download keeps the previous model active`() = runBlocking {
        val manager = manager()
        val custom = ModelSelection.Custom("custom.litertlm", CONTENT.length.toLong())
        manager.customModelFile.writeText(CONTENT)
        manager.activateCustom(custom)

        manager.download()
        manager.cancelDownload()
        manager.modelFile.writeText(CONTENT)
        downloads.state.value = DownloadState.Completed(manager.modelFile.path)

        assertEquals(custom, manager.selection.value)
    }

    @Test
    fun `reimporting into the same path changes the model identity`() = runBlocking {
        val manager = manager()
        val custom = ModelSelection.Custom("custom.litertlm", CONTENT.length.toLong())

        manager.activateCustom(custom)
        val first = manager.activeIdentity
        manager.activateCustom(custom)

        assertEquals(first.path, manager.activeIdentity.path)
        assertNotEquals(first.key, manager.activeIdentity.key)
    }

    @Test
    fun `embedding model has its own file spec and state`() = runBlocking {
        val manager = manager()
        assertFalse(manager.isEmbeddingAvailable())
        assertEquals(ModelSpec.EMBEDDING.fileName, manager.embeddingFile.name)

        manager.downloadEmbedding()

        val spec = downloads.enqueued.single()
        assertEquals(DownloadEntity.EMBEDDING_MODEL_ID, spec.id)
        assertEquals(ModelSpec.EMBEDDING.fileName, spec.fileName)
        assertEquals(CONTENT.length.toLong(), spec.expectedBytes)
        assertEquals(ModelSpec.EMBEDDING.url, spec.url)

        manager.embeddingFile.writeText(CONTENT)
        downloads.embeddingState.value = DownloadState.Completed(manager.embeddingFile.path)

        assertTrue(manager.isEmbeddingAvailable())
        assertEquals(ModelState.Ready, awaitEmbedding(manager) { it is ModelState.Ready })
    }

    @Test
    fun `embedding cancellation does not touch the summary download`() = runBlocking {
        val manager = manager()

        manager.downloadEmbedding()
        manager.cancelEmbeddingDownload()
        manager.download()

        assertTrue(DownloadEntity.EMBEDDING_MODEL_ID in downloads.cancelled)
        assertEquals(
            listOf(DownloadEntity.EMBEDDING_MODEL_ID, DownloadEntity.MODEL_ID),
            downloads.enqueued.map { it.id },
        )
        assertFalse(DownloadEntity.MODEL_ID in downloads.cancelled)
    }

    @Test
    fun `a truncated embedding file is deleted on restart`() = runBlocking {
        val path = manager().embeddingFile
        path.writeText("short")

        val restarted = manager()

        assertFalse(restarted.isEmbeddingAvailable())
        assertFalse(path.exists())
    }

    private companion object {
        const val CONTENT = "a-small-fake-model-file"
    }
}
