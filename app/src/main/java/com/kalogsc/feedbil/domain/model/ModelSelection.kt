package com.kalogsc.feedbil.domain.model

/** Which model file is used for on-device inference. */
sealed interface ModelSelection {
    /** The fixed Gemma 4 E2B model downloaded from Hugging Face. */
    data object Gemma : ModelSelection

    /** A user-imported local file. The byte count is recorded at import time. */
    data class Custom(val name: String, val bytes: Long) : ModelSelection
}
