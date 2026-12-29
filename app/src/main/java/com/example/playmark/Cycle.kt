package com.example.playmark

/**
 * The option that comes `step` places after `current` in the list, going round at the ends: after the
 * last option comes the first, and before the first comes the last. This is what the "‹ value ›"
 * rows of the settings do. If `current` is not in the list, it counts as the first option.
 */
fun <T> cycle(options: List<T>, current: T, step: Int): T {
    require(options.isNotEmpty()) { "There are no options." }
    val position = options.indexOf(current).coerceAtLeast(0)
    val next = ((position + step) % options.size + options.size) % options.size
    return options[next]
}
