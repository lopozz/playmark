package com.example.playmark

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiProtocolTest {

    // ---- the request ----

    private fun requestOf(settings: LlmSettings, model: String, prompt: String): JsonObject {
        return Json.parseToJsonElement(buildRequestJson(settings, model, prompt)).jsonObject
    }

    @Test
    fun theRequestHasTheFieldsOfTheGuide() {
        val request = requestOf(LlmSettings(), "gemini-x", "Say hi.")

        assertEquals("gemini-x", request["model"]!!.jsonPrimitive.content)
        assertEquals("0.1", request["temperature"]!!.jsonPrimitive.content)
        assertEquals("json_object", request["response_format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("minimal", request["reasoning_effort"]!!.jsonPrimitive.content)

        // One user message with the whole prompt, and nothing else.
        val messages = request["messages"] as JsonArray
        assertEquals(1, messages.size)
        assertEquals("user", messages[0].jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals("Say hi.", messages[0].jsonObject["content"]!!.jsonPrimitive.content)
    }

    @Test
    fun theChosenModelIsAskedFirstAndTheOthersFollow() {
        val models = llmSettingsStartingWith("gemini-3.8-flash").models

        assertEquals(listOf("gemini-3.8-flash", "gemini-helium", "gemini-4-hydrogen"), models.take(3))
        assertEquals(MODEL_NAMES.keys.toList(), LlmSettings().models)
        assertEquals(LlmSettings().models.toSet(), models.toSet())
        assertEquals(LlmSettings(), llmSettingsStartingWith("gone-model"))
    }

    @Test
    fun theBestModelsThinkALittleMore() {
        val request = requestOf(LlmSettings(), "gemini-3.8-flash", "Say hi.")

        assertEquals("low", request["reasoning_effort"]!!.jsonPrimitive.content)
    }

    @Test
    fun reasoningEffortIsLeftOutWhenItIsNotSet() {
        val request = requestOf(LlmSettings(reasoningEffort = null), "gemini-x", "Say hi.")

        assertFalse(request.containsKey("reasoning_effort"))
    }

    @Test
    fun quotesAndNewlinesInThePromptSurviveTheTrip() {
        val prompt = "He said \"stop\".\nThen {\"a\": 1} \\ done. héllo ✓"

        val request = requestOf(LlmSettings(), "gemini-x", prompt)

        val content = (request["messages"] as JsonArray)[0].jsonObject["content"]!!.jsonPrimitive.content
        assertEquals(prompt, content)
    }

    @Test
    fun theDefaultSettingsAreTheOnesOfTheGuide() {
        val settings = LlmSettings()

        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
            settings.chatCompletionsUrl,
        )
        assertEquals(
            listOf(
                "gemini-helium", "gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.6-flash",
                "gemini-3-flash-preview", "gemini-3.5-flash-lite", "gemini-3.1-flash-lite",
            ),
            settings.models,
        )
        assertEquals(120, settings.timeoutSeconds)
    }

    // ---- the reply ----

    @Test
    fun readsTheContentTheFinishReasonAndTheTokenCounts() {
        val body = """
            {"choices": [{"message": {"role": "assistant", "content": "{\"ideas\": []}"}, "finish_reason": "stop"}],
             "usage": {"prompt_tokens": 120, "completion_tokens": 8, "total_tokens": 128}}
        """.trimIndent()

        val reply = parseReply(body)

        assertEquals("""{"ideas": []}""", reply.content)
        assertEquals("stop", reply.finishReason)
        assertFalse(reply.wasCutOff)
    }

    @Test
    fun aReplyCutByTheLengthLimitIsFlagged() {
        val body = """{"choices": [{"message": {"content": "{\"ideas\": [{\"tit"}, "finish_reason": "length"}]}"""

        val reply = parseReply(body)

        assertTrue(reply.wasCutOff)
    }

    @Test
    fun rejectsRepliesThatAreNotUsable() {
        assertReplyRejected("The reply of the LLM is not valid JSON.", "<html>oops</html>")
        assertReplyRejected("The reply of the LLM has no choices.", """{"choices": []}""")
        assertReplyRejected("The reply of the LLM has no choices.", """{"other": 1}""")
        assertReplyRejected(
            "The reply of the LLM has no text (finish reason: content_filter).",
            """{"choices": [{"message": {"content": null}, "finish_reason": "content_filter"}]}""",
        )
        assertReplyRejected(
            "The reply of the LLM has no text (finish reason: unknown).",
            """{"choices": [{"message": {}}]}""",
        )
    }

    private fun assertReplyRejected(expectedMessage: String, body: String) {
        val error = assertThrows(LlmException::class.java) { parseReply(body) }
        assertEquals(expectedMessage, error.message)
    }

    // ---- errors and the next model ----

    @Test
    fun theNextModelIsTriedForBusyServersQuotaAndUnknownModels() {
        for (code in listOf(500, 502, 503, 504, 429, 404)) {
            assertTrue("HTTP $code should try the next model", shouldTryNextModel(code))
        }
    }

    @Test
    fun theNextModelIsNotTriedForABadRequestOrABadKey() {
        for (code in listOf(400, 401, 403)) {
            assertFalse("HTTP $code must not try the next model", shouldTryNextModel(code))
        }
    }

    @Test
    fun aRejectedKeyGetsAClearMessage() {
        val body = """{"error": {"code": 400, "message": "API key not valid. Please pass a valid API key.", "status": "INVALID_ARGUMENT"}}"""

        assertEquals("The API key was rejected. Check it in the settings.", describeHttpError(400, body))
    }

    @Test
    fun theErrorMessageIsFoundEvenWhenGoogleSendsItInsideAList() {
        val body = """[{"error": {"code": 429, "message": "You exceeded your current quota.\nMore details follow."}}]"""

        // Only the first line of the message is kept.
        assertEquals("HTTP 429: You exceeded your current quota.", describeHttpError(429, body))
    }

    @Test
    fun otherErrorsShowTheCodeAndWhatTheServerSaid() {
        assertEquals("HTTP 503: Service Unavailable", describeHttpError(503, "Service Unavailable"))
        assertEquals("HTTP 500", describeHttpError(500, ""))
    }

    @Test
    fun aLongErrorBodyIsShortened() {
        val message = describeHttpError(500, "x".repeat(1000))

        assertEquals("HTTP 500: " + "x".repeat(200), message)
    }

    // ---- when everything fails ----

    @Test
    fun theFinalMessageListsEveryModel() {
        val message = describeAllModelsFailed(
            listOf(
                ModelFailure("model-a", "HTTP 503: overloaded"),
                ModelFailure("model-b", "HTTP 429: quota"),
            ),
        )

        assertEquals(
            "No model could answer:\n- model-a: HTTP 503: overloaded\n- model-b: HTTP 429: quota\n" +
                "Try again later.",
            message,
        )
    }
}
