package com.spike.glass.design.player

import kotlin.math.abs
import kotlin.math.exp

/** Pure velocity-envelope math for the one persistent Halo phase clock. */
object HaloPhaseMotion {
    const val EASE_SECONDS = 0.30
    const val RATE_EPSILON = 0.002f

    /** Exponential ease of phase velocity; the phase itself is never re-seeded. */
    fun approachRate(current: Float, target: Float, dtSeconds: Double, reduceMotion: Boolean): Float {
        if (reduceMotion) return 0f
        val safeCurrent = current.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f
        val safeTarget = target.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f
        val dt = dtSeconds.coerceIn(0.0, 0.1)
        val ease = (1.0 - exp(-dt / EASE_SECONDS)).toFloat()
        val next = safeCurrent + (safeTarget - safeCurrent) * ease
        return if (abs(next - safeTarget) < RATE_EPSILON) safeTarget else next
    }

    fun phaseDelta(dtSeconds: Double, speed: Float, rate: Float): Float =
        (dtSeconds.coerceIn(0.0, 0.1) * speed * 2.5 * rate.coerceIn(0f, 1f)).toFloat()
}
