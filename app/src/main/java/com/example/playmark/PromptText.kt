package com.example.playmark

// Builds the transcript text that we send to the LLM.
// This follows sections 5.2 and 7 of docs/ANDROID_APP_GUIDE.md.

// Filler words such as "uh", "um", "uhm", "erm", with an optional comma or full stop after them.
// "\b" means "a word boundary", so "umbrella" is not touched.
private val fillerWords = Regex("""\b(?:uh+|um+|uhm|erm)\b[,.]?\s*""", RegexOption.IGNORE_CASE)

/** Removes the filler words from a text and trims it. The result can be empty. */
fun removeFillers(text: String): String {
    return fillerWords.replace(text, "").trim()
}

/**
 * The whole transcript, for the request that asks the LLM to find the chapters:
 * one line "[id] text" for each sentence. The id is the real position of the sentence, so a
 * sentence that is only fillers is left out and its id is simply missing.
 */
fun buildTranscriptForChapters(sentences: List<Sentence>): String {
    val lines = mutableListOf<String>()
    for ((id, sentence) in sentences.withIndex()) {
        val text = removeFillers(sentence.text)
        if (text.isNotEmpty()) {
            lines.add("[$id] $text")
        }
    }
    return lines.joinToString("\n")
}

/**
 * The text of one chapter, for the request that asks the LLM for its ideas:
 * the sentences without fillers, joined by single spaces. Only this chapter's text is sent.
 */
fun buildChapterText(chapter: Chapter): String {
    return chapter.sentenceTexts
        .map { removeFillers(it) }
        .filter { it.isNotEmpty() }
        .joinToString(" ")
}
