package com.example.playmark

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive

internal data class ReferenceResult(
    val ideas: IdeasResult,
    val chapters: List<ChapterNotes>,
    val modelTime: Stopwatch,
    val geminiMillis: Long,
)

// The network work shares only the immutable transcript with the local embedding job.
// One coroutine owns the model until it has embedded both the sentences and the queries.
internal suspend fun <T> prepareReferences(
    sentences: List<Sentence>,
    prefixes: EmbeddingPrefixes,
    generate: suspend ((NotesStep) -> Unit) -> IdeasResult,
    load: () -> T,
    onProgress: (NotesStep) -> Unit,
): ReferenceResult where T : TextEmbedder, T : AutoCloseable = coroutineScope {
    require(sentences.isNotEmpty())
    // Both jobs report from their own thread: one at a time.
    val lock = Any()
    fun report(step: NotesStep) {
        ensureActive()
        synchronized(lock) { onProgress(step) }
    }

    val pendingIdeas = async(Dispatchers.IO) {
        val start = System.nanoTime()
        val ideas = generate(::report)
        val elapsed = (System.nanoTime() - start) / 1_000_000
        report(NotesStep.IdeasReady(ideas.chapterIdeas.sumOf { it.ideas.size }))
        ideas to elapsed
    }

    val timing = Stopwatch()
    load().use { model ->
        timing.lap("Model load")
        val windows = transcriptVectors(sentences, model, prefixes) {
            report(NotesStep.SentencesRead(it, sentences.size))
        }
        timing.lap("Transcript embeddings")
        val (ideas, geminiMillis) = pendingIdeas.await()
        timing.lap("Waiting for ideas")
        val chapters = matchIdeas(windows, ideas.chapterIdeas, model, prefixes, ::report)
        timing.lap("Idea embeddings and matching")
        ReferenceResult(ideas, chapters, timing, geminiMillis)
    }
}
