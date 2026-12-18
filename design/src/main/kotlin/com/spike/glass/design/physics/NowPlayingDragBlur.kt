package com.spike.glass.design.physics

/**
 * Whole-page blur strength for a transient Now Playing drag/close morph. Progress is the amount
 * of Now Playing page remaining: the revealed library begins blurred and clears monotonically as
 * the page moves away. The effect is zero at rest and outside the active gesture/morph.
 */
fun nowPlayingDragBlurRadiusDp(
    remainingPageProgress: Float,
    isAnimatingOrDragging: Boolean,
    maxRadiusDp: Float = 16f,
): Float {
    if (!isAnimatingOrDragging || !maxRadiusDp.isFinite() || maxRadiusDp <= 0f) return 0f
    return maxRadiusDp * remainingPageProgress.coerceIn(0f, 1f)
}
