package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Test

class MemoryUsageTest {

    private val statusLines = listOf(
        "Name:\tcom.example.playmark",
        "VmPeak:\t 9000000 kB",
        "VmHWM:\t  524288 kB",
        "VmRSS:\t 1048576 kB",
    )

    @Test
    fun readsAValueInKilobytesAndGivesMegabytes() {
        assertEquals(512L, parseMemoryMb(statusLines, "VmHWM:"))
        assertEquals(1024L, parseMemoryMb(statusLines, "VmRSS:"))
    }

    @Test
    fun theFractionOfAMegabyteIsDropped() {
        assertEquals(1L, parseMemoryMb(listOf("VmRSS:\t 1500 kB"), "VmRSS:"))
    }

    @Test
    fun aValueThatIsNotThereIsMinusOne() {
        assertEquals(-1L, parseMemoryMb(statusLines, "VmSwap:"))
        assertEquals(-1L, parseMemoryMb(emptyList(), "VmRSS:"))
    }

    @Test
    fun aLineWithoutANumberIsMinusOne() {
        assertEquals(-1L, parseMemoryMb(listOf("VmRSS:\t unknown"), "VmRSS:"))
    }
}
