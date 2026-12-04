package com.kalogsc.feedbil.domain.recommendation

import org.junit.Assert.assertEquals
import org.junit.Test

class DailyGreetingTest {

    @Test
    fun `morning runs from 03h00 through 12h59`() {
        assertEquals(DailyGreeting.MORNING, DailyGreeting.forHour(3))
        assertEquals(DailyGreeting.MORNING, DailyGreeting.forHour(12))
    }

    @Test
    fun `afternoon runs from 13h00 through 18h59`() {
        assertEquals(DailyGreeting.AFTERNOON, DailyGreeting.forHour(13))
        assertEquals(DailyGreeting.AFTERNOON, DailyGreeting.forHour(18))
    }

    @Test
    fun `evening runs from 19h00 through 02h59`() {
        assertEquals(DailyGreeting.EVENING, DailyGreeting.forHour(19))
        assertEquals(DailyGreeting.EVENING, DailyGreeting.forHour(23))
        assertEquals(DailyGreeting.EVENING, DailyGreeting.forHour(0))
        assertEquals(DailyGreeting.EVENING, DailyGreeting.forHour(2))
    }

    @Test
    fun `the boundaries are exclusive at the start of each period`() {
        assertEquals(DailyGreeting.EVENING, DailyGreeting.forHour(2))
        assertEquals(DailyGreeting.MORNING, DailyGreeting.forHour(3))
        assertEquals(DailyGreeting.MORNING, DailyGreeting.forHour(12))
        assertEquals(DailyGreeting.AFTERNOON, DailyGreeting.forHour(13))
        assertEquals(DailyGreeting.AFTERNOON, DailyGreeting.forHour(18))
        assertEquals(DailyGreeting.EVENING, DailyGreeting.forHour(19))
    }
}
