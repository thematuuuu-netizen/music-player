package com.spike.glass.design.physics

/**
 * Returns one whole-page blur radius for the transient Now Playing drag/morph state.
 * The curve peaks halfway through the shared sheet progress and is exactly zero at both rests.
 */
fun nowPlayingDragBlurRadiusDp(
    progress: Float,
    isAnimatingOrDragging: Boolean,
    maxRadiusDp: Float = 16f,
): Float {
    if (!isAnimatingOrDragging || !maxRadiusDp.isFinite() || maxRadiusDp <= 0f) return 0f
    val p = progress.coerceIn(0f, 1f)
    val fraction = (4f * p * (1f - p)).coerceIn(0f, 1f)
    return maxRadiusDp * fraction
}
