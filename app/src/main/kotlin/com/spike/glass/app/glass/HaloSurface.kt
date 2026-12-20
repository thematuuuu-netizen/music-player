package com.spike.glass.app.glass

import com.spike.glass.app.ui.GradientSectionConfig
import com.spike.glass.app.ui.GradientSectionId
import com.spike.glass.app.ui.LocalGradientTuningController

import android.graphics.Color as AndroidColor
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.spike.glass.app.player.AudioPlaybackController
import com.spike.glass.design.glass.ShaderRenderMode
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.player.PauseColorMath
import com.spike.glass.design.tokens.HaloConfig
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Strict theme-reactive icon ink (`KNOWN-BUGS.md` §18): pure WHITE in dark mode, pure BLACK in light mode. */
fun strictIconInk(isDark: Boolean): Color = if (isDark) Color.White else Color.Black

private fun lerpHaloF(start: Float, stop: Float, t: Float): Float = start + (stop - start) * t

private fun adjustHaloColorArgb(
    argb: Int,
    hueShiftDeg: Float,
    saturationMul: Float,
    pauseFactor: Float,
    hsvBuf: FloatArray,
): Int {
    val shifted = if (abs(hueShiftDeg) < 0.01f && abs(saturationMul - 1f) < 0.005f) {
        argb
    } else {
        AndroidColor.colorToHSV(argb, hsvBuf)
        var h = (hsvBuf[0] + hueShiftDeg) % 360f
        if (h < 0f) h += 360f
        hsvBuf[0] = h
        hsvBuf[1] = (hsvBuf[1] * saturationMul).coerceIn(0f, 1f)
        val alpha = (argb ushr 24) and 0xFF
        AndroidColor.HSVToColor(alpha, hsvBuf)
    }
    return PauseColorMath.monoDarkenArgb(shifted.toLong(), pauseFactor).toInt()
}

/**
 * Smooth real-time speed integrator so adjusting the gradient bubble `speed` slider never jumps
 * the halo phase angle.
 */
private class HaloPhaseTracker {
    private var initialized = false
    private var lastRawPhase = 0f
    private var effectivePhase = 0f

    fun advance(rawPhase: Float, speedFactor: Float): Float {
        if (!initialized) {
            initialized = true
            lastRawPhase = rawPhase
            effectivePhase = rawPhase * speedFactor
            return effectivePhase
        }
        val delta = rawPhase - lastRawPhase
        lastRawPhase = rawPhase
        if (abs(delta) > 2f) {
            effectivePhase = rawPhase
        } else {
            effectivePhase += delta * speedFactor
        }
        return effectivePhase
    }
}

/**
 * Size-, color-, and position-keyed brush cache so the Halo draw path allocates nothing per frame
 * (`§7`): gradient brushes are rebuilt only when target size, colors, softness, angle, or focal
 * position changes.
 */
private class HaloBrushCache {
    private var baseLinearKeyW = -1f
    private var baseLinearKeyH = -1f
    private var baseLinearKeyC0 = 0
    private var baseLinearKeyC1 = 0
    private var baseLinearKeyC2 = 0
    private var baseLinearKeyS = -1f
    private var baseLinearKeyAngle = Float.NaN
    private var baseLinearKeyFx = Float.NaN
    private var baseLinearKeyFy = Float.NaN
    private var baseLinearBrush: Brush? = null

    private var baseRadialKeyW = -1f
    private var baseRadialKeyH = -1f
    private var baseRadialKeyC0 = 0
    private var baseRadialKeyC1 = 0
    private var baseRadialKeyC2 = 0
    private var baseRadialKeyS = -1f
    private var baseRadialKeyFx = Float.NaN
    private var baseRadialKeyFy = Float.NaN
    private var baseRadialBrush: Brush? = null

    private var fullLinearKeyW = -1f
    private var fullLinearKeyH = -1f
    private var fullLinearKeyC0 = 0
    private var fullLinearKeyC1 = 0
    private var fullLinearKeyC2 = 0
    private var fullLinearKeyS = -1f
    private var fullLinearKeyAngle = Float.NaN
    private var fullLinearKeyFx = Float.NaN
    private var fullLinearKeyFy = Float.NaN
    private var fullLinearBrush: Brush? = null

