package com.spike.glass.app.perf

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.tracing.trace
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

/**
 * Phase 3 — the ONE shared ambient clock for every continuous ambient animation.
 *
 * Why: before this clock each ambient source owned its own `withFrameNanos` loop, all
 * waking at the display rate while playing (2026-12-21 Perfetto: full-screen Drawing
 * 110–118/s in Now Playing and 115/s in Library, buffer stuffing dominant). The loops
 * now collapse into a single deterministic loop here.
 *
 * Contract:
 * - The loop runs ONLY while at least one consumer is registered (see
 *   [rememberAmbientConsumer]); at zero consumers it is fully cancelled (0 ticks/s,
 *   proved paused / in Recents where no surface registers).
 * - Emitted phase advances in vsync buckets: the divisor is
 *   `round(16.7 / measuredVsyncPeriodMs).coerceAtLeast(1)` — at 120 Hz (8.33 ms) the
 *   divisor is 2, i.e. a 60 Hz ambient tick. On skipped vsyncs nothing is written:
 *   no snapshot write, no layout, no draw. No `delay()` scheduling anywhere.
 * - [tickNanos] is a pure function of wall-clock frame time, so every consumer phase
 *   derived from it keeps identical speed/look and cannot jump on pause/resume or on
 *   a divisor change (a divisor change only shifts bucket boundaries by < 1 bucket).
 * - Consumers read [tickNanos] ONLY inside draw lambdas (Canvas / drawBehind /
 *   drawWithContent via [ambientTickNanos]); never in composition or layout. A paused
 *   or covered surface registers no consumer, reads nothing, and keeps drawing its
 *   last phase frozen.
 * - Springs/Animatables for touch, entry and press are NOT driven by this clock and
 *   are untouched.
 *
 * Diagnostics (debug builds): [measuredVsyncPeriodMs], [activeDivisor],
 * [activeConsumers], [ticksPerSecond], plus trace sections `ambient.tick` (per emit)
 * and `ambient.src.<name>` (per source read in draw).
 */
class AmbientClock {
    /** Last emitted bucket time (absolute frame nanos). Written ONLY when a bucket advances. */
    var tickNanos by mutableLongStateOf(0L)
        private set

    /** Monotonic emitted-bucket index corresponding to [tickNanos]. */
    var tickIndex by mutableLongStateOf(0L)
        private set

    /** Registered consumer count; the runner loop exists only while this is > 0. */
    var activeConsumers by mutableIntStateOf(0)
        private set

    /** EMA of measured consecutive frame deltas, ms. 8.33 ms on this 120 Hz-only display. */
    var measuredVsyncPeriodMs by mutableFloatStateOf(0f)
        private set

    /** Currently applied vsync divisor (60 Hz ambient at 120 Hz display => 2). */
    var activeDivisor by mutableIntStateOf(1)
        private set

    /** Emitted ticks in the last completed 1 s window (diagnostics). */
    var ticksPerSecond by mutableIntStateOf(0)
        private set

    /** True while the runner loop is alive. */
    var running by mutableIntStateOf(0)
        private set

    internal val consumers = mutableSetOf<String>()

    internal fun setMeasuredVsync(ms: Float) {
        if (measuredVsyncPeriodMs != ms) measuredVsyncPeriodMs = ms
    }

    internal fun setDivisor(divisor: Int) {
        if (activeDivisor != divisor) activeDivisor = divisor
    }

    internal fun publishTick(tickNanosValue: Long, tickIndexValue: Long) {
        tickNanos = tickNanosValue
        tickIndex = tickIndexValue
    }

    internal fun setTicksPerSecond(value: Int) {
        ticksPerSecond = value
    }

    internal fun setRunning(value: Boolean) {
        running = if (value) 1 else 0
    }

    internal fun acquire(name: String): Boolean {
        if (!consumers.add(name)) return false
        activeConsumers = consumers.size
        return true
    }

    internal fun release(name: String): Boolean {
        if (!consumers.remove(name)) return false
        activeConsumers = consumers.size
        return true
    }
}

/**
 * Registers [name] as an ambient consumer while [active] is true and unregisters on
 * any change to false or on leaving composition. Call sites must pass
 * `isPlaying && isVisible && !isStoppedOrRecents` shaped conditions (foreground +
 * on-screen); covering a surface (e.g. Now Playing over Library) flips only that
 * surface's consumers off.
 */
@Composable
fun rememberAmbientConsumer(clock: AmbientClock, name: String, active: Boolean) {
    DisposableEffect(clock, name, active) {
        val acquired = active && clock.acquire(name)
        onDispose { if (acquired) clock.release(name) }
    }
}

