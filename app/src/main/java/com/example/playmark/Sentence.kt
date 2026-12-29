package com.example.playmark

/**
 * One sentence of a video's captions, with the time it is spoken.
 *
 * `start` and `end` are text in the format "HH:MM:SS.mmm", for example "00:00:23.100".
 * (See section 3 of docs/ANDROID_APP_GUIDE.md.)
 *
 * A sentence has no id field on purpose: its id is its position in the list of sentences,
 * counting from 0. Chapters and references point to sentences by that position.
 */
data class Sentence(
    val text: String,
    val start: String,
    val end: String,
)
