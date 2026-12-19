package com.spike.glass.app.glass

import android.graphics.Color as AndroidColor
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.Song
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.ui.LocalAppFontFamily
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.physics.GlassPressPhysics
import com.spike.glass.design.physics.MiniPlayerVisibilityPhysics
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassTab
import java.util.ArrayDeque
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Shared chrome bridge so the bottom-right Settings glass circle in [FloatingGlassDock]
 * invokes the drawer/settings callback registered by TopRightPersistentChrome even without
 * changing call-site wiring.
 */
object GlassDockChromeBridge {
    var onMenuClick: (() -> Unit)? by mutableStateOf(null)
}

/**
 * Live scrollable list/grid metrics supplied by the active route to drive the dock's
 * compact-on-scroll behavior.
 */
@Stable
interface DockViewportMetrics {
    val rangePx: Float
    val distanceToStartPx: Float
    val atStart: Boolean
    val atEnd: Boolean
    val isScrolling: Boolean
}

/**
 * Exact damped harmonic oscillator spring matching liquidum's `GlassSpring(response, dampingRatio)`.
 */
private class LiquidumGlassSpring(
    private var response: Double,
    private var dampingRatio: Double,
    initialValue: Double = 0.0,
    private val tolerance: Double = 1e-4,
) {
    var value: Double = initialValue
    var velocity: Double = 0.0
    var target: Double = initialValue

    val isSettled: Boolean
        get() = abs(value - target) <= tolerance && abs(velocity) <= tolerance

    fun configure(response: Double, dampingRatio: Double) {
        this.response = response
        this.dampingRatio = dampingRatio
    }

    fun snap(v: Double) {
        value = v
        target = v
        velocity = 0.0
    }

    fun step(dtRaw: Double) {
        val dt = dtRaw.coerceIn(0.0, 0.1)
        if (dt <= 0.0) return
        val x = value - target
        val v = velocity
        if (abs(x) <= tolerance && abs(v) <= tolerance) {
            value = target
            velocity = 0.0
            return
        }
        val omega0 = (2.0 * PI) / max(response, 1e-4)
        val zeta = dampingRatio.coerceAtLeast(1e-4)
        val newX: Double
        val newV: Double
        when {
            zeta < 1.0 - 1e-6 -> {
                val omegaD = omega0 * sqrt(1.0 - zeta * zeta)
                val decay = exp(-zeta * omega0 * dt)
                val c1 = x
                val c2 = (v + zeta * omega0 * x) / omegaD
                val cosT = cos(omegaD * dt)
                val sinT = sin(omegaD * dt)
                newX = decay * (c1 * cosT + c2 * sinT)
                newV = decay * ((c2 * omegaD - c1 * zeta * omega0) * cosT -
                    (c1 * omegaD + c2 * zeta * omega0) * sinT)
            }
            abs(zeta - 1.0) <= 1e-6 -> {
                val decay = exp(-omega0 * dt)
                val c1 = x
                val c2 = v + omega0 * x
                newX = decay * (c1 + c2 * dt)
                newV = decay * (c2 - omega0 * (c1 + c2 * dt))
            }
            else -> {
                val s = sqrt(zeta * zeta - 1.0)
                val r1 = -omega0 * (zeta - s)
                val r2 = -omega0 * (zeta + s)
                val c2 = (v - r1 * x) / (r2 - r1)
                val c1 = x - c2
                val e1 = exp(r1 * dt)
                val e2 = exp(r2 * dt)
                newX = c1 * e1 + c2 * e2
                newV = c1 * r1 * e1 + c2 * r2 * e2
            }
        }
        if (abs(newX) <= tolerance && abs(newV) <= tolerance) {
            value = target
            velocity = 0.0
        } else {
            value = target + newX
            velocity = newV
        }
    }

    companion object {
        fun physical(
            mass: Double,
            stiffness: Double,
            damping: Double,
            initialValue: Double = 0.0,
            tolerance: Double = 1e-4,
        ): LiquidumGlassSpring {
            val m = max(mass, 1e-4)
            val k = max(stiffness, 1e-4)
            val response = 2.0 * PI * sqrt(m / k)
            val zeta = damping / (2.0 * sqrt(k * m))
            return LiquidumGlassSpring(response, zeta, initialValue, tolerance)
        }
    }
}

/**
 * Bounded, area-preserving soft-body flex matching `liquidum-physics.dart`'s `LensFlex` contract
 * (`driftPerState = -14.8`). Because `lens_flex.dart` was not attached in the source bundle, this
 * uses a critically-damped velocity-kicked oscillator clamped tightly so the lens never deforms.
 */
private class LiquidumLensFlex(
    private val driftPerState: Double = -14.8,
) {
    private val stateSpring = LiquidumGlassSpring(
        response = 0.28,
        dampingRatio = 0.78,
        tolerance = 1e-4,
    )
    private var lastVelocity = 0.0

    val springs: List<LiquidumGlassSpring> = listOf(stateSpring)

    val state: Double get() = stateSpring.value

    val drift: Double get() = (driftPerState * stateSpring.value).coerceIn(-6.5, 6.5)

    val scaleX: Double
        get() = (1.0 + abs(stateSpring.value) * 0.24).coerceIn(0.94, 1.09)

    val scaleY: Double
        get() = 1.0 / scaleX

    fun aim() {
        stateSpring.target = 0.0
    }

    fun kick(screenVelocity: Double, dt: Double, reduceMotion: Boolean) {
        if (reduceMotion || dt <= 0.0) {
            stateSpring.snap(0.0)
            lastVelocity = 0.0
            return
        }
        val accel = (screenVelocity - lastVelocity) / max(dt, 1e-4)
        lastVelocity = screenVelocity
        // Gentle velocity impulse bounded to prevent rubbery distortion on flicks.
        val impulse = (accel * 0.000018 * dt).coerceIn(-0.08, 0.08)
        stateSpring.velocity = (stateSpring.velocity + impulse).coerceIn(-2.2, 2.2)
    }
}

/**
 * Exact port of liquidum `liquidum-physics.dart` (`GlassTabBarPhysics`).
 * UIKit iOS 26.5 measured geometry, springs, delays, lift, swell, stretch, drift, and overlap.
 */
