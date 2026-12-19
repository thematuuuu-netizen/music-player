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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import com.spike.glass.design.physics.TabBarPhysics
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassTab
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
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
        private set
    var velocity: Double = 0.0
        private set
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
}

/**
 * Exact port of liquidum `liquidum-minimize.dart` (`GlassTabBarMinimize`):
 * UIKit iOS 26.5 measured springs and staggered delays:
 * - selection size: (0.591, 0.861)
 * - selection center: (0.393, 0.862)
 * - platter width/height/center: (0.353, 0.772) / (0.44, 0.78) / (0.311, 0.828), delayed +0.09s on collapse
 * - fade: (0.255, 0.86), delayed +0.09s on collapse
 * - accessorySpan: (0.36, 0.72), delayed +0.10s minimizing / +0.067s expanding
 * - accessoryDrop: (0.42, 0.76) delayed +0.15s minimizing / (0.30, 0.72) immediate expanding
 * - searchPress: (0.3, 0.8), swelling 62pt -> 79pt (`79.0 / 62.0`)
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
 * Exact port of liquidum `liquidum-appearance.dart` (`GlassAppearance`):
 * hysteresis thresholds, 1/32 luma quantization, 50ms latency, 1/60s glass lag,
 * critically damped 0.5s glass / 0.24s pill springs, face/shadow/rim/pill/symbol matrices.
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

    val chroma: Double
        get() = when {
            _reduceTransparency -> 0.9 / 1.1
            _contrast -> 0.8 / 1.1
            else -> 1.0
        }

    val refraction: Double get() = if (_reduceTransparency) 0.0 else 1.0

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
 * Exact port of liquidum `liquidum-tint.dart` (`GlassTint`):
 * Maps glass luma L to `dark + (bright - dark) * L`, mixed in at the tint's alpha.
 * - Exact grays follow `0.95 * v` over black glass and `0.1 + 0.9 * v` over white glass.
 * - Grid levels and tetrahedral interpolation match `liquidum-tint.dart`.
 * - Note: `tint_table.dart` was not included in the provided source bundle; chromatic
 *   colors fall back cleanly using `liquidum-tint.dart`'s stated light-mode rule (`bright = t`)
 *   and deeper/saturated `dark` endpoint until `tint_table.dart` is supplied.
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
        @Suppress("unused")
        private val LEVELS = doubleArrayOf(
            0.0,
            32.0 / 255.0,
            64.0 / 255.0,
            96.0 / 255.0,
            128.0 / 255.0,
            159.0 / 255.0,
            191.0 / 255.0,
            223.0 / 255.0,
            1.0,
        )

        @Suppress("unused")
        private fun entry(i: Int, j: Int, k: Int): Int =
            i * (i + 1) * (i + 2) / 6 + j * (j + 1) / 2 + k

        val NONE = LiquidumGlassTint(0f, 0f, 0f, 0f, 0f, 0f, 0f)

        // Exact iOS system red tint fed through liquidum's light/dark GlassTint contract.
        private val SYSTEM_RED_LIGHT = Color(0xFFFF3B30)
        private val SYSTEM_RED_DARK = Color(0xFFFF453A)

        fun fromColor(color: Color?, darkAppearance: Boolean): LiquidumGlassTint {
            if (color == null || color.alpha == 0f) return NONE
            val r = color.red
            val g = color.green
            val b = color.blue
            if (r == g && g == b) {
                val v = r
                return LiquidumGlassTint(
                    darkR = 0.95f * v,
                    darkG = 0.95f * v,
                    darkB = 0.95f * v,
                    brightR = 0.1f + 0.9f * v,
                    brightG = 0.1f + 0.9f * v,
                    brightB = 0.1f + 0.9f * v,
                    alpha = color.alpha,
                )
            }
            return if (darkAppearance) {
                // Dark appearance: lifted bright endpoint matching _symbolDark lift.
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
                // Light appearance: per liquidum-tint.dart, `bright` is the tint itself;
                // `dark` is a deeper, more saturated version of the tint.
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
 * - Scrolling down sets `minimized = true` (mini capsule compacts downward in place after
 *   liquidum's +0.10s span / +0.15s drop delays); scrolling up restores (immediate rise, +0.067s span).
 * - Tab bar always remains present with all 4 tabs.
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

    /** Manually expand the mini-player back to full resting geometry. */
    fun expand() {
        setEndpoint(compact = false)
        phase = PHASE_INACTIVE
    }

    /** Programmatically set compact state (e.g. from custom scroll observers). */
    fun setCompact(compact: Boolean) {
        setEndpoint(compact)
        phase = PHASE_INACTIVE
    }

    /** Direct delta feed for screens that do not attach [nestedScrollConnection]. */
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
    // Driven by liquidum accessorySpan spring (0.36, 0.72) for external observers.
    state.compactAnimation = animateFloatAsState(
        targetValue = if (state.compactTarget) 1f else 0f,
        animationSpec = liquidumSpringSpec(response = 0.36, dampingRatio = 0.72),
        label = "DockCompactProgress",
    )
    // Continuous scroll hint driven by liquidum fade (0.255, 0.86) / platterCenter (0.311, 0.828).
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

