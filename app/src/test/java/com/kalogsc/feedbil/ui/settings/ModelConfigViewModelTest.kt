package com.kalogsc.feedbil.ui.settings

import android.net.Uri
import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ai.FakeModelManager
import com.kalogsc.feedbil.ai.ModelFileImporter
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.domain.model.ModelSelection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ModelConfigViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var directory: File

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("feedbil-model-config-test").toFile()
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    private fun importer(
        bytes: ByteArray? = CONTENT,
        name: String? = "custom.litertlm",
    ) = ModelFileImporter(
        openStream = { bytes?.let { ByteArrayInputStream(it) } },
        displayName = { name },
        filesDir = directory,
    )

    @Test
    fun `initial state follows the model manager`() = runBlocking {
        val manager = FakeModelManager(ModelState.Downloading(4L, 8L))

        val state = ModelConfigViewModel(manager, importer()).uiState.first()

        assertEquals(ModelSelection.Gemma, state.selection)
        assertEquals(ModelState.Downloading(4L, 8L), state.modelState)
    }

    @Test
    fun `importing a file asks before activating it`() = runBlocking {
        val manager = FakeModelManager(ModelState.NotDownloaded)
        val vm = ModelConfigViewModel(manager, importer())

        vm.onImport(Uri.parse("content://test/model"))
        val state = withContext(Dispatchers.Unconfined) {
            withTimeout(1_000) { vm.uiState.first { it.showSwitchConfirmation } }
        }
        vm.onConfirmSwitch()

        assertTrue(state.showSwitchConfirmation)
        assertEquals(
            ModelSelection.Custom("custom.litertlm", CONTENT.size.toLong()),
            manager.selection.value,
        )
        assertFalse(vm.uiState.value.showSwitchConfirmation)
    }

    @Test
    fun `dismissing the switch dialog keeps the current model`() = runBlocking {
        val manager = FakeModelManager(ModelState.NotDownloaded)
        val vm = ModelConfigViewModel(manager, importer())

        vm.onImport(Uri.parse("content://test/model"))
        withContext(Dispatchers.Unconfined) {
            withTimeout(1_000) { vm.uiState.first { it.showSwitchConfirmation } }
        }
        vm.onDismissSwitch()

        assertEquals(ModelSelection.Gemma, manager.selection.value)
    }

    @Test
    fun `an invalid import posts a message and does not open the dialog`() = runBlocking {
        val vm = ModelConfigViewModel(FakeModelManager(ModelState.NotDownloaded), importer(name = "notes.txt"))
        val posted = mutableListOf<ModelConfigEvent>()
        val collector = launch(Dispatchers.Unconfined) {
            vm.events.take(1).toList(posted)
        }

        vm.onImport(Uri.parse("content://test/notes"))
        collector.join()

        assertEquals(listOf(ModelConfigEvent.Message(R.string.model_config_import_invalid)), posted)
        assertFalse(vm.uiState.value.showSwitchConfirmation)
    }

    @Test
    fun `downloading with Gemma active starts without a switch dialog`() = runBlocking {
        val manager = FakeModelManager(ModelState.NotDownloaded)
        val vm = ModelConfigViewModel(manager, importer())

        vm.onDownloadModel()

        assertEquals(1, manager.downloadCalls)
        assertFalse(vm.uiState.value.showSwitchConfirmation)
    }

    @Test
    fun `downloading while a custom model is active asks first`() = runBlocking {
        val manager = FakeModelManager(ModelState.NotDownloaded)
        val vm = ModelConfigViewModel(manager, importer())
        manager.activateCustom(ModelSelection.Custom("custom.litertlm", CONTENT.size.toLong()))

        vm.onDownloadModel()

        assertTrue(vm.uiState.value.showSwitchConfirmation)
        assertEquals(0, manager.downloadCalls)
    }

    private companion object {
        val CONTENT = "fake-model-bytes".toByteArray()
    }
}
