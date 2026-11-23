package com.kalogsc.feedbil.data.file

import android.net.Uri
import com.kalogsc.feedbil.data.local.testContext
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class DocumentTextStoreTest {

    private lateinit var store: DocumentTextStore
    private lateinit var cacheDir: File

    @Before
    fun setUp() {
        store = DocumentTextStore(testContext().contentResolver)
        cacheDir = testContext().cacheDir
    }

    @Test
    fun `reads UTF-8 text from a document`() = runBlocking {
        val file = tempFile("Conteúdo com acentuação — OPML")
        val result = store.read(Uri.fromFile(file))

        assertEquals(DocumentReadResult.Success("Conteúdo com acentuação — OPML"), result)
    }

    @Test
    fun `writes UTF-8 text to a document`() = runBlocking {
        val file = tempFile("")
        val result = store.write(Uri.fromFile(file), "<?xml version=\"1.0\"?>\n<opml/>")

        assertEquals(DocumentWriteResult.Success, result)
        assertEquals("<?xml version=\"1.0\"?>\n<opml/>", file.readText(Charsets.UTF_8))
    }

    @Test
    fun `reads over the byte cap fail`() = runBlocking {
        val smallStore = DocumentTextStore(testContext().contentResolver, maxBytes = 8)
        val file = tempFile("123456789")

        assertEquals(
            DocumentReadResult.Failure(DocumentError.TooLarge),
            smallStore.read(Uri.fromFile(file)),
        )
    }

    @Test
    fun `a missing document fails with an IO error`() = runBlocking {
        val result = store.read(Uri.fromFile(File(cacheDir, "missing-document.xml")))

        assertEquals(DocumentReadResult.Failure(DocumentError.IoError), result)
    }

    @Test
    fun `writing to a directory fails with an IO error`() = runBlocking {
        val result = store.write(Uri.fromFile(cacheDir), "text")

        assertEquals(DocumentWriteResult.Failure(DocumentError.IoError), result)
    }

    private fun tempFile(content: String): File =
        File.createTempFile("document", ".txt", cacheDir).apply { writeText(content, Charsets.UTF_8) }
}
