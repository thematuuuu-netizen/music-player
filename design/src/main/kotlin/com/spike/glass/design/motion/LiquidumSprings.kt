package com.spike.glass.design.motion

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Exact closed-form damped harmonic oscillator ported from `mohamedalsamrai/liquidum`
 * (`lib/src/tab_bar/spring.dart:1-85`). Steps analytically so motion is frame-rate independent.
 */
class GlassSpring(
    var response: Double,
    var dampingRatio: Double,
    initialValue: Double = 0.0,
    val tolerance: Double = 1e-3,
) {
    var value: Double = initialValue
    var target: Double = initialValue
    var velocity: Double = 0.0

    val isSettled: Boolean
        get() = abs(value - target) <= tolerance && abs(velocity) <= tolerance * 10.0

    fun configure(response: Double, dampingRatio: Double) {
        this.response = response
        this.dampingRatio = dampingRatio
    }

    fun snap(to: Double) {
        value = to
        target = to
        velocity = 0.0
    }

    fun step(dt: Double) {
        if (dt <= 0.0) return
        if (isSettled) {
            value = target
            velocity = 0.0
            return
        }
        val safeResponse = max(response, 1e-4)
        val w = 2.0 * PI / safeResponse
        val z = dampingRatio
        val x0 = value - target
        val v0 = velocity
        val x: Double
        val v: Double
        when {
            abs(z - 1.0) < 1e-4 -> {
                val decay = exp(-w * dt)
                val b = v0 + w * x0
                x = (x0 + b * dt) * decay
                v = (b - w * (x0 + b * dt)) * decay
            }
            z < 1.0 -> {
                val wd = w * sqrt(1.0 - z * z)
                val decay = exp(-z * w * dt)
                val c = cos(wd * dt)
                val s = sin(wd * dt)
                val b = (v0 + z * w * x0) / wd
                x = decay * (x0 * c + b * s)
                v = decay * (-z * w * (x0 * c + b * s) + wd * (b * c - x0 * s))
            }
            else -> {
                val r = w * sqrt(z * z - 1.0)
                val r1 = -z * w + r
                val r2 = -z * w - r
                val denom = r2 - r1
                val c2 = if (abs(denom) < 1e-9) 0.0 else (v0 - r1 * x0) / denom
                val c1 = x0 - c2
                val e1 = exp(r1 * dt)
                val e2 = exp(r2 * dt)
                x = c1 * e1 + c2 * e2
                v = c1 * r1 * e1 + c2 * r2 * e2
            }
        }
        value = target + x
        velocity = v
    }

    companion object {
        /** Converts UIKit physical `(stiffness, damping)` with unit mass to `(response, dampingRatio)`. */
        fun physicalParams(stiffness: Double, damping: Double, mass: Double = 1.0): Pair<Double, Double> {
            val response = 2.0 * PI / sqrt(stiffness / mass)
            val dampingRatio = damping / (2.0 * sqrt(stiffness * mass))
            return response to dampingRatio
        }

        fun physical(
            stiffness: Double,
            damping: Double,
            mass: Double = 1.0,
            initialValue: Double = 0.0,
            tolerance: Double = 1e-3,
        ): GlassSpring {
            val (r, z) = physicalParams(stiffness, damping, mass)
            return GlassSpring(r, z, initialValue, tolerance)
        }
    }
}

/**
 * Soft-body liquid lens deformation ported from `mohamedalsamrai/liquidum`
 * (`lib/src/lens/lens_flex.dart:21-158`).
 */
class LensFlex(var driftPerState: Double) {
    private val stateSpring = GlassSpring.physical(
        stiffness = STIFFNESS,
        damping = DAMPING,
        tolerance = 1e-5,
    )
    private val xSpring = GlassSpring(EASE_RESPONSE, EASE_DAMPING, initialValue = 1.0, tolerance = 1e-5)
    private val ySpring = GlassSpring(EASE_RESPONSE, EASE_DAMPING, initialValue = 1.0, tolerance = 1e-5)
    private val shiftSpring = GlassSpring(EASE_RESPONSE, EASE_DAMPING, initialValue = 0.0, tolerance = 1e-3)

    private var smoothedVelocity = 0.0
    private var kicked = 0.0

    val springs: List<GlassSpring> = listOf(stateSpring, xSpring, ySpring, shiftSpring)

    val isSettled: Boolean
        get() = springs.all { it.isSettled }

    val state: Double
        get() = stateSpring.value

    val scaleXValue: Double
        get() = xSpring.value

    val scaleYValue: Double
        get() = ySpring.value

    val drift: Double
        get() = shiftSpring.value

    fun snapZero() {
        stateSpring.snap(0.0)
        xSpring.snap(1.0)
        ySpring.snap(1.0)
        shiftSpring.snap(0.0)
        smoothedVelocity = 0.0
        kicked = 0.0
    }

    fun aim() {
        val m = stateSpring.value.coerceIn(-LIMIT, LIMIT)
        stateSpring.target = 0.0
        xSpring.configure(EASE_RESPONSE, EASE_DAMPING)
        xSpring.target = 1.0 + SCALE_X * m
        ySpring.configure(EASE_RESPONSE, EASE_DAMPING)
        ySpring.target = if (m >= 0.0) {
            1.0 - flatten(m)
        } else {
            1.0 + BULGE_LIMIT * tanhApprox(-m / BULGE_LIMIT)
        }
        shiftSpring.configure(EASE_RESPONSE, EASE_DAMPING)
        shiftSpring.target = driftPerState * m
    }

    fun kick(velocity: Double, dt: Double, reduceMotion: Boolean = false) {
        if (dt <= 0.0) return
        smoothedVelocity += (velocity - smoothedVelocity) * (1.0 - exp(-dt / SMOOTHING))
        val v = smoothedVelocity
        if (!reduceMotion) {
            stateSpring.velocity += GAIN * (v - kicked)
        }
        kicked = v
    }

    fun advance(dt: Double, velocity: Double, reduceMotion: Boolean = false) {
        if (dt <= 0.0) return
        aim()
        val slices = max(1, kotlin.math.ceil(dt / 0.004).toInt())
        val h = dt / slices
        for (i in 0 until slices) {
            for (s in springs) {
                s.step(h)
            }
            kick(velocity, h, reduceMotion)
        }
    }

    companion object {
        // `lib/src/lens/lens_flex.dart:32-44,51-53`
        const val GAIN: Double = 0.0173
        const val SMOOTHING: Double = 0.02
        const val LIMIT: Double = 0.46
        const val SCALE_X: Double = 0.6
        const val FLATTEN_KNEE: Double = 0.3
        const val FLATTEN_LIMIT: Double = 0.4
        const val BULGE_LIMIT: Double = 0.28
        const val DRIFT_PER_WIDTH: Double = -0.16
        const val EASE_RESPONSE: Double = 0.314
        const val EASE_DAMPING: Double = 1.15
        const val STIFFNESS: Double = 157.91367
        const val DAMPING: Double = 25.132741

        fun forWidth(widthDp: Double): LensFlex = LensFlex(widthDp * DRIFT_PER_WIDTH)

        private fun flatten(m: Double): Double {
            if (m <= FLATTEN_KNEE) return m
            val room = FLATTEN_LIMIT - FLATTEN_KNEE
            return FLATTEN_KNEE + room * tanhApprox((m - FLATTEN_KNEE) / room)
        }

        private fun tanhApprox(x: Double): Double {
            if (x > 20.0) return 1.0
            if (x < -20.0) return -1.0
            val e = exp(2.0 * x)
            return (e - 1.0) / (e + 1.0)
        }
    }
}