private class LiquidumTabBarPhysics(
    count: Int,
    selectedIndex: Int,
) {
    companion object {
        const val INSET = 4.0
        const val TAB_HEIGHT = 54.0
        const val LIFT_OUTSET = 8.0
        const val PRESSED_SCALE = 1.0355
        const val LENS_HANG_TIME = 0.22
        const val GLOW_DIAMETER = 93.0
        const val GLOW_BLUR = 46.5
        const val GLOW_OPACITY = 0.2845

        private const val STRETCH_PER_POINT = 2.77e-5
        private const val STRETCH_PER_OUTSIDE_POINT = 8.2e-5
        private const val DRIFT_PER_STRETCH = 1.075
        private const val STRETCH_FOLLOW_R = 0.314
        private const val STRETCH_FOLLOW_Z = 1.0

        private const val CATCH_UP_R = 0.405
        private const val CATCH_UP_Z = 0.85
        private const val CATCH_UP_DELAY = 0.024

        private const val TRAIL_R = 0.2618
        private const val TRAIL_Z = 0.75
        private const val TRAIL_DELAY = 0.008

        private const val LIFT_DELAY = 0.015
        private const val LIFT_STIFFNESS = 631.654682
        private const val LIFT_DAMPING = 50.265482
        private const val HANG_STIFFNESS = 157.91367

        private const val FLEX_DRIFT = -14.8

        private const val PRESS_RISE_R = 0.181
        private const val PRESS_RISE_Z = 0.865
        private const val PRESS_FALL_R = 0.499
        private const val PRESS_FALL_Z = 1.0
        private const val SPREADING_R = 0.53
        private const val SPREADING_Z = 0.96

        private const val FIRST_STEP = 1.0 / 120.0

        private fun zeta(stiffness: Double, damping: Double): Double =
            damping / (2.0 * sqrt(stiffness))

        private fun response(stiffness: Double): Double =
            2.0 * PI / sqrt(stiffness)

        private val SWELL_R = response(541.54208)
        private val SWELL_Z = zeta(541.54208, 29.088821)
        private val UNSWELL_R = response(304.61742)
        private val UNSWELL_Z = zeta(304.61742, 20.943951)
        private val LIFT_SPRING_R = response(LIFT_STIFFNESS)
        private val LIFT_SPRING_Z = zeta(LIFT_STIFFNESS, LIFT_DAMPING)
        private val HANG_GROWTH_R = response(HANG_STIFFNESS)
        private const val HANG_GROWTH_Z = 1.0

        private fun overlap(count: Int, search: Boolean): Double = when {
            (search && count <= 2) || (!search && count <= 3) -> 8.0 * (count - 1)
            search && count == 3 -> 20.0
            search -> 22.0
            count == 4 -> 40.0
            else -> 33.0
        }
    }

    data class RectD(val left: Double, val top: Double, val right: Double, val bottom: Double) {
        val width: Double get() = max(right - left, 0.0)
        val height: Double get() = max(bottom - top, 0.0)
        val centerX: Double get() = (left + right) * 0.5
        val centerY: Double get() = (top + bottom) * 0.5
    }

    private enum class TouchKind { DOWN, MOVE, UP }
    private class TouchEvent(val kind: TouchKind, val time: Double?, val x: Double, val y: Double)

    private var width = 0.0
    private var height = 0.0
    private var padLeft = INSET
    private var padTop = INSET
    private var padRight = INSET
    private var padBottom = INSET
    private var _count = count.coerceAtLeast(1)
    private var _search = true
    private var _selected = selectedIndex.coerceIn(0, _count - 1)

    var reduceMotion: Boolean = false

    private val scaleSpring = LiquidumGlassSpring(0.27, 0.625, 1.0, 1e-5)
    private val stretchX = LiquidumGlassSpring(STRETCH_FOLLOW_R, STRETCH_FOLLOW_Z, 0.0, 1e-6)
    private val stretchY = LiquidumGlassSpring(STRETCH_FOLLOW_R, STRETCH_FOLLOW_Z, 0.0, 1e-6)
    private val shadowSpring = LiquidumGlassSpring(0.5, 0.75, 0.0, 0.02)
    private val offsetSpring = LiquidumGlassSpring(0.5, 0.75, 0.0, 0.02)
    private val liftSpring = LiquidumGlassSpring.physical(1.0, LIFT_STIFFNESS, LIFT_DAMPING, 0.0, 1e-4)
    private val growthSpring = LiquidumGlassSpring.physical(1.0, LIFT_STIFFNESS, LIFT_DAMPING, 0.0, 1e-4)
    private val flex = LiquidumLensFlex(driftPerState = FLEX_DRIFT)
    private val pressSpring = LiquidumGlassSpring(PRESS_RISE_R, PRESS_RISE_Z, 0.0, 1e-3)
    private val spreadSpring = LiquidumGlassSpring(SPREADING_R, SPREADING_Z, 0.0, 1e-3)

    private val allSprings: List<LiquidumGlassSpring> = listOf(
        scaleSpring,
        stretchX,
        stretchY,
        offsetSpring,
        shadowSpring,
        liftSpring,
        growthSpring,
        pressSpring,
        spreadSpring,
    ) + flex.springs

    private val anchorLog = ArrayDeque<Pair<Double, Double>>()
    private val history = ArrayDeque<Pair<Double, Double>>()
    private val pending = ArrayList<TouchEvent>()

    private var touchX: Double? = null
    private var touchY: Double? = null
    private var touchStartX = 0.0
    private var touchStartY = 0.0
    private var reportedX: Double? = null
    private var reportedY: Double? = null
    private var pressTime: Double? = null
    private var hangUntil = Double.NEGATIVE_INFINITY
    private var glowCenterX: Double? = null
    private var glowCenterY: Double? = null
    private var startTab = 0
    private var leftStartTab = false

    private var anchor = 0.0
    private var anchorVelocity = 0.0
    private var now = 0.0
    private var started = false
    private var idle = true

    val selectedIndex: Int get() = _selected
    val isPressed: Boolean get() = touchX != null

    val isActive: Boolean
        get() = isPressed ||
            pending.isNotEmpty() ||
            now < hangUntil ||
            allSprings.any { !it.isSettled }

    val pillWidth: Double
        get() {
            val horiz = padLeft + padRight
            return ((width - horiz + overlap(_count, _search)) / _count).coerceIn(0.0, max(width, 0.0))
        }

    val pillHeight: Double
        get() = max(height - (padTop + padBottom), 0.0)

    val tabMiddle: Double
        get() = padTop + pillHeight * 0.5

    fun tabCenter(index: Int): Double {
        val pw = pillWidth
        val first = padLeft + pw * 0.5
        val last = width - padRight - pw * 0.5
        if (_count <= 1) return (first + last) * 0.5
        return first + index * (last - first) / (_count - 1)
    }

    fun nearestTab(x: Double): Int {
        var best = 0
        var bestDist = abs(tabCenter(0) - x)
        for (i in 1 until _count) {
            val d = abs(tabCenter(i) - x)
            if (d < bestDist) {
                bestDist = d
                best = i
            }
        }
        return best
    }

    fun layout(
        widthDp: Double,
        heightDp: Double,
        count: Int,
        padLeftDp: Double = INSET,
        padTopDp: Double = INSET,
        padRightDp: Double = INSET,
        padBottomDp: Double = INSET,
        search: Boolean = true,
    ) {
        val first = width == 0.0 && height == 0.0
        val widthChanged = abs(widthDp - width) > 0.25
        width = max(widthDp, 0.0)
        height = max(heightDp, 0.0)
        padLeft = padLeftDp
        padTop = padTopDp
        padRight = padRightDp
        padBottom = padBottomDp
        _count = count.coerceAtLeast(1)
        _search = search
        _selected = _selected.coerceIn(0, _count - 1)

        if (first || (!isActive && widthChanged)) {
            anchor = clampToBar(tabCenter(_selected))
            offsetSpring.snap(0.0)
            shadowSpring.snap(anchor)
            history.clear()
            anchorLog.clear()
        } else if (touchX == null && widthChanged) {
            anchor = clampToBar(tabCenter(_selected))
            anchorLog.clear()
        }
    }

    private fun clampToBar(x: Double): Double {
        val half = pillWidth * 0.5
        if (width <= 2.0 * half) return width * 0.5
        return x.coerceIn(half, width - half)
    }

    private fun fromBarX(x: Double): Double {
        val sx = max(platterScaleX, 1e-4)
        return width * 0.5 + (x - width * 0.5 - platterDriftX) / sx
    }

    private val lensAnchor: Double
        get() {
            val tx = touchX ?: return anchor
            return clampToBar(fromBarX(tx))
        }

    val lensX: Double get() = lensAnchor + offsetSpring.value
    private val lensVelocity: Double get() = anchorVelocity + offsetSpring.velocity

    private fun anchorAt(t: Double): Double {
        var earliest = anchor
        val iter = anchorLog.descendingIterator()
        while (iter.hasNext()) {
            val (time, a) = iter.next()
            if (time <= t) return a
            earliest = a
        }
        return earliest
    }

    private fun logAnchor(t: Double) {
        anchorLog.addLast(t to anchor)
        while (anchorLog.size > 2) {
            val iter = anchorLog.iterator()
            iter.next()
            val second = iter.next()
            if (t - second.first > 0.1) {
                anchorLog.removeFirst()
            } else {
                break
            }
        }
    }

    fun pointerDown(xDp: Double, yDp: Double, timeSec: Double? = null) {
        reportedX = xDp
        reportedY = yDp
        pending.add(TouchEvent(TouchKind.DOWN, timeSec, xDp, yDp))
    }

    fun pointerMove(xDp: Double, yDp: Double, timeSec: Double? = null) {
        if (reportedX == null) return
        reportedX = xDp
        reportedY = yDp
        pending.add(TouchEvent(TouchKind.MOVE, timeSec, xDp, yDp))
    }

    fun pointerUp(timeSec: Double? = null): Int {
        val rx = reportedX ?: return _selected
        _selected = nearestTab(clampToBar(fromBarX(rx)))
        reportedX = null
        reportedY = null
        pending.add(TouchEvent(TouchKind.UP, timeSec, rx, 0.0))
        return _selected
    }

    fun pointerCancel(timeSec: Double? = null) {
        if (reportedX == null) return
        reportedX = null
        reportedY = null
        pending.add(TouchEvent(TouchKind.UP, timeSec, 0.0, 0.0))
    }

    fun select(index: Int) {
        val clamped = index.coerceIn(0, _count - 1)
        if (clamped == _selected) return
        _selected = clamped
        if (touchX == null && reportedX == null) {
            val x = lensX
            val v = lensVelocity
            anchor = tabCenter(_selected)
            offsetSpring.configure(CATCH_UP_R, CATCH_UP_Z)
            offsetSpring.value = x - anchor
            offsetSpring.velocity = v
            offsetSpring.target = 0.0
            shadowSpring.configure(CATCH_UP_R, CATCH_UP_Z)
            logAnchor(now)
        }
    }

    private fun applyEvent(event: TouchEvent, t: Double) {
        when (event.kind) {
            TouchKind.DOWN -> {
                val x = lensX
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
                val a = clampToBar(event.x)
                if (a != anchor) {
                    shadowSpring.configure(TRAIL_R, TRAIL_Z)
                }
                anchor = a
                logAnchor(t)
            }
            TouchKind.UP -> {
                if (touchX == null) return
                val held = pressTime?.let { t - it } ?: 1.0
                hangUntil = if (held < LENS_HANG_TIME) t + LENS_HANG_TIME else t
                release()
                logAnchor(t)
            }
        }
    }

    private fun release() {
        val x = lensX
        val v = lensVelocity
        touchX = null
        touchY = null
        anchor = tabCenter(_selected)
        anchorVelocity = 0.0
        history.clear()
        offsetSpring.configure(CATCH_UP_R, CATCH_UP_Z)
        offsetSpring.value = x - anchor
        offsetSpring.velocity = v
        offsetSpring.target = 0.0
        shadowSpring.configure(CATCH_UP_R, CATCH_UP_Z)
    }

    fun tick(nowSec: Double): Boolean {
        if (!started) {
            started = true
            now = nowSec
        }
        val elapsed = max(nowSec - now, 0.0)
        var start = nowSec - if (idle) min(elapsed, FIRST_STEP) else min(elapsed, 0.1)

        fun timeOf(e: TouchEvent): Double? {
            val t = e.time ?: return null
            return if (t < nowSec - 0.1 || t > nowSec + 0.05) null else t
        }

        if (idle) {
            for (e in pending) {
                val t = timeOf(e)
                if (t != null) {
                    start = min(start, max(t, nowSec - 0.05))
                }
            }
        }
        var t = start
        for (e in pending) {
            val te = (timeOf(e) ?: ((start + nowSec) * 0.5)).coerceIn(t, nowSec)
            advance(t, te)
            applyEvent(e, te)
            t = te
        }
        pending.clear()
        advance(t, nowSec)
        now = nowSec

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

    private fun advance(t0: Double, t1: Double) {
        if (t1 <= t0) return
        val pTime = pressTime
        val splits = ArrayList<Double>(2)
        if (pTime != null && touchX != null) {
            val s1 = pTime + LIFT_DELAY
            val s2 = pTime + CATCH_UP_DELAY
            if (s1 > t0 && s1 < t1) splits.add(s1)
            if (s2 > t0 && s2 < t1) splits.add(s2)
        }
        splits.sort()
        var a = t0
        for (b in splits) {
            stepSlice(a, b - a)
            a = b
        }
        stepSlice(a, t1 - a)
    }

    private fun stepSlice(t: Double, dt: Double) {
        if (dt <= 0.0) return
        val down = touchX != null
        val since = pressTime?.let { t - it } ?: Double.POSITIVE_INFINITY

        // Platter swell & stretch.
        val sr = if (down) SWELL_R else UNSWELL_R
        val sz = if (down) SWELL_Z else UNSWELL_Z
        scaleSpring.configure(sr, sz)
        scaleSpring.target = if (down && !reduceMotion) PRESSED_SCALE else 1.0

        var kx = 0.0
        var ky = 0.0
        if (down && !reduceMotion) {
            val px = touchX ?: 0.0
            val py = touchY ?: 0.0
            val movedX = px - touchStartX
            val movedY = py - touchStartY
            val outX = max(max(-px, px - width), 0.0)
            val outY = max(max(-py, py - height), 0.0)
            val sideX = if (movedX != 0.0) sign(movedX) else if (px < width * 0.5) -1.0 else 1.0
            val sideY = if (movedY != 0.0) sign(movedY) else if (py < height * 0.5) -1.0 else 1.0
            kx = sideX * (STRETCH_PER_POINT * abs(movedX) + STRETCH_PER_OUTSIDE_POINT * outX)
            ky = sideY * (STRETCH_PER_POINT * abs(movedY) + STRETCH_PER_OUTSIDE_POINT * outY)
        }
        val kr = if (down) STRETCH_FOLLOW_R else UNSWELL_R
        val kz = if (down) STRETCH_FOLLOW_Z else UNSWELL_Z
        stretchX.configure(kr, kz)
        stretchX.target = kx
        stretchY.configure(kr, kz)
        stretchY.target = ky

        val hanging = !down && t < hangUntil
        val lifted = !reduceMotion && ((down && since >= LIFT_DELAY) || hanging)
        liftSpring.target = if (lifted) 1.0 else if (down) liftSpring.target else 0.0

        val gr = if (hanging) HANG_GROWTH_R else LIFT_SPRING_R
        val gz = if (hanging) HANG_GROWTH_Z else LIFT_SPRING_Z
        growthSpring.configure(gr, gz)
        growthSpring.target = liftSpring.target

        pressSpring.configure(if (down) PRESS_RISE_R else PRESS_FALL_R, if (down) PRESS_RISE_Z else PRESS_FALL_Z)
        pressSpring.target = if (down) 1.0 else 0.0

        leftStartTab = leftStartTab || (down && nearestTab(shadowSpring.value) != startTab)
        spreadSpring.configure(SPREADING_R, SPREADING_Z)
        spreadSpring.target = if (down) { if (leftStartTab) 1.0 else 0.0 } else 3.0

        flex.aim()
        shadowSpring.target = anchorAt(t - TRAIL_DELAY)

        val waiting = down && since < CATCH_UP_DELAY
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
            val kx = abs(stretchX.value)
            val ky = abs(stretchY.value)
            val kxv = sign(stretchX.value) * stretchX.velocity
            val kyv = sign(stretchY.value) * stretchY.velocity
            val l = scaleSpring.value
            val lv = scaleSpring.velocity
            val sx = l * (1.0 + kx) / (1.0 + ky)
            val denom = (1.0 + ky) * (1.0 + ky)
            val sxv = lv * (1.0 + kx) / (1.0 + ky) +
                l * kxv / (1.0 + ky) -
                l * (1.0 + kx) * kyv / denom
            val driftV = DRIFT_PER_STRETCH * width * stretchX.velocity
            return driftV + shadowSpring.velocity * sx + (shadowSpring.value - width * 0.5) * sxv
        }

    private fun slope(samples: Iterable<Pair<Double, Double>>): Double {
        var n = 0
        var mt = 0.0
        var mx = 0.0
        for ((t, x) in samples) {
            mt += t
            mx += x
            n++
        }
        if (n < 2) return 0.0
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

    private val kxAbs: Double get() = abs(stretchX.value)
    private val kyAbs: Double get() = abs(stretchY.value)

    val platterScaleX: Double
        get() = (scaleSpring.value * (1.0 + kxAbs) / (1.0 + kyAbs)).coerceIn(0.96, 1.06)

    val platterScaleY: Double
        get() = (scaleSpring.value * (1.0 + kyAbs) / (1.0 + kxAbs)).coerceIn(0.96, 1.06)

    val platterDriftX: Double
        get() = (DRIFT_PER_STRETCH * stretchX.value * width).coerceIn(-6.0, 6.0)

    val platterDriftY: Double
        get() = (DRIFT_PER_STRETCH * stretchY.value * height).coerceIn(-3.0, 3.0)

    val liftProgress: Float
        get() = liftSpring.value.coerceIn(0.0, 1.0).toFloat()

    val flexScaleX: Double get() = flex.scaleX
    val flexScaleY: Double get() = flex.scaleY
    val flexDrift: Double get() = flex.drift

    val pressProgress: Float
        get() = pressSpring.value.coerceIn(0.0, 1.0).toFloat()

    val glowSize: Double
        get() = GLOW_DIAMETER * (1.0 + spreadSpring.value) * platterScaleX

    val glowAlpha: Float
        get() = (GLOW_OPACITY * pressProgress * (1.0 - spreadSpring.value.coerceIn(0.0, 1.0) * 0.5)).toFloat()

    val pillRectInPlatter: RectD
        get() {
            val pw = pillWidth
            val ph = pillHeight
            val cx = (lensX + flex.drift).coerceIn(padLeft + pw * 0.5, max(width - padRight - pw * 0.5, padLeft + pw * 0.5))
            val cy = tabMiddle
            val w = pw * flex.scaleX
            val h = ph * flex.scaleY
            return RectD(
                left = (cx - w * 0.5).coerceIn(padLeft, max(width - padRight - w, padLeft)),
                top = cy - h * 0.5,
                right = (cx + w * 0.5).coerceAtMost(width - padRight),
                bottom = cy + h * 0.5,
            )
        }

    val lensInPlatter: RectD
        get() {
            val g = max(growthSpring.value, -0.25)
            val side = LIFT_OUTSET * g
            val up = (LIFT_OUTSET - INSET + padTop) * g
            val down = (LIFT_OUTSET - INSET + padBottom) * g
            val w = (pillWidth + 2.0 * side) * flex.scaleX
            val h = (pillHeight + up + down) * flex.scaleY
            val cx = lensX + flex.drift
            val cy = tabMiddle + (down - up) * 0.5
            return RectD(cx - w * 0.5, cy - h * 0.5, cx + w * 0.5, cy + h * 0.5)
        }
}

/**
 * Exact port of liquidum `liquidum-minimize.dart` (`GlassTabBarMinimize`):
 * UIKit iOS 26.5 measured springs and staggered delays.
 */
private class LiquidumTabBarMinimize {
    val size = LiquidumGlassSpring(response = 0.591, dampingRatio = 0.861)
    val center = LiquidumGlassSpring(response = 0.393, dampingRatio = 0.862)
    val platterWidth = LiquidumGlassSpring(response = 0.353, dampingRatio = 0.772)
    val platterHeight = LiquidumGlassSpring(response = 0.44, dampingRatio = 0.78)
    val platterCenter = LiquidumGlassSpring(response = 0.311, dampingRatio = 0.828)
    val fade = LiquidumGlassSpring(response = 0.255, dampingRatio = 0.86)
    val accessorySpan = LiquidumGlassSpring(response = 0.36, dampingRatio = 0.72)
    val accessoryDrop = LiquidumGlassSpring(response = 0.42, dampingRatio = 0.76)
    val searchOpen = LiquidumGlassSpring(response = 0.3, dampingRatio = 0.78)
    val searchFade = LiquidumGlassSpring(response = 0.255, dampingRatio = 0.86)
    val focus = LiquidumGlassSpring(response = 0.3, dampingRatio = 0.8)
    val searchPress = LiquidumGlassSpring(response = 0.3, dampingRatio = 0.8, initialValue = 1.0)

    private var _minimized = false
    private var _searching = false
    private var _focused = false
    private var _now: Double? = null

    private class PendingTarget(val at: Double, val spring: LiquidumGlassSpring, val to: Double)
    private val pending = ArrayList<PendingTarget>()

    val minimized: Boolean get() = _minimized
    val searching: Boolean get() = _searching
    val collapsed: Boolean get() = _minimized || _searching

    private val all: List<LiquidumGlassSpring> = listOf(
        size,
        center,
        platterWidth,
        platterHeight,
        platterCenter,
        fade,
        accessorySpan,
        accessoryDrop,
        searchOpen,
        searchFade,
        focus,
        searchPress,
    )

    val isSettled: Boolean
        get() = pending.isEmpty() && all.all { it.isSettled }

    private fun later(at: Double, spring: LiquidumGlassSpring, to: Double) {
        pending.removeAll { it.spring === spring }
        pending.add(PendingTarget(at, spring, to))
    }

    private fun now0(spring: LiquidumGlassSpring, to: Double) {
        pending.removeAll { it.spring === spring }
        spring.target = to
    }

    private fun collapse(to: Boolean, now: Double, delayed: Boolean = true) {
        val v = if (to) 1.0 else 0.0
        now0(size, v)
        now0(center, v)
        val delay = if (to && delayed) 0.09 else 0.0
        val delayedSprings = listOf(platterWidth, platterHeight, platterCenter, fade)
        for (s in delayedSprings) {
            if (delay > 0.0) {
                later(now + delay, s, v)
            } else {
                now0(s, v)
            }
        }
    }

    private fun restart(now: Double) {
        if (isSettled) {
            _now = now
        }
    }

    fun set(minimized: Boolean, now: Double, animate: Boolean = true) {
        if (minimized == _minimized) return
        restart(now)
        val wasCollapsed = collapsed
        _minimized = minimized
        val to = if (minimized) 1.0 else 0.0
        if (!animate) {
            pending.clear()
            val cv = if (collapsed) 1.0 else 0.0
            size.snap(cv)
            center.snap(cv)
            platterWidth.snap(cv)
            platterHeight.snap(cv)
            platterCenter.snap(cv)
            fade.snap(cv)
            accessorySpan.snap(to)
            accessoryDrop.snap(to)
            return
        }
        if (collapsed != wasCollapsed) {
            collapse(collapsed, now)
        }
        if (minimized) {
            accessorySpan.configure(0.36, 0.72)
            accessoryDrop.configure(0.42, 0.76)
            later(now + 0.10, accessorySpan, to)
            later(now + 0.15, accessoryDrop, to)
        } else {
            accessorySpan.configure(0.36, 0.72)
            accessoryDrop.configure(0.30, 0.72)
            now0(accessoryDrop, to)
            later(now + 0.067, accessorySpan, to)
        }
        if (_now == null) _now = now
    }

    fun pressSearch(down: Boolean, now: Double, expandedScale: Double = 79.0 / 62.0) {
        restart(now)
        searchPress.target = if (down) expandedScale else 1.0
        if (_now == null) _now = now
    }

    fun tick(now: Double): Boolean {
        val from = _now ?: now
        _now = now
        var t = from
        if (pending.size > 1) {
            pending.sortBy { it.at }
        }
        while (pending.isNotEmpty() && pending.first().at <= now) {
            val item = pending.removeAt(0)
            step(max(item.at - t, 0.0))
            t = max(t, item.at)
            item.spring.target = item.to
        }
        step(max(now - t, 0.0))
        return !isSettled
    }

    private fun step(dt: Double) {
        val clamped = min(dt, 0.1)
        for (s in all) {
            s.step(clamped)
        }
    }
}

/**
 * Exact port of liquidum `liquidum-appearance.dart` (`GlassAppearance`).
 */
private class LiquidumAppearance(initialDark: Boolean = false) {
    companion object {
        private const val TO_DARK = 0.210
        private const val TO_LIGHT = 0.492
        private const val TO_DARK_IN_DARK_MODE = 0.584
        private const val TO_LIGHT_IN_DARK_MODE = 0.867
        private const val LATENCY = 0.05
        private const val GLASS_LAG = 1.0 / 60.0

        private val LARGE_LIGHT = doubleArrayOf(0.5, 1.03, 0.4, 1.0, 0.12)
        private val LARGE_DARK = doubleArrayOf(0.2, 0.6, 0.4, 0.0, 0.0)

        private val PLATTER_RIM_LIGHT = doubleArrayOf(1.5, 0.1, 0.9)
        private val PLATTER_RIM_DARK = doubleArrayOf(3.0, 1.35, 0.15)
        private val LENS_RIM_LIGHT = doubleArrayOf(1.5, 0.4374, 1.125)
        private val LENS_RIM_DARK = doubleArrayOf(1.5, 0.5, 0.75)

        private val PILL_LIGHT = doubleArrayOf(1.2, 1.1294, -0.2)
        private val PILL_DARK = doubleArrayOf(1.116, 0.958, 0.135)

        private val SYMBOL_LIGHT = doubleArrayOf(0.1, 0.0)
        private val SYMBOL_DARK = doubleArrayOf(0.05, 0.95)

        private fun black(l: Double): Double = (1.032 * l - 0.15).coerceIn(0.1, 0.85)
        private fun white(l: Double, dark: Boolean): Double =
            (1.032 * l - 0.15 + 0.6).coerceIn(0.0, if (dark) 0.9 else 1.03)
        private fun fillAlpha(l: Double, dark: Boolean): Double = if (dark) {
            (0.25 + 0.367 * l).coerceIn(0.25, 0.5)
        } else {
            (0.75 - 0.517 * l).coerceIn(0.25, 0.6)
        }
    }

    private var _systemDark: Boolean = initialDark
    private var _dark: Boolean = initialDark
    private var _luma: Double = if (initialDark) 0.14 else 0.88
    private var _height: Double = 62.0
    private var _fixed: Boolean = false
    private var _adaptive: Boolean = true
    private var _contrast: Boolean = false
    private var _reduceTransparency: Boolean = false
    private var _sampled: Boolean = false
    private var _now: Double? = null
    private var _aimAt: Double? = null

    private data class PendingSample(val at: Double?, val luma: Double)
    private val pending = ArrayList<PendingSample>()

    private val glassValues = Array(11) {
        LiquidumGlassSpring(response = 0.5, dampingRatio = 1.0, tolerance = 1e-4)
    }
    private val pillValues = Array(3) {
        LiquidumGlassSpring(response = 0.24, dampingRatio = 1.0, tolerance = 1e-4)
    }

    init {
        snapAll()
    }

    val isDark: Boolean get() = _dark
    val isLarge: Boolean get() = _height > 64.0
    private val fixedFace: Boolean get() = _fixed || isLarge
    private val filled: Boolean get() = (_contrast || _reduceTransparency) && !_dark
    val luma: Double get() = _luma
    private val stepped: Double get() = ((_luma * 32.0).roundToInt()) / 32.0

    val faceBlack: Double get() = glassValues[0].value
    val faceWhite: Double get() = glassValues[1].value
    val faceFillAlpha: Double get() = glassValues[2].value
    val faceFillGray: Double get() = glassValues[3].value
    val shadowStrength: Double get() = glassValues[4].value

    val platterRimGain: Double get() = glassValues[5].value
    val platterRimWeight: Double get() = glassValues[6].value
    val platterRimLift: Double get() = glassValues[7].value

    val lensRimGain: Double get() = glassValues[8].value
    val lensRimWeight: Double get() = glassValues[9].value
    val lensRimLift: Double get() = glassValues[10].value

    val pillGain: Double get() = pillValues[0].value
    val pillWeight: Double get() = pillValues[1].value
    val pillLift: Double get() = pillValues[2].value

    val symbolLumaWeight: Double get() = if (_dark) SYMBOL_DARK[0] else SYMBOL_LIGHT[0]
    val symbolLift: Double get() = if (_dark) SYMBOL_DARK[1] else SYMBOL_LIGHT[1]

    fun setHeight(h: Double) {
        if (h == _height) return
        val wasLarge = isLarge
        _height = h
        if (isLarge != wasLarge) decide()
        snapAll()
    }

    fun setSystemDark(dark: Boolean) {
        if (dark == _systemDark) return
        _systemDark = dark
        if (!_sampled) {
            _dark = dark
            _luma = if (dark) 0.14 else 0.88
            snapAll()
        } else {
            decide()
            aim()
        }
    }

    fun setReduceTransparency(value: Boolean) {
        if (value == _reduceTransparency) return
        _reduceTransparency = value
        snapAll()
    }

    fun sample(newLuma: Double, snap: Boolean = true) {
        val clamped = newLuma.coerceIn(0.0, 1.0)
        if (!_sampled && snap) {
            _sampled = true
            _luma = clamped
            decide()
            snapAll()
            return
        }
        _sampled = true
        pending.add(PendingSample(null, clamped))
    }

    private fun decide() {
        if (!_adaptive || fixedFace) {
            _dark = _systemDark
            return
        }
        val toDark = if (_systemDark) TO_DARK_IN_DARK_MODE else TO_DARK
        val toLight = if (_systemDark) TO_LIGHT_IN_DARK_MODE else TO_LIGHT
        if (_dark && _luma > toLight) {
            _dark = false
        } else if (!_dark && _luma < toDark) {
            _dark = true
        }
    }

    private fun shadowOpacity(dark: Boolean): Double {
        val t = (_height - 48.0).coerceIn(0.0, 112.0) / 2240.0
        return if (dark) 0.4 - 3.0 * t else 0.5 - 5.0 * t
    }

    private val shadowVibrancy: Double get() = ((_height - 64.0) / 96.0).coerceIn(0.0, 1.0)

    private fun shadow(l: Double, dark: Boolean): Double {
        if (dark) return shadowOpacity(true) * 0.093
        val fill = if (l > 0.935) 0.05 else 0.3 - 0.224 * (l - 0.385).coerceIn(0.0, 1.0)
        return shadowOpacity(false) * (0.093 + 0.966 * fill)
    }

    private fun glassTargets(): DoubleArray {
        val pRim = if (_dark) PLATTER_RIM_DARK else PLATTER_RIM_LIGHT
        val lRim = if (_dark) LENS_RIM_DARK else LENS_RIM_LIGHT
        if (fixedFace) {
            val v = if (_dark) LARGE_DARK else LARGE_LIGHT
            return doubleArrayOf(
                v[0],
                v[1],
                v[2],
                v[3],
                shadowOpacity(_dark) * (0.093 + 0.966 * v[4] + 0.15 * shadowVibrancy),
                pRim[0],
                pRim[1],
                pRim[2],
                lRim[0],
                lRim[1],
                lRim[2],
            )
        }
        val s = stepped
        val b = if (_reduceTransparency && !_dark) 0.9 else black(s)
        val w = if (_reduceTransparency && !_dark) 0.9 else white(s, _dark)
        val fa = if (filled) 1.0 - 0.2 * (1.0 - fillAlpha(s, _dark)) else fillAlpha(s, _dark)
        val fg = if (_dark) 0.0 else 1.0
        val sh = if (filled) shadowOpacity(false) * (0.093 + 0.966 * 0.12) else shadow(s, _dark)
        return doubleArrayOf(b, w, fa, fg, sh, pRim[0], pRim[1], pRim[2], lRim[0], lRim[1], lRim[2])
    }

    private fun aim() {
        val g = glassTargets()
        for (i in g.indices) glassValues[i].target = g[i]
        val p = if (_dark) PILL_DARK else PILL_LIGHT
        for (i in p.indices) pillValues[i].target = p[i]
    }

    private fun snapAll() {
        val g = glassTargets()
        for (i in g.indices) glassValues[i].snap(g[i])
        val p = if (_dark) PILL_DARK else PILL_LIGHT
        for (i in p.indices) pillValues[i].snap(p[i])
    }

    fun tick(now: Double): Boolean {
        val dt = _now?.let { (now - it).coerceIn(0.0, 0.1) } ?: 0.0
        _now = now
        for (i in pending.indices) {
            if (pending[i].at == null) {
                pending[i] = PendingSample(now + LATENCY, pending[i].luma)
            }
        }
        while (pending.isNotEmpty() && (pending.first().at ?: Double.MAX_VALUE) <= now) {
            _luma = pending.removeAt(0).luma
            decide()
            _aimAt = now + GLASS_LAG
        }
        val aimAt = _aimAt
        if (aimAt != null && now >= aimAt) {
            _aimAt = null
            aim()
        }
        var moving = pending.isNotEmpty() || _aimAt != null
        for (s in glassValues) {
            s.step(dt)
            moving = moving || !s.isSettled
        }
        for (s in pillValues) {
            s.step(dt)
            moving = moving || !s.isSettled
        }
        return moving
    }

    fun evaluatePillLuma(backdropLuma: Double = _luma): Float =
        (pillWeight * backdropLuma + pillLift).coerceIn(0.0, 1.0).toFloat()

    fun evaluateLensRimLuma(backdropLuma: Double = _luma): Float =
        (lensRimWeight * backdropLuma + lensRimLift).coerceIn(0.0, 1.0).toFloat()

    fun evaluatePlatterRimLuma(backdropLuma: Double = _luma): Float =
        (platterRimWeight * backdropLuma + platterRimLift).coerceIn(0.0, 1.0).toFloat()

    fun evaluateSymbolLuma(backdropLuma: Double = _luma): Float =
        (symbolLumaWeight * backdropLuma + symbolLift).coerceIn(0.0, 1.0).toFloat()
}

/**
 * Liquidum active red tint mapped over glass luma (`dark + (bright - dark) * L`).
 * Note: `tint_table.dart` was not attached in the source bundle; chromatic endpoints follow
 * liquidum's light/dark rule cleanly.
 */
private class LiquidumGlassTint(
    val darkR: Float,
    val darkG: Float,
    val darkB: Float,
    val brightR: Float,
    val brightG: Float,
    val brightB: Float,
    val alpha: Float,
) {
    fun evaluate(luma: Float): Color {
        val l = luma.coerceIn(0f, 1f)
        return Color(
            red = (darkR + (brightR - darkR) * l).coerceIn(0f, 1f),
            green = (darkG + (brightG - darkG) * l).coerceIn(0f, 1f),
            blue = (darkB + (brightB - darkB) * l).coerceIn(0f, 1f),
            alpha = alpha.coerceIn(0f, 1f),
        )
    }

    val brightColor: Color
        get() = Color(
            red = brightR.coerceIn(0f, 1f),
            green = brightG.coerceIn(0f, 1f),
            blue = brightB.coerceIn(0f, 1f),
            alpha = alpha.coerceIn(0f, 1f),
        )

    companion object {
        private val SYSTEM_RED_LIGHT = Color(0xFFFF3B30)
        private val SYSTEM_RED_DARK = Color(0xFFFF453A)

        fun fromColor(color: Color?, darkAppearance: Boolean): LiquidumGlassTint {
            if (color == null || color.alpha == 0f) {
                return LiquidumGlassTint(0f, 0f, 0f, 0f, 0f, 0f, 0f)
            }
            val r = color.red
            val g = color.green
            val b = color.blue
            return if (darkAppearance) {
                LiquidumGlassTint(
                    darkR = (r * 0.72f).coerceIn(0f, 1f),
                    darkG = (g * 0.42f).coerceIn(0f, 1f),
                    darkB = (b * 0.40f).coerceIn(0f, 1f),
                    brightR = (r + (1f - r) * 0.25f).coerceIn(0f, 1f),
                    brightG = (g + (1f - g) * 0.18f).coerceIn(0f, 1f),
                    brightB = (b + (1f - b) * 0.18f).coerceIn(0f, 1f),
                    alpha = color.alpha,
                )
            } else {
                LiquidumGlassTint(
                    darkR = (r * 0.86f).coerceIn(0f, 1f),
                    darkG = (g * 0.30f).coerceIn(0f, 1f),
                    darkB = (b * 0.26f).coerceIn(0f, 1f),
                    brightR = r,
                    brightG = g,
                    brightB = b,
                    alpha = color.alpha,
                )
            }
        }

        fun red(darkAppearance: Boolean): LiquidumGlassTint =
            fromColor(if (darkAppearance) SYSTEM_RED_DARK else SYSTEM_RED_LIGHT, darkAppearance)
    }
}

/**
 * Scroll-compact driver feeding liquidum's `GlassTabBarMinimize` staggered spring choreography:
 * - Active scroll distance: 64.dp, minimum scrollable range: 96.dp (1.5x).
 * - Scrolling down compacts mini capsule & tab bar slightly in place; scrolling up restores.
 * - Tab bar always remains present with all 4 tabs and zero overlap with the mini capsule.
 */
@Stable
class DockScrollCompactState internal constructor(initialCompact: Boolean) {
    var compactTarget by mutableStateOf(initialCompact)
        private set

    internal var compactAnimation: State<Float> = mutableFloatStateOf(if (initialCompact) 1f else 0f)
    val compactProgress: State<Float> = object : State<Float> {
        override val value: Float get() = compactAnimation.value
    }

    internal var scrollHintAnimation: State<Float> = mutableFloatStateOf(0f)
    val scrollHintProgress: State<Float> = object : State<Float> {
        override val value: Float get() = scrollHintAnimation.value
    }

    internal var progress by mutableFloatStateOf(if (initialCompact) 1f else 0f)
        private set
    internal var isTracking by mutableStateOf(false)
        private set

    private var phase = PHASE_INACTIVE
    private var initialProgress = progress
    private var userSession = false
    private var decelerating = false
    private var crossesStart = false
    private var reverseDistancePx = 0f
    private var enabled = true
    private var activeDistancePx = 64f
    private var minimumRangePx = 96f
    private var viewportProvider: () -> DockViewportMetrics? = { null }

    private fun isEffectivelyEnabled(): Boolean = enabled && viewportProvider() != null

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!isEffectivelyEnabled() || available.y == 0f) return Offset.Zero
            val vp = viewportProvider()
            if (source == NestedScrollSource.UserInput && !isTracking) {
                beginDrag()
                if (available.y < 0f && (vp?.atEnd == true) && (vp.atStart.not() || compactTarget)) {
                    setEndpoint(compact = !compactTarget)
                    phase = PHASE_INACTIVE
                    return Offset.Zero
                }
            }
            if (!accepts(source)) return Offset.Zero
            val startDistance = vp?.distanceToStartPx ?: Float.POSITIVE_INFINITY
            crossesStart = available.y > 0f && startDistance.isFinite() && available.y > startDistance
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (!isEffectivelyEnabled() || !accepts(source)) return Offset.Zero
            val vp = viewportProvider()
            if ((crossesStart || available.y > 0f) && (vp?.atStart == true) && compactTarget) {
                setEndpoint(compact = false)
                phase = PHASE_INACTIVE
            } else if (phase == PHASE_AWAITING && progress != 0f && (vp?.atEnd == true) && available.y < 0f) {
                setEndpoint(compact = false)
                phase = PHASE_INACTIVE
            } else {
                advance(-consumed.y)
            }
            crossesStart = false
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (userSession) {
                isTracking = false
                decelerating = available.y != 0f
                if (!decelerating) finishGesture()
            }
            return Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            finishGesture()
            return Velocity.Zero
        }
    }

    fun expand() {
        setEndpoint(compact = false)
        phase = PHASE_INACTIVE
    }

    fun setCompact(compact: Boolean) {
        setEndpoint(compact)
        phase = PHASE_INACTIVE
    }

    fun onDirectScroll(deltaY: Float, atStart: Boolean = false) {
        if (!enabled || deltaY == 0f) return
        if (atStart && compactTarget && deltaY < 0f) {
            setEndpoint(compact = false)
            phase = PHASE_INACTIVE
            return
        }
        if (compactTarget) {
            if (deltaY < 0f) {
                reverseDistancePx = (reverseDistancePx - deltaY).coerceAtLeast(0f)
                if (reverseDistancePx >= activeDistancePx * 0.5f) {
                    setEndpoint(compact = false)
                    phase = PHASE_INACTIVE
                }
            } else {
                reverseDistancePx = 0f
            }
        } else if (deltaY > 0f) {
            progress = (progress + deltaY / activeDistancePx).coerceIn(0.01f, 1f)
            if (progress >= 1f) {
                setEndpoint(compact = true)
                phase = PHASE_INACTIVE
            }
        } else if (deltaY < 0f && progress > 0f) {
            progress = (progress + deltaY / activeDistancePx).coerceIn(0f, 1f)
        }
    }

    internal fun bind(
        enabled: Boolean,
        activeDistancePx: Float,
        viewportProvider: () -> DockViewportMetrics?,
    ) {
        this.viewportProvider = viewportProvider
        this.enabled = enabled
        this.activeDistancePx = activeDistancePx
        this.minimumRangePx = activeDistancePx * 1.5f
        if (!isEffectivelyEnabled()) finishGesture()
    }

    internal fun updateEnabled(enabled: Boolean, hasViewport: Boolean) {
        this.enabled = enabled
        if (!enabled || !hasViewport) finishGesture()
    }

    internal fun onViewportIdle() {
        finishGesture()
    }

    internal fun finishGesture() {
        if (!userSession) return
        userSession = false
        isTracking = false
        decelerating = false
        phase = PHASE_INACTIVE
        crossesStart = false
        setEndpoint(floor(progress) == 1f)
    }

    private fun accepts(source: NestedScrollSource): Boolean =
        userSession && (source == NestedScrollSource.UserInput || decelerating)

    private fun beginDrag() {
        userSession = true
        isTracking = true
        decelerating = false
        phase = PHASE_AWAITING
        initialProgress = progress
        crossesStart = false
        reverseDistancePx = 0f
    }

    private fun setEndpoint(compact: Boolean) {
        progress = if (compact) 1f else 0f
        compactTarget = compact
        reverseDistancePx = 0f
    }

    private fun advance(signedDelta: Float) {
        if (signedDelta == 0f) return
        val vp = viewportProvider()
        if (phase == PHASE_AWAITING && signedDelta > 0f && (vp?.atEnd == true) && progress != 0f) {
            setEndpoint(compact = false)
            phase = PHASE_INACTIVE
            return
        }
        if (compactTarget) {
            if (signedDelta < 0f) {
                reverseDistancePx = (reverseDistancePx - signedDelta).coerceAtLeast(0f)
                if (reverseDistancePx >= activeDistancePx * 0.5f) {
                    setEndpoint(compact = false)
                    phase = PHASE_INACTIVE
                }
            } else {
                reverseDistancePx = 0f
            }
            return
        }
        if (phase == PHASE_INACTIVE) return
        if (phase == PHASE_AWAITING) {
            val range = vp?.rangePx ?: 0f
            if (signedDelta < 0f || !range.isFinite() || range < minimumRangePx) return
            phase = PHASE_ACTIVE
            initialProgress = progress
        }
        if ((vp?.atStart == true) && signedDelta < 0f && initialProgress != 0f) {
            setEndpoint(compact = false)
            phase = PHASE_INACTIVE
        } else if (progress != 1f) {
            progress = (progress + signedDelta / activeDistancePx).coerceIn(0.01f, 1f)
            if (progress == 1f) {
                setEndpoint(compact = true)
                phase = PHASE_INACTIVE
            }
        }
    }

    companion object {
        private const val PHASE_INACTIVE = 0
        private const val PHASE_AWAITING = 1
        private const val PHASE_ACTIVE = 2
        val Saver: Saver<DockScrollCompactState, Boolean> = Saver(
            save = { it.compactTarget },
            restore = { DockScrollCompactState(it) },
        )
    }
}

