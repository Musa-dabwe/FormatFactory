package com.musadabwe.formatfactory.ui.components

import kotlin.math.roundToInt

/**
 * Clamps normalized slider progress and, when [steps] is positive, snaps it to
 * the nearest detent. [steps] counts detents between the two endpoints, so a
 * slider with 25 positions has 23 steps and 24 intervals.
 */
internal fun snapSliderProgress(value: Float, steps: Int): Float {
    require(steps >= 0) { "steps must be >= 0" }
    val clamped = value.coerceIn(0f, 1f)
    if (steps == 0) return clamped

    val intervals = steps + 1
    return (clamped * intervals).roundToInt().toFloat() / intervals
}
