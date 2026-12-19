package com.spike.glass.design.physics

import com.spike.glass.design.motion.GlassSpring
import com.spike.glass.design.motion.LensFlex
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Interactive glass press & drag stretch/drift physics ported from `mohamedalsamrai/liquidum`
 * (`lib/src/glass_press.dart:23-210`). Used for `LiquidumGlassButton` and action controls.
 */
class GlassPressPhysics(
    var widthDp: Double = 50.33,
    var heightDp: Double = 50.33,
) {
    var reduceMotion: Boolean = false

    private val swellSpring = GlassSpring.physical(541.54, 29.09, initialValue = 1.0, tolerance = 1e-4)
    private val pressSpring = GlassSpring(0.095, 1.0, tolerance = 1e-3)
    private val spreadSpring = GlassSpring(0.53, 0.96, initialValue = 3.0, tolerance = 1e-3)
    private val stretchSpring = GlassSpring(0.4, 0.375, tolerance = 1e-4)
    private val driftXSpring = GlassSpring(0.4, 0.375, tolerance = 1e-2)
    private val driftYSpring = GlassSpring(0.4, 0.375, tolerance = 1e-2)

    private var pressed: Boolean = false
    private var startX: Double = 0.0
    private var startY: Double = 0.0
    private var touchX: Double = 0.0
    private var touchY: Double = 0.0
    private var glowX: Double = 0.0
    private var glowY: Double = 0.0
    private var alongX: Double = 1.0
    private var alongY: Double = 0.0

    val isPressed: Boolean get() = pressed

    val isActive: Boolean
        get() = pressed ||
            !swellSpring.isSettled ||
            !pressSpring.isSettled ||
            !spreadSpring.isSettled ||
            !stretchSpring.isSettled ||
            !driftXSpring.isSettled ||
            !driftYSpring.isSettled

    fun setSize(widthDp: Double, heightDp: Double) {
        this.widthDp = max(widthDp, 1.0)
        this.heightDp = max(heightDp, 1.0)
    }

    fun pointerDown(xDp: Double, yDp: Double) {
        pressed = true
        startX = xDp
        startY = yDp
        touchX = xDp
        touchY = yDp
        glowX = xDp
        glowY = yDp
        spreadSpring.snap(0.0)
    }

    fun pointerMove(xDp: Double, yDp: Double) {
        if (!pressed) return
        touchX = xDp
        touchY = yDp
        if (xDp in 0.0..widthDp && yDp in 0.0..heightDp) {
            glowX = xDp
            glowY = yDp
        }
    }

    fun pointerUp() {
        pressed = false
    }

    fun tick(dtSeconds: Double): Boolean {
        val dt = dtSeconds.coerceIn(0.0, 0.1)
        if (dt <= 0.0) return isActive

        val longSide = max(widthDp, heightDp)
        val shortSide = min(widthDp, heightDp)
        val largeness = if (longSide <= ULTRA_SMALL_LENGTH_DP) 0.0 else ((shortSide - 44.0) / 116.0).coerceIn(0.0, 1.0)
        val liftDp = 16.0 - 12.0 * largeness

        if (pressed && !reduceMotion) {
            val (rr, rz) = GlassSpring.physicalParams(541.54, 29.09)
            swellSpring.configure(rr, rz)
            swellSpring.target = (longSide + liftDp) / longSide

            val dx = touchX - startX
            val dy = touchY - startY
            val dist = hypot(dx, dy)
            if (dist > 0.5) {
                alongX = dx / dist
                alongY = dy / dist
            }
            // liquidum's tanh stretch law (`glass_press.dart:203,209-212`), not a clamp.
            val stretchAmt = STRETCH_LIMIT * tanhSq(dist * dist / STRETCH_SQUARE)
            stretchSpring.configure(0.4, 0.375)
            stretchSpring.target = stretchAmt
            val driftDist = min(DRIFT_LIMIT_DP, dist * DRIFT_PER_POINT)
            driftXSpring.configure(0.4, 0.375)
            driftYSpring.configure(0.4, 0.375)
            driftXSpring.target = alongX * driftDist
            driftYSpring.target = alongY * driftDist
        } else {
            val smallFallK = 246.74 + (304.62 - 246.74) * largeness
            val smallFallC = 11.78 + (20.94 - 11.78) * largeness
            val (fr, fz) = GlassSpring.physicalParams(smallFallK, smallFallC)
            swellSpring.configure(fr, fz)
            swellSpring.target = 1.0
            stretchSpring.target = 0.0
            driftXSpring.target = 0.0
            driftYSpring.target = 0.0
        }

        pressSpring.configure(if (pressed) 0.095 else 0.499, 1.0)
        pressSpring.target = if (pressed) 1.0 else 0.0

        val inside = pressed && touchX in 0.0..widthDp && touchY in 0.0..heightDp
        spreadSpring.configure(0.53, 0.96)
        spreadSpring.target = if (pressed) (if (inside) 0.0 else 1.0) else 3.0

        // Sub-sliced spring steps, as liquidum ticks (`glass_press.dart:221-227`: <= 4ms slices).
        val slices = max(1.0, ceil(dt / 0.004)).toInt()
        val h = dt / slices
        for (i in 0 until slices) {
            swellSpring.step(h)
            pressSpring.step(h)
            spreadSpring.step(h)
            stretchSpring.step(h)
            driftXSpring.step(h)
            driftYSpring.step(h)
        }

        return isActive
    }

    val scaleX: Float
        get() {
            // liquidum `transform()` (`glass_press.dart:244-255`): sx = swell * (1+stretch)^a.
            val a = alongX * alongX - alongY * alongY
            return (swellSpring.value * (1.0 + stretchSpring.value).pow(a)).toFloat()
        }

    val scaleY: Float
        get() {
            val a = alongX * alongX - alongY * alongY
            return (swellSpring.value * (1.0 + stretchSpring.value).pow(-a)).toFloat()
        }

    val driftXDp: Float get() = driftXSpring.value.toFloat()
    val driftYDp: Float get() = driftYSpring.value.toFloat()
    val pressAmount: Float get() = pressSpring.value.coerceIn(0.0, 1.0).toFloat()

    val glowCenterXDp: Float get() = if (glowX == 0.0 && glowY == 0.0) (widthDp / 2.0).toFloat() else glowX.toFloat()
    val glowCenterYDp: Float get() = if (glowX == 0.0 && glowY == 0.0) (heightDp / 2.0).toFloat() else glowY.toFloat()
    val glowRadiusDp: Float
        get() {
            val base = min(160.0, 1.5 * min(widthDp, heightDp))
            return (base * 0.5 * (1.0 + spreadSpring.value)).toFloat()
        }
    val glowAlpha: Float
        get() {
            val longSide = max(widthDp, heightDp)
            val shortSide = min(widthDp, heightDp)
            val largeness = if (longSide <= ULTRA_SMALL_LENGTH_DP) 0.0 else ((shortSide - 44.0) / 116.0).coerceIn(0.0, 1.0)
            val peak = if (longSide <= ULTRA_SMALL_LENGTH_DP) 1.0 else 0.3 - 0.1 * largeness
            return (peak * pressAmount * (1.0 - spreadSpring.value.coerceIn(0.0, 1.0) / 2.0)).toFloat()
        }

    companion object {
        // `lib/src/glass_press.dart:28-86`
        private const val ULTRA_SMALL_LENGTH_DP = 115.0
        private const val STRETCH_LIMIT = 0.1
        private const val STRETCH_SQUARE = 20000.0
        private const val DRIFT_PER_POINT = 0.025
        private const val DRIFT_LIMIT_DP = 3.0

        /** liquidum `_tanh` (`glass_press.dart:209-212`): (1 - e^-2x) / (1 + e^-2x). */
        private fun tanhSq(x: Double): Double {
            val e = exp(-2.0 * x)
            return (1.0 - e) / (1.0 + e)
        }
    }
}

