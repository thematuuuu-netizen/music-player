package com.spike.glass.app.ambient

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.spike.glass.design.palette.AmbientPalette

/**
 * The Halo gradient surface.
 *
 * Placement (`docs/specs/performance.md`, P-008): only where nothing is copied —
 * the no-cover artwork slot, the mini-player's circular cover when the song has
 * none, and the lyrics background. Never behind a cover, never behind lists.
 *
 * Three cost rules, all enforced here:
 *  1. **Continuous motion, bounded work.** The drift never stops while it is
 *     enabled — a halo that freezes reads as a still image, not as ambient
 *     light. What is bounded is the frame rate: state is published at 12 Hz,
 *     so the shader runs 12 times a second however fast the display is
 *     (P-019). The phase wraps at [DRIFT_SECONDS] and the clock is never reset
 *     to zero, so a pause/resume resumes from where it stopped (P-008).
 *  2. **Capped resolution.** Rendered offscreen at `pixelDensity` (token 0.4)
 *     or at [pixelDensityCap] when the caller wants a smaller target, then
 *     upscaled by the draw. The shader cost follows the square of that scale.
 *  3. **Paused = stopped.** `enabled = false` never starts the loop, and
 *     `bass` only ever modulates brightness within the token cap.
 */
@Composable
fun AmbientGradient(
    palette: AmbientState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Mini-player circle: cap the render edge at this many device px. `0` = token density. */
    pixelDensityCap: Int = 0,
    /** Smoothed bass level 0…1 (already capped); `0` when not playing. */
    bass: Float = 0f,
) {
    val clock = remember { GradientClock() }
    val renderer = remember { HaloRenderer() }
    // Reused draw-phase objects: no allocation per frame (P-019).
    val dst = remember { android.graphics.RectF() }

    DisposableEffect(renderer) { onDispose { renderer.release() } }

    if (enabled) {
        LaunchedEffect(clock, palette.current.dominant) {
            clock.restart()
            while (clock.tick(withFrameNanos { it })) {
                // Rendering happens in the draw phase; the tick only advances
                // the shared time so the draw and the clock agree.
            }
        }
    }

    Box(
        modifier.fillMaxSize().drawBehind {
            if (!enabled) {
                drawRect(palette.current.dominant)
                return@drawBehind
            }
            val p = mix(palette.previous, palette.current, palette.progress)
            val scale = if (pixelDensityCap > 0) {
                (pixelDensityCap / maxOf(size.width, size.height, 1f)).coerceIn(0.2f, 1f)
            } else {
                HaloTokens.PIXEL_DENSITY
            }
            val bmp = renderer.render(
                widthPx = size.width.toInt(),
                heightPx = size.height.toInt(),
                time = clock.time,
                a = p.dominant,
                b = p.vibrant,
                c = p.muted,
                pixelDensity = scale,
                brightness = HaloTokens.BRIGHTNESS * (1f + bass.coerceIn(0f, BASS_CAP)),
                bass = 0f,
            ) ?: return@drawBehind
            dst.set(0f, 0f, size.width, size.height)
            drawIntoCanvas { canvas -> canvas.nativeCanvas.drawBitmap(bmp, null, dst, null) }
        },
    )
}

/** Token `bass.brightnessCapPercent` = 8 %, expressed as a fraction. */
internal const val BASS_CAP = 0.08f

/** Seconds of drift after a palette change; then zero frames (P-019). */
internal const val DRIFT_SECONDS = 14f

private fun mix(from: AmbientPalette?, to: AmbientPalette, t: Float): AmbientPalette {
    if (from == null || t >= 1f) return to
    fun blend(a: Color, b: Color, f: Float): Color = Color(
        red = a.red + (b.red - a.red) * f,
        green = a.green + (b.green - a.green) * f,
        blue = a.blue + (b.blue - a.blue) * f,
        alpha = 1f,
    )
    return AmbientPalette(
        dominant = blend(from.dominant, to.dominant, t),
        vibrant = blend(from.vibrant, to.vibrant, t),
        muted = blend(from.muted, to.muted, t),
        meanLuma = to.meanLuma,
    )
}

/**
 * Slow clock, quantised to 12 fps. `tick` returns `false` once the bounded drift
 * window is spent, which ends the calling loop; the time value stays where it is
 * (never reset), so the gradient freezes instead of jumping.
 */
internal class GradientClock {

    var time by mutableFloatStateOf(0f)
        private set

    private var startNanos = 0L
    private var lastPublishNanos = 0L
    private var drifting = false
    private var elapsedBase = 0f

    /** Begins (or resumes) a drift window from the current phase. */
    fun restart() {
        startNanos = 0L
        lastPublishNanos = 0L
        elapsedBase = time
        drifting = true
    }

    /**
     * Advances the clock. Returns `false` only when the caller unfroze it.
     *
     * The drift is **continuous**, not a 14 s window that ends: the halo is the
     * visual for "this track has no artwork", so it must still be moving when
     * the user looks at it a minute later. What is bounded is the *work*, not
     * the motion — [PUBLISH_INTERVAL_NANOS] publishes 12 states a second, so a
     * 120 Hz display does not drive 120 shader frames.
     */
    fun tick(nowNanos: Long): Boolean {
        if (!drifting) return false
        if (startNanos == 0L) {
            startNanos = nowNanos
            lastPublishNanos = nowNanos
            return true
        }
        if (nowNanos - lastPublishNanos < PUBLISH_INTERVAL_NANOS) return true
        lastPublishNanos = nowNanos
        val elapsed = (nowNanos - startNanos) / 1_000_000_000f
        time = (elapsedBase + elapsed) % DRIFT_SECONDS
        return true
    }

    /** Freezes the clock where it stands; [restart] resumes from the same phase. */
    fun stop() {
        drifting = false
    }

    private companion object {
        const val PUBLISH_INTERVAL_NANOS = 1_000_000_000L / 12
    }
}
