package com.spike.glass.app.glass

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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import com.spike.glass.app.player.AudioPlaybackController
import com.spike.glass.design.glass.ShaderRenderMode
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.player.PauseColorMath
import com.spike.glass.design.player.HaloGradientTuning
import com.spike.glass.design.tokens.HaloConfig
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/** Strict theme-reactive icon ink (`KNOWN-BUGS.md` §18): pure WHITE in dark mode, pure BLACK in light mode. */
fun strictIconInk(isDark: Boolean): Color = if (isDark) Color.White else Color.Black

/**
 * Size-keyed brush cache so the Halo draw path allocates nothing per frame (`§7`): a gradient
 * brush is rebuilt only when its target size changes (i.e., on layout).
 */
private class HaloBrushCache {
    private var baseKeyW = -1f
    private var baseKeyH = -1f
    private var baseKeyF = -1f
    private var baseKeyP = -1f
    private var baseKeyConfig: HaloConfig? = null
    private var baseBrush: Brush? = null
    private var fullKeyW = -1f
    private var fullKeyH = -1f
    private var fullKeyF = -1f
    private var fullKeyP = -1f
    private var fullKeyConfig: HaloConfig? = null
    private var fullBrush: Brush? = null

    private fun gradient(w: Float, h: Float, haloCfg: HaloConfig, pauseFactor: Float, pausedBrightness: Float): Brush =
        Brush.radialGradient(
            colors = listOf(
                Color(PauseColorMath.monoDarkenArgb(haloCfg.color0Argb, pauseFactor, pausedBrightness)),
                Color(PauseColorMath.monoDarkenArgb(haloCfg.color1Argb, pauseFactor, pausedBrightness)),
                Color(PauseColorMath.monoDarkenArgb(haloCfg.color2Argb, pauseFactor, pausedBrightness)),
            ),
            center = Offset(w * 0.28f, h * 0.36f),
            radius = maxOf(w, h) * 0.95f,
        )

    fun baseBrush(w: Float, h: Float, haloCfg: HaloConfig, pauseFactor: Float, pausedBrightness: Float): Brush {
        val cached = baseBrush
        if (cached != null && baseKeyW == w && baseKeyH == h && baseKeyF == pauseFactor && baseKeyP == pausedBrightness && baseKeyConfig == haloCfg) return cached
        val fresh = gradient(w, h, haloCfg, pauseFactor, pausedBrightness)
        baseBrush = fresh
        baseKeyW = w
        baseKeyH = h
        baseKeyF = pauseFactor
        baseKeyP = pausedBrightness
        baseKeyConfig = haloCfg
        return fresh
    }

    fun fullBrush(w: Float, h: Float, haloCfg: HaloConfig, pauseFactor: Float, pausedBrightness: Float): Brush {
        val cached = fullBrush
        if (cached != null && fullKeyW == w && fullKeyH == h && fullKeyF == pauseFactor && fullKeyP == pausedBrightness && fullKeyConfig == haloCfg) return cached
        val fresh = gradient(w, h, haloCfg, pauseFactor, pausedBrightness)
        fullBrush = fresh
        fullKeyW = w
        fullKeyH = h
        fullKeyF = pauseFactor
        fullKeyP = pausedBrightness
        fullKeyConfig = haloCfg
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
 * 1) Coverless mini-player 52dp circle,
 * 2) Coverless Now Playing rounded square card, and
 * 3) Now Playing synced lyrics backdrop.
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
    tuning: HaloGradientTuning = HaloGradientTuning(),
    modifier: Modifier = Modifier,
    maxBufferPx: Int = 128,
) {
    val backdrop = LocalGlassBackdrop.current
    val haloCfg = remember(tuning) { tuning.toHaloConfig() }
    val safeTuning = remember(tuning) { tuning.sanitized() }
    val haloBaseLayer = rememberGraphicsLayer()
    val haloEffectLayer = rememberGraphicsLayer()
    val uniforms = remember { HaloUniforms() }
    val surfaceKey = remember { Any() }
    val brushCache = remember { HaloBrushCache() }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val frameVer = backdrop?.frameVersion?.intValue ?: 0
        val capPx = maxBufferPx.coerceIn(32, 128).toFloat()
        val aspect = if (size.height > 1f) size.width / size.height else 1f
        val (haloW, haloH) = if (aspect >= 1f) {
            val w = min(ceil(size.width * 0.4f), capPx).roundToInt().coerceAtLeast(32)
            val h = (w / aspect).roundToInt().coerceIn(32, capPx.toInt())
            w to h
        } else {
            val h = min(ceil(size.height * 0.4f), capPx).roundToInt().coerceAtLeast(32)
            val w = (h * aspect).roundToInt().coerceIn(32, capPx.toInt())
            w to h
        }

        var shaderUsed = false
        if (backdrop != null) {
            haloBaseLayer.clip = false
            haloBaseLayer.record(this, layoutDirection, IntSize(haloW, haloH)) {
                // Matte gradient base — never a black rect (§24): if this layer is ever drawn
                // without its RenderEffect, it must show the matte look, not a black frame.
                drawRect(brush = brushCache.baseBrush(haloW.toFloat(), haloH.toFloat(), haloCfg, pauseFactor, safeTuning.pausedBrightness))
            }
            uniforms.widthPx = haloW.toFloat()
            uniforms.heightPx = haloH.toFloat()
            uniforms.color0Argb = PauseColorMath.monoDarkenArgb(haloCfg.color0Argb, pauseFactor, safeTuning.pausedBrightness)
            uniforms.color1Argb = PauseColorMath.monoDarkenArgb(haloCfg.color1Argb, pauseFactor, safeTuning.pausedBrightness)
            uniforms.color2Argb = PauseColorMath.monoDarkenArgb(haloCfg.color2Argb, pauseFactor, safeTuning.pausedBrightness)
            uniforms.uStrength = haloCfg.uStrength
            uniforms.uDensity = haloCfg.uDensity
            uniforms.phase = phase
            uniforms.uSpeed = haloCfg.uSpeed
            uniforms.distance = haloCfg.distance
            uniforms.fovDeg = haloCfg.fovDeg
            uniforms.posX = haloCfg.positionX
            uniforms.rotZDeg = haloCfg.rotationZDeg
            uniforms.brightness = if (reduceMotion) haloCfg.brightness else brightness * (safeTuning.brightness / HaloConfig().brightness)
            uniforms.grainAmt = safeTuning.grainAmount
            uniforms.envAmt = safeTuning.environmentAmount
            uniforms.bassLift = if (reduceMotion) 0f else bassLift * safeTuning.bassLiftGain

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
                scale(
                    scaleX = size.width / haloW.toFloat(),
                    scaleY = size.height / haloH.toFloat(),
                    pivot = Offset.Zero,
                ) {
                    drawLayer(haloEffectLayer)
                }
                shaderUsed = true
            }
        }
        if (!shaderUsed) {
            // Matte fallback draws its gradient directly and MUST NOT mutate haloEffectLayer:
            // nulling the shared effect here would expose the recorded base content to every
            // already-recorded drawLayer reference from earlier passes (§24).
            drawRect(brush = brushCache.fullBrush(size.width, size.height, haloCfg, pauseFactor, safeTuning.pausedBrightness))
        }
        HaloRenderDebug.onDrawPass(shaderUsed)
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
