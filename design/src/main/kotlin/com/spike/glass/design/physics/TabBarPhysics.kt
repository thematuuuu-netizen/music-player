package com.spike.glass.design.physics

import com.spike.glass.design.motion.GlassSpring
import com.spike.glass.design.motion.LensFlex
import com.spike.glass.design.tokens.DesignTokens
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sign

data class RectDp(
    val centerX: Float,
    val centerY: Float,
    val halfWidth: Float,
    val halfHeight: Float,
) {
    val left: Float get() = centerX - halfWidth
    val top: Float get() = centerY - halfHeight
    val right: Float get() = centerX + halfWidth
    val bottom: Float get() = centerY + halfHeight
    val width: Float get() = halfWidth * 2f
    val height: Float get() = halfHeight * 2f
}

/**
 * Pure Kotlin port of Liquidum's glass tab bar selection physics (`mohamedalsamrai/liquidum`
 * `lib/src/tab_bar/physics.dart:1-850`). All lengths are in logical dp.
 */
class TabBarPhysics(
    count: Int = 6,
    initialSelectedIndex: Int = 2, // Home (`Artists, Albums, Home, Songs, Playlists, Favorites`)
) {
    private enum class TouchKind { DOWN, MOVE, UP }
    private data class TouchEvent(val kind: TouchKind, val time: Double?, val x: Double, val y: Double)

    var count: Int = count.coerceAtLeast(1)
        private set

    var selectedIndex: Int = initialSelectedIndex.coerceIn(0, this.count - 1)
        private set

    var widthDp: Double = 0.0
        private set
    var heightDp: Double = 0.0
        private set

    var reduceMotion: Boolean = false

    // Springs (`physics.dart:186-350`)
    private val scaleSpring = GlassSpring(0.27, 0.625, initialValue = 1.0, tolerance = 1e-5)
    private val stretchXSpring = GlassSpring(0.314, 1.0, tolerance = 1e-6)
    private val stretchYSpring = GlassSpring(0.314, 1.0, tolerance = 1e-6)
    private val offsetSpring = GlassSpring(0.5, 0.75, tolerance = 0.02)
    private val shadowSpring = GlassSpring(0.5, 0.75, tolerance = 0.02)
    private val liftSpring = GlassSpring.physical(631.654682, 50.265482, tolerance = 1e-4)
    private val growthSpring = GlassSpring.physical(631.654682, 50.265482, tolerance = 1e-4)
    private val flex = LensFlex(driftPerState = FLEX_DRIFT_DP)
    private val pressSpring = GlassSpring(PRESS_RISE_R, PRESS_RISE_Z, tolerance = 1e-3)
    private val spreadSpring = GlassSpring(SPREAD_R, SPREAD_Z, initialValue = 3.0, tolerance = 1e-3)

    private val allSprings: List<GlassSpring>
        get() = listOf(
            scaleSpring, stretchXSpring, stretchYSpring, offsetSpring,
            shadowSpring, liftSpring, growthSpring, pressSpring, spreadSpring,
        ) + flex.springs

    private val anchorLog = ArrayDeque<Pair<Double, Double>>()
    private val history = ArrayDeque<Pair<Double, Double>>()
    private val pending = mutableListOf<TouchEvent>()

    private var touchX: Double? = null
    private var touchY: Double? = null
    private var touchStartX: Double = 0.0
    private var touchStartY: Double = 0.0
    private var reportedX: Double? = null
    private var reportedY: Double? = null
    private var pressTime: Double? = null
    private var hangUntil: Double = Double.NEGATIVE_INFINITY
    private var nowSeconds: Double = 0.0
    private var started: Boolean = false
    private var idle: Boolean = true
    private var anchor: Double = 0.0
    private var anchorVelocity: Double = 0.0
    private var glowCenterX: Double? = null
    private var glowCenterY: Double? = null
    private var startTab: Int = 0
    private var leftStartTab: Boolean = false

    val pillWidthDp: Double
        get() = ((widthDp - 2.0 * INSET_DP + overlapForCount(count)) / count).coerceIn(0.0, max(widthDp, 0.0))

    val pillHeightDp: Double
        get() = max(heightDp - 2.0 * INSET_DP, 0.0)

    fun tabCenterDp(index: Int): Double {
        if (widthDp <= 0.0) return 0.0
        val first = INSET_DP + pillWidthDp / 2.0
        val last = widthDp - INSET_DP - pillWidthDp / 2.0
        if (count == 1) return (first + last) / 2.0
        return first + index.coerceIn(0, count - 1) * (last - first) / (count - 1)
    }

    val tabMiddleDp: Double
        get() = INSET_DP + pillHeightDp / 2.0

    fun nearestTab(xDp: Double): Int {
        var best = 0
        var bestDist = abs(tabCenterDp(0) - xDp)
        for (i in 1 until count) {
            val d = abs(tabCenterDp(i) - xDp)
            if (d < bestDist) {
                bestDist = d
                best = i
            }
        }
        return best
    }

    fun layout(widthDp: Double, heightDp: Double, tabCount: Int = count) {
        val first = this.widthDp == 0.0 || this.heightDp == 0.0
        this.widthDp = max(widthDp, 0.0)
        this.heightDp = max(heightDp, 0.0)
        this.count = tabCount.coerceAtLeast(1)
        this.selectedIndex = this.selectedIndex.coerceIn(0, this.count - 1)
        if (first || !isActive) {
            anchor = clampToBar(tabCenterDp(selectedIndex))
            offsetSpring.snap(0.0)
            shadowSpring.snap(anchor)
            history.clear()
            anchorLog.clear()
        } else if (touchX == null) {
            anchor = tabCenterDp(selectedIndex)
            anchorLog.clear()
        }
    }

    val isPressed: Boolean get() = touchX != null

    val isActive: Boolean
        get() = isPressed ||
            pending.isNotEmpty() ||
            nowSeconds < hangUntil ||
            allSprings.any { !it.isSettled }

    val lensCenterXInPlatter: Double
        get() = lensAnchor + offsetSpring.value

    private val lensAnchor: Double
        get() {
            val tx = touchX ?: return anchor
            return clampToBar(fromBarX(tx))
        }

    private val lensVelocity: Double
        get() = anchorVelocity + offsetSpring.velocity

    private fun clampToBar(x: Double): Double {
        val half = pillWidthDp / 2.0
        if (widthDp <= 2.0 * half) return widthDp / 2.0
        return x.coerceIn(half, widthDp - half)
    }

    private fun fromBarX(x: Double): Double {
        return widthDp / 2.0 + (x - widthDp / 2.0 - platterDriftX) / max(platterScaleX, 1e-4)
    }

    fun pointerDown(xDp: Double, yDp: Double, timeSec: Double? = null) {
        reportedX = xDp
        reportedY = yDp
        pending += TouchEvent(TouchKind.DOWN, timeSec, xDp, yDp)
    }

    fun pointerMove(xDp: Double, yDp: Double, timeSec: Double? = null) {
        if (reportedX == null) return
        reportedX = xDp
        reportedY = yDp
        pending += TouchEvent(TouchKind.MOVE, timeSec, xDp, yDp)
    }

    fun pointerUp(timeSec: Double? = null): Int {
        val rx = reportedX ?: return selectedIndex
        selectedIndex = nearestTab(clampToBar(fromBarX(rx)))
        reportedX = null
        reportedY = null
        pending += TouchEvent(TouchKind.UP, timeSec, 0.0, 0.0)
        return selectedIndex
    }

    fun pointerCancel(timeSec: Double? = null) {
        if (reportedX == null) return
        reportedX = null
        reportedY = null
        pending += TouchEvent(TouchKind.UP, timeSec, 0.0, 0.0)
    }

    fun select(index: Int) {
        val target = index.coerceIn(0, count - 1)
        if (target == selectedIndex) return
        selectedIndex = target
        if (touchX == null && reportedX == null) {
            val x = lensCenterXInPlatter
            val v = lensVelocity
            anchor = tabCenterDp(selectedIndex)
            offsetSpring.configure(CATCH_UP_R, CATCH_UP_Z)
            offsetSpring.value = x - anchor
            offsetSpring.velocity = v
            offsetSpring.target = 0.0
            shadowSpring.configure(CATCH_UP_R, CATCH_UP_Z)
            logAnchor(nowSeconds)
        }
    }

    fun tick(nowSec: Double): Boolean {
        if (!started) {
            started = true
            nowSeconds = nowSec
        }
        val elapsed = max(nowSec - nowSeconds, 0.0)
        var start = nowSec - if (idle) minOf(elapsed, FIRST_STEP) else minOf(elapsed, 0.1)

        fun timeOf(e: TouchEvent): Double? {
            val t = e.time ?: return null
            return if (t < nowSec - 0.1 || t > nowSec + 0.05) null else t
        }

        if (idle) {
            for (e in pending) {
                val t = timeOf(e)
                if (t != null) {
                    start = minOf(start, max(t, nowSec - 0.05))
                }
            }
        }
        var t = start
        for (e in pending) {
            val te = (timeOf(e) ?: (start + nowSec) / 2.0).coerceIn(t, nowSec)
            advance(t, te)
            applyEvent(e, te)
            t = te
        }
        pending.clear()
        advance(t, nowSec)
        nowSeconds = nowSec

        if (touchX != null) {
            history.addLast(nowSec to lensAnchor)
            while (history.size > 2 && nowSec - history.first().first > 0.05) {
                history.removeFirst()
            }
            anchorVelocity = slope(history)
        }

        idle = !isActive
        return !idle
    }

    private fun applyEvent(event: TouchEvent, t: Double) {
        when (event.kind) {
            TouchKind.DOWN -> {
                val x = lensCenterXInPlatter
                val v = lensVelocity
                touchX = event.x
                touchY = event.y
                touchStartX = event.x
                touchStartY = event.y
                pressTime = t
                glowCenterX = event.x
                glowCenterY = event.y
                startTab = nearestTab(clampToBar(event.x))
                leftStartTab = false
                spreadSpring.snap(0.0)
                hangUntil = Double.NEGATIVE_INFINITY
                anchor = clampToBar(event.x)
                anchorVelocity = 0.0
                history.clear()
                offsetSpring.configure(CATCH_UP_R, CATCH_UP_Z)
                offsetSpring.value = x - lensAnchor
                offsetSpring.velocity = v
                offsetSpring.target = 0.0
                shadowSpring.configure(CATCH_UP_R, CATCH_UP_Z)
                logAnchor(t)
            }
            TouchKind.MOVE -> {
                if (touchX == null) return
                touchX = event.x
                touchY = event.y
                glowCenterX = event.x
                glowCenterY = event.y
                val nextAnchor = clampToBar(event.x)
                if (nextAnchor != anchor) {
                    shadowSpring.configure(TRAIL_R, TRAIL_Z)
                }
                anchor = nextAnchor
                logAnchor(t)
            }
            TouchKind.UP -> {
                if (touchX == null) return
                val held = pressTime?.let { t - it } ?: 1.0
                hangUntil = if (held < LENS_HANG_TIME_S) t + LENS_HANG_TIME_S else t
                release()
                logAnchor(t)
            }
        }
    }

    private fun release() {
        val x = lensCenterXInPlatter
        val v = lensVelocity
        touchX = null
        touchY = null
        anchor = tabCenterDp(selectedIndex)
        anchorVelocity = 0.0
        history.clear()
        offsetSpring.configure(CATCH_UP_R, CATCH_UP_Z)
        offsetSpring.value = x - anchor
        offsetSpring.velocity = v
        offsetSpring.target = 0.0
        shadowSpring.configure(CATCH_UP_R, CATCH_UP_Z)
    }

    private fun logAnchor(t: Double) {
        anchorLog.addLast(t to anchor)
        while (anchorLog.size > 2 && t - anchorLog[1].first > 0.1) {
            anchorLog.removeFirst()
        }
    }

    private fun anchorAt(t: Double): Double {
        var earliest = anchor
        for (i in anchorLog.indices.reversed()) {
            val (time, a) = anchorLog[i]
            if (time <= t) return a
            earliest = a
        }
        return earliest
    }

    private fun advance(t0: Double, t1: Double) {
        if (t1 <= t0) return
        val splits = mutableListOf<Double>()
        val pTime = pressTime
        if (pTime != null && touchX != null) {
            val s1 = pTime + LIFT_DELAY_S
            val s2 = pTime + CATCH_UP_DELAY_S
            if (s1 > t0 && s1 < t1) splits += s1
            if (s2 > t0 && s2 < t1) splits += s2
        }
        splits.sort()
        var a = t0
        for (b in splits) {
            step(a, b - a)
            a = b
        }
        step(a, t1 - a)
    }

    private fun step(t: Double, dt: Double) {
        if (dt <= 0.0) return
        val down = touchX != null
        val since = pressTime?.let { t - it } ?: Double.POSITIVE_INFINITY

        val (sr, sz) = if (down) SWELL_SPRING else UNSWELL_SPRING
        scaleSpring.configure(sr, sz)
        scaleSpring.target = if (down && !reduceMotion) PRESSED_SCALE else 1.0

        var kx = 0.0
        var ky = 0.0
        if (down && !reduceMotion) {
            val px = touchX ?: 0.0
            val py = touchY ?: 0.0
            val dx = px - touchStartX
            val dy = py - touchStartY
            val outX = max(max(-px, px - widthDp), 0.0)
            val outY = max(max(-py, py - heightDp), 0.0)
            val sideX = if (dx != 0.0) sign(dx) else if (px < widthDp / 2.0) -1.0 else 1.0
            val sideY = if (dy != 0.0) sign(dy) else if (py < heightDp / 2.0) -1.0 else 1.0
            kx = sideX * (STRETCH_PER_POINT * abs(dx) + STRETCH_PER_OUTSIDE_POINT * outX)
            ky = sideY * (STRETCH_PER_POINT * abs(dy) + STRETCH_PER_OUTSIDE_POINT * outY)
        }
        val (kr, kz) = if (down) STRETCH_FOLLOW else UNSWELL_SPRING
        stretchXSpring.configure(kr, kz)
        stretchXSpring.target = kx
        stretchYSpring.configure(kr, kz)
        stretchYSpring.target = ky

        val hanging = !down && t < hangUntil
        val lifted = !reduceMotion && ((down && since >= LIFT_DELAY_S) || hanging)
        liftSpring.target = if (lifted) 1.0 else if (down) liftSpring.target else 0.0
        val (gr, gz) = if (hanging) HANG_GROWTH_SPRING else LIFT_SPRING
        growthSpring.configure(gr, gz)
        growthSpring.target = liftSpring.target

        val (pr, pz) = if (down) PRESS_RISE_R to PRESS_RISE_Z else PRESS_FALL_R to PRESS_FALL_Z
        pressSpring.configure(pr, pz)
        pressSpring.target = if (down) 1.0 else 0.0

        leftStartTab = leftStartTab || (down && nearestTab(shadowSpring.value) != startTab)
        spreadSpring.configure(SPREAD_R, SPREAD_Z)
        spreadSpring.target = if (down) (if (leftStartTab) 1.0 else 0.0) else 3.0

        flex.aim()
        shadowSpring.target = anchorAt(t - TRAIL_DELAY_S)

        val waiting = down && since < CATCH_UP_DELAY_S
        val slices = max(1, ceil(dt / 0.004).toInt())
        val h = dt / slices
        for (i in 0 until slices) {
            for (s in allSprings) {
                if (waiting && (s === offsetSpring || s === shadowSpring)) continue
                s.step(h)
            }
            flex.kick(shadowScreenVelocity, h, reduceMotion)
        }
    }

    private val shadowScreenVelocity: Double
        get() {
            val kx = abs(stretchXSpring.value)
            val ky = abs(stretchYSpring.value)
            val kxv = sign(stretchXSpring.value) * stretchXSpring.velocity
            val kyv = sign(stretchYSpring.value) * stretchYSpring.velocity
            val l = scaleSpring.value
            val lv = scaleSpring.velocity
            val sx = l * (1.0 + kx) / (1.0 + ky)
            val sxv = lv * (1.0 + kx) / (1.0 + ky) +
                l * kxv / (1.0 + ky) -
                l * (1.0 + kx) * kyv / ((1.0 + ky) * (1.0 + ky))
            val driftV = DRIFT_PER_STRETCH * widthDp * stretchXSpring.velocity
            return driftV + shadowSpring.velocity * sx + (shadowSpring.value - widthDp / 2.0) * sxv
        }

    // ---- Outputs in logical dp ----

    val platterScale: Double get() = scaleSpring.value
    val platterScaleX: Double get() = scaleSpring.value * (1.0 + abs(stretchXSpring.value)) / (1.0 + abs(stretchYSpring.value))
    val platterScaleY: Double get() = scaleSpring.value * (1.0 + abs(stretchYSpring.value)) / (1.0 + abs(stretchXSpring.value))
    val platterDriftX: Double get() = DRIFT_PER_STRETCH * stretchXSpring.value * widthDp
    val platterDriftY: Double get() = DRIFT_PER_STRETCH * stretchYSpring.value * heightDp

    val liftProgress: Float get() = liftSpring.value.coerceIn(0.0, 1.0).toFloat()
    val growth: Double get() = growthSpring.value
    val press: Float get() = pressSpring.value.coerceIn(0.0, 1.0).toFloat()
    val glowX: Float get() = (glowCenterX ?: widthDp / 2.0).toFloat()
    val glowY: Float get() = (glowCenterY ?: heightDp / 2.0).toFloat()
    val glowSizeDp: Float get() = (GLOW_DIAMETER_DP * (1.0 + spreadSpring.value) * platterScaleX).toFloat()
    val glowSigmaDp: Float get() = (GLOW_BLUR_DP * platterScaleX).toFloat()
    val glowAlpha: Float get() = (GLOW_OPACITY * press * (1.0 - spreadSpring.value.coerceIn(0.0, 1.0) / 2.0)).toFloat()

    val flexScaleX: Double get() = flex.scaleXValue
    val flexScaleY: Double get() = flex.scaleYValue
    val flexDrift: Double get() = flex.drift

    val platterRectDp: RectDp
        get() = RectDp(
            centerX = (widthDp / 2.0 + platterDriftX).toFloat(),
            centerY = (heightDp / 2.0 + platterDriftY).toFloat(),
            halfWidth = (widthDp * platterScaleX / 2.0).toFloat(),
            halfHeight = (heightDp * platterScaleY / 2.0).toFloat(),
        )

    /** Resting pill inside the bar's layout coordinates (`physics.dart:834-840`). */
    val pillRectDp: RectDp
        get() {
            val halfW = pillWidthDp / 2.0
            val halfH = pillHeightDp / 2.0
            val cx = widthDp / 2.0 + platterDriftX + (lensCenterXInPlatter - widthDp / 2.0) * platterScaleX
            val cy = heightDp / 2.0 + platterDriftY + (tabMiddleDp - heightDp / 2.0) * platterScaleY
            return RectDp(
                centerX = cx.toFloat(),
                centerY = cy.toFloat(),
                halfWidth = (halfW * platterScaleX).toFloat(),
                halfHeight = (halfH * platterScaleY).toFloat(),
            )
        }

    /** Lifted lens in bar coordinates (`physics.dart:818-832`: grows +8dp on each side, rising 4dp out). */
    val lensRectDp: RectDp
        get() {
            val halfW = (pillWidthDp / 2.0 + LIFT_OUTSET_DP * growth) * flex.scaleXValue * platterScaleX
            val halfH = (pillHeightDp / 2.0 + LIFT_OUTSET_DP * growth) * flex.scaleYValue * platterScaleY
            val px = lensCenterXInPlatter + flex.drift
            val cx = widthDp / 2.0 + platterDriftX + (px - widthDp / 2.0) * platterScaleX
            val cy = heightDp / 2.0 + platterDriftY + (tabMiddleDp - heightDp / 2.0) * platterScaleY
            return RectDp(
                centerX = cx.toFloat(),
                centerY = cy.toFloat(),
                halfWidth = max(halfW, 1.0).toFloat(),
                halfHeight = max(halfH, 1.0).toFloat(),
            )
        }

    companion object {
        // `lib/src/tab_bar/physics.dart:41-88,185-334`
        const val INSET_DP: Double = DesignTokens.CAPSULE_INSET_DP.toDouble()
        const val TAB_HEIGHT_DP: Double = DesignTokens.CAPSULE_ROW_HEIGHT_DP.toDouble()
        const val LIFT_OUTSET_DP: Double = 8.0
        const val PRESSED_SCALE: Double = 1.0355
        const val LENS_HANG_TIME_S: Double = 0.22
        const val GLOW_DIAMETER_DP: Double = 93.0
        const val GLOW_BLUR_DP: Double = 46.5
        const val GLOW_OPACITY: Double = 0.2845

        private const val STRETCH_PER_POINT = 2.77e-5
        private const val STRETCH_PER_OUTSIDE_POINT = 8.2e-5
        private const val DRIFT_PER_STRETCH = 1.075
        private const val CATCH_UP_R = 0.405
        private const val CATCH_UP_Z = 0.85
        private const val CATCH_UP_DELAY_S = 0.024
        private const val TRAIL_R = 0.2618
        private const val TRAIL_Z = 0.75
        private const val TRAIL_DELAY_S = 0.008
        private const val LIFT_DELAY_S = 0.015
        private const val FLEX_DRIFT_DP = -14.8
        private const val PRESS_RISE_R = 0.181
        private const val PRESS_RISE_Z = 0.865
        private const val PRESS_FALL_R = 0.499
        private const val PRESS_FALL_Z = 1.0
        private const val SPREAD_R = 0.53
        private const val SPREAD_Z = 0.96
        private const val FIRST_STEP = 1.0 / 120.0

        private val SWELL_SPRING = GlassSpring.physicalParams(541.54208, 29.088821)
        private val UNSWELL_SPRING = GlassSpring.physicalParams(304.61742, 20.943951)
        private val LIFT_SPRING = GlassSpring.physicalParams(631.654682, 50.265482)
        private val HANG_GROWTH_SPRING = GlassSpring.physicalParams(157.91367, 25.132741).first to 1.0
        private val STRETCH_FOLLOW = 0.314 to 1.0

        fun overlapForCount(count: Int): Double = when {
            count <= 3 -> 8.0 * (count - 1)
            count == 4 -> 40.0
            else -> 33.0 // `physics.dart:87` — 33dp total overlap at 5/6 tabs
        }

        private fun slope(samples: ArrayDeque<Pair<Double, Double>>): Double {
            val n = samples.size
            if (n < 2) return 0.0
            var mt = 0.0
            var mx = 0.0
            for ((t, x) in samples) {
                mt += t
                mx += x
            }
            mt /= n
            mx /= n
            var num = 0.0
            var den = 0.0
            for ((t, x) in samples) {
                num += (t - mt) * (x - mx)
                den += (t - mt) * (t - mt)
            }
            return if (den == 0.0) 0.0 else num / den
        }
    }
}
