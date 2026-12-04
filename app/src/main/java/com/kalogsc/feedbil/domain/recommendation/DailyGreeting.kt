package com.kalogsc.feedbil.domain.recommendation

/** Greeting for the notification title, chosen from the actual delivery hour. */
enum class DailyGreeting {
    MORNING,
    AFTERNOON,
    EVENING,
    ;

    companion object {
        /** 03:00–12:59 morning, 13:00–18:59 afternoon, 19:00–02:59 evening. */
        fun forHour(hour: Int): DailyGreeting {
            require(hour in 0..23) { "hour must be between 0 and 23" }
            return when (hour) {
                in 3..12 -> MORNING
                in 13..18 -> AFTERNOON
                else -> EVENING
            }
        }
    }
}
