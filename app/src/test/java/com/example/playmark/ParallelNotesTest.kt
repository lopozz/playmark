package com.example.playmark

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ParallelNotesTest {
    private val sentences = listOf("one", "two", "three", "four").map { Sentence(it, "", "") }
    private val prefixes = EmbeddingPrefixes("doc ", "query ")

    private class Model : TextEmbedder, AutoCloseable {
        val inputs = mutableListOf<String>()
        var closed = false
        override fun embed(text: String): FloatArray {
            check(!closed)
            inputs.add(text)
            return floatArrayOf(1f)
        }
        override fun close() { closed = true }
    }

    @Test fun bothJobsCanStartBeforeEitherFinishes() = runBlocking {
        val remote = CountDownLatch(1)
        val local = CountDownLatch(1)
        val model = Model()
        val chapter = Chapter("A", 0, 3, "", "", emptyList())
        val ideas = ChapterIdeas(chapter, listOf(Idea("Title", "description")), "model")
        val result = prepareReferences(sentences, prefixes, generate = {
            remote.countDown()
            assertTrue(local.await(5, TimeUnit.SECONDS))
            IdeasResult(sentences, "model", listOf(ideas))
        }, load = {
            assertTrue(remote.await(5, TimeUnit.SECONDS))
            model
        }, onProgress = { if (it is NotesStep.SentencesRead) local.countDown() })
        assertEquals(sentences.map { "doc " + it.text } + "query Title description", model.inputs)
        assertEquals(listOf(listOf(0, 1, 2, 3)), result.chapters.single().ideas.single().groups)
        assertTrue(model.closed)
    }

    @Test fun failingGeminiClosesTheModelAndSkipsQueryEmbedding() {
        val loaded = CountDownLatch(1)
        val model = Model()
        assertThrows(LlmException::class.java) {
            runBlocking {
                prepareReferences(sentences, prefixes, generate = {
                    assertTrue(loaded.await(5, TimeUnit.SECONDS))
                    throw LlmException("No answer")
                }, load = { loaded.countDown(); model }, onProgress = {})
            }
        }
        assertTrue(model.closed)
        assertTrue(model.inputs.none { it.startsWith("query ") })
    }
}
