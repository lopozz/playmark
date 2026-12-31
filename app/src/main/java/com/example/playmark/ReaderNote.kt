package com.example.playmark

/** One piece of a note, as the reader shows it. */
sealed interface NoteBlock {
    data class Text(val text: String) : NoteBlock

    /** A quote from the video, with the second where it starts. */
    data class Quote(val seconds: Int, val text: String) : NoteBlock
}

/**
 * A saved note ready to be shown: its title, its blocks in order, and the original Markdown to copy.
 * [folder] and [fileName] say which saved note it is, so that it can be changed or deleted.
 */
data class ReaderNote(
    val title: String,
    val blocks: List<NoteBlock>,
    val markdown: String,
    val folder: String,
    val fileName: String,
) {
    /** The text of the idea, without its quotes. */
    val description: String get() = blocks.filterIsInstance<NoteBlock.Text>().joinToString(" ") { it.text }
}

/** True for a line that quotes the video, like "> [🎥](https://www.youtube.com/watch?v=ID&t=34s) words". */
internal fun isQuoteLine(line: String): Boolean = quoteLine.matches(line)

private val quoteLine = Regex("""> \[🎥\]\(https://www\.youtube\.com/watch\?v=[\w-]{11}&t=(\d+)s\) (.*)""")

/**
 * Reads the Markdown of a saved note (see `formatNote`): the first line is the title, then comes
 * the header, then a "---", then the body up to the next "---". Blank lines do not matter.
 */
fun parseNote(note: NoteFile): ReaderNote {
    val lines = note.text.lines()
    val body = lines.dropWhile { it != "---" }.drop(1).takeWhile { it != "---" }.filter { it.isNotBlank() }
    val blocks = body.map { line ->
        val match = quoteLine.matchEntire(line)
        if (match == null) NoteBlock.Text(line)
        else NoteBlock.Quote(match.groupValues[1].toInt(), match.groupValues[2])
    }
    return ReaderNote(lines.first { it.isNotBlank() }, blocks, note.text, note.chapterFolder, note.fileName)
}

/** "5_Defining_the_Nature" becomes "Defining the Nature": the folder name without its number. */
fun chapterTitle(folder: String) = folder.substringAfter('_').replace('_', ' ')

/** The length of a video: "10:12", or "1:02:05" from one hour on. */
fun videoLength(seconds: Int): String =
    if (seconds < 3600) clockTime(seconds)
    else "%d:%02d:%02d".format(java.util.Locale.ROOT, seconds / 3600, seconds / 60 % 60, seconds % 60)

/** 94 seconds become "1:34". */
fun clockTime(seconds: Int): String = "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)
