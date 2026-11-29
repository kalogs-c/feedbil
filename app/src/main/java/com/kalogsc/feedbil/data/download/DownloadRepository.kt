package com.kalogsc.feedbil.data.download

import com.kalogsc.feedbil.data.local.DownloadDao
import com.kalogsc.feedbil.data.local.entity.DownloadEntity
import com.kalogsc.feedbil.domain.model.DownloadFailure
import com.kalogsc.feedbil.domain.model.DownloadKind
import com.kalogsc.feedbil.domain.model.DownloadState
import com.kalogsc.feedbil.domain.model.DownloadStatus
import com.kalogsc.feedbil.domain.model.deserializeDownloadFailure
import com.kalogsc.feedbil.domain.model.serialize
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * Owns the download rows, their files, and the WorkManager requests. The UI
 * observes [observe]; the worker calls the update methods. WorkManager itself
 * stays behind [DownloadScheduler] so this class is testable on the JVM.
 */
class DownloadRepository(
    private val dao: DownloadDao,
    private val filesDir: File,
    private val scheduler: DownloadScheduler,
    private val clock: () -> Long = System::currentTimeMillis,
) : EpisodeDownloadStore {

    override fun observe(id: Long): Flow<DownloadState> =
        dao.observe(id).map { row -> row?.toState() ?: DownloadState.NotDownloaded }

    suspend fun get(id: Long): DownloadEntity? = dao.get(id)

    suspend fun target(id: Long): DownloadTarget? = dao.get(id)?.let { row ->
        DownloadTarget(
            url = row.url,
            destination = File(filesDir, row.relativePath),
            expectedBytes = row.expectedBytes,
        )
    }

    /** Stores the row before enqueueing, so a killed process can still resume. */
    override suspend fun enqueue(spec: DownloadSpec) {
        val now = clock()
        dao.upsert(
            DownloadEntity(
                id = spec.id,
                kind = spec.kind.name,
                articleId = spec.articleId,
                url = spec.url,
                title = spec.title,
                relativePath = pathFor(spec.id, spec.kind, spec.fileName),
                expectedBytes = spec.expectedBytes,
                status = DownloadStatus.QUEUED.name,
                createdAt = now,
                updatedAt = now,
            ),
        )
        scheduler.enqueue(spec.id)
    }

    suspend fun markDownloading(id: Long) = update(id) {
        it.copy(status = DownloadStatus.DOWNLOADING.name, failure = null, failureDetail = null)
    }

    /** Re-enqueue rows left unfinished by a process death. */
    suspend fun resumeInterrupted() {
        dao.all()
            .filter { it.status == DownloadStatus.QUEUED.name || it.status == DownloadStatus.DOWNLOADING.name }
            .forEach { scheduler.enqueue(it.id) }
    }

    suspend fun updateProgress(id: Long, bytes: Long, total: Long?) = update(id) {
        it.copy(status = DownloadStatus.DOWNLOADING.name, bytes = bytes, total = total)
    }

    suspend fun complete(id: Long, bytes: Long) = update(id) {
        it.copy(status = DownloadStatus.COMPLETED.name, bytes = bytes, total = bytes, failure = null, failureDetail = null)
    }

    suspend fun fail(id: Long, reason: DownloadFailure) {
        val (name, detail) = reason.serialize()
        update(id) {
            it.copy(status = DownloadStatus.FAILED.name, failure = name, failureDetail = detail)
        }
    }

    /** Worker cancellation: keep the row and bytes so a retry can resume. */
    suspend fun markInterrupted(id: Long, bytes: Long) = update(id) {
        it.copy(status = DownloadStatus.QUEUED.name, bytes = bytes)
    }

    /** Explicit user cancel: remove the work, row and any stored bytes. */
    override suspend fun cancel(id: Long) {
        scheduler.cancel(id)
        val row = dao.get(id)
        dao.delete(id)
        row?.let { deleteFiles(it) }
    }

    override suspend fun removeCompleted(id: Long) = cancel(id)

    override suspend fun completedPath(id: Long): String? = dao.get(id)
        ?.takeIf { it.status == DownloadStatus.COMPLETED.name }
        ?.let { File(filesDir, it.relativePath).path }

    /**
     * Deletes episode files whose article is gone, plus files with no row.
     * The model file lives outside the episode folder and is never touched.
     */
    suspend fun pruneOrphanedFiles(articleExists: suspend (Long) -> Boolean) {
        val rows = dao.all()
        val orphans = rows.filter { row ->
            row.kind == DownloadKind.EPISODE.name &&
                (row.articleId == null || !articleExists(row.articleId))
        }
        orphans.forEach { row ->
            dao.delete(row.id)
            deleteFiles(row)
        }
        val knownPaths = (rows - orphans.toSet()).map { it.relativePath }.toSet()

        val knownNames = knownPaths.map { File(it).name }.toSet()
        File(filesDir, EPISODE_DIRECTORY).listFiles()?.forEach { file ->
            // Keep the .part/.meta files of live transfers so they can resume.
            val baseName = file.name.removeSuffix(".meta").removeSuffix(".part")
            if (baseName !in knownNames) file.delete()
        }
    }

    private suspend fun update(id: Long, transform: (DownloadEntity) -> DownloadEntity) {
        val row = dao.get(id) ?: return
        dao.upsert(transform(row).copy(updatedAt = clock()))
    }

    private fun deleteFiles(row: DownloadEntity) {
        val file = File(filesDir, row.relativePath)
        file.delete()
        File(file.parentFile, "${file.name}.part").delete()
        File(file.parentFile, "${file.name}.part.meta").delete()
    }

    private fun DownloadEntity.toState(): DownloadState = when (status) {
        DownloadStatus.QUEUED.name -> DownloadState.Queued
        DownloadStatus.DOWNLOADING.name -> DownloadState.Downloading(bytes, total)
        DownloadStatus.COMPLETED.name -> DownloadState.Completed(File(filesDir, relativePath).path)
        DownloadStatus.FAILED.name -> DownloadState.Failed(
            deserializeDownloadFailure(failure, failureDetail) ?: DownloadFailure.Unknown,
        )
        else -> DownloadState.NotDownloaded
    }

    companion object {
        const val EPISODE_DIRECTORY = "downloads"
        const val MODEL_FILE_NAME = "gemma-4-E2B-it.litertlm"

        fun episodePath(articleId: Long) = "$EPISODE_DIRECTORY/episode-$articleId.bin"

        /**
         * Paths are derived from stable ids or a trusted model spec, never from
         * feed input. [fileName] lets several model downloads share this
         * repository without pointing at the same private file.
         */
        fun pathFor(id: Long, kind: DownloadKind, fileName: String? = null): String {
            if (kind != DownloadKind.MODEL) return episodePath(id)
            return fileName?.let { name ->
                require(name.isNotBlank() && name == File(name).name) {
                    "Model file name must be a plain file name"
                }
                name
            } ?: MODEL_FILE_NAME
        }
    }
}
