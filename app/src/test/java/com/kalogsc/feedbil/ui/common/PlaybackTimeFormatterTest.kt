package com.kalogsc.feedbil.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackTimeFormatterTest {

    @Test
    fun `formats minutes and seconds`() {
        assertEquals("0:00", PlaybackTimeFormatter.format(0L))
        assertEquals("3:35", PlaybackTimeFormatter.format(215_000L))
        assertEquals("58:17", PlaybackTimeFormatter.format(3_497_000L))
    }

    @Test
    fun `formats hours with padded minutes and seconds`() {
        assertEquals("1:12:33", PlaybackTimeFormatter.format(4_353_000L))
        assertEquals("2:07:05", PlaybackTimeFormatter.format(7_625_000L))
    }

    @Test
    fun `clamps negative offsets to zero`() {
        assertEquals("0:00", PlaybackTimeFormatter.format(-5_000L))
    }
}