/**
 * Draw-phase read of the shared tick for source [source]. Call ONLY inside draw
 * lambdas (Canvas body, drawBehind/drawWithContent blocks, draw-phase providers
 * invoked from them) — never in composition or layout. The trace section makes the
 * per-source draw rate visible in Perfetto as `ambient.src.<source>`.
 */
fun ambientTickNanos(clock: AmbientClock, source: String): Long {
    trace("ambient.src.$source") {}
    return clock.tickNanos
}

/**
 * The single deterministic frame loop behind [AmbientClock]. Runs while
 * `clock.activeConsumers > 0`; fully cancelled at zero. [divisorOverrideProvider]
 * is a DEBUG-ONLY override (1/2/4; anything else = auto), never user-facing.
 * [onTicked] fires once per emitted bucket with the bucket duration in ms (the
 * player position sampler rides the same tick instead of its own 120 Hz loop).
 */
@Composable
fun AmbientClockRunner(
    clock: AmbientClock,
    divisorOverrideProvider: () -> Int = { 0 },
    debugLogging: Boolean = false,
    onTicked: ((dtMs: Long) -> Unit)? = null,
) {
    val currentOverride by rememberUpdatedState(divisorOverrideProvider)
    val currentOnTicked by rememberUpdatedState(onTicked)
    LaunchedEffect(clock.activeConsumers) {
        if (clock.activeConsumers <= 0) {
            clock.setRunning(false)
            clock.setTicksPerSecond(0)
            return@LaunchedEffect
        }
        clock.setRunning(true)
        var emaVsyncMs = 8.33f
        var samples = 0
        var prevFrameNs = 0L
        var prevBucket = -1L
        var emitCount = 0
        var windowStartNs = 0L
        var lastDivisor = -1
        try {
            while (isActive) {
                withFrameNanos { frameNs ->
                    if (windowStartNs == 0L) windowStartNs = frameNs
                    if (prevFrameNs != 0L) {
                        val deltaMs = (frameNs - prevFrameNs) / 1_000_000f
                        if (deltaMs in 1f..40f) {
                            // Phase 4 tick-rate fix: normalize missed vsyncs before the EMA.
                            // A 16.7ms delta on this 120Hz display is TWO periods, not one slow
                            // period; feeding raw deltas let load bursts push the EMA past
                            // ~11.2ms, flipping the divisor to 1 (16.7/ema rounds to 1) and the
                            // tick rate between 60/120Hz (~90/s measured 2026-12-21 19:23 instead
                            // of clean 60/s). Dividing out the missed-frame multiple keeps the
                            // measured period at the true 8.33ms and the divisor stable at 2.
                            val multiples = (deltaMs / emaVsyncMs).roundToInt().coerceAtLeast(1)
                            val periodMs = deltaMs / multiples
                            emaVsyncMs = if (samples == 0) periodMs else emaVsyncMs * 0.9f + periodMs * 0.1f
                            samples++
                        }
                    }
                    prevFrameNs = frameNs
                    val vsyncNs = (emaVsyncMs * 1_000_000f).toLong().coerceAtLeast(1_000_000L)
                    val overrideRaw = currentOverride()
                    val override = if (overrideRaw == 1 || overrideRaw == 2 || overrideRaw == 4) overrideRaw else 0
                    val divisor = if (override > 0) {
                        override
                    } else {
                        (16.7f / emaVsyncMs).roundToInt().coerceAtLeast(1)
                    }
                    clock.setMeasuredVsync(emaVsyncMs)
                    clock.setDivisor(divisor)
                    if (debugLogging && divisor != lastDivisor) {
                        lastDivisor = divisor
                        Log.d(
                            TAG,
                            "divisor=$divisor measuredVsyncMs=$emaVsyncMs consumers=${clock.activeConsumers}",
                        )
                    }
                    val bucketNs = divisor.toLong() * vsyncNs
                    val bucket = frameNs / bucketNs
                    if (bucket != prevBucket) {
                        prevBucket = bucket
                        clock.publishTick(bucket * bucketNs, bucket)
                        trace("ambient.tick") {}
                        emitCount++
                        val tickCallback = currentOnTicked
                        tickCallback?.invoke(bucketNs / 1_000_000L)
                        if (frameNs - windowStartNs >= 1_000_000_000L) {
                            clock.setTicksPerSecond(emitCount)
                            emitCount = 0
                            windowStartNs = frameNs
                            if (debugLogging) {
                                Log.d(
                                    TAG,
                                    "measuredVsyncMs=$emaVsyncMs divisor=$divisor " +
                                        "consumers=${clock.activeConsumers} ticks/s=${clock.ticksPerSecond}",
                                )
                            }
                        }
                    }
                }
            }
        } finally {
            clock.setRunning(false)
            clock.setTicksPerSecond(0)
            if (debugLogging) Log.d(TAG, "loop cancelled consumers=${clock.activeConsumers}")
        }
    }
}

private const val TAG = "AmbientClock"
