package com.kalogsc.feedbil.data.file

/** Upper bound for an imported document, so an untrusted file cannot exhaust memory. */
const val DOCUMENT_TEXT_MAX_BYTES: Int = 2 * 1024 * 1024

/** Reasons a document cannot be read or written, as values for the UI to map to messages. */
sealed interface DocumentError {
    /** The provider returned no stream, or access was denied. */
    data object Unavailable : DocumentError

    /** The document is larger than [DOCUMENT_TEXT_MAX_BYTES]. */
    data object TooLarge : DocumentError

    /** The stream could not be opened, read, or written. */
    data object IoError : DocumentError
}

sealed interface DocumentReadResult {
    data class Success(val text: String) : DocumentReadResult
    data class Failure(val error: DocumentError) : DocumentReadResult
}

sealed interface DocumentWriteResult {
    data object Success : DocumentWriteResult
    data class Failure(val error: DocumentError) : DocumentWriteResult
}
