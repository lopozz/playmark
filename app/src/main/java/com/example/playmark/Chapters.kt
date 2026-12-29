package com.example.playmark

// Checks the chapter start ids and cuts the transcript into chapters.
// This follows section 6 of docs/ANDROID_APP_GUIDE.md.

/**
 * Where a chapter begins: its title and the id of its first sentence.
 * It comes from YouTube's chapters or from the LLM.
 */
data class ChapterStart(val title: String, val start: Int)

/**
 * One chapter of the video.
 *
 * `start` and `end` are sentence ids (positions in the sentence list); both are included.
 * `startTime` is when the first sentence starts and `endTime` is when the last sentence ends,
 * as "HH:MM:SS.mmm" text. `sentenceTexts` are the texts of the sentences of the chapter.
 */
data class Chapter(
    val title: String,
    val start: Int,
    val end: Int,
    val startTime: String,
    val endTime: String,
    val sentenceTexts: List<String>,
    val youtubeStartMillis: Long? = null,
)

/** Thrown when the chapters we were given (by YouTube or by the LLM) cannot be used. */
class InvalidChaptersException(message: String) : Exception(message)

/**
 * Checks the chapter starts and cuts the sentences into chapters.
 *
 * The chapters can come in any order: they are sorted by start id.
 * Chapter i ends where chapter i+1 begins; the last one ends at the last sentence.
 * Sentences before the first chapter, if it does not start at 0, belong to no chapter.
 *
 * Throws InvalidChaptersException, with a clear message, if the starts cannot be used.
 */
fun cutIntoChapters(chapterStarts: List<ChapterStart>, sentences: List<Sentence>): List<Chapter> {
    validateChapterStarts(chapterStarts, sentences.size)

    val sortedStarts = chapterStarts.sortedBy { it.start }

    val chapters = mutableListOf<Chapter>()
    for ((index, chapterStart) in sortedStarts.withIndex()) {
        val start = chapterStart.start
        val isLast = index == sortedStarts.lastIndex
        val end = if (isLast) sentences.lastIndex else sortedStarts[index + 1].start - 1

        chapters.add(
            Chapter(
                title = chapterStart.title,
                start = start,
                end = end,
                startTime = sentences[start].start,
                endTime = sentences[end].end,
                sentenceTexts = sentences.subList(start, end + 1).map { it.text },
            ),
        )
    }
    return chapters
}

/**
 * The starts come from an LLM or from YouTube, so they can be wrong. We refuse them if:
 * there are no chapters, or a start is not a real sentence, or two chapters start at the
 * same sentence (that would make an empty chapter).
 */
private fun validateChapterStarts(chapterStarts: List<ChapterStart>, sentenceCount: Int) {
    if (chapterStarts.isEmpty()) {
        throw InvalidChaptersException("The chapter list is empty.")
    }
    for (chapterStart in chapterStarts) {
        val id = chapterStart.start
        if (id < 0 || id >= sentenceCount) {
            throw InvalidChaptersException(
                "Chapter start id $id is outside the transcript (valid ids are 0 to ${sentenceCount - 1}).",
            )
        }
    }
    val duplicate = chapterStarts.groupingBy { it.start }.eachCount().entries.firstOrNull { it.value > 1 }
    if (duplicate != null) {
        throw InvalidChaptersException("Two chapters start at the same sentence (id ${duplicate.key}).")
    }
}
