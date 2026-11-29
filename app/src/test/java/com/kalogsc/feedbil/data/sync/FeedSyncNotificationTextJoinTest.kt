package com.kalogsc.feedbil.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test

/** The pt-BR join rule is pure, so it needs no Android resources or Robolectric. */
class FeedSyncNotificationTextJoinTest {

    private fun join(vararg names: String): String = FeedSyncNotificationText.joinTagNames(
        names = names.toList(),
        separator = ", ",
        lastSeparator = " e ",
        moreLabel = " e mais",
    )

    @Test
    fun `empty list joins to empty text`() {
        assertEquals("", join())
    }

    @Test
    fun `one two and three names use the pt-BR separators`() {
        assertEquals("Tech", join("Tech"))
        assertEquals("Tech e Games", join("Tech", "Games"))
        assertEquals("Tech, Games e Música", join("Tech", "Games", "Música"))
    }

    @Test
    fun `four or more names show only the first three plus the suffix`() {
        assertEquals("Tech, Games, Música e mais", join("Tech", "Games", "Música", "Notícias"))
        assertEquals(
            "Tech, Games, Música e mais",
            join("Tech", "Games", "Música", "Notícias", "Esportes"),
        )
    }

    @Test
    fun `separator-like text inside a name is not rewritten`() {
        // Names are joined structurally; unlike a string-replace approach, a
        // comma inside a name is left untouched.
        assertEquals("A, B e C", join("A, B", "C"))
        assertEquals(
            "Tech e Games, Música, Outros e mais",
            join("Tech e Games", "Música", "Outros", "Mais"),
        )
    }
}
