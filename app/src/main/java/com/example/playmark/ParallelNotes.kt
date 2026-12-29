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
    generate: suspend ((String) -> Unit) -> IdeasResult,
    load: () -> T,
    onProgress: (String) -> Unit,
): ReferenceResult where T : TextEmbedder, T : AutoCloseable = coroutineScope {
    require(sentences.isNotEmpty())
    val lock = Any()
    var remote = "Preparing chapters…"
    var local = "Loading the embedding model…"
    fun update(gemini: String? = null, embedding: String? = null) {
        ensureActive()
        synchronized(lock) {
            if (gemini != null) remote = gemini
            if (embedding != null) local = embedding
            onProgress("$remote\n$local")
        }
    }

    val pendingIdeas = async(Dispatchers.IO) {
        val start = System.nanoTime()
        val ideas = generate { ensureActive(); update(gemini = it) }
        val elapsed = (System.nanoTime() - start) / 1_000_000
        update(gemini = "Ideas ready.")
        ideas to elapsed
    }

    update()
    val timing = Stopwatch()
    load().use { model ->
        timing.lap("Model load")
        val windows = transcriptVectors(sentences, model, prefixes) { update(embedding = it) }
        timing.lap("Transcript embeddings")
        update(embedding = "Transcript ready.")
        val (ideas, geminiMillis) = pendingIdeas.await()
        timing.lap("Waiting for ideas")
        val chapters = matchIdeas(windows, ideas.chapterIdeas, model, prefixes) {
            ensureActive()
            onProgress(it)
        }
        timing.lap("Idea embeddings and matching")
        ReferenceResult(ideas, chapters, timing, geminiMillis)
    }
}
