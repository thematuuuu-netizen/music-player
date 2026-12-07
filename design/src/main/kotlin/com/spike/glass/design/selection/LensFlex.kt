package com.spike.glass.design.selection

import kotlin.math.abs
import kotlin.math.exp

/**
 * UIKit's liquid lens as a soft body — the flex of the selection lens
 * (iOS 26.5). Direct port of liquidum's `LensFlex`
 * (`.spike-refs/liquidum/lib/src/lens/lens_flex.dart`, MIT).
 *
 * Every change in the lens's velocity on screen, smoothed over 20 ms as
 * UIKit's velocity integrator does, kicks one state m, which springs back on
 * UIKit's loupe flex spring (157.9/25.13, critically damped). m, taken within
 * ±0.46, sets the lens's scale and drift: x scales by `1 + 0.6m`, y by
 * `1 − flatten(m)` (flattening at most about 40 %, bulging at most 28 %),
 * drift `[driftPerState] · m` points against the motion.
 *
 * Values cited in `docs/liquidum-selection-values.md` §4.
 */
class LensFlex(
    /** Points of drift per unit of m — liquidum's tab bar: −14.8. */
    var driftPerState: Double,
) {
    private val state = GlassSpring.physical(
        mass = 1.0,
        stiffness = FLEX_STIFFNESS,
        damping = FLEX_DAMPING,
        tolerance = 1e-5,
    )
    private val scaleXSpring = GlassSpring(FLEX_EASE_RESPONSE, FLEX_EASE_DAMPING, value = 1.0, tolerance = 1e-5)
    private val scaleYSpring = GlassSpring(FLEX_EASE_RESPONSE, FLEX_EASE_DAMPING, value = 1.0, tolerance = 1e-5)
    private val shiftSpring = GlassSpring(FLEX_EASE_RESPONSE, FLEX_EASE_DAMPING, tolerance = 1e-3)

    private var smoothedVelocity = 0.0
    private var kicked = 0.0

    /** The flex's springs, for an owner that steps them together. */
    val springs: List<GlassSpring>
        get() = listOf(state, scaleXSpring, scaleYSpring, shiftSpring)

    val isSettled: Boolean get() = springs.all { it.isSettled }

    /** The soft-body state m. */
    val m: Double get() = state.value

    /** The lens's scale (x, y) as drawn. */
    val scale: Pair<Double, Double> get() = scaleXSpring.value to scaleYSpring.value

    /** The lens's drift (points, against the motion) as drawn. */
    val drift: Double get() = shiftSpring.value

    /** Sets the scale's and drift's targets from the state, once per frame. */
    fun aim() {
        val m = state.value.coerceIn(-LIMIT, LIMIT)
        state.target = 0.0
        scaleXSpring.configure(FLEX_EASE_RESPONSE, FLEX_EASE_DAMPING)
        scaleXSpring.target = 1.0 + SCALE_X * m
        scaleYSpring.configure(FLEX_EASE_RESPONSE, FLEX_EASE_DAMPING)
        scaleYSpring.target = if (m >= 0.0) {
            1.0 - flatten(m)
        } else {
            1.0 + BULGE_LIMIT * tanh(-m / BULGE_LIMIT)
        }
        shiftSpring.configure(FLEX_EASE_RESPONSE, FLEX_EASE_DAMPING)
        shiftSpring.target = driftPerState * m
    }

    /**
     * Feeds the lens's velocity on screen (points per second) over a step of
     * [dt] seconds, after the springs were stepped by it: a change in it
     * kicks the state.
     */
    fun kick(velocity: Double, dt: Double, reduceMotion: Boolean = false) {
        smoothedVelocity += (velocity - smoothedVelocity) * (1.0 - exp(-dt / SMOOTHING))
        val v = smoothedVelocity
        if (!reduceMotion) {
            state.velocity += GAIN * (v - kicked)
        }
        kicked = v
    }

    /** How much the lens flattens for m > 0: m up to a knee, then easing to a limit. */
    private fun flatten(m: Double): Double {
        if (m <= FLATTEN_KNEE) return m
        val room = FLATTEN_LIMIT - FLATTEN_KNEE
        return FLATTEN_KNEE + room * tanh((m - FLATTEN_KNEE) / room)
    }

    private fun tanh(x: Double): Double {
        if (x > 20.0) return 1.0
        if (x < -20.0) return -1.0
        val e = exp(2.0 * x)
        return (e - 1.0) / (e + 1.0)
    }

    companion object {
        // UIKit's numbers — liquidum lens_flex.dart:32-44.
        const val GAIN = 0.0173
        const val SMOOTHING = 0.02
        const val LIMIT = 0.46
        const val SCALE_X = 0.6
        const val FLATTEN_KNEE = 0.3
        const val FLATTEN_LIMIT = 0.4
        const val BULGE_LIMIT = 0.28

        /** Points of drift per unit of m per point of lens width (−0.16). */
        const val DRIFT_PER_WIDTH = -0.16

        const val FLEX_EASE_RESPONSE = 0.314
        const val FLEX_EASE_DAMPING = 1.15

        /** UIKit's loupe flex spring (critically damped). */
        const val FLEX_STIFFNESS = 157.91367
        const val FLEX_DAMPING = 25.132741
    }
}
