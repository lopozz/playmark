package com.example.playmark

import java.io.IOException

// Asks the LLM and handles busy servers, retries, fallback models.
// This follows section 8 of docs/ANDROID_APP_GUIDE.md.

/** The result of a question: the parsed answer and the model that gave it. */
class LlmResult<T>(val value: T, val model: String)

// A model that is busy, out of quota or unknown: we can try the next one.
private class ModelUnavailableException(message: String) : Exception(message)

private class ModelAnswer(val model: String, val content: String)

/**
 * Chapter requests share the fallback model. Each request has its own retry state.
 * It does network work, so it must not be called from the main (UI) thread.
 *
 * `pause` is what waits between a failed request and its retry. The tests replace it with a
 * function that does not wait.
 */
class LlmClient(
    private val apiKey: String,
    private val settings: LlmSettings = LlmSettings(),
    private val transport: LlmTransport = HttpLlmTransport(),
    private val onReply: (Int?, String, String, LlmReply) -> Unit = { _, _, _, _ -> },
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
) {
    init {
        require(settings.models.isNotEmpty()) { "At least one model is needed." }
    }

    // Once a fallback model works, we keep using it for the rest of the run.
    @Volatile private var modelIndex = 0

    fun <T> ask(prompt: String, chapterIndex: Int? = null, parse: (String) -> T): LlmResult<T> {
        val answer = askTheModels(prompt, chapterIndex)
        return LlmResult(parse(answer.content), answer.model)
    }

    /** Tries the models of the chain, from the current one, until one answers. */
    private fun askTheModels(prompt: String, chapterIndex: Int?): ModelAnswer {
        val failures = mutableListOf<ModelFailure>()

        for (index in modelIndex until settings.models.size) {
            val model = settings.models[index]
            try {
                val content = askOneModel(model, prompt, chapterIndex)
                synchronized(this) { modelIndex = maxOf(modelIndex, index) }
                return ModelAnswer(model, content)
            } catch (error: ModelUnavailableException) {
                failures.add(ModelFailure(model, error.message ?: "unavailable"))
            }
        }
        throw LlmException(describeAllModelsFailed(failures))
    }

    /**
     * Asks one model, with one retry. Returns the answer text.
     * Throws ModelUnavailableException when the next model may work, and LlmException
     * when nothing would help (a bad key, a bad request, a cut answer).
     */
    private fun askOneModel(model: String, prompt: String, chapterIndex: Int?): String {
        val body = buildRequestJson(settings, model, prompt)
        var lastProblem = "no answer"

        for (attempt in 1..MAX_ATTEMPTS) {
            if (attempt > 1) pause(RETRY_PAUSE_MS)

            val result = try {
                transport.post(settings.chatCompletionsUrl, apiKey, body, settings.timeoutSeconds)
            } catch (error: IOException) {
                // No network, or the server did not answer in time.
                lastProblem = "no answer from the server (${error.javaClass.simpleName})"
                continue
            }

            if (result.code == 200) {
                val reply = parseReply(result.body)
                // Record the exact model text before validation or display formatting.
                onReply(chapterIndex, prompt, model, reply)
                if (reply.wasCutOff) {
                    throw LlmException("The answer of $model was cut off because it reached the length limit.")
                }
                return reply.content
            }

            val problem = describeHttpError(result.code, result.body)
            // For 400, 401 and the like, another model would fail in the same way.
            if (!shouldTryNextModel(result.code)) throw LlmException(problem)

            lastProblem = problem
            // An unknown model (404) will still be unknown a moment later: do not retry it.
            if (result.code == 404) break
        }
        throw ModelUnavailableException(lastProblem)
    }

    private companion object {
        const val MAX_ATTEMPTS = 2 // the first try and one retry
        const val RETRY_PAUSE_MS = 2_000L
    }
}
