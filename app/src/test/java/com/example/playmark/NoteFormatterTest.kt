package com.example.playmark

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteFormatterTest {

    private val videoId = "ffr7wcQh8os"
    private val videoUrl = "https://www.youtube.com/watch?v=$videoId"
    private val createdAt = LocalDateTime.of(2026, 12, 3, 0, 42, 55)

    // The movie-camera symbol of the template, as an escape.
    private val icon = "🎥"

    private val sentences = listOf(
        Sentence("First sentence.", "00:06:24.100", "00:06:27.000"), // starts at 384 s
        Sentence("Second sentence.", "00:06:27.500", "00:06:30.000"),
        Sentence("Third sentence.", "00:06:52.000", "00:06:55.000"), // starts at 412 s
        Sentence("Fourth one.", "00:07:00.999", "00:07:02.000"), // starts at 420 s (the .999 is cut)
    )

    // Every line of a note is followed by a blank line (so that Markdown shows each one on its own).
    private fun lines(vararg text: String) = text.filter { it.isNotEmpty() }.joinToString("\n\n") + "\n"

    @Test
    fun aNoteHasExactlyTheTemplateOfTheGuide() {
        val idea = Idea("Self-esteem Is Inner", "Liking yourself matters.")

        val note = formatNote(idea, listOf(listOf(0, 1), listOf(2)), sentences, videoId, createdAt)

        assertEquals(
            lines(
                "self-esteem is inner",
                "2026-12-03 00:42:55",
                "Status: #idea",
                "Tags:",
                "---",
                "Liking yourself matters.",
                "",
                "> [$icon]($videoUrl&t=384s) First sentence. Second sentence.",
                "> [$icon]($videoUrl&t=412s) Third sentence.",
                "",
                "---",
                "# References",
                "- $videoUrl",
            ),
            note,
        )
    }

    @Test
    fun spacingAddsBlankLinesOnceAndLeavesASpacedNoteAlone() {
        val old = "title\ndate\n---\ntext\n> q1\n> q2\n---\n# References\n"
        val spaced = spaceMarkdown(old)

        assertEquals("title\n\ndate\n\n---\n\ntext\n\n> q1\n\n> q2\n\n---\n\n# References\n", spaced)
        assertEquals(spaced, spaceMarkdown(spaced))
    }

    @Test
    fun aNoteSavedByAnOlderVersionGetsAnEmptyTagAndBlankLines() {
        val old = "title\ndate\nStatus: #idea\nTags: [[purpose]]-3\n---\ntext\n"

        assertEquals("title\n\ndate\n\nStatus: #idea\n\nTags:\n\n---\n\ntext\n", updateSavedNote(old))
    }

    @Test
    fun theLinkOfAQuoteUsesTheStartOfItsFirstSentenceInWholeSeconds() {
        val note = formatNote(Idea("T", "D."), listOf(listOf(3)), sentences, videoId, createdAt)

        assertTrue(note.contains("> [$icon]($videoUrl&t=420s) Fourth one."))
    }

    @Test
    fun aNoteWithoutReferenceGroupsHasNoQuoteLines() {
        val note = formatNote(Idea("Title", "Description."), emptyList(), sentences, videoId, createdAt)

        assertEquals(
            lines(
                "title",
                "2026-12-03 00:42:55",
                "Status: #idea",
                "Tags:",
                "---",
                "Description.",
                "",
                "---",
                "# References",
                "- $videoUrl",
            ),
            note,
        )
    }

    @Test
    fun anEmptyReferenceGroupIsRefused() {
        assertThrows(IllegalArgumentException::class.java) {
            formatNote(Idea("T", "D."), listOf(emptyList()), sentences, videoId, createdAt)
        }
    }

    // ---- the notes of a whole video ----

    private fun chapter(title: String) = Chapter(title, 0, 3, "00:06:24.100", "00:07:02.000", emptyList())

    private fun ideaWithReference(title: String) = IdeaWithReferences(Idea(title, "About $title."), listOf(listOf(0)))

    @Test
    fun notesAreNumberedAcrossTheWholeVideoAndFoldersCountEveryChapter() {
        val chapters = listOf(
            ChapterNotes(chapter("Intro Part"), listOf(ideaWithReference("Alpha"), ideaWithReference("Beta"))),
            ChapterNotes(chapter("Sponsor"), emptyList()), // an advertisement: no ideas, no notes
            ChapterNotes(chapter("Closing"), listOf(ideaWithReference("Gamma"))),
        )

        val notes = buildNotes(videoId, chapters, sentences, createdAt)

        assertEquals(
            listOf(
                "0_Intro_Part" to "0_alpha.md",
                "0_Intro_Part" to "1_beta.md",
                "2_Closing" to "2_gamma.md", // the folder number counts the sponsor chapter; the note number does not restart
            ),
            notes.map { it.chapterFolder to it.fileName },
        )
    }

    @Test
    fun eachNoteCarriesItsOwnNumberInTheTagAndItsOwnText() {
        val chapters = listOf(
            ChapterNotes(chapter("One"), listOf(ideaWithReference("Alpha"))),
            ChapterNotes(chapter("Two"), listOf(ideaWithReference("Beta"))),
        )

        val notes = buildNotes(videoId, chapters, sentences, createdAt)

        assertTrue(notes[0].text.contains("\n\nTags:\n\n"))
        assertTrue(notes[0].text.startsWith("alpha\n\n"))
        assertTrue(notes[1].text.contains("\n\nTags:\n\n"))
        assertTrue(notes[1].text.startsWith("beta\n\n"))
    }

    @Test
    fun aVideoWithoutIdeasHasNoNotes() {
        val chapters = listOf(ChapterNotes(chapter("Only"), emptyList()))

        assertEquals(emptyList<NoteFile>(), buildNotes(videoId, chapters, sentences, createdAt))
    }
}
