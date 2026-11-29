package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.data.local.entity.DownloadEntity

/** Identity and delivery details of one on-device LiteRT model file. */
data class ModelSpec(
    val id: Long,
    val fileName: String,
    val url: String,
    val expectedBytes: Long,
    val dimension: Int? = null,
) {
    companion object {
        val GEMMA = ModelSpec(
            id = DownloadEntity.MODEL_ID,
            fileName = "gemma-4-E2B-it.litertlm",
            url = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/" +
                "resolve/main/gemma-4-E2B-it.litertlm",
            expectedBytes = 2_588_147_712L,
        )

        val EMBEDDING = ModelSpec(
            id = DownloadEntity.EMBEDDING_MODEL_ID,
            fileName = "embeddinggemma-2-text-270m.litertlm",
            url = "https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm/" +
                "resolve/main/embeddinggemma-2-text-270m.litertlm",
            expectedBytes = 164_626_432L,
            dimension = 768,
        )
    }
}
