package com.example.playmark

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelDownloaderTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    // The "model": 250,000 bytes that are not all the same, so that a wrong order or a repeated
    // piece would be noticed.
    private val data = ByteArray(250_000) { (it * 31 % 251).toByte() }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private val model = EmbeddingModel(
        id = "test",
        displayName = "Test model",
        repository = "owner/repository",
        revision = "0".repeat(40),
        fileName = "test.gguf",
        sizeBytes = data.size.toLong(),
        sha256 = sha256(data),
        prefixes = EmbeddingPrefixes(document = "", query = ""),
    )

    private val folder get() = File(temporaryFolder.root, "models")
    private val partFile get() = File(folder, "test.gguf.part")
    private val finalFile get() = File(folder, "test.gguf")
    private val pauses = mutableListOf<Long>()

    // What the fake server does for one request.
    private sealed interface Reply {
        object Normal : Reply // sends the file from the asked position (code 206, or 200 from the start)
        object IgnoreRange : Reply // sends the whole file with code 200, whatever position was asked
        data class Status(val code: Int) : Reply // answers with this code and no file
        data class BreakAfter(val bytes: Int) : Reply // loses the connection after this many bytes
        data class EndsEarly(val bytes: Int) : Reply // sends this many bytes and then stops, without error
        data class NoAnswer(val message: String) : Reply // no answer at all
    }

    // A stream that gives `breakAfter` bytes and then fails, like a lost connection.
    private class BreakingStream(private val bytes: ByteArray, private val breakAfter: Int) : InputStream() {
        private var position = 0

        override fun read(): Int {
            if (position >= breakAfter) throw IOException("connection lost")
            return if (position < bytes.size) bytes[position++].toInt() and 0xff else -1
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (position >= breakAfter) throw IOException("connection lost")
            if (position >= bytes.size) return -1
            val count = minOf(length, breakAfter - position, bytes.size - position)
            System.arraycopy(bytes, position, buffer, offset, count)
            position += count
            return count
        }
    }

    // A fake server for `data`. Each request takes the next scripted reply; when there are none
    // left, it behaves normally. It remembers the position each request asked for.
    private class FakeModelHttp(private val data: ByteArray, vararg replies: Reply) : ModelHttp {
        private val script = ArrayDeque(replies.toList())
        val requestedStarts = mutableListOf<Long>()

        override fun get(url: String, startByte: Long): HttpDownload {
            requestedStarts.add(startByte)
            val rest = data.copyOfRange(startByte.toInt(), data.size)
            val normalCode = if (startByte > 0) 206 else 200
            return when (val reply = script.removeFirstOrNull() ?: Reply.Normal) {
                Reply.Normal -> HttpDownload(normalCode, ByteArrayInputStream(rest))
                Reply.IgnoreRange -> HttpDownload(200, ByteArrayInputStream(data))
                is Reply.Status -> HttpDownload(reply.code, ByteArrayInputStream("error".toByteArray()))
                is Reply.BreakAfter -> HttpDownload(normalCode, BreakingStream(rest, reply.bytes))
                is Reply.EndsEarly -> HttpDownload(normalCode, ByteArrayInputStream(rest.copyOf(reply.bytes)))
                is Reply.NoAnswer -> throw IOException(reply.message)
            }
        }
    }

    private fun downloader(http: ModelHttp, freeSpace: Long = Long.MAX_VALUE) =
        ModelDownloader(folder, http, freeSpaceBytes = { freeSpace }, pause = { pauses.add(it) })

    private fun download(http: ModelHttp, progress: MutableList<DownloadProgress> = mutableListOf()): File =
        runBlocking { downloader(http).ensureModel(model) { progress.add(it) } }

    private fun writePart(byteCount: Int) {
        folder.mkdirs()
        partFile.writeBytes(data.copyOf(byteCount))
    }

    // ---- the normal case ----

    @Test
    fun downloadsTheFileChecksItAndLeavesNoPartFile() {
        val progress = mutableListOf<DownloadProgress>()

        val file = download(FakeModelHttp(data), progress)

        assertEquals(finalFile, file)
        assertArrayEquals(data, file.readBytes())
        assertFalse(partFile.exists())
        assertTrue(pauses.isEmpty())
        // The progress goes through the download, then through the check of the file.
        assertEquals(DownloadProgress(DownloadPhase.DOWNLOADING, model.sizeBytes, model.sizeBytes), progress.last { it.phase == DownloadPhase.DOWNLOADING })
        assertEquals(DownloadPhase.VERIFYING, progress.last().phase)
        assertEquals(1.0, progress.last().fraction, 0.0)
    }

    @Test
    fun aCompleteFileIsNotDownloadedAgain() {
        folder.mkdirs()
        finalFile.writeBytes(data)
        val http = FakeModelHttp(data)

        val file = download(http)

        assertEquals(finalFile, file)
        assertTrue(http.requestedStarts.isEmpty())
    }

    @Test
    fun aFileOfTheWrongSizeIsReplaced() {
        folder.mkdirs()
        finalFile.writeBytes(ByteArray(10))

        val file = download(FakeModelHttp(data))

        assertArrayEquals(data, file.readBytes())
    }

    // ---- resuming ----

    @Test
    fun anUnfinishedDownloadIsContinuedFromWhereItStopped() {
        writePart(100_000)
        val http = FakeModelHttp(data)

        val file = download(http)

        assertEquals(listOf(100_000L), http.requestedStarts)
        assertArrayEquals(data, file.readBytes())
    }

    @Test
    fun aLostConnectionIsFollowedByAnotherAttemptThatContinuesTheFile() {
        val http = FakeModelHttp(data, Reply.BreakAfter(70_000))

        val file = download(http)

        assertEquals(listOf(0L, 70_000L), http.requestedStarts)
        assertEquals(listOf(2_000L), pauses)
        assertArrayEquals(data, file.readBytes())
    }

    @Test
    fun anAnswerThatEndsTooEarlyCountsAsIncompleteAndIsContinued() {
        val http = FakeModelHttp(data, Reply.EndsEarly(1_000))

        val file = download(http)

        assertEquals(listOf(0L, 1_000L), http.requestedStarts)
        assertArrayEquals(data, file.readBytes())
    }

    @Test
    fun whenTheServerIgnoresTheStartingPointTheFileIsStartedAgainWithoutRepeatedPieces() {
        writePart(50_000)
        val http = FakeModelHttp(data, Reply.IgnoreRange)

        val file = download(http)

        assertEquals(listOf(50_000L), http.requestedStarts)
        assertArrayEquals(data, file.readBytes()) // not 50,000 bytes too long
    }

    @Test
    fun whenTheServerRefusesTheStartingPointTheFileIsStartedAgain() {
        writePart(1_000)
        val http = FakeModelHttp(data, Reply.Status(416))

        val file = download(http)

        assertEquals(listOf(1_000L, 0L), http.requestedStarts)
        assertArrayEquals(data, file.readBytes())
    }

    @Test
    fun anUnfinishedFileLongerThanTheModelIsThrownAway() {
        folder.mkdirs()
        partFile.writeBytes(ByteArray(data.size + 10))
        val http = FakeModelHttp(data)

        val file = download(http)

        assertEquals(listOf(0L), http.requestedStarts)
        assertArrayEquals(data, file.readBytes())
    }

    // ---- retries and failures ----

    @Test
    fun aBusyServerIsAskedAgainAfterGrowingPauses() {
        val http = FakeModelHttp(data, Reply.Status(503), Reply.Status(429))

        val file = download(http)

        assertEquals(listOf(0L, 0L, 0L), http.requestedStarts)
        assertEquals(listOf(2_000L, 4_000L), pauses)
        assertArrayEquals(data, file.readBytes())
    }

    @Test
    fun aRefusalFromTheServerStopsAtOnceWithAClearMessage() {
        val http = FakeModelHttp(data, Reply.Status(404))

        val error = assertThrows(ModelDownloadException::class.java) { download(http) }

        assertEquals("The server refused the download (HTTP 404).", error.message)
        assertEquals(1, http.requestedStarts.size)
        assertTrue(pauses.isEmpty())
    }

    @Test
    fun givesUpAfterFiveAttemptsAndKeepsWhatWasDownloaded() {
        writePart(1_000)
        val http = FakeModelHttp(data, *Array(5) { Reply.NoAnswer("no network") })

        val error = assertThrows(ModelDownloadException::class.java) { download(http) }

        assertEquals(5, http.requestedStarts.size)
        assertEquals(listOf(2_000L, 4_000L, 6_000L, 8_000L), pauses)
        assertEquals(
            "The download failed after 5 attempts: no network. What was downloaded is kept, so you can try again.",
            error.message,
        )
        assertTrue(partFile.exists()) // so that the next try can continue
    }

    @Test
    fun theWaitBeforeAnAttemptGrowsEachTime() {
        assertEquals(2_000L, ModelDownloader.retryPauseMillis(2))
        assertEquals(4_000L, ModelDownloader.retryPauseMillis(3))
        assertEquals(8_000L, ModelDownloader.retryPauseMillis(5))
    }

    // ---- checks ----

    @Test
    fun aFileWhoseChecksumIsWrongIsDeletedAndReported() {
        val wrongModel = model.copy(sha256 = "0".repeat(64))

        val error = assertThrows(ModelDownloadException::class.java) {
            runBlocking { downloader(FakeModelHttp(data)).ensureModel(wrongModel) }
        }

        assertEquals(
            "The downloaded file is damaged: its checksum does not match. It was deleted; try again.",
            error.message,
        )
        assertFalse(partFile.exists())
        assertFalse(finalFile.exists())
    }

    @Test
    fun withoutEnoughFreeSpaceNothingIsDownloaded() {
        val http = FakeModelHttp(data)

        val error = assertThrows(ModelDownloadException::class.java) {
            runBlocking { downloader(http, freeSpace = 1_000).ensureModel(model) }
        }

        assertTrue(error.message!!.startsWith("Not enough free space"))
        assertTrue(http.requestedStarts.isEmpty())
    }

    @Test
    fun theSpaceAlreadyUsedByAnUnfinishedDownloadIsNotNeededAgain() {
        writePart(data.size - 100) // only 100 bytes are missing
        val freeJustEnough = 100 + 50_000_000L // the missing bytes plus the safety margin

        val file = runBlocking { downloader(FakeModelHttp(data), freeSpace = freeJustEnough).ensureModel(model) }

        assertArrayEquals(data, file.readBytes())
    }

    // ---- cancelling and housekeeping ----

    @Test
    fun cancellingStopsTheDownloadAndKeepsWhatWasDownloaded() {
        runBlocking {
            val job = launch(Dispatchers.Default) {
                val thisJob = coroutineContext[Job]!!
                downloader(FakeModelHttp(data)).ensureModel(model) { thisJob.cancel() }
            }
            job.join()

            assertTrue(job.isCancelled)
            assertFalse(finalFile.exists())
            assertTrue(partFile.exists())
        }
    }

    @Test
    fun knowsWhetherAModelIsThereAndHowMuchOfItIs() {
        val downloader = downloader(FakeModelHttp(data))
        assertFalse(downloader.isDownloaded(model))
        assertEquals(0L, downloader.partialBytes(model))

        writePart(1_234)
        assertEquals(1_234L, downloader.partialBytes(model))
        assertFalse(downloader.isDownloaded(model))

        download(FakeModelHttp(data))
        assertTrue(downloader.isDownloaded(model))
    }

    @Test
    fun deletingRemovesTheFileAndTheUnfinishedDownload() {
        folder.mkdirs()
        finalFile.writeBytes(data)
        partFile.writeBytes(ByteArray(5))

        downloader(FakeModelHttp(data)).delete(model)

        assertFalse(finalFile.exists())
        assertFalse(partFile.exists())
    }

    @Test
    fun theProgressFractionGoesFromZeroToOne() {
        assertEquals(0.0, DownloadProgress(DownloadPhase.DOWNLOADING, 0, 200).fraction, 0.0)
        assertEquals(0.25, DownloadProgress(DownloadPhase.DOWNLOADING, 50, 200).fraction, 0.0)
        assertEquals(1.0, DownloadProgress(DownloadPhase.VERIFYING, 200, 200).fraction, 0.0)
        assertEquals(0.0, DownloadProgress(DownloadPhase.DOWNLOADING, 5, 0).fraction, 0.0) // unknown size
    }
}
