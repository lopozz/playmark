package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CycleTest {

    private val options = listOf(128, 256, 512, 1024)

    @Test
    fun movesForwardAndBackward() {
        assertEquals(1024, cycle(options, 512, 1))
        assertEquals(256, cycle(options, 512, -1))
    }

    @Test
    fun goesRoundAtTheEnds() {
        assertEquals(128, cycle(options, 1024, 1))
        assertEquals(1024, cycle(options, 128, -1))
    }

    @Test
    fun aValueThatIsNotInTheListCountsAsTheFirstOne() {
        assertEquals(256, cycle(options, 999, 1))
    }

    @Test
    fun aSingleOptionStaysWhereItIs() {
        assertEquals("only", cycle(listOf("only"), "only", 1))
        assertEquals("only", cycle(listOf("only"), "only", -1))
    }

    @Test
    fun noOptionsIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { cycle(emptyList<Int>(), 1, 1) }
    }
}
