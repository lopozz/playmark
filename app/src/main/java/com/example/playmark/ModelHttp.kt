package com.example.playmark

import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The answer to one request: the HTTP status code and the body to read. Close it when done.
 * `body` is null when the server sent none.
 */
class HttpDownload(
    val code: Int,
    val body: InputStream?,
    private val onClose: () -> Unit = {},
) : Closeable {
    override fun close() {
        try {
            body?.close()
        } finally {
            onClose()
        }
    }
}

/**
 * Sends one GET request for a file. It is an interface so that the tests can replace the real
 * network with a fake server.
 *
 * `startByte` is where to start reading. When it is more than 0 the request asks for only the rest
 * of the file, and a server that supports it answers with code 206; a server that does not support
 * it answers with code 200 and sends the whole file.
 *
 * Throws IOException when there is no answer at all (no network, timeout, ...).
 */
fun interface ModelHttp {
    @Throws(IOException::class)
    fun get(url: String, startByte: Long): HttpDownload
}

/**
 * The real network, with Java's built-in HttpURLConnection. It does network work, so it must
 * never be called from the main (UI) thread.
 */
class HttpUrlConnectionModelHttp : ModelHttp {

    override fun get(url: String, startByte: Long): HttpDownload {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            // The server of the models sends the file from another address (a content network).
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "ModelDownloader/1.0")
            // A compressed answer could not be resumed by byte position, and the file is already compressed.
            connection.setRequestProperty("Accept-Encoding", "identity")
            if (startByte > 0) connection.setRequestProperty("Range", "bytes=$startByte-")

            val code = connection.responseCode
            // For an error code the text of the answer is in errorStream, not in inputStream.
            val body = if (code in 200..299) connection.inputStream else connection.errorStream
            return HttpDownload(code, body) { connection.disconnect() }
        } catch (error: IOException) {
            connection.disconnect()
            throw error
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 30_000
        const val READ_TIMEOUT_MS = 60_000
    }
}