    private var fullRadialKeyW = -1f
    private var fullRadialKeyH = -1f
    private var fullRadialKeyC0 = 0
    private var fullRadialKeyC1 = 0
    private var fullRadialKeyC2 = 0
    private var fullRadialKeyS = -1f
    private var fullRadialKeyFx = Float.NaN
    private var fullRadialKeyFy = Float.NaN
    private var fullRadialBrush: Brush? = null

    private fun buildLinearGradient(
        w: Float,
        h: Float,
        c0Argb: Int,
        c1Argb: Int,
        c2Argb: Int,
        softnessNorm: Float,
        angleDeg: Float,
        focalX: Float,
        focalY: Float,
    ): Brush {
        val rad = Math.toRadians(angleDeg.toDouble())
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        val halfSpan = maxOf(w, h) * 0.65f * lerpHaloF(0.65f, 1.35f, softnessNorm)
        val cx = w * focalX
        val cy = h * focalY
        return Brush.linearGradient(
            colors = listOf(Color(c0Argb), Color(c1Argb), Color(c2Argb)),
            start = Offset(cx - dx * halfSpan, cy - dy * halfSpan),
            end = Offset(cx + dx * halfSpan, cy + dy * halfSpan),
        )
    }

    private fun buildRadialGradient(
        w: Float,
        h: Float,
        c0Argb: Int,
        c1Argb: Int,
        c2Argb: Int,
        softnessNorm: Float,
        focalX: Float,
        focalY: Float,
    ): Brush {
        val radiusMul = lerpHaloF(0.55f, 1.35f, softnessNorm)
        return Brush.radialGradient(
            colors = listOf(
                Color(c0Argb).copy(alpha = 0.72f),
                Color(c1Argb).copy(alpha = 0.35f),
                Color(c2Argb).copy(alpha = 0f),
            ),
            center = Offset(w * focalX, h * focalY),
            radius = maxOf(w, h) * radiusMul,
        )
    }

    fun baseLinearBrush(
        w: Float,
        h: Float,
        c0Argb: Int,
        c1Argb: Int,
        c2Argb: Int,
        softnessNorm: Float,
        angleDeg: Float,
        focalX: Float,
        focalY: Float,
    ): Brush {
        val cached = baseLinearBrush
        if (
            cached != null &&
            baseLinearKeyW == w &&
            baseLinearKeyH == h &&
            baseLinearKeyC0 == c0Argb &&
            baseLinearKeyC1 == c1Argb &&
            baseLinearKeyC2 == c2Argb &&
            baseLinearKeyS == softnessNorm &&
            baseLinearKeyAngle == angleDeg &&
            baseLinearKeyFx == focalX &&
            baseLinearKeyFy == focalY
        ) {
            return cached
        }
        val fresh = buildLinearGradient(w, h, c0Argb, c1Argb, c2Argb, softnessNorm, angleDeg, focalX, focalY)
        baseLinearBrush = fresh
        baseLinearKeyW = w
        baseLinearKeyH = h
        baseLinearKeyC0 = c0Argb
        baseLinearKeyC1 = c1Argb
        baseLinearKeyC2 = c2Argb
        baseLinearKeyS = softnessNorm
        baseLinearKeyAngle = angleDeg
        baseLinearKeyFx = focalX
        baseLinearKeyFy = focalY
        return fresh
    }

    fun baseRadialBrush(
        w: Float,
        h: Float,
        c0Argb: Int,
        c1Argb: Int,
        c2Argb: Int,
        softnessNorm: Float,
        focalX: Float,
        focalY: Float,
    ): Brush {
        val cached = baseRadialBrush
        if (
            cached != null &&
            baseRadialKeyW == w &&
            baseRadialKeyH == h &&
            baseRadialKeyC0 == c0Argb &&
            baseRadialKeyC1 == c1Argb &&
            baseRadialKeyC2 == c2Argb &&
            baseRadialKeyS == softnessNorm &&
            baseRadialKeyFx == focalX &&
            baseRadialKeyFy == focalY
        ) {
            return cached
        }
        val fresh = buildRadialGradient(w, h, c0Argb, c1Argb, c2Argb, softnessNorm, focalX, focalY)
        baseRadialBrush = fresh
        baseRadialKeyW = w
        baseRadialKeyH = h
        baseRadialKeyC0 = c0Argb
        baseRadialKeyC1 = c1Argb
        baseRadialKeyC2 = c2Argb
        baseRadialKeyS = softnessNorm
        baseRadialKeyFx = focalX
        baseRadialKeyFy = focalY
        return fresh
    }

