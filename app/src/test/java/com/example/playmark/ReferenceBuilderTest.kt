package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceBuilderTest {

    // A fake embedder: a text becomes a vector that counts how many times each word of a small
    // vocabulary appears in it, scaled to length 1. It remembers every text it was given.
    private class BagOfWordsEmbedder : TextEmbedder {
        private val vocabulary = listOf("oven", "bread", "fear", "failure", "ocean", "ship", "music", "guitar", "strings")
        val texts = mutableListOf<String>()

        override fun embed(text: String): FloatArray {
            texts.add(text)
            val lower = text.lowercase()
            val counts = FloatArray(vocabulary.size) { index -> (lower.split(vocabulary[index]).size - 1).toFloat() }
            return normalized(counts)
        }
    }

    // Twelve sentences: ids 0 to 5 are the first chapter, ids 6 to 11 the second.
    private val sentences = listOf(
        "The ship left the harbour.",                 // 0
        "The ocean was calm.",                        // 1
        "Fear of failure stops many people.",         // 2
        "Failure teaches more than success.",         // 3
        "Bake the bread in a hot oven.",              // 4
        "Music fills the room.",                      // 5
        "A guitar needs fresh strings.",              // 6
        "Tune the guitar before the music starts.",   // 7
        "Old strings sound dull.",                    // 8
        "The harbour was quiet.",                     // 9
        "Nothing else happened.",                     // 10
        "The end.",                                   // 11
    ).map { Sentence(it, "00:00:00.000", "00:00:01.000") }

    private fun chapter(title: String, start: Int, end: Int) =
        Chapter(title, start, end, "00:00:00.000", "00:00:01.000", emptyList())

    private fun chapterIdeas(chapter: Chapter, vararg descriptions: String) =
        ChapterIdeas(chapter, descriptions.map { Idea("Title of $it", it) }, "model")

    private val firstChapter = chapter("First", 0, 5)
    private val secondChapter = chapter("Second", 6, 11)

    @Test
    fun eachIdeaGetsTheGroupOfSentencesThatTalksAboutIt() {
        val embedder = BagOfWordsEmbedder()
        val input = listOf(
            chapterIdeas(firstChapter, "Fear of failure"),
            chapterIdeas(secondChapter, "Guitar strings"),
        )

        val result = buildReferences(sentences, input, embedder)

        // The ocean and baking sentences contribute equal unit weight, so windows 1 and 2 tie and merge.
        assertEquals(listOf(listOf(1, 2, 3, 4)), result[0].ideas[0].groups)
        assertEquals(listOf(listOf(6, 7, 8)), result[1].ideas[0].groups)
    }

    @Test
    fun theChaptersAndTheIdeasKeepTheirOrderAndContent() {
        val input = listOf(
            chapterIdeas(firstChapter, "Fear of failure", "Bread and oven"),
            chapterIdeas(secondChapter, "Guitar strings"),
        )

        val result = buildReferences(sentences, input, BagOfWordsEmbedder())

        assertEquals(listOf(firstChapter, secondChapter), result.map { it.chapter })
        assertEquals(listOf("Fear of failure", "Bread and oven"), result[0].ideas.map { it.idea.description })
        assertEquals(listOf("Guitar strings"), result[1].ideas.map { it.idea.description })
    }

    @Test
    fun sentencesAreEmbeddedOnceAndQueriesIncludeTheTitle() {
        val embedder = BagOfWordsEmbedder()

        buildReferences(sentences, listOf(chapterIdeas(firstChapter, "Fear of failure")), embedder)

        val expected = sentences.map { EMBEDDING_GEMMA_PREFIXES.document + it.text } +
            (EMBEDDING_GEMMA_PREFIXES.query + "Title of Fear of failure Fear of failure")
        assertEquals(expected, embedder.texts)
    }

    @Test
    fun overlappingWindowsAreNormalizedSumsAndShortTranscriptsStillHaveOneWindow() {
        val vectors = listOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f),
            floatArrayOf(1f, 0f), floatArrayOf(0f, 1f))
        fun windows(count: Int): List<FloatArray> {
            val inputs = vectors.iterator()
            return transcriptVectors(sentences.take(count), TextEmbedder { inputs.next() }, EMBEDDING_GEMMA_PREFIXES) {}
        }
        val result = windows(4)
        assertEquals(2, result.size)
        org.junit.Assert.assertArrayEquals(floatArrayOf(0.894427f, 0.447214f), result[0], 1e-5f)
        org.junit.Assert.assertArrayEquals(floatArrayOf(0.447214f, 0.894427f), result[1], 1e-5f)
        org.junit.Assert.assertArrayEquals(floatArrayOf(0.707107f, 0.707107f), windows(2).single(), 1e-5f)
        assertTrue(windows(0).isEmpty())
    }

    @Test
    fun usesThePrefixesOfTheModelThatIsGiven() {
        val embedder = BagOfWordsEmbedder()
        val prefixes = EmbeddingPrefixes(document = "passage: ", query = "query: ")

        buildReferences(sentences, listOf(chapterIdeas(firstChapter, "Fear of failure")), embedder, prefixes)

        assertTrue(embedder.texts.take(12).all { it.startsWith("passage: ") })
        assertEquals("query: Title of Fear of failure Fear of failure", embedder.texts[12])
    }

    @Test
    fun aChapterWithoutIdeasCostsNoQueryAndGivesNoNotes() {
        val embedder = BagOfWordsEmbedder()
        val input = listOf(chapterIdeas(firstChapter), chapterIdeas(secondChapter))

        val result = buildReferences(sentences, input, embedder)

        assertEquals(12, embedder.texts.size) // only the sentences
        assertEquals(listOf(emptyList<IdeaWithReferences>(), emptyList<IdeaWithReferences>()), result.map { it.ideas })
    }

    @Test
    fun progressIsReportedForEverySentenceAndEveryIdea() {
        val progress = mutableListOf<String>()
        val input = listOf(
            chapterIdeas(firstChapter, "Fear of failure"),
            chapterIdeas(secondChapter, "Guitar strings"),
        )

        buildReferences(sentences, input, BagOfWordsEmbedder()) { progress.add(it) }

        assertEquals(14, progress.size)
        assertEquals("Embedding the transcript: sentence 1 of 12...", progress.first())
        assertEquals("Embedding the transcript: sentence 12 of 12...", progress[11])
        assertEquals("Finding the references of idea 1 of 2...", progress[12])
        assertEquals("Finding the references of idea 2 of 2...", progress.last())
    }
}