/**
 * Toggle switch physics & metrics ported from `mohamedalsamrai/liquidum`
 * (`lib/src/controls/switch.dart:51-93`).
 */
class SwitchPhysics(initialChecked: Boolean = false) {
    var checked: Boolean = initialChecked
        private set

    var reduceMotion: Boolean = false

    private val positionSpring = GlassSpring.physical(TRAVEL_K, TRAVEL_C, initialValue = if (initialChecked) 1.0 else 0.0, tolerance = 1e-3)
    private val sweepSpring = GlassSpring.physical(SWEEP_K, SWEEP_C, initialValue = if (initialChecked) 1.0 else 0.0, tolerance = 1e-3)
    private val liftSpring = GlassSpring.physical(LIFT_K, LIFT_C, initialValue = 0.0, tolerance = 1e-3)
    private val flex = LensFlex.forWidth(THUMB_WIDTH_DP)

    private var dragging: Boolean = false
    private var pressedDown: Boolean = false
    private var pressStartSeconds: Double = 0.0
    private var holdLiftUntil: Double = Double.NEGATIVE_INFINITY
    private var nowSeconds: Double = 0.0
    private var hasClockSample: Boolean = false
    private var dragStartThumbPos: Double = 0.0
    private var dragAccumDxDp: Double = 0.0
    private var rubberOffsetDp: Double = 0.0