    fun fullLinearBrush(
        w: Float,
        h: Float,
        c0Argb: Int,
        c1Argb: Int,
        c2Argb: Int,
        softnessNorm: Float,
        angleDeg: Float,
        focalX: Float,
        focalY: Float,
    ): Brush {
        val cached = fullLinearBrush
        if (
            cached != null &&
            fullLinearKeyW == w &&
            fullLinearKeyH == h &&
            fullLinearKeyC0 == c0Argb &&
            fullLinearKeyC1 == c1Argb &&
            fullLinearKeyC2 == c2Argb &&
            fullLinearKeyS == softnessNorm &&
            fullLinearKeyAngle == angleDeg &&
            fullLinearKeyFx == focalX &&
            fullLinearKeyFy == focalY
        ) {
            return cached
        }
        val fresh = buildLinearGradient(w, h, c0Argb, c1Argb, c2Argb, softnessNorm, angleDeg, focalX, focalY)
        fullLinearBrush = fresh
        fullLinearKeyW = w
        fullLinearKeyH = h
        fullLinearKeyC0 = c0Argb
        fullLinearKeyC1 = c1Argb
        fullLinearKeyC2 = c2Argb
        fullLinearKeyS = softnessNorm
        fullLinearKeyAngle = angleDeg
        fullLinearKeyFx = focalX
        fullLinearKeyFy = focalY
        return fresh
    }

    fun fullRadialBrush(
        w: Float,
        h: Float,
        c0Argb: Int,
        c1Argb: Int,
        c2Argb: Int,
        softnessNorm: Float,
        focalX: Float,
        focalY: Float,
    ): Brush {
        val cached = fullRadialBrush
        if (
            cached != null &&
            fullRadialKeyW == w &&
            fullRadialKeyH == h &&
            fullRadialKeyC0 == c0Argb &&
            fullRadialKeyC1 == c1Argb &&
            fullRadialKeyC2 == c2Argb &&
            fullRadialKeyS == softnessNorm &&
            fullRadialKeyFx == focalX &&
            fullRadialKeyFy == focalY
        ) {
            return cached
        }
        val fresh = buildRadialGradient(w, h, c0Argb, c1Argb, c2Argb, softnessNorm, focalX, focalY)
        fullRadialBrush = fresh
        fullRadialKeyW = w
        fullRadialKeyH = h
        fullRadialKeyC0 = c0Argb
        fullRadialKeyC1 = c1Argb
        fullRadialKeyC2 = c2Argb
        fullRadialKeyS = softnessNorm
        fullRadialKeyFx = focalX
        fullRadialKeyFy = focalY
        return fresh
    }
}

/**
 * Debug-only flicker instrumentation (`KNOWN-BUGS.md` §24). NEVER active in release: counters
 * only advance when [debuggable] is set from `ApplicationInfo.FLAG_DEBUGGABLE` at startup, and
 * the release build never sets it, so the hot path is one volatile read.
 */
object HaloRenderDebug {
    @Volatile
    var debuggable: Boolean = false

    private var passes: Int = 0
    private var shaderPasses: Int = 0
    private var fallbackPasses: Int = 0
    private var windowStartMs: Long = 0L

    fun onDrawPass(shaderUsed: Boolean) {
        if (!debuggable) return
        passes++
        if (shaderUsed) shaderPasses++ else fallbackPasses++
        val now = System.currentTimeMillis()
        if (windowStartMs == 0L) windowStartMs = now
        if (now - windowStartMs >= 1000L) {
            Log.d(
                "HaloRenderDebug",
                "drawPasses/s=$passes shaderPasses=$shaderPasses matteFallbackPasses=$fallbackPasses",
            )
            passes = 0
            shaderPasses = 0
            fallbackPasses = 0
            windowStartMs = now
        }
    }
}

