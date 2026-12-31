package com.example.playmark

import kotlinx.serialization.json.*

// The line of a sentence in the transcript sent to the LLM: "[12] text".
private val sentenceLine = Regex("""(?m)^\[(\d+)\]""")

/**
 * The chapters of a dataset example as ranges of sentences, for training:
 * [{"title": "...", "start": 0, "end": 22}, ...], both ids included.
 *
 * `input` is the text with the numbered transcript and `output` the answer with the chapter
 * starts. A chapter ends where the next one begins, the last one at the last sentence.
 * Returns null if the answer cannot be used.
 */
fun chapterSegments(input: String, output: String): String? {
    val last = sentenceLine.findAll(input).lastOrNull()?.groupValues?.get(1)?.toInt() ?: return null
    val chapters = try {
        parseChaptersAnswer(output)
    } catch (_: InvalidAnswerException) {
        return null
    }
    val starts = chapters.map { it.start }
    if (starts.any { it !in 0..last } || starts.distinct().size != starts.size) return null
    return buildJsonArray {
        chapters.forEachIndexed { index, chapter ->
            addJsonObject {
                put("title", chapter.title)
                put("start", chapter.start)
                put("end", if (index == chapters.lastIndex) last else chapters[index + 1].start - 1)
            }
        }
    }.toString()
}
