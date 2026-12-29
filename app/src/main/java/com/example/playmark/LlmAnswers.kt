package com.example.playmark

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

// Reads the answers of the LLM. This follows sections 5.2 and 7 of docs/ANDROID_APP_GUIDE.md.
// The LLM is asked for JSON but is not always tidy, so we are careful and give clear errors.

/** One idea of a chapter: a short title and a one-sentence description. */
data class Idea(val title: String, val description: String)

/** Thrown when the answer of the LLM cannot be used. The message says why. */
class InvalidAnswerException(message: String) : Exception(message)

/**
 * Reads the answer to the "chapters" request: {"chapters": [{"title": "...", "start": 12}, ...]}.
 * The result is sorted by start id. An empty list, or a chapter without title or start, is an error.
 */
fun parseChaptersAnswer(answer: String): List<ChapterStart> {
    val root = extractJsonObject(answer)
    val items = root["chapters"] as? JsonArray
        ?: throw InvalidAnswerException("The answer has no 'chapters' list.")
    if (items.isEmpty()) {
        throw InvalidAnswerException("The answer has an empty 'chapters' list.")
    }

    val chapterStarts = items.map { item ->
        val chapter = item as? JsonObject
            ?: throw InvalidAnswerException("A chapter in the answer is not an object.")
        val title = (chapter["title"] as? JsonPrimitive)?.contentOrNull
            ?: throw InvalidAnswerException("A chapter in the answer has no 'title'.")
        val start = (chapter["start"] as? JsonPrimitive)?.intOrNull
            ?: throw InvalidAnswerException("The chapter '$title' has no valid 'start'.")
        ChapterStart(title, start)
    }
    return chapterStarts.sortedBy { it.start }
}

/**
 * Reads the answer to the "ideas" request: {"ideas": [{"title": "...", "description": "..."}]}.
 * A missing 'ideas' field is an error, but an empty list is fine: it is how the LLM says that
 * a chapter (for example an advertisement) has no ideas.
 *
 * Titles become file names, so every "*" and "." is removed from them. An idea whose title or
 * description is empty after cleaning is dropped.
 */
fun parseIdeasAnswer(answer: String): List<Idea> {
    val root = extractJsonObject(answer)
    val items = root["ideas"] as? JsonArray
        ?: throw InvalidAnswerException("The answer has no 'ideas' list.")

    val ideas = mutableListOf<Idea>()
    for (item in items) {
        val idea = item as? JsonObject ?: continue
        val title = (idea["title"] as? JsonPrimitive)?.contentOrNull ?: ""
        val description = (idea["description"] as? JsonPrimitive)?.contentOrNull ?: ""

        val cleanTitle = title.replace("*", "").replace(".", "").trim()
        val cleanDescription = description.trim()
        if (cleanTitle.isNotEmpty() && cleanDescription.isNotEmpty()) {
            ideas.add(Idea(cleanTitle, cleanDescription))
        }
    }
    return ideas
}

/**
 * Models sometimes wrap the JSON in markdown fences or add text around it, so we take
 * everything from the first "{" to the last "}" and read that.
 */
private fun extractJsonObject(answer: String): JsonObject {
    val first = answer.indexOf('{')
    val last = answer.lastIndexOf('}')
    if (first == -1 || last < first) {
        throw InvalidAnswerException("The answer contains no JSON object.")
    }

    return try {
        Json.parseToJsonElement(answer.substring(first, last + 1)) as? JsonObject
            ?: throw InvalidAnswerException("The answer is not a JSON object.")
    } catch (error: IllegalArgumentException) {
        // The JSON library reports bad JSON with this kind of error.
        throw InvalidAnswerException("The answer is not valid JSON: ${error.message?.lineSequence()?.first()}")
    }
}
