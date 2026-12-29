package com.example.playmark

import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class SavedVideo(val id: String, val title: String, val count: Int)

// One private archive per video. Publish only after all Markdown files are written.
class NoteLibrary(private val directory: File) {
    private fun archive(id: String): File {
        require(Regex("[A-Za-z0-9_-]{11}").matches(id))
        return File(directory, "$id.zip")
    }

    fun save(id: String, title: String, notes: List<NoteFile>) {
        require(notes.isNotEmpty())
        val target = archive(id)
        directory.mkdirs()
        val temp = File.createTempFile("notes", ".tmp", directory)
        try {
            ZipOutputStream(temp.outputStream().buffered()).use { zip ->
                zip.setComment(title.take(512))
                for (note in notes) {
                    val entry = ZipEntry("${note.chapterFolder}/${note.fileName}")
                    note.marker?.let { entry.comment = "${it.millis} ${it.title}" }
                    zip.putNextEntry(entry)
                    zip.write(note.text.encodeToByteArray())
                    zip.closeEntry()
                }
            }
            if (!temp.renameTo(target)) throw IOException("Could not save notes in Playmark.")
        } finally {
            temp.delete()
        }
    }

    fun videos(): List<SavedVideo> = directory.listFiles().orEmpty()
        .filter { it.extension == "zip" }
        .sortedByDescending { it.lastModified() }
        .map { file ->
            val id = file.nameWithoutExtension
            try {
                ZipFile(file).use { SavedVideo(id, it.comment ?: id, it.size()) }
            } catch (_: IOException) {
                SavedVideo(id, "Could not read $id", 0)
            }
        }

    /**
     * Changes the notes of a video: [change] gets all of them and gives back the new list (see NoteEdits.kt).
     * The video keeps its title and its place in the library. If no note is left, the video is deleted.
     * Returns how many notes are left.
     */
    fun rewrite(id: String, change: (List<NoteFile>) -> List<NoteFile>): Int {
        val file = archive(id)
        val title = ZipFile(file).use { it.comment ?: id }
        val modified = file.lastModified()
        val notes = change(read(id))
        if (notes.isEmpty()) {
            file.delete()
            return 0
        }
        save(id, title, notes)
        archive(id).setLastModified(modified)
        return notes.size
    }

    /** Deletes all the notes of a video. */
    fun delete(id: String) {
        archive(id).delete()
    }

    fun read(id: String): List<NoteFile> = ZipFile(archive(id)).use { zip ->
        zip.entries().asSequence().map { entry ->
            val text = updateSavedNote(zip.getInputStream(entry).bufferedReader().use { it.readText() })
            val marker = entry.comment?.let { comment ->
                comment.substringBefore(' ').toLongOrNull()?.let { VideoMarker(comment.substringAfter(' '), it) }
            }
            NoteFile(entry.name.substringBefore('/'), entry.name.substringAfter('/'), text, marker)
        }.toList()
    }
}
