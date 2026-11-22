package com.kalogsc.feedbil.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagInputValidatorTest {

    @Test
    fun `a normal name is accepted`() {
        assertNull(TagInputValidator.nameError("Tech"))
    }

    @Test
    fun `surrounding whitespace is ignored`() {
        assertNull(TagInputValidator.nameError("  Tech  "))
    }

    @Test
    fun `a blank name is rejected`() {
        assertEquals(TagInputError.BLANK_NAME, TagInputValidator.nameError("   "))
    }

    @Test
    fun `a name over the limit is rejected`() {
        val tooLong = "a".repeat(TagInputValidator.MAX_NAME_LENGTH + 1)
        assertEquals(TagInputError.NAME_TOO_LONG, TagInputValidator.nameError(tooLong))
    }

    @Test
    fun `a name exactly at the limit is accepted`() {
        val atLimit = "a".repeat(TagInputValidator.MAX_NAME_LENGTH)
        assertNull(TagInputValidator.nameError(atLimit))
    }
}
