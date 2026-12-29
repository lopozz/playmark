package com.example.playmark

import java.net.HttpURLConnection
import java.net.URL

/** What the server answered: the HTTP status code and the body text. */
data class HttpResult(val code: Int, val body: String)

/**
 * Sends one request to the LLM server. It is an interface so that the tests can replace the
 * real network with a fake one that gives scripted answers.
 *
 * `post` throws IOException when there is no answer at all (no network, timeout, ...).
 */
fun interface LlmTransport {
    fun post(url: String, apiKey: String, body: String, timeoutSeconds: Int): HttpResult
}

/**
 * The real transport, with Java's built-in HttpURLConnection.
 * It does network work, so it must never be called from the main (UI) thread.
 */
class HttpLlmTransport : LlmTransport {

    override fun post(url: String, apiKey: String, body: String, timeoutSeconds: Int): HttpResult {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = timeoutSeconds * 1000
            connection.readTimeout = timeoutSeconds * 1000
            // The key travels only in this header. It is never written in a log or in an error message.
            connection.setRequestProperty("Authorization", "Bearer $apiKey")
            connection.setRequestProperty("Content-Type", "application/json")

            connection.doOutput = true
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            val code = connection.responseCode
            // For an error code the text of the answer is in errorStream, not in inputStream.
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return HttpResult(code, text)
        } finally {
            connection.disconnect()
        }
    }
}
