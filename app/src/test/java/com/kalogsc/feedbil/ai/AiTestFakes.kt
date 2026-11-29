package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.data.download.DownloadSpec
import com.kalogsc.feedbil.data.download.EpisodeDownloadStore
import com.kalogsc.feedbil.data.local.entity.DownloadEntity
import com.kalogsc.feedbil.domain.model.DownloadState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import java.io.File

/** Download store fake shared by the AI tests. */
internal class FakeDownloadStore : EpisodeDownloadStore {
    val state = MutableStateFlow<DownloadState>(DownloadState.NotDownloaded)
    val embeddingState = MutableStateFlow<DownloadState>(DownloadState.NotDownloaded)
    val enqueued = mutableListOf<DownloadSpec>()
    val cancelled = mutableListOf<Long>()

    override fun observe(id: Long): Flow<DownloadState> =
        if (id == DownloadEntity.EMBEDDING_MODEL_ID) embeddingState else state

    override suspend fun enqueue(spec: DownloadSpec) {
        enqueued.add(spec)
    }
    override suspend fun cancel(id: Long) {
        cancelled.add(id)
    }
    override suspend fun removeCompleted(id: Long) = Unit
    override suspend fun completedPath(id: Long): String? = null
}

/** Controlled summarizer: no native engine and no real inference in tests. */
internal class FakeSummarizer(
    var result: SummaryResult = SummaryResult.Success("Resumo."),
) : ArticleSummarizer {
    var calls = 0
    var lastInput: SummaryInput? = null

    override fun summarize(input: SummaryInput): Flow<SummaryResult> = flow {
        calls++
        lastInput = input
        emit(result)
    }
}

/** Holds a generation open so a test can observe streaming and late events. */
internal class DeferredSummarizer(
    private val partial: String = "Resumo parcial",
) : ArticleSummarizer {
    val result = CompletableDeferred<SummaryResult>()
    var calls = 0
    var lastInput: SummaryInput? = null

    override fun summarize(input: SummaryInput): Flow<SummaryResult> = flow {
        calls++
        lastInput = input
        emit(SummaryResult.InProgress(partial))
        emit(result.await())
    }
}

/** Distinguishes the reading and sharing prompts by their output cap. */
internal class PromptAwareSummarizer(
    private val readingResult: SummaryResult = SummaryResult.Success("Resumo de leitura."),
    private val shareResult: SummaryResult = SummaryResult.Success("Resumo curto."),
) : ArticleSummarizer {
    var readingCalls = 0
    var shareCalls = 0
    var lastInput: SummaryInput? = null
    val callCount: Int get() = readingCalls + shareCalls

    override fun summarize(input: SummaryInput): Flow<SummaryResult> = flow {
        lastInput = input
        if (input.maxOutputTokens == SummaryPromptBuilder.SHARING_MAX_OUTPUT_TOKENS) {
            shareCalls++
            emit(shareResult)
        } else {
            readingCalls++
            emit(readingResult)
        }
    }
}

/** Model manager whose state is driven directly by the test. */
internal class FakeModelManager(initial: ModelState) : ModelManager(
    filesDir = File("."),
    downloads = FakeDownloadStore(),
) {
    private val flow = MutableStateFlow(initial)
    override val state: StateFlow<ModelState> = flow.asStateFlow()
    override val gemmaState: StateFlow<ModelState> get() = state
    var downloadCalls = 0

    fun setState(state: ModelState) {
        flow.value = state
    }

    override suspend fun download() {
        if (flow.value is ModelState.Downloading || flow.value is ModelState.Ready) return
        downloadCalls++
        flow.value = ModelState.Downloading(0, 1)
        flow.value = ModelState.Ready
    }
}
