package com.example.playmark

import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmClientTest {


    private data class SentRequest(val url: String, val apiKey: String, val model: String)

    // A fake server: each call to post() gives the next scripted outcome, which is either an
    // HttpResult or an IOException (to be thrown). It remembers what it was asked.
    private class FakeTransport(vararg outcomes: Any) : LlmTransport {
        private val queue = ArrayDeque(outcomes.toList())
        val requests = mutableListOf<SentRequest>()
        val models: List<String> get() = requests.map { it.model }

        override fun post(url: String, apiKey: String, body: String, timeoutSeconds: Int): HttpResult {
            val model = Json.parseToJsonElement(body).jsonObject["model"]!!.jsonPrimitive.content
            requests.add(SentRequest(url, apiKey, model))

            val next = queue.removeFirstOrNull() ?: error("The test did not expect request number ${requests.size}.")
            if (next is IOException) throw next
            return next as HttpResult
        }
    }

    // A good reply of the server, with this answer text.
    private fun ok(content: String) = HttpResult(
        200,
        """{"choices": [{"message": {"content": ${JsonPrimitive(content)}}, "finish_reason": "stop"}],
            "usage": {"prompt_tokens": 10, "completion_tokens": 5}}""",
    )

    private fun busy() = HttpResult(503, "busy")

    private val settings = LlmSettings(models = listOf("A", "B", "C"))
    private val waits = mutableListOf<Long>()

    private fun client(transport: FakeTransport): LlmClient {
        return LlmClient("secret-key", settings, transport) { waits.add(it) }
    }


    // ---- the normal case ----

    @Test
    fun asksTheFirstModelWithTheKeyAndReturnsTheAnswer() {
        val transport = FakeTransport(ok("hello"))

        val result = client(transport).ask("Say hello.") { it }

        assertEquals("hello", result.value)
        assertEquals("A", result.model)
        assertEquals(listOf(SentRequest(settings.chatCompletionsUrl, "secret-key", "A")), transport.requests)
        assertTrue(waits.isEmpty())
    }

    @Test
    fun theAnswerIsUnderstoodByTheGivenParser() {
        val transport = FakeTransport(ok("""{"ideas": [{"title": "Kindness.", "description": "Be kind."}]}"""))

        val result = client(transport).ask("Ideas?") { parseIdeasAnswer(it) }

        assertEquals(listOf(Idea("Kindness", "Be kind.")), result.value)
    }

    @Test
    fun identicalRequestsAreSentAndRecordedTwiceBeforeParsing() {
        val raw = """{"ideas":[{"title":"*Kindness.*","description":"  Be kind.  "}]}"""
        val transport = FakeTransport(ok(raw), ok(raw))
        val outputs = mutableListOf<String>()
        val client = LlmClient("key", settings, transport, onReply = { index, prompt, model, reply ->
            assertEquals(2, index)
            assertEquals("Ideas?", prompt)
            assertEquals("A", model)
            outputs.add(reply.content)
        })
        repeat(2) { client.ask("Ideas?", 2, ::parseIdeasAnswer) }
        assertEquals(2, transport.requests.size)
        assertEquals(listOf(raw, raw), outputs)
    }

    @Test
    fun recordsMalformedModelTextAndActualFallbackModel() {
        val transport = FakeTransport(busy(), busy(), ok("not json"))
        val outputs = mutableListOf<String>()
        val client = LlmClient("key", settings, transport, onReply = { _, _, model, reply ->
            outputs.add("$model ${reply.content}")
        }, pause = {})
        assertThrows(InvalidAnswerException::class.java) { client.ask("Ideas?", 0, ::parseIdeasAnswer) }
        assertEquals(listOf("B not json"), outputs)
    }

    // ---- retries and fallback ----

    @Test
    fun aBusyModelIsRetriedOnceAndThenTheNextModelIsUsed() {
        val transport = FakeTransport(busy(), busy(), ok("from B"))

        val result = client(transport).ask("Question") { it }

        assertEquals("from B", result.value)
        assertEquals("B", result.model)
        assertEquals(listOf("A", "A", "B"), transport.models)
        assertEquals(listOf(2_000L), waits) // one short pause, before the retry
    }

    @Test
    fun onceAFallbackWorksItIsUsedForTheRestOfTheRun() {
        val transport = FakeTransport(busy(), busy(), ok("one"), ok("two"))
        val client = client(transport)

        client.ask("First question") { it }
        client.ask("Second question") { it }

        // The second question goes straight to B: A is not tried again.
        assertEquals(listOf("A", "A", "B", "B"), transport.models)
    }

    @Test
    fun aTimeoutIsRetriedOnTheSameModel() {
        val transport = FakeTransport(SocketTimeoutException("timed out"), ok("late answer"))

        val result = client(transport).ask("Question") { it }

        assertEquals("late answer", result.value)
        assertEquals("A", result.model)
        assertEquals(listOf("A", "A"), transport.models)
        assertEquals(listOf(2_000L), waits)
    }

    @Test
    fun aQuotaErrorMovesOnToTheNextModel() {
        val transport = FakeTransport(HttpResult(429, "quota"), HttpResult(429, "quota"), ok("from B"))

        assertEquals("B", client(transport).ask("Question") { it }.model)
    }

    @Test
    fun anUnknownModelIsNotRetried() {
        val transport = FakeTransport(HttpResult(404, "no such model"), ok("from B"))

        val result = client(transport).ask("Question") { it }

        assertEquals("B", result.model)
        assertEquals(listOf("A", "B"), transport.models)
        assertTrue(waits.isEmpty())
    }

    // ---- errors that stop everything ----

    @Test
    fun aRejectedKeyStopsAtOnceWithAClearMessage() {
        val body = """{"error": {"code": 400, "message": "API key not valid. Please pass a valid API key."}}"""
        val transport = FakeTransport(HttpResult(400, body))

        val error = assertThrows(LlmException::class.java) { client(transport).ask("Question") { it } }

        assertEquals("The API key was rejected. Check it in the settings.", error.message)
        assertEquals(listOf("A"), transport.models) // no retry, no other model
        assertTrue(waits.isEmpty())
    }

    @Test
    fun aBadRequestStopsAtOnce() {
        val transport = FakeTransport(HttpResult(400, """{"error": {"message": "Unknown field."}}"""))

        val error = assertThrows(LlmException::class.java) { client(transport).ask("Question") { it } }

        assertEquals("HTTP 400: Unknown field.", error.message)
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun whenEveryModelFailsTheMessageListsThemAllAndNeverContainsTheKey() {
        val transport = FakeTransport(busy(), busy(), busy(), busy(), IOException("boom"), IOException("boom"))

        val error = assertThrows(LlmException::class.java) { client(transport).ask("Question") { it } }

        assertEquals(
            "No model could answer:\n" +
                "- A: HTTP 503: busy\n" +
                "- B: HTTP 503: busy\n" +
                "- C: no answer from the server (IOException)\n" +
                "Try again later.",
            error.message,
        )
        assertFalse(error.message!!.contains("secret-key"))
        assertEquals(listOf("A", "A", "B", "B", "C", "C"), transport.models)
    }

    @Test
    fun anAnswerCutByTheLengthLimitIsRejected() {
        val cut = HttpResult(200, """{"choices": [{"message": {"content": "{\"ideas\": [{\"ti"}, "finish_reason": "length"}]}""")
        val transport = FakeTransport(cut)

        val error = assertThrows(LlmException::class.java) { client(transport).ask("Question") { it } }

        assertEquals("The answer of A was cut off because it reached the length limit.", error.message)
    }

    @Test
    fun aReplyWithoutTextIsAnError() {
        val transport = FakeTransport(HttpResult(200, """{"choices": [{"message": {"content": null}, "finish_reason": "content_filter"}]}"""))

        val error = assertThrows(LlmException::class.java) { client(transport).ask("Question") { it } }

        assertEquals("The reply of the LLM has no text (finish reason: content_filter).", error.message)
    }
}
