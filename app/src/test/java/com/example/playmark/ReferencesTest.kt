package com.example.playmark

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ReferencesTest {

    // ---- vectors ----

    @Test
    fun aVectorIsScaledToLengthOne() {
        assertArrayEquals(floatArrayOf(0.6f, 0.8f), normalized(floatArrayOf(3f, 4f)), 1e-6f)
        val length = dot(normalized(floatArrayOf(1f, 2f, 3f, 4f)), normalized(floatArrayOf(1f, 2f, 3f, 4f)))
        assertEquals(1.0, length, 1e-6)
    }

    @Test
    fun aVectorOfZerosStaysZeros() {
        assertArrayEquals(floatArrayOf(0f, 0f), normalized(floatArrayOf(0f, 0f)), 0f)
    }

    @Test
    fun theDotProductMultipliesAndAdds() {
        assertEquals(32.0, dot(floatArrayOf(1f, 2f, 3f), floatArrayOf(4f, 5f, 6f)), 1e-9)
    }

    @Test
    fun theDotProductRefusesVectorsOfDifferentSizes() {
        assertThrows(IllegalArgumentException::class.java) { dot(floatArrayOf(1f), floatArrayOf(1f, 2f)) }
    }

    // ---- the percentile ----

    @Test
    fun thePercentileInterpolatesLinearlyLikeNumpy() {
        // The expected numbers were computed with Python's statistics.quantiles (the same method),
        // not with this code.
        val values = doubleArrayOf(0.1, 0.5, 0.2, 0.9, 0.4, 0.3, 0.8)

        assertEquals(0.1, percentile(values, 0.0), 1e-12)
        assertEquals(0.25, percentile(values, 25.0), 1e-12)
        assertEquals(0.4, percentile(values, 50.0), 1e-12)
        assertEquals(0.65, percentile(values, 75.0), 1e-12)
        assertEquals(0.84, percentile(values, 90.0), 1e-12)
        assertEquals(0.894, percentile(values, 99.0), 1e-12)
        assertEquals(0.9, percentile(values, 100.0), 1e-12)
    }

    @Test
    fun thePercentileOfTenScoresMatchesTheReference() {
        val values = doubleArrayOf(0.1, 0.2, 0.1, 0.9, 0.8, 0.1, 0.1, 0.3, 0.1, 1.0)

        assertEquals(0.991, percentile(values, 99.0), 1e-12)
        assertEquals(0.15, percentile(values, 50.0), 1e-12)
    }

    @Test
    fun thePercentileOfASingleValueIsThatValue() {
        assertEquals(0.42, percentile(doubleArrayOf(0.42), 99.0), 1e-12)
    }

    @Test
    fun thePercentileDoesNotReorderTheInput() {
        val values = doubleArrayOf(3.0, 1.0, 2.0)

        percentile(values, 50.0)

        assertArrayEquals(doubleArrayOf(3.0, 1.0, 2.0), values, 0.0)
    }

    @Test
    fun thePercentileRefusesBadInput() {
        assertThrows(IllegalArgumentException::class.java) { percentile(doubleArrayOf(), 50.0) }
        assertThrows(IllegalArgumentException::class.java) { percentile(doubleArrayOf(1.0), 101.0) }
        assertThrows(IllegalArgumentException::class.java) { percentile(doubleArrayOf(1.0), -1.0) }
    }

    // ---- the reference groups ----
    // In these tests every "vector" has one number and the idea's vector is [1], so the score of
    // a window is simply the number written for it.

    private fun groups(
        scores: List<Double>,
        chapterStart: Int,
        chapterEnd: Int,
        percent: Double = PERCENTILE,
    ): List<List<Int>> {
        val windowVectors = scores.map { floatArrayOf(it.toFloat()) }
        return findReferenceGroups(windowVectors, floatArrayOf(1f), chapterStart, chapterEnd, percent = percent)
    }

    // Scores of the ten windows of a 12-sentence video.
    private val tenScores = listOf(0.1, 0.2, 0.1, 0.9, 0.8, 0.1, 0.1, 0.3, 0.1, 1.0)

    @Test
    fun theHighestScoringWindowInTheChapterIsUsed() {
        // The best window that starts inside the chapter (sentences 3 to 8) is window 3.
        assertEquals(listOf(listOf(3, 4, 5)), groups(tenScores, 3, 8))
    }

    @Test
    fun candidatesAboveTheThresholdAreMergedWhenTheyOverlap() {
        // The chapter median is 0.45: windows 3 and 4 reach it, and they overlap.
        assertEquals(listOf(listOf(3, 4, 5, 6)), groups(tenScores, 3, 8, percent = 50.0))
    }

    @Test
    fun windowsThatTouchAreMergedToo() {
        // Windows 3 and 6: the first group ends at sentence 5 and the second window starts at 6.
        val scores = listOf(0.1, 0.1, 0.1, 0.9, 0.1, 0.1, 0.8, 0.1, 0.1, 0.2)

        assertEquals(listOf(listOf(3, 4, 5, 6, 7, 8)), groups(scores, 3, 8, percent = 50.0))
    }

    @Test
    fun windowsWithAGapBetweenThemMakeSeparateGroups() {
        // A 14-sentence video has 12 windows. Windows 2 and 8 are far apart.
        val scores = listOf(0.1, 0.1, 0.9, 0.1, 0.1, 0.1, 0.1, 0.1, 0.8, 0.1, 0.1, 0.1)

        assertEquals(listOf(listOf(2, 3, 4), listOf(8, 9, 10)), groups(scores, 2, 11, percent = 85.0))
    }

    @Test
    fun aScoreEqualToTheThresholdIsPicked() {
        // Windows 7 and 9 both have the highest score, which is also the 100th percentile.
        // "Reaches the threshold" includes equal, so both are picked and merged.
        val scores = listOf(0.1, 0.1, 0.1, 0.1, 0.1, 0.1, 0.1, 0.9, 0.1, 0.9)

        assertEquals(listOf(listOf(7, 8, 9, 10, 11)), groups(scores, 7, 11, percent = 100.0))
    }

    @Test
    fun tiedBestWindowsAreBothIncluded() {
        val scores = listOf(1.0, 0.1, 0.1, 0.5, 0.5, 0.1, 0.1, 0.1, 0.1, 0.1)

        assertEquals(listOf(listOf(3, 4, 5, 6)), groups(scores, 3, 8))
    }

    @Test
    fun onlyWindowsFullyInsideTheChapterAreReadAndUsedForTheThreshold() {
        val windows = object : AbstractList<FloatArray>() {
            override val size = 10
            override fun get(index: Int): FloatArray {
                check(index in 3..6) { "Scored an outside window at $index" }
                return floatArrayOf(tenScores[index].toFloat())
            }
        }
        val result = findReferenceGroups(windows, floatArrayOf(1f), 3, 8, percent = 50.0)
        assertEquals(listOf(listOf(3, 4, 5, 6)), result)
    }

    @Test
    fun outsideScoresCannotChangeTheChapterMedian() {
        val scores = listOf(0.9, 0.9, 0.9, 0.5, 0.4, 0.1, 0.1, 0.9, 0.9, 0.9)
        assertEquals(listOf(listOf(3, 4, 5, 6)), groups(scores, 3, 8, percent = 50.0))
    }

    @Test
    fun theLastWindowOfAChapterIsTheOneThatStillFitsInIt() {
        // Chapter 3 to 8: windows starting at 7 or 8 would go past its end, so only 3 to 6 compete.
        val scores = listOf(0.1, 0.1, 0.1, 0.1, 0.1, 0.1, 0.2, 0.9, 0.9, 0.1)

        assertEquals(listOf(listOf(6, 7, 8)), groups(scores, 3, 8))
    }

    @Test
    fun aChapterAtTheEndOfTheVideoUsesTheLastWindow() {
        // Chapter 9 to 11 of a 12-sentence video: window 9 is the last window and the only candidate.
        assertEquals(listOf(listOf(9, 10, 11)), groups(tenScores, 9, 11))
    }

    @Test
    fun aGroupNeverGoesPastTheEndOfItsChapter() {
        // No window needs to be read when the chapter is shorter than a window.
        assertEquals(listOf(listOf(3, 4)), groups(emptyList(), 3, 4))
    }

    @Test
    fun aChapterTooShortAndTooLateForAnyWindowIsUsedWhole() {
        // Chapter 10 to 11 of a 12-sentence video: the last window starts at 9, so no window
        // starts inside the chapter. The guide does not cover this case: we use the whole chapter.
        assertEquals(listOf(listOf(10, 11)), groups(tenScores, 10, 11))
    }

    @Test
    fun aVideoShorterThanAWindowGivesItsOnlyWindow() {
        // Two sentences: one window with scores [0.7].
        assertEquals(listOf(listOf(0, 1)), groups(listOf(0.7), 0, 1))
    }

    @Test
    fun realVectorsGiveTheSameKindOfResult() {
        // Window vectors point in three directions; the idea points along the first one.
        // After scaling to length 1 the scores are 1.0, 0.6 and 0.0.
        val windowVectors = listOf(floatArrayOf(5f, 0f), floatArrayOf(3f, 4f), floatArrayOf(0f, 2f)).map { normalized(it) }
        val idea = normalized(floatArrayOf(3f, 0f))

        // A 5-sentence video has 3 windows. At the 50th percentile (0.6) windows 0 and 1 are picked.
        val result = findReferenceGroups(windowVectors, idea, chapterStart = 0, chapterEnd = 4, percent = 50.0)

        assertEquals(listOf(listOf(0, 1, 2, 3)), result)
    }
}