    fun setChecked(value: Boolean, snap: Boolean = false) {
        if (value == checked && !snap) return
        checked = value
        if (!dragging) {
            val t = if (value) 1.0 else 0.0
            if (snap) {
                positionSpring.snap(t)
                sweepSpring.snap(t)
            } else {
                positionSpring.target = t
                sweepSpring.target = t
            }
        }
    }

    fun pointerDown(nowSec: Double) {
        hasClockSample = true
        nowSeconds = nowSec
        pressedDown = true
        dragging = false
        pressStartSeconds = nowSec
        holdLiftUntil = nowSec + TAP_LIFT_S
        dragStartThumbPos = positionSpring.value
        dragAccumDxDp = 0.0
        rubberOffsetDp = 0.0
        if (!reduceMotion) {
            val (lr, lz) = GlassSpring.physicalParams(LIFT_K, LIFT_C)
            liftSpring.configure(lr, lz)
            liftSpring.target = 1.0
        }
    }

    fun dragBy(dxDp: Double, nowSec: Double) {
        hasClockSample = true
        nowSeconds = nowSec
        if (!pressedDown) return
        dragAccumDxDp += dxDp
        if (!dragging && abs(dragAccumDxDp) > 2.0) {
            dragging = true
        }
        if (dragging) {
            val raw = dragStartThumbPos + dragAccumDxDp / TRAVEL_DP
            val clamped = raw.coerceIn(0.0, 1.0)
            rubberOffsetDp = 0.0
            positionSpring.snap(clamped)
            sweepSpring.target = if (clamped >= 0.5) 1.0 else 0.0
        }
    }

    fun pointerUp(nowSec: Double): Boolean {
        hasClockSample = true
        nowSeconds = nowSec
        val wasDragging = dragging
        pressedDown = false
        dragging = false
        rubberOffsetDp = 0.0
        val next = if (wasDragging) positionSpring.value >= 0.5 else !checked
        checked = next
        val t = if (next) 1.0 else 0.0
        positionSpring.target = t
        sweepSpring.target = t
        if (nowSec - pressStartSeconds >= TAP_LIFT_S) {
            holdLiftUntil = Double.NEGATIVE_INFINITY
        }
        return next
    }

    fun pointerCancel(nowSec: Double) {
        hasClockSample = true
        nowSeconds = nowSec
        pressedDown = false
        dragging = false
        rubberOffsetDp = 0.0
        val t = if (checked) 1.0 else 0.0
        positionSpring.target = t
        sweepSpring.target = t
    }

