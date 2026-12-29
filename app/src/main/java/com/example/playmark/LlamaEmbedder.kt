package com.example.playmark

/**
 * Turns texts into vectors with an embedding model, running on the phone through llama.cpp.
 *
 * Loading the model takes a moment, so create it once and reuse it. Close it when done: it
 * frees the memory of the model.
 *
 * Use one LlamaEmbedder from ONE thread at a time (for example always inside the same
 * coroutine, or on a single-thread executor), and never from the main thread: loading and
 * computing take time.
 *
 * `contextSize` is the largest number of tokens in one text. A longer text is cut. A token is a
 * piece of a word; a sentence has roughly 1.3 tokens per word.
 */
class LlamaEmbedder(
    modelPath: String,
    val contextSize: Int = DEFAULT_CONTEXT_SIZE,
    threads: Int = DEFAULT_THREADS,
    private val batchSize: Int = 1,
) : TextEmbedder, AutoCloseable {

    val capacity = minOf(contextSize * batchSize, maxOf(contextSize, 2048))
    private var handle: Long = NativeEmbedder.nativeLoad(modelPath, contextSize, threads, batchSize, capacity)

    /** The size of the vectors: 768 for EmbeddingGemma. */
    val dimension: Int = NativeEmbedder.nativeDimension(handle)

    /**
     * The vector of the text, already scaled to length 1, so that the dot product of two vectors
     * is their cosine similarity. Add the task prefix to the text before calling this.
     */
    override fun embed(text: String): FloatArray = embedBatch(listOf(text)).single()

    fun embedBatch(texts: List<String>): List<FloatArray> {
        require(texts.size in 1..batchSize)
        val bytes = Array(texts.size) { texts[it].toByteArray(Charsets.UTF_8) }
        return NativeEmbedder.nativeEmbedBatch(openHandle(), bytes).map(::normalized)
    }

    /** How many tokens the text has. If it is more than [contextSize], [embed] cuts the text. */
    fun countTokens(text: String): Int {
        return NativeEmbedder.nativeCountTokens(openHandle(), text.toByteArray(Charsets.UTF_8))
    }

    override fun close() {
        if (handle != 0L) {
            NativeEmbedder.nativeFree(handle)
            handle = 0L
        }
    }

    private fun openHandle(): Long {
        check(handle != 0L) { "The embedder was closed." }
        return handle
    }

    companion object {
        /**
         * The most tokens in one text. The model accepts much more, but windows of three sentences
         * are far shorter, and a smaller limit saves memory. A longer text is cut (and the benchmark
         * screen shows how many windows are).
         */
        const val DEFAULT_CONTEXT_SIZE = 512
        const val DEFAULT_THREADS = 2
    }
}
