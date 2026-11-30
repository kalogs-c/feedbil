package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.data.local.testContext
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DailyRecommendationSettingsPreferencesTest {

    @Test
    fun `the feature is off with no rationale or denial by default`() {
        val store = DailyRecommendationSettingsPreferences(testContext())

        assertFalse(store.isEnabled())
        assertTrue(store.shouldShowNotificationRationale())
        assertFalse(store.isPermissionDenied())
    }

    @Test
    fun `enablement and rationale survive a new store instance`() {
        val store = DailyRecommendationSettingsPreferences(testContext())
        store.setEnabled(true)
        store.markNotificationRationaleShown()

        val reloaded = DailyRecommendationSettingsPreferences(testContext())
        assertTrue(reloaded.isEnabled())
        assertFalse(reloaded.shouldShowNotificationRationale())
    }

    @Test
    fun `a denial is persisted until the user enables the permission manually`() {
        val store = DailyRecommendationSettingsPreferences(testContext())
        store.markPermissionDenied(true)

        assertTrue(DailyRecommendationSettingsPreferences(testContext()).isPermissionDenied())

        store.markPermissionDenied(false)
        assertFalse(store.isPermissionDenied())
    }
}