/**
 * Shared scroll compact holder so routes can bind scroll state to [FloatingGlassDock]
 * even if the dock composable does not receive an explicit state parameter.
 */
object DockScrollBridge {
    var activeState: DockScrollCompactState? by mutableStateOf(null)
}

@Composable
fun rememberDockScrollCompactState(
    viewportProvider: () -> DockViewportMetrics?,
    enabled: Boolean = true,
): DockScrollCompactState {
    val state = rememberSaveable(saver = DockScrollCompactState.Saver) {
        DockScrollCompactState(initialCompact = false)
    }
    val activeDistancePx = with(LocalDensity.current) { 64.dp.toPx() }
    SideEffect { state.bind(enabled, activeDistancePx, viewportProvider) }
    DisposableEffect(state) {
        DockScrollBridge.activeState = state
        onDispose {
            if (DockScrollBridge.activeState === state) DockScrollBridge.activeState = null
        }
    }
    LaunchedEffect(state, viewportProvider, enabled) {
        snapshotFlow { viewportProvider() }.collectLatest { viewport ->
            state.updateEnabled(enabled, viewport != null)
            state.finishGesture()
            if (viewport != null) {
                snapshotFlow { viewport.isScrolling }.collect { scrolling ->
                    if (!scrolling) state.onViewportIdle()
                }
            }
        }
    }
    state.compactAnimation = animateFloatAsState(
        targetValue = if (state.compactTarget) 1f else 0f,
        animationSpec = liquidumSpringSpec(response = 0.36, dampingRatio = 0.72),
        label = "DockCompactProgress",
    )
    val scrollHint = remember(state) { Animatable(0f) }
    LaunchedEffect(scrollHint) {
        snapshotFlow {
            val progress = state.progress
            if (progress > 0f && progress < 1f) progress else 0f
        }.collect { target ->
            val spec = when {
                target == 0f -> liquidumSpringSpec(response = 0.311, dampingRatio = 0.828)
                state.isTracking -> liquidumSpringSpec(response = 0.255, dampingRatio = 0.86)
                else -> liquidumSpringSpec(response = 0.44, dampingRatio = 0.78)
            }
            launch { scrollHint.animateTo(target, spec) }
        }
    }
    state.scrollHintAnimation = scrollHint.asState()
    return state
}

