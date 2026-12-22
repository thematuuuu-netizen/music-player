package com.spike.glass.app.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.tracing.trace
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.spike.glass.app.data.AppSettingsState
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.LyricsCatalog
import com.spike.glass.app.data.Song
import com.spike.glass.app.glass.AnimatedHaloSurface
import com.spike.glass.app.glass.BatterySafeLiquidGlassView
import com.spike.glass.app.glass.LensScope
import com.spike.glass.app.glass.CAPSULE_HALO_IN_SPRING
import com.spike.glass.app.glass.CAPSULE_HALO_OUT_SPRING
import com.spike.glass.app.glass.CapsulePressHaloRenderer
import com.spike.glass.app.glass.LiquidumGlassButton
import com.spike.glass.app.glass.LiquidumPressIconButton
import com.spike.glass.app.glass.LocalGlassBackdrop
import com.spike.glass.app.glass.LocalGlassThemeEnv
import com.spike.glass.app.glass.Qwea0GlassConfigs
import com.spike.glass.app.glass.strictIconInk
import com.spike.glass.app.perf.AmbientClock
import com.spike.glass.app.perf.ambientTickNanos
import com.spike.glass.app.perf.rememberAmbientConsumer
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.player.AudioPlaybackController
import com.spike.glass.design.player.PaletteColorMath
import com.spike.glass.design.player.PauseColorMath
import com.spike.glass.design.player.PlaybackRateMath
import com.spike.glass.design.player.PlaybackTimeFormat
import com.spike.glass.design.physics.GlassPressPhysics
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.tokens.ArtworkScrimTokens
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.LyricsAnimStyle
import com.spike.glass.design.tokens.RepeatMode
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Pause-gradient ease duration (`§4`). The prompt mandates an ease but states no duration —
 * 450 ms is a CHOSEN constant, flagged as such; `FastOutSlowInEasing` is the standard ease.
 */
private const val NP_PAUSE_EASE_MS = 450

/**
 * Output damping for the Now Playing control capsule's `GlassPressPhysics` transform so it
 * stretches and drifts noticeably less on finger drag with the same spring feel.
 * (`GlassPressPhysics.kt` is outside the editable sources here; buttons are untouched.)
 */
private const val NP_CAPSULE_SCALE_RESPONSE = 0.40f
private const val NP_CAPSULE_DRIFT_RESPONSE = 0.40f

private const val NP_CAPSULE_ANGLE_DEG_PER_SEC = 28f
private const val NP_CAPSULE_HARMONY_EASE_MS = 550
private const val NP_CAPSULE_DEFAULT_HUE = 194f
private const val NP_CAPSULE_DEFAULT_SAT = 0.71f
/** `§4`: eases one gradient palette colour toward dark monochrome as the pause factor rises. */
private fun Color.pauseAdjusted(factor: Float): Color =
    if (factor <= 0f) {
        this
    } else {
        // toArgb() is Int; the math is Long ARGB — normalize and come back via Color(Int).
        Color(PauseColorMath.monoDarkenArgb(toArgb().toLong() and 0xFFFFFFFFL, factor).toInt())
    }

/** Pause mist alpha: reverse-synced to the same pauseFactor as [pauseAdjusted]. 0 while playing. */
private fun computePauseMistAlpha(pauseFactor: Float, dimmedBgTopColor: Color, textInk: Color): Float {
    val pf = pauseFactor.coerceIn(0f, 1f)
    if (pf <= 0.004f) return 0f
    if (textInk.luminance() >= 0.20f) return 0f
    val contrastShortfall = ((0.38f - dimmedBgTopColor.luminance()) / 0.32f).coerceIn(0f, 1f)
    return (pf * contrastShortfall).coerceIn(0f, 1f)
}

/** Soft diffuse white vapour under text only (no box/scrim/outline); skipped while playing. */
private fun Modifier.pauseMistUnderText(mistAlpha: Float): Modifier = this.drawBehind {
    trace("np.pauseMist") {
    val a = mistAlpha.coerceIn(0f, 1f)
    if (a <= 0.004f) return@drawBehind
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return@drawBehind
    fun drawVapourPuff(cx: Float, cy: Float, rx: Float, ry: Float, peakAlpha: Float) {
        withTransform({
            translate(left = cx, top = cy)
            scale(scaleX = rx, scaleY = ry, pivot = Offset.Zero)
        }) {
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to Color.White.copy(alpha = peakAlpha),
                        0.38f to Color.White.copy(alpha = peakAlpha * 0.52f),
                        0.72f to Color.White.copy(alpha = peakAlpha * 0.16f),
                        1.00f to Color.Transparent,
                    ),
                    center = Offset.Zero,
                    radius = 1f,
                ),
                radius = 1f,
                center = Offset.Zero,
            )
        }
    }
    drawVapourPuff(cx = w * 0.50f, cy = h * 0.62f, rx = w * 0.68f, ry = h * 0.92f, peakAlpha = a * 0.44f)
    drawVapourPuff(cx = w * 0.30f, cy = h * 0.56f, rx = w * 0.46f, ry = h * 0.72f, peakAlpha = a * 0.24f)
    drawVapourPuff(cx = w * 0.70f, cy = h * 0.56f, rx = w * 0.46f, ry = h * 0.72f, peakAlpha = a * 0.24f)
    }
}

private fun pauseMistTextShadow(mistAlpha: Float): Shadow? {
    val a = mistAlpha.coerceIn(0f, 1f)
    if (a <= 0.004f) return null
    return Shadow(color = Color.White.copy(alpha = a * 0.38f), offset = Offset(0f, 2f), blurRadius = 20f)
}

/**
 * Piecewise-linear monotonic mapping anchored so [defaultSpread] produces [defaultOut],
 * `0.15f` produces [minOut], and `1.50f` produces [maxOut].
 */