/**
 * Hardware-gated animated 3D Halo surface (`HALO_AGSL`) whose internal render buffer is strictly
 * capped at `<= 128px` (`maxBufferPx`) per side for lightweight GPU draw across:
 * 1) Coverless mini-player 52dp circle (`NP_CAPSULE`),
 * 2) Coverless Now Playing rounded square card, and
 * 3) Now Playing synced lyrics backdrop.
 *
 * When [section] or [configOverride] resolves to a gradient tuning config:
 * - `enabled == false` -> nothing is drawn / surface returns early.
 * - `blur`, `pixel`, `speed`, `intensity`, `softness`, `hue`, `saturation`, `angle`, `focalX`,
 *   and `focalY` apply in real time.
 *
 * `KNOWN-BUGS.md` §24 fix: the two remembered layers are reused across draw passes (window pass
 * and QWEA0 glass backdrop-capture passes), so their content must NEVER degrade to black and the
 * shared effect must NEVER be nulled:
 * - `haloBaseLayer` records the matte gradient (not a black rect), so any pass that ever
 *   executes the layer without its effect shows the matte look, never a black frame;
 * - the matte fallback draws its gradient directly and does not touch `haloEffectLayer`;
 * - the effect itself is memoized per surface in [HardwareShaderHost] and rebuilt only when the
 *   animated uniforms change, so no per-frame/per-pass RenderEffect allocation exists.
 */
