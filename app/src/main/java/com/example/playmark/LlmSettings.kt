package com.example.playmark

/**
 * The settings of the LLM requests. The default values are the ones in sections 8 and 11 of
 * docs/ANDROID_APP_GUIDE.md. The API key is not here on purpose: it is a secret and is kept apart.
 *
 * `models` is the chain of models: we use the first one and, when it is busy or out of quota,
 * move on to the next. `reasoningEffort` limits the "thinking" tokens of Gemini; some models
 * refuse it, so it can be null, and then it is not sent.
 */
data class LlmSettings(
    val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta/openai",
    val models: List<String> = listOf("gemini-3.1-flash-lite", "gemini-3.5-flash-lite", "gemini-2.5-flash-lite"),
    val reasoningEffort: String? = "minimal",
    val temperature: Double = 0.1,
    val timeoutSeconds: Int = 120,
) {
    /** The address that requests are sent to. */
    val chatCompletionsUrl: String get() = "$baseUrl/chat/completions"
}
