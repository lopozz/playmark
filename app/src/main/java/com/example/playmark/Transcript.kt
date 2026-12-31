package com.example.playmark

import kotlinx.serialization.json.*

// The transcript of a video, kept with its notes so that a quote can be read in its context.

/** How many sentences make one paragraph on screen. */
private const val PARAGRAPH_SENTENCES = 5

/**
 * The sentences of a video and where its chapters start (`start` is a sentence id). The chapters
 * are in the order used to number the note folders; the list is empty if they are not known.
 * `durationSeconds` is the length of the video, if YouTube told it.
 */
data class Transcript(
    val sentences: List<Sentence>,
    val chapters: List<ChapterStart>,
    val durationSeconds: Int? = null,
)

/** A few sentences in a row. `chapter` is the index of the chapter that begins here, if one does. */
data class Paragraph(val sentences: IntRange, val chapter: Int?)

fun Transcript.paragraphs(): List<Paragraph> {
    val chapterAt = chapters.indices.associateBy { chapters[it].start }
    val result = mutableListOf<Paragraph>()
    var first = 0
    for (i in 1..sentences.size) {
        if (i == sentences.size || i in chapterAt || i - first == PARAGRAPH_SENTENCES) {
            result.add(Paragraph(first until i, chapterAt[first]))
            first = i
        }
    }
    return result
}

/**
 * The sentences that a quote of a note is made of, or null if they are not found. Two sentences can
 * start in the same second, so the text is compared too.
 */
fun Transcript.findQuote(seconds: Int, text: String): IntRange? {
    for (first in sentences.indices) {
        if (timeToSeconds(sentences[first].start) != seconds) continue
        var joined = sentences[first].text
        var last = first
        while (joined.length < text.length && last < sentences.lastIndex) {
            joined += " " + sentences[++last].text
        }
        if (joined == text) return first..last
    }
    return null
}

/** The whole transcript as text to paste elsewhere. `headings` are the titles of the chapters. */
fun Transcript.toText(videoTitle: String, videoId: String, headings: List<String>): String = buildString {
    append(videoTitle).append('\n').append(canonicalVideoUrl(videoId)).append('\n')
    for (paragraph in paragraphs()) {
        paragraph.chapter?.let { append("\n## ").append(headings[it]).append('\n') }
        append("\n[").append(clockTime(timeToSeconds(sentences[paragraph.sentences.first].start))).append("] ")
        append(paragraph.sentences.joinToString(" ") { sentences[it].text }).append('\n')
    }
}

fun Transcript.toJson(): String = buildJsonObject {
    putJsonArray("sentences") {
        for (s in sentences) addJsonArray { add(s.text); add(s.start); add(s.end) }
    }
    putJsonArray("chapters") {
        for (c in chapters) addJsonArray { add(c.title); add(c.start) }
    }
}.toString()

fun parseTranscript(json: String): Transcript {
    val root = Json.parseToJsonElement(json).jsonObject
    return Transcript(
        root.getValue("sentences").jsonArray.map {
            val (text, start, end) = it.jsonArray.map { value -> value.jsonPrimitive.content }
            Sentence(text, start, end)
        },
        root.getValue("chapters").jsonArray.map {
            val (title, start) = it.jsonArray.map { value -> value.jsonPrimitive }
            ChapterStart(title.content, start.int)
        },
    )
}
