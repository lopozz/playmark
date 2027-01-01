package com.example.playmark

import kotlin.random.Random
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore

// Runs the first half of the pipeline: captions, chapters, and the ideas of each chapter.
// This follows sections 2 and 4 to 7 of docs/ANDROID_APP_GUIDE.md.


/** The ideas found in one chapter, and who answered. */
class ChapterIdeas(
    val chapter: Chapter,
    val ideas: List<Idea>,
    val model: String,
)

class IdeasResult(
    val sentences: List<Sentence>,
    val chaptersModel: String,
    val chapterIdeas: List<ChapterIdeas>,
    /** The time Gemini took to write the chapters, or 0 for YouTube's. */
    val chaptersMillis: Long = 0,
) {
    val sentenceCount: Int get() = sentences.size
}

/**
 * Downloads the captions of the video, asks the LLM for the chapters, then asks it for the ideas
 * of each chapter, one request per chapter.
 *
 * It does network work and takes minutes for a long video: never call it from the main thread.
 * `onProgress` is told each step as it happens. `getCaptions` is how the captions are
 * obtained (json3 text); the tests replace it with a fake.
 *
 * It throws CaptionsException, LlmException, InvalidAnswerException or InvalidChaptersException,
 * each with a message that says what went wrong.
 */
suspend fun generateIdeas(
    videoUrl: String,
    language: String,
    client: LlmClient,
    templates: PromptTemplates,
    onProgress: (NotesStep) -> Unit = {},
    getCaptions: (String, String) -> String = ::fetchCaptions,
): IdeasResult {
    onProgress(NotesStep.GettingTranscript)
    val sentences = parseCaptions(getCaptions(videoUrl, language))
    return generateIdeasFromTranscript(sentences, client, templates, onProgress)
}

internal suspend fun generateIdeasFromTranscript(
    sentences: List<Sentence>,
    client: LlmClient,
    templates: PromptTemplates,
    onProgress: (NotesStep) -> Unit,
    youtube: List<Chapter>? = null,
): IdeasResult {
    if (sentences.isEmpty()) {
        throw CaptionsException("The captions of this video are empty.")
    }

    val chaptersStart = TimeSource.Monotonic.markNow()
    val chaptersAnswer = if (youtube != null) {
        LlmResult(youtube, "YouTube")
    } else {
        onProgress(NotesStep.FindingChapters)
        val prompt = fillChaptersPrompt(templates.chapters, buildTranscriptForChapters(sentences))
        client.ask(prompt, "chapters") { answer ->
            cutIntoChapters(parseChaptersAnswer(answer), sentences)
        }
    }
    val chapters = chaptersAnswer.value
    val chaptersMillis = if (youtube != null) 0L else chaptersStart.elapsedNow().inWholeMilliseconds

    onProgress(NotesStep.ChapterIdeasDone(0, chapters.size))
    val lock = Any()
    var chaptersDone = 0

    val chapterIdeas = coroutineScope {
        val slots = Semaphore(2)
        var lastStart: TimeSource.Monotonic.ValueTimeMark? = null
        chapters.map { chapter ->
            val prompt = fillIdeasPrompt(templates.ideas, chapter.title, buildChapterText(chapter))
            // Start the next chapter as soon as either slot frees up. Only stagger close starts.
            slots.acquire()
            lastStart?.let { delay(Random.nextLong(100, 251) - it.elapsedNow().inWholeMilliseconds) }
            lastStart = TimeSource.Monotonic.markNow()
            async(Dispatchers.IO) {
                try {
                    val answer = runInterruptible { client.ask(prompt, parse = ::parseIdeasAnswer) }
                    synchronized(lock) { onProgress(NotesStep.ChapterIdeasDone(++chaptersDone, chapters.size)) }
                    Result.success(ChapterIdeas(chapter, answer.value, answer.model))
                } catch (error: InvalidAnswerException) {
                    // The other chapters go on: their answers are kept for the next try.
                    Result.failure(error)
                } finally {
                    slots.release()
                }
            }
        }.awaitAll().map { it.getOrThrow() }
    }

    return IdeasResult(sentences, chaptersAnswer.model, chapterIdeas, chaptersMillis)
}
