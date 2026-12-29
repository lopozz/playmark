package com.example.playmark

/**
 * Times the steps of a long job: `lap("name")` records how long it took since the previous lap (or
 * since the start). `nanoTime` is the clock; the tests replace it with a fake one.
 */
class Stopwatch(private val nanoTime: () -> Long = System::nanoTime) {
    private var lastLapNanos = nanoTime()
    private val laps = mutableListOf<Pair<String, Long>>()

    /** The steps in order: the name and the time in milliseconds. */
    val steps: List<Pair<String, Long>> get() = laps

    fun lap(name: String) {
        val now = nanoTime()
        laps.add(name to (now - lastLapNanos) / 1_000_000)
        lastLapNanos = now
    }

    /** The time of the step with this name, or 0 if there is none. */
    fun millis(name: String): Long = laps.firstOrNull { it.first == name }?.second ?: 0L

    fun totalMillis(): Long = laps.sumOf { it.second }
}
