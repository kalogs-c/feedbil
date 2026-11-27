package com.kalogsc.feedbil.ui.settings

/** Fixed choices offered by the settings dialogs; `null` disables the rule. */
object RetentionPresets {
    val AGE_DAYS: List<Int?> = listOf(null, 7, 14, 30, 60, 90)
    val ARTICLE_COUNTS: List<Int?> = listOf(null, 25, 50, 100, 200, 500)
}