    fun tick(nowSec: Double): Boolean {
        val dt = if (!hasClockSample) 0.0 else (nowSec - nowSeconds).coerceIn(0.0, 0.1)
        hasClockSample = true
        nowSeconds = nowSec

        val shouldLift = !reduceMotion && (pressedDown || nowSec < holdLiftUntil)
        val (lr, lz) = if (shouldLift) GlassSpring.physicalParams(LIFT_K, LIFT_C) else GlassSpring.physicalParams(UNLIFT_K, UNLIFT_C)
        liftSpring.configure(lr, lz)
        liftSpring.target = if (shouldLift) 1.0 else 0.0

        val prevX = thumbCenterXDp.toDouble()
        if (dt > 0.0) {
            flex.aim()
            val slices = max(1, ceil(dt / 0.004).toInt())
            val h = dt / slices
            for (i in 0 until slices) {
                positionSpring.step(h)
                sweepSpring.step(h)
                liftSpring.step(h)
                val v = (thumbCenterXDp.toDouble() - prevX) / h
                for (s in flex.springs) s.step(h)
                flex.kick(v, h, reduceMotion)
            }
        }
        return isActive
    }

    val isActive: Boolean
        get() = pressedDown ||
            nowSeconds < holdLiftUntil ||
            !positionSpring.isSettled ||
            !sweepSpring.isSettled ||
            !liftSpring.isSettled ||
            !flex.isSettled

    val positionProgress: Float get() = positionSpring.value.coerceIn(0.0, 1.0).toFloat()
    val sweepProgress: Float get() = sweepSpring.value.coerceIn(0.0, 1.0).toFloat()
    val liftProgress: Float get() = liftSpring.value.coerceIn(0.0, 1.0).toFloat()

    val thumbCenterXDp: Float
        get() = (INSET_DP + THUMB_WIDTH_DP / 2.0 + TRAVEL_DP * positionSpring.value.coerceIn(0.0, 1.0))
            .coerceIn(MIN_THUMB_CENTER_X_DP, MAX_THUMB_CENTER_X_DP)
            .toFloat()

    val thumbWidthDp: Float
        get() {
            val base = THUMB_WIDTH_DP + (LIFTED_WIDTH_DP - THUMB_WIDTH_DP) * liftProgress
            return (base * flex.scaleXValue).toFloat().coerceIn(THUMB_WIDTH_DP.toFloat(), LIFTED_WIDTH_DP.toFloat())
        }

    val thumbHeightDp: Float
        get() {
            val base = THUMB_HEIGHT_DP + (LIFTED_HEIGHT_DP - THUMB_HEIGHT_DP) * liftProgress
            return (base * flex.scaleYValue).toFloat().coerceIn(THUMB_HEIGHT_DP.toFloat(), LIFTED_HEIGHT_DP.toFloat())
        }

    companion object {
        // `lib/src/controls/switch.dart:53-93`
        const val TRACK_WIDTH_DP: Double = 63.0
        const val TRACK_HEIGHT_DP: Double = 28.0
        const val INSET_DP: Double = 2.0
        const val THUMB_WIDTH_DP: Double = 37.0
        const val THUMB_HEIGHT_DP: Double = 24.0
        const val LIFTED_WIDTH_DP: Double = 58.0
        const val LIFTED_HEIGHT_DP: Double = 38.33
        const val TRAVEL_DP: Double = TRACK_WIDTH_DP - 2.0 * INSET_DP - THUMB_WIDTH_DP // 22dp
        const val MIN_THUMB_CENTER_X_DP: Double = INSET_DP + THUMB_WIDTH_DP / 2.0 // 20.5dp
        const val MAX_THUMB_CENTER_X_DP: Double = MIN_THUMB_CENTER_X_DP + TRAVEL_DP // 42.5dp
        const val RUBBER_BAND: Double = 0.31
        const val TAP_LIFT_S: Double = 0.15
        const val DISABLED_ALPHA: Float = 0.5f

        const val ON_LIGHT_ARGB: Long = 0xFF34C759L
        const val ON_DARK_ARGB: Long = 0xFF30D158L
        const val OFF_LIGHT_ARGB: Long = 0x4D3C3C43L
        const val OFF_DARK_ARGB: Long = 0x4DEBEBF5L
        const val THUMB_ARGB: Long = 0xFFFFFFFFL

        private const val TRAVEL_K = 452.0
        private const val TRAVEL_C = 44.8
        private const val SWEEP_K = 49.0
        private const val SWEEP_C = 14.0
        private const val LIFT_K = 800.0
        private const val LIFT_C = 31.0
        private const val UNLIFT_K = 209.0
        private const val UNLIFT_C = 19.5
    }
}
