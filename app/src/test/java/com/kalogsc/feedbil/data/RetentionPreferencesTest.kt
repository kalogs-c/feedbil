package com.kalogsc.feedbil.data

import android.content.Context
import com.kalogsc.feedbil.domain.RetentionSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetentionPreferencesTest {

    private lateinit var firstContext: Context
    private lateinit var secondContext: Context

    @Before
    fun setUp() {
        firstContext = androidx.test.core.app.ApplicationProvider.getApplicationContext()
        secondContext = androidx.test.core.app.ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        firstContext.getSharedPreferences("feedbil_settings", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun `missing values fall back to the product defaults`() {
        assertEquals(RetentionSettings.DEFAULT, RetentionPreferences(firstContext).load())
    }

    @Test
    fun `saved values survive a new store instance`() {
        val store = RetentionPreferences(firstContext)
        val custom = RetentionSettings(maxAgeDays = 30, maxArticlesPerFeed = 25)

        store.save(custom)

        assertEquals(custom, RetentionPreferences(secondContext).load())
    }

    @Test
    fun `a wrong stored type falls back to the default`() {
        firstContext.getSharedPreferences("feedbil_settings", Context.MODE_PRIVATE)
            .edit().putString("retention_max_age_days", "sixty").commit()

        val loaded = RetentionPreferences(firstContext).load()

        assertEquals(7, loaded.maxAgeDays)
        assertEquals(100, loaded.maxArticlesPerFeed)
    }

    @Test
    fun `disabled limits round-trip as null`() {
        val store = RetentionPreferences(firstContext)

        store.save(RetentionSettings(maxAgeDays = null, maxArticlesPerFeed = null))

        val loaded = RetentionPreferences(secondContext).load()
        assertNull(loaded.maxAgeDays)
        assertNull(loaded.maxArticlesPerFeed)
    }

    @Test
    fun `limits can be disabled independently`() {
        val store = RetentionPreferences(firstContext)

        store.save(RetentionSettings(maxAgeDays = 14, maxArticlesPerFeed = null))

        val loaded = RetentionPreferences(secondContext).load()
        assertEquals(14, loaded.maxAgeDays)
        assertNull(loaded.maxArticlesPerFeed)
    }
}