private fun mapSpreadAnchored(
    spread: Float,
    defaultSpread: Float,
    minOut: Float,
    defaultOut: Float,
    maxOut: Float,
): Float {
    val s = spread.coerceIn(0.15f, 1.50f)
    return if (s <= defaultSpread) {
        val t = ((s - 0.15f) / (defaultSpread - 0.15f).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
        minOut + (defaultOut - minOut) * t
    } else {
        val t = ((s - defaultSpread) / (1.50f - defaultSpread).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
        defaultOut + (maxOut - defaultOut) * t
    }
}

/** Applies realtime RenderEffect blur when `blurAmount > 0`; returns `this` unchanged when off. */
private fun Modifier.gradientBlur(blurAmount: Float, maxBlurDp: Float = 36f): Modifier {
    val b = blurAmount.coerceIn(0f, 1f)
    return if (b > 0.004f) {
        this.blur((b * maxBlurDp).dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
    } else {
        this
    }
}

private fun pixelCellSizeDp(pixelAmount: Float, maxCellDp: Float = 44f): Float {
    val p = pixelAmount.coerceIn(0f, 1f)
    if (p <= 0.004f) return 0f
    return (3f + p * p * (maxCellDp - 3f)).coerceAtLeast(3f)
}

private fun haloMaxBufferPxForPixel(pixelAmount: Float): Int {
    val p = pixelAmount.coerceIn(0f, 1f)
    return if (p > 0.004f) {
        (128f * (1f - p * 0.85f)).toInt().coerceIn(16, 128)
    } else {
        128
    }
}

private fun sampleColorStops(stops: Array<Pair<Float, Color>>, t: Float): Color {
    if (stops.isEmpty()) return Color.Transparent
    val clamped = t.coerceIn(0f, 1f)
    if (clamped <= stops.first().first) return stops.first().second
    if (clamped >= stops.last().first) return stops.last().second
    for (i in 0 until stops.lastIndex) {
        val (p0, c0) = stops[i]
        val (p1, c1) = stops[i + 1]
        if (clamped <= p1) {
            val span = (p1 - p0).coerceAtLeast(0.0001f)
            return lerp(c0, c1, ((clamped - p0) / span).coerceIn(0f, 1f))
        }
    }
    return stops.last().second
}

private fun cellDither(col: Int, row: Int): Float {
    val h = (col * 374761393 + row * 668265263) xor (col * row * 1274126177)
    return (((h ushr 8) and 0xFF) / 255f) - 0.5f
}

private class PixelBitmapCache {
    // Key of the last pixel field committed into [bitmap]. One Canvas draw pass is not
    // the only pass per frame (QWEA0 glass captures and screenshot replays re-execute
    // it with identical inputs), so identical inputs must not recompute up to
    // 128x192 samples + setPixels on every pass.
    var lastPixelKey: Long = Long.MIN_VALUE
    var cols: Int = 0
    var rows: Int = 0
    var pixels: IntArray = IntArray(0)
    var bitmap: Bitmap? = null
    var imageBitmap: ImageBitmap? = null

    fun ensure(targetCols: Int, targetRows: Int): Pair<IntArray, ImageBitmap> {
        val c = targetCols.coerceIn(1, 128)
        val r = targetRows.coerceIn(1, 192)
        if (bitmap == null || c != cols || r != rows) {
            cols = c
            rows = r
            pixels = IntArray(c * r)
            val bmp = Bitmap.createBitmap(c, r, Bitmap.Config.ARGB_8888)
            bitmap = bmp
            imageBitmap = bmp.asImageBitmap()
        }
        return pixels to imageBitmap!!
    }

    fun commit() {
        bitmap?.setPixels(pixels, 0, cols, 0, 0, cols, rows)
    }
}

private fun gradientPixelKey(
    w: Float,
    h: Float,
    cols: Int,
    rows: Int,
    p0: Float,
    p1: Float,
    p2: Float,
    p3: Float,
    p4: Float,
    stops: Array<Pair<Float, Color>>?,
): Long {
    var k = w.toBits().toLong()
    k = k * 31 + h.toBits()
    k = k * 31 + cols
    k = k * 31 + rows
    k = k * 31 + p0.toBits()
    k = k * 31 + p1.toBits()
    k = k * 31 + p2.toBits()
    k = k * 31 + p3.toBits()
    k = k * 31 + p4.toBits()
    k = k * 31 + (stops?.size ?: 0)
    if (stops != null) {
        for ((pos, color) in stops) {
            k = k * 31 + pos.toBits()
            k = k * 31 + color.value.toLong()
        }
    }
    return k
}

/**
 * Brush cache for the non-pixel gradient paths: `Brush.linearGradient/radialGradient`
 * built a fresh brush (and shader) on every draw pass of every capture. The cached
 * brush is reused only on an exact field-for-field match of stops + geometry.
 */
private class GradientBrushCache {
    private var lastStops: Array<Pair<Float, Color>>? = null
    private var lastP0 = 0f
    private var lastP1 = 0f
    private var lastP2 = 0f
    private var lastP3 = 0f
    private var brush: Brush? = null

    private fun matches(
        stops: Array<Pair<Float, Color>>,
        p0: Float, p1: Float, p2: Float, p3: Float,
    ): Boolean {
        val cachedStops = lastStops ?: return false
        if (brush == null) return false
        if (lastP0 != p0 || lastP1 != p1 || lastP2 != p2 || lastP3 != p3) return false
        if (cachedStops.size != stops.size) return false
        for (i in stops.indices) {
            if (cachedStops[i] != stops[i]) return false
        }
        return true
    }

    private fun store(
        stops: Array<Pair<Float, Color>>,
        p0: Float, p1: Float, p2: Float, p3: Float,
        fresh: Brush,
    ): Brush {
        lastStops = stops.copyOf()
        lastP0 = p0
        lastP1 = p1
        lastP2 = p2
        lastP3 = p3
        brush = fresh
        return fresh
    }

    fun linear(
        stops: Array<Pair<Float, Color>>,
        startX: Float, startY: Float, endX: Float, endY: Float,
    ): Brush {
        if (matches(stops, startX, startY, endX, endY)) return brush!!
        return store(
            stops, startX, startY, endX, endY,
            Brush.linearGradient(
                colorStops = stops,
                start = Offset(startX, startY),
                end = Offset(endX, endY),
            ),
        )
    }

    fun radial(
        stops: Array<Pair<Float, Color>>,
        centerX: Float, centerY: Float, radius: Float,
    ): Brush {
        if (matches(stops, centerX, centerY, radius, 0f)) return brush!!
        return store(
            stops, centerX, centerY, radius, 0f,
            Brush.radialGradient(
                colorStops = stops,
                center = Offset(centerX, centerY),
                radius = radius,
            ),
        )
    }
}

/**
 * Phase 4: same wall-clock phase formula as the angle provider but WITHOUT the trace section.
 * The capsule draw reads the tick twice per frame (traced angle provider + this mid-stop);
 * reusing the identical tick value untraced keeps exactly one `ambient.src.capsule` section
 * per tick (was ~2x tick rate: 718 updates / 4 s at a ~90/s tick, 2026-12-21 19:23 trace).
 * Call ONLY from the capsule draw-phase stops provider, same draw as the traced angle read.
 */
private fun ambientGradientPhaseRadAt(effectiveTickNs: Long, speed: Float): Float {
    val tSec = effectiveTickNs / 1_000_000_000.0
    return ((tSec * speed * 0.9) % (2.0 * PI)).toFloat()
}

/**
 * Phase 5 pure ping-pong angle for `NP_INNER_CAPSULE`: 0..360..0 with no wrap snap, as a
 * function of an EFFECTIVE tick time (real tick minus accumulated entry-freeze duration).
 * The caller supplies the tick read: traced via `ambientTickNanos` in steady state, or the
 * stored frozen effective tick during the sheet transition (no clock read, no subscription).
 */
private fun pingPongAngleDegAt(effectiveTickNs: Long, initialAngleDeg: Float, speed: Float): Float {
    val tSec = effectiveTickNs / 1_000_000_000.0
    val unfolded = (initialAngleDeg.toDouble() + tSec * speed * NP_CAPSULE_ANGLE_DEG_PER_SEC) % 720.0
    return (if (unfolded <= 360.0) unfolded else 720.0 - unfolded).toFloat()
}

/**
 * Phase 9 capsule gradient phase state (Helium rule kept): the phase time is ACCUMULATIVE
 * (phase += speed*dt per ambient tick, dt from tick-to-tick deltas) — never an absolute
 * clock read — so entry freeze, settle resume, and song changes cannot jump. Frozen while
 * the sheet translates; resumes rest+150 ms after settle with a 600 ms smoothstep speed
 * ramp; re-arms (delay only) on seek-drag/capsule-press; resets to 0 at exit completion.
 * [accumulatedPhaseNs] is snapshot state read only in draw-phase providers.
 */
private class CapsuleFreezeState {
    var transitioning: Boolean = false
    var accumulatedPhaseNs: Long by mutableLongStateOf(0L)
    var resumeAtTickNs: Long = 0L
}

private const val CAPSULE_RESUME_DELAY_NS = 150_000_000L
private const val CAPSULE_RESUME_RAMP_NS = 600_000_000L

private fun smoothstep01(x: Double): Double {
    val t = x.coerceIn(0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)
}

/**
 * Resolves scrim tint from HSV hue and saturation while preserving exact [baseColor] at
 * measured defaults (`hue == defaultHue`, `saturation == 0f`). Moving hue away from
 * [defaultHue] activates a visible tint so Hue always responds; raising saturation
 * monotonically scales both tint mix and HSV saturation.
 */
private fun resolveScrimColor(
    baseColor: Color,
    hue: Float,
    defaultHue: Float,
    saturation: Float,
    isDark: Boolean,
): Color {
    val normHue = normalizeHue(hue)
    val sat = saturation.coerceIn(0f, 1f)
    val hueDelta = kotlin.math.abs(((normHue - normalizeHue(defaultHue) + 540f) % 360f) - 180f)
    val hueAutoMix = (hueDelta / 18f).coerceIn(0f, 1f) * 0.50f
    val effectiveMix = (hueAutoMix + (1f - hueAutoMix) * sat).coerceIn(0f, 1f)
    if (effectiveMix <= 0.004f) return baseColor
    val hsvSat = (0.35f + 0.65f * sat).coerceIn(0f, 1f)
    val hsvVal = if (isDark) 0.85f else 0.70f
    return lerp(
        baseColor,
        Color.hsv(hue = normHue, saturation = hsvSat, value = hsvVal, alpha = 1f),
        effectiveMix,
    )
}

@Composable
private fun VerticalGradientSurface(
    colorStops: Array<Pair<Float, Color>>,
    blurAmount: Float,
    pixelAmount: Float,
    modifier: Modifier = Modifier,
    maxBlurDp: Float = 36f,
    maxCellDp: Float = 44f,
    angleDeg: Float = 90f,
    centerX: Float = 0.5f,
    centerY: Float = 0.5f,
    defaultCenterX: Float = 0.5f,
    defaultCenterY: Float = 0.5f,
) {
    val density = LocalDensity.current
    val pixelCache = remember { PixelBitmapCache() }
    val brushCache = remember { GradientBrushCache() }
    val clampedPixel = pixelAmount.coerceIn(0f, 1f)

    Box(modifier = modifier.gradientBlur(blurAmount, maxBlurDp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas
            val rad = angleDeg.toDouble() * PI / 180.0
            val dx = cos(rad).toFloat()
            val dy = sin(rad).toFloat()
            val span = (kotlin.math.abs(dx) * w + kotlin.math.abs(dy) * h).coerceAtLeast(1f)
            val baseStartX = w * 0.5f - dx * (span * 0.5f)
            val baseStartY = h * 0.5f - dy * (span * 0.5f)
            val shiftX = (centerX.coerceIn(0f, 1f) - defaultCenterX) * w
            val shiftY = (centerY.coerceIn(0f, 1f) - defaultCenterY) * h
            val shiftParallel = shiftX * dx + shiftY * dy
            val startX = baseStartX + shiftX
            val startY = baseStartY + shiftY
            val endX = baseStartX + dx * (span + shiftParallel)
            val endY = baseStartY + dy * (span + shiftParallel)
            if (clampedPixel > 0.004f) {
                val cellPx = (pixelCellSizeDp(clampedPixel, maxCellDp) * density.density).coerceAtLeast(2f)
                val cols = ceil(w / cellPx).toInt().coerceIn(1, 128)
                val rows = ceil(h / cellPx).toInt().coerceIn(1, 192)
                val (pixels, image) = pixelCache.ensure(cols, rows)
                val vx = endX - startX
                val vy = endY - startY
                val invLenSq = 1f / (vx * vx + vy * vy).coerceAtLeast(1f)
                val ditherAmt = 0.04f + 0.09f * clampedPixel
                val pixelKey = gradientPixelKey(w, h, pixelCache.cols, pixelCache.rows, startX, startY, endX, endY, clampedPixel, colorStops)
                if (pixelKey != pixelCache.lastPixelKey) trace("np.gradient.pixel.vertical") {
                    for (r in 0 until pixelCache.rows) {
                        val py = ((r + 0.5f) / pixelCache.rows.toFloat()) * h
                        val rowOffset = r * pixelCache.cols
                        for (c in 0 until pixelCache.cols) {
                            val px = ((c + 0.5f) / pixelCache.cols.toFloat()) * w
                            val baseT = ((px - startX) * vx + (py - startY) * vy) * invLenSq
                            val t = (baseT + cellDither(c, r) * ditherAmt).coerceIn(0f, 1f)
                            pixels[rowOffset + c] = sampleColorStops(colorStops, t).toArgb()
                        }
                    }
                    pixelCache.commit()
                    pixelCache.lastPixelKey = pixelKey
                }
                drawImage(
                    image = image,
                    dstSize = IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.None,
                )
            } else {
                drawRect(
                    brush = brushCache.linear(colorStops, startX, startY, endX, endY),
                )
            }
        }
    }
}

@Composable
private fun LinearGradientSurface(
    colorStops: Array<Pair<Float, Color>>,
    colorStopsProvider: (() -> Array<Pair<Float, Color>>)? = null,
    angleDeg: Float,
    spread: Float,
    blurAmount: Float,
    pixelAmount: Float,
    modifier: Modifier = Modifier,
    maxBlurDp: Float = 28f,
    maxCellDp: Float = 28f,
    angleDegProvider: (() -> Float)? = null,
    centerX: Float = 0.5f,
    centerY: Float = 0.5f,
    defaultCenterX: Float = 0.5f,
    defaultCenterY: Float = 0.5f,
) {
    val density = LocalDensity.current
    val pixelCache = remember { PixelBitmapCache() }
    val brushCache = remember { GradientBrushCache() }
    val clampedPixel = pixelAmount.coerceIn(0f, 1f)

    Box(modifier = modifier.gradientBlur(blurAmount, maxBlurDp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas
            val activeAngleDeg = angleDegProvider?.invoke() ?: angleDeg
            val rad = activeAngleDeg.toDouble() * PI / 180.0
            val dx = cos(rad).toFloat()
            val dy = sin(rad).toFloat()
            val halfSpan = (sqrt(w * w + h * h) * 0.5f * spread.coerceIn(0.15f, 1.5f)).coerceAtLeast(1f)
            val cx = w * (0.5f + (centerX - defaultCenterX))
            val cy = h * (0.5f + (centerY - defaultCenterY))
            // Phase 3: stops provider runs HERE, in draw — the shared tick is read only in draw.
            val drawStops = colorStopsProvider?.invoke() ?: colorStops
            if (clampedPixel > 0.004f) {
                val cellPx = (pixelCellSizeDp(clampedPixel, maxCellDp) * density.density).coerceAtLeast(2f)
                val cols = ceil(w / cellPx).toInt().coerceIn(1, 128)
                val rows = ceil(h / cellPx).toInt().coerceIn(1, 192)
                val (pixels, image) = pixelCache.ensure(cols, rows)
                val invSpan = 1f / (2f * halfSpan)
                val ditherAmt = 0.04f + 0.09f * clampedPixel
                val pixelKey = gradientPixelKey(w, h, pixelCache.cols, pixelCache.rows, cx, cy, halfSpan, activeAngleDeg, clampedPixel, drawStops)
                if (pixelKey != pixelCache.lastPixelKey) trace("np.gradient.pixel.linear") {
                    for (r in 0 until pixelCache.rows) {
                        val py = ((r + 0.5f) / pixelCache.rows.toFloat()) * h - cy
                        val rowOffset = r * pixelCache.cols
                        for (c in 0 until pixelCache.cols) {
                            val px = ((c + 0.5f) / pixelCache.cols.toFloat()) * w - cx
                            val rawT = (px * dx + py * dy + halfSpan) * invSpan
                            val t = (rawT + cellDither(c, r) * ditherAmt).coerceIn(0f, 1f)
                            pixels[rowOffset + c] = sampleColorStops(drawStops, t).toArgb()
                        }
                    }
                    pixelCache.commit()
                    pixelCache.lastPixelKey = pixelKey
                }
                drawImage(
                    image = image,
                    dstSize = IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.None,
                )
            } else {
                val center = Offset(cx, cy)
                val start = Offset(center.x - dx * halfSpan, center.y - dy * halfSpan)
                val end = Offset(center.x + dx * halfSpan, center.y + dy * halfSpan)
                drawRect(
                    brush = brushCache.linear(drawStops, start.x, start.y, end.x, end.y),
                )
            }
        }
    }
}

@Composable
private fun HaloPixelMosaicOverlay(
    pixelAmount: Float,
    modifier: Modifier = Modifier,
    maxCellDp: Float = 44f,
) {
    val clampedPixel = pixelAmount.coerceIn(0f, 1f)
    if (clampedPixel <= 0.004f) return
    val density = LocalDensity.current
    val pixelCache = remember { PixelBitmapCache() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val cellPx = (pixelCellSizeDp(clampedPixel, maxCellDp) * density.density).coerceAtLeast(2f)
        val cols = ceil(w / cellPx).toInt().coerceIn(1, 128)
        val rows = ceil(h / cellPx).toInt().coerceIn(1, 192)
        val (pixels, image) = pixelCache.ensure(cols, rows)
        val pixelKey = gradientPixelKey(w, h, pixelCache.cols, pixelCache.rows, clampedPixel, 0f, 0f, 0f, 0f, null)
        if (pixelKey != pixelCache.lastPixelKey) trace("np.halo.pixelMosaic") {
            for (r in 0 until pixelCache.rows) {
                val rowOffset = r * pixelCache.cols
                for (c in 0 until pixelCache.cols) {
                    val d = cellDither(c, r)
                    val shadeAlpha = (if (d >= 0f) d * 0.34f else (-d) * 0.40f) * clampedPixel
                    val shadeColor = if (d >= 0f) {
                        Color.White.copy(alpha = shadeAlpha.coerceIn(0f, 1f))
                    } else {
                        Color.Black.copy(alpha = shadeAlpha.coerceIn(0f, 1f))
                    }
                    pixels[rowOffset + c] = shadeColor.toArgb()
                }
            }
            pixelCache.commit()
            pixelCache.lastPixelKey = pixelKey
        }
        drawImage(
            image = image,
            dstSize = IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)),
            filterQuality = FilterQuality.None,
        )
        if (cellPx >= 8f && clampedPixel > 0.08f && pixelCache.cols <= 72 && pixelCache.rows <= 112) {
            val gridAlpha = (clampedPixel * 0.22f).coerceIn(0f, 0.24f)
            val gridColor = Color.Black.copy(alpha = gridAlpha)
            val stepX = w / pixelCache.cols.toFloat()
            val stepY = h / pixelCache.rows.toFloat()
            for (c in 1 until pixelCache.cols) {
                val x = c * stepX
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
            }
            for (r in 1 until pixelCache.rows) {
                val y = r * stepY
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }
        }
    }
}

@Composable
private fun HaloTintOverlay(
    cfg: GradientSectionConfig,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    maxCellDp: Float = 44f,
    richness: Float = 1f,
) {
    if (cfg.saturation <= 0.004f || cfg.intensity <= 0.004f) return
    val density = LocalDensity.current
    val pixelCache = remember { PixelBitmapCache() }
    val brushCache = remember { GradientBrushCache() }
    val clampedPixel = cfg.pixelSize.coerceIn(0f, 1f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val cx = w * cfg.centerX
        val cy = h * cfg.centerY
        val radius = (max(w, h) * 0.72f * cfg.spread.coerceIn(0.15f, 1.5f)).coerceAtLeast(1f)
        val peakAlpha = ((cfg.saturation * richness.coerceIn(0.5f, 1.5f)).coerceIn(0f, 1f) * cfg.intensity.coerceIn(0f, 1f) * 0.75f)
            .coerceIn(0f, 1f)
        val tintBase = Color.hsv(
            hue = normalizeHue(cfg.hue),
            saturation = (0.78f * richness.coerceIn(0.5f, 1.5f)).coerceIn(0f, 1f),
            value = if (isDark) 0.90f else 0.78f,
            alpha = 1f,
        )
        val midStop = (0.20f + cfg.softness * 0.55f).coerceIn(0.12f, 0.88f)
        val stops = arrayOf(
            0f to tintBase.copy(alpha = peakAlpha),
            midStop to tintBase.copy(alpha = peakAlpha * (0.28f + cfg.softness * 0.28f)),
            1f to tintBase.copy(alpha = 0f),
        )
        if (clampedPixel > 0.004f) {
            val cellPx = (pixelCellSizeDp(clampedPixel, maxCellDp) * density.density).coerceAtLeast(2f)
            val cols = ceil(w / cellPx).toInt().coerceIn(1, 128)
            val rows = ceil(h / cellPx).toInt().coerceIn(1, 192)
            val (pixels, image) = pixelCache.ensure(cols, rows)
            val ditherAmt = 0.04f + 0.09f * clampedPixel
            val pixelKey = gradientPixelKey(w, h, pixelCache.cols, pixelCache.rows, cx, cy, radius, clampedPixel, 0f, stops)
            if (pixelKey != pixelCache.lastPixelKey) trace("np.halo.tintPixel") {
                for (r in 0 until pixelCache.rows) {
                    val py = ((r + 0.5f) / pixelCache.rows.toFloat()) * h
                    val dy = py - cy
                    val rowOffset = r * pixelCache.cols
                    for (c in 0 until pixelCache.cols) {
                        val px = ((c + 0.5f) / pixelCache.cols.toFloat()) * w
                        val dx = px - cx
                        val rawT = sqrt(dx * dx + dy * dy) / radius
                        val t = (rawT + cellDither(c, r) * ditherAmt).coerceIn(0f, 1f)
                        pixels[rowOffset + c] = sampleColorStops(stops, t).toArgb()
                    }
                }
                pixelCache.commit()
                pixelCache.lastPixelKey = pixelKey
            }
            drawImage(
                image = image,
                dstSize = IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)),
                filterQuality = FilterQuality.None,
            )
        } else {
            drawRect(
                brush = brushCache.radial(stops, cx, cy, radius),
            )
        }
    }
}

