package com.example.playmark

/**
 * Anything that can turn a text into a vector. The real one is LlamaEmbedder (the model on the
 * phone); the tests use a simple fake, so the logic around it can be tested without a model.
 *
 * The vector must already be scaled to length 1 (see normalized()), so that the dot product of
 * two vectors is their cosine similarity.
 */
fun interface TextEmbedder {
    fun embed(text: String): FloatArray
}
