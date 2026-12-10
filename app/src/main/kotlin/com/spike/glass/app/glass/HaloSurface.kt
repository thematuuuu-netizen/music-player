package com.spike.glass.app.glass

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.spike.glass.design.tokens.HaloConfig
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/** Strict theme-reactive icon ink (`KNOWN-BUGS.md` §18): pure WHITE in dark mode, pure BLACK in light mode. */
fun strictIconInk(isDark: Boolean): Color = if (isDark) Color.White else Color.Black

/**
 * Hardware-gated animated 3D Halo surface (`HALO_AGSL`) whose internal render buffer is strictly
 * capped at `<= 128px` (`maxBufferPx`) per side for lightweight GPU draw across:
 * 1) Coverless mini-player 52dp circle,
 * 2) Coverless Now Playing rounded square card, and
 * 3) Now Playing synced lyrics backdrop.
 */
@Composable
fun AnimatedHaloSurface(
    phase: Float,
    brightness: Float,
    bassLift: Float,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    maxBufferPx: Int = 128,
) {
    val backdrop = LocalGlassBackdrop.current
    val haloCfg = remember { HaloConfig() }
    val haloBaseLayer = rememberGraphicsLayer()
    val haloEffectLayer = rememberGraphicsLayer()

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
                drawRect(Color.Black, size = Size(haloW.toFloat(), haloH.toFloat()))
            }
            val uniforms = HaloUniforms(
                widthPx = haloW.toFloat(),
                heightPx = haloH.toFloat(),
                color0Argb = haloCfg.color0Argb,
                color1Argb = haloCfg.color1Argb,
                color2Argb = haloCfg.color2Argb,
                uStrength = haloCfg.uStrength,
                uDensity = haloCfg.uDensity,
                phase = phase,
                uSpeed = haloCfg.uSpeed,
                distance = haloCfg.distance,
                fovDeg = haloCfg.fovDeg,
                posX = haloCfg.positionX,
                rotZDeg = haloCfg.rotationZDeg,
                brightness = if (reduceMotion) haloCfg.brightness else brightness,
                grainAmt = 0.032f,
                envAmt = 0.28f,
                bassLift = if (reduceMotion) 0f else bassLift,
            )
            val (mode, fx) = backdrop.shaderHost.buildHaloEffect(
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
            haloEffectLayer.renderEffect = null
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(haloCfg.color0Argb),
                        Color(haloCfg.color1Argb),
                        Color(haloCfg.color2Argb),
                    ),
                    center = Offset(size.width * 0.28f, size.height * 0.36f),
                    radius = size.maxDimension * 0.95f,
                ),
            )
        }
    }
}

/**
 * Steps [AudioPlaybackController.haloPhase] at ~30 fps ONLY while a visible Halo surface is
 * actively playing (`isPlaying && !reduceMotion`). Freezes completely at rest/paused.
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
    val shouldRun = active && isPlaying && !reduceMotion

    LaunchedEffect(shouldRun) {
        if (!shouldRun) return@LaunchedEffect
        var lastNs = 0L
        var accumSec = 0.0
        while (shouldRun) {
            withFrameNanos { ns ->
                if (lastNs == 0L) {
                    lastNs = ns
                } else {
                    val dt = ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                    lastNs = ns
                    accumSec += dt
                    if (accumSec >= 1.0 / 30.0) {
                        player.stepHaloFrame(
                            dtSec = accumSec,
                            uSpeed = haloCfg.uSpeed,
                            rangeMin = haloCfg.rangeMin,
                            rangeMax = haloCfg.rangeMax,
                            reduceMotion = reduceMotion,
                        )
                        onTicked?.invoke()
                        accumSec = 0.0
                    }
                }
            }
        }
    }
}
