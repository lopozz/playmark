package com.example.playmark

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

// The rules of the conversation with the LLM, without any network code, so they can be tested
// on their own. This follows section 8 of docs/ANDROID_APP_GUIDE.md.

/** Thrown when the reply of the LLM server is not what we expect. The message says why. */
class LlmException(message: String) : Exception(message)

/** What we read from a successful reply of the LLM server. */
data class LlmReply(
    val content: String,
    val finishReason: String?,
    val promptTokens: Int?,
    val completionTokens: Int?,
) {
    /** True when the answer was cut because it reached the length limit: it is probably incomplete. */
    val wasCutOff: Boolean get() = finishReason == "length"
}

/** A model that failed, and why. Used to explain the failure when no model works. */
data class ModelFailure(val model: String, val message: String)

/** The body of the request (section 8.1): one user message that holds the whole prompt. */
fun buildRequestJson(settings: LlmSettings, model: String, prompt: String): String {
    val request = buildJsonObject {
        put("model", model)
        put("temperature", settings.temperature)
        putJsonArray("messages") {
            addJsonObject {
                put("role", "user")
                put("content", prompt)
            }
        }
        putJsonObject("response_format") {
            put("type", "json_object")
        }
        // Some models refuse "reasoning_effort", so it is only sent when it is set.
        settings.reasoningEffort?.let { put("reasoning_effort", it) }
    }
    return request.toString()
}

/** Reads the reply of the server: the text of the answer, why it stopped, and the token counts. */
fun parseReply(responseBody: String): LlmReply {
    val root = parseJsonOrNull(responseBody) as? JsonObject
        ?: throw LlmException("The reply of the LLM is not valid JSON.")

    val choice = (root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
        ?: throw LlmException("The reply of the LLM has no choices.")
    val finishReason = (choice["finish_reason"] as? JsonPrimitive)?.contentOrNull

    val message = choice["message"] as? JsonObject
    val content = (message?.get("content") as? JsonPrimitive)?.contentOrNull
        ?: throw LlmException("The reply of the LLM has no text (finish reason: ${finishReason ?: "unknown"}).")

    val usage = root["usage"] as? JsonObject
    return LlmReply(
        content = content,
        finishReason = finishReason,
        promptTokens = (usage?.get("prompt_tokens") as? JsonPrimitive)?.intOrNull,
        completionTokens = (usage?.get("completion_tokens") as? JsonPrimitive)?.intOrNull,
    )
}

/**
 * Should we try the next model after the server answered with this HTTP code? (section 8.2)
 * Yes when the server is busy (5xx), the quota is used up (429), or the model does not exist (404).
 * No for everything else, notably 400 and 401: another model would fail in the same way, and
 * switching would hide a bad request or a bad key.
 */
fun shouldTryNextModel(httpCode: Int): Boolean {
    return httpCode >= 500 || httpCode == 429 || httpCode == 404
}

/** A short, clear message for an error answer of the server. */
fun describeHttpError(httpCode: Int, responseBody: String): String {
    val serverMessage = readErrorMessage(responseBody)

    val isKeyProblem = httpCode in listOf(400, 401, 403) && serverMessage.contains("API key", ignoreCase = true)
    if (isKeyProblem) {
        return "The API key was rejected. Check it in the settings."
    }
    return if (serverMessage.isBlank()) "HTTP $httpCode" else "HTTP $httpCode: $serverMessage"
}

/** The message shown when every model of the chain failed: one line per model. */
fun describeAllModelsFailed(failures: List<ModelFailure>): String {
    val lines = failures.joinToString("\n") { "- ${it.model}: ${it.message}" }
    return "No model could answer:\n$lines\nTry again later."
}

private fun parseJsonOrNull(text: String): JsonElement? {
    return try {
        Json.parseToJsonElement(text)
    } catch (error: IllegalArgumentException) {
        null
    }
}

/**
 * Finds the message inside an error answer. Google sends it as {"error": {"message": "..."}},
 * sometimes inside a list. If the body is not like that, the start of the body is used.
 * Only the first line is kept, and it is shortened.
 */
private fun readErrorMessage(responseBody: String): String {
    val parsed = parseJsonOrNull(responseBody)
    val root = (parsed as? JsonArray)?.firstOrNull() ?: parsed
    val error = (root as? JsonObject)?.get("error") as? JsonObject
    val message = (error?.get("message") as? JsonPrimitive)?.contentOrNull

    return (message ?: responseBody).trim().lineSequence().first().take(200)
}
