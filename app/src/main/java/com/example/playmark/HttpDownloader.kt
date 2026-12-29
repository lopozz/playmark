package com.example.playmark

import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

/**
 * NewPipe Extractor does not make HTTP requests by itself: it asks us to do them.
 * This class does that with Java's built-in HttpURLConnection, so it needs no extra library.
 *
 * It does network work, so it must never be called from the main (UI) thread.
 */
class HttpDownloader : Downloader() {

    override fun execute(request: Request): Response {
        val connection = URL(request.url()).openConnection() as HttpURLConnection
        connection.requestMethod = request.httpMethod()
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS

        for ((name, values) in request.headers()) {
            connection.setRequestProperty(name, values.joinToString(", "))
        }
        if (connection.getRequestProperty("User-Agent") == null) {
            connection.setRequestProperty("User-Agent", DEFAULT_USER_AGENT)
        }

        val bodyToSend = request.dataToSend()
        if (bodyToSend != null) {
            connection.doOutput = true
            connection.outputStream.use { it.write(bodyToSend) }
        }

        val code = connection.responseCode
        // 429 means "too many requests": NewPipe has a special error for it.
        if (code == HTTP_TOO_MANY_REQUESTS) {
            throw ReCaptchaException("YouTube asked us to slow down (HTTP 429)", request.url())
        }

        val text = readBody(connection, code)
        val headers = connection.headerFields.filterKeys { it != null }
        return Response(code, connection.responseMessage, headers, text, connection.url.toString())
    }

    /** Reads the answer as text, unzipping it if the server compressed it. */
    private fun readBody(connection: HttpURLConnection, code: Int): String {
        val rawStream = if (code >= 400) connection.errorStream else connection.inputStream
        if (rawStream == null) return ""
        val stream = if (connection.contentEncoding == "gzip") GZIPInputStream(rawStream) else rawStream
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private companion object {
        const val TIMEOUT_MS = 30_000
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Safari/537.36"
    }
}
