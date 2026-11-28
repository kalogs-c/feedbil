package com.kalogsc.feedbil.ai

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.kalogsc.feedbil.domain.model.ModelSelection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** One shared slot for imported models, used by both the importer and manager. */
const val CUSTOM_MODEL_FILE_NAME = "custom-model.litertlm"

/** Result of copying a user-picked model file into the app's private storage. */
sealed interface ModelImportResult {
    data class Success(val selection: ModelSelection.Custom) : ModelImportResult
    data object InvalidFile : ModelImportResult
    data object Failed : ModelImportResult
}

/**
 * Streams a SAF-provided file into one local slot. The stream and name
 * resolvers are injected so JVM tests need no Android content provider.
 */
class ModelFileImporter(
    private val openStream: (Uri) -> InputStream?,
    private val displayName: (Uri) -> String?,
    private val filesDir: File,
    private val targetFileName: String = CUSTOM_MODEL_FILE_NAME,
) {

    suspend fun import(uri: Uri): ModelImportResult = withContext(Dispatchers.IO) {
        val partial = File(filesDir, "$targetFileName.part")
        val target = File(filesDir, targetFileName)

        fun failed(): ModelImportResult {
            partial.delete()
            return ModelImportResult.Failed
        }

        try {
            val name = displayName(uri)?.substringAfterLast('/')?.takeIf { candidate ->
                candidate.isNotBlank() && candidate.endsWith(LITERAL_EXTENSION, ignoreCase = true)
            } ?: return@withContext ModelImportResult.InvalidFile

            val input = openStream(uri) ?: return@withContext failed()
            var bytes = 0L
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            partial.outputStream().use { output ->
                input.use { source ->
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        bytes += read
                    }
                }
            }
            if (bytes == 0L) {
                partial.delete()
                return@withContext ModelImportResult.InvalidFile
            }
            replaceTarget(partial, target)
            ModelImportResult.Success(ModelSelection.Custom(name, bytes))
        } catch (_: IOException) {
            failed()
        } catch (_: SecurityException) {
            failed()
        }
    }

    /** Replaces the old slot only after the new file is complete on disk. */
    private fun replaceTarget(partial: File, target: File) {
        try {
            Files.move(
                partial.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(partial.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private companion object {
        const val LITERAL_EXTENSION = ".litertlm"
        const val COPY_BUFFER_BYTES = 64 * 1_024
    }
}

/** Reads a display name from a content URI, falling back to its last segment. */
fun contentDisplayName(resolver: ContentResolver, uri: Uri): String? {
    val cursor = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?: return uri.lastPathSegment
    return cursor.use { rows ->
        val index = rows.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && rows.moveToFirst()) rows.getString(index) else uri.lastPathSegment
    }
}
