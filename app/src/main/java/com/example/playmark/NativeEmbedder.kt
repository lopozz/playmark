package com.example.playmark

/**
 * The Kotlin side of the native bridge: each "external fun" is implemented in C++ in
 * app/src/main/cpp/embedder.cpp. The library is loaded once, the first time this object is used.
 *
 * This is the low-level layer: use LlamaEmbedder instead, which is safer and easier.
 * A native error is reported as an IllegalStateException with a readable message.
 */
object NativeEmbedder {

    private external fun hasDotProduct(): Boolean

    init {
        val fast = if (System.getProperty("os.arch").orEmpty() in listOf("aarch64", "arm64")) {
            System.loadLibrary("playmark_features")
            hasDotProduct()
        } else false
        System.loadLibrary(if (fast) "playmark_dotprod" else "playmark_native")
    }

    /** A text listing the CPU features that llama.cpp uses on this device. */
    external fun nativeSystemInfo(): String

    /** Loads the model file and returns a handle: a number that stands for the loaded model. */
    external fun nativeLoad(modelPath: String, contextSize: Int, threads: Int, batchSize: Int, capacity: Int): Long

    /** The size of the vectors that the model makes. */
    external fun nativeDimension(handle: Long): Int

    /** How many tokens the text has (the text is given as UTF-8 bytes), before any cutting. */
    external fun nativeCountTokens(handle: Long, textUtf8: ByteArray): Int

    /** The vector of a text (given as UTF-8 bytes), not yet scaled to length 1. */
    external fun nativeEmbedBatch(handle: Long, texts: Array<ByteArray>): Array<FloatArray>

    /** Frees the model. The handle must not be used after this. */
    external fun nativeFree(handle: Long)
}
