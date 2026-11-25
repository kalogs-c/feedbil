package com.kalogsc.feedbil.domain.model

/** What a background transfer is for. */
enum class DownloadKind {
    EPISODE,
    MODEL,
}

/** Persisted transfer phase; the in-memory [DownloadState] adds path details. */
enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED,
}

/** Typed reasons a transfer can fail, safe to persist and to map to UI text. */
sealed interface DownloadFailure {
    data class Http(val code: Int) : DownloadFailure
    data object Network : DownloadFailure
    data object SizeMismatch : DownloadFailure
    data object Storage : DownloadFailure
    data object Unknown : DownloadFailure
}

/** Observable state of one background download. */
sealed interface DownloadState {
    data object NotDownloaded : DownloadState
    data object Queued : DownloadState
    data class Downloading(val bytes: Long, val total: Long?) : DownloadState
    data class Completed(val path: String) : DownloadState
    data class Failed(val reason: DownloadFailure) : DownloadState
}

/** Compact, stable persistence form for a failure (name plus optional detail). */
fun DownloadFailure.serialize(): Pair<String, Long?> = when (this) {
    is DownloadFailure.Http -> "Http" to code.toLong()
    DownloadFailure.Network -> "Network" to null
    DownloadFailure.SizeMismatch -> "SizeMismatch" to null
    DownloadFailure.Storage -> "Storage" to null
    DownloadFailure.Unknown -> "Unknown" to null
}

fun deserializeDownloadFailure(name: String?, detail: Long?): DownloadFailure? = when (name) {
    "Http" -> DownloadFailure.Http((detail ?: 0L).toInt())
    "Network" -> DownloadFailure.Network
    "SizeMismatch" -> DownloadFailure.SizeMismatch
    "Storage" -> DownloadFailure.Storage
    "Unknown" -> DownloadFailure.Unknown
    else -> null
}
