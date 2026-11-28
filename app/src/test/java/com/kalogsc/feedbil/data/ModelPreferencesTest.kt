package com.kalogsc.feedbil.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kalogsc.feedbil.domain.model.ModelSelection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ModelPreferencesTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    @After
    fun clearPreferences() {
        context.getSharedPreferences("feedbil_settings", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun `missing selection defaults to Gemma`() {
        val store = ModelPreferences(context)

        assertEquals(ModelSelection.Gemma, store.load())
        assertNull(store.loadCustom())
    }

    @Test
    fun `custom selection and file details survive a new store instance`() {
        val custom = ModelSelection.Custom("local-model.litertlm", 4_096L)
        ModelPreferences(context).save(custom)

        val reopened = ModelPreferences(context)

        assertEquals(custom, reopened.load())
        assertEquals(custom, reopened.loadCustom())
    }

    @Test
    fun `switching back to Gemma keeps the imported file for later reuse`() {
        val store = ModelPreferences(context)
        val custom = ModelSelection.Custom("local-model.litertlm", 4_096L)
        store.save(custom)

        store.save(ModelSelection.Gemma)

        assertEquals(ModelSelection.Gemma, store.load())
        assertEquals(custom, store.loadCustom())
    }

    @Test
    fun `incomplete stored custom data falls back to Gemma`() {
        context.getSharedPreferences("feedbil_settings", Context.MODE_PRIVATE).edit()
            .putString("ai_model_kind", "custom")
            .putString("ai_custom_model_name", "model.litertlm")
            .commit()

        assertEquals(ModelSelection.Gemma, ModelPreferences(context).load())
    }
}
