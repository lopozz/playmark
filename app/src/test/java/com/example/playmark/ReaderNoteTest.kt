package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderNoteTest {
    private val text = """
        questioning the source of thought
        2026-12-13 19:00
        Status: #idea
        Tags: [[purpose]]-1
        ---
        The speaker asks where thought comes from.

        > [🎥](https://www.youtube.com/watch?v=LZlkYPlS5s0&t=34s) How does one go to the source?
        > [🎥](https://www.youtube.com/watch?v=LZlkYPlS5s0&t=94s) It is a wrong question.

        ---
        # References
        - https://www.youtube.com/watch?v=LZlkYPlS5s0
    """.trimIndent()

    @Test
    fun `the note is split into title, text and quotes`() {
        val note = parseNote(NoteFile("1_Questioning", "1.md", text))
        assertEquals("questioning the source of thought", note.title)
        assertEquals(
            listOf(
                NoteBlock.Text("The speaker asks where thought comes from."),
                NoteBlock.Quote(34, "How does one go to the source?"),
                NoteBlock.Quote(94, "It is a wrong question."),
            ),
            note.blocks,
        )
        assertEquals(text, note.markdown)
    }

    @Test
    fun `a note with blank lines between all its lines is read the same`() {
        val spaced = parseNote(NoteFile("1_Questioning", "1.md", spaceMarkdown(text)))
        val plain = parseNote(NoteFile("1_Questioning", "1.md", text))

        assertEquals(plain.title, spaced.title)
        assertEquals(plain.blocks, spaced.blocks)
    }

    @Test
    fun `chapter folders and times are shown for people`() {
        assertEquals("Defining the Nature", chapterTitle("2_Defining_the_Nature"))
        assertEquals("1:34", clockTime(94))
        assertEquals("0:05", clockTime(5))
    }
}
