package com.kalogsc.feedbil.data.download

import com.kalogsc.feedbil.domain.model.DownloadState
import kotlinx.coroutines.flow.Flow

/** The download operations the article screen needs, without WorkManager. */
interface EpisodeDownloadStore {
    fun observe(id: Long): Flow<DownloadState>
    suspend fun enqueue(spec: DownloadSpec)
    suspend fun cancel(id: Long)
    suspend fun removeCompleted(id: Long)
    suspend fun completedPath(id: Long): String?
}