/** Exact UIKit/liquidum spring converter: stiffness = (2*pi/response)^2. */
private fun liquidumSpringSpec(
    response: Double,
    dampingRatio: Double,
    visibilityThreshold: Float = 0.0001f,
) = spring<Float>(
    dampingRatio = dampingRatio.toFloat(),
    stiffness = ((2.0 * PI / response) * (2.0 * PI / response)).toFloat(),
    visibilityThreshold = visibilityThreshold,
)

// Exact iOS 26.5 / liquidum / MeiloX dock proportions (normal unstretched capsules, guaranteed gaps).
private const val DOCK_HORIZONTAL_MARGIN_DP = 16f
private const val TAB_BAR_HEIGHT_DP = 62f
private const val COMPACT_TAB_BAR_HEIGHT_DP = 56f
private const val DOCK_CIRCLE_GAP_DP = 10f
private const val MINI_CAPSULE_HEIGHT_DP = 58f
private const val COMPACT_MINI_HEIGHT_DP = 46f
private const val COMPACT_MINI_WIDTH_RATIO = 0.76f
private const val MINI_TO_TAB_GAP_DP = 10f
private const val COMPACT_MINI_TO_TAB_GAP_DP = 8f
private const val TAB_BAR_INSET_DP = 4f
// Liquidum searchPress: 62pt -> 79pt within 0.16s of tap.
private const val LIQUIDUM_SEARCH_PRESS_SCALE = 79.0 / 62.0

