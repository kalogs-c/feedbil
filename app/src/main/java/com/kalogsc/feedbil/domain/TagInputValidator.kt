package com.kalogsc.feedbil.domain

/** Why a typed tag name cannot be used yet. */
enum class TagInputError {
    BLANK_NAME,
    NAME_TOO_LONG,
}

/** Local rules for tag names, kept independent of Android resources. */
object TagInputValidator {
    const val MAX_NAME_LENGTH = 40

    fun nameError(raw: String): TagInputError? {
        val name = raw.trim()
        return when {
            name.isEmpty() -> TagInputError.BLANK_NAME
            name.length > MAX_NAME_LENGTH -> TagInputError.NAME_TOO_LONG
            else -> null
        }
    }
}
