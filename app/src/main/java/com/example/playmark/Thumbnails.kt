package com.example.playmark

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

// The small picture of each video in the library.
//
// It is downloaded once from YouTube, made small (128x72, about 5 KB) and kept in a file, so that
// the library looks right offline and costs almost no space. In memory only a few are kept at once.

/** Where YouTube keeps the picture of a video: 16:9, 320x180, without black bars. */
fun thumbnailUrl(videoId: String): String = "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"

private val videoIdPattern = Regex("[A-Za-z0-9_-]{11}")

/** The name of the file of a video's picture. An id with other characters is refused, so that no path can be built from it. */
fun thumbnailFileName(videoId: String): String {
    require(videoIdPattern.matches(videoId)) { "Not a video id." }
    return "$videoId.jpg"
}

class ThumbnailStore(private val directory: File) {
    // At most about 2 MB of pictures in memory (about 55 of them); the oldest ones go out first.
    private val inMemory = object : LruCache<String, Bitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    // The videos whose picture could not be had: not asked again until the app is restarted.
    private val failed = mutableSetOf<String>()

    /** The picture of a video: from memory, from its file, or else downloaded now. Null if it cannot be had. */
    suspend fun load(videoId: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(directory, thumbnailFileName(videoId))

        val inMemoryAlready = inMemory.get(videoId)
        if (inMemoryAlready != null) return@withContext inMemoryAlready
        if (synchronized(failed) { videoId in failed }) return@withContext null

        val bitmap = readFile(file) ?: download(videoId, file)
        if (bitmap != null) inMemory.put(videoId, bitmap) else synchronized(failed) { failed.add(videoId) }
        bitmap
    }

    /** Forgets the picture of a video (its notes were deleted). */
    fun delete(videoId: String) {
        inMemory.remove(videoId)
        synchronized(failed) { failed.remove(videoId) }
        File(directory, thumbnailFileName(videoId)).delete()
    }

    /** Deletes the pictures of the videos that are no longer in the library. */
    fun prune(keep: Set<String>) {
        for (file in directory.listFiles().orEmpty()) {
            if (file.nameWithoutExtension !in keep || file.extension != "jpg") {
                inMemory.remove(file.nameWithoutExtension)
                file.delete()
            }
        }
    }

    private fun readFile(file: File): Bitmap? =
        if (file.isFile) BitmapFactory.decodeFile(file.path) else null

    private fun download(videoId: String, file: File): Bitmap? {
        val bytes = fetch(thumbnailUrl(videoId)) ?: return null
        val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val small = Bitmap.createScaledBitmap(full, WIDTH, HEIGHT, true)
        if (small !== full) full.recycle()
        try {
            directory.mkdirs()
            val temp = File(directory, "$videoId.tmp")
            temp.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            if (!temp.renameTo(file)) temp.delete()
        } catch (_: IOException) {
            // The picture is still shown now; it will be asked again next time.
        }
        return small
    }

    private fun fetch(address: String): ByteArray? = try {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) null
            else connection.inputStream.use { it.readBytes() }.takeIf { it.size <= MAX_DOWNLOAD_BYTES }
        } finally {
            connection.disconnect()
        }
    } catch (_: IOException) {
        null
    }

    private companion object {
        const val WIDTH = 128
        const val HEIGHT = 72
        const val MEMORY_BYTES = 2 * 1024 * 1024
        const val MAX_DOWNLOAD_BYTES = 200_000
        const val TIMEOUT_MS = 10_000
    }
}