private const val TAB_BAR_INSET_DP = 4f
private const val DOCK_CIRCLE_GAP_DP = 10f
private const val MIN_MINI_TO_TAB_GAP_DP = 6f
// Liquidum measured bar=62pt, collapsed circle/selection=48pt -> 48 / 62 ~= 0.774.
private const val COMPACT_MINI_HEIGHT_RATIO = 48f / 62f
private const val COMPACT_MINI_WIDTH_RATIO = 0.76f
private const val COMPACT_MIN_HEIGHT_DP = 44f
// Liquidum searchPress: 62pt -> 79pt within 0.16s of tap.
private const val LIQUIDUM_SEARCH_PRESS_SCALE = 79.0 / 62.0

// Verified: exactly 4 tabs (HOME, SONGS, Playlists, Favorites). Artists/Albums removed from layout.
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
    val selectedIndex: Int,
    val showLabels: Boolean,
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
 * Floating 4-tab capsule (HOME, SONGS, Playlists, Favorites) + separate right Settings gear glass
 * circle + dynamic Mini-Player capsule powered by real QWEA0 `REGULAR` glass and `CLEAR`
 * selection `droplet` refraction, driven strictly by exact liquidum springs, appearance matrices,
 * and tint math.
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

    // Exact liquidum appearance & minimize controllers.
    val liquidumAppearance = remember { LiquidumAppearance(initialDark = snap.isDark) }
    val liquidumMinimize = remember { LiquidumTabBarMinimize() }

    val capsuleHeightDp = DesignTokens.CAPSULE_HEIGHT_DP
    val tabPillInsetDp = ((capsuleHeightDp - 54f) * 0.5f).coerceIn(3f, 5f)
    val gearMaxPressScale = ((capsuleHeightDp + (DOCK_CIRCLE_GAP_DP - 1.5f) * 2f) / capsuleHeightDp)
        .coerceAtLeast(1f)
    val gearTargetPressScale = min(LIQUIDUM_SEARCH_PRESS_SCALE, gearMaxPressScale.toDouble())

    liquidumAppearance.setHeight(capsuleHeightDp.toDouble())
    liquidumAppearance.setSystemDark(snap.isDark)
    liquidumAppearance.setReduceTransparency(reduceTransparency)

    val initialTabIndex = tabs.indexOf(selectedTab).takeIf { it >= 0 } ?: 0
    val tabPhysics = remember {
        TabBarPhysics(
            count = tabs.size,
            initialSelectedIndex = initialTabIndex,
        )
    }
    val miniPhysics = remember {
        MiniPlayerVisibilityPhysics(
            initialVisible = MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(
                miniPlayer.hasLoadedTrack,
                miniPlayer.playbackState,
            ),
        )
    }
    val miniPressPhysics = remember { GlassPressPhysics(360.0, capsuleHeightDp.toDouble()) }
    val menuPressPhysics = remember {
        GlassPressPhysics(capsuleHeightDp.toDouble(), capsuleHeightDp.toDouble())
    }
    tabPhysics.reduceMotion = reduceMotion
    miniPhysics.reduceMotion = reduceMotion
    miniPressPhysics.reduceMotion = reduceMotion
    menuPressPhysics.reduceMotion = reduceMotion

    // Resolve external or bridged scroll compact state and drive liquidumMinimize.
    val effectiveCompactState = compactState ?: DockScrollBridge.activeState
    val wantCompact = effectiveCompactState?.compactTarget == true
    val rawScrollHint = effectiveCompactState?.scrollHintProgress?.value ?: 0f

    var runningTicker by remember { mutableStateOf(false) }
    var animTick by remember { mutableIntStateOf(0) }
    var clockSec by remember { mutableStateOf(0.0) }
    var tabBarWidthPx by remember { mutableIntStateOf(0) }
    var miniWidthPx by remember { mutableIntStateOf(0) }
    var miniHeightPx by remember { mutableIntStateOf(0) }

    // Synchronize liquidum minimize state machine (exact staggered delays: +0.09/+0.10/+0.15 / +0.067s).
    LaunchedEffect(wantCompact, reduceMotion) {
        if (liquidumMinimize.minimized != wantCompact) {
            liquidumMinimize.set(wantCompact, clockSec, animate = !reduceMotion)
            if (!reduceMotion) runningTicker = true
            animTick++
        }
    }

    // Feed backdrop appearance transitions into liquidumAppearance.
    LaunchedEffect(snap.isDark, reduceTransparency) {
        liquidumAppearance.setSystemDark(snap.isDark)
        liquidumAppearance.setReduceTransparency(reduceTransparency)
        liquidumAppearance.sample(if (snap.isDark) 0.14 else 0.88, snap = reduceMotion)
        if (!reduceMotion) runningTicker = true
        animTick++
    }

    val spanP = liquidumMinimize.accessorySpan.value.toFloat().coerceIn(0f, 1f)
    val dropP = liquidumMinimize.accessoryDrop.value.toFloat().coerceIn(0f, 1f)
    val hintP = if (reduceMotion) 0f else rawScrollHint.coerceIn(0f, 1f)
    // Subtle platter compression during active minimize / drag hint while keeping the 4-tab bar intact.
    val platterHintScale = 1f - 0.025f * hintP - 0.015f * liquidumMinimize.platterHeight.value.toFloat().coerceIn(0f, 1f)

    // Liquidum lens pill: center (0.393, 0.862) moves faster than size (0.591, 0.861) so the lens
    // stretches organically toward the target tab before settling cleanly.
    val pillCenterAnim = remember { Animatable(tabPillInsetDp + 32f) }
    val pillWidthAnim = remember { Animatable(64f) }
    val tapLensPulse = remember { Animatable(0f) }
    var pillInitialized by remember { mutableStateOf(false) }
    var prevSelectedTabIdx by remember { mutableIntStateOf(initialTabIndex) }
    var activeVisualTabIdx by remember { mutableIntStateOf(initialTabIndex) }

    // Active icon/label crossfade driven by exact liquidum fade spring (0.255, 0.86).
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

    var lastRetainedSong by remember { mutableStateOf(miniPlayer.song) }
    if (miniPlayer.song != null) {
        lastRetainedSong = miniPlayer.song
    }

    val targetIdx = tabs.indexOf(selectedTab).takeIf { it >= 0 }
    if (targetIdx != null && tabPhysics.selectedIndex != targetIdx && !tabPhysics.isPressed) {
        tabPhysics.select(targetIdx)
        activeVisualTabIdx = targetIdx
        runningTicker = true
    } else if (!tabPhysics.isPressed && activeVisualTabIdx != tabPhysics.selectedIndex) {
        activeVisualTabIdx = tabPhysics.selectedIndex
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
    val miniGapDp = DesignTokens.CAPSULE_GAP_DP
    val compactMiniHeightDp = (capsuleHeightDp * COMPACT_MINI_HEIGHT_RATIO)
        .coerceAtLeast(COMPACT_MIN_HEIGHT_DP)
    val miniCurrentHeightDp = capsuleHeightDp + (compactMiniHeightDp - capsuleHeightDp) * spanP
    val totalHeightDp = if (isMiniMounted) {
        capsuleHeightDp * 2f + miniGapDp
    } else {
        capsuleHeightDp
    }
    val tabBarTopDp = totalHeightDp - capsuleHeightDp

    LaunchedEffect(isMiniMounted, miniPhysics.extraBottomInsetDp, spanP) {
        val compactSavingsDp = if (isMiniMounted) {
            (capsuleHeightDp - compactMiniHeightDp) * spanP
        } else {
            0f
        }
        onBottomInsetDpChanged(
            dockBottomPadDp + capsuleHeightDp + (miniPhysics.extraBottomInsetDp - compactSavingsDp).coerceAtLeast(0f),
        )
    }

    val isTapLensActive = tapLensPulse.value > 0.008f
    val isMinimizeActive = !liquidumMinimize.isSettled ||
        (spanP > 0.002f && spanP < 0.998f) ||
        (dropP > 0.002f && dropP < 0.998f)
    DisposableEffect(backdrop, runningTicker, isMinimizeActive, isTapLensActive) {
        val endMotion = if (runningTicker || isMinimizeActive || isTapLensActive) {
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

    val pxPerDp = density.density
    val capsuleHeightPx = capsuleHeightDp * pxPerDp

    // Slide the active liquidum lens pill using exact center (0.393, 0.862) + size (0.591, 0.861)
    // springs, and pulse the live QWEA0 CLEAR refraction droplet across icons on tap.
    val tabBarWidthDp = if (tabBarWidthPx > 0) tabBarWidthPx / pxPerDp else 0f
    LaunchedEffect(activeVisualTabIdx, tabBarWidthDp, tabPhysics.isPressed, reduceMotion) {
        if (tabBarWidthDp <= tabPillInsetDp * 2f) return@LaunchedEffect
        val usableW = tabBarWidthDp - tabPillInsetDp * 2f
        val slotW = usableW / tabs.size.toFloat()
        val destCenter = tabPillInsetDp + (activeVisualTabIdx + 0.5f) * slotW

        if (!pillInitialized || reduceMotion) {
            pillCenterAnim.snapTo(destCenter)
            pillWidthAnim.snapTo(slotW)
            tapLensPulse.snapTo(0f)
            pillInitialized = true
            prevSelectedTabIdx = activeVisualTabIdx
            return@LaunchedEffect
        }
        if (tabPhysics.isPressed) return@LaunchedEffect

        val tabChanged = activeVisualTabIdx != prevSelectedTabIdx
        val distanceSlots = abs(activeVisualTabIdx - prevSelectedTabIdx).coerceAtLeast(1)
        prevSelectedTabIdx = activeVisualTabIdx

        val centerSpec = liquidumSpringSpec(response = 0.393, dampingRatio = 0.862)
        val sizeSpec = liquidumSpringSpec(response = 0.591, dampingRatio = 0.861)
        val fadeSpec = liquidumSpringSpec(response = 0.255, dampingRatio = 0.86)

        launch {
            pillCenterAnim.animateTo(destCenter, centerSpec)
        }
        if (tabChanged) {
            // Brief organic lens width swell proportional to jump distance before settling to slotW.
            val swellWidth = slotW * (1f + 0.08f * min(distanceSlots, 2))
            launch {
                pillWidthAnim.animateTo(swellWidth, liquidumSpringSpec(response = 0.255, dampingRatio = 0.86))
                pillWidthAnim.animateTo(slotW, sizeSpec)
            }
            launch {
                tapLensPulse.animateTo(1f, fadeSpec)
                tapLensPulse.animateTo(0f, centerSpec)
            }
        } else {
            launch {
                pillWidthAnim.animateTo(slotW, sizeSpec)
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
                selectedIndex = tabPhysics.selectedIndex,
                showLabels = showTabLabels,
                pillLeftDp = tabPillInsetDp,
                pillRightDp = tabPillInsetDp + 64f,
                pillTopDp = tabPillInsetDp,
                pillHeightDp = (capsuleHeightDp - tabPillInsetDp * 2f).coerceAtLeast(24f),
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

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = dockBottomPadDp.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth(DesignTokens.CAPSULE_WIDTH_FRACTION)
                .height(totalHeightDp.dp),
        ) {
            val dockWidthDp = maxWidth.value
            val expectedTabBarWidthDp = (dockWidthDp - DOCK_CIRCLE_GAP_DP - capsuleHeightDp).coerceAtLeast(160f)
            val effectiveTabBarWidthDp = if (tabBarWidthDp > 1f) tabBarWidthDp else expectedTabBarWidthDp
            tabPhysics.layout(effectiveTabBarWidthDp.toDouble(), capsuleHeightDp.toDouble(), tabs.size)

            val miniWidthFraction = 1f - (1f - COMPACT_MINI_WIDTH_RATIO) * spanP
            val miniWidthDp = dockWidthDp * miniWidthFraction
            miniPressPhysics.setSize(miniWidthDp.toDouble(), miniCurrentHeightDp.toDouble())

            @Suppress("UNUSED_VARIABLE")
            val tickVal = animTick
            @Suppress("UNUSED_VARIABLE")
            val sceneVer = backdrop?.sceneDrawTick?.intValue ?: 0

            val physicsPillDp = tabPhysics.pillRectDp
            val lensRectDp = tabPhysics.lensRectDp
            val lift = tabPhysics.liftProgress
            val tapLens = tapLensPulse.value.coerceIn(0f, 1f)
            // Crossfade resting pill smoothly with live QWEA0 lens droplet so there is never double-opacity mud.
            val restingWeight = ((1f - lift) * (1f - 0.35f * tapLens)).coerceIn(0f, 1f)
            val isDark = snap.isDark
            val isDynamic = (backdrop?.isDynamicActive ?: false) || isMinimizeActive || isTapLensActive
            val isForeground = backdrop?.isForeground ?: true

            val usableW = (effectiveTabBarWidthDp - tabPillInsetDp * 2f).coerceAtLeast(1f)
            val slotW = usableW / tabs.size.toFloat()

            // During active drag track TabBarPhysics directly; at rest/tap use liquidum center+size springs.
            val rawPillLeftDp = if (tabPhysics.isPressed) {
                val center = (physicsPillDp.left + physicsPillDp.right) * 0.5f
                center - slotW * 0.5f
            } else {
                pillCenterAnim.value - pillWidthAnim.value * 0.5f
            }
            val rawPillWidthDp = if (tabPhysics.isPressed) slotW else pillWidthAnim.value.coerceAtLeast(slotW * 0.92f)
            val displayPillLeftDp = rawPillLeftDp.coerceIn(
                tabPillInsetDp,
                (effectiveTabBarWidthDp - tabPillInsetDp - rawPillWidthDp).coerceAtLeast(tabPillInsetDp),
            )
            val displayPillRightDp = (displayPillLeftDp + rawPillWidthDp)
                .coerceAtMost(effectiveTabBarWidthDp - tabPillInsetDp)
            val motionStretch = (((displayPillRightDp - displayPillLeftDp) - slotW) / max(slotW * 0.25f, 1f))
                .coerceIn(0f, 1f)

            tabContentState.value = TabContentRenderSnapshot(
                tabs = tabs,
                selectedIndex = activeVisualTabIdx,
                showLabels = showTabLabels,
                pillLeftDp = displayPillLeftDp,
                pillRightDp = displayPillRightDp,
                pillTopDp = tabPillInsetDp,
                pillHeightDp = (capsuleHeightDp - tabPillInsetDp * 2f).coerceAtLeast(24f),
                restingWeight = restingWeight,
                motionStretch = max(motionStretch, tapLens),
                isDark = isDark,
                backdropLuma = liquidumAppearance.luma.toFloat(),
                pillMatrixLuma = liquidumAppearance.evaluatePillLuma(),
                lensRimLuma = liquidumAppearance.evaluateLensRimLuma(),
                fontFamily = appFont,
                activeFractions = activeTabFractions,
            )

            // 1. Mini-Player Capsule (`REGULAR` QWEA0 glass) — compacts & drops DOWN in place on scroll
            //    per liquidum minimize.dart, with hard non-overlap clamp above the tab bar.
            val displaySong = lastRetainedSong
            if (isMiniMounted && displaySong != null) {
                val availableDropGapDp = (miniGapDp - MIN_MINI_TO_TAB_GAP_DP).coerceAtLeast(0f)
                val compactDownDp = (capsuleHeightDp - miniCurrentHeightDp) * spanP +
                    availableDropGapDp * dropP
                // Hard invariant: mini capsule bottom NEVER crosses (tabBarTopDp - MIN_MINI_TO_TAB_GAP_DP).
                val maxMiniTyDp = (tabBarTopDp - MIN_MINI_TO_TAB_GAP_DP - miniCurrentHeightDp).coerceAtLeast(0f)
                val miniTyDp = (miniPhysics.translationYDp.coerceAtLeast(0f) + compactDownDp.coerceAtLeast(0f))
                    .coerceIn(0f, maxMiniTyDp)
                val miniTyPx = miniTyDp * pxPerDp

                val miniScale = miniPhysics.scale
                val miniAlpha = miniPhysics.alpha
                val pressSx = miniPressPhysics.scaleX
                val pressSy = miniPressPhysics.scaleY
                val pressDx = miniPressPhysics.driftXDp * pxPerDp
                val maxPressDownDp = (tabBarTopDp - MIN_MINI_TO_TAB_GAP_DP - miniTyDp - miniCurrentHeightDp)
                    .coerceAtLeast(0f)
                val pressDy = miniPressPhysics.driftYDp.coerceAtMost(maxPressDownDp) * pxPerDp
                val totalSx = miniScale * pressSx
                val totalSy = miniScale * pressSy

                val artistAlpha = (1f - spanP / 0.45f).coerceIn(0f, 1f)
                val nextButtonAlpha = (1f - (spanP - 0.15f) / 0.45f).coerceIn(0f, 1f)
                val showNextSlot = nextButtonAlpha > 0.02f
                val coverDiameterDp = (DesignTokens.MINI_COVER_DIAMETER_DP +
                    ((compactMiniHeightDp - 8f) - DesignTokens.MINI_COVER_DIAMETER_DP) * spanP)
                    .coerceAtLeast(28f)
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
                        .align(Alignment.TopCenter)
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
                                val d = density.density
                                miniPressPhysics.pointerDown(
                                    down.position.x.toDouble() / d,
                                    down.position.y.toDouble() / d,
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
                                            change.position.x.toDouble() / d,
                                            change.position.y.toDouble() / d,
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
                            val cfg = Qwea0GlassConfigs.configKey(
                                shortSidePx = capsuleHeightPx,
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
                                    shortSidePx = capsuleHeightPx,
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
            }

            // 2. Bottom Row: 4-tab QWEA0 REGULAR Capsule (left) + separate Settings Gear Glass Circle (right)
            val platterSx = tabPhysics.platterScaleX.toFloat() * platterHintScale
            val platterSy = tabPhysics.platterScaleY.toFloat() * platterHintScale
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

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(capsuleHeightDp.dp),
                horizontalArrangement = Arrangement.spacedBy(DOCK_CIRCLE_GAP_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 2a. 4-Tab Capsule (stays visible during scroll minimize)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onSizeChanged { tabBarWidthPx = it.width },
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
                            val rootGlass = BatterySafeLiquidGlassView(ctx)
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
                                shortSidePx = capsuleHeightPx,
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
                                    shortSidePx = capsuleHeightPx,
                                    isDark = isDark,
                                    reduceTransparency = reduceTransparency,
                                    isForeground = isForeground,
                                    isDynamic = isDynamic,
                                    backdropSource = backdrop?.backdropView,
                                )
                                rootGlass.invalidate()
                            }
                            rootGlass.scaleX = platterSx
                            rootGlass.scaleY = platterSy
                            rootGlass.translationX = platterDx
                            rootGlass.translationY = platterDy

                            val droplet = hosts.dropletGlass
                            val showLensDroplet = (lift > 0.001f || tapLens > 0.01f) && tabBarWidthPx > 0
                            if (showLensDroplet) {
                                val usePhysicsRect = lift > 0.001f
                                val expandDp = 2.5f * max(lift, tapLens)
                                val lensLeftDp = if (usePhysicsRect) {
                                    lensRectDp.left
                                } else {
                                    displayPillLeftDp - expandDp * 0.6f
                                }
                                val lensTopDp = if (usePhysicsRect) {
                                    lensRectDp.top
                                } else {
                                    tabPillInsetDp - expandDp
                                }
                                val lensWidthDp = if (usePhysicsRect) {
                                    lensRectDp.width.toFloat()
                                } else {
                                    (displayPillRightDp - displayPillLeftDp) + expandDp * 1.2f
                                }
                                val lensHeightDp = if (usePhysicsRect) {
                                    lensRectDp.height.toFloat()
                                } else {
                                    (capsuleHeightDp - tabPillInsetDp * 2f) + expandDp * 2f
                                }

                                val wPx = (lensWidthDp * pxPerDp).roundToInt().coerceAtLeast(2)
                                val hPx = (lensHeightDp * pxPerDp).roundToInt().coerceAtLeast(2)
                                val lp = droplet.layoutParams as FrameLayout.LayoutParams
                                if (lp.width != wPx || lp.height != hPx) {
                                    lp.width = wPx
                                    lp.height = hPx
                                    droplet.layoutParams = lp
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
                                droplet.visibility = View.VISIBLE
                                droplet.translationX = lensLeftDp * pxPerDp
                                droplet.translationY = lensTopDp * pxPerDp
                                droplet.alpha = max(
                                    (lift * 4f).coerceIn(0f, 1f),
                                    (tapLens * 0.9f).coerceIn(0f, 1f),
                                )
                                hosts.contentView.invalidate()
                                droplet.invalidate()
                            } else if (droplet.visibility != View.GONE) {
                                droplet.visibility = View.GONE
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Subtle press halo overlay outside rootGlass so droplet capture never self-samples it.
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

                    // Touch & semantics overlay driving TabBarPhysics + liquidum lens pill.
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val d = density.density
                                    tabPhysics.pointerDown(
                                        down.position.x.toDouble() / d,
                                        down.position.y.toDouble() / d,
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
                                            activeVisualTabIdx = chosenIdx
                                            haloScope.launch {
                                                if (currentReduceMotion) tabHaloProgress.snapTo(0f)
                                                else tabHaloProgress.animateTo(0f, CAPSULE_HALO_OUT_SPRING)
                                            }
                                            currentOnTabSelected(chosenTab)
                                            break
                                        } else {
                                            tabPhysics.pointerMove(
                                                change.position.x.toDouble() / d,
                                                change.position.y.toDouble() / d,
                                                clockSec,
                                            )
                                            activeVisualTabIdx = tabPhysics.selectedIndex.coerceIn(0, tabs.lastIndex)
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
                                            activeVisualTabIdx = idx
                                            runningTicker = true
                                            currentOnTabSelected(tab)
                                            true
                                        }
                                    },
                            )
                        }
                    }
                }

                // 2b. Separate Settings Gear QWEA0 REGULAR Glass Circle (right beside the tab bar)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(capsuleHeightDp.dp)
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
                                val d = density.density
                                val hitMarginPx = with(density) { 16.dp.toPx() }
                                menuPressPhysics.pointerDown(
                                    down.position.x.toDouble() / d,
                                    down.position.y.toDouble() / d,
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
                                            change.position.x.toDouble() / d,
                                            change.position.y.toDouble() / d,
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
                                shortSidePx = capsuleHeightPx,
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
                                    shortSidePx = capsuleHeightPx,
                                    isDark = isDark,
                                    reduceTransparency = reduceTransparency,
                                    isForeground = isForeground,
                                    isDynamic = isDynamic,
                                    backdropSource = backdrop?.backdropView,
                                )
                                glassView.invalidate()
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
    val inactiveInk = strictIconInk(snapshot.isDark).copy(alpha = if (snapshot.isDark) 0.72f else 0.76f)
    // Active red tint evaluated through liquidum GlassTint against current glass backdrop luma.
    val redTint = remember(snapshot.isDark) { LiquidumGlassTint.red(snapshot.isDark) }
    val activeTint = redTint.evaluate(snapshot.backdropLuma)
    val rimTintBright = redTint.brightColor

    Box(modifier = Modifier.fillMaxSize()) {
        // Liquidum optical crystal lens pill: clear luminous body (never a flat grey blob),
        // subtle red caustic refraction wash, overhead specular meniscus, and lensRim edge.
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
                    // Soft contact elevation beneath dark smoked lens
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.24f * w),
                        topLeft = Offset(leftPx, topPx + 1.5.dp.toPx()),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    // Translucent liquidum dark crystal body driven by pill matrix tone
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.White.copy(alpha = (0.18f + 0.06f * stretch) * w),
                                0.48f to Color(pillTone, pillTone, pillTone).copy(alpha = 0.14f * w),
                                1.0f to rimTintBright.copy(alpha = (0.15f + 0.08f * stretch) * w),
                            ),
                            startY = topPx,
                            endY = topPx + heightPx,
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    // Internal active red caustic wash
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                rimTintBright.copy(alpha = (0.20f + 0.10f * stretch) * w),
                                Color.Transparent,
                            ),
                            center = Offset(centerX, topPx + heightPx * 0.74f),
                            radius = max(widthPx * 0.56f, heightPx * 0.70f),
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    // Overhead specular meniscus band
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.36f * rimIntensity) * w),
                                Color.Transparent,
                            ),
                            startY = innerTop,
                            endY = innerTop + innerH * 0.40f,
                        ),
                        topLeft = Offset(innerLeft + 1.dp.toPx(), innerTop),
                        size = Size((innerW - 2.dp.toPx()).coerceAtLeast(0f), innerH * 0.40f),
                        cornerRadius = innerCorner,
                    )
                    // Light refraction Fresnel rim from liquidum lensRimDark (1.5, 0.5, 0.75)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = ((0.62f * rimIntensity) + 0.12f * stretch) * w),
                                Color.White.copy(alpha = 0.12f * w),
                                rimTintBright.copy(alpha = (0.42f + 0.14f * stretch) * w),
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
                    // Subtle optical height shadow (never a dark grey smear)
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.055f * w),
                        topLeft = Offset(leftPx, topPx + 1.5.dp.toPx()),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    // Delicate crystal lens interior: clear center so QWEA0 glass breathes cleanly
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.White.copy(alpha = (0.28f + 0.08f * stretch) * w),
                                0.46f to Color.White.copy(alpha = 0.08f * w),
                                1.0f to rimTintBright.copy(alpha = (0.07f + 0.06f * stretch) * w),
                            ),
                            startY = topPx,
                            endY = topPx + heightPx,
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    // Soft internal red caustic bounce refracted from the active tab icon
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                rimTintBright.copy(alpha = (0.09f + 0.07f * stretch) * w),
                                Color.Transparent,
                            ),
                            center = Offset(centerX, topPx + heightPx * 0.80f),
                            radius = max(widthPx * 0.54f, heightPx * 0.66f),
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                    )
                    // Top specular meniscus band
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (0.64f * rimIntensity) * w),
                                Color.White.copy(alpha = 0.06f * w),
                                Color.Transparent,
                            ),
                            startY = innerTop,
                            endY = innerTop + innerH * 0.36f,
                        ),
                        topLeft = Offset(innerLeft + 1.dp.toPx(), innerTop),
                        size = Size((innerW - 2.dp.toPx()).coerceAtLeast(0f), innerH * 0.36f),
                        cornerRadius = innerCorner,
                    )
                    // Crisp outer refraction edge hairline from liquidum pillLight (1.2, 1.1294, -0.2)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.52f * w),
                                Color(pillTone * 0.45f, pillTone * 0.45f, pillTone * 0.48f)
                                    .copy(alpha = 0.085f * w),
                            ),
                            startY = topPx,
                            endY = topPx + heightPx,
                        ),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(widthPx, heightPx),
                        cornerRadius = corner,
                        style = Stroke(width = 0.55.dp.toPx()),
                    )
                    // Chromatic inner Fresnel meniscus rim from liquidum lensRimLight (1.5, 0.4374, 1.125)
                    val bottomBounce = lerp(Color.White, rimTintBright, 0.38f)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = ((0.92f * rimIntensity) + 0.06f * stretch) * w),
                                Color.White.copy(alpha = 0.22f * w),
                                bottomBounce.copy(alpha = (0.62f + 0.18f * stretch) * w),
                            ),
                            start = Offset(leftPx, topPx),
                            end = Offset(leftPx + widthPx, topPx + heightPx),
                        ),
                        topLeft = Offset(innerLeft, innerTop),
                        size = Size(innerW, innerH),
                        cornerRadius = innerCorner,
                        style = Stroke(width = (1.10f + 0.25f * stretch).dp.toPx()),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = tabPillInsetDpForLayout()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { idx, tab ->
                val activeFrac = snapshot.activeFractions.getOrElse(idx) {
                    if (idx == snapshot.selectedIndex) 1f else 0f
                }.coerceIn(0f, 1f)
                val tinted = lerp(inactiveInk, activeTint, activeFrac)
                val iconScale = 1f + 0.05f * activeFrac
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Image(
                        painter = painters[idx],
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(tinted),
                        modifier = Modifier
                            .size(if (snapshot.showLabels) 21.dp else 24.dp)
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
}

private fun tabPillInsetDpForLayout() = TAB_BAR_INSET_DP.dp

