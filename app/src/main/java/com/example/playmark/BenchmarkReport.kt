package com.example.playmark

import java.util.Locale
import kotlin.math.roundToInt

// The text report of a benchmark, to be read on the screen and copied to share. It starts with what
// was measured (device, model, settings) and ends with the results, so a pasted report is complete.

/** Everything the report says. Memory values are in MB, -1 when they could not be read. */
class BenchmarkReportInput(
    val device: String,
    val cpuFeatures: String,
    val model: EmbeddingModel,
    val threads: Int,
    val contextSize: Int,
    val videoId: String,
    val loadMillis: Long,
    val memoryBeforeLoadMb: Long,
    val memoryAfterLoadMb: Long,
    val memoryAfterRunsMb: Long,
    val peakMemoryMb: Long,
    val sanityCheck: SanityCheck?,
    val result: EmbeddingBenchmarkResult,
)

fun formatBenchmarkReport(input: BenchmarkReportInput): String {
    val result = input.result
    val tokens = result.tokenStats
    return buildString {
        appendLine("device    ${input.device}")
        // llama.cpp ends its list of features with " | ": the last bar is not needed.
        appendLine("cpu       ${input.cpuFeatures.trim().trimEnd('|').trim()}")
        appendLine("model     ${input.model.displayName}, ${input.model.sizeBytes / 1_000_000} MB")
        val runs = if (result.runMillis.size == 1) "1 run" else "${result.runMillis.size} runs"
        appendLine("settings  ${input.threads} threads, context ${input.contextSize}, ${result.textCount} sentences, $runs")
        val windows = if (result.summedWindows == 1) "1 window" else "${result.summedWindows} windows"
        appendLine("method    sentence sum, $windows, full transcript")
        appendLine("video     ${input.videoId}")
        appendLine()
        appendLine("load      ${seconds(input.loadMillis)}")
        appendLine(
            "memory    before load ${megabytes(input.memoryBeforeLoadMb)}, after load ${megabytes(input.memoryAfterLoadMb)}, " +
                "after runs ${megabytes(input.memoryAfterRunsMb)}, sampled peak ${megabytes(input.peakMemoryMb)}",
        )
        appendLine()
        appendLine("tokens    per sentence: min ${tokens.min.toInt()}, mean ${tokens.mean.roundToInt()}, max ${tokens.max.toInt()}")
        appendLine("          cut by the context limit: ${result.textsCut} of ${result.textCount} sentences")
        appendLine("warm-up   ${seconds(result.warmUpMillis)} (not counted)")
        appendLine()
        result.runMillis.forEachIndexed { index, millis -> appendLine("run ${index + 1}     ${seconds(millis)}") }
        appendLine("per sentence  ${result.msPerText.format(0)} ms")
        appendLine("per token   ${result.msPerToken.format(1)} ms")
        appendLine("speed       ${result.tokensPerSecond.format(1)} tokens/s")

        input.sanityCheck?.let { check ->
            appendLine()
            val verdict = if (check.passes) "OK" else "PROBLEM: the related passage is not clearly closer"
            appendLine(
                "sanity    question~related %.3f, question~unrelated %.3f: %s".format(
                    Locale.ROOT, check.related, check.unrelated, verdict,
                ),
            )
        }
    }.trimEnd()
}

private fun seconds(millis: Long): String = "%.1f s".format(Locale.ROOT, millis / 1000.0)

private fun megabytes(value: Long): String = if (value < 0) "?" else "$value MB"
