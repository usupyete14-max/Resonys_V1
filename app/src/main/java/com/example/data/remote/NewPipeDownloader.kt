package com.example.data.remote

import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.internal.http.HttpMethod
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.io.IOException
import java.util.concurrent.TimeUnit

class NewPipeOkHttpDownloader(
    private val client: OkHttpClient
) : Downloader() {

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod().uppercase()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val contentType = headers.entries
            .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
            ?.value
            ?.firstOrNull { it.isNotBlank() }
            ?: "application/json; charset=utf-8"

        val requestBody = when {
            !HttpMethod.permitsRequestBody(httpMethod) -> null
            dataToSend != null -> dataToSend.toRequestBody(contentType.toMediaTypeOrNull())
            HttpMethod.requiresRequestBody(httpMethod) -> ByteArray(0).toRequestBody(contentType.toMediaTypeOrNull())
            else -> null
        }

        val okHeadersBuilder = Headers.Builder()
        var hasUserAgent = false
        headers.forEach { (name, values) ->
            if (name.isBlank()) return@forEach
            // Biarkan OkHttp menghitung Content-Length otomatis agar tidak mismatch
            if (name.equals("Content-Length", ignoreCase = true)) return@forEach
            if (name.equals("User-Agent", ignoreCase = true)) {
                hasUserAgent = true
            }
            values.forEach { value ->
                okHeadersBuilder.addUnsafeNonAscii(name, value)
            }
        }
        if (!hasUserAgent) {
            okHeadersBuilder.add("User-Agent", DEFAULT_USER_AGENT)
        }

        val okRequest = okhttp3.Request.Builder()
            .url(url)
            .headers(okHeadersBuilder.build())
            .method(httpMethod, requestBody)
            .build()

        client.newCall(okRequest).execute().use { okResponse ->
            if (okResponse.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }
            val bodyString = if (httpMethod == "HEAD") {
                ""
            } else {
                okResponse.body?.string().orEmpty()
            }
            val latestUrl = okResponse.request.url.toString()
            return Response(
                okResponse.code,
                okResponse.message,
                okResponse.headers.toMultimap(),
                bodyString,
                latestUrl
            )
        }
    }

    companion object {
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"
    }
}

object NewPipeManager {
    @Volatile
    private var initialized = false

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                NewPipe.init(
                    NewPipeOkHttpDownloader(okHttpClient),
                    Localization("id", "ID"),
                    ContentCountry("ID")
                )
                initialized = true
            }
        }
    }
}
