package com.example.playmark

// Changes to the saved notes of a video. Each function takes all the notes and gives back the new
// list, without touching the files: NoteLibrary.rewrite saves the result.

/** The same notes without one note. */
fun withoutNote(notes: List<NoteFile>, folder: String, fileName: String): List<NoteFile> =
    notes.filterNot { it.chapterFolder == folder && it.fileName == fileName }

/** The same notes without a chapter and all its notes. */
fun withoutChapter(notes: List<NoteFile>, folder: String): List<NoteFile> =
    notes.filterNot { it.chapterFolder == folder }

/**
 * A chapter with a new title. Its folder is named "{number}_{title}": the number stays (it says the
 * place of the chapter), the title part is replaced.
 */
fun withChapterRenamed(notes: List<NoteFile>, folder: String, newTitle: String): List<NoteFile> {
    val number = folder.substringBefore('_').toIntOrNull() ?: return notes
    val newFolder = chapterFolderName(number, oneLine(newTitle))
    return notes.map { if (it.chapterFolder == folder) it.copy(chapterFolder = newFolder, marker = it.marker?.copy(title = oneLine(newTitle))) else it }
}

/**
 * A note with a new title and description. The text changes, and so does the file name, because it
 * contains the title ("{number}_{title}.md"): the number stays.
 */
fun withNoteEdited(
    notes: List<NoteFile>, folder: String, fileName: String, newTitle: String, newDescription: String,
): List<NoteFile> {
    val number = fileName.substringBefore('_').toIntOrNull() ?: return notes
    return notes.map { note ->
        if (note.chapterFolder != folder || note.fileName != fileName) note
        else note.copy(
            fileName = noteFileName(number, oneLine(newTitle)),
            text = editedNoteText(note.text, newTitle, newDescription),
        )
    }
}

/**
 * The Markdown of a note with another title (written in lower case, like all the titles) and another
 * description. The date, the status, the tags, the quotes and the references stay as they are.
 */
fun editedNoteText(text: String, newTitle: String, newDescription: String): String {
    val lines = text.lines().filter { it.isNotBlank() }
    val headerEnd = lines.indexOf("---")
    if (headerEnd < 0) return text
    val bodyEnd = lines.withIndex().indexOfFirst { (index, line) -> index > headerEnd && line == "---" }
    if (bodyEnd < 0) return text

    val title = oneLine(newTitle).lowercase()
    val header = listOf(title) + lines.subList(1, headerEnd + 1)
    val quotes = lines.subList(headerEnd + 1, bodyEnd).filter(::isQuoteLine)
    val footer = lines.drop(bodyEnd)
    return spaceMarkdown((header + oneLine(newDescription) + quotes + footer).joinToString("\n"))
}

/** A text on one line: line breaks and repeated spaces become one space. */
private fun oneLine(text: String) = text.trim().replace(Regex("\\s+"), " ")