// Exact 4 tabs: HOME, SONGS, Playlists, Favorites.
private val VISIBLE_DOCK_TABS: List<GlassTab> = listOf(
    GlassTab.HOME,
    GlassTab.SONGS,
    GlassTab.PLAYLISTS,
    GlassTab.FAVORITES,
)

/** Crisp SF-Symbols-style 8-tooth outlined settings gear icon. */
private val SettingsGearIcon: ImageVector by lazy {
    val cx = 12f
    val cy = 12f
    val teeth = 8
    val sector = (2.0 * PI / teeth)
    val rInner = 6.95f
    val rOuter = 9.45f
    val rHole = 3.15f
    val k = rHole * 0.55228475f

    ImageVector.Builder(
        name = "SettingsGear",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            for (i in 0 until teeth) {
                val a0 = i * sector - PI / 2.0
                val aRiseBase = a0 - sector * 0.27
                val aRiseTip = a0 - sector * 0.145
                val aFallTip = a0 + sector * 0.145
                val aFallBase = a0 + sector * 0.27

                val x1 = (cx + cos(aRiseBase) * rInner).toFloat()
                val y1 = (cy + sin(aRiseBase) * rInner).toFloat()
                val x2 = (cx + cos(aRiseTip) * rOuter).toFloat()
                val y2 = (cy + sin(aRiseTip) * rOuter).toFloat()
                val x3 = (cx + cos(aFallTip) * rOuter).toFloat()
                val y3 = (cy + sin(aFallTip) * rOuter).toFloat()
                val x4 = (cx + cos(aFallBase) * rInner).toFloat()
                val y4 = (cy + sin(aFallBase) * rInner).toFloat()

                if (i == 0) moveTo(x1, y1) else lineTo(x1, y1)
                lineTo(x2, y2)
                lineTo(x3, y3)
                lineTo(x4, y4)
            }
            close()
        }
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(cx, cy - rHole)
            curveTo(cx + k, cy - rHole, cx + rHole, cy - k, cx + rHole, cy)
            curveTo(cx + rHole, cy + k, cx + k, cy + rHole, cx, cy + rHole)
            curveTo(cx - k, cy + rHole, cx - rHole, cy + k, cx - rHole, cy)
            curveTo(cx - rHole, cy - k, cx - k, cy - rHole, cx, cy - rHole)
            close()
        }
    }.build()
}

data class MiniPlayerDisplayState(
    val song: Song?,
    val playbackState: PlaybackUiState,
    val resolvedCoverIndex: Int? = song?.coverIndex,
    val coverSource: CoverLoader.CoverSource = song?.let {
        CoverLoader.CoverSource(
            coverIndex = resolvedCoverIndex,
            artUri = it.albumArtUri,
            fallbackContentUri = it.contentUri,
        )
    } ?: CoverLoader.CoverSource(),
    val resolvedTitle: String = song?.title.orEmpty(),
    val resolvedArtist: String = song?.artist.orEmpty(),
    val haloPhase: Float = 0f,
    val haloBrightness: Float = 1.3f,
    val haloBassLift: Float = 0f,
) {
    val isPlaying: Boolean get() = playbackState == PlaybackUiState.PLAYING
    val hasLoadedTrack: Boolean get() = song != null
}

private data class TabContentRenderSnapshot(
    val tabs: List<GlassTab>,
    val tabCentersDp: List<Float>,
    val selectedIndex: Int,
    val showLabels: Boolean,
    val barWidthDp: Float,
    val barHeightDp: Float,
    val pillLeftDp: Float,
    val pillRightDp: Float,
    val pillTopDp: Float,
    val pillHeightDp: Float,
    val restingWeight: Float,
    val motionStretch: Float,
    val isDark: Boolean,
    val backdropLuma: Float,
    val pillMatrixLuma: Float,
    val lensRimLuma: Float,
    val fontFamily: FontFamily,
    val activeFractions: List<Float>,
)

private class TabBarHostViews(
    val rootGlass: BatterySafeLiquidGlassView,
    val contentView: ComposeView,
    val dropletGlass: BatterySafeLiquidGlassView,
)

/**
 * Floating 4-tab capsule (HOME, SONGS, Playlists, Favorites) + separate Settings gear glass circle
 * + dynamic Mini-Player capsule stacked cleanly in a non-overlapping Column.
 * Powered by QWEA0 `REGULAR`/`CLEAR` glass and press halos, driven directly by exact liquidum
 * physics, minimize choreography, appearance matrices, and red active tint.
 */
