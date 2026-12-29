package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ChaptersTest {

    // Ten sentences: "sentence 0" ... "sentence 9". Sentence i starts at second i and ends at i + 0.5.
    private val sentences = (0 until 10).map { i ->
        Sentence("sentence $i", "00:00:%02d.000".format(i), "00:00:%02d.500".format(i))
    }

    // Short way to write the chapters of a test: cut("One" to 0, "Two" to 4).
    private fun cut(vararg chapters: Pair<String, Int>): List<Chapter> {
        return cutIntoChapters(chapters.map { ChapterStart(it.first, it.second) }, sentences)
    }

    @Test
    fun cutsTheTranscriptWhereEachChapterStarts() {
        val chapters = cut("One" to 0, "Two" to 4, "Three" to 7)

        assertEquals(3, chapters.size)
        assertEquals(
            Chapter("One", 0, 3, "00:00:00.000", "00:00:03.500", listOf("sentence 0", "sentence 1", "sentence 2", "sentence 3")),
            chapters[0],
        )
        assertEquals(
            Chapter("Two", 4, 6, "00:00:04.000", "00:00:06.500", listOf("sentence 4", "sentence 5", "sentence 6")),
            chapters[1],
        )
        // The last chapter goes to the last sentence.
        assertEquals(
            Chapter("Three", 7, 9, "00:00:07.000", "00:00:09.500", listOf("sentence 7", "sentence 8", "sentence 9")),
            chapters[2],
        )
    }

    @Test
    fun sentencesBeforeTheFirstChapterBelongToNoChapter() {
        val chapters = cut("A" to 2, "B" to 5)

        assertEquals(2, chapters[0].start)
        assertEquals(4, chapters[0].end)
        assertEquals(5, chapters[1].start)
        assertEquals(9, chapters[1].end)
        // Sentences 0 and 1 are in no chapter.
        assertEquals(listOf("sentence 2", "sentence 3", "sentence 4"), chapters[0].sentenceTexts)
    }

    @Test
    fun sortsChaptersByStartIdAndKeepsEachTitleWithItsId() {
        val chapters = cut("Late" to 6, "Early" to 1)

        assertEquals(listOf("Early", "Late"), chapters.map { it.title })
        assertEquals(listOf(1, 6), chapters.map { it.start })
        assertEquals(listOf(5, 9), chapters.map { it.end })
    }

    @Test
    fun aSingleChapterCanCoverEverything() {
        val chapters = cut("All" to 0)

        assertEquals(1, chapters.size)
        assertEquals(0, chapters[0].start)
        assertEquals(9, chapters[0].end)
    }

    @Test
    fun rejectsAnEmptyChapterList() {
        assertRejected("The chapter list is empty.")
    }

    @Test
    fun rejectsAnIdThatIsNotARealSentence() {
        val outsideMessage = "outside the transcript (valid ids are 0 to 9)"

        assertRejected("Chapter start id 10 is $outsideMessage.", "A" to 0, "B" to 10)
        assertRejected("Chapter start id -1 is $outsideMessage.", "A" to -1, "B" to 3)
    }

    @Test
    fun rejectsTwoChaptersThatStartAtTheSameSentence() {
        assertRejected("Two chapters start at the same sentence (id 4).", "A" to 0, "B" to 4, "C" to 4)
    }

    @Test
    fun checksTheRangeBeforeLookingForDuplicates() {
        // The id is both out of range and duplicated: the range problem is reported, as in the guide's order.
        assertRejected(
            "Chapter start id 50 is outside the transcript (valid ids are 0 to 9).",
            "A" to 50,
            "B" to 50,
        )
    }

    // Checks that the chapters are refused, with exactly this message.
    private fun assertRejected(expectedMessage: String, vararg chapters: Pair<String, Int>) {
        val error = assertThrows(InvalidChaptersException::class.java) { cut(*chapters) }
        assertEquals(expectedMessage, error.message)
    }
}
