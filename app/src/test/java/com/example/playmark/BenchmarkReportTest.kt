package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkReportTest {

    // Three sentences of 10, 20 and 30 tokens, with a context of 25 (so the last one is cut), and two
    // runs of 3.0 s and 3.2 s.
    private val result = EmbeddingBenchmarkResult(
        tokenCounts = listOf(10, 20, 30),
        contextSize = 25,
        summedWindows = 1,
        warmUpMillis = 500,
        runMillis = listOf(3_000, 3_200),
    )

    private fun input(
        sanityCheck: SanityCheck? = SanityCheck(related = 0.821, unrelated = 0.589),
        memoryBeforeLoadMb: Long = 215,
    ) = BenchmarkReportInput(
        device = "Pixel 9 Pro, Android 17, arm64-v8a, 8 cores",
        cpuFeatures = "NEON = 1 | ARM_FMA = 1 | ",
        model = EmbeddingModels.gemma2Q4,
        threads = 4,
        contextSize = 25,
        videoId = "ffr7wcQh8os",
        loadMillis = 1_136,
        memoryBeforeLoadMb = memoryBeforeLoadMb,
        memoryAfterLoadMb = 478,
        memoryAfterRunsMb = 487,
        peakMemoryMb = 510,
        sanityCheck = sanityCheck,
        result = result,
    )

    @Test
    fun theReportHasExactlyTheLayoutWeShare() {
        val expected = listOf(
            "device    Pixel 9 Pro, Android 17, arm64-v8a, 8 cores",
            "cpu       NEON = 1 | ARM_FMA = 1",
            "model     EmbeddingGemma 2 (Q4_K_XL), 175 MB",
            "settings  4 threads, context 25, 3 sentences, 2 runs",
            "method    sentence sum, 1 window, full transcript",
            "video     ffr7wcQh8os",
            "",
            "load      1.1 s",
            "memory    before load 215 MB, after load 478 MB, after runs 487 MB, sampled peak 510 MB",
            "",
            "tokens    per sentence: min 10, mean 20, max 30",
            "          cut by the context limit: 1 of 3 sentences",
            "warm-up   0.5 s (not counted)",
            "",
            "run 1     3.0 s",
            "run 2     3.2 s",
            "per sentence  1033 ± 47 ms",
            "per token   56.4 ± 2.6 ms",
            "speed       17.8 ± 0.8 tokens/s",
            "",
            "sanity    question~related 0.821, question~unrelated 0.589: OK",
        ).joinToString("\n")

        assertEquals(expected, formatBenchmarkReport(input()))
    }

    @Test
    fun theSanityLineIsLeftOutWhenThereWasNoCheck() {
        val report = formatBenchmarkReport(input(sanityCheck = null))

        assertFalse(report.contains("sanity"))
        assertTrue(report.endsWith("tokens/s"))
    }

    @Test
    fun aFailedSanityCheckIsSaidClearly() {
        val report = formatBenchmarkReport(input(sanityCheck = SanityCheck(related = 0.70, unrelated = 0.65)))

        assertTrue(report.endsWith("PROBLEM: the related passage is not clearly closer"))
    }

    @Test
    fun aMemoryValueThatCouldNotBeReadIsShownAsAQuestionMark() {
        val report = formatBenchmarkReport(input(memoryBeforeLoadMb = -1))

        assertTrue(report.contains("before load ?, after load 478 MB"))
    }

    @Test
    fun theResultNumbersComeFromTheRuns() {
        // 55 tokens per run (10 + 20 + 25), so 3.0 s is 18.3 tokens/s and 3.2 s is 17.2 tokens/s.
        assertEquals(55, result.tokensPerRun)
        assertEquals(1, result.textsCut)
        assertEquals(17.7604, result.tokensPerSecond.mean, 1e-3)
        assertEquals(1033.33, result.msPerText.mean, 1e-2)
    }
}
