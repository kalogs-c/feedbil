package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.domain.model.Tag

/** Why a tag rename/colour change was rejected. */
enum class TagUpdateError {
    INVALID_NAME,
    DUPLICATE_NAME,
    INVALID_COLOR,
    NOT_FOUND,
    STORAGE,
}

/** Outcome of saving a tag edit; callers show the failure without crashing. */
sealed interface TagUpdateResult {
    data class Success(val tag: Tag) : TagUpdateResult
    data class Failure(val error: TagUpdateError) : TagUpdateResult
}
