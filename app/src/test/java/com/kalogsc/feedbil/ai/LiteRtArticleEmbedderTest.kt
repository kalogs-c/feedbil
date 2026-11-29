package com.kalogsc.feedbil.ai

import com.google.ai.edge.litertlm.InputData
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LiteRtArticleEmbedderTest {

    private lateinit var directory: File
    private lateinit var modelFile: File

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("feedbil-embedder-test").toFile()
        modelFile = File(directory, "model.litertlm")
        modelFile.writeText("fake")
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    private fun embedder(
        engine: EmbeddingEngineOperations,
        dimension: Int = 2,
    ) = LiteRtArticleEmbedder(
        modelProvider = { ModelIdentity(modelFile.path, "embedding:1") },
        cacheDir = directory,
        dimension = dimension,
        engineFactory = { engine },
    )

    @Test
    fun `empty input does not load an engine`() = runBlocking {
        val engine = FakeEngine(emptyList())
        assertEquals(EmbeddingResult.Success(emptyList()), embedder(engine).embed(emptyList()))
        assertEquals(0, engine.embedCalls)
        assertFalse(engine.initializeCalls > 0)
    }

    @Test
    fun `vectors are returned and the engine is closed after the batch`() = runBlocking {
        val engine = FakeEngine(listOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)))
        val result = embedder(engine).embed(listOf("one", "two"))

        assertTrue(result is EmbeddingResult.Success)
        val vectors = (result as EmbeddingResult.Success).vectors
        assertEquals(2, vectors.size)
        assertEquals(1f, vectors[0][0], 0f)
        assertEquals(0f, vectors[0][1], 0f)
        assertEquals(1, engine.embedCalls)
        assertTrue(engine.closed)
    }

    @Test
    fun `a missing model file fails without loading an engine`() = runBlocking {
        modelFile.delete()
        val engine = FakeEngine(listOf(floatArrayOf(1f, 0f)))

        assertEquals(
            EmbeddingFailure.MODEL_UNAVAILABLE,
            (embedder(engine).embed(listOf("one")) as EmbeddingResult.Failure).error,
        )
        assertEquals(0, engine.initializeCalls)
    }

    @Test
    fun `initialization and inference failures are mapped to distinct errors`() = runBlocking {
        val loadFailure = FakeEngine(emptyList(), initializeError = IllegalStateException("abi"))
        assertEquals(
            EmbeddingFailure.MODEL_UNAVAILABLE,
            (embedder(loadFailure).embed(listOf("one")) as EmbeddingResult.Failure).error,
        )

        val inferenceFailure = FakeEngine(emptyList(), embedError = IllegalStateException("oom"))
        assertEquals(
            EmbeddingFailure.INFERENCE_FAILED,
            (embedder(inferenceFailure).embed(listOf("one")) as EmbeddingResult.Failure).error,
        )
    }

    @Test
    fun `wrong vector count or dimension is rejected`() = runBlocking {
        val wrongCount = FakeEngine(listOf(floatArrayOf(1f, 0f)))
        assertEquals(
            EmbeddingFailure.INVALID_OUTPUT,
            (embedder(wrongCount).embed(listOf("one", "two")) as EmbeddingResult.Failure).error,
        )

        val wrongDimension = FakeEngine(listOf(floatArrayOf(1f, 0f, 0f)))
        assertEquals(
            EmbeddingFailure.INVALID_OUTPUT,
            (embedder(wrongDimension).embed(listOf("one")) as EmbeddingResult.Failure).error,
        )
    }

    @Test
    fun `concurrent batches are serialized`() = runBlocking {
        var active = 0
        var maxActive = 0
        val engine = object : EmbeddingEngineOperations {
            override fun initialize() = Unit
            override suspend fun embed(inputs: List<List<InputData>>): List<FloatArray> {
                active++
                maxActive = maxOf(maxActive, active)
                delay(10)
                active--
                return listOf(floatArrayOf(1f, 0f))
            }
            override fun isInitialized(): Boolean = true
            override fun close() = Unit
        }
        val embedder = embedder(engine)

        coroutineScope {
            repeat(4) { launch { embedder.embed(listOf("text")) } }
        }

        assertEquals(1, maxActive)
    }

    @Test
    fun `cancelling a batch closes the engine`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val engine = object : EmbeddingEngineOperations {
            private var initialized = false
            var closed = false
            override fun initialize() {
                initialized = true
            }
            override suspend fun embed(inputs: List<List<InputData>>): List<FloatArray> {
                gate.await()
                return listOf(floatArrayOf(1f, 0f))
            }
            override fun isInitialized(): Boolean = initialized
            override fun close() {
                closed = true
            }
        }
        val job = launch { embedder(engine).embed(listOf("text")) }
        delay(20)
        job.cancel()
        job.join()

        assertTrue(job.isCancelled)
        assertTrue(engine.closed)
    }

    private class FakeEngine(
        private val vectors: List<FloatArray>,
        private val initializeError: Throwable? = null,
        private val embedError: Throwable? = null,
    ) : EmbeddingEngineOperations {
        var initializeCalls = 0
        var embedCalls = 0
        var closed = false
        private var initialized = false

        override fun initialize() {
            initializeCalls++
            initializeError?.let { throw it }
            initialized = true
        }

        override suspend fun embed(inputs: List<List<InputData>>): List<FloatArray> {
            embedCalls++
            embedError?.let { throw it }
            return vectors
        }

        override fun isInitialized(): Boolean = initialized

        override fun close() {
            closed = true
        }
    }
}
