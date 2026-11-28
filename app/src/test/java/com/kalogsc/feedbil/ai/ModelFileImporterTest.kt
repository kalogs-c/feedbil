package com.kalogsc.feedbil.ai

import android.net.Uri
import com.kalogsc.feedbil.domain.model.ModelSelection
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ModelFileImporterTest {

    private lateinit var directory: File

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("feedbil-import-test").toFile()
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    private fun importer(
        bytes: ByteArray? = CONTENT,
        name: String? = "model.litertlm",
    ) = ModelFileImporter(
        openStream = { bytes?.let { ByteArrayInputStream(it) } },
        displayName = { name },
        filesDir = directory,
    )

    @Test
    fun `a valid file is copied into the local slot`() = runBlocking {
        val result = importer().import(Uri.parse("content://test/model"))

        assertEquals(
            ModelImportResult.Success(ModelSelection.Custom("model.litertlm", CONTENT.size.toLong())),
            result,
        )
        assertArrayEquals(CONTENT, File(directory, "custom-model.litertlm").readBytes())
        assertFalse(File(directory, "custom-model.litertlm.part").exists())
    }

    @Test
    fun `a non model extension is rejected before opening the file`() = runBlocking {
        val result = importer(name = "notes.txt").import(Uri.parse("content://test/notes"))

        assertEquals(ModelImportResult.InvalidFile, result)
        assertFalse(File(directory, "custom-model.litertlm").exists())
    }

    @Test
    fun `an empty file is rejected and no partial remains`() = runBlocking {
        val result = importer(bytes = ByteArray(0)).import(Uri.parse("content://test/model"))

        assertEquals(ModelImportResult.InvalidFile, result)
        assertFalse(File(directory, "custom-model.litertlm").exists())
        assertFalse(File(directory, "custom-model.litertlm.part").exists())
    }

    @Test
    fun `an unreadable file fails without leaving a partial`() = runBlocking {
        val result = importer(bytes = null).import(Uri.parse("content://test/model"))

        assertEquals(ModelImportResult.Failed, result)
        assertFalse(File(directory, "custom-model.litertlm.part").exists())
    }

    @Test
    fun `reimporting replaces the previous slot file`() = runBlocking {
        importer().import(Uri.parse("content://test/model"))
        val replacement = "new-model-bytes".toByteArray()

        importer(bytes = replacement).import(Uri.parse("content://test/model"))

        assertArrayEquals(replacement, File(directory, "custom-model.litertlm").readBytes())
        assertTrue(File(directory, "custom-model.litertlm").isFile)
    }

    private companion object {
        val CONTENT = "fake-model-bytes".toByteArray()
    }
}