@Composable
fun FloatingGlassDock(
    selectedTab: GlassTab,
    onTabSelected: (GlassTab) -> Unit,
    showTabLabels: Boolean,
    miniPlayer: MiniPlayerDisplayState,
    progressProvider: () -> Float,
    onTogglePlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onBottomInsetDpChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onMenuClick: (() -> Unit)? = null,
    compactState: DockScrollCompactState? = null,
) {
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val density = LocalDensity.current
    val appFont = LocalAppFontFamily.current
    val pxPerDp = density.density

    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val currentOnOpenNowPlaying by rememberUpdatedState(onOpenNowPlaying)
    val currentOnMenuClick by rememberUpdatedState(onMenuClick)
    val tabs = remember { VISIBLE_DOCK_TABS }

    val reduceMotion = themeEnv?.reduceMotion ?: false
    val reduceTransparency = themeEnv?.reduceTransparency ?: false
    val currentReduceMotion by rememberUpdatedState(reduceMotion)
    val haloScope = rememberCoroutineScope()

    val miniHaloProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val miniHaloRenderer = remember { CapsulePressHaloRenderer() }
    var miniHaloDownPos by remember { mutableStateOf(Offset.Zero) }
    var miniHaloPos by remember { mutableStateOf(Offset.Zero) }
    var miniHaloDragDist by remember { mutableFloatStateOf(0f) }

    val tabHaloProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val tabHaloRenderer = remember { CapsulePressHaloRenderer() }
    var tabHaloDownPos by remember { mutableStateOf(Offset.Zero) }
    var tabHaloPos by remember { mutableStateOf(Offset.Zero) }
    var tabHaloDragDist by remember { mutableFloatStateOf(0f) }

    val menuHaloProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val menuHaloRenderer = remember { CapsulePressHaloRenderer() }
    var menuHaloDownPos by remember { mutableStateOf(Offset.Zero) }
    var menuHaloPos by remember { mutableStateOf(Offset.Zero) }
    var menuHaloDragDist by remember { mutableFloatStateOf(0f) }

    val fallbackAppearance = remember { GlassAppearance(initialDark = false) }
    val snap = themeEnv?.appearanceSnapshot ?: fallbackAppearance.snapshot()
    val tokens = themeEnv?.tokens ?: AppColorPalettes.tokensFor(snap.isDark)

    val initialTabIndex = tabs.indexOf(selectedTab).takeIf { it >= 0 } ?: 0

    // Exact liquidum controllers.
    val tabPhysics = remember { LiquidumTabBarPhysics(count = tabs.size, selectedIndex = initialTabIndex) }
    val liquidumMinimize = remember { LiquidumTabBarMinimize() }
    val liquidumAppearance = remember { LiquidumAppearance(initialDark = snap.isDark) }

    val miniPhysics = remember {
        MiniPlayerVisibilityPhysics(
            initialVisible = MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(
                miniPlayer.hasLoadedTrack,
                miniPlayer.playbackState,
            ),
        )
    }
    val miniPressPhysics = remember { GlassPressPhysics(360.0, MINI_CAPSULE_HEIGHT_DP.toDouble()) }
    val menuPressPhysics = remember {
        GlassPressPhysics(TAB_BAR_HEIGHT_DP.toDouble(), TAB_BAR_HEIGHT_DP.toDouble())
    }

    tabPhysics.reduceMotion = reduceMotion
    miniPhysics.reduceMotion = reduceMotion
    miniPressPhysics.reduceMotion = reduceMotion
    menuPressPhysics.reduceMotion = reduceMotion

    val effectiveCompactState = compactState ?: DockScrollBridge.activeState
    val wantCompact = effectiveCompactState?.compactTarget == true
    val rawScrollHint = effectiveCompactState?.scrollHintProgress?.value ?: 0f

    var runningTicker by remember { mutableStateOf(false) }
    var animTick by remember { mutableIntStateOf(0) }
    var clockSec by remember { mutableStateOf(0.0) }

    var tabBarWidthPx by remember { mutableIntStateOf(0) }
    var tabBarHeightPx by remember { mutableIntStateOf(0) }
    var miniWidthPx by remember { mutableIntStateOf(0) }
    var miniHeightPx by remember { mutableIntStateOf(0) }
    var menuSizePx by remember { mutableIntStateOf(0) }

    var lastDropletW by remember { mutableIntStateOf(-1) }
    var lastDropletH by remember { mutableIntStateOf(-1) }

    LaunchedEffect(wantCompact, reduceMotion) {
        if (liquidumMinimize.minimized != wantCompact) {
            liquidumMinimize.set(wantCompact, clockSec, animate = !reduceMotion)
            if (!reduceMotion) runningTicker = true
            animTick++
        }
    }

    LaunchedEffect(snap.isDark, reduceTransparency) {
        liquidumAppearance.setSystemDark(snap.isDark)
        liquidumAppearance.setReduceTransparency(reduceTransparency)
        liquidumAppearance.sample(if (snap.isDark) 0.14 else 0.88, snap = reduceMotion)
        if (!reduceMotion) runningTicker = true
        animTick++
    }

    var lastRetainedSong by remember { mutableStateOf(miniPlayer.song) }
    if (miniPlayer.song != null) {
        lastRetainedSong = miniPlayer.song
    }

    val targetIdx = tabs.indexOf(selectedTab).takeIf { it >= 0 }
    if (targetIdx != null && tabPhysics.selectedIndex != targetIdx && !tabPhysics.isPressed) {
        tabPhysics.select(targetIdx)
        runningTicker = true
    }

    val activeVisualTabIdx = tabPhysics.selectedIndex.coerceIn(0, tabs.lastIndex)

    // Crossfade active red icon/label using exact liquidum fade spring (0.255, 0.86).
    val activeTabFractions = tabs.indices.map { idx ->
        animateFloatAsState(
            targetValue = if (idx == activeVisualTabIdx) 1f else 0f,
            animationSpec = if (reduceMotion) {
                spring(stiffness = 10_000f)
            } else {
                liquidumSpringSpec(response = 0.255, dampingRatio = 0.86)
            },
            label = "tabActiveFrac_$idx",
        ).value
    }

    val wantMiniVisible = MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(
        miniPlayer.hasLoadedTrack,
        miniPlayer.playbackState,
    )
    if (miniPhysics.targetVisible != wantMiniVisible) {
        miniPhysics.setPlaybackState(
            hasLoadedTrack = miniPlayer.hasLoadedTrack,
            playbackState = miniPlayer.playbackState,
        )
        runningTicker = true
    } else if (!miniPhysics.isSettled) {
        runningTicker = true
    }

    val isMiniMounted = miniPhysics.isMounted && lastRetainedSong != null

    LaunchedEffect(isMiniMounted) {
        if (!isMiniMounted) {
            miniHaloProgress.snapTo(0f)
            miniHaloDragDist = 0f
        }
    }

    val dockBottomPadDp = DesignTokens.BOTTOM_OFFSET_DP

    val spanP = liquidumMinimize.accessorySpan.value.toFloat().coerceIn(0f, 1f)
    val dropP = liquidumMinimize.accessoryDrop.value.toFloat().coerceIn(0f, 1f)
    val platterMinP = liquidumMinimize.platterHeight.value.toFloat().coerceIn(0f, 1f)
    val hintP = if (reduceMotion) 0f else rawScrollHint.coerceIn(0f, 1f)

    // Normal UIKit/MeiloX capsule heights at rest; subtle in-place compacting on scroll down.
    val tabBarCurrentHeightDp = TAB_BAR_HEIGHT_DP +
        (COMPACT_TAB_BAR_HEIGHT_DP - TAB_BAR_HEIGHT_DP) * max(platterMinP, hintP * 0.25f)
    val miniCurrentHeightDp = MINI_CAPSULE_HEIGHT_DP +
        (COMPACT_MINI_HEIGHT_DP - MINI_CAPSULE_HEIGHT_DP) * spanP
    val currentMiniGapDp = MINI_TO_TAB_GAP_DP +
        (COMPACT_MINI_TO_TAB_GAP_DP - MINI_TO_TAB_GAP_DP) * dropP
    val miniWidthFraction = 1f - (1f - COMPACT_MINI_WIDTH_RATIO) * spanP

    liquidumAppearance.setHeight(tabBarCurrentHeightDp.toDouble())
    liquidumAppearance.setSystemDark(snap.isDark)
    liquidumAppearance.setReduceTransparency(reduceTransparency)

    val gearMaxPressScale = ((tabBarCurrentHeightDp + (DOCK_CIRCLE_GAP_DP - 1.5f) * 2f) /
        max(tabBarCurrentHeightDp, 1f)).coerceAtLeast(1f)
    val gearTargetPressScale = min(LIQUIDUM_SEARCH_PRESS_SCALE, gearMaxPressScale.toDouble())

    LaunchedEffect(isMiniMounted, tabBarCurrentHeightDp, miniCurrentHeightDp, currentMiniGapDp, miniPhysics.alpha) {
        val miniContribution = if (isMiniMounted) {
            (currentMiniGapDp + miniCurrentHeightDp) * miniPhysics.alpha.coerceIn(0f, 1f)
        } else {
            0f
        }
        onBottomInsetDpChanged(dockBottomPadDp + tabBarCurrentHeightDp + miniContribution)
    }

    val isMinimizeActive = !liquidumMinimize.isSettled ||
        (spanP > 0.002f && spanP < 0.998f) ||
        (dropP > 0.002f && dropP < 0.998f)

    DisposableEffect(backdrop, runningTicker, isMinimizeActive) {
        val endMotion = if (runningTicker || isMinimizeActive) {
            backdrop?.beginAnimationMotion()
        } else {
            null
        }
        onDispose { endMotion?.invoke() }
    }

    LaunchedEffect(runningTicker) {
        if (!runningTicker) return@LaunchedEffect
        var lastNs = 0L
        while (runningTicker) {
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 1.0 / 60.0 else ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                if (lastNs == 0L) {
                    lastNs = ns
                } else {
                    clockSec += dt
                    lastNs = ns
                }
                val tActive = tabPhysics.tick(clockSec)
                val mActive = miniPhysics.tick(dt)
                val pActive = miniPressPhysics.tick(dt)
                val menuActive = menuPressPhysics.tick(dt)
                val minActive = liquidumMinimize.tick(clockSec)
                val appActive = liquidumAppearance.tick(clockSec)
                animTick++
                if (!tActive && !mActive && !pActive && !menuActive && !minActive && !appActive) {
                    runningTicker = false
                    if (!miniPhysics.isMounted && !miniPhysics.targetVisible) {
                        lastRetainedSong = null
                    }
                }
            }
        }
    }

    var tabHostViews by remember { mutableStateOf<TabBarHostViews?>(null) }
    var miniGlassRef by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }
    var menuGlassRef by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }

    DisposableEffect(backdrop, tabHostViews) {
        val hosts = tabHostViews
        if (backdrop != null && hosts != null) {
            backdrop.registerGlassView(hosts.rootGlass)
            backdrop.registerGlassView(hosts.dropletGlass)
        }
        onDispose {
            if (backdrop != null && hosts != null) {
                backdrop.unregisterGlassView(hosts.rootGlass)
                backdrop.unregisterGlassView(hosts.dropletGlass)
            }
        }
    }

    DisposableEffect(backdrop, miniGlassRef, isMiniMounted) {
        val glass = miniGlassRef
        if (backdrop != null && glass != null && isMiniMounted) {
            backdrop.registerGlassView(glass)
        }
        onDispose {
            if (backdrop != null && glass != null) {
                backdrop.unregisterGlassView(glass)
            }
        }
    }

    DisposableEffect(backdrop, menuGlassRef) {
        val glass = menuGlassRef
        if (backdrop != null && glass != null) {
            backdrop.registerGlassView(glass)
        }
        onDispose {
            if (backdrop != null && glass != null) {
                backdrop.unregisterGlassView(glass)
            }
        }
    }

    val accentColor = Color(tokens.accentArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val dividerTrack = Color(tokens.dividerArgb)

    val tabContentState: MutableState<TabContentRenderSnapshot> = remember {
        mutableStateOf(
            TabContentRenderSnapshot(
                tabs = tabs,
                tabCentersDp = listOf(44f, 112f, 180f, 248f),
                selectedIndex = initialTabIndex,
                showLabels = showTabLabels,
                barWidthDp = 292f,
                barHeightDp = TAB_BAR_HEIGHT_DP,
                pillLeftDp = TAB_BAR_INSET_DP,
                pillRightDp = TAB_BAR_INSET_DP + 72f,
                pillTopDp = TAB_BAR_INSET_DP,
                pillHeightDp = TAB_BAR_HEIGHT_DP - TAB_BAR_INSET_DP * 2f,
                restingWeight = 1f,
                motionStretch = 0f,
                isDark = snap.isDark,
                backdropLuma = liquidumAppearance.luma.toFloat(),
                pillMatrixLuma = liquidumAppearance.evaluatePillLuma(),
                lensRimLuma = liquidumAppearance.evaluateLensRimLuma(),
                fontFamily = appFont,
                activeFractions = tabs.indices.map { if (it == initialTabIndex) 1f else 0f },
            ),
        )
    }

    @Suppress("UNUSED_VARIABLE")
    val tickVal = animTick
    @Suppress("UNUSED_VARIABLE")
    val sceneVer = backdrop?.sceneDrawTick?.intValue ?: 0

    val isDark = snap.isDark
    val isDynamic = (backdrop?.isDynamicActive ?: false) || isMinimizeActive || tabPhysics.isActive
    val isForeground = backdrop?.isForeground ?: true

    val tabBarWidthDp = if (tabBarWidthPx > 0) tabBarWidthPx / pxPerDp else 292f
    val tabBarHeightPxLive = tabBarCurrentHeightDp * pxPerDp
    val tabInsetDp = TAB_BAR_INSET_DP
    tabPhysics.layout(
        widthDp = tabBarWidthDp.toDouble(),
        heightDp = tabBarCurrentHeightDp.toDouble(),
        count = tabs.size,
        padLeftDp = tabInsetDp.toDouble(),
        padTopDp = tabInsetDp.toDouble(),
        padRightDp = tabInsetDp.toDouble(),
        padBottomDp = tabInsetDp.toDouble(),
        search = true,
    )

    val pillRect = tabPhysics.pillRectInPlatter
    val lensRect = tabPhysics.lensInPlatter
    val lift = tabPhysics.liftProgress
    val restingWeight = (1f - lift).coerceIn(0f, 1f)
    val motionStretch = ((abs(tabPhysics.flexScaleX - 1.0) / 0.08).coerceIn(0.0, 1.0)).toFloat()
    val tabCentersDp = tabs.indices.map { tabPhysics.tabCenter(it).toFloat() }

    tabContentState.value = TabContentRenderSnapshot(
        tabs = tabs,
        tabCentersDp = tabCentersDp,
        selectedIndex = activeVisualTabIdx,
        showLabels = showTabLabels,
        barWidthDp = tabBarWidthDp,
        barHeightDp = tabBarCurrentHeightDp,
        pillLeftDp = pillRect.left.toFloat(),
        pillRightDp = pillRect.right.toFloat(),
        pillTopDp = pillRect.top.toFloat(),
        pillHeightDp = pillRect.height.toFloat(),
        restingWeight = restingWeight,
        motionStretch = motionStretch,
        isDark = isDark,
        backdropLuma = liquidumAppearance.luma.toFloat(),
        pillMatrixLuma = liquidumAppearance.evaluatePillLuma(),
        lensRimLuma = liquidumAppearance.evaluateLensRimLuma(),
        fontFamily = appFont,
        activeFractions = activeTabFractions,
    )

    // Non-overlapping vertical Column guarantees mini capsule NEVER collides with the tab bar.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = DOCK_HORIZONTAL_MARGIN_DP.dp,
                end = DOCK_HORIZONTAL_MARGIN_DP.dp,
                bottom = dockBottomPadDp.dp,
            ),
    ) {
        // 1. Mini-Player Capsule (`REGULAR` QWEA0 glass) — compacts smoothly in place on scroll down.
        val displaySong = lastRetainedSong
        if (isMiniMounted && displaySong != null) {
            val miniWidthDpLive = if (miniWidthPx > 0) miniWidthPx / pxPerDp else 340f
            miniPressPhysics.setSize(miniWidthDpLive.toDouble(), miniCurrentHeightDp.toDouble())

            val miniTyPx = miniPhysics.translationYDp.coerceIn(-12f, 2f) * pxPerDp
            val miniScale = miniPhysics.scale
            val miniAlpha = miniPhysics.alpha
            val pressSx = miniPressPhysics.scaleX
            val pressSy = miniPressPhysics.scaleY
            val pressDx = miniPressPhysics.driftXDp * pxPerDp
            val pressDy = miniPressPhysics.driftYDp.coerceAtMost(2f) * pxPerDp
            val totalSx = miniScale * pressSx
            val totalSy = miniScale * pressSy

            val artistAlpha = (1f - spanP / 0.45f).coerceIn(0f, 1f)
            val nextButtonAlpha = (1f - (spanP - 0.15f) / 0.45f).coerceIn(0f, 1f)
            val showNextSlot = nextButtonAlpha > 0.02f
            val coverDiameterDp = (DesignTokens.MINI_COVER_DIAMETER_DP +
                ((COMPACT_MINI_HEIGHT_DP - 8f) - DesignTokens.MINI_COVER_DIAMETER_DP) * spanP)
                .coerceAtLeast(30f)
                .coerceAtMost(miniCurrentHeightDp - 8f)
            val titleSizeSp = 14f - 1.2f * spanP

            val coverSrc = if (miniPlayer.song?.id == displaySong.id) {
                miniPlayer.coverSource
            } else {
                CoverLoader.CoverSource(
                    coverIndex = displaySong.coverIndex,
                    artUri = displaySong.albumArtUri,
                    fallbackContentUri = displaySong.contentUri,
                )
            }
            val coverBitmap = CoverLoader.rememberCoverBitmap(coverSrc, 128)
            val titleText = if (miniPlayer.song?.id == displaySong.id) {
                miniPlayer.resolvedTitle.ifBlank { displaySong.title }
            } else {
                displaySong.title
            }
            val artistText = if (miniPlayer.song?.id == displaySong.id) {
                miniPlayer.resolvedArtist.ifBlank { displaySong.artist }
            } else {
                displaySong.artist
            }
            val strictInk = strictIconInk(isDark)

            Box(
                modifier = Modifier
                    .fillMaxWidth(miniWidthFraction)
                    .height(miniCurrentHeightDp.dp)
                    .offset { IntOffset(0, miniTyPx.roundToInt()) }
                    .onSizeChanged {
                        miniWidthPx = it.width
                        miniHeightPx = it.height
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            if (!miniPhysics.targetVisible) return@awaitEachGesture
                            miniPressPhysics.pointerDown(
                                down.position.x.toDouble() / pxPerDp,
                                down.position.y.toDouble() / pxPerDp,
                            )
                            runningTicker = true
                            miniHaloDownPos = down.position
                            miniHaloPos = down.position
                            miniHaloDragDist = 0f
                            haloScope.launch {
                                if (currentReduceMotion) miniHaloProgress.snapTo(1f)
                                else miniHaloProgress.animateTo(1f, CAPSULE_HALO_IN_SPRING)
                            }
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    miniPressPhysics.pointerUp()
                                    haloScope.launch {
                                        if (currentReduceMotion) miniHaloProgress.snapTo(0f)
                                        else miniHaloProgress.animateTo(0f, CAPSULE_HALO_OUT_SPRING)
                                    }
                                    val hit = change != null &&
                                        change.position.x in -12f..(size.width + 12f) &&
                                        change.position.y in -12f..(size.height + 12f)
                                    if (hit && change.changedToUp()) {
                                        currentOnOpenNowPlaying()
                                    }
                                    break
                                } else {
                                    miniPressPhysics.pointerMove(
                                        change.position.x.toDouble() / pxPerDp,
                                        change.position.y.toDouble() / pxPerDp,
                                    )
                                    miniHaloPos = change.position
                                    miniHaloDragDist = hypot(
                                        change.position.x - miniHaloDownPos.x,
                                        change.position.y - miniHaloDownPos.y,
                                    )
                                }
                            }
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            scaleX = totalSx
                            scaleY = totalSy
                            translationX = pressDx
                            translationY = pressDy
                            alpha = miniAlpha
                        }
                        .shadow(
                            elevation = (12f - 3f * spanP).dp,
                            shape = CircleShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.34f else 0.16f),
                            spotColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.22f),
                        ),
                )

                AndroidView(
                    factory = { ctx ->
                        BatterySafeLiquidGlassView(ctx).also { miniGlassRef = it }
                    },
                    update = { glassView ->
                        miniGlassRef = glassView
                        val shortPx = miniCurrentHeightDp * pxPerDp
                        val cfg = Qwea0GlassConfigs.configKey(
                            shortSidePx = shortPx,
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            isForeground = isForeground,
                            isDynamic = isDynamic,
                            backdropSource = backdrop?.backdropView,
                        )
                        if (glassView.appliedConfigKey != cfg) {
                            glassView.appliedConfigKey = cfg
                            Qwea0GlassConfigs.applyRegularCapsule(
                                view = glassView,
                                shortSidePx = shortPx,
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                isForeground = isForeground,
                                isDynamic = isDynamic,
                                backdropSource = backdrop?.backdropView,
                            )
                        }
                        if (miniWidthPx > 0 && miniHeightPx > 0) {
                            glassView.setPrimaryShape(
                                RectF(0f, 0f, miniWidthPx.toFloat(), miniHeightPx.toFloat()),
                                miniHeightPx * 0.5f,
                            )
                            glassView.pivotX = miniWidthPx * 0.5f
                            glassView.pivotY = miniHeightPx.toFloat()
                        }
                        glassView.scaleX = totalSx
                        glassView.scaleY = totalSy
                        glassView.translationX = pressDx
                        glassView.translationY = pressDy
                        glassView.alpha = miniAlpha
                        glassView.invalidate()
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            scaleX = totalSx
                            scaleY = totalSy
                            translationX = pressDx
                            translationY = pressDy
                            alpha = miniAlpha
                            shape = CircleShape
                            clip = true
                        }
                        .drawBehind {
                            val p = miniHaloProgress.value.coerceIn(0f, 1f)
                            if (p > 0.001f) {
                                miniHaloRenderer.draw(
                                    scope = this,
                                    cornerRadiusPx = size.height * 0.5f,
                                    position = miniHaloPos,
                                    dragDistancePx = miniHaloDragDist,
                                    isDark = isDark,
                                    progress = p,
                                )
                            }
                        },
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            scaleX = totalSx
                            scaleY = totalSy
                            translationX = pressDx
                            translationY = pressDy
                            alpha = miniAlpha
                        }
                        .padding(start = 5.dp, end = if (showNextSlot) 6.dp else 4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(coverDiameterDp.dp)
                            .clip(CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (coverBitmap != null) {
                            Image(
                                bitmap = coverBitmap,
                                contentDescription = displaySong.album,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            AnimatedHaloSurface(
                                phase = miniPlayer.haloPhase,
                                brightness = miniPlayer.haloBrightness,
                                bassLift = miniPlayer.haloBassLift,
                                reduceMotion = reduceMotion,
                                maxBufferPx = 128,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width((10f - 2f * spanP).dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        BasicText(
                            text = titleText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = appFont,
                                color = textPrimary,
                                fontSize = titleSizeSp.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        if (artistAlpha > 0.02f) {
                            BasicText(
                                text = artistText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontFamily = appFont,
                                    color = textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Normal,
                                ),
                                modifier = Modifier.graphicsLayer { alpha = artistAlpha },
                            )
                        }
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size((DesignTokens.MIN_TOUCH_TARGET_DP - 8f * spanP).dp)
                            .clip(CircleShape)
                            .semantics {
                                role = Role.Button
                                contentDescription = if (miniPlayer.isPlaying) "Pause" else "Play"
                            }
                            .clickable(onClick = onTogglePlayPause),
                    ) {
                        Canvas(modifier = Modifier.size((36f - 4f * spanP).dp)) {
                            val strokePx = 2.2.dp.toPx()
                            val clampedProgress = progressProvider().coerceIn(0f, 1f)
                            drawArc(
                                color = dividerTrack.copy(alpha = 0.55f),
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round),
                            )
                            if (clampedProgress > 0.002f) {
                                drawArc(
                                    color = accentColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f * clampedProgress,
                                    useCenter = false,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                            }
                        }
                        Image(
                            imageVector = if (miniPlayer.isPlaying) AppIcons.Pause else AppIcons.Play,
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(strictInk),
                            modifier = Modifier.size((18f - 2f * spanP).dp),
                        )
                    }

                    if (showNextSlot) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size((DesignTokens.MIN_TOUCH_TARGET_DP * nextButtonAlpha).dp)
                                .clip(CircleShape)
                                .graphicsLayer {
                                    alpha = nextButtonAlpha
                                    scaleX = 0.7f + 0.3f * nextButtonAlpha
                                    scaleY = 0.7f + 0.3f * nextButtonAlpha
                                }
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Next track"
                                }
                                .clickable(onClick = onNextTrack),
                        ) {
                            Image(
                                imageVector = AppIcons.Next,
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(strictInk),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(currentMiniGapDp.dp))
        }

        // 2. Bottom Row: 4-tab QWEA0 REGULAR Capsule + separate Settings Gear Glass Circle
        val platterSx = tabPhysics.platterScaleX.toFloat()
        val platterSy = tabPhysics.platterScaleY.toFloat()
        val platterDx = (tabPhysics.platterDriftX * pxPerDp).toFloat()
        val platterDy = (tabPhysics.platterDriftY * pxPerDp).toFloat()

        // Settings gear swells via exact liquidum searchPress spring (0.3, 0.8), 62pt -> 79pt.
        val gearPressScale = if (reduceMotion) 1f else liquidumMinimize.searchPress.value.toFloat()
        val menuSx = menuPressPhysics.scaleX * gearPressScale
        val menuSy = menuPressPhysics.scaleY * gearPressScale
        val menuDx = menuPressPhysics.driftXDp * pxPerDp
        val menuDy = menuPressPhysics.driftYDp * pxPerDp
        val menuLightValue = menuHaloProgress.value.coerceIn(0f, 1f)
        val menuIconInk = strictIconInk(isDark)

        menuPressPhysics.setSize(tabBarCurrentHeightDp.toDouble(), tabBarCurrentHeightDp.toDouble())

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(tabBarCurrentHeightDp.dp),
            horizontalArrangement = Arrangement.spacedBy(DOCK_CIRCLE_GAP_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 2a. 4-Tab Capsule (always visible, normal unstretched height, exact liquidum pill/lens)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onSizeChanged {
                        tabBarWidthPx = it.width
                        tabBarHeightPx = it.height
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = platterSx
                            scaleY = platterSy
                            translationX = platterDx
                            translationY = platterDy
                        }
                        .shadow(
                            elevation = 12.dp,
                            shape = CircleShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.34f else 0.16f),
                            spotColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.22f),
                        ),
                )

                AndroidView(
                    factory = { ctx ->
                        val rootGlass = BatterySafeLiquidGlassView(ctx).apply {
                            clipChildren = false
                            clipToPadding = false
                        }
                        val contentCompose = ComposeView(ctx).apply {
                            isClickable = false
                            isFocusable = false
                            setBackgroundColor(AndroidColor.TRANSPARENT)
                            setContent {
                                TabBarCrispContent(tabContentState.value)
                            }
                        }
                        val droplet = BatterySafeLiquidGlassView(ctx).apply {
                            visibility = View.GONE
                        }
                        rootGlass.addView(
                            contentCompose,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                        rootGlass.addView(
                            droplet,
                            FrameLayout.LayoutParams(1, 1),
                        )
                        TabBarHostViews(rootGlass, contentCompose, droplet).also {
                            tabHostViews = it
                        }
                        rootGlass
                    },
                    update = { rootGlass ->
                        val hosts = tabHostViews ?: return@AndroidView
                        val cfg = Qwea0GlassConfigs.configKey(
                            shortSidePx = tabBarHeightPxLive,
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            isForeground = isForeground,
                            isDynamic = isDynamic,
                            backdropSource = backdrop?.backdropView,
                        )
                        if (rootGlass.appliedConfigKey != cfg) {
                            rootGlass.appliedConfigKey = cfg
                            Qwea0GlassConfigs.applyRegularCapsule(
                                view = rootGlass,
                                shortSidePx = tabBarHeightPxLive,
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                isForeground = isForeground,
                                isDynamic = isDynamic,
                                backdropSource = backdrop?.backdropView,
                            )
                            rootGlass.invalidate()
                        }
                        if (tabBarWidthPx > 0 && tabBarHeightPx > 0) {
                            rootGlass.setPrimaryShape(
                                RectF(0f, 0f, tabBarWidthPx.toFloat(), tabBarHeightPx.toFloat()),
                                tabBarHeightPx * 0.5f,
                            )
                            rootGlass.pivotX = tabBarWidthPx * 0.5f
                            rootGlass.pivotY = tabBarHeightPx * 0.5f
                        }
                        rootGlass.scaleX = platterSx
                        rootGlass.scaleY = platterSy
                        rootGlass.translationX = platterDx
                        rootGlass.translationY = platterDy

                        val droplet = hosts.dropletGlass
                        val showLensDroplet = lift > 0.002f && tabBarWidthPx > 0 && tabBarHeightPx > 0
                        if (showLensDroplet) {
                            val wPx = (lensRect.width * pxPerDp).roundToInt().coerceAtLeast(2)
                            val hPx = (lensRect.height * pxPerDp).roundToInt().coerceAtLeast(2)
                            if (abs(lastDropletW - wPx) > 1 || abs(lastDropletH - hPx) > 1) {
                                val lp = droplet.layoutParams as FrameLayout.LayoutParams
                                lp.width = wPx
                                lp.height = hPx
                                droplet.layoutParams = lp
                                lastDropletW = wPx
                                lastDropletH = hPx
                            }
                            val dropletCfg = Qwea0GlassConfigs.configKey(
                                shortSidePx = hPx.toFloat(),
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                isForeground = isForeground,
                                isDynamic = true,
                                backdropSource = hosts.rootGlass,
                            )
                            if (droplet.appliedConfigKey != dropletCfg) {
                                droplet.appliedConfigKey = dropletCfg
                                Qwea0GlassConfigs.applySelectionLens(
                                    view = droplet,
                                    shortSidePx = hPx.toFloat(),
                                    isDark = isDark,
                                    reduceTransparency = reduceTransparency,
                                    isForeground = isForeground,
                                    backdropSource = hosts.rootGlass,
                                )
                            }
                            droplet.setPrimaryShape(
                                RectF(0f, 0f, wPx.toFloat(), hPx.toFloat()),
                                hPx * 0.5f,
                            )
                            droplet.visibility = View.VISIBLE
                            droplet.translationX = (lensRect.left * pxPerDp).toFloat()
                            droplet.translationY = (lensRect.top * pxPerDp).toFloat()
                            droplet.alpha = (lift * 1.4f).coerceIn(0f, 1f)
                            hosts.contentView.invalidate()
                            droplet.invalidate()
                        } else if (droplet.visibility != View.GONE) {
                            droplet.visibility = View.GONE
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Subtle press halo overlay clipped to the capsule outside rootGlass.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = platterSx
                            scaleY = platterSy
                            translationX = platterDx
                            translationY = platterDy
                            shape = CircleShape
                            clip = true
                        }
                        .drawBehind {
                            val p = tabHaloProgress.value.coerceIn(0f, 1f)
                            if (p > 0.001f) {
                                tabHaloRenderer.draw(
                                    scope = this,
                                    cornerRadiusPx = size.height * 0.5f,
                                    position = tabHaloPos,
                                    dragDistancePx = tabHaloDragDist,
                                    isDark = isDark,
                                    progress = p,
                                )
                            }
                        },
                )

                // Touch & semantics overlay driving exact LiquidumTabBarPhysics.
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                tabPhysics.pointerDown(
                                    down.position.x.toDouble() / pxPerDp,
                                    down.position.y.toDouble() / pxPerDp,
                                    clockSec,
                                )
                                runningTicker = true
                                tabHaloDownPos = down.position
                                tabHaloPos = down.position
                                tabHaloDragDist = 0f
                                haloScope.launch {
                                    if (currentReduceMotion) tabHaloProgress.snapTo(1f)
                                    else tabHaloProgress.animateTo(1f, CAPSULE_HALO_IN_SPRING)
                                }
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        val chosenIdx = tabPhysics.pointerUp(clockSec).coerceIn(0, tabs.lastIndex)
                                        val chosenTab = tabs[chosenIdx]
                                        haloScope.launch {
                                            if (currentReduceMotion) tabHaloProgress.snapTo(0f)
                                            else tabHaloProgress.animateTo(0f, CAPSULE_HALO_OUT_SPRING)
                                        }
                                        currentOnTabSelected(chosenTab)
                                        break
                                    } else {
                                        tabPhysics.pointerMove(
                                            change.position.x.toDouble() / pxPerDp,
                                            change.position.y.toDouble() / pxPerDp,
                                            clockSec,
                                        )
                                        tabHaloPos = change.position
                                        tabHaloDragDist = hypot(
                                            change.position.x - tabHaloDownPos.x,
                                            change.position.y - tabHaloDownPos.y,
                                        )
                                    }
                                }
                            }
                        },
                ) {
                    tabs.forEachIndexed { idx, tab ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .semantics {
                                    role = Role.Tab
                                    selected = activeVisualTabIdx == idx
                                    contentDescription = tab.label
                                    onClick(label = tab.label) {
                                        tabPhysics.select(idx)
                                        runningTicker = true
                                        currentOnTabSelected(tab)
                                        true
                                    }
                                },
                        )
                    }
                }
            }

            // 2b. Separate Settings Gear QWEA0 REGULAR Glass Circle (always crisp circle right of tab bar)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(tabBarCurrentHeightDp.dp)
                    .onSizeChanged {
                        menuSizePx = min(it.width, it.height)
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = "Settings"
                        onClick(label = "Settings") {
                            (currentOnMenuClick ?: GlassDockChromeBridge.onMenuClick)?.invoke()
                            true
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val hitMarginPx = with(density) { 16.dp.toPx() }
                            menuPressPhysics.pointerDown(
                                down.position.x.toDouble() / pxPerDp,
                                down.position.y.toDouble() / pxPerDp,
                            )
                            liquidumMinimize.pressSearch(true, clockSec, gearTargetPressScale)
                            runningTicker = true
                            menuHaloDownPos = down.position
                            menuHaloPos = down.position
                            menuHaloDragDist = 0f
                            haloScope.launch {
                                if (currentReduceMotion) menuHaloProgress.snapTo(1f)
                                else menuHaloProgress.animateTo(1f, SEARCH_PRESS_LIGHT_IN_SPRING)
                            }
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    val isUp = change != null && change.changedToUpIgnoreConsumed()
                                    change?.consume()
                                    menuPressPhysics.pointerUp()
                                    liquidumMinimize.pressSearch(false, clockSec, gearTargetPressScale)
                                    haloScope.launch {
                                        if (currentReduceMotion) menuHaloProgress.snapTo(0f)
                                        else menuHaloProgress.animateTo(0f, SEARCH_PRESS_LIGHT_OUT_SPRING)
                                    }
                                    val hit = change != null &&
                                        change.position.x in -hitMarginPx..(size.width + hitMarginPx) &&
                                        change.position.y in -hitMarginPx..(size.height + hitMarginPx)
                                    if (hit && isUp) {
                                        (currentOnMenuClick ?: GlassDockChromeBridge.onMenuClick)?.invoke()
                                    }
                                    break
                                } else {
                                    change.consume()
                                    menuPressPhysics.pointerMove(
                                        change.position.x.toDouble() / pxPerDp,
                                        change.position.y.toDouble() / pxPerDp,
                                    )
                                    menuHaloPos = change.position
                                    menuHaloDragDist = hypot(
                                        change.position.x - menuHaloDownPos.x,
                                        change.position.y - menuHaloDownPos.y,
                                    )
                                }
                            }
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = menuSx
                            scaleY = menuSy
                            translationX = menuDx
                            translationY = menuDy
                        }
                        .shadow(
                            elevation = (12f + 3.5f * menuLightValue).dp,
                            shape = CircleShape,
                            clip = false,
                            ambientColor = Color.Black.copy(
                                alpha = if (isDark) 0.34f + 0.08f * menuLightValue else 0.16f + 0.05f * menuLightValue,
                            ),
                            spotColor = Color.Black.copy(
                                alpha = if (isDark) 0.42f + 0.10f * menuLightValue else 0.22f + 0.06f * menuLightValue,
                            ),
                        ),
                )

                AndroidView(
                    factory = { ctx ->
                        BatterySafeLiquidGlassView(ctx).also { menuGlassRef = it }
                    },
                    update = { glassView ->
                        menuGlassRef = glassView
                        val cfg = Qwea0GlassConfigs.configKey(
                            shortSidePx = tabBarHeightPxLive,
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            isForeground = isForeground,
                            isDynamic = isDynamic,
                            backdropSource = backdrop?.backdropView,
                        )
                        if (glassView.appliedConfigKey != cfg) {
                            glassView.appliedConfigKey = cfg
                            Qwea0GlassConfigs.applyRegularCapsule(
                                view = glassView,
                                shortSidePx = tabBarHeightPxLive,
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                isForeground = isForeground,
                                isDynamic = isDynamic,
                                backdropSource = backdrop?.backdropView,
                            )
                            glassView.invalidate()
                        }
                        if (menuSizePx > 0) {
                            val s = menuSizePx.toFloat()
                            glassView.setPrimaryShape(RectF(0f, 0f, s, s), s * 0.5f)
                            glassView.pivotX = s * 0.5f
                            glassView.pivotY = s * 0.5f
                        }
                        glassView.scaleX = menuSx
                        glassView.scaleY = menuSy
                        glassView.translationX = menuDx
                        glassView.translationY = menuDy
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = menuSx
                            scaleY = menuSy
                            translationX = menuDx
                            translationY = menuDy
                            shape = CircleShape
                            clip = true
                        }
                        .drawBehind {
                            val p = menuHaloProgress.value.coerceIn(0f, 1f)
                            if (p > 0.001f) {
                                menuHaloRenderer.draw(
                                    scope = this,
                                    cornerRadiusPx = size.minDimension * 0.5f,
                                    position = menuHaloPos,
                                    dragDistancePx = menuHaloDragDist,
                                    isDark = isDark,
                                    progress = p,
                                    haloOnly = false,
                                    densityPx = pxPerDp,
                                )
                            }
                        },
                )

                Image(
                    imageVector = SettingsGearIcon,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(menuIconInk),
                    modifier = Modifier
                        .size(23.dp)
                        .graphicsLayer {
                            val iconScale = (1f + 0.12f * (menuSx - 1f)).coerceIn(0.95f, 1.15f)
                            scaleX = iconScale
                            scaleY = iconScale
                            translationX = menuDx
                            translationY = menuDy
                        },
                )
            }
        }
    }
}

