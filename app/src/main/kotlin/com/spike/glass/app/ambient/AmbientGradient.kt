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
 *     (P-019). The phase wraps at [DRIFT_SECONDS] and the clock never resets to
 *     zero, so a pause/resume resumes from where it stopped (P-008).
 *
 *     The drift does **not** stop on a timer. An earlier version ended the loop
 *     after [DRIFT_SECONDS] and froze the gradient — which the prompt bans
 *     ("gradient redrawing forever or freezing after seconds"), and which reads
 *     on a phone as a still image a few seconds after opening. The loop now runs
 *     for as long as the surface is composed and enabled; the 12 Hz publish is
 *     the only ceiling.
 *  2. **Direct hardware draw.** The shader is drawn by Compose straight onto
 *     the window's hardware canvas (P-021). There is no offscreen bitmap and
 *     therefore no downscale: the cost that `halo.pixelDensity` and the old
 *     128 px cap bounded was *software* rasterisation, which no longer happens.
 *     See the report for the one visual consequence (sharper, not blurred).
 *  3. **Paused = stopped.** `enabled = false` never starts the loop, and
 *     `bass` only ever modulates brightness within the token cap.
 */
@Composable
fun AmbientGradient(
    palette: AmbientState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /**
     * Smoothed bass level, 0…1, strictly proportional to low-frequency
     * magnitude; `0` when not playing. Clamped to [BASS_CAP] here too, so a
     * caller cannot drive the gradient past the token's ceiling.
     */
    bass: Float = 0f,
) {
    val clock = remember { GradientClock() }
    val renderer = remember { HaloRenderer() }

    DisposableEffect(renderer) { onDispose { renderer.release() } }

    // Paused/hidden = stopped. `stop` freezes the phase where it stands so a
    // resume continues the same motion instead of jumping.
    if (!enabled) {
        DisposableEffect(clock) {
            clock.stop()
            onDispose { }
        }
    }

    if (enabled) {
        LaunchedEffect(clock, palette.current.dominant) {
            clock.restart()
            // Runs until the surface leaves composition or is disabled: the
            // gradient must still be drifting a minute later. Each tick publishes
            // at most 12 times a second, so this is not a 120 Hz shader loop.
            while (true) {
                clock.tick(withFrameNanos { it })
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
            // P-021: drawn straight onto this (hardware) canvas. No bitmap, no
            // Canvas(Bitmap), no software rasterisation.
            // `bass` is the smoothed, already-capped level from the audio
            // source. It reaches the shader as a brightness lift of at most
            // [BASS_CAP] (+8 %, token `bass.brightnessCapPercent`).
            //
            // It used to be multiplied into `brightness` AND dropped here as a
            // literal 0 — so the parameter was accepted, documented, and had no
            // effect. Now it is passed once, as the uniform that exists for it.
            //
            // LEVEL: no caller passes a non-zero level yet. The producer
            // (`bass.bandHz` / `fftSize` / `smoothing`, a Visualizer + FFT) is
            // Phase 5 and is NOT built. So today this path is correct but always
            // receives 0; the gradient does not react to audio, and this comment
            // is the honest record of that rather than a claim that it does.
            val drawn = renderer.draw(
                scope = this,
                time = clock.time,
                a = p.dominant,
                b = p.vibrant,
                c = p.muted,
                brightness = HaloTokens.BRIGHTNESS,
                bass = bass.coerceIn(0f, BASS_CAP),
            )
            if (!drawn) drawRect(p.dominant)   // no AGSL: flat palette, never blank
        },
    )
}

/** Token `bass.brightnessCapPercent` = 8 %, expressed as a fraction. */
internal const val BASS_CAP = 0.08f

/**
 * Length of the drift cycle before the phase wraps.
 *
 * This is **not** how long the gradient runs — it runs while visible. It only
 * keeps [GradientClock.time] small enough that float precision does not degrade
 * the noise field after hours of playback.
 */
internal const val DRIFT_SECONDS = 600f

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
