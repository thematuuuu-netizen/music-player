package com.spike.glass.app.perf

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.tracing.trace
import kotlinx.coroutines.isActive

/**
 * Phase 5 tick step: one ambient tick every 33.333333 ms of frame time (clean 30 Hz at
 * 120 Hz = every 4th vsync; still 30 Hz if the display drops to 60 Hz, since slots are
 * time-based, not frame-counted). The user-confirmed 40 Hz fallback is a one-line change
 * to 25_000_000 — decided on the phone, never by auto logic.
 */
const val AMBIENT_STEP_NANOS: Long = 33_333_333L

/**
 * Phase 3/5 — the ONE shared ambient clock for every continuous ambient animation.
 *
 * Why: before this clock each ambient source owned its own `withFrameNanos` loop, all
 * waking at the display rate while playing (2026-12-21 Perfetto: full-screen Drawing
 * 110-118/s in Now Playing and 115/s in Library, buffer stuffing dominant). The loops
 * collapse into a single deterministic loop here.
 *
 * Contract:
 * - The loop runs ONLY while at least one consumer is registered (see
 *   [rememberAmbientConsumer]); at zero consumers it is fully cancelled (0 ticks/s,
 *   proved paused / in Recents where no surface registers).
 * - Phase 5: stepping is a FIXED time-slot gate on frameTimeNanos — slot =
 *   `(frameTime - origin) / AMBIENT_STEP_NANOS` on a fixed grid. The Phase 3 EMA/divisor
 *   logic is GONE: it oscillated ~90/s (Phase 4) and then stuck at divisor 1 (~120/s)
 *   because missed vsyncs polluted the measured period past the round(16.7/ema)=1
 *   threshold in a self-sustaining basin. On non-emit frames NOTHING is written: no
 *   snapshot write, no invalidation, no Drawing frame is produced. A missed slot emits
 *   once on the next vsync and returns to grid. No `delay()` anywhere.
 * - [tickNanos] is the slot's grid time (pure function of wall-clock frame time), so
 *   every consumer phase derived from it keeps identical speed/look (angle = f(elapsed
 *   time)) and cannot jump on pause/resume.
 * - Consumers read [tickNanos] ONLY inside draw lambdas (Canvas / drawWithContent via
 *   [ambientTickNanos]) or in tick-collector coroutines — never in composition/layout.
 *   Touch/press/drag/seek interactions never pass through this clock (full-rate springs).
 * - Springs/Animatables for touch, entry and press are NOT driven by this clock.
 *
 * Diagnostics (debug builds): [activeConsumers], [ticksPerSecond], plus trace sections
 * `ambient.tick` (per emit) and `ambient.src.<name>` (per source read in draw).
 */
class AmbientClock {
    /** Last emitted slot grid time (absolute frame nanos). Written ONLY when a slot advances. */
    var tickNanos by mutableLongStateOf(0L)
        private set

    /** Monotonic emitted-slot index corresponding to [tickNanos]. */
    var tickIndex by mutableLongStateOf(0L)
        private set

    /** Registered consumer count; the runner loop exists only while this is > 0. */
    var activeConsumers by mutableIntStateOf(0)
        private set

    /** Emitted ticks in the last completed 1 s window (diagnostics). */
    var ticksPerSecond by mutableIntStateOf(0)
        private set

    /** True while the runner loop is alive. */
    var running by mutableIntStateOf(0)
        private set

    internal val consumers = mutableSetOf<String>()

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
 * `clock.activeConsumers > 0`; fully cancelled at zero. Fixed [AMBIENT_STEP_NANOS] slot
 * gate (40 Hz fallback = one-line constant change). [onTicked] fires once per emitted
 * slot with the step duration in ms (the player position sampler rides the same tick).
 */
@Composable
fun AmbientClockRunner(
    clock: AmbientClock,
    debugLogging: Boolean = false,
    onTicked: ((dtMs: Long) -> Unit)? = null,
) {
    val currentOnTicked by rememberUpdatedState(onTicked)
    LaunchedEffect(clock.activeConsumers) {
        if (clock.activeConsumers <= 0) {
            clock.setRunning(false)
            clock.setTicksPerSecond(0)
            return@LaunchedEffect
        }
        clock.setRunning(true)
        var originNs = 0L
        var prevSlot = -1L
        var emitCount = 0
        var windowStartNs = 0L
        try {
            while (isActive) {
                withFrameNanos { frameNs ->
                    if (originNs == 0L) {
                        originNs = frameNs
                        windowStartNs = frameNs
                    }
                    val slot = (frameNs - originNs) / AMBIENT_STEP_NANOS
                    if (slot != prevSlot) {
                        prevSlot = slot
                        clock.publishTick(originNs + slot * AMBIENT_STEP_NANOS, slot)
                        trace("ambient.tick") {}
                        emitCount++
                        val tickCallback = currentOnTicked
                        tickCallback?.invoke(AMBIENT_STEP_NANOS / 1_000_000L)
                        if (frameNs - windowStartNs >= 1_000_000_000L) {
                            clock.setTicksPerSecond(emitCount)
                            emitCount = 0
                            windowStartNs = frameNs
                            if (debugLogging) {
                                Log.d(
                                    TAG,
                                    "stepNs=$AMBIENT_STEP_NANOS consumers=${clock.activeConsumers} " +
                                        "ticks/s=${clock.ticksPerSecond}",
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
