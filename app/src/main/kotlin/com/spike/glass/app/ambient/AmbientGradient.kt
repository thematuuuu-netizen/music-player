package com.spike.glass.app.ambient

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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
 * The soft ambient gradient.
 *
 * Placement (master prompt Phase 4) — only where nothing is copied: the
 * no-cover artwork slot (Now Playing + mini-player) and behind the lyrics
 * view. Never behind the dock or lists (they are opaque).
 *
 * Cost discipline:
 *  - one AGSL program, compiled once and reused;
 *  - only uniforms change per frame, and the clock is quantised to 12 fps
 *    because the motion completes in ~40 s — no need for 120 fps redraws;
 *  - the ticker lives in a `LaunchedEffect`, so leaving composition (screen
 *    closed, lyrics hidden) stops it completely;
 *  - the drift is **bounded**: it runs for [DRIFT_SECONDS] after a palette
 *    arrives, then the clock latches and the loop returns, so an idle screen
 *    schedules zero frames (master prompt: zero tickers/shader work at rest);
 *  - `enabled = false` never schedules a frame at all;
 *  - a palette change cross-fades by mixing colours, no shader rebuild.
 *
 * shadergradient (ruucm/shadergradient) inspired the soft drifting
 * composition of three colours only; no code is copied and no web stack is
 * involved.
 */
@Composable
fun AmbientGradient(
    palette: AmbientState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val clock = remember { GradientClock() }
    if (enabled) {
        // Restarts on every palette change (new cover), so the drift animates
        // when something actually changed and then settles.
        LaunchedEffect(clock, palette.current.dominant) {
            clock.restart()
            while (clock.tick(withFrameNanos { it })) {
                // tick returns false once the bounded drift window is spent.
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
            drawIntoCanvas { canvas ->
                clock.draw(
                    canvas = canvas.nativeCanvas,
                    width = size.width,
                    height = size.height,
                    a = p.dominant,
                    b = p.vibrant,
                    c = p.muted,
                    time = clock.time,
                )
            }
        },
    )
}

private fun Color.toAndroid(): Int = android.graphics.Color.argb(
    (alpha * 255).toInt(),
    (red * 255).toInt(),
    (green * 255).toInt(),
    (blue * 255).toInt(),
)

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
 * Compiles the shader once, holds the slow clock, paints. State writes are
 * quantised to 12 fps so the draw phase wakes ~12 times a second instead of
 * once per displayed frame — the gradient is deliberately slow.
 */
internal class GradientClock {

    var time by mutableFloatStateOf(0f)
        private set

    private var startNanos = 0L
    private var lastPublishNanos = 0L
    private var drifting = false
    private var shader: RuntimeShader? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Begins a fresh bounded drift window (called when a palette arrives). */
    fun restart() {
        startNanos = 0L
        lastPublishNanos = 0L
        drifting = true
    }

    /**
     * Advances the clock. Returns `false` when the drift window has been spent,
     * which ends the calling `LaunchedEffect` — at rest there is no ticker.
     */
    fun tick(nowNanos: Long): Boolean {
        if (!drifting) return false
        if (startNanos == 0L) {
            startNanos = nowNanos
            lastPublishNanos = nowNanos
            return true
        }
        val elapsed = nowNanos - startNanos
        if (elapsed >= DRIFT_DURATION_NANOS) {
            drifting = false
            // Settle on the canonical phase so the resting gradient is the
            // same picture on every launch (determinism), not wherever the
            // drift happened to stop.
            time = 0f
            return false
        }
        if (nowNanos - lastPublishNanos < PUBLISH_INTERVAL_NANOS) return true
        lastPublishNanos = nowNanos
        time = elapsed / 1_000_000_000f
        return true
    }

    fun draw(
        canvas: android.graphics.Canvas,
        width: Float,
        height: Float,
        a: Color,
        b: Color,
        c: Color,
        time: Float,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            canvas.drawColor(a.toAndroid())
            return
        }
        val program = shader ?: RuntimeShader(SOFT_GRADIENT_AGSL).also { shader = it }
        program.setFloatUniform("uSize", width, height)
        program.setFloatUniform("uTime", time)
        program.setFloatUniform("uA", a.red, a.green, a.blue)
        program.setFloatUniform("uB", b.red, b.green, b.blue)
        program.setFloatUniform("uC", c.red, c.green, c.blue)
        paint.shader = program
        canvas.drawRect(0f, 0f, width, height, paint)
    }

    private companion object {
        const val PUBLISH_INTERVAL_NANOS = 1_000_000_000L / 12

        /**
         * How long the gradient drifts after a palette change. 14 s is long
         * enough to read as alive while the user looks at a new cover, short
         * enough that an idle device returns to zero frames.
         */
        const val DRIFT_DURATION_NANOS = 14_000_000_000L

        /**
         * Three soft blobs drifting on slow sine paths over the dominant
         * tone; a short straight-line evaluation, no loops, no textures.
         */
        val SOFT_GRADIENT_AGSL = """
            uniform float2 uSize;
            uniform float uTime;
            uniform float3 uA;
            uniform float3 uB;
            uniform float3 uC;

            half4 main(float2 coord) {
                float2 uv = coord / max(uSize, float2(1.0));
                float t = uTime * 0.157;
                float2 p1 = float2(0.32 + 0.10 * sin(t), 0.34 + 0.08 * cos(t * 0.8));
                float2 p2 = float2(0.70 + 0.09 * cos(t * 0.7), 0.42 + 0.10 * sin(t * 0.9));
                float2 p3 = float2(0.50 + 0.12 * sin(t * 0.5 + 1.7), 0.78 + 0.06 * cos(t * 0.6));
                float d1 = length(uv - p1);
                float d2 = length(uv - p2);
                float d3 = length(uv - p3);
                float w1 = exp(-d1 * d1 * 5.5);
                float w2 = exp(-d2 * d2 * 4.5);
                float w3 = exp(-d3 * d3 * 6.0);
                float3 col = uA * 0.35 + uB * w2 * 0.65 + uC * w3 * 0.55 + uB * w1 * 0.35;
                col /= max(1.0, 0.35 + w1 * 0.35 + w2 * 0.65 + w3 * 0.55);
                col *= 0.92 + 0.16 * (1.0 - uv.y);
                return half4(col, 1.0);
            }
        """.trimIndent()
    }
}
