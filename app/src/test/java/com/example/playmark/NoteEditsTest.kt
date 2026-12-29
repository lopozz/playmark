package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NoteEditsTest {
    private fun noteText(title: String, description: String) = spaceMarkdown(
        """
        $title
        2026-12-13 18:56:48
        Status: #idea
        Tags:
        ---
        $description
        > [🎥](https://www.youtube.com/watch?v=LZlkYPlS5s0&t=34s) First quote.
        > [🎥](https://www.youtube.com/watch?v=LZlkYPlS5s0&t=94s) Second quote.
        ---
        # References
        - https://www.youtube.com/watch?v=LZlkYPlS5s0
        """.trimIndent(),
    )

    private val notes = listOf(
        NoteFile("0_Intro", "0_alpha.md", noteText("alpha", "About alpha.")),
        NoteFile("0_Intro", "1_beta.md", noteText("beta", "About beta.")),
        NoteFile("1_Closing", "2_gamma.md", noteText("gamma", "About gamma.")),
    )

    @Test
    fun `deleting a note removes only that note`() {
        val left = withoutNote(notes, "0_Intro", "1_beta.md")
        assertEquals(listOf("0_alpha.md", "2_gamma.md"), left.map { it.fileName })
    }

    @Test
    fun `deleting a chapter removes all its notes`() {
        val left = withoutChapter(notes, "0_Intro")
        assertEquals(listOf("2_gamma.md"), left.map { it.fileName })
    }

    @Test
    fun `renaming a chapter keeps its number and moves its notes`() {
        val renamed = withChapterRenamed(notes, "0_Intro", "  A new   start ")
        assertEquals(
            listOf("0_A_new_start", "0_A_new_start", "1_Closing"),
            renamed.map { it.chapterFolder },
        )
        assertEquals("A new start", chapterTitle(renamed[0].chapterFolder))
        assertEquals(notes.map { it.text }, renamed.map { it.text })
    }

    @Test
    fun `editing a note changes its title, description and file name but keeps its quotes`() {
        val edited = withNoteEdited(notes, "0_Intro", "1_beta.md", "  A New  Title ", "New\ndescription,\nin lines.")
        val note = edited[1]

        assertEquals("1_a_new_title.md", note.fileName)
        val parsed = parseNote(note)
        assertEquals("a new title", parsed.title)
        assertEquals("New description, in lines.", parsed.description)
        assertEquals(
            listOf(NoteBlock.Quote(34, "First quote."), NoteBlock.Quote(94, "Second quote.")),
            parsed.blocks.filterIsInstance<NoteBlock.Quote>(),
        )
        // The other notes, and the date, status and references, are untouched.
        assertEquals(notes[0], edited[0])
        assertTrue(note.text.contains("2026-12-13 18:56:48"))
        assertTrue(note.text.contains("# References"))
    }

    @Test
    fun `a note that is not found is left as it is`() {
        assertEquals(notes, withNoteEdited(notes, "0_Intro", "9_missing.md", "x", "y"))
        assertEquals(notes, withChapterRenamed(notes, "no-number", "x"))
    }

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `rewriting a saved video changes its notes, and keeps its title and its place`() {
        val library = NoteLibrary(folder.newFolder("library"))
        library.save("LZlkYPlS5s0", "A talk", notes)
        val file = folder.root.resolve("library/LZlkYPlS5s0.zip")
        file.setLastModified(1_000_000_000_000L)

        val left = library.rewrite("LZlkYPlS5s0") { withoutNote(it, "0_Intro", "1_beta.md") }

        assertEquals(2, left)
        assertEquals(listOf("0_alpha.md", "2_gamma.md"), library.read("LZlkYPlS5s0").map { it.fileName })
        assertEquals(SavedVideo("LZlkYPlS5s0", "A talk", 2), library.videos().single())
        assertEquals(1_000_000_000_000L, file.lastModified())
    }

    @Test
    fun `rewriting a video to no notes deletes the video`() {
        val library = NoteLibrary(folder.newFolder("library"))
        library.save("LZlkYPlS5s0", "A talk", notes)

        val left = library.rewrite("LZlkYPlS5s0") { emptyList() }

        assertEquals(0, left)
        assertFalse(folder.root.resolve("library/LZlkYPlS5s0.zip").exists())
        assertTrue(library.videos().isEmpty())
    }
}
