package com.example.playmark

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// Downloads the embedding models (files of hundreds of MB) and checks them.
// The logic follows ModelManager of the speech-android project: download into a ".part" file,
// resume it with a "Range" request after an interruption, retry with growing waits, and move the
// file into place only when it is complete. On top of that this one checks the free space first,
// checks the SHA-256 of the finished file, and can be cancelled.

/** Thrown when a download cannot succeed, or the file is not what was expected. The message says why. */
class ModelDownloadException(message: String) : Exception(message)

enum class DownloadPhase { DOWNLOADING, VERIFYING }

/** How far a download is: bytes done out of the total, in the current phase. */
data class DownloadProgress(
    val phase: DownloadPhase,
    val bytesDone: Long,
    val totalBytes: Long,
    val secondsRemaining: Long? = null,
) {
    /** From 0.0 to 1.0. */
    val fraction: Double
        get() = if (totalBytes <= 0) 0.0 else (bytesDone.toDouble() / totalBytes).coerceIn(0.0, 1.0)
}

/**
 * Keeps the model files in `folder` (for the app: files/models).
 * Not safe to use for the same model from several places at the same time.
 *
 * `freeSpaceBytes` and `pause` are what the tests replace: how much space is free, and how to wait
 * between two attempts.
 */
class ModelDownloader(
    private val folder: File,
    private val http: ModelHttp = HttpUrlConnectionModelHttp(),
    private val freeSpaceBytes: () -> Long = { folder.usableSpace },
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
) {

    /** Where the file of a model is (or will be) once downloaded. */
    fun fileFor(model: EmbeddingModel): File = File(folder, model.fileName)

    /**
     * True when the file of the model is complete: it has the expected size. Its SHA-256 was
     * checked when it was downloaded, and is not computed again each time (it takes seconds).
     */
    fun isDownloaded(model: EmbeddingModel): Boolean {
        val file = fileFor(model)
        return file.isFile && file.length() == model.sizeBytes
    }

    /** How many bytes of a started download are already on the phone (0 if none). */
    fun partialBytes(model: EmbeddingModel): Long {
        val part = partFileFor(model)
        return if (part.isFile) part.length() else 0L
    }

    /** Deletes the file of a model, and any unfinished download of it, to free space. */
    fun delete(model: EmbeddingModel) {
        fileFor(model).delete()
        partFileFor(model).delete()
    }

    /**
     * Makes sure the model is on the phone, downloading it if needed, and returns its file.
     *
     * An interrupted download is kept and continued next time. The coroutine can be cancelled: the
     * download then stops and what was downloaded is kept. Throws ModelDownloadException (with a
     * clear message) when it cannot succeed, for example without enough free space.
     */
    suspend fun ensureModel(
        model: EmbeddingModel,
        onProgress: (DownloadProgress) -> Unit = {},
    ): File {
        return withContext(Dispatchers.IO) {
            val checkCancelled: () -> Unit = { ensureActive() }

            folder.mkdirs()
            val finalFile = fileFor(model)
            if (isDownloaded(model)) return@withContext finalFile
            // A file of the wrong size is damaged, or from another version of the model.
            finalFile.delete()

            val partFile = partFileFor(model)
            downloadIntoPartFile(model, partFile, onProgress, checkCancelled)
            checkChecksum(model, partFile, onProgress, checkCancelled)
            moveIntoPlace(partFile, finalFile)
            finalFile
        }
    }

    private fun partFileFor(model: EmbeddingModel) = File(folder, model.fileName + PART_SUFFIX)

    /** Tries up to MAX_ATTEMPTS times, waiting longer after each failure, until the file is complete. */
    private fun downloadIntoPartFile(
        model: EmbeddingModel,
        partFile: File,
        onProgress: (DownloadProgress) -> Unit,
        checkCancelled: () -> Unit,
    ) {
        var lastProblem = "no answer"
        for (attempt in 1..MAX_ATTEMPTS) {
            checkCancelled()
            if (attempt > 1) pause(retryPauseMillis(attempt))
            try {
                downloadOnce(model, partFile, onProgress, checkCancelled)
                return
            } catch (error: IOException) {
                // A connection problem, a busy server, an incomplete file: try again, continuing the file.
                lastProblem = error.message ?: error.javaClass.simpleName
            }
        }
        throw ModelDownloadException(
            "The download failed after $MAX_ATTEMPTS attempts: $lastProblem. " +
                "What was downloaded is kept, so you can try again.",
        )
    }

    /**
     * One attempt: asks for the rest of the file (from the end of what is already in the part
     * file) and appends it. Throws IOException for anything worth trying again, and
     * ModelDownloadException for what no retry can fix.
     */
    private fun downloadOnce(
        model: EmbeddingModel,
        partFile: File,
        onProgress: (DownloadProgress) -> Unit,
        checkCancelled: () -> Unit,
    ) {
        var existing = if (partFile.isFile) partFile.length() else 0L
        if (existing > model.sizeBytes) {
            partFile.delete() // it cannot be a part of this file
            existing = 0L
        }
        if (existing == model.sizeBytes) return // everything is already here

        requireFreeSpace(model.sizeBytes - existing)

        http.get(model.downloadUrl, existing).use { response ->
            when {
                response.code == 200 || response.code == 206 -> Unit
                // The server did not accept our starting point: start again from the beginning.
                response.code == 416 -> {
                    partFile.delete()
                    throw IOException("The server refused to continue the file (HTTP 416)")
                }
                // Busy (5xx) or "too many requests" (429): worth trying again later.
                response.code >= 500 || response.code == 429 -> throw IOException("HTTP ${response.code}")
                else -> throw ModelDownloadException("The server refused the download (HTTP ${response.code}).")
            }

            // Code 206 means "the rest of the file", to be added to what we have. Code 200 means the
            // server sent the whole file (it ignored our starting point), so we start the file again.
            val append = response.code == 206 && existing > 0
            val body = response.body ?: throw IOException("The server sent no data")

            var done = if (append) existing else 0L
            var lastReported = done
            val startingBytes = done
            val startedAt = System.nanoTime()
            fun reportProgress() {
                val elapsedSeconds = (System.nanoTime() - startedAt) / 1_000_000_000.0
                val downloaded = done - startingBytes
                val remaining = if (elapsedSeconds >= 1 && downloaded > 0) {
                    kotlin.math.ceil((model.sizeBytes - done).coerceAtLeast(0).toDouble() * elapsedSeconds / downloaded).toLong()
                } else null
                onProgress(DownloadProgress(DownloadPhase.DOWNLOADING, done, model.sizeBytes, remaining))
            }
            reportProgress()

            FileOutputStream(partFile, append).use { output ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    val count = body.read(buffer)
                    if (count == -1) break
                    output.write(buffer, 0, count)
                    done += count
                    checkCancelled()
                    // Telling the screen every few KB would make it do far too much work.
                    if (done - lastReported >= PROGRESS_STEP_BYTES) {
                        reportProgress()
                        lastReported = done
                    }
                }
            }
            reportProgress()
        }

        if (partFile.length() != model.sizeBytes) {
            throw IOException("Incomplete download: got ${partFile.length()} of ${model.sizeBytes} bytes")
        }
    }

    private fun requireFreeSpace(bytesNeeded: Long) {
        val free = freeSpaceBytes()
        if (free < bytesNeeded + FREE_SPACE_MARGIN_BYTES) {
            val neededMb = (bytesNeeded + FREE_SPACE_MARGIN_BYTES) / 1_000_000
            throw ModelDownloadException(
                "Not enough free space: about $neededMb MB are needed and ${free / 1_000_000} MB are free.",
            )
        }
    }

    /** Reads the finished file and compares its SHA-256 with the expected one. Deletes it if different. */
    private fun checkChecksum(
        model: EmbeddingModel,
        partFile: File,
        onProgress: (DownloadProgress) -> Unit,
        checkCancelled: () -> Unit,
    ) {
        val digest = MessageDigest.getInstance("SHA-256")
        var done = 0L
        var lastReported = 0L
        onProgress(DownloadProgress(DownloadPhase.VERIFYING, 0, model.sizeBytes))

        partFile.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                digest.update(buffer, 0, count)
                done += count
                checkCancelled()
                if (done - lastReported >= PROGRESS_STEP_BYTES) {
                    onProgress(DownloadProgress(DownloadPhase.VERIFYING, done, model.sizeBytes))
                    lastReported = done
                }
            }
        }

        val actual = digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        if (!actual.equals(model.sha256, ignoreCase = true)) {
            partFile.delete()
            throw ModelDownloadException(
                "The downloaded file is damaged: its checksum does not match. It was deleted; try again.",
            )
        }
        onProgress(DownloadProgress(DownloadPhase.VERIFYING, model.sizeBytes, model.sizeBytes))
    }

    private fun moveIntoPlace(partFile: File, finalFile: File) {
        if (!partFile.renameTo(finalFile)) {
            // Renaming can fail on some file systems: copy instead.
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }
    }

    companion object {
        const val PART_SUFFIX = ".part"
        const val MAX_ATTEMPTS = 5
        private const val RETRY_PAUSE_MS = 2_000L
        private const val BUFFER_SIZE = 64 * 1024
        private const val PROGRESS_STEP_BYTES = 1_000_000L
        private const val FREE_SPACE_MARGIN_BYTES = 50_000_000L

        /** How long to wait before attempt number `attempt` (2 or more): 2 s, 4 s, 6 s, ... */
        fun retryPauseMillis(attempt: Int): Long = RETRY_PAUSE_MS * (attempt - 1)
    }
}
