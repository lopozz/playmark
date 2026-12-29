package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Test

class PromptTextTest {

    private fun sentence(text: String) = Sentence(text, "00:00:00.000", "00:00:01.000")

    @Test
    fun removesFillerWordsTogetherWithTheirCommaOrFullStop() {
        assertEquals("well, I think so.", removeFillers("Uh, well, I think so."))
        assertEquals("and no one likes you.", removeFillers("Um, and no one likes you."))
        assertEquals("Yeah, right.", removeFillers("Yeah, um, right."))
        assertEquals("It is fine.", removeFillers("It is erm fine."))
        // Only the filler is removed: the next word is not given a capital letter.
        assertEquals("okay then.", removeFillers("Uhm okay then."))
    }

    @Test
    fun fillerWordsAreFoundInAnyCaseAndWithRepeatedLetters() {
        assertEquals("go on", removeFillers("UHHH go on"))
        assertEquals("go on", removeFillers("ummm, go on"))
    }

    @Test
    fun doesNotTouchWordsThatOnlyContainAFiller() {
        assertEquals("The umbrella is in the hum of the summer.", removeFillers("The umbrella is in the hum of the summer."))
        assertEquals("Err on the side of caution.", removeFillers("Err on the side of caution."))
    }

    @Test
    fun aSentenceMadeOnlyOfFillersBecomesEmpty() {
        assertEquals("", removeFillers("Um."))
        assertEquals("", removeFillers("Uh, um, erm."))
    }

    @Test
    fun chapterTranscriptHasOneLinePerSentenceWithItsRealId() {
        val sentences = listOf(sentence("Um, hello."), sentence("Um."), sentence("Fine."))

        // Sentence 1 is only a filler, so it is left out and id 1 is simply missing.
        assertEquals("[0] hello.\n[2] Fine.", buildTranscriptForChapters(sentences))
    }

    @Test
    fun chapterTextJoinsTheSentencesWithSpacesAndSkipsEmptyOnes() {
        val chapter = Chapter(
            title = "T",
            start = 0,
            end = 2,
            startTime = "00:00:00.000",
            endTime = "00:00:01.000",
            sentenceTexts = listOf("Uh, first.", "Um.", "Second."),
        )

        assertEquals("first. Second.", buildChapterText(chapter))
    }
}
