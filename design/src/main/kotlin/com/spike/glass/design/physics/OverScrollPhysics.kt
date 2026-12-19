package com.spike.glass.design.physics

import kotlin.math.abs

/**
 * Songs overscroll rubber band (task §7a) — the iOS function from the prompt, verbatim:
 * `c = 0.55`, `dimension` = the list viewport dimension on the scroll axis. Pure, unit-tested.
 * Shown offset = `rubberBand(rawPull, dimension)`; the raw pull accumulates only past the edge.
 */
fun rubberBand(offset: Float, dimension: Float, c: Float = 0.55f): Float {
    if (offset == 0f || dimension <= 0f) return 0f
    val x = abs(offset)
    val damped = (1f - 1f / (x * c / dimension + 1f)) * dimension
    return if (offset < 0f) -damped else damped
}
