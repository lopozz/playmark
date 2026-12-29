package com.example.playmark

import android.content.Context
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancelAndJoin

/**
 * Runs the embedding benchmark with the given settings and returns the text of the report (or the
 * reason it could not run). The benchmark sums sentence vectors across the full transcript. The model is loaded, measured and released.
 *
 * It takes a while and uses all the threads asked for, so it runs in the background.
 * `onProgress` is told in words what is happening.
 */
suspend fun runBenchmark(
    context: Context,
    model: EmbeddingModel,
    modelFile: File,
    threads: Int,
    contextSize: Int,
    runs: Int,
    videoUrl: String,
    onProgress: (String) -> Unit,
): String {
    return withContext(Dispatchers.Default) {
        try {
            val videoId = extractVideoId(videoUrl) ?: return@withContext "That is not a YouTube link."

            onProgress("Getting the transcript...")
            val sentences = parseCaptions(fetchCaptions(videoUrl, "en"))
            if (sentences.isEmpty()) return@withContext "The captions of this video are empty."

            onProgress("Loading the model...")
            val memoryBeforeLoad = currentMemoryMb()
            var sampledPeak = memoryBeforeLoad
            val sampler = launch(Dispatchers.IO) {
                while (true) {
                    sampledPeak = maxOf(sampledPeak, currentMemoryMb())
                    delay(100)
                }
            }
            try {
                val loadStart = System.nanoTime()
                val embedder = LlamaEmbedder(modelFile.path, contextSize, threads)
                val loadMillis = (System.nanoTime() - loadStart) / 1_000_000

                embedder.use {
                    val memoryAfterLoad = currentMemoryMb()

                    onProgress("Checking the vectors...")
                    val sanityCheck = runSanityCheck(embedder, model.prefixes)

                    val result = runSentenceBenchmark(
                        sentences, model.prefixes, contextSize, runs, embedder,
                        embedder::countTokens, onProgress,
                    )

                    sampler.cancelAndJoin()
                    val afterRuns = currentMemoryMb()
                    formatBenchmarkReport(
                        BenchmarkReportInput(
                            device = deviceSummary(),
                            cpuFeatures = NativeEmbedder.nativeSystemInfo(),
                            model = model,
                            threads = threads,
                            contextSize = contextSize,
                            videoId = videoId,
                            loadMillis = loadMillis,
                            memoryBeforeLoadMb = memoryBeforeLoad,
                            memoryAfterLoadMb = memoryAfterLoad,
                            memoryAfterRunsMb = afterRuns,
                            peakMemoryMb = maxOf(sampledPeak, memoryAfterLoad, afterRuns),
                            sanityCheck = sanityCheck,
                            result = result,
                        ),
                    )
                }
            } finally {
                sampler.cancel()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: CaptionsException) {
            error.message ?: "No captions."
        } catch (error: Throwable) {
            "The benchmark failed: ${error.javaClass.simpleName}: ${error.message}"
        }
    }
}
