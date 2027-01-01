package com.example.playmark

import java.io.File
import java.security.MessageDigest

// The readable answers of the LLM for a video whose run has not finished: the next try asks only for
// what is missing. It is deleted when the ideas are saved.

private const val FOLDER = "answers"
private const val KEEP_MILLIS = 7 * 24 * 60 * 60 * 1000L

class CachedAnswer(val model: String, val content: String)

/** An answer is found by the exact request it answers: with another prompt it is not reused. */
class AnswerCache(cacheDir: File, videoId: String) {
    private val directory = File(File(cacheDir, FOLDER), videoId)

    private fun fileFor(prompt: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(prompt.toByteArray())
        return File(directory, hash.joinToString("") { "%02x".format(it) })
    }

    // The cache is an extra: if a file cannot be read or written, the model is simply asked.
    fun get(prompt: String): CachedAnswer? = runCatching {
        val text = fileFor(prompt).readText()
        CachedAnswer(text.substringBefore('\n'), text.substringAfter('\n'))
    }.getOrNull()

    fun put(prompt: String, model: String, content: String) {
        runCatching {
            directory.mkdirs()
            val temp = File.createTempFile("answer", ".tmp", directory)
            temp.writeText("$model\n$content")
            temp.renameTo(fileFor(prompt))
        }
    }

    /** True if nothing is kept from an earlier try. */
    val isEmpty: Boolean get() = directory.list().isNullOrEmpty()

    fun clear() {
        directory.deleteRecursively()
    }

    companion object {
        /** Forgets the videos that were given up: nothing new for them in a week. */
        fun prune(cacheDir: File, now: Long = System.currentTimeMillis()) {
            for (video in File(cacheDir, FOLDER).listFiles().orEmpty()) {
                val newest = video.listFiles().orEmpty().maxOfOrNull { it.lastModified() } ?: 0L
                if (now - newest > KEEP_MILLIS) video.deleteRecursively()
            }
        }
    }
}
