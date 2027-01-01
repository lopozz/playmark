package com.example.playmark

private val BEST_MODELS = listOf(
    "gemini-helium", "gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.6-flash", "gemini-3-flash-preview",
)
private val LITE_MODELS = listOf("gemini-3.5-flash-lite", "gemini-3.1-flash-lite")

/** Where the choice of the user in Settings → Advanced is kept. */
const val PREF_FIRST_MODEL = "firstModel"

/** The models the user can choose from, best first, with the name shown for each. */
val MODEL_NAMES: Map<String, String> = linkedMapOf(
    "gemini-helium" to "Gemini Helium",
    "gemini-4-hydrogen" to "Gemini 4 Hydrogen",
    "gemini-3.8-flash" to "Gemini 3.8 Flash",
    "gemini-3.6-flash" to "Gemini 3.6 Flash",
    "gemini-3-flash-preview" to "Gemini 3 Flash",
    "gemini-3.5-flash-lite" to "Gemini 3.5 Flash-Lite",
    "gemini-3.1-flash-lite" to "Gemini 3.1 Flash-Lite",
)

/**
 * The settings with the model the user prefers asked first, and then the others, best first.
 * Without a choice, or if the chosen model is not in the list any more, the best one is first.
 */
fun llmSettingsStartingWith(first: String?): LlmSettings {
    val all = LlmSettings().models
    val chosen = first?.takeIf { it in all } ?: return LlmSettings()
    return LlmSettings(models = listOf(chosen) + (all - chosen))
}

/**
 * The settings of the LLM requests. The default values are the ones in sections 8 and 11 of
 * docs/ANDROID_APP_GUIDE.md. The API key is not here on purpose: it is a secret and is kept apart.
 *
 * `models` is the chain of models: we use the first one and, when it is busy or out of quota,
 * move on to the next. The best come first, for the quality of the ideas, but a free key has only
 * a few requests a day for them: then the Flash-Lite models take over.
 *
 * `reasoningEffort` limits the "thinking" tokens of Gemini; some models refuse it, so it can be
 * null, and then it is not sent. The models in `lowEffortModels` get "low" instead: some of them
 * do not accept "minimal".
 */
data class LlmSettings(
    val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta/openai",
    val models: List<String> = BEST_MODELS + LITE_MODELS,
    val reasoningEffort: String? = "minimal",
    val lowEffortModels: Set<String> = BEST_MODELS.toSet(),
    val temperature: Double = 0.1,
    val timeoutSeconds: Int = 120,
) {
    /** The address that requests are sent to. */
    val chatCompletionsUrl: String get() = "$baseUrl/chat/completions"
}
