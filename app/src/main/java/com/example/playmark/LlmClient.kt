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
    /** Readable answers of an earlier try: they are not asked again. */
    private val cache: AnswerCache? = null,
    /** Told each answer that could not be understood, with the model that gave it. */
    private val onBadAnswer: (String, String) -> Unit = { _, _ -> },
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
) {
    init {
        require(settings.models.isNotEmpty()) { "At least one model is needed." }
    }

    // Once a fallback model works, we keep using it for the rest of the run.
    @Volatile private var modelIndex = 0

    /**
     * Asks and reads the answer with `parse`. A model now and then writes an answer that cannot be
     * understood: it is asked again, and the third time the next model is asked.
     */
    fun <T> ask(prompt: String, parse: (String) -> T): LlmResult<T> {
        cache?.get(prompt)?.let { cached ->
            runCatching { return LlmResult(parse(cached.content), cached.model) }
        }

        var first = modelIndex
        var attempt = 1
        while (true) {
            // The third try is only for this request: it does not change the model of the others.
            val answer = askTheModels(prompt, first, keep = attempt < ANSWER_ATTEMPTS)
            try {
                val value = parse(answer.content)
                cache?.put(prompt, answer.model, answer.content)
                return LlmResult(value, answer.model)
            } catch (error: Exception) {
                if (error !is InvalidAnswerException && error !is InvalidChaptersException) throw error
                onBadAnswer(answer.model, answer.content)
                if (attempt == ANSWER_ATTEMPTS) throw error
                attempt++
                val used = settings.models.indexOf(answer.model)
                first = if (attempt == ANSWER_ATTEMPTS) minOf(used + 1, settings.models.lastIndex) else used
            }
        }
    }

    /** Tries the models of the chain, from the current one, until one answers. */
    private fun askTheModels(prompt: String, first: Int, keep: Boolean): ModelAnswer {
        val failures = mutableListOf<ModelFailure>()

        for (index in first until settings.models.size) {
            val model = settings.models[index]
            try {
                val content = askOneModel(model, prompt)
                if (keep) synchronized(this) { modelIndex = maxOf(modelIndex, index) }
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
    private fun askOneModel(model: String, prompt: String): String {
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
                if (reply.wasCutOff) {
                    throw LlmException("The answer of $model was cut off because it reached the length limit.")
                }
                return reply.content
            }

            val problem = describeHttpError(result.code, result.body)
            // A model may refuse a setting that the others accept: the next one may work.
            if (result.code == 400 && !isKeyProblem(result.code, result.body)) {
                throw ModelUnavailableException(problem)
            }
            // For a bad key and the like, another model would fail in the same way.
            if (!shouldTryNextModel(result.code)) throw LlmException(problem)

            lastProblem = problem
            // An unknown model (404) will still be unknown a moment later: do not retry it.
            if (result.code == 404) break
            // A used up quota rarely comes back in two seconds: go on, if there is a next model.
            if (result.code == 429 && model != settings.models.last()) break
        }
        throw ModelUnavailableException(lastProblem)
    }

    private companion object {
        const val ANSWER_ATTEMPTS = 3
        const val MAX_ATTEMPTS = 2 // the first try and one retry
        const val RETRY_PAUSE_MS = 2_000L
    }
}
