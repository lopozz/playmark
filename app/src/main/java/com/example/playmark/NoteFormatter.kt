package com.example.playmark

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// Writes the text of the notes and decides in which folder and file each one goes.
// This follows section 12 of docs/ANDROID_APP_GUIDE.md.

// The movie-camera symbol in front of each quote (U+1F3A5), written as an escape so that
// it cannot be damaged by a text editor or a file encoding.
private const val VIDEO_ICON = "🎥"

private val creationTimeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)

/**
 * An idea together with its reference groups (step 5). A group is a list of consecutive
 * sentence ids; the note quotes them and links to the start of the first one.
 */
class IdeaWithReferences(val idea: Idea, val groups: List<List<Int>>)

/** A chapter and the ideas found in it. A chapter without ideas (an advertisement) has an empty list. */
class ChapterNotes(val chapter: Chapter, val ideas: List<IdeaWithReferences>)

/** One note to write: in which chapter folder, with which file name, and its text. */
data class NoteFile(
    val chapterFolder: String,
    val fileName: String,
    val text: String,
    val marker: VideoMarker? = null,
)

/**
 * Builds all the notes of a video, in order.
 *
 * Chapters are numbered from 0 for their folder, and that count includes the chapters without
 * ideas. Notes are numbered from 0 across the whole video: the number does not restart in
 * each chapter.
 */
fun buildNotes(
    videoId: String,
    chapters: List<ChapterNotes>,
    sentences: List<Sentence>,
    createdAt: LocalDateTime,
): List<NoteFile> {
    val notes = mutableListOf<NoteFile>()
    var noteNumber = 0

    for ((chapterIndex, chapterNotes) in chapters.withIndex()) {
        val folder = chapterFolderName(chapterIndex, chapterNotes.chapter.title)
        for (item in chapterNotes.ideas) {
            notes.add(
                NoteFile(
                    chapterFolder = folder,
                    marker = chapterNotes.chapter.youtubeStartMillis?.let { VideoMarker(chapterNotes.chapter.title, it) },
                    fileName = noteFileName(noteNumber, item.idea.title),
                    text = formatNote(item.idea, item.groups, sentences, videoId, createdAt),
                ),
            )
            noteNumber++
        }
    }
    return notes
}

/**
 * The text of one note (the fixed template of section 12):
 *  - the idea title in lower case, then the creation time, the status and an empty "Tags:";
 *  - the description of the idea;
 *  - one quote line for each reference group, with a link to the video at the start of the
 *    group's first sentence (whole seconds) and the group's sentences joined by spaces;
 *  - the link to the video, as the reference.
 * Every line is followed by a blank line (see [spaceMarkdown]).
 */
fun formatNote(
    idea: Idea,
    groups: List<List<Int>>,
    sentences: List<Sentence>,
    videoId: String,
    createdAt: LocalDateTime,
): String {
    val lines = mutableListOf(
        idea.title.lowercase(),
        createdAt.format(creationTimeFormat),
        "Status: #idea",
        "Tags:",
        "---",
        idea.description,
        "",
    )

    for (sentenceIds in groups) {
        require(sentenceIds.isNotEmpty()) { "A reference group cannot be empty." }
        val seconds = timeToSeconds(sentences[sentenceIds.first()].start)
        val quote = sentenceIds.joinToString(" ") { sentences[it].text }
        lines.add("> [$VIDEO_ICON](${videoLinkAt(videoId, seconds)}) $quote")
    }
    if (groups.isNotEmpty()) lines.add("")

    lines.add("---")
    lines.add("# References")
    lines.add("- ${canonicalVideoUrl(videoId)}")

    return spaceMarkdown(lines.joinToString("\n"))
}

/**
 * Puts one blank line between all the lines of a note, so that Markdown shows each line on its own.
 * Without it, the lines before a "---" become one big heading, and the quotes join into one paragraph.
 * It also fixes the notes saved before this rule, and does nothing to a note that is already spaced.
 * The text ends with one line break.
 */
fun spaceMarkdown(text: String): String =
    text.lines().filter { it.isNotBlank() }.joinToString("\n\n") + "\n"

/**
 * Brings a note saved by an older version to the current form: spaced lines (see [spaceMarkdown])
 * and an empty "Tags:" (older notes had a tag like "[[purpose]]-3").
 */
fun updateSavedNote(text: String): String =
    spaceMarkdown(text.replace(Regex("(?m)^Tags:.*$"), "Tags:"))
