package com.example.playmark

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TranscriptTest {
    @get:Rule val folder = TemporaryFolder()

    // Two sentences per second, to check that a quote is not found by its time alone.
    private val sentences = (0 until 12).map {
        val time = "00:00:%02d.000".format(it / 2)
        Sentence("Sentence $it.", time, time)
    }
    private val transcript = Transcript(sentences, listOf(ChapterStart("One", 0), ChapterStart("Two", 7)), 612)

    @Test fun paragraphsBreakAtChaptersAndAfterFiveSentences() {
        assertEquals(
            listOf(Paragraph(0..4, 0), Paragraph(5..6, null), Paragraph(7..11, 1)),
            transcript.paragraphs(),
        )
    }

    @Test fun aQuoteIsFoundByTimeAndText() {
        assertEquals(3..4, transcript.findQuote(1, "Sentence 3. Sentence 4."))
        assertNull(transcript.findQuote(1, "Something else."))
    }

    @Test fun theTranscriptStaysWithTheNotesAndIsNotCountedAsOne() {
        val library = NoteLibrary(folder.root)
        val id = "ffr7wcQh8os"
        val notes = listOf(NoteFile("0_One", "0_a.md", "a\n"), NoteFile("1_Two", "1_b.md", "b\n"))
        library.save(id, "Title", notes)
        assertNull(library.readTranscript(id))

        library.save(id, "Title", notes, transcript)
        assertEquals(transcript, library.readTranscript(id))
        assertEquals(notes, library.read(id))
        assertEquals(listOf(SavedVideo(id, "Title", 2, 612)), library.videos())

        library.rewrite(id) { it.take(1) }
        assertEquals(transcript, library.readTranscript(id))
        assertEquals(listOf(SavedVideo(id, "Title", 1, 612)), library.videos())
        assertEquals("10:12", videoLength(612))
        assertEquals("1:22:05", videoLength(4925))
    }
}
