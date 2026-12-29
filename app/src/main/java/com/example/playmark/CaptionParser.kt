package com.example.playmark

import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

// Turns YouTube captions (json3 format) into a list of timed sentences.
// A sentence ends with ".", "!" or "?", optionally followed by closing quotes or brackets.
private val sentenceEnd = Regex("""[.!?]["')\]]*$""")

// A small piece of caption text and the moment (in milliseconds) it is spoken.
// `startsEvent` is true for the first piece of a caption event (a caption line shown on screen).
private class Fragment(val text: String, val timeMs: Long, val startsEvent: Boolean)

/**
 * Reads the json3 text of a video's captions and returns its sentences, in order.
 * The position of a sentence in the returned list is its sentence id.
 */
fun parseCaptions(json3: String): List<Sentence> {
    val fragments = readFragments(json3)
    return buildSentences(fragments)
}

/**
 * Step A: read the JSON and flatten it into a simple list of fragments.
 * Each event has several "segs"; the time of a seg is the event's start plus the seg's offset.
 */
private fun readFragments(json3: String): List<Fragment> {
    val root = Json.parseToJsonElement(json3).jsonObject
    val events = root["events"]?.jsonArray ?: return emptyList()

    val fragments = mutableListOf<Fragment>()
    for (event in events) {
        val eventObject = event.jsonObject
        val eventStartMs = eventObject["tStartMs"]?.jsonPrimitive?.longOrNull ?: 0L
        // Some events have no "segs" at all; there is nothing to read in them.
        val segs = eventObject["segs"]?.jsonArray ?: continue

        var first = true
        for (seg in segs) {
            val segObject = seg.jsonObject
            val text = segObject["utf8"]?.jsonPrimitive?.contentOrNull ?: ""
            if (text.isEmpty()) continue
            val offsetMs = segObject["tOffsetMs"]?.jsonPrimitive?.longOrNull ?: 0L
            fragments.add(Fragment(text, eventStartMs + offsetMs, startsEvent = first))
            first = false
        }
    }
    return fragments
}

private const val MIN_WORDS = 12
private const val MAX_WORDS = 30
private val wordPattern = Regex("""\S+""")

private data class Word(val text: String, val start: Long, val end: Long, val individuallyTimed: Boolean)

// A manual caption may put a whole line at one timestamp. Its duration is not a word gap.
private fun timedWords(fragments: List<Fragment>): List<Word> {
    val words = mutableListOf<Word>()
    var separated = true
    for (fragment in fragments) {
        val text = fragment.text
        val single = text.trim().none { it.isWhitespace() }
        for (match in wordPattern.findAll(text)) {
            if (!separated && !fragment.startsEvent && match.range.first == 0) {
                val previous = words.removeAt(words.lastIndex)
                words.add(previous.copy(text = previous.text + match.value, end = fragment.timeMs))
            } else {
                words.add(Word(match.value, fragment.timeMs, fragment.timeMs, single))
            }
        }
        separated = text.last().isWhitespace()
    }
    return words
}

private fun buildSentences(fragments: List<Fragment>): List<Sentence> {
    val words = timedWords(fragments)
    val sentences = mutableListOf<Sentence>()
    var start = 0
    while (start < words.size) {
        val end = sentenceEndIndex(words, start)
        val text = words.subList(start, end).joinToString(" ") { it.text }
        sentences.add(Sentence(text, formatTime(words[start].start), formatTime(words[end - 1].end)))
        start = end
    }
    return sentences
}

// Keep a complete sentence whenever it fits. Only long stretches need a timing fallback.
private fun sentenceEndIndex(words: List<Word>, start: Int): Int {
    val limit = minOf(start + MAX_WORDS, words.size)
    for (i in start until limit) {
        if (sentenceEnd.containsMatchIn(words[i].text)) return i + 1
    }
    if (limit == words.size) return limit

    var split = limit
    var largestGap = 0L
    for (boundary in start + MIN_WORDS..limit) {
        val before = words[boundary - 1]
        val after = words[boundary]
        if (!before.individuallyTimed || !after.individuallyTimed) continue
        val gap = after.start - before.start
        if (gap > 0 && gap >= largestGap) {
            largestGap = gap
            split = boundary
        }
    }
    return split
}

/** Formats milliseconds as "HH:MM:SS.mmm", for example 23100 becomes "00:00:23.100". */
internal fun formatTime(totalMs: Long): String {
    val hours = totalMs / 3_600_000
    val minutes = (totalMs % 3_600_000) / 60_000
    val seconds = (totalMs % 60_000) / 1_000
    val millis = totalMs % 1_000
    return "%02d:%02d:%02d.%03d".format(Locale.ROOT, hours, minutes, seconds, millis)
}
