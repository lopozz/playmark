package com.example.playmark

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

// Finds, for an idea, the sentences of the transcript that support it (step 5).
// This follows section 9.2 of docs/ANDROID_APP_GUIDE.md. The LLM is not used here.
//
// This file only does the arithmetic. The vectors ("embeddings") come from the embedding model,
// which is a separate piece. Every vector must be normalized (length 1) with normalized()
// before it is used here, so that the dot product of two vectors is their cosine similarity.

/** How many sentences each window holds (section 11: EMBED_WINDOW). */
const val EMBED_WINDOW = 3

/** The percentile of the scores that an idea's windows must reach (section 11: PERCENTILE). */
const val PERCENTILE = 99.0

/** The vector scaled to length 1. A vector of zeros is returned as zeros (it cannot be scaled). */
fun normalized(vector: FloatArray): FloatArray {
    var sumOfSquares = 0.0
    for (value in vector) sumOfSquares += value.toDouble() * value
    val length = sqrt(sumOfSquares)
    if (length == 0.0) return vector.copyOf()

    return FloatArray(vector.size) { (vector[it] / length).toFloat() }
}

/** The dot product of two vectors of the same size. */
fun dot(first: FloatArray, second: FloatArray): Double {
    require(first.size == second.size) { "Vectors of different sizes: ${first.size} and ${second.size}." }
    var sum = 0.0
    for (index in first.indices) sum += first[index].toDouble() * second[index]
    return sum
}

/**
 * The percentile of some numbers, with linear interpolation between the two closest ranks:
 * the default method of NumPy's percentile. 100 gives the largest, 0 the smallest, 50 the median.
 */
fun percentile(values: DoubleArray, percent: Double): Double {
    require(values.isNotEmpty()) { "There are no values." }
    require(percent in 0.0..100.0) { "The percentile must be between 0 and 100, not $percent." }

    val sorted = values.sortedArray()
    val position = (sorted.size - 1) * percent / 100.0
    val lower = floor(position).toInt()
    val upper = minOf(ceil(position).toInt(), sorted.lastIndex)
    val fraction = position - lower
    return sorted[lower] + fraction * (sorted[upper] - sorted[lower])
}

/**
 * Score only windows fully inside the idea's chapter. The percentile uses those
 * same scores. Window and sentence ids remain relative to the full transcript.
 */
fun findReferenceGroups(
    windowVectors: List<FloatArray>,
    ideaVector: FloatArray,
    chapterStart: Int,
    chapterEnd: Int,
    windowSize: Int = EMBED_WINDOW,
    percent: Double = PERCENTILE,
): List<List<Int>> {
    val chapterLength = chapterEnd - chapterStart + 1
    if (chapterLength < windowSize) return listOf((chapterStart..chapterEnd).toList())

    val scores = DoubleArray(chapterLength - windowSize + 1) { offset ->
        dot(windowVectors[chapterStart + offset], ideaVector)
    }
    val threshold = percentile(scores, percent)
    val picked = scores.indices.filter { scores[it] >= threshold }.map { chapterStart + it }
    return mergeIntoGroups(picked, windowSize, chapterEnd)
}

/**
 * Merges the picked windows (given in order of their start) into groups of sentence ids.
 * A window starting at s joins the previous group when s <= the last sentence of that group + 1,
 * that is, when it overlaps it or touches it. A group goes from the start of its first window to
 * the end of its last window, but never past the end of the chapter.
 */
private fun mergeIntoGroups(pickedStarts: List<Int>, windowSize: Int, chapterEnd: Int): List<List<Int>> {
    val groups = mutableListOf<IntRange>()

    for (start in pickedStarts) {
        val last = minOf(start + windowSize - 1, chapterEnd)
        val previous = groups.lastOrNull()
        if (previous != null && start <= previous.last + 1) {
            groups[groups.lastIndex] = previous.first..last
        } else {
            groups.add(start..last)
        }
    }
    return groups.map { it.toList() }
}