enum class NowPlayingSheet {
    NONE,
    QUEUE,
    SLEEP_TIMER,
    AUDIO_SETTINGS,
    LYRICS_OPTIONS,
}

/**
 * Layer 0 (`backdropContentView`) backdrop & artwork/lyrics stage for Now Playing so that
 * Layer 1 (`glassOverlayView`) QWEA0 glass controls refract live Halo or static cover-palette
 * gradient cleanly (`KNOWN-BUGS.md` §18).
 *
 * - Cover present (`!showLyrics`): static blur-free vertical gradient from cover palette + sharp rounded square cover.
 * - Coverless or Lyrics open: animated `HALO_AGSL` (`<= 128px` render buffer, pauses when not playing/foreground).
 *
 * All Now Playing gradient sections read live settings from [LocalGradientTuningController]:
 * OFF = gradient actually skipped/not drawn, ON = drawn with live parameter overrides including
 * realtime `blurAmount`, `pixelAmount`, and `speed` (off = removed).
 */

@Composable
fun NowPlayingBackdropLayer(
    song: Song,
    resolvedCoverIndex: Int?,
    showLyrics: Boolean,
    player: AudioPlaybackController,
    settings: AppSettingsState,
    reduceMotion: Boolean,
    tokens: AppColorTokens,
    transitionProgressProvider: () -> Float,
    ambientClock: AmbientClock,
    leafFrozen: Boolean = false,
    // Staged preload: lyrics bind only at stage 3 (s3); earlier parked stages compose
    // the static leaf skeleton without the lyrics stage.
    preloadStage: Int = 3,
    onLeafStatus: ((songId: Int, ready: Boolean) -> Unit)? = null,
) {
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val gradCtrl = LocalGradientTuningController.current
    val isDark = themeEnv?.appearanceSnapshot?.isDark ?: true
    val isForeground = backdrop?.isForeground != false
    val isPlaying = player.playbackState == PlaybackUiState.PLAYING

    val coverBgCfg = gradCtrl?.configOf(GradientSectionId.NP_COVER_BG)
    val coverlessBgCfg = gradCtrl?.configOf(GradientSectionId.NP_COVERLESS_BG)
    val topScrimCfg = gradCtrl?.configOf(GradientSectionId.NP_TOP_SCRIM)
    val bottomScrimCfg = gradCtrl?.configOf(GradientSectionId.NP_BOTTOM_SCRIM)

    val coverSrc = remember(song.id, resolvedCoverIndex, settings.songCoverOverrides) {
        CoverLoader.resolvedCoverSource(song, settings.songCoverOverrides).let { src ->
            if (resolvedCoverIndex != null) src.copy(coverIndex = resolvedCoverIndex) else src
        }
    }
    val coverBitmap = CoverLoader.rememberCoverBitmap(coverSrc, 768)
    val coverPalette = CoverLoader.rememberCoverPalette(coverSrc, coverBitmap != null)
    val showHaloBackdrop = showLyrics || coverBitmap == null
    val isCoverReady = !showHaloBackdrop && coverBitmap != null && coverPalette != null

    val activeHaloCfg = coverlessBgCfg
    val bgHaloVisible = !isCoverReady &&
        (activeHaloCfg?.enabled ?: true) &&
        ((activeHaloCfg?.intensity ?: 1f) > 0.004f)

    // §4: ONE animated factor at rest when finished — pause eases ONLY the gradient palette
    // colours to dark monochrome and resume eases them back. No overlay exists above the
    // cover/text/icons/capsule; the gradient itself is never removed.
    val pauseFactor by animateFloatAsState(
        targetValue = if (isPlaying) 0f else 1f,
        animationSpec = tween(durationMillis = NP_PAUSE_EASE_MS, easing = FastOutSlowInEasing),
        label = "npPauseFade",
    )

    val coverBgEnabled = coverBgCfg?.enabled ?: true
    val coverBgStrength = coverBgCfg?.intensity ?: 1.0f
    val coverBgBlur = coverBgCfg?.blurAmount ?: 0f
    val coverBgPixel = coverBgCfg?.pixelSize ?: 0f

    val topScrimEnabled = showHaloBackdrop && (topScrimCfg?.enabled ?: true)
    val topScrimAlpha = topScrimCfg?.intensity ?: (
        if (isDark) {
            if (showHaloBackdrop) 0.85f else 0.42f
        } else {
            if (showHaloBackdrop) 0.46f else 0.22f
        }
    )
    val topScrimBlur = topScrimCfg?.blurAmount ?: 0f
    val topScrimPixel = topScrimCfg?.pixelSize ?: 0f

    val bottomScrimEnabled = showHaloBackdrop && (bottomScrimCfg?.enabled ?: true)
    val bottomScrimAlpha = bottomScrimCfg?.intensity ?: (
        if (isDark) {
            if (showHaloBackdrop) 0.88f else 0.48f
        } else {
            if (showHaloBackdrop) 0.52f else 0.26f
        }
    )
    val bottomScrimBlur = bottomScrimCfg?.blurAmount ?: 0f
    val bottomScrimPixel = bottomScrimCfg?.pixelSize ?: 0f

    val activeHaloBlur = activeHaloCfg?.blurAmount ?: 0f
    val activeHaloPixel = activeHaloCfg?.pixelSize ?: 0f


    // Phase 4/5: coverBg/top/bottomScrim `speed` settings are intentionally inert for the
    // NP background surfaces (static by design; config defaults unchanged).

    // Phase 4: background gradients (cover-bg, scrims, coverless halo) are STATIC by design —
    // the rotating gradient exists only on the big NP capsule. They draw once per song/state
    // change and never subscribe to the ambient tick (no tick consumers, no draw-phase tick
    // reads). The NP halo stepper is gone: haloPhase now advances only from the library
    // mini-player stepper, which is inactive while NP is open, so the speed-adjusted halo
    // phase below freezes at its accumulated value with zero snapshot writes.
    //
    // Backdrop invalidation likewise no longer rides the tick. Through the kept 33.3 ms gate
    // it fires only on real backdrop changes: throughout the sheet entry/exit transition
    // (forced captures, including while paused) and when the cover bitmap arrives. Steady
    // state emits zero backdrop.invalidateAll.
    // Phase 9: the entry-capture collector is DELETED — the sheet is co-moving, so NP
    // lenses sample this background correctly at any p (sample = L in sheet coords) and
    // recapture is frozen during translation. The settled edge survives only to time the
    // cover-arrival texture swap: if the cover lands mid-entry (cold decode), lenses keep
    // the fallback capture until settle, then recapture ENTRY scope once (clean capture).
    val currentTransitionProgress by rememberUpdatedState(transitionProgressProvider)
    var backdropSettled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        snapshotFlow { currentTransitionProgress() }.collect { p ->
            backdropSettled = p >= 0.999f
        }
    }
    LaunchedEffect(song.id, isCoverReady, backdropSettled) {
        if (isCoverReady && backdropSettled) {
            backdrop?.invalidateEntryLenses("coverArrivalSettled")
        }
    }

    // Phase 9(b): parked-leaf freeze + preload readiness report. While frozen, lyrics-sync
    // reads a position captured when parking began (no playback-driven recomposition
    // parked); readiness = final content for THIS song (cover decoded / coverless / lyrics).
    var frozenPosMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(leafFrozen, song.id) {
        if (leafFrozen) frozenPosMs = player.positionMs
    }
    // Coverless / terminally-missing art resolves immediately (never hangs to the 5 s
    // budget): reading coverMissingVersion subscribes this leaf to the terminal-miss flip.
    @Suppress("UNUSED_VARIABLE") val coverMissingVer = CoverLoader.coverMissingVersion.intValue
    val leafReadyNow = showLyrics || !coverSrc.hasArt ||
        CoverLoader.isKnownMissing(coverSrc) || isCoverReady
    LaunchedEffect(song.id, leafReadyNow) {
        onLeafStatus?.invoke(song.id, leafReadyNow)
    }

    // Phase 5: haloPhase cannot advance while NP is open (only the library mini stepper
    // steps it, inactive under the sheet), so the coverless halo phase is frozen at the
    // value it had when this song entered NP — no tick collector, no snapshot writes.
    val bgHaloPhase = remember(song.id) { player.haloPhase }

    val bgBase = Color(tokens.backgroundArgb)
    val strictInk = strictIconInk(isDark)
    val textInk = strictInk
    val subtextInk = strictInk.copy(alpha = 0.72f)
    val accent = Color(tokens.accentArgb)

    // Phase 2: entry animates with clip (expanding rounded shape) + translationY only.
    // The previous layer-alpha fade made every LiquidGlassLens backdrop-capture pass
    // allocate a full-screen saveLayer (26/frame during entry); at steady state the
    // layer is omitted entirely.
    // Phase 9: no graphicsLayer here — the NpSheet parent FrameLayout carries the sheet
    // translation (synchronous per animation frame) and the rounded-corner outline clip.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBase),
    ) {
        if (isCoverReady) {
            if (coverBgEnabled && coverBgStrength > 0.004f) {
                val baseTop = if (isDark) {
                    lerp(Color(coverPalette!!.second), bgBase, 0.22f)
                } else {
                    lerp(Color(coverPalette!!.second), bgBase, 0.42f)
                }
                val baseMid = if (isDark) {
                    lerp(Color(coverPalette.first), bgBase, 0.36f)
                } else {
                    lerp(Color(coverPalette.first), bgBase, 0.58f)
                }
                val bgFamilies = CoverLoader.rememberCapsulePalette(coverSrc, isCoverReady)
                val bgGradController = LocalGradientTuningController.current
                val autoColorDetect = bgGradController?.autoColorDetect ?: true
                val colorRichness = (bgGradController?.colorRichness ?: 1.0f).coerceIn(0.5f, 1.5f)
                val richBgColors = remember(bgFamilies, coverPalette, isDark, autoColorDetect, colorRichness) {
                    if (autoColorDetect) {
                        PaletteColorMath.computeCoverBackgroundGradientArgb(
                            families = bgFamilies,
                            fallbackPalette = coverPalette,
                            isDark = isDark,
                            richness = colorRichness,
                        )
                    } else if (isDark) {
                        Triple(0xFF222226L, 0xFF19191DL, 0xFF111114L)
                    } else {
                        Triple(0xFFDDDAD6L, 0xFFCFCBC7L, 0xFFE4E1DDL)
                    }
                }
                val richWashScale = if (autoColorDetect) (1.25f - colorRichness * 0.5f).coerceIn(0.35f, 1.15f) else 1f
                val richTop = lerp(Color(richBgColors.first), bgBase, (if (isDark) 0.04f else 0.05f) * richWashScale)
                val richMid = lerp(Color(richBgColors.second), bgBase, (if (isDark) 0.07f else 0.09f) * richWashScale)
                val bottomFade = if (coverBgCfg != null) {
                    val softnessDelta = (coverBgCfg.softness - 0.74f) * 0.65f
                    if (isDark) ((0.25f + softnessDelta) * richWashScale).coerceIn(0.05f, 0.90f)
                    else ((0.18f + softnessDelta) * richWashScale).coerceIn(0.05f, 0.85f)
                } else {
                    (if (isDark) 0.25f else 0.18f) * richWashScale
                }
                val richBottom = lerp(Color(richBgColors.third), bgBase, bottomFade)

                val tintMix = ((coverBgCfg?.saturation ?: 0f) * colorRichness).coerceIn(0f, 1f)
                val tintColor = if (tintMix > 0.004f && coverBgCfg != null) {
                    Color.hsv(
                        hue = normalizeHue(coverBgCfg.hue),
                        saturation = (0.74f * colorRichness).coerceIn(0f, 1f),
                        value = if (isDark) 0.86f else 0.76f,
                        alpha = 1f,
                    )
                } else {
                    null
                }
                val topColor = (if (tintColor != null) lerp(richTop, tintColor, tintMix) else richTop)
                    .pauseAdjusted(pauseFactor)
                    .copy(alpha = coverBgStrength)
                val midColor = (if (tintColor != null) lerp(richMid, tintColor, tintMix) else richMid)
                    .pauseAdjusted(pauseFactor)
                    .copy(alpha = coverBgStrength)
                val bottomColor = (if (tintColor != null) lerp(richBottom, tintColor, tintMix * 0.65f) else richBottom)
                    .pauseAdjusted(pauseFactor)
                    .copy(alpha = coverBgStrength)
                val baseMidStop = if (coverBgCfg != null) {
                    mapSpreadAnchored(
                        spread = coverBgCfg.spread,
                        // Keep pre-Phase-2 spread anchor so midStop mapping stays unchanged.
                        defaultSpread = 0.50f,
                        minOut = 0.10f,
                        defaultOut = 0.50f,
                        maxOut = 0.92f,
                    )
                } else {
                    0.50f
                }
                // Phase 4: static background — drawn once per song/state change, never per tick.
                VerticalGradientSurface(
                    colorStops = arrayOf(
                        0f to topColor,
                        baseMidStop to midColor,
                        1f to bottomColor,
                    ),
                    blurAmount = coverBgBlur,
                    pixelAmount = coverBgPixel,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else if (bgHaloVisible) {
            val baseHaloBrightness = 1.3f
            // Phase 9-fix Build 1: the NP coverless halo is STATIC for the whole session
            // (parked, entering, open, exiting) — brightness pinned at base*intensity and
            // bassLift 0, with NO player bass read at all. The bass values are stale under
            // NP (HaloFrameStepper only steps the mini coverless surface), so switching
            // frozen->stale at settle (leafFrozen flip) caused a one-frame uniform blink
            // ~0.5s after entry (trace 2026-12-22, d82f024). No timers/ramps/movement in
            // this build; slow movement is Build 2, deliberately separate. The mini-player
            // halo keeps its live bass behaviour untouched.
            val haloBrightness = baseHaloBrightness * (activeHaloCfg?.intensity ?: 1f)
            val haloBassLift = 0f
            val haloAlpha = (activeHaloCfg?.intensity ?: 1f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .gradientBlur(activeHaloBlur),
            ) {
                AnimatedHaloSurface(
                    phase = bgHaloPhase,
                    brightness = haloBrightness,
                    bassLift = haloBassLift,
                    reduceMotion = reduceMotion,
                    pauseFactor = pauseFactor,
                    maxBufferPx = haloMaxBufferPxForPixel(activeHaloPixel),
                    alphaScale = haloAlpha,
                    modifier = Modifier.fillMaxSize(),
                )
                if (activeHaloCfg != null) {
                    HaloTintOverlay(
                        cfg = activeHaloCfg,
                        isDark = isDark,
                        modifier = Modifier.fillMaxSize(),
                        richness = gradCtrl?.colorRichness ?: 1f,
                    )
                }
                if (activeHaloPixel > 0.004f) {
                    HaloPixelMosaicOverlay(
                        pixelAmount = activeHaloPixel,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Protective contrast scrim for top artist/title (NP_TOP_SCRIM)
        if (topScrimEnabled && topScrimAlpha > 0.004f) {
            val baseTopScrim = if (isDark) Color(ArtworkScrimTokens.SCRIM_TOP_ARGB) else bgBase
            val topScrimColor = if (topScrimCfg != null) {
                resolveScrimColor(
                    baseColor = baseTopScrim,
                    hue = topScrimCfg.hue,
                    defaultHue = GradientSectionId.NP_TOP_SCRIM.defaultHue,
                    saturation = (topScrimCfg.saturation * (gradCtrl?.colorRichness ?: 1f)).coerceIn(0f, 1f),
                    isDark = isDark,
                )
            } else {
                baseTopScrim
            }
            val topEnd = if (topScrimCfg != null) {
                mapSpreadAnchored(
                    spread = topScrimCfg.spread,
                    // Keep pre-Phase-2 spread anchor so topEnd mapping stays unchanged.
                    defaultSpread = 0.50f,
                    minOut = 0.10f,
                    defaultOut = 0.50f,
                    maxOut = 1.00f,
                )
            } else {
                0.50f
            }
            val topSoft = (topScrimCfg?.softness ?: 0.55f).coerceIn(0.10f, 0.95f)
            val baseTopMid = (topEnd * topSoft).coerceIn(0.02f, (topEnd - 0.02f).coerceAtLeast(0.02f))
            val topScrimTopColor = topScrimColor.copy(alpha = topScrimAlpha.coerceIn(0f, 1f))
            val topScrimMidColor = topScrimColor.copy(
                alpha = (topScrimAlpha * (0.25f + 0.35f * topSoft)).coerceIn(0f, 1f),
            )
            // Phase 4: static background — drawn once per song/state change, never per tick.
            VerticalGradientSurface(
                colorStops = arrayOf(
                    0f to topScrimTopColor,
                    baseTopMid to topScrimMidColor,
                    topEnd to Color.Transparent,
                ),
                blurAmount = topScrimBlur,
                pixelAmount = topScrimPixel,
                modifier = Modifier.fillMaxSize(),
                angleDeg = topScrimCfg?.angleDeg ?: GradientSectionId.NP_TOP_SCRIM.defaultAngleDeg,
                centerX = topScrimCfg?.centerX ?: GradientSectionId.NP_TOP_SCRIM.defaultCenterX,
                centerY = topScrimCfg?.centerY ?: GradientSectionId.NP_TOP_SCRIM.defaultCenterY,
                defaultCenterX = GradientSectionId.NP_TOP_SCRIM.defaultCenterX,
                defaultCenterY = GradientSectionId.NP_TOP_SCRIM.defaultCenterY,
            )
        }

        // Protective contrast scrim for bottom capsule (NP_BOTTOM_SCRIM)
        if (bottomScrimEnabled && bottomScrimAlpha > 0.004f) {
            val baseBottomScrim = if (isDark) Color(ArtworkScrimTokens.SCRIM_BOTTOM_ARGB) else bgBase
            val bottomScrimColor = if (bottomScrimCfg != null) {
                resolveScrimColor(
                    baseColor = baseBottomScrim,
                    hue = bottomScrimCfg.hue,
                    defaultHue = GradientSectionId.NP_BOTTOM_SCRIM.defaultHue,
                    saturation = (bottomScrimCfg.saturation * (gradCtrl?.colorRichness ?: 1f)).coerceIn(0f, 1f),
                    isDark = isDark,
                )
            } else {
                baseBottomScrim
            }
            val bottomHeight = if (bottomScrimCfg != null) {
                mapSpreadAnchored(
                    spread = bottomScrimCfg.spread,
                    // Keep pre-Phase-2 spread anchor so bottomHeight mapping stays unchanged.
                    defaultSpread = 0.50f,
                    minOut = 0.10f,
                    defaultOut = 0.50f,
                    maxOut = 1.00f,
                )
            } else {
                0.50f
            }
            val bottomStart = (1f - bottomHeight).coerceIn(0f, 0.90f)
            val bottomSoft = (bottomScrimCfg?.softness ?: 0.55f).coerceIn(0.10f, 0.95f)
            val baseBottomMid = (1f - bottomHeight * bottomSoft).coerceIn(
                (bottomStart + 0.02f).coerceAtMost(0.98f),
                0.98f,
            )
            val bottomScrimTopColor = bottomScrimColor.copy(alpha = bottomScrimAlpha.coerceIn(0f, 1f))
            val bottomScrimMidColor = bottomScrimColor.copy(
                alpha = (bottomScrimAlpha * (0.25f + 0.35f * bottomSoft)).coerceIn(0f, 1f),
            )
            // Phase 4: static background — drawn once per song/state change, never per tick.
            VerticalGradientSurface(
                // Stops in gradient-direction order so default 270 deg (upward) anchors opaque scrim at bottom.
                colorStops = arrayOf(
                    0f to bottomScrimTopColor,
                    (1f - baseBottomMid) to bottomScrimMidColor,
                    (1f - bottomStart) to Color.Transparent,
                ),
                blurAmount = bottomScrimBlur,
                pixelAmount = bottomScrimPixel,
                modifier = Modifier.fillMaxSize(),
                angleDeg = bottomScrimCfg?.angleDeg ?: GradientSectionId.NP_BOTTOM_SCRIM.defaultAngleDeg,
                centerX = bottomScrimCfg?.centerX ?: GradientSectionId.NP_BOTTOM_SCRIM.defaultCenterX,
                centerY = bottomScrimCfg?.centerY ?: GradientSectionId.NP_BOTTOM_SCRIM.defaultCenterY,
                defaultCenterX = GradientSectionId.NP_BOTTOM_SCRIM.defaultCenterX,
                defaultCenterY = GradientSectionId.NP_BOTTOM_SCRIM.defaultCenterY,
            )
        }

        // Centered 88%-width artwork card OR synced lyrics stage between top header and bottom capsule
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 84.dp, bottom = 278.dp),
        ) {
            if (showLyrics && preloadStage >= 3) {
                SyncedLyricsStage(
                    song = song,
                    positionMsProvider = { if (leafFrozen) frozenPosMs else player.positionMs },
                    fontScale = settings.lyricsFontScale,
                    animStyle = LyricsAnimStyle.fromId(settings.lyricsAnimStyleId),
                    reduceMotion = reduceMotion,
                    isDark = isDark,
                    accent = accent,
                    textColor = textInk,
                    subtextColor = subtextInk,
                    onSeekTo = { player.seekTo(it) },
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .fillMaxSize(),
                )
            } else {
                val cardSideDp = min(maxWidth.value * 0.88f, maxHeight.value)
                Box(
                    modifier = Modifier
                        .size(cardSideDp.dp)
                        .aspectRatio(1f)
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(22.dp),
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.18f),
                            spotColor = Color.Black.copy(alpha = if (isDark) 0.50f else 0.22f),
                        )
                        .clip(RoundedCornerShape(22.dp))
                        .border(
                            width = 0.75.dp,
                            color = strictInk.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(22.dp),
                        ),
                ) {
                    if (coverBitmap != null) {
                        Image(
                            bitmap = coverBitmap,
                            contentDescription = song.album,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Layer 1 (`glassOverlayView`) Now Playing chrome matching reference layout (`IMG_20261210_023205.jpg`
 * & `IMG_20261210_030156.jpg`):
 * - Top-left `CLEAR` Exit circle + top-center Artist & Title
 * - 88%-width `REGULAR` QWEA0 glass capsule: optional synced lyric line, top-right Heart,
 *   flanking-times Seekbar, 5 non-disc transport buttons (Shuffle, Prev, Play/Pause, Next, Repeat)
 * - Bottom-left `CLEAR` Lyrics circle + bottom-right `CLEAR` Music Settings circle
 */
@Composable
fun NowPlayingGlassOverlay(
    song: Song,
    resolvedTitle: String,
    resolvedArtist: String,
    resolvedCoverIndex: Int?,
    songCoverOverrides: Map<Int, Int>,
    isFavorite: Boolean,
    showLyrics: Boolean,
    onToggleLyrics: () -> Unit,
    onOpenSheet: (NowPlayingSheet) -> Unit,
    player: AudioPlaybackController,
    reduceMotion: Boolean,
    tokens: AppColorTokens,
    transitionProgressProvider: () -> Float,
    onCollapse: () -> Unit,
    onToggleFavorite: () -> Unit,
    ambientClock: AmbientClock,
    frozenLiveLeaves: Boolean = false,
    // Staged preload: NP lenses gated until stage 2 (s2 wires the backdrop), NP buttons
    // compose only at stage 3 (s3). Live sessions always run at 3.
    preloadStage: Int = 3,
) {
    val density = LocalDensity.current
    val font = LocalAppFontFamily.current
    val backdrop = LocalGlassBackdrop.current
    val themeEnv = LocalGlassThemeEnv.current
    val gradCtrl = LocalGradientTuningController.current
    val capsuleCfg = gradCtrl?.configOf(GradientSectionId.NP_INNER_CAPSULE)
    val reduceTransparency = themeEnv?.reduceTransparency ?: false
    val isDark = themeEnv?.appearanceSnapshot?.isDark ?: true
    val isForeground = backdrop?.isForeground != false
    val currentReduceMotion by rememberUpdatedState(reduceMotion)

    val strictInk = strictIconInk(isDark)
    val primaryInk = strictInk
    val secondaryInk = strictInk.copy(alpha = 0.74f)

    val isPlaying = player.playbackState == PlaybackUiState.PLAYING
    var scrubbingProgress by remember { mutableStateOf<Float?>(null) }
    // Same tween/easing as backdrop pauseFactor so mist crossfades in reverse sync with pause dim.
    val pauseMistFactor by animateFloatAsState(
        targetValue = if (isPlaying) 0f else 1f,
        animationSpec = tween(durationMillis = NP_PAUSE_EASE_MS, easing = FastOutSlowInEasing),
        label = "npPauseMist",
    )

    val capsuleBlur = capsuleCfg?.blurAmount ?: 0f
    val capsulePixel = capsuleCfg?.pixelSize ?: 0f
    val capsuleSpeed = capsuleCfg?.speed ?: 0f
    // Phase 9: settled-edge flag (collected below) gating the tick consumer.
    var sheetHome by remember { mutableStateOf(false) }
    // Phase 3: capsule gradient phase + ping-pong angle ride the shared tick, read only in
    // the draw-phase providers at the LinearGradientSurface below. Consumer requires playing
    // (paused surface freezes at its last phase; ticks/s = 0 while paused).
    // Phase 9: consumer only while the sheet is (nearly) home — parked sheets at p~0 must
    // never tick/draw (0/s acceptance); the phase loop below gates on the same condition.
    val capsuleAmbientActive = capsuleCfg != null &&
        capsuleCfg.enabled &&
        capsuleCfg.intensity > 0.004f &&
        capsuleSpeed > 0.004f &&
        isPlaying &&
        !reduceMotion &&
        isForeground &&
        sheetHome
    rememberAmbientConsumer(
        ambientClock,
        "capsule",
        capsuleAmbientActive,
    )
    // (Overlay presence itself is gated on progress > 0.001 in MainActivity composition —
    // no composition read of the raw progress value here.)

    // Phase 9 entry handling, collected off-composition from the spring value: gradient
    // freeze edges only (emerge/quarter gates deleted — buttons are stuck to the sheet).
    val capsuleFreeze = remember { CapsuleFreezeState() }
    val currentTransition by rememberUpdatedState(transitionProgressProvider)
    LaunchedEffect(ambientClock, capsuleFreeze) {
        var wasTransitioning = false
        snapshotFlow { currentTransition() }.collect { p ->
            sheetHome = p >= 0.999f
            val transitioning = p > 0.001f && p < 0.999f
            if (transitioning && !wasTransitioning) {
                capsuleFreeze.transitioning = true
            } else if (!transitioning && wasTransitioning) {
                capsuleFreeze.transitioning = false
                // Resume rest+150 ms after settle; speed ramps in the tick loop below.
                capsuleFreeze.resumeAtTickNs = ambientClock.tickNanos + CAPSULE_RESUME_DELAY_NS
            }
            if (p <= 0.001f) {
                // Exit completed (or parked): reset accumulative phase + ramp (spec: reset exit).
                capsuleFreeze.accumulatedPhaseNs = 0L
                capsuleFreeze.resumeAtTickNs = 0L
            }
            wasTransitioning = transitioning
        }
    }
    val coverSrc = remember(song.id, resolvedCoverIndex, songCoverOverrides) {
        CoverLoader.resolvedCoverSource(song, songCoverOverrides).let { src ->
            if (resolvedCoverIndex != null) src.copy(coverIndex = resolvedCoverIndex) else src
        }
    }
    val haloCapsuleFamilies = remember {
        listOf(
            PaletteColorMath.CapsuleHueFamily(0xFFFF5005L, 0.45f),
            PaletteColorMath.CapsuleHueFamily(0xFFDBBA95L, 0.30f),
            PaletteColorMath.CapsuleHueFamily(0xFFD0BCE1L, 0.25f),
        )
    }
    val coverPalette = CoverLoader.rememberCoverPalette(coverSrc, coverSrc.hasArt && !showLyrics)
    val coverCapsuleFamilies = CoverLoader.rememberCapsulePalette(coverSrc, coverSrc.hasArt && !showLyrics)
    val isHaloBg = showLyrics || !coverSrc.hasArt
    val capsuleGradController = LocalGradientTuningController.current
    val autoColorDetect = capsuleGradController?.autoColorDetect ?: true
    val colorRichness = (capsuleGradController?.colorRichness ?: 1.0f).coerceIn(0.5f, 1.5f)
    val targetCapsuleFamilies = if (isHaloBg) haloCapsuleFamilies else coverCapsuleFamilies
    val coverBgPrimaryArgb = remember(coverCapsuleFamilies, coverPalette, isDark, autoColorDetect, colorRichness) {
        if (autoColorDetect && (coverCapsuleFamilies != null || coverPalette != null)) {
            PaletteColorMath.computeCoverBackgroundGradientArgb(
                families = coverCapsuleFamilies,
                fallbackPalette = coverPalette,
                isDark = isDark,
                richness = colorRichness,
            ).first
        } else {
            null
        }
    }
    val pauseMistAlpha = computePauseMistAlpha(
        pauseFactor = pauseMistFactor,
        dimmedBgTopColor = (coverBgPrimaryArgb?.let { Color(it) } ?: Color(tokens.backgroundArgb))
            .pauseAdjusted(pauseMistFactor),
        textInk = primaryInk,
    )
    val targetBgDominantArgb = if (isHaloBg) 0xFFDBBA95L else coverBgPrimaryArgb
    var heldCapsuleFamilies by remember { mutableStateOf(targetCapsuleFamilies) }
    var heldBgDominantArgb by remember { mutableStateOf(targetBgDominantArgb) }
    LaunchedEffect(targetCapsuleFamilies, targetBgDominantArgb) {
        if (targetCapsuleFamilies != null) {
            heldCapsuleFamilies = targetCapsuleFamilies
        }
        if (targetBgDominantArgb != null) {
            heldBgDominantArgb = targetBgDominantArgb
        }
    }
    val effectiveCapsuleFamilies = targetCapsuleFamilies ?: heldCapsuleFamilies
    val effectiveBgDominantArgb = targetBgDominantArgb ?: heldBgDominantArgb
    val capsuleHarmonyBaseColor = remember(
        effectiveCapsuleFamilies,
        effectiveBgDominantArgb,
        capsuleCfg?.hue,
        capsuleCfg?.saturation,
        isDark,
        autoColorDetect,
        colorRichness,
    ) {
        val baseHsl = if (autoColorDetect && effectiveCapsuleFamilies != null) {
            PaletteColorMath.computeCapsuleHarmonyHslV2(
                families = effectiveCapsuleFamilies,
                backgroundDominantArgb = effectiveBgDominantArgb,
                isDark = isDark,
            )
        } else {
            PaletteColorMath.capsuleAchromaticFallbackHsl(isDark)
        }
        val hueOffset = (capsuleCfg?.hue ?: NP_CAPSULE_DEFAULT_HUE) - NP_CAPSULE_DEFAULT_HUE
        val satGain = ((capsuleCfg?.saturation ?: NP_CAPSULE_DEFAULT_SAT) / NP_CAPSULE_DEFAULT_SAT * colorRichness)
            .coerceIn(0f, 1.5f)
        Color.hsl(
            hue = PaletteColorMath.wrapHueDegrees((baseHsl.hueDegrees + hueOffset).toDouble()),

            saturation = (baseHsl.saturation * satGain).coerceIn(0f, 1f),
            lightness = baseHsl.lightness.coerceIn(0f, 1f),
            alpha = 1f,
        )
    }
    val animatedCapsuleBaseColor by animateColorAsState(
        targetValue = capsuleHarmonyBaseColor,
        animationSpec = if (reduceMotion) snap() else tween(NP_CAPSULE_HARMONY_EASE_MS, easing = FastOutSlowInEasing),
        label = "npCapsuleHarmonyColor",
    )

    // Phase 9(b): parked live-leaf freeze — seek/time/lyrics-sync read a position captured
    // when parking began (0/s parked draws); ENTERING frame 0 unfreezes to live values.
    var frozenPositionMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(frozenLiveLeaves) {
        if (frozenLiveLeaves) frozenPositionMs = player.positionMs
    }
    val livePositionMs: () -> Long = { if (frozenLiveLeaves) frozenPositionMs else player.positionMs }

    val lyricsLines = LyricsCatalog.rememberLinesFor(song)
    val activeLyricIndex by remember(lyricsLines) {
        derivedStateOf { LyricsCatalog.activeLineIndex(lyricsLines, livePositionMs()) }
    }
    val activeLyricLine = if (lyricsLines.isNotEmpty()) {
        lyricsLines.getOrNull(activeLyricIndex.coerceAtLeast(0))?.text
    } else {
        null
    }

    // Liquidum `GlassPressPhysics` on the Now Playing REGULAR capsule
    val capsulePress = remember { GlassPressPhysics(360.0, 210.0) }
    capsulePress.reduceMotion = reduceMotion
    var capsuleTicker by remember { mutableStateOf(false) }
    var capsuleTick by remember { mutableIntStateOf(0) }
    var capsuleHeightPx by remember { mutableIntStateOf(0) }
    var npCapsuleGlassRef by remember { mutableStateOf<BatterySafeLiquidGlassView?>(null) }

    val haloScope = rememberCoroutineScope()
    val capsuleHaloProgress = remember { Animatable(0f, 0.001f).apply { updateBounds(0f, 1f) } }
    val capsuleHaloRenderer = remember { CapsulePressHaloRenderer() }
    var capsuleHaloDownPos by remember { mutableStateOf(Offset.Zero) }
    var capsuleHaloPos by remember { mutableStateOf(Offset.Zero) }
    var capsuleHaloDragDist by remember { mutableFloatStateOf(0f) }

    DisposableEffect(backdrop, npCapsuleGlassRef) {
        val view = npCapsuleGlassRef
        if (backdrop != null && view != null) {
            backdrop.registerGlassView(view)
        }
        onDispose {
            if (backdrop != null && view != null) {
                backdrop.unregisterGlassView(view)
            }
        }
    }

    DisposableEffect(backdrop, capsuleTicker) {
        val endMotion = if (capsuleTicker) {
            backdrop?.beginAnimationMotion(scope = LensScope.ENTRY)
        } else null
        onDispose { endMotion?.invoke() }
    }

    // Phase 9 accumulative phase advance (HaloFrameStepper tick pattern): phase += dt*ramp
    // per ambient tick, ONLY while fully open (p>=0.999 — parked sheets never advance or
    // redraw), frozen during translation/drag/press (re-arm extends the resume delay).
    val capsuleGradientActive = capsuleCfg != null &&
        capsuleCfg.enabled &&
        capsuleCfg.intensity > 0.004f &&
        capsuleSpeed > 0.004f &&
        isPlaying &&
        isForeground
    LaunchedEffect(capsuleGradientActive, ambientClock, capsuleFreeze) {
        if (!capsuleGradientActive) return@LaunchedEffect
        var lastTickNs = ambientClock.tickNanos
        while (isActive) {
            val tickNs = snapshotFlow { ambientClock.tickNanos }.first { it != lastTickNs }
            val dtNs = (tickNs - lastTickNs).coerceIn(0L, 100_000_000L)
            lastTickNs = tickNs
            if (scrubbingProgress != null || capsuleTicker) {
                capsuleFreeze.resumeAtTickNs = tickNs + CAPSULE_RESUME_DELAY_NS
            }
            if (!capsuleFreeze.transitioning &&
                scrubbingProgress == null &&
                !capsuleTicker &&
                currentTransition() >= 0.999f
            ) {
                val sinceResume = tickNs - capsuleFreeze.resumeAtTickNs
                if (sinceResume >= 0L) {
                    val ramp = smoothstep01(sinceResume / CAPSULE_RESUME_RAMP_NS.toDouble())
                    capsuleFreeze.accumulatedPhaseNs += (dtNs * ramp).toLong()
                }
            }
        }
    }

    LaunchedEffect(capsuleTicker) {
        if (!capsuleTicker) return@LaunchedEffect
        var lastNs = 0L
        while (capsuleTicker) {
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 1.0 / 60.0 else ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                lastNs = ns
                val active = capsulePress.tick(dt)
                capsuleTick++
                if (!active) {
                    capsuleTicker = false
                }
            }
        }
    }

    // Phase 9: no graphicsLayer here — the NpSheet parent carries translation + outline clip.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 1. Top Region: White Circle (`Exit` CLEAR) + Purple/Blue Ovals (Artist & Title centered)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
            // Phase 9: buttons are stuck to sheet positions — no emerge scale, no
            // quarter composition gate (composed with the sheet, parked or open).
            Box(
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                if (preloadStage >= 3) {
                LiquidumGlassButton(
                    pressLight = true,
                    backdropSourceOverride = backdrop?.entryLensSource,
                    sceneTick = backdrop?.npSceneTick,
                    entryLensKey = "np.exit",
                    entryProgressProvider = transitionProgressProvider,
                    icon = AppIcons.ChevronDown,
                    contentDescription = "Exit Now Playing",
                    buttonWidth = 48.dp,
                    buttonHeight = 48.dp,
                    iconSize = 20.dp,
                    tintOverride = strictInk,
                    onClick = onCollapse,
                )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 58.dp)
                    .pauseMistUnderText(pauseMistAlpha),
            ) {
                BasicText(
                    text = resolvedArtist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = secondaryInk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        shadow = pauseMistTextShadow(pauseMistAlpha),
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                BasicText(
                    text = resolvedTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = primaryInk,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        shadow = pauseMistTextShadow(pauseMistAlpha),
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // 2. Middle-Bottom 88% Width REGULAR QWEA0 Glass Capsule
        @Suppress("UNUSED_VARIABLE")
        val cTick = capsuleTick
        // Phase 9-fix: NP capsule rides npSceneTick (session-only), never sceneDrawTick —
        // library scroll must not recompose the parked sheet.
        @Suppress("UNUSED_VARIABLE")
        val sceneVer = backdrop?.npSceneTick?.intValue ?: 0
        // Phase 8: snapshot read so entryLensSource flips (tap arm / NP-close release)
        // recompose this scope and the capsule update below re-resolves its source.
        @Suppress("UNUSED_VARIABLE") val entrySrc = backdrop?.entryLensSource
        val pxPerDp = density.density
        val pressSx = 1f + (capsulePress.scaleX - 1f) * NP_CAPSULE_SCALE_RESPONSE
        val pressSy = 1f + (capsulePress.scaleY - 1f) * NP_CAPSULE_SCALE_RESPONSE
        val pressDx = capsulePress.driftXDp * NP_CAPSULE_DRIFT_RESPONSE * pxPerDp
        val pressDy = capsulePress.driftYDp * NP_CAPSULE_DRIFT_RESPONSE * pxPerDp

        Box(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .onSizeChanged {
                    capsuleHeightPx = it.height
                    capsulePress.setSize((it.width / pxPerDp).toDouble(), (it.height / pxPerDp).toDouble())
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val d = density.density
                        capsulePress.pointerDown(down.position.x.toDouble() / d, down.position.y.toDouble() / d)
                        capsuleTicker = true
                        capsuleHaloDownPos = down.position
                        capsuleHaloPos = down.position
                        capsuleHaloDragDist = 0f
                        haloScope.launch {
                            if (currentReduceMotion) capsuleHaloProgress.snapTo(1f)
                            else capsuleHaloProgress.animateTo(1f, CAPSULE_HALO_IN_SPRING)
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                capsulePress.pointerUp()
                                haloScope.launch {
                                    if (currentReduceMotion) capsuleHaloProgress.snapTo(0f)
                                    else capsuleHaloProgress.animateTo(0f, CAPSULE_HALO_OUT_SPRING)
                                }
                                break
                            } else {
                                capsulePress.pointerMove(
                                    change.position.x.toDouble() / d,
                                    change.position.y.toDouble() / d,
                                )
                                capsuleHaloPos = change.position
                                capsuleHaloDragDist = hypot(
                                    change.position.x - capsuleHaloDownPos.x,
                                    change.position.y - capsuleHaloDownPos.y,
                                )
                            }
                        }
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = pressSx
                        scaleY = pressSy
                        translationX = pressDx
                        translationY = pressDy
                    }
                    .shadow(
                        elevation = 14.dp,
                        shape = RoundedCornerShape(28.dp),
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = if (isDark) 0.34f else 0.16f),
                        spotColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.22f),
                    ),
            )

            AndroidView(
                factory = { ctx ->
                    BatterySafeLiquidGlassView(ctx).also {
                        it.lensTraceGroup = "np"
                        it.lensScopeEntry = true
                        npCapsuleGlassRef = it
                        it.entryLensKey = "np.capsule"
                        it.entryProgressProvider = transitionProgressProvider
                    }
                },
                update = { glassView ->
                    npCapsuleGlassRef = glassView
                    // Phase 9: source is ALWAYS the co-moving NP leaf (no swap at settle);
                    // fallback to the live backdrop only while the sheet host is absent.
                    // Staged preload s1: lens gated (no source → no capture) until stage 2
                    // wires the co-moving leaf; from s2 the source is always the leaf.
                    val npSource = if (preloadStage >= 2) {
                        backdrop?.entryLensSource ?: backdrop?.backdropView
                    } else {
                        null
                    }
                    glassView.lensScopeEntry = true
                    glassView.entryLensKey = "np.capsule"
                    glassView.entryProgressProvider = transitionProgressProvider
                    val cfg = Qwea0GlassConfigs.configKey(
                        shortSidePx = capsuleHeightPx.toFloat().coerceAtLeast(120f),
                        isDark = isDark,
                        reduceTransparency = reduceTransparency,
                        isForeground = backdrop?.isForeground ?: true,
                        isDynamic = backdrop?.isDynamicActive ?: false,
                        backdropSource = npSource,
                    )
                    if (glassView.appliedConfigKey != cfg) {
                        glassView.appliedConfigKey = cfg
                        Qwea0GlassConfigs.applyRegularCapsule(
                            view = glassView,
                            shortSidePx = capsuleHeightPx.toFloat().coerceAtLeast(120f),
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            isForeground = backdrop?.isForeground ?: true,
                            isDynamic = backdrop?.isDynamicActive ?: false,
                            backdropSource = npSource,
                        )
                        glassView.cornerRadius = 28f * pxPerDp
                        glassView.invalidate()
                    }
                    glassView.scaleX = pressSx
                    glassView.scaleY = pressSy
                    glassView.translationX = pressDx
                    glassView.translationY = pressDy
                },
                modifier = Modifier.matchParentSize(),
            )

            // NP_CAPSULE gradient overlay: OFF = not drawn, ON = live angle/span/sheen/hue/sat/opacity + blur/pixel/speed
            if (capsuleCfg != null && capsuleCfg.enabled && capsuleCfg.intensity > 0.004f) {
                val baseCol = animatedCapsuleBaseColor.copy(alpha = capsuleCfg.intensity.coerceIn(0f, 1f))
                val sheenBase = lerp(baseCol, Color.White, (0.28f * capsuleCfg.softness).coerceIn(0f, 0.5f))
                val baseMidStop = (0.26f + capsuleCfg.softness * 0.44f).coerceIn(0.12f, 0.88f)
                val sheenColor = sheenBase.copy(
                    alpha = (capsuleCfg.intensity * (0.34f + capsuleCfg.softness * 0.30f)).coerceIn(0f, 1f),
                )
                val tailColor = baseCol.copy(
                    alpha = (capsuleCfg.intensity * 0.10f * capsuleCfg.softness).coerceIn(0f, 1f),
                )
                // Phase 3: moving mid-stop + ping-pong angle computed in draw from the shared tick.
                LinearGradientSurface(
                    colorStops = arrayOf(
                        0f to baseCol,
                        baseMidStop to sheenColor,
                        1f to tailColor,
                    ),
                    colorStopsProvider = if (capsuleSpeed > 0.004f) {
                        {
                            // Phase 9: untraced accumulative-phase read (the angle provider
                            // owns the one traced read); constant while frozen/parked.
                            val effTick = capsuleFreeze.accumulatedPhaseNs
                            val m = (baseMidStop + sin(ambientGradientPhaseRadAt(effTick, capsuleSpeed)) * 0.14f)
                                .coerceIn(0.08f, 0.92f)
                            arrayOf(0f to baseCol, m to sheenColor, 1f to tailColor)
                        }
                    } else {
                        null
                    },
                    angleDeg = capsuleCfg.angleDeg,
                    spread = capsuleCfg.spread,
                    blurAmount = capsuleBlur,
                    pixelAmount = capsulePixel,
                    centerX = capsuleCfg.centerX,
                    centerY = capsuleCfg.centerY,
                    defaultCenterX = 0.46f,
                    defaultCenterY = 0.42f,
                    maxBlurDp = 28f,
                    maxCellDp = 28f,
                    angleDegProvider = if (capsuleSpeed > 0.004f) {
                        {
                            // Phase 9: traced accumulative-phase read (marker kept). Frozen
                            // during translation (no advance), ramped resume after settle.
                            trace("ambient.src.capsule") {
                                pingPongAngleDegAt(
                                    capsuleFreeze.accumulatedPhaseNs,
                                    capsuleCfg.angleDeg,
                                    capsuleSpeed,
                                )
                            }
                        }
                    } else {
                        null
                    },
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            scaleX = pressSx
                            scaleY = pressSy
                            translationX = pressDx
                            translationY = pressDy
                            shape = RoundedCornerShape(28.dp)
                            clip = true
                        },
                )
            }

            // Crisp unblurred press halo overlay
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = pressSx
                        scaleY = pressSy
                        translationX = pressDx
                        translationY = pressDy
                        shape = RoundedCornerShape(28.dp)
                        clip = true
                    }
                    .drawBehind {
                        val p = capsuleHaloProgress.value.coerceIn(0f, 1f)
                        if (p > 0.001f) {
                            capsuleHaloRenderer.draw(
                                scope = this,
                                cornerRadiusPx = 28f * pxPerDp,
                                position = capsuleHaloPos,
                                dragDistancePx = capsuleHaloDragDist,
                                isDark = isDark,
                                progress = p,
                            )
                        }
                    },
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = pressSx
                        scaleY = pressSy
                        translationX = pressDx
                        translationY = pressDy
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                // Capsule Top Row: Teal oval (optional centered synced lyric line) + Yellow circle (Heart top-right)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 44.dp),
                ) {
                    if (activeLyricLine != null) {
                        // §5 compact real lyric: current line only, small, never multi-line fill.
                        BasicText(
                            text = activeLyricLine,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = font,
                                color = primaryInk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                lineHeight = 15.sp,
                            ),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 46.dp),
                        )
                    }
                    Box(modifier = Modifier.align(Alignment.TopEnd)) {
                        if (preloadStage >= 3) {
                        LiquidumGlassButton(
                            pressLight = true,
                            backdropSourceOverride = backdrop?.entryLensSource,
                    sceneTick = backdrop?.npSceneTick,
                            entryLensKey = "np.like",
                            entryProgressProvider = transitionProgressProvider,
                            icon = if (isFavorite) AppIcons.Heart else AppIcons.HeartOutline,
                            contentDescription = if (isFavorite) "Unlike" else "Like",
                            buttonWidth = 48.dp,
                            buttonHeight = 48.dp,
                            iconSize = 20.dp,
                            tintOverride = strictInk.copy(alpha = if (isFavorite) 1f else 0.70f),
                            onClick = onToggleFavorite,
                        )
                        }
                    }
                }

                // Capsule Middle Row: Flanking elapsed time | Interactive Seekbar | Duration
                val durationMs = player.durationMs.coerceAtLeast(1L)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    NowPlayingElapsedTimeText(
                        durationMs = durationMs,
                        scrubbingProgress = scrubbingProgress,
                        positionSecondsProvider = { livePositionMs() / 1000L },
                        color = secondaryInk,
                        modifier = Modifier.widthIn(min = 42.dp),
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                            .padding(horizontal = 8.dp)
                            .pointerInput(durationMs) {
                                detectTapGestures { offset ->
                                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    player.seekTo((frac * durationMs).toLong())
                                }
                            }
                            .pointerInput(durationMs) {
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        scrubbingProgress = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        scrubbingProgress = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    },
                                    onDragEnd = {
                                        scrubbingProgress?.let { frac -> player.seekTo((frac * durationMs).toLong()) }
                                        scrubbingProgress = null
                                    },
                                    onDragCancel = {
                                        scrubbingProgress = null
                                    },
                                )
                            },
                    ) {
                        Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
                            val liveProgress = (livePositionMs().toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                            val shownProgress = scrubbingProgress ?: liveProgress
                            val trackY = size.height * 0.5f
                            val trackH = 4.dp.toPx()
                            drawRoundRect(
                                color = primaryInk.copy(alpha = 0.28f),
                                topLeft = Offset(0f, trackY - trackH * 0.5f),
                                size = Size(size.width, trackH),
                                cornerRadius = CornerRadius(trackH * 0.5f),
                            )
                            val activeW = size.width * shownProgress
                            drawRoundRect(
                                color = primaryInk,
                                topLeft = Offset(0f, trackY - trackH * 0.5f),
                                size = Size(activeW, trackH),
                                cornerRadius = CornerRadius(trackH * 0.5f),
                            )
                            val thumbR = if (scrubbingProgress != null) 6.5.dp.toPx() else 4.5.dp.toPx()
                            drawCircle(
                                color = primaryInk,
                                radius = thumbR,
                                center = Offset(
                                    activeW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR)),
                                    trackY,
                                ),
                            )
                        }
                    }
                    BasicText(
                        text = PlaybackTimeFormat.formatDurationMs(durationMs),
                        style = TextStyle(
                            fontFamily = font,
                            color = secondaryInk,
                            fontSize = 12.sp,
                            textAlign = TextAlign.End,
                        ),
                        modifier = Modifier.widthIn(min = 42.dp),
                    )
                }

                // Capsule Bottom Row: 5 glass-less transport icons (Red=Shuffle, Prev, Play/Pause, Next, Orange=Repeat)
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TransportStateDotSlot(active = player.shuffleEnabled, dotColor = strictInk) {
                        if (preloadStage >= 3) {
                        LiquidumGlassButton(
                            pressLight = true,
                            backdropSourceOverride = backdrop?.entryLensSource,
                    sceneTick = backdrop?.npSceneTick,
                            entryLensKey = "np.shuffle",
                            entryProgressProvider = transitionProgressProvider,
                            icon = AppIcons.Shuffle,
                            contentDescription = if (player.shuffleEnabled) "Shuffle on" else "Shuffle off",
                            buttonWidth = 48.dp,
                            buttonHeight = 48.dp,
                            iconSize = 20.dp,
                            tintOverride = strictInk.copy(alpha = if (player.shuffleEnabled) 1f else 0.58f),
                            onClick = { player.shuffleEnabled = !player.shuffleEnabled },
                        )
                        }
                    }
                    LiquidumPressIconButton(
                        icon = AppIcons.Previous,
                        contentDescription = "Previous track",
                        buttonWidth = 50.dp,
                        buttonHeight = 48.dp,
                        iconSize = 24.dp,
                        tintOverride = strictInk,
                        onClick = { player.skipPrevious() },
                    )
                    LiquidumPressIconButton(
                        icon = if (isPlaying) AppIcons.Pause else AppIcons.Play,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        buttonWidth = 56.dp,
                        buttonHeight = 52.dp,
                        iconSize = 28.dp,
                        tintOverride = strictInk,
                        onClick = { player.togglePlayPause() },
                    )
                    LiquidumPressIconButton(
                        icon = AppIcons.Next,
                        contentDescription = "Next track",
                        buttonWidth = 50.dp,
                        buttonHeight = 48.dp,
                        iconSize = 24.dp,
                        tintOverride = strictInk,
                        onClick = { player.skipNext() },
                    )
                    TransportStateDotSlot(
                        active = player.repeatMode != RepeatMode.OFF,
                        label = if (player.repeatMode == RepeatMode.ONE) "1" else null,
                        dotColor = strictInk,
                    ) {
                        if (preloadStage >= 3) {
                        LiquidumGlassButton(
                            pressLight = true,
                            backdropSourceOverride = backdrop?.entryLensSource,
                    sceneTick = backdrop?.npSceneTick,
                            entryLensKey = "np.repeat",
                            entryProgressProvider = transitionProgressProvider,
                            icon = AppIcons.Repeat,
                            contentDescription = when (player.repeatMode) {
                                RepeatMode.OFF -> "Repeat off"
                                RepeatMode.ALL -> "Repeat all"
                                RepeatMode.ONE -> "Repeat one"
                            },
                            buttonWidth = 48.dp,
                            buttonHeight = 48.dp,
                            iconSize = 20.dp,
                            tintOverride = strictInk.copy(alpha = if (player.repeatMode != RepeatMode.OFF) 1f else 0.58f),
                            onClick = { player.repeatMode = player.repeatMode.next() },
                        )
                        }
                    }
                }
            }
        }

        // 3. Bottom Corner CLEAR Glass Buttons: Green circle (Lyrics) & Pink circle (Music Settings)
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
        ) {
            if (preloadStage >= 3) {
            LiquidumGlassButton(
                pressLight = true,
                backdropSourceOverride = backdrop?.entryLensSource,
                        sceneTick = backdrop?.npSceneTick,
                entryLensKey = "np.lyrics",
                entryProgressProvider = transitionProgressProvider,
                icon = AppIcons.Lyrics,
                contentDescription = if (showLyrics) "Hide lyrics" else "Show lyrics",
                buttonWidth = 50.dp,
                buttonHeight = 50.dp,
                iconSize = 20.dp,
                tintOverride = strictInk.copy(alpha = if (showLyrics) 1f else 0.85f),
                onClick = onToggleLyrics,
            )
            }
            if (preloadStage >= 3) {
            LiquidumGlassButton(
                pressLight = true,
                backdropSourceOverride = backdrop?.entryLensSource,
                        sceneTick = backdrop?.npSceneTick,
                entryLensKey = "np.settings",
                entryProgressProvider = transitionProgressProvider,
                icon = AppIcons.Settings,
                contentDescription = "Music Settings",
                buttonWidth = 50.dp,
                buttonHeight = 50.dp,
                iconSize = 20.dp,
                tintOverride = strictInk,
                onClick = { onOpenSheet(NowPlayingSheet.AUDIO_SETTINGS) },
            )
            }
        }
    }
}

