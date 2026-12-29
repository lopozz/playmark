package com.example.playmark

import java.io.File

// How much memory the app holds, read from Android's own record: /proc/self/status has one line
// per value, in kilobytes. "VmRSS" is the memory held right now and "VmHWM" is the most it ever held
// (the "high-water mark"). They count everything of the app: the screens, the libraries, the model.

/** The most memory the app has held since it started, in MB, or -1 if unknown. */
fun peakMemoryMb(): Long = memoryFromProc("VmHWM:")

/** The memory the app holds right now, in MB, or -1 if unknown. */
fun currentMemoryMb(): Long = memoryFromProc("VmRSS:")

private fun memoryFromProc(field: String): Long {
    val lines = try {
        File("/proc/self/status").readLines()
    } catch (error: Exception) {
        return -1
    }
    return parseMemoryMb(lines, field)
}

/** Takes one value (in kB) out of the lines of /proc/self/status and gives it in MB, or -1 if it is not there. */
internal fun parseMemoryMb(statusLines: List<String>, field: String): Long {
    val line = statusLines.firstOrNull { it.startsWith(field) } ?: return -1
    val kilobytes = line.filter { it.isDigit() }.toLongOrNull() ?: return -1
    return kilobytes / 1024
}