private fun iconForTab(tab: GlassTab): ImageVector = when (tab) {
    GlassTab.ARTISTS -> AppIcons.Artists
    GlassTab.ALBUMS -> AppIcons.Albums
    GlassTab.HOME -> AppIcons.Home
    GlassTab.SONGS -> AppIcons.Songs
    GlassTab.PLAYLISTS -> AppIcons.Playlists
    GlassTab.FAVORITES -> AppIcons.Favorite
}

@Composable
private fun TabBarCrispContent(snapshot: TabContentRenderSnapshot) {
    val tabs = snapshot.tabs
    val painters = tabs.map { rememberVectorPainter(iconForTab(it)) }
    val inactiveInk = strictIconInk(snapshot.isDark).copy(alpha = if (snapshot.isDark) 0.72f else 0.78f)
    val redTint = remember(snapshot.isDark) { LiquidumGlassTint.red(snapshot.isDark) }
    val activeTint = redTint.evaluate(snapshot.backdropLuma)
    val rimTintBright = redTint.brightColor

    Box(modifier = Modifier.fillMaxSize()) {
        // Liquidum optical crystal lens pill drawn from exact pill/lensRim appearance values.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pillWidthDp = (snapshot.pillRightDp - snapshot.pillLeftDp).coerceAtLeast(0f)
            if (snapshot.restingWeight > 0.002f && pillWidthDp > 1f && snapshot.pillHeightDp > 1f) {
                val pxPerDp = density
                val stretch = snapshot.motionStretch.coerceIn(0f, 1f)
                val leftPx = snapshot.pillLeftDp * pxPerDp
                val topPx = snapshot.pillTopDp * pxPerDp
                val widthPx = pillWidthDp * pxPerDp
                val heightPx = snapshot.pillHeightDp * pxPerDp
                val radiusPx = heightPx * 0.5f
                val corner = CornerRadius(radiusPx, radiusPx)
                val w = snapshot.restingWeight
                val insetPx = 0.65.dp.toPx()
                val innerLeft = leftPx + insetPx
                val innerTop = topPx + insetPx
                val innerW = (widthPx - insetPx * 2f).coerceAtLeast(0f)
                val innerH = (heightPx - insetPx * 2f).coerceAtLeast(0f)
                val innerR = (radiusPx - insetPx).coerceAtLeast(0f)
                val innerCorner = CornerRadius(innerR, innerR)
                val centerX = leftPx + widthPx * 0.5f
                val rimIntensity = snapshot.lensRimLuma.coerceIn(0.65f, 1f)
                val pillTone = snapshot.pillMatrixLuma.coerceIn(0f, 1f)

                if (snapshot.isDark) {
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.24f * w),
                        topLeft = Offset(leftPx, topPx + 1.5.dp.toPx()),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.White.copy(alpha = (0.18f + 0.06f * stretch) * w),
                                0.48f to Color(pillTone, pillTone, pillTone).copy(alpha = 0.14f * w),
                                1.0f to rimTintBright.copy(alpha = (0.14f + 0.08f * stretch) * w),
                            ),
                            startY = topPx,
                            endY = topPx + heightPx,
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                rimTintBright.copy(alpha = (0.18f + 0.10f * stretch) * w),
                                Color.Transparent,
                            ),
                            center = Offset(centerX, topPx + heightPx * 0.74f),
                            radius = max(widthPx * 0.56f, heightPx * 0.70f),
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.34f * rimIntensity) * w),
                                Color.Transparent,
                            ),
                            startY = innerTop,
                            endY = innerTop + innerH * 0.40f,
                        ),
                        topLeft = Offset(innerLeft + 1.dp.toPx(), innerTop),
                        size = Size((innerW - 2.dp.toPx()).coerceAtLeast(0f), innerH * 0.40f),
                        cornerRadius = innerCorner,
                    )
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = ((0.60f * rimIntensity) + 0.12f * stretch) * w),
                                Color.White.copy(alpha = 0.12f * w),
                                rimTintBright.copy(alpha = (0.40f + 0.14f * stretch) * w),
                            ),
                            start = Offset(leftPx, topPx),
                            end = Offset(leftPx + widthPx, topPx + heightPx),
                        ),
                        topLeft = Offset(innerLeft, innerTop),
                        size = Size(innerW, innerH),
                        cornerRadius = innerCorner,
                        style = Stroke(width = (1.0f + 0.25f * stretch).dp.toPx()),
                    )
                } else {
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.055f * w),
                        topLeft = Offset(leftPx, topPx + 1.2.dp.toPx()),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.White.copy(alpha = (0.30f + 0.08f * stretch) * w),
                                0.46f to Color.White.copy(alpha = 0.09f * w),
                                1.0f to rimTintBright.copy(alpha = (0.06f + 0.05f * stretch) * w),
                            ),
                            startY = topPx,
                            endY = topPx + heightPx,
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                rimTintBright.copy(alpha = (0.08f + 0.06f * stretch) * w),
                                Color.Transparent,
                            ),
                            center = Offset(centerX, topPx + heightPx * 0.80f),
                            radius = max(widthPx * 0.54f, heightPx * 0.66f),
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.62f * rimIntensity) * w),
                                Color.White.copy(alpha = 0.05f * w),
                                Color.Transparent,
                            ),
                            startY = innerTop,
                            endY = innerTop + innerH * 0.36f,
                        ),
                        topLeft = Offset(innerLeft + 1.dp.toPx(), innerTop),
                        size = Size((innerW - 2.dp.toPx()).coerceAtLeast(0f), innerH * 0.36f),
                        cornerRadius = innerCorner,
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.50f * w),
                                Color(pillTone * 0.45f, pillTone * 0.45f, pillTone * 0.48f)
                                    .copy(alpha = 0.08f * w),
                            ),
                            startY = topPx,
                            endY = topPx + heightPx,
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                        style = Stroke(width = 0.55.dp.toPx()),
                    )
                    val bottomBounce = lerp(Color.White, rimTintBright, 0.36f)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = ((0.90f * rimIntensity) + 0.06f * stretch) * w),
                                Color.White.copy(alpha = 0.22f * w),
                                bottomBounce.copy(alpha = (0.60f + 0.16f * stretch) * w),
                            ),
                            start = Offset(leftPx, topPx),
                            end = Offset(leftPx + widthPx, topPx + heightPx),
                        ),
                        topLeft = Offset(innerLeft, innerTop),
                        size = Size(innerW, innerH),
                        cornerRadius = innerCorner,
                        style = Stroke(width = (1.05f + 0.25f * stretch).dp.toPx()),
                    )
                }
            }
        }

        // Each tab icon/label sits dead-center at LiquidumTabBarPhysics.tabCenter(i).
        tabs.forEachIndexed { idx, tab ->
            val centerDp = snapshot.tabCentersDp.getOrElse(idx) {
                (idx + 0.5f) * (snapshot.barWidthDp / max(tabs.size, 1))
            }
            val slotWidthDp = (snapshot.barWidthDp / max(tabs.size, 1)).coerceAtLeast(48f)
            val activeFrac = snapshot.activeFractions.getOrElse(idx) {
                if (idx == snapshot.selectedIndex) 1f else 0f
            }.coerceIn(0f, 1f)
            val tinted = lerp(inactiveInk, activeTint, activeFrac)
            val iconScale = 1f + 0.05f * activeFrac

            Column(
                modifier = Modifier
                    .width(slotWidthDp.dp)
                    .fillMaxHeight()
                    .offset(x = (centerDp - slotWidthDp * 0.5f).dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Image(
                    painter = painters[idx],
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(tinted),
                    modifier = Modifier
                        .size(if (snapshot.showLabels) 21.dp else 23.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )
                if (snapshot.showLabels) {
                    Spacer(modifier = Modifier.height(1.dp))
                    BasicText(
                        text = tab.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = snapshot.fontFamily,
                            color = tinted,
                            fontSize = 10.sp,
                            fontWeight = if (activeFrac > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                    )
                }
            }
        }
    }
}
```

### Verification Checklist
- **Braces/parentheses:** Verified balanced across every class, function, composable, lambda, and `when` block.
- **Preserved external API:** `GlassDockChromeBridge`, `DockViewportMetrics`, `DockScrollCompactState`, `DockScrollBridge`, `rememberDockScrollCompactState`, `MiniPlayerDisplayState`, and `FloatingGlassDock` signatures and defaults are all intact.
- **Removed:** Old `TabBarPhysics` import and conflicting dual pill `Animatable`s.
- **Key fixes applied:** Normal `62dp` bar / `62dp` gear circle / `58dp` mini capsule with `10dp` guaranteed gap in a `Column`; exact `liquidum` overlapping pill width (`overlap = 22pt`) and `tabCenter(i)` positioning; `setPrimaryShape` applied to all glass capsules and lifted droplet; `clipChildren = false` on `rootGlass` so the lifted `CLEAR` lens renders cleanly without clipping or deformation.
