package com.spike.glass.app.glass
import com.spike.glass.app.ui.GradientSectionConfig
import com.spike.glass.app.ui.GradientSectionId
import com.spike.glass.app.ui.LocalGradientTuningController

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.tracing.trace
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.spike.glass.app.perf.AmbientClock
import com.spike.glass.app.player.AudioPlaybackController
import com.spike.glass.design.glass.ShaderRenderMode
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.player.PauseColorMath
import com.spike.glass.design.tokens.HaloConfig
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/** Strict theme-reactive icon ink (`KNOWN-BUGS.md` §18): pure WHITE in dark mode, pure BLACK in light mode. */
fun strictIconInk(isDark: Boolean): Color = if (isDark) Color.White else Color.Black

private fun lerpHaloF(start: Float, stop: Float, t: Float): Float = start + (stop - start) * t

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
 * Size-keyed brush cache so the Halo draw path allocates nothing per frame (`§7`): a gradient
 * brush is rebuilt only when its target size, pause factor, or softness changes.
 */
private class HaloBrushCache {
    private var baseKeyW = -1f
    private var baseKeyH = -1f
    private var baseKeyF = -1f
    private var baseKeyS = -1f
    private var baseBrush: Brush? = null
    private var fullKeyW = -1f
    private var fullKeyH = -1f
    private var fullKeyF = -1f
    private var fullKeyS = -1f
    private var fullBrush: Brush? = null

    private fun gradient(
        w: Float,
        h: Float,
        haloCfg: HaloConfig,
        pauseFactor: Float,
        softnessNorm: Float,
    ): Brush {
        val radiusMul = lerpHaloF(0.55f, 1.35f, softnessNorm)
        return Brush.radialGradient(
            colors = listOf(
                Color(PauseColorMath.monoDarkenArgb(haloCfg.color0Argb, pauseFactor)),
                Color(PauseColorMath.monoDarkenArgb(haloCfg.color1Argb, pauseFactor)),
                Color(PauseColorMath.monoDarkenArgb(haloCfg.color2Argb, pauseFactor)),
            ),
            center = Offset(w * 0.28f, h * 0.36f),
            radius = maxOf(w, h) * radiusMul,
        )
    }

    fun baseBrush(
        w: Float,
        h: Float,
        haloCfg: HaloConfig,
        pauseFactor: Float,
        softnessNorm: Float,
    ): Brush {
        val cached = baseBrush
        if (cached != null && baseKeyW == w && baseKeyH == h && baseKeyF == pauseFactor && baseKeyS == softnessNorm) {
            return cached
        }
        val fresh = gradient(w, h, haloCfg, pauseFactor, softnessNorm)
        baseBrush = fresh
        baseKeyW = w
        baseKeyH = h
        baseKeyF = pauseFactor
        baseKeyS = softnessNorm
        return fresh
    }

    fun fullBrush(
        w: Float,
        h: Float,
        haloCfg: HaloConfig,
        pauseFactor: Float,
        softnessNorm: Float,
    ): Brush {
        val cached = fullBrush
        if (cached != null && fullKeyW == w && fullKeyH == h && fullKeyF == pauseFactor && fullKeyS == softnessNorm) {
            return cached
        }
        val fresh = gradient(w, h, haloCfg, pauseFactor, softnessNorm)
        fullBrush = fresh
        fullKeyW = w
        fullKeyH = h
        fullKeyF = pauseFactor
        fullKeyS = softnessNorm
        return fresh
    }
}

/**
 * Last-recorded state for the two shared Halo layers. One backdrop draw pass is not the
 * only pass per frame: every QWEA0 glass view capturing the backdrop re-executes this
 * Canvas (and a system screenshot replays it again), all with IDENTICAL uniforms. The
 * old code re-recorded both layers on every pass; now a pass records only when the
 * uniform set, buffer size or canvas hardware-ness actually changed, and otherwise
 * replays the existing layer content — same pixels, a fraction of the work.
 */
private class HaloRecordState {
    val uniforms: HaloUniforms = HaloUniforms()
    var widthPx: Float = 0f
    var heightPx: Float = 0f
    var wasHardwareCanvas: Boolean = false
    var hasRecorded: Boolean = false
    var lastShaderUsed: Boolean = false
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
 * - `blur`, `pixel`, `speed`, `intensity`, `softness` apply in real time.
 *
 * `KNOWN-BUGS.md` §24 fix: the two remembered layers are reused across draw passes (window pass
 * and QWEA0 glass backdrop-capture passes), so their content must NEVER degrade to black and the
 * shared effect must NEVER be nulled:
 * - `haloBaseLayer` records the matte radial gradient (not a black rect), so any pass that ever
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
    alphaScale: Float = 1f,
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
    val matteAlpha = intensity.coerceIn(0f, 1f)
    // Phase 1: surface alpha is applied inside the draw (shader uAlpha / paint alpha),
    // never as a layer alpha — a persistent alpha<1 on this full-size Canvas made HWUI
    // allocate a full-screen saveLayer on every pass (window + every glass capture).
    val effectiveAlpha = (matteAlpha * alphaScale.coerceIn(0f, 1f)).coerceIn(0f, 1f)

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
    val haloBaseLayer = rememberGraphicsLayer()
    val haloEffectLayer = rememberGraphicsLayer()
    val uniforms = remember { HaloUniforms() }
    val surfaceKey = remember { Any() }
    val brushCache = remember { HaloBrushCache() }
    val haloRecordState = remember { HaloRecordState() }
    val phaseTracker = remember { HaloPhaseTracker() }
    val effectivePhase = phaseTracker.advance(phase, speedFactor)

