package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddingBenchmarkTest {
    @Test
    fun sentenceBenchmarkTimesTheWholeTranscriptAfterOneWarmup() {
        val sentences = listOf("a", "bb", "ccc", "dddd").map { Sentence(it, "", "") }
        val seen = mutableListOf<String>()
        val result = runSentenceBenchmark(
            sentences, EmbeddingPrefixes("doc ", "query "), 7, 1,
            TextEmbedder { seen.add(it); floatArrayOf(1f) }, String::length, {},
        )
        assertEquals(listOf("doc a", "doc a", "doc bb", "doc ccc", "doc dddd"), seen)
        assertEquals(2, result.summedWindows)
        assertEquals(4, result.textCount)
        assertEquals(1, result.textsCut)
    }


    // ---- the sanity check ----

    // A fake model that makes a vector from a few words: how often each of them appears in the text.
    private class WordCountEmbedder : TextEmbedder {
        private val words = listOf("afraid", "fail", "fear", "bread", "oven")
        val texts = mutableListOf<String>()

        override fun embed(text: String): FloatArray {
            texts.add(text)
            val lower = text.lowercase()
            return normalized(FloatArray(words.size) { (lower.split(words[it]).size - 1).toFloat() })
        }
    }

    @Test
    fun theSanityCheckPassesWhenTheRelatedPassageIsClearlyCloser() {
        val check = runSanityCheck(WordCountEmbedder(), EMBEDDING_GEMMA_PREFIXES)

        assertEquals(0.5, check.related, 1e-6) // shares "fail" out of 2 words each
        assertEquals(0.0, check.unrelated, 1e-6)
        assertTrue(check.passes)
    }

    @Test
    fun theSanityCheckUsesTheQueryPrefixForTheQuestionAndTheDocumentPrefixForThePassages() {
        val embedder = WordCountEmbedder()
        val prefixes = EmbeddingPrefixes(document = "DOC ", query = "QUERY ")

        runSanityCheck(embedder, prefixes)

        assertTrue(embedder.texts[0].startsWith("QUERY "))
        assertTrue(embedder.texts[1].startsWith("DOC "))
        assertTrue(embedder.texts[2].startsWith("DOC "))
    }

    @Test
    fun theSanityCheckFailsWhenTheTwoPassagesAreAsCloseAsEachOther() {
        assertTrue(SanityCheck(related = 0.82, unrelated = 0.59).passes)
        assertFalse(SanityCheck(related = 0.70, unrelated = 0.65).passes)
        assertFalse(SanityCheck(related = 0.50, unrelated = 0.80).passes)
    }
}
