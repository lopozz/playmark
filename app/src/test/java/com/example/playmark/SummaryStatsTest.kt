package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SummaryStatsTest {

    @Test
    fun computesTheMeanTheSampleDeviationAndTheExtremes() {
        // The squared distances from the mean (5) add up to 32; 32 / 7 = 4.5714; its root is 2.1381.
        val stats = SummaryStats.of(listOf(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0))

        assertEquals(8, stats.count)
        assertEquals(5.0, stats.mean, 1e-12)
        assertEquals(2.13809, stats.standardDeviation, 1e-4)
        assertEquals(2.0, stats.min, 0.0)
        assertEquals(9.0, stats.max, 0.0)
    }

    @Test
    fun aSingleValueHasNoSpread() {
        val stats = SummaryStats.of(listOf(5.0))

        assertEquals(5.0, stats.mean, 0.0)
        assertEquals(0.0, stats.standardDeviation, 0.0)
        assertEquals("5.0", stats.format())
    }

    @Test
    fun twoValuesDifferByRootTwoDeviations() {
        val stats = SummaryStats.of(listOf(10.0, 12.0))

        assertEquals(11.0, stats.mean, 1e-12)
        assertEquals(1.41421, stats.standardDeviation, 1e-4)
    }

    @Test
    fun formatsTheMeanWithItsDeviation() {
        val stats = SummaryStats.of(listOf(10.0, 12.0))

        assertEquals("11.0 ± 1.4", stats.format())
        assertEquals("11 ± 1", stats.format(0))
        assertEquals("11.000 ± 1.414", stats.format(3))
    }

    @Test
    fun noValuesIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { SummaryStats.of(emptyList()) }
    }
}