@Composable
fun AnimatedHaloSurface(
    phase: Float,
    brightness: Float,
    bassLift: Float,
    reduceMotion: Boolean,
    pauseFactor: Float = 0f,
    modifier: Modifier = Modifier,
    maxBufferPx: Int = 128,
    section: GradientSectionId? = null,
    configOverride: GradientSectionConfig? = null,
) {
    val tuningController = LocalGradientTuningController.current
    val resolvedCfg = configOverride ?: section?.let { tuningController?.configOf(it) }
    if (resolvedCfg != null && !resolvedCfg.enabled) {
        return
    }

    val blurDp = (resolvedCfg?.blurAmount ?: 0f).coerceAtLeast(0f)
    val pixelDivisor = (resolvedCfg?.pixelSize ?: 1f).coerceAtLeast(1f)
    val speedFactor = (resolvedCfg?.speed ?: 1f).coerceAtLeast(0f)
    val intensity = (resolvedCfg?.intensity ?: 1f).coerceAtLeast(0f)
    val softnessNorm = (resolvedCfg?.softness ?: 0.5f).coerceIn(0f, 1f)
    val hueShiftDeg = resolvedCfg?.hue ?: 0f
    val saturationMul = (resolvedCfg?.saturation ?: 1f).coerceIn(0f, 3f)
    val angleDeg = resolvedCfg?.angleDeg ?: 0f
    val focalX = (resolvedCfg?.centerX ?: 0.5f).coerceIn(0f, 1f)
    val focalY = (resolvedCfg?.centerY ?: 0.5f).coerceIn(0f, 1f)
    val matteAlpha = intensity.coerceIn(0f, 1f)

    val density = LocalDensity.current
    val blurPx = with(density) { blurDp.dp.toPx() }
    val composeBlurEffect = remember(blurPx) {
        if (blurPx > 0.5f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AndroidRenderEffect
                .createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                .asComposeRenderEffect()
        } else {
            null
        }
    }

    val backdrop = LocalGlassBackdrop.current
    val haloCfg = remember { HaloConfig() }
    val hsvBuf = remember { FloatArray(3) }
    val haloBaseLayer = rememberGraphicsLayer()
    val haloEffectLayer = rememberGraphicsLayer()
    val uniforms = remember { HaloUniforms() }
    val surfaceKey = remember { Any() }
    val brushCache = remember { HaloBrushCache() }
    val phaseTracker = remember { HaloPhaseTracker() }
    val effectivePhase = phaseTracker.advance(phase, speedFactor)

    val c0Argb = adjustHaloColorArgb(haloCfg.color0Argb.toInt(), hueShiftDeg, saturationMul, pauseFactor, hsvBuf)
    val c1Argb = adjustHaloColorArgb(haloCfg.color1Argb.toInt(), hueShiftDeg, saturationMul, pauseFactor, hsvBuf)
    val c2Argb = adjustHaloColorArgb(haloCfg.color2Argb.toInt(), hueShiftDeg, saturationMul, pauseFactor, hsvBuf)

    Canvas(
        modifier = modifier.graphicsLayer {
            alpha = matteAlpha
            renderEffect = composeBlurEffect
        },
    ) {
        @Suppress("UNUSED_VARIABLE")
        val frameVer = backdrop?.frameVersion?.intValue ?: 0
        val capPx = maxBufferPx.coerceIn(32, 128).toFloat()
        val minBufPx = if (pixelDivisor > 1.01f) 8 else 32
        val effectiveCapPx = (capPx / pixelDivisor).coerceAtLeast(minBufPx.toFloat())
        val effectiveCapInt = effectiveCapPx.roundToInt().coerceAtLeast(minBufPx)
        val aspect = if (size.height > 1f) size.width / size.height else 1f
        val (haloW, haloH) = if (aspect >= 1f) {
            val w = min(ceil(size.width * 0.4f) / pixelDivisor, effectiveCapPx)
                .roundToInt()
                .coerceAtLeast(minBufPx)
            val h = (w / aspect).roundToInt().coerceIn(minBufPx, effectiveCapInt)
            w to h
        } else {
            val h = min(ceil(size.height * 0.4f) / pixelDivisor, effectiveCapPx)
                .roundToInt()
                .coerceAtLeast(minBufPx)
            val w = (h * aspect).roundToInt().coerceIn(minBufPx, effectiveCapInt)
            w to h
        }

        val densityMul = lerpHaloF(1.45f, 0.55f, softnessNorm)
        val strengthMul = lerpHaloF(1.35f, 0.65f, softnessNorm)
        val grainMul = lerpHaloF(1.5f, 0.5f, softnessNorm)
        val baseBrightness = if (reduceMotion) haloCfg.brightness else brightness
        val baseBassLift = if (reduceMotion) 0f else bassLift

        val shiftFracX = (focalX - 0.5f) * 0.42f
        val shiftFracY = (focalY - 0.5f) * 0.42f
        val angleRad = Math.toRadians(angleDeg.toDouble())
        val absCos = abs(cos(angleRad)).toFloat()
        val absSin = abs(sin(angleRad)).toFloat()
        val safeW = size.width.coerceAtLeast(1f)
        val safeH = size.height.coerceAtLeast(1f)
        val rotCoverScale = if (abs(angleDeg) > 0.01f) {
            maxOf(absCos + (safeH / safeW) * absSin, absCos + (safeW / safeH) * absSin)
        } else {
            1f
        }
        val shiftCoverScale = 1f + 2f * maxOf(abs(shiftFracX), abs(shiftFracY))
        val totalCoverScale = rotCoverScale * shiftCoverScale
        val tx = shiftFracX * size.width
        val ty = shiftFracY * size.height

        clipRect {
            var shaderUsed = false
            if (backdrop != null) {
                haloBaseLayer.clip = false
                haloBaseLayer.record(this, layoutDirection, IntSize(haloW, haloH)) {
                    // Matte gradient base — never a black rect (§24): if this layer is ever drawn
                    // without its RenderEffect, it must show the matte look, not a black frame.
                    drawRect(
                        brush = brushCache.baseLinearBrush(
                            w = haloW.toFloat(),
                            h = haloH.toFloat(),
                            c0Argb = c0Argb,
                            c1Argb = c1Argb,
                            c2Argb = c2Argb,
                            softnessNorm = softnessNorm,
                            angleDeg = angleDeg,
                            focalX = focalX,
                            focalY = focalY,
                        ),
                    )
                    drawRect(
                        brush = brushCache.baseRadialBrush(
                            w = haloW.toFloat(),
                            h = haloH.toFloat(),
                            c0Argb = c0Argb,
                            c1Argb = c1Argb,
                            c2Argb = c2Argb,
                            softnessNorm = softnessNorm,
                            focalX = focalX,
                            focalY = focalY,
                        ),
                    )
                }
                uniforms.widthPx = haloW.toFloat()
                uniforms.heightPx = haloH.toFloat()
                uniforms.color0Argb = c0Argb.toLong()
                uniforms.color1Argb = c1Argb.toLong()
                uniforms.color2Argb = c2Argb.toLong()
                uniforms.uStrength = haloCfg.uStrength * strengthMul
                uniforms.uDensity = haloCfg.uDensity * densityMul
                uniforms.phase = effectivePhase
                uniforms.uSpeed = haloCfg.uSpeed * speedFactor
                uniforms.distance = haloCfg.distance
                uniforms.fovDeg = haloCfg.fovDeg
                uniforms.posX = haloCfg.positionX
                uniforms.rotZDeg = haloCfg.rotationZDeg
                uniforms.brightness = baseBrightness * intensity
                uniforms.grainAmt = 0.032f * grainMul
                uniforms.envAmt = 0.28f
                uniforms.bassLift = baseBassLift * intensity

                val (mode, fx) = backdrop.shaderHost.buildHaloEffect(
                    surfaceKey = surfaceKey,
                    nativeCanvas = drawContext.canvas.nativeCanvas,
                    uniforms = uniforms,
                    onScheduleFrame2 = { backdrop.scheduleFrame2IfNeeded() },
                )
                if (mode == ShaderRenderMode.RUNTIME_SHADER && fx != null) {
                    haloEffectLayer.clip = false
                    haloEffectLayer.renderEffect = fx
                    haloEffectLayer.record(this, layoutDirection, IntSize(haloW, haloH)) {
                        drawLayer(haloBaseLayer)
                    }
                    val pivot = Offset(size.width * 0.5f, size.height * 0.5f)
                    val baseScaleX = size.width / haloW.toFloat()
                    val baseScaleY = size.height / haloH.toFloat()
                    withTransform({
                        translate(left = tx, top = ty)
                        rotate(degrees = angleDeg, pivot = pivot)
                        scale(scaleX = totalCoverScale, scaleY = totalCoverScale, pivot = pivot)
                        scale(scaleX = baseScaleX, scaleY = baseScaleY, pivot = Offset.Zero)
                    }) {
                        drawLayer(haloEffectLayer)
                    }
                    shaderUsed = true
                }
            }
            if (!shaderUsed) {
                // Matte fallback draws its gradient directly and MUST NOT mutate haloEffectLayer:
                // nulling the shared effect here would expose the recorded base content to every
                // already-recorded drawLayer reference from earlier passes (§24).
                drawRect(
                    brush = brushCache.fullLinearBrush(
                        w = size.width,
                        h = size.height,
                        c0Argb = c0Argb,
                        c1Argb = c1Argb,
                        c2Argb = c2Argb,
                        softnessNorm = softnessNorm,
                        angleDeg = angleDeg,
                        focalX = focalX,
                        focalY = focalY,
                    ),
                )
                drawRect(
                    brush = brushCache.fullRadialBrush(
                        w = size.width,
                        h = size.height,
                        c0Argb = c0Argb,
                        c1Argb = c1Argb,
                        c2Argb = c2Argb,
                        softnessNorm = softnessNorm,
                        focalX = focalX,
                        focalY = focalY,
                    ),
                )
            }
            HaloRenderDebug.onDrawPass(shaderUsed)
        }
    }
}

