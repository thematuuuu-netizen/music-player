package com.spike.glass.design.selection

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A damped harmonic oscillator stepped with its **exact solution**, so motion
 * does not depend on frame rate.
 *
 * Direct Kotlin port of liquidum's `GlassSpring`
 * (`.spike-refs/liquidum/lib/src/tab_bar/spring.dart`, MIT © 2026 Mohammed
 * AL-Samarraie). Configured the way UIKit describes springs: [response] is
 * the period of the undamped oscillation in seconds; [dampingRatio] is 1 for
 * critical damping and less than 1 for a spring that overshoots.
 *
 * Every value and branch below matches the Dart source; see
 * `docs/liquidum-selection-values.md` §4.
 */
class GlassSpring(
    response: Double,
    dampingRatio: Double,
    value: Double = 0.0,
    val tolerance: Double = 1e-3,
) {
    var response: Double = response
    var dampingRatio: Double = dampingRatio

    /** How close to [target], in the units of [value], counts as settled. */
    var value: Double = value
        internal set

    var target: Double = value
        internal set

    /** In units of [value] per second. */
    var velocity: Double = 0.0
        internal set

    val isSettled: Boolean
        get() = abs(value - target) <= tolerance && abs(velocity) <= tolerance * 10

    /** Changes [response] and [dampingRatio] without disturbing the motion. */
    fun configure(response: Double, dampingRatio: Double) {
        this.response = response
        this.dampingRatio = dampingRatio
    }

    /** Jumps to [to] and stops there. */
    fun snap(to: Double) {
        value = to
        target = to
        velocity = 0.0
    }

    /** Advances the motion by [dt] seconds (exact closed-form solution). */
    fun step(dt: Double) {
        if (dt <= 0.0) return
        if (isSettled) {
            value = target
            velocity = 0.0
            return
        }
        val w = 2.0 * Math.PI / response
        val z = dampingRatio
        val x0 = value - target
        val v0 = velocity
        var x: Double
        var v: Double
        if (abs(z - 1.0) < 1e-4) {
            // Critically damped (UIKit's settings land within rounding of 1).
            val decay = exp(-w * dt)
            val b = v0 + w * x0
            x = (x0 + b * dt) * decay
            v = (b - w * (x0 + b * dt)) * decay
        } else if (z < 1.0) {
            val wd = w * sqrt(1.0 - z * z)
            val decay = exp(-z * w * dt)
            val c = cos(wd * dt)
            val s = sin(wd * dt)
            val b = (v0 + z * w * x0) / wd
            x = decay * (x0 * c + b * s)
            v = decay * (-z * w * (x0 * c + b * s) + wd * (b * c - x0 * s))
        } else {
            val r = w * sqrt(z * z - 1.0)
            val r1 = -z * w + r
            val r2 = -z * w - r
            val c2 = (v0 - r1 * x0) / (r2 - r1)
            val c1 = x0 - c2
            val e1 = exp(r1 * dt)
            val e2 = exp(r2 * dt)
            x = c1 * e1 + c2 * e2
            v = c1 * r1 * e1 + c2 * r2 * e2
        }
        value = target + x
        velocity = v
    }

    companion object {
        /**
         * A spring given as mass, stiffness and damping, like
         * `CASpringAnimation` on iOS:
         * `response = 2π / √(stiffness / mass)`,
         * `dampingRatio = damping / (2 · √(stiffness · mass))`.
         */
        fun physical(
            mass: Double,
            stiffness: Double,
            damping: Double,
            value: Double = 0.0,
            tolerance: Double = 1e-3,
        ): GlassSpring = GlassSpring(
            response = 2.0 * Math.PI / sqrt(stiffness / mass),
            dampingRatio = damping / (2.0 * sqrt(stiffness * mass)),
            value = value,
            tolerance = tolerance,
        )
    }
}
