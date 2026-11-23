package com.kalogsc.feedbil.data.file

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * Reads and writes plain text through the Storage Access Framework.
 *
 * The document is untrusted input: reads stop at [DOCUMENT_TEXT_MAX_BYTES] and
 * all blocking IO runs on [Dispatchers.IO] so a slow provider cannot stall the UI.
 */
class DocumentTextStore(
    private val contentResolver: ContentResolver,
    private val maxBytes: Int = DOCUMENT_TEXT_MAX_BYTES,
) {

    suspend fun read(uri: Uri): DocumentReadResult = withContext(Dispatchers.IO) {
        try {
            val input = contentResolver.openInputStream(uri)
                ?: return@withContext DocumentReadResult.Failure(DocumentError.Unavailable)
            input.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(BUFFER_SIZE)
                var total = 0
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = stream.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > maxBytes) {
                        return@withContext DocumentReadResult.Failure(DocumentError.TooLarge)
                    }
                    output.write(buffer, 0, count)
                }
                DocumentReadResult.Success(output.toByteArray().toString(Charsets.UTF_8))
            }
        } catch (_: IOException) {
            DocumentReadResult.Failure(DocumentError.IoError)
        } catch (_: SecurityException) {
            DocumentReadResult.Failure(DocumentError.Unavailable)
        }
    }

    suspend fun write(uri: Uri, text: String): DocumentWriteResult = withContext(Dispatchers.IO) {
        try {
            val output = contentResolver.openOutputStream(uri, "w")
                ?: return@withContext DocumentWriteResult.Failure(DocumentError.Unavailable)
            output.use { stream ->
                currentCoroutineContext().ensureActive()
                stream.write(text.toByteArray(Charsets.UTF_8))
            }
            DocumentWriteResult.Success
        } catch (_: IOException) {
            DocumentWriteResult.Failure(DocumentError.IoError)
        } catch (_: SecurityException) {
            DocumentWriteResult.Failure(DocumentError.Unavailable)
        }
    }

    private companion object {
        const val BUFFER_SIZE = 8 * 1024
    }
}
