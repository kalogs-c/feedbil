package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.domain.model.Tag

/** Why a tag rename was rejected. */
enum class TagUpdateError {
    INVALID_NAME,
    DUPLICATE_NAME,
    NOT_FOUND,
    STORAGE,
}

/** Outcome of saving a tag edit; callers show the failure without crashing. */
sealed interface TagUpdateResult {
    data class Success(val tag: Tag) : TagUpdateResult
    data class Failure(val error: TagUpdateError) : TagUpdateResult
}
