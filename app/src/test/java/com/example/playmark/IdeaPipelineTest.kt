package com.example.playmark

import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

// Runs the whole first half of the pipeline with fake captions and a fake LLM server.
class IdeaPipelineTest {

    @get:Rule val folder = TemporaryFolder()

    // The real prompt files, so that a change to them is tested too.
    private val templates = PromptTemplates(
        chapters = File("src/main/res/raw/chapters_prompt.txt").readText(),
        ideas = File("src/main/res/raw/ideas_prompt.txt").readText(),
    )

    // Eight sentences, "Sentence 0." to "Sentence 7.", the first with a filler word in front.
    private val captions = buildString {
        append("""{"events": [""")
        append((0 until 8).joinToString(",") { i ->
            val text = if (i == 0) "Um, Sentence 0." else "Sentence $i."
            """{"tStartMs": ${i * 1000}, "segs": [{"utf8": "$text"}]}"""
        })
        append("]}")
    }

    private val goodChapters = """{"chapters": [{"title": "First", "start": 0}, {"title": "Second", "start": 4}]}"""

    // A fake LLM server. It answers the chapters request with `chaptersAnswer`, and the ideas
    // request of a chapter with one idea named after that chapter. It records every prompt it gets.
    private fun fakeServer(sent: MutableList<String>, chaptersAnswer: String = goodChapters) =
        LlmTransport { _, _, body, _ ->
            val request = Json.parseToJsonElement(body).jsonObject
            val prompt = request["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonPrimitive.content
            synchronized(sent) { sent.add(prompt) }

            val answer = if (prompt.contains("split the transcript above")) {
                chaptersAnswer
            } else {
                val title = Regex("""<chapter title="(.*)">""").find(prompt)!!.groupValues[1]
                """{"ideas": [{"title": "Idea of $title.", "description": "About $title."}]}"""
            }
            HttpResult(200, """{"choices": [{"message": {"content": ${JsonPrimitive(answer)}}, "finish_reason": "stop"}]}""")
        }

    private fun client(sent: MutableList<String>, chaptersAnswer: String = goodChapters) =
        LlmClient("key", LlmSettings(models = listOf("A")), fakeServer(sent, chaptersAnswer)) { }

    private fun run(
        client: LlmClient,
        progress: MutableList<NotesStep> = mutableListOf(),
        json3: String = captions,
    ) = runBlocking { generateIdeas("https://www.youtube.com/watch?v=x", "en", client, templates, { progress.add(it) }) { _, _ -> json3 } }

    @Test
    fun theNextTryAsksOnlyForTheChapterThatFailed() {
        val sent = mutableListOf<String>()
        val cache = AnswerCache(folder.root, "video")
        val good = fakeServer(sent)
        // The second chapter always gets an answer that cannot be read.
        val broken = LlmTransport { url, key, body, timeout ->
            val reply = good.post(url, key, body, timeout)
            if ("chapter title=\\\"Second" in body) {
                HttpResult(200, """{"choices": [{"message": {"content": "{oops"}, "finish_reason": "stop"}]}""")
            } else reply
        }
        fun client(transport: LlmTransport) =
            LlmClient("key", LlmSettings(models = listOf("A")), transport, cache = cache) { }

        assertThrows(InvalidAnswerException::class.java) { run(client(broken)) }
        // The chapters, the first chapter's ideas, and three tries for the second one.
        assertEquals(5, sent.size)
        sent.clear()

        val result = run(client(good))

        assertEquals(1, sent.size)
        assertTrue(sent.single().contains("title=\"Second\""))
        assertEquals(2, result.chapterIdeas.size)
    }

    @Test
    fun findsTheChaptersAndTheIdeasOfEachChapter() {
        val sent = mutableListOf<String>()

        val result = run(client(sent))

        assertEquals(8, result.sentenceCount)
        assertEquals(listOf("First", "Second"), result.chapterIdeas.map { it.chapter.title })
        assertEquals(listOf(0 to 3, 4 to 7), result.chapterIdeas.map { it.chapter.start to it.chapter.end })
        // The titles are cleaned: the "." at the end of "Idea of First." is gone.
        assertEquals(listOf(Idea("Idea of First", "About First.")), result.chapterIdeas[0].ideas)
        assertEquals(listOf(Idea("Idea of Second", "About Second.")), result.chapterIdeas[1].ideas)
        assertEquals("A", result.chaptersModel)
        assertEquals(3, sent.size) // one request for the chapters, one for each chapter
    }

    @Test
    fun theChaptersRequestHasTheWholeTranscriptWithIdsAndWithoutFillers() {
        val sent = mutableListOf<String>()

        run(client(sent))

        val chaptersPrompt = sent[0]
        assertTrue(chaptersPrompt.contains("[0] Sentence 0.\n[1] Sentence 1."))
        assertTrue(chaptersPrompt.contains("[7] Sentence 7."))
        assertFalse(chaptersPrompt.contains("Um,"))
    }

    @Test
    fun eachIdeasRequestHasOnlyTheTextOfItsChapter() {
        val sent = mutableListOf<String>()

        run(client(sent))

        assertTrue(sent[1].contains("<chapter title=\"First\">\nSentence 0. Sentence 1. Sentence 2. Sentence 3.\n</chapter>"))
        assertTrue(sent[2].contains("<chapter title=\"Second\">\nSentence 4. Sentence 5. Sentence 6. Sentence 7.\n</chapter>"))
        assertFalse(sent[2].contains("Sentence 3."))
    }

    @Test
    fun staggersTwoRequestsAndReusesTheFirstFreeSlot() {
        val sentences = parseCaptions(captions)
        val titles = listOf("First", "Second", "Third", "Fourth")
        val chapters = cutIntoChapters(titles.mapIndexed { i, title -> ChapterStart(title, i * 2) }, sentences)
        val server = fakeServer(mutableListOf())
        val active = AtomicInteger()
        val thirdStarted = CountDownLatch(1)
        val starts = mutableListOf<Long>()
        // A first run without timing, so that loading the classes does not delay the first request.
        runBlocking { generateIdeasFromTranscript(sentences, client(mutableListOf()), templates, {}, chapters) }
        val transport = LlmTransport { url, key, body, timeout ->
            synchronized(starts) { starts.add(System.nanoTime()) }
            try {
                assertTrue(active.incrementAndGet() <= 2)
                when {
                    "First" in body -> assertTrue(thirdStarted.await(5, TimeUnit.SECONDS))
                    "Second" in body -> Thread.sleep(350)
                    "Third" in body -> thirdStarted.countDown()
                }
                server.post(url, key, body, timeout)
            } finally {
                active.decrementAndGet()
            }
        }
        val result = runBlocking {
            generateIdeasFromTranscript(sentences, LlmClient("key", transport = transport), templates, {}, chapters)
        }
        assertEquals(4, starts.size)
        assertTrue(starts.zipWithNext().all { (a, b) -> b - a >= 95_000_000L })
        assertEquals(titles.map { "Idea of $it" }, result.chapterIdeas.map { it.ideas.single().title })
    }

    @Test
    fun progressIsReportedStepByStep() {
        val progress = mutableListOf<NotesStep>()

        run(client(mutableListOf()), progress = progress)

        assertEquals(
            listOf(
                NotesStep.GettingTranscript,
                NotesStep.FindingChapters,
                NotesStep.ChapterIdeasDone(0, 2),
                NotesStep.ChapterIdeasDone(1, 2),
                NotesStep.ChapterIdeasDone(2, 2),
            ),
            progress,
        )
    }

    @Test
    fun aSecondRunAsksForChaptersAndIdeasAgain() {
        val sent = mutableListOf<String>()
        repeat(2) { run(client(sent)) }
        assertEquals(6, sent.size)
    }

    @Test
    fun chaptersWithBadIdsAreRejected() {
        val badChapters = """{"chapters": [{"title": "First", "start": 0}, {"title": "Ghost", "start": 99}]}"""
        val sentToBadServer = mutableListOf<String>()

        val error = assertThrows(InvalidChaptersException::class.java) {
            run(client(sentToBadServer, badChapters))
        }
        assertEquals("Chapter start id 99 is outside the transcript (valid ids are 0 to 7).", error.message)

        val sentToGoodServer = mutableListOf<String>()
        val result = run(client(sentToGoodServer, goodChapters))

        assertEquals(1 + 2, sentToGoodServer.size)
        assertEquals(2, result.chapterIdeas.size)
    }

    @Test
    fun emptyCaptionsAreAnError() {
        val error = assertThrows(CaptionsException::class.java) {
            run(client(mutableListOf()), json3 = """{"events": []}""")
        }

        assertEquals("The captions of this video are empty.", error.message)
    }

    @Test
    fun youtubeChaptersSkipTheChaptersPromptAndKeepExactTimes() {
        val sent = mutableListOf<String>()
        val sentences = parseCaptions(captions)
        val markers = listOf(VideoMarker("First", 0), VideoMarker("Second", 3150))
        val chapters = youtubeChapters(markers, sentences)!!
        val result = runBlocking { generateIdeasFromTranscript(sentences, client(sent), templates, {}, chapters) }
        assertEquals("YouTube", result.chaptersModel)
        assertEquals(2, sent.size)
        assertEquals(4, chapters.last().start)
        assertEquals("00:00:03.150", chapters.last().startTime)
        assertEquals(listOf("First", "Second"), result.chapterIdeas.map { it.chapter.title })
    }

    @Test
    fun singleYouTubeChapterIsUsed() {
        val sentences = parseCaptions(captions)
        val chapters = youtubeChapters(listOf(VideoMarker("Intro", 0)), sentences)!!
        assertEquals("Intro", chapters.single().title)
        assertEquals(sentences.lastIndex, chapters.single().end)
    }

    @Test
    fun emptyMarkersFallBackToGemini() {
        val sentences = parseCaptions(captions)
        val markers = emptyList<VideoMarker>()
        val sent = mutableListOf<String>()
        val chapters = youtubeChapters(markers, sentences)
        val result = runBlocking { generateIdeasFromTranscript(sentences, client(sent), templates, {}, chapters) }
        assertEquals("A", result.chaptersModel)
        assertEquals(3, sent.size)
    }
}
