package com.example.playmark

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipException

class NoteLibraryTest {
    @get:Rule val folder = TemporaryFolder()
    private val id = "ffr7wcQh8os"
    private val notes = listOf(
        NoteFile("0_Intro", "0_first.md", "Caffè 🎥\n"),
        NoteFile("1_Next", "10_last.md", "second\n"),
    )

    @Test fun reopensMarkdownInOrderAndKeepsOtherVideosWhenRegenerating() {
        val library = NoteLibrary(folder.root)
        library.save(id, "Caffè", notes)
        library.save("abcdefghijk", "Other", notes)
        val reopened = NoteLibrary(folder.root)
        assertEquals(notes, reopened.read(id))
        assertTrue(reopened.videos().contains(SavedVideo(id, "Caffè", 2)))
        reopened.save(id, "New", notes.take(1))
        assertEquals(2, reopened.videos().size)
        assertEquals(notes.take(1), reopened.read(id))
        assertEquals(notes, reopened.read("abcdefghijk"))
    }

    @Test fun damagedArchiveDoesNotBlockOtherVideos() {
        val library = NoteLibrary(folder.root)
        library.save(id, "Original", notes)
        folder.newFile("abcdefghijk.zip").writeText("incomplete")
        assertTrue(library.videos().contains(SavedVideo(id, "Original", 2)))
        assertEquals(notes, library.read(id))
    }

    @Test fun interruptedReplacementKeepsThePreviousNotes() {
        val library = NoteLibrary(folder.root)
        library.save(id, "Original", notes)
        assertThrows(ZipException::class.java) { library.save(id, "Broken", notes + notes.first()) }
        assertEquals(notes, library.read(id))
        assertEquals(listOf(SavedVideo(id, "Original", 2)), library.videos())
    }

    @Test fun youtubeTitlesAndTimesSurviveSavingAndRenaming() {
        val library = NoteLibrary(folder.root)
        val original = notes.first().copy(marker = VideoMarker("Intro: A / B", 323150))
        library.save(id, "Title", listOf(original))
        assertEquals(original.marker, library.read(id).single().marker)
        library.rewrite(id) { withChapterRenamed(it, original.chapterFolder, "New title") }
        assertEquals(VideoMarker("New title", 323150), library.read(id).single().marker)
    }
}
