package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Test

class StopwatchTest {

    @Test
    fun eachLapIsTheTimeSinceThePreviousOne() {
        var now = 0L // the fake clock, in nanoseconds
        val watch = Stopwatch { now }

        now += 1_500_000_000L
        watch.lap("first")
        now += 250_000_000L
        watch.lap("second")

        assertEquals(listOf("first" to 1_500L, "second" to 250L), watch.steps)
        assertEquals(1_500L, watch.millis("first"))
        assertEquals(250L, watch.millis("second"))
        assertEquals(1_750L, watch.totalMillis())
    }

    @Test
    fun theFirstLapCountsFromTheMomentTheStopwatchWasCreated() {
        var now = 5_000_000_000L // it does not start at zero
        val watch = Stopwatch { now }

        now += 2_000_000L
        watch.lap("only")

        assertEquals(2L, watch.millis("only"))
    }

    @Test
    fun aStepThatDoesNotExistTookZero() {
        val watch = Stopwatch { 0L }

        assertEquals(0L, watch.millis("missing"))
        assertEquals(0L, watch.totalMillis())
    }
}
