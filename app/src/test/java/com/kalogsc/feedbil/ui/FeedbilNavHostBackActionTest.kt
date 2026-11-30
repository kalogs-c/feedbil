package com.kalogsc.feedbil.ui

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A second rapid back action must never remove the start destination. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class FeedbilNavHostBackActionTest {

    @Test
    fun `pop above root returns to start and refuses to pop start again`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val navController = NavHostController(context)
        navController.navigatorProvider.addNavigator(ComposeNavigator())
        val lifecycleOwner = TestLifecycleOwner()
        navController.setLifecycleOwner(lifecycleOwner)
        navController.setViewModelStore(ViewModelStore())

        val graph = navController.navigatorProvider.navigation(startDestination = START) {
            composable(START) {}
            composable(DETAIL) {}
        }
        navController.setGraph(graph, null)

        navController.navigate(DETAIL)
        assertEquals(DETAIL, navController.currentDestination?.route)

        assertTrue(navController.popBackStackAboveRoot())
        assertEquals(START, navController.currentDestination?.route)

        // The outgoing detail destination can still hold its old callback while the
        // pop transition runs; calling it again must be a harmless no-op.
        assertFalse(navController.popBackStackAboveRoot())
        assertEquals(START, navController.currentDestination?.route)
    }

    private class TestLifecycleOwner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this).apply {
            currentState = Lifecycle.State.RESUMED
        }
    }

    private companion object {
        const val START = "start"
        const val DETAIL = "detail"
    }
}
