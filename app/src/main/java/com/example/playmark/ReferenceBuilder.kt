package com.example.playmark

// Finds the transcript sentences that support each idea (step 5 of the pipeline).
// This follows section 9.2 of docs/ANDROID_APP_GUIDE.md. The maths is in References.kt; this
// file does the embedding work around it.

/**
 * For every idea of every chapter, finds its reference groups: the places of the transcript
 * that support it, to be quoted in its note.
 *
 *  1. Embed each sentence once and sum its vector into overlapping windows.
 *  2. The title and description of each idea is embedded as a "query".
 *  3. findReferenceGroups() compares them.
 *
 * `prefixes` are the ones of the embedding model in use (each model has its own).
 * Embedding takes time (the model runs on the phone), so never call this from the main thread.
 * `onProgress` is told each step as it happens.
 */
fun buildReferences(
    sentences: List<Sentence>,
    chapterIdeas: List<ChapterIdeas>,
    embedder: TextEmbedder,
    prefixes: EmbeddingPrefixes = EMBEDDING_GEMMA_PREFIXES,
    onProgress: (NotesStep) -> Unit = {},
): List<ChapterNotes> {
    val windowVectors = transcriptVectors(sentences, embedder, prefixes) {
        onProgress(NotesStep.SentencesRead(it, sentences.size))
    }

    return matchIdeas(windowVectors, chapterIdeas, embedder, prefixes, onProgress)
}

internal fun matchIdeas(
    windowVectors: List<FloatArray>,
    chapterIdeas: List<ChapterIdeas>,
    embedder: TextEmbedder,
    prefixes: EmbeddingPrefixes,
    onProgress: (NotesStep) -> Unit,
): List<ChapterNotes> {
    val ideaCount = chapterIdeas.sumOf { it.ideas.size }
    var ideasDone = 0

    return chapterIdeas.map { item ->
        val ideasWithReferences = item.ideas.map { idea ->
            val ideaVector = embedder.embed(prefixes.queryText("${idea.title} ${idea.description}"))
            val groups = findReferenceGroups(
                windowVectors = windowVectors,
                ideaVector = ideaVector,
                chapterStart = item.chapter.start,
                chapterEnd = item.chapter.end,
            )
            onProgress(NotesStep.IdeasMatched(++ideasDone, ideaCount))
            IdeaWithReferences(idea, groups)
        }
        ChapterNotes(item.chapter, ideasWithReferences)
    }
}

// Keep only the sentences in the current window. TextEmbedder returns unit vectors.
internal fun transcriptVectors(
    sentences: List<Sentence>,
    embedder: TextEmbedder,
    prefixes: EmbeddingPrefixes,
    onSentenceRead: (Int) -> Unit,
): List<FloatArray> {
    val width = minOf(EMBED_WINDOW, sentences.size)
    val recent = ArrayDeque<FloatArray>()
    val windows = mutableListOf<FloatArray>()
    sentences.forEachIndexed { index, sentence ->
        recent.addLast(embedder.embed(prefixes.documentText(sentence.text)))
        if (recent.size == width) {
            val sum = FloatArray(recent.first().size)
            for (vector in recent) {
                for (i in sum.indices) sum[i] += vector[i]
            }
            windows.add(normalized(sum))
            recent.removeFirst()
        }
        onSentenceRead(index + 1)
    }
    return windows
}