    Canvas(
        modifier = if (composeBlurEffect != null) {
            modifier.graphicsLayer { renderEffect = composeBlurEffect }
        } else {
            modifier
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

        var shaderUsed = false
        if (backdrop != null) {
            uniforms.widthPx = haloW.toFloat()
            uniforms.heightPx = haloH.toFloat()
            uniforms.color0Argb = PauseColorMath.monoDarkenArgb(haloCfg.color0Argb, pauseFactor)
            uniforms.color1Argb = PauseColorMath.monoDarkenArgb(haloCfg.color1Argb, pauseFactor)
            uniforms.color2Argb = PauseColorMath.monoDarkenArgb(haloCfg.color2Argb, pauseFactor)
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
            uniforms.uAlpha = effectiveAlpha

            val isHardwareCanvas = drawContext.canvas.nativeCanvas.isHardwareAccelerated
            val mustRecord = !haloRecordState.hasRecorded ||
                haloRecordState.widthPx != haloW.toFloat() ||
                haloRecordState.heightPx != haloH.toFloat() ||
                haloRecordState.uniforms != uniforms ||
                haloRecordState.wasHardwareCanvas != isHardwareCanvas
            if (mustRecord) {
                haloBaseLayer.clip = false
                trace("halo.record.base") { haloBaseLayer.record(this, layoutDirection, IntSize(haloW, haloH)) {
                    // Matte gradient base — never a black rect (§24): if this layer is ever drawn
                    // without its RenderEffect, it must show the matte look, not a black frame.
                    drawRect(
                        brush = brushCache.baseBrush(
                            w = haloW.toFloat(),
                            h = haloH.toFloat(),
                            haloCfg = haloCfg,
                            pauseFactor = pauseFactor,
                            softnessNorm = softnessNorm,
                        ),
                    )
                } }
                val (mode, fx) = backdrop.shaderHost.buildHaloEffect(
                    surfaceKey = surfaceKey,
                    nativeCanvas = drawContext.canvas.nativeCanvas,
                    uniforms = uniforms,
                    onScheduleFrame2 = { backdrop.scheduleFrame2IfNeeded() },
                )
                if (mode == ShaderRenderMode.RUNTIME_SHADER && fx != null) {
                    haloEffectLayer.clip = false
                    haloEffectLayer.renderEffect = fx
                    trace("halo.record.effect") { haloEffectLayer.record(this, layoutDirection, IntSize(haloW, haloH)) {
                        drawLayer(haloBaseLayer)
                    } }
                    shaderUsed = true
                }
                haloRecordState.uniforms.copyFrom(uniforms)
                haloRecordState.widthPx = haloW.toFloat()
                haloRecordState.heightPx = haloH.toFloat()
                haloRecordState.wasHardwareCanvas = isHardwareCanvas
                haloRecordState.lastShaderUsed = shaderUsed
                haloRecordState.hasRecorded = true
            } else {
                // Identical uniforms/size/canvas as the last record (e.g. a glass
                // backdrop-capture pass or a screenshot replay in the same frame):
                // replay the existing layers instead of re-recording them.
                shaderUsed = haloRecordState.lastShaderUsed
            }
            if (shaderUsed) {
                scale(
                    scaleX = size.width / haloW.toFloat(),
                    scaleY = size.height / haloH.toFloat(),
                    pivot = Offset.Zero,
                ) {
                    drawLayer(haloEffectLayer)
                }
            }
        }
        if (!shaderUsed) {
            // Matte fallback draws its gradient directly and MUST NOT mutate haloEffectLayer:
            // nulling the shared effect here would expose the recorded base content to every
            // already-recorded drawLayer reference from earlier passes (§24).
            drawRect(
                alpha = effectiveAlpha,
                brush = brushCache.fullBrush(
                    w = size.width,
                    h = size.height,
                    haloCfg = haloCfg,
                    pauseFactor = pauseFactor,
                    softnessNorm = softnessNorm,
                ),
            )
        }
        HaloRenderDebug.onDrawPass(shaderUsed)
    }
}

/**
 * Owns the single shared [AudioPlaybackController.haloPhase] clock while a Halo surface is visible.
 * Phase 3: stepping is driven by the shared [AmbientClock] ticks (60 Hz at 120 Hz display)
 * instead of an owned `withFrameNanos` loop. While paused/offscreen no consumer is registered,
 * the clock emits nothing, and this coroutine parks on the tick flow at zero frame cost; the
 * halo freezes at its last phase instead of easing out over frames nobody draws.
 */
@Composable
fun HaloFrameStepper(
    active: Boolean,
    player: AudioPlaybackController,
    reduceMotion: Boolean,
    clock: AmbientClock,
    onTicked: (() -> Unit)? = null,
) {
    val haloCfg = remember { HaloConfig() }
    val shouldRun = active && !reduceMotion

    LaunchedEffect(shouldRun, clock) {
        if (!shouldRun) {
            player.stopHaloMotion()
            return@LaunchedEffect
        }
        var lastTickNs = clock.tickNanos
        while (isActive) {
            val tickNs = snapshotFlow { clock.tickNanos }.first { it != lastTickNs }
            val gapNs = tickNs - lastTickNs
            lastTickNs = tickNs
            if (gapNs <= 0L || gapNs > 100_000_000L) continue
            val playingNow = player.playbackState == PlaybackUiState.PLAYING
            val stillMoving = player.stepHaloFrame(
                dtSec = gapNs / 1_000_000_000.0,
                uSpeed = haloCfg.uSpeed,
                rangeMin = haloCfg.rangeMin,
                rangeMax = haloCfg.rangeMax,
                reduceMotion = reduceMotion,
            )
            onTicked?.invoke()
            if (!playingNow && !stillMoving) break
        }
    }
}
