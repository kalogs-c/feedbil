package com.kalogsc.feedbil.ai

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import okhttp3.OkHttpClient
import java.io.File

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

    override fun summarize(input: SummaryInput): Flow<SummaryResult> = flow {
        calls++
        emit(SummaryResult.InProgress(partial))
        emit(result.await())
    }
}

/** Model manager whose state is driven directly by the test. */
internal class FakeModelManager(initial: ModelState) : ModelManager(
    filesDir = File("."),
    httpClient = OkHttpClient.Builder().build(),
) {
    private val flow = MutableStateFlow(initial)
    override val state: StateFlow<ModelState> = flow.asStateFlow()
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