@Composable
private fun TransportStateDotSlot(
    active: Boolean,
    dotColor: Color,
    label: String? = null,
    content: @Composable () -> Unit,
) {
    val font = LocalAppFontFamily.current
    Box(contentAlignment = Alignment.BottomCenter) {
        content()
        if (active) {
            if (label != null) {
                BasicText(
                    text = label,
                    style = TextStyle(
                        fontFamily = font,
                        color = dotColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
        }
    }
}

@Composable
fun NowPlayingSheetHost(
    activeSheet: NowPlayingSheet,
    currentSong: Song?,
    player: AudioPlaybackController,
    settings: AppSettingsState,
    tokens: AppColorTokens,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqBands: (List<Float>) -> Unit,
    onSetLyricsFontScale: (Float) -> Unit,
    onSetLyricsAnimStyle: (String) -> Unit,
    onSaveSongTags: (songId: Int, title: String, artist: String) -> Unit,
    onResetSongTags: (songId: Int) -> Unit,
    onOpenChangeCover: (Song) -> Unit,
    onSwitchSheet: (NowPlayingSheet) -> Unit,
    onDismiss: () -> Unit,
) {
    when (activeSheet) {
        NowPlayingSheet.NONE -> Unit
        NowPlayingSheet.QUEUE -> NowPlayingQueueSheet(
            player = player,
            coverOverrides = settings.songCoverOverrides,
            tokens = tokens,
            onDismiss = onDismiss,
        )
        NowPlayingSheet.SLEEP_TIMER -> NowPlayingSleepSheet(
            player = player,
            tokens = tokens,
            onDismiss = onDismiss,
        )
        NowPlayingSheet.LYRICS_OPTIONS -> LyricsOptionsSheet(
            fontScale = settings.lyricsFontScale,
            animStyleId = settings.lyricsAnimStyleId,
            tokens = tokens,
            onSetFontScale = onSetLyricsFontScale,
            onSetAnimStyle = onSetLyricsAnimStyle,
            onDismiss = onDismiss,
        )
        NowPlayingSheet.AUDIO_SETTINGS -> NowPlayingMusicSettingsSheet(
            song = currentSong,
            queueCount = player.queue.size,
            settings = settings,
            tokens = tokens,
            onSetSpeed = onSetSpeed,
            onSetPitch = onSetPitch,
            onSetEqEnabled = onSetEqEnabled,
            onSetEqBands = onSetEqBands,
            onSaveSongTags = onSaveSongTags,
            onResetSongTags = onResetSongTags,
            onOpenChangeCover = { song ->
                onDismiss()
                onOpenChangeCover(song)
            },
            onOpenQueue = { onSwitchSheet(NowPlayingSheet.QUEUE) },
            onOpenSleepTimer = { onSwitchSheet(NowPlayingSheet.SLEEP_TIMER) },
            onOpenLyricsOptions = { onSwitchSheet(NowPlayingSheet.LYRICS_OPTIONS) },
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun NowPlayingElapsedTimeText(
    durationMs: Long,
    scrubbingProgress: Float?,
    positionSecondsProvider: () -> Long,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val font = LocalAppFontFamily.current
    val currentSec by remember(durationMs) { derivedStateOf { positionSecondsProvider() } }
    val shownMs = if (scrubbingProgress != null) {
        (scrubbingProgress * durationMs).toLong()
    } else {
        (currentSec * 1000L).coerceAtMost(durationMs)
    }
    BasicText(
        text = PlaybackTimeFormat.formatDurationMs(shownMs),
        style = TextStyle(fontFamily = font, color = color, fontSize = 12.sp),
        modifier = modifier,
    )
}

@Composable
private fun SyncedLyricsStage(
    song: Song,
    positionMsProvider: () -> Long,
    fontScale: Float,
    animStyle: LyricsAnimStyle,
    reduceMotion: Boolean,
    isDark: Boolean,
    accent: Color,
    textColor: Color,
    subtextColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val font = LocalAppFontFamily.current
    val lines = LyricsCatalog.rememberLinesFor(song)
    val activeIdx by remember(lines) {
        derivedStateOf { LyricsCatalog.activeLineIndex(lines, positionMsProvider()) }
    }
    val listState = rememberLazyListState()

    LaunchedEffect(activeIdx, animStyle, reduceMotion) {
        if (activeIdx >= 0) {
            val target = (activeIdx - 2).coerceAtLeast(0)
            if (reduceMotion || animStyle == LyricsAnimStyle.LINE_SNAP || animStyle == LyricsAnimStyle.MINIMAL) {
                listState.scrollToItem(target)
            } else {
                listState.animateScrollToItem(target)
            }
        }
    }

    val lyricsSurface = if (isDark) {
        Color(ArtworkScrimTokens.LYRICS_SCRIM_ARGB)
    } else {
        Color.White.copy(alpha = 0.56f)
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
            .background(lyricsSurface)
            .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_MD_DP.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(lines, key = { idx, _ -> idx }) { idx, line ->
            val isActive = idx == activeIdx
            val targetAlpha = when {
                isActive -> 1f
                animStyle == LyricsAnimStyle.MINIMAL -> 0.84f
                idx < activeIdx -> 0.72f
                else -> 0.86f
            }
            val animAlpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = tween(durationMillis = if (reduceMotion) 0 else 220),
                label = "lyricAlpha",
            )
            val baseSp = if (isActive) 22f * fontScale else 17f * fontScale
            val baseLineColor = if (isActive) textColor else subtextColor
            val lineColor = baseLineColor.copy(alpha = (baseLineColor.alpha * animAlpha).coerceIn(0f, 1f))

            BasicText(
                text = line.text,
                style = TextStyle(
                    fontFamily = font,
                    color = lineColor,
                    fontSize = baseSp.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    lineHeight = (baseSp * 1.3f).sp,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                    .clip(RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                    .clickable { onSeekTo(line.timeMs) }
                    .padding(vertical = 4.dp, horizontal = 6.dp),
            )
        }
    }
}

@Composable
private fun NowPlayingQueueSheet(
    player: AudioPlaybackController,
    coverOverrides: Map<Int, Int>,
    tokens: AppColorTokens,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val isDark = LocalGlassThemeEnv.current?.appearanceSnapshot?.isDark ?: false
    val iconInk = strictIconInk(isDark)
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val destructive = Color(tokens.destructiveArgb)
    val divider = Color(tokens.dividerArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ArtworkScrimTokens.MODAL_DIM_ARGB))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxSize(0.78f)
                .navigationBarsPadding()
                .padding(DesignTokens.SPACE_MD_DP.dp)
                .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .background(surface)
                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .clickable(enabled = false) {}
                .padding(DesignTokens.SPACE_MD_DP.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                BasicText(
                    text = "Playing Queue (${player.queue.size})",
                    style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                PrimaryActionPill(
                    label = "Clear",
                    container = Color(tokens.surfaceArgb),
                    contentColor = destructive,
                    onClick = {
                        player.stopAndClear()
                        onDismiss()
                    },
                )
            }
            Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(player.queue, key = { idx, s -> "q_${idx}_${s.id}" }) { idx, item ->
                    val isCur = idx == player.currentIndex
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clickable { player.playQueue(player.queue.toList(), idx) }
                            .padding(vertical = 4.dp),
                    ) {
                        SongArtworkBox(
                            songId = item.id,
                            coverIndex = CoverLoader.resolvedCoverIndex(item, coverOverrides),
                            size = 44.dp,
                            cornerRadius = 8.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            BasicText(
                                text = item.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontFamily = font,
                                    color = if (isCur) accent else textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                                ),
                            )
                            BasicText(
                                text = item.artist,
                                maxLines = 1,
                                style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
                            )
                        }
                        if (idx > 0) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable { player.moveQueueItem(idx, idx - 1) },
                            ) {
                                Image(
                                    imageVector = AppIcons.ChevronLeft,
                                    contentDescription = "Move up",
                                    colorFilter = ColorFilter.tint(iconInk),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clickable { player.removeFromQueue(idx) },
                        ) {
                            Image(
                                imageVector = AppIcons.Close,
                                contentDescription = "Remove from queue",
                                colorFilter = ColorFilter.tint(iconInk),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingSleepSheet(
    player: AudioPlaybackController,
    tokens: AppColorTokens,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val cardBg = Color(tokens.surfaceArgb)
    val divider = Color(tokens.dividerArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ArtworkScrimTokens.MODAL_DIM_ARGB))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(DesignTokens.SPACE_MD_DP.dp)
                .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .background(surface)
                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .clickable(enabled = false) {}
                .padding(DesignTokens.SPACE_MD_DP.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
        ) {
            BasicText(
                text = "Sleep Timer",
                style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            if (player.sleepTimerRemainingMs > 0L) {
                BasicText(
                    text = "Remaining: ${PlaybackTimeFormat.formatDurationMs(player.sleepTimerRemainingMs)}",
                    style = TextStyle(fontFamily = font, color = accent, fontSize = 14.sp),
                )
            } else if (player.sleepStopAfterCurrentTrack) {
                BasicText(
                    text = "Will pause at the end of this track",
                    style = TextStyle(fontFamily = font, color = accent, fontSize = 14.sp),
                )
            } else {
                BasicText(
                    text = "Stop playback automatically after:",
                    style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 14.sp),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                listOf(15, 30, 45, 60).forEach { mins ->
                    PrimaryActionPill(
                        label = "${mins}m",
                        container = cardBg,
                        contentColor = textPrimary,
                        onClick = {
                            player.startSleepTimerMinutes(mins)
                            onDismiss()
                        },
                    )
                }
                PrimaryActionPill(
                    label = "End of track",
                    container = cardBg,
                    contentColor = textPrimary,
                    onClick = {
                        player.setSleepEndOfTrack()
                        onDismiss()
                    },
                )
            }
            if (player.sleepTimerRemainingMs > 0L || player.sleepStopAfterCurrentTrack) {
                PrimaryActionPill(
                    label = "Cancel Sleep Timer",
                    container = accent,
                    contentColor = onAccent,
                    onClick = {
                        player.cancelSleepTimer()
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun LyricsOptionsSheet(
    fontScale: Float,
    animStyleId: String,
    tokens: AppColorTokens,
    onSetFontScale: (Float) -> Unit,
    onSetAnimStyle: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val cardBg = Color(tokens.surfaceArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val divider = Color(tokens.dividerArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ArtworkScrimTokens.MODAL_DIM_ARGB))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(DesignTokens.SPACE_MD_DP.dp)
                .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .background(surface)
                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .clickable(enabled = false) {}
                .padding(DesignTokens.SPACE_MD_DP.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_MD_DP.dp),
        ) {
            BasicText(
                text = "Lyrics Display & Sync",
                style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            SettingsGroupCard(title = "Font Scale (${(fontScale * 100).toInt()}%)", tokens = tokens) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    PrimaryActionPill(
                        label = "Smaller",
                        container = Color(tokens.surfaceSubtleArgb),
                        contentColor = textPrimary,
                        onClick = { onSetFontScale((fontScale - 0.1f).coerceIn(0.8f, 1.6f)) },
                    )
                    PrimaryActionPill(
                        label = "Reset",
                        container = accent,
                        contentColor = onAccent,
                        onClick = { onSetFontScale(1.05f) },
                    )
                    PrimaryActionPill(
                        label = "Larger",
                        container = Color(tokens.surfaceSubtleArgb),
                        contentColor = textPrimary,
                        onClick = { onSetFontScale((fontScale + 0.1f).coerceIn(0.8f, 1.6f)) },
                    )
                }
            }
            SettingsGroupCard(title = "Sync Animation Style", tokens = tokens) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    LyricsAnimStyle.entries.forEach { st ->
                        val sel = st.id == animStyleId
                        PrimaryActionPill(
                            label = st.label,
                            container = if (sel) accent else cardBg,
                            contentColor = if (sel) onAccent else textPrimary,
                            onClick = { onSetAnimStyle(st.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingMusicSettingsSheet(
    song: Song?,
    queueCount: Int,
    settings: AppSettingsState,
    tokens: AppColorTokens,
    onSetSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqBands: (List<Float>) -> Unit,
    onSaveSongTags: (songId: Int, title: String, artist: String) -> Unit,
    onResetSongTags: (songId: Int) -> Unit,
    onOpenChangeCover: (Song) -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenLyricsOptions: () -> Unit,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val cardBg = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val divider = Color(tokens.dividerArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ArtworkScrimTokens.MODAL_DIM_ARGB))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxSize(0.84f)
                .navigationBarsPadding()
                .padding(DesignTokens.SPACE_MD_DP.dp)
                .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .background(surface)
                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState())
                .padding(DesignTokens.SPACE_MD_DP.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BasicText(
                    text = "Music Settings",
                    style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                PrimaryActionPill(
                    label = "Done",
                    container = cardBg,
                    contentColor = accent,
                    onClick = onDismiss,
                )
            }

            // Quick Tools: Queue, Sleep Timer, Lyrics Sync
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                PrimaryActionPill(
                    label = "Queue ($queueCount)",
                    container = cardBg,
                    contentColor = textPrimary,
                    onClick = onOpenQueue,
                )
                PrimaryActionPill(
                    label = "Sleep Timer",
                    container = cardBg,
                    contentColor = textPrimary,
                    onClick = onOpenSleepTimer,
                )
                PrimaryActionPill(
                    label = "Lyrics Style",
                    container = cardBg,
                    contentColor = textPrimary,
                    onClick = onOpenLyricsOptions,
                )
            }

            // Track Tag & Cover Art Editor
            if (song != null) {
                val curTitle = CoverLoader.resolvedTitle(song, settings.songTitleOverrides)
                val curArtist = CoverLoader.resolvedArtist(song, settings.songArtistOverrides)
                val titleState = androidx.compose.runtime.key(song.id, curTitle) {
                    rememberTextFieldState(curTitle)
                }
                val artistState = androidx.compose.runtime.key(song.id, curArtist) {
                    rememberTextFieldState(curArtist)
                }
                SettingsGroupCard(title = "Track Info & Cover Art", tokens = tokens) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BasicText(
                            text = "Song Title",
                            style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                                .background(cardBg)
                                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            BasicTextField(
                                state = titleState,
                                lineLimits = TextFieldLineLimits.SingleLine,
                                textStyle = TextStyle(fontFamily = font, color = textPrimary, fontSize = 15.sp),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        BasicText(
                            text = "Artist",
                            style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                                .background(cardBg)
                                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_SM_DP.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            BasicTextField(
                                state = artistState,
                                lineLimits = TextFieldLineLimits.SingleLine,
                                textStyle = TextStyle(fontFamily = font, color = textPrimary, fontSize = 15.sp),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        ) {
                            PrimaryActionPill(
                                label = "Save Info",
                                container = accent,
                                contentColor = onAccent,
                                onClick = {
                                    onSaveSongTags(
                                        song.id,
                                        titleState.text.toString(),
                                        artistState.text.toString(),
                                    )
                                },
                            )
                            PrimaryActionPill(
                                label = "Change Cover",
                                container = cardBg,
                                contentColor = textPrimary,
                                onClick = { onOpenChangeCover(song) },
                            )
                            if (song.id in settings.songTitleOverrides || song.id in settings.songArtistOverrides) {
                                PrimaryActionPill(
                                    label = "Reset Info",
                                    container = cardBg,
                                    contentColor = textPrimary,
                                    onClick = { onResetSongTags(song.id) },
                                )
                            }
                        }
                    }
                }
            }

            PlaybackSpeedRulerCard(
                value = settings.playbackSpeed,
                tokens = tokens,
                onValueChange = onSetSpeed,
                onReset = { onSetSpeed(1.0f) },
            )
            AudioParameterStepperCard(
                title = "Pitch",
                valueText = PlaybackRateMath.formatSemitones(settings.playbackPitch),
                tokens = tokens,
                onDecrease = { onSetPitch(PlaybackRateMath.stepPitchBySemitone(settings.playbackPitch, -1)) },
                onReset = { onSetPitch(1.0f) },
                onIncrease = { onSetPitch(PlaybackRateMath.stepPitchBySemitone(settings.playbackPitch, 1)) },
                decreaseLabel = "− 1 st",
                resetLabel = "0 st Reset",
                increaseLabel = "+ 1 st",
            )
            SettingsSwitchRow(
                title = "5-Band Equalizer",
                subtitle = "Live biquad filter",
                checked = settings.eqEnabled,
                onCheckedChange = onSetEqEnabled,
                tokens = tokens,
            )
            EqBandControls(
                bandsDb = settings.eqBandsDb,
                enabled = settings.eqEnabled,
                tokens = tokens,
                onUpdateBand = { idx, gain ->
                    val next = settings.eqBandsDb.toMutableList()
                    while (next.size < 5) next.add(0f)
                    next[idx] = gain.coerceIn(-12f, 12f)
                    onSetEqBands(next)
                },
            )
        }
    }
}

@Composable
fun NowPlayingAudioSheet(
    settings: AppSettingsState,
    tokens: AppColorTokens,
    onSetPitch: (Float) -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqBands: (List<Float>) -> Unit,
    onDismiss: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceElevatedArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val divider = Color(tokens.dividerArgb)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(ArtworkScrimTokens.MODAL_DIM_ARGB))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(DesignTokens.SPACE_MD_DP.dp)
                .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .background(surface)
                .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
                .clickable(enabled = false) {}
                .padding(DesignTokens.SPACE_MD_DP.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
        ) {
            BasicText(
                text = "Audio EQ & Pitch",
                style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            AudioParameterStepperCard(
                title = "Pitch",
                valueText = PlaybackRateMath.formatSemitones(settings.playbackPitch),
                tokens = tokens,
                onDecrease = { onSetPitch(PlaybackRateMath.stepPitchBySemitone(settings.playbackPitch, -1)) },
                onReset = { onSetPitch(1.0f) },
                onIncrease = { onSetPitch(PlaybackRateMath.stepPitchBySemitone(settings.playbackPitch, 1)) },
                decreaseLabel = "− 1 st",
                resetLabel = "0 st Reset",
                increaseLabel = "+ 1 st",
            )
            SettingsSwitchRow(
                title = "5-Band Equalizer",
                subtitle = "Live biquad filter",
                checked = settings.eqEnabled,
                onCheckedChange = onSetEqEnabled,
                tokens = tokens,
            )
            EqBandControls(
                bandsDb = settings.eqBandsDb,
                enabled = settings.eqEnabled,
                tokens = tokens,
                onUpdateBand = { idx, gain ->
                    val next = settings.eqBandsDb.toMutableList()
                    while (next.size < 5) next.add(0f)
                    next[idx] = gain.coerceIn(-12f, 12f)
                    onSetEqBands(next)
                },
            )
        }
    }
}