/**
 * Owns the single shared [AudioPlaybackController.haloPhase] clock while a Halo surface is visible.
 * On pause it continues briefly as the controller eases angular velocity to zero, then stops.
 */
@Composable
fun HaloFrameStepper(
    active: Boolean,
    player: AudioPlaybackController,
    reduceMotion: Boolean,
    onTicked: (() -> Unit)? = null,
) {
    val haloCfg = remember { HaloConfig() }
    val isPlaying = player.playbackState == PlaybackUiState.PLAYING
    val shouldRun = active && !reduceMotion

    LaunchedEffect(shouldRun, isPlaying) {
        if (!shouldRun) {
            player.stopHaloMotion()
            return@LaunchedEffect
        }
        var lastNs = 0L
        var accumSec = 0.0
        var keepStepping = true
        while (keepStepping) {
            withFrameNanos { ns ->
                if (lastNs == 0L) {
                    lastNs = ns
                } else {
                    val dt = ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                    lastNs = ns
                    accumSec += dt
                    if (accumSec >= 1.0 / 30.0) {
                        val stillMoving = player.stepHaloFrame(
                            dtSec = accumSec,
                            uSpeed = haloCfg.uSpeed,
                            rangeMin = haloCfg.rangeMin,
                            rangeMax = haloCfg.rangeMax,
                            reduceMotion = reduceMotion,
                        )
                        onTicked?.invoke()
                        accumSec = 0.0
                        if (!isPlaying && !stillMoving) keepStepping = false
                    }
                }
            }
        }
    }
}
