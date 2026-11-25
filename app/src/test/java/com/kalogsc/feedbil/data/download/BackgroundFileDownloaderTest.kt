package com.kalogsc.feedbil.data.download

import com.kalogsc.feedbil.domain.model.DownloadFailure
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class BackgroundFileDownloaderTest {

    private lateinit var directory: File

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("feedbil-download-test").toFile()
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    private fun destination(name: String = "episode.bin") = File(directory, name)

    private fun response(request: Request, code: Int = 200, body: String = CONTENT): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200 || code == 206) "OK" else "Error")
            .body(body.toByteArray().toResponseBody("application/octet-stream".toMediaType()))
            .build()

    private fun downloader(handler: (Request) -> Response) =
        BackgroundFileDownloader(OkHttpClient.Builder().addInterceptor { chain -> handler(chain.request()) }.build())

    @Test
    fun `writes a validated file and reports progress`() = runBlocking {
        val target = DownloadTarget(URL, destination(), expectedBytes = CONTENT.length.toLong())
        val reported = mutableListOf<Pair<Long, Long?>>()

        val outcome = downloader { response(it) }.download(target, onProgress = { b, t -> reported.add(b to t) })

        assertEquals(DownloadOutcome.Success(CONTENT.length.toLong()), outcome)
        assertEquals(CONTENT, target.destination.readText())
        assertEquals(CONTENT.length.toLong(), reported.last().first)
        assertEquals(CONTENT.length.toLong(), reported.last().second)
    }

    @Test
    fun `a wrong byte count fails without leaving a file`() = runBlocking {
        val target = DownloadTarget(URL, destination(), expectedBytes = 999L)

        val outcome = downloader { response(it, body = "short") }.download(target)

        assertEquals(DownloadOutcome.Failure(DownloadFailure.SizeMismatch), outcome)
        assertFalse(target.destination.exists())
        assertFalse(File(directory, "${target.destination.name}.part").exists())
    }

    @Test
    fun `an http error keeps no final file`() = runBlocking {
        val target = DownloadTarget(URL, destination())

        val outcome = downloader { response(it, code = 503) }.download(target)

        assertEquals(DownloadOutcome.Failure(DownloadFailure.Http(503)), outcome)
        assertFalse(target.destination.exists())
    }

    @Test
    fun `resumes an existing partial file using a Range request`() = runBlocking {
        val file = destination()
        File(directory, "${file.name}.part").writeText("abc")
        File(directory, "${file.name}.part.meta").writeText(URL)
        var range: String? = null
        val downloader = downloader { request ->
            range = request.header("Range")
            response(request, code = 206, body = "def")
        }

        val outcome = downloader.download(DownloadTarget(URL, file))

        assertEquals(DownloadOutcome.Success(6L), outcome)
        assertEquals("abcdef", file.readText())
        assertEquals("bytes=3-", range)
    }

    @Test
    fun `restarts from zero when the server rejects the Range request`() = runBlocking {
        val file = destination()
        File(directory, "${file.name}.part").writeText("abc")
        File(directory, "${file.name}.part.meta").writeText(URL)
        var retriedWithoutRange = false
        val downloader = downloader { request ->
            if (request.header("Range") != null) {
                response(request, code = 416, body = "")
            } else {
                retriedWithoutRange = true
                response(request, body = "abcdef")
            }
        }

        val outcome = downloader.download(DownloadTarget(URL, file))

        assertEquals(DownloadOutcome.Success(6L), outcome)
        assertEquals("abcdef", file.readText())
        assertTrue(retriedWithoutRange)
    }

    @Test
    fun `a server that ignores Range restarts instead of appending`() = runBlocking {
        val file = destination()
        File(directory, "${file.name}.part").writeText("abc")
        File(directory, "${file.name}.part.meta").writeText(URL)

        val outcome = downloader { response(it, body = "def") }
            .download(DownloadTarget(URL, file))

        assertEquals(DownloadOutcome.Success(3L), outcome)
        assertEquals("def", file.readText())
    }

    @Test
    fun `a partial file from another url is discarded`() = runBlocking {
        val file = destination()
        File(directory, "${file.name}.part").writeText("abc")
        File(directory, "${file.name}.part.meta").writeText("https://other.example/old.bin")

        val outcome = downloader { response(it, body = "def") }
            .download(DownloadTarget(URL, file))

        assertEquals(DownloadOutcome.Success(3L), outcome)
        assertEquals("def", file.readText())
    }

    @Test
    fun `a resume with no new bytes fails instead of renaming the partial`() = runBlocking {
        val file = destination()
        File(directory, "${file.name}.part").writeText("abc")
        File(directory, "${file.name}.part.meta").writeText(URL)

        val outcome = downloader { response(it, code = 206, body = "") }
            .download(DownloadTarget(URL, file))

        assertEquals(DownloadOutcome.Failure(DownloadFailure.Network), outcome)
        assertFalse(file.exists())
        assertFalse(File(directory, "${file.name}.part").exists())
    }

    @Test
    fun `cancellation keeps the partial file for a later resume`() = runBlocking {
        val file = destination()
        File(directory, "${file.name}.part").writeText("abc")
        File(directory, "${file.name}.part.meta").writeText(URL)
        val downloader = downloader { throw kotlinx.coroutines.CancellationException() }

        val outcome = runCatching {
            downloader.download(DownloadTarget(URL, file))
        }

        assertTrue(outcome.exceptionOrNull() is kotlinx.coroutines.CancellationException)
        assertEquals("abc", File(directory, "${file.name}.part").readText())
        assertTrue(File(directory, "${file.name}.part.meta").exists())
    }

    @Test
    fun `progress is throttled to a final update for small files`() = runBlocking {
        val reported = mutableListOf<Long>()

        downloader { response(it) }.download(
            DownloadTarget(URL, destination()),
            onProgress = { bytes, _ -> reported.add(bytes) },
            progressIntervalBytes = 1_000_000L,
        )

        assertEquals(listOf(CONTENT.length.toLong()), reported)
    }

    private companion object {
        const val URL = "https://example.com/episode.bin"
        const val CONTENT = "fake-episode-bytes"
    }
}
