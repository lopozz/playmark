package com.example.playmark

/**
 * What a benchmark measured. `tokenCounts` is the number of tokens of each text before any cutting;
 * a text longer than `contextSize` is cut by the embedder, so only `contextSize` of its tokens count
 * as work. `runMillis` is the total time of each timed run (all the texts); `warmUpMillis` is the
 * time of the warm-up, which is not counted in the results.
 */
class EmbeddingBenchmarkResult(
    val tokenCounts: List<Int>,
    val contextSize: Int,
    val warmUpMillis: Long,
    val runMillis: List<Long>,
    val summedWindows: Int,
) {
    val textCount: Int get() = tokenCounts.size

    /** The tokens that one run processes. */
    val tokensPerRun: Int get() = tokenCounts.sumOf { minOf(it, contextSize) }

    /** How many texts are longer than the context, so that their end is cut. */
    val textsCut: Int get() = tokenCounts.count { it > contextSize }

    /** The tokens of a text, over all the texts. */
    val tokenStats: SummaryStats get() = SummaryStats.of(tokenCounts.map { it.toDouble() })

    /** The time per text, in ms, over the runs. */
    val msPerText: SummaryStats get() = SummaryStats.of(runMillis.map { it.toDouble() / textCount.coerceAtLeast(1) })

    /** The time per token, in ms, over the runs. */
    val msPerToken: SummaryStats
        get() = SummaryStats.of(runMillis.map { it.toDouble() / tokensPerRun.coerceAtLeast(1) })

    /** The number of tokens processed per second, over the runs. */
    val tokensPerSecond: SummaryStats
        get() = SummaryStats.of(runMillis.map { tokensPerRun * 1000.0 / it.coerceAtLeast(1) })
}

/**
 * A quick check that the vectors make sense, useful when comparing models: a question must be
 * clearly closer to a passage about the same thing than to a passage about something else.
 * `related` and `unrelated` are the similarities (the dot product of the two vectors).
 */
data class SanityCheck(val related: Double, val unrelated: Double) {
    val passes: Boolean get() = related > unrelated + MINIMUM_GAP

    companion object {
        const val MINIMUM_GAP = 0.1
    }
}

fun runSanityCheck(
    embedder: TextEmbedder,
    prefixes: EmbeddingPrefixes,
): SanityCheck {
    val texts = listOf(
        prefixes.queryText("How can I stop being afraid of failing?"),
        prefixes.documentText("The worst outcome in the world is not having self-esteem, because the fear of failing holds you back."),
        prefixes.documentText("Preheat the oven to 200 degrees and bake the bread for thirty minutes until it is golden."),
    )
    val vectors = texts.map(embedder::embed)
    return SanityCheck(dot(vectors[0], vectors[1]), dot(vectors[0], vectors[2]))
}

// Time the same full transcript pass as note creation, including the window sums.
internal fun runSentenceBenchmark(
    sentences: List<Sentence>,
    prefixes: EmbeddingPrefixes,
    contextSize: Int,
    runs: Int,
    embedder: TextEmbedder,
    countTokens: (String) -> Int,
    onProgress: (String) -> Unit,
): EmbeddingBenchmarkResult {
    require(sentences.isNotEmpty() && runs > 0)
    onProgress("Counting the tokens...")
    val counts = sentences.map { countTokens(prefixes.documentText(it.text)) }
    onProgress("Warm-up (not counted)...")
    val startWarmup = System.nanoTime()
    embedder.embed(prefixes.documentText(sentences.first().text))
    val warmup = (System.nanoTime() - startWarmup) / 1_000_000
    var windows = 0
    val times = (1..runs).map { run ->
        val start = System.nanoTime()
        windows = transcriptVectors(sentences, embedder, prefixes) {
            onProgress("Run $run of $runs: sentence $it of ${sentences.size}")
        }.size
        (System.nanoTime() - start) / 1_000_000
    }
    return EmbeddingBenchmarkResult(counts, contextSize, warmup, times, summedWindows = windows)
}
