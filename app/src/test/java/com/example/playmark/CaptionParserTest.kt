package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Test

// These tests run on your computer (no phone needed).
// Each test gives parseCaptions() a small json3 text and checks the sentences that come out.
class CaptionParserTest {

    @Test
    fun joinsFragmentsUntilTheSentenceEnds() {
        // The first sentence is split in two fragments; the second one starts 1200 ms after the event.
        val json3 = """
            {"events": [
              {"tStartMs": 160, "segs": [{"utf8": "The worst outcome "}, {"utf8": "in the world.", "tOffsetMs": 1200}]},
              {"tStartMs": 5000, "segs": [{"utf8": "Is it bad?"}]}
            ]}
        """.trimIndent()

        val sentences = parseCaptions(json3)

        assertEquals(
            listOf(
                Sentence("The worst outcome in the world.", "00:00:00.160", "00:00:01.360"),
                Sentence("Is it bad?", "00:00:05.000", "00:00:05.000"),
            ),
            sentences,
        )
    }

    @Test
    fun twoCaptionEventsAreSeparatedByASpace() {
        // Real events of a video with manual captions: no event starts or ends with a space.
        val json3 = """
            {"events": [
              {"tStartMs": 34294, "segs": [{"utf8": "How does one go\nto the very source of thought,"}]},
              {"tStartMs": 38398, "segs": [{"utf8": "so that there is a possibility"}]},
              {"tStartMs": 41181, "segs": [{"utf8": "of silencing the thinking\nprocess itself?'"}]}
            ]}
        """.trimIndent()

        val texts = parseCaptions(json3).map { it.text }

        assertEquals(
            listOf("How does one go to the very source of thought, so that there is a possibility of silencing the thinking process itself?'"),
            texts,
        )
    }

    @Test
    fun aSpaceAlreadyThereIsNotDoubled() {
        // Automatic captions: the pieces carry their own spaces, and so may the start of an event.
        val json3 = """
            {"events": [
              {"tStartMs": 1000, "segs": [{"utf8": "Hello "}, {"utf8": "there", "tOffsetMs": 500}]},
              {"tStartMs": 2000, "segs": [{"utf8": " my friend."}]}
            ]}
        """.trimIndent()

        assertEquals(listOf("Hello there my friend."), parseCaptions(json3).map { it.text })
    }

    @Test
    fun closingQuotesAndBracketsAfterThePunctuationStillEndTheSentence() {
        val json3 = """
            {"events": [
              {"tStartMs": 1000, "segs": [{"utf8": "He said (really)."}]},
              {"tStartMs": 2000, "segs": [{"utf8": "Then \"stop!\""}]},
              {"tStartMs": 3000, "segs": [{"utf8": "Done."}]}
            ]}
        """.trimIndent()

        val texts = parseCaptions(json3).map { it.text }

        assertEquals(listOf("He said (really).", "Then \"stop!\"", "Done."), texts)
    }

    @Test
    fun textLeftAtTheEndBecomesTheLastSentence() {
        val json3 = """
            {"events": [
              {"tStartMs": 1000, "segs": [{"utf8": "First one."}]},
              {"tStartMs": 2000, "segs": [{"utf8": "no ending here"}]}
            ]}
        """.trimIndent()

        val sentences = parseCaptions(json3)

        assertEquals(2, sentences.size)
        assertEquals(Sentence("no ending here", "00:00:02.000", "00:00:02.000"), sentences[1])
    }

    @Test
    fun newlinesBecomeSpacesAndBlankFragmentsDoNotStartASentence() {
        // The first event is only a newline: it must not become the start of a sentence.
        val json3 = """
            {"events": [
              {"tStartMs": 500, "segs": [{"utf8": "\n"}]},
              {"tStartMs": 1000, "segs": [{"utf8": "Hello\nworld."}]}
            ]}
        """.trimIndent()

        val sentences = parseCaptions(json3)

        assertEquals(listOf(Sentence("Hello world.", "00:00:01.000", "00:00:01.000")), sentences)
    }

    @Test
    fun eventsWithoutSegsAndEmptyTextAreIgnored() {
        val json3 = """
            {"events": [
              {"tStartMs": 0},
              {"tStartMs": 1000, "segs": [{"utf8": ""}, {"utf8": "Hi."}]}
            ]}
        """.trimIndent()

        val sentences = parseCaptions(json3)

        assertEquals(listOf(Sentence("Hi.", "00:00:01.000", "00:00:01.000")), sentences)
    }

    @Test
    fun noEventsMeansNoSentences() {
        assertEquals(emptyList<Sentence>(), parseCaptions("""{"events": []}"""))
        assertEquals(emptyList<Sentence>(), parseCaptions("""{}"""))
    }

    @Test
    fun formatTimeUsesHoursMinutesSecondsAndMilliseconds() {
        assertEquals("00:00:00.000", formatTime(0))
        assertEquals("00:00:23.100", formatTime(23_100))
        assertEquals("01:02:03.004", formatTime(3_723_004))
    }

    private fun timedWords(count: Int, extraGapAfter: Int, extraMs: Int, periodAt: Int = -1): List<Sentence> {
        val events = (1..count).joinToString(",") { n ->
            val start = n * 100 + if (n > extraGapAfter) extraMs else 0
            val punctuation = if (n == periodAt) "." else ""
            """{"tStartMs":$start,"segs":[{"utf8":"w$n$punctuation"}]}"""
        }
        return parseCaptions("""{"events":[$events]}""")
    }

    @Test
    fun punctuationWinsOverLongGapsEvenAtTheWordLimit() {
        for (end in listOf(14, 30)) {
            val result = timedWords(end + 1, end - 1, 1500, periodAt = end)
            assertEquals(listOf(end, 1), result.map { it.text.split(" ").size })
        }
        assertEquals(1, timedWords(20, 12, 1500).size)
    }

    @Test
    fun longUnpunctuatedPassagesSplitAtTimedBoundariesAfterAtLeastTwelveWords() {
        assertEquals(30, timedWords(40, 11, 900).first().text.split(" ").size)
        val result = timedWords(40, 12, 600)
        assertEquals(2, result.size)
        assertEquals("00:00:01.200", result.first().end)
        assertEquals("00:00:01.900", result.last().start)
    }

    @Test
    fun choosesLargestEligibleGapAndKeepsEveryWord() {
        val result = timedWords(45, 21, 400)
        assertEquals(listOf(21, 24), result.map { it.text.split(" ").size })
        assertEquals((1..45).joinToString(" ") { "w$it" }, result.joinToString(" ") { it.text })
        assertEquals(listOf(30, 30, 1), timedWords(61, 0, 0).map { it.text.split(" ").size })
    }

    @Test
    fun mixedPunctuationAndUntimedWordsUseTheSameParser() {
        val words = (1..32).joinToString(" ") { "w$it" }
        val raw = """{"events":[{"tStartMs":300,"segs":[{"utf8":"First! $words"}]}]}"""
        val result = parseCaptions(raw)
        assertEquals(listOf(1, 30, 2), result.map { it.text.split(" ").size })
        assertEquals("00:00:00.300", result.last().start)
    }
}
