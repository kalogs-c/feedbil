package com.kalogsc.feedbil.data.download

import com.kalogsc.feedbil.domain.model.DownloadFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException

/** Where the bytes go and, when known, how many bytes are expected. */
data class DownloadTarget(
    val url: String,
    val destination: File,
    val expectedBytes: Long? = null,
)

sealed interface DownloadOutcome {
    data class Success(val bytes: Long) : DownloadOutcome
    data class Failure(val reason: DownloadFailure) : DownloadOutcome
}

private sealed interface TransferResult {
    data class Done(val outcome: DownloadOutcome) : TransferResult
    data object Restart : TransferResult
}

/**
 * Generic streaming downloader shared by podcast episodes and the AI model.
 *
 * It writes to a `.part` file and uses HTTP Range requests so a cancelled or
 * killed transfer can resume. A sidecar file records the URL of that partial
 * file so bytes from a different source are never appended. A server that
 * ignores Range (HTTP 200) makes it start over instead. Nothing here knows
 * what is being downloaded; size validation is opt-in through [DownloadTarget].
 */
class BackgroundFileDownloader(private val httpClient: OkHttpClient) {

    suspend fun download(
        target: DownloadTarget,
        onProgress: suspend (bytes: Long, total: Long?) -> Unit = { _, _ -> },
        progressIntervalBytes: Long = DEFAULT_PROGRESS_INTERVAL_BYTES,
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        target.destination.parentFile?.mkdirs()
        val first = transfer(target, allowResume = true, onProgress, progressIntervalBytes)
        val second = if (first is TransferResult.Done) {
            first
        } else {
            // Range was not usable; discard the partial and start over once.
            transfer(target, allowResume = false, onProgress, progressIntervalBytes)
        }
        when (second) {
            is TransferResult.Done -> second.outcome
            TransferResult.Restart -> DownloadOutcome.Failure(DownloadFailure.Unknown)
        }
    }

    private suspend fun transfer(
        target: DownloadTarget,
        allowResume: Boolean,
        onProgress: suspend (bytes: Long, total: Long?) -> Unit,
        progressIntervalBytes: Long,
    ): TransferResult {
        val partial = File(target.destination.parentFile, target.destination.name + PART_SUFFIX)
        val metadata = File(partial.parentFile, partial.name + METADATA_SUFFIX)

        val expectedBytes = target.expectedBytes
        val resumable = allowResume && partial.isFile && metadata.isFile &&
            metadata.readText() == target.url &&
            (expectedBytes == null || partial.length() < expectedBytes)
        val offset = if (resumable) partial.length() else 0L
        if (offset == 0L) {
            partial.delete()
            metadata.delete()
        }

        return try {
            val request = Request.Builder().url(target.url).apply {
                if (offset > 0L) header("Range", "bytes=$offset-")
            }.build()
            httpClient.newCall(request).execute().use { response ->
                if (response.code == HTTP_RANGE_NOT_SATISFIABLE) {
                    partial.delete()
                    metadata.delete()
                    return@use TransferResult.Restart
                }
                if (!response.isSuccessful) {
                    return@use TransferResult.Done(
                        DownloadOutcome.Failure(DownloadFailure.Http(response.code)),
                    )
                }
                val body = response.body
                    ?: return@use TransferResult.Done(
                        DownloadOutcome.Failure(DownloadFailure.Network),
                    )
                val appending = offset > 0L && response.code == HTTP_PARTIAL_CONTENT
                if (appending) {
                    val contentRange = response.header("Content-Range")
                    if (contentRange != null && !contentRange.startsWith("bytes $offset-")) {
                        partial.delete()
                        metadata.delete()
                        return@use TransferResult.Restart
                    }
                } else {
                    partial.delete()
                }
                metadata.writeText(target.url)

                val contentLength = body.contentLength().takeIf { it > 0L }
                val total = expectedBytes
                    ?: contentLength?.let { it + if (appending) offset else 0L }
                var bytes = if (appending) offset else 0L
                var written = 0L
                var lastReported = bytes

                FileOutputStream(partial, appending).use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            // Blocking socket reads do not observe coroutine
                            // cancellation; check between chunks instead.
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            written += read
                            bytes += read
                            if (bytes - lastReported >= progressIntervalBytes) {
                                onProgress(bytes, total)
                                lastReported = bytes
                            }
                        }
                    }
                }
                if (bytes != lastReported) onProgress(bytes, total)

                if (written == 0L) {
                    partial.delete()
                    metadata.delete()
                    return@use TransferResult.Done(
                        DownloadOutcome.Failure(DownloadFailure.Network),
                    )
                }
                expectedBytes?.let { expected ->
                    if (bytes != expected) {
                        partial.delete()
                        metadata.delete()
                        return@use TransferResult.Done(
                            DownloadOutcome.Failure(DownloadFailure.SizeMismatch),
                        )
                    }
                }
                if (target.destination.exists() && !target.destination.delete()) {
                    return@use TransferResult.Done(
                        DownloadOutcome.Failure(DownloadFailure.Storage),
                    )
                }
                if (!partial.renameTo(target.destination)) {
                    return@use TransferResult.Done(
                        DownloadOutcome.Failure(DownloadFailure.Storage),
                    )
                }
                metadata.delete()
                TransferResult.Done(DownloadOutcome.Success(bytes))
            }
        } catch (cancellation: CancellationException) {
            // Keep the .part file and its metadata so the next attempt resumes.
            throw cancellation
        } catch (_: FileNotFoundException) {
            TransferResult.Done(DownloadOutcome.Failure(DownloadFailure.Storage))
        } catch (_: SocketTimeoutException) {
            TransferResult.Done(DownloadOutcome.Failure(DownloadFailure.Network))
        } catch (_: IOException) {
            TransferResult.Done(DownloadOutcome.Failure(DownloadFailure.Network))
        } catch (_: Exception) {
            TransferResult.Done(DownloadOutcome.Failure(DownloadFailure.Unknown))
        }
    }

    private companion object {
        const val PART_SUFFIX = ".part"
        const val METADATA_SUFFIX = ".meta"
        const val BUFFER_SIZE = 64 * 1024
        const val DEFAULT_PROGRESS_INTERVAL_BYTES = 1024 * 1024L
        const val HTTP_PARTIAL_CONTENT = 206
        const val HTTP_RANGE_NOT_SATISFIABLE = 416
    }
}
