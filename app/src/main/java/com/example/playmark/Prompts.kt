package com.example.playmark

// Fills in the prompt templates. This follows section 10 of docs/ANDROID_APP_GUIDE.md.
//
// The templates themselves are text files in app/src/main/res/raw (chapters_prompt.txt and
// ideas_prompt.txt) so that they can be edited without touching the code. They contain the
// placeholders {transcript} and {title}. The templates also contain real curly braces (the
// JSON example), so we replace only these two exact words and leave every other brace alone.

// Both braces of each placeholder are escaped. Android's regex engine refuses a bare "}", while
// the Java of our unit tests accepts it: a mistake here passes the tests and crashes the app.
private val placeholder = Regex("""\{title\}|\{transcript\}""")

/** The prompt that asks the LLM to split a whole video into chapters. */
fun fillChaptersPrompt(template: String, transcript: String): String {
    return fillPlaceholders(template, mapOf("{transcript}" to transcript))
}

/** The prompt that asks the LLM for the ideas of one chapter. */
fun fillIdeasPrompt(template: String, chapterTitle: String, chapterText: String): String {
    return fillPlaceholders(template, mapOf("{title}" to chapterTitle, "{transcript}" to chapterText))
}

/**
 * Replaces each placeholder in one pass over the template. That way, a value that happens
 * to contain the text "{title}" (a transcript can contain anything) is never replaced again.
 */
private fun fillPlaceholders(template: String, values: Map<String, String>): String {
    return placeholder.replace(template) { match -> values[match.value] ?: match.value }
}
