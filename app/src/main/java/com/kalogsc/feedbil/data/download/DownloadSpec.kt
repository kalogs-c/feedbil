package com.kalogsc.feedbil.data.download

import com.kalogsc.feedbil.domain.model.DownloadKind

/** Everything needed to start one download, independent of WorkManager. */
data class DownloadSpec(
    val id: Long,
    val kind: DownloadKind,
    val articleId: Long?,
    val url: String,
    val title: String,
    val expectedBytes: Long? = null,
    /** Model files only; episode paths stay derived from their article id. */
    val fileName: String? = null,
)
