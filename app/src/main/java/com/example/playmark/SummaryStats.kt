package com.example.playmark

import java.util.Locale
import kotlin.math.sqrt

/**
 * The usual summary of a list of measurements: how many, the mean, how much they vary (the
 * standard deviation) and the smallest and largest. A benchmark is repeated several times because a
 * single run is noisy; the mean with its deviation tells how much to trust it.
 */
data class SummaryStats(
    val count: Int,
    val mean: Double,
    val standardDeviation: Double,
    val min: Double,
    val max: Double,
) {
    /** "mean ± deviation", or just the mean when there is a single value (it has no spread). */
    fun format(decimals: Int = 1): String {
        return if (count < 2) {
            "%.${decimals}f".format(Locale.ROOT, mean)
        } else {
            "%.${decimals}f ± %.${decimals}f".format(Locale.ROOT, mean, standardDeviation)
        }
    }

    companion object {
        fun of(values: List<Double>): SummaryStats {
            require(values.isNotEmpty()) { "There are no values." }
            val mean = values.average()
            // The sample standard deviation: the sum of the squared distances from the mean, divided
            // by (count - 1).
            val deviation = if (values.size < 2) {
                0.0
            } else {
                sqrt(values.sumOf { (it - mean) * (it - mean) } / (values.size - 1))
            }
            return SummaryStats(values.size, mean, deviation, values.min(), values.max())
        }
    }
}
