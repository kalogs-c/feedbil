package com.kalogsc.feedbil.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** A non-success HTTP status from a feed or chapter JSON request. */
class FeedHttpException(val code: Int) : IOException("HTTP $code")

/** Downloads a feed or chapter file as text with the shared client. */
object FeedDownloader {

    suspend fun get(client: OkHttpClient, url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw FeedHttpException(response.code)
            response.body?.string()?.takeIf { it.isNotBlank() }
                ?: throw IOException("Empty response body")
        }
    }
}
