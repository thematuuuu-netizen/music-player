package com.spike.glass.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * Compose-Cupertino-inspired rubber-band state applied at the library host so edge pulls from
 * every descendant vertical/horizontal lazy scrollable move the page as one piece. No glow or
 * stretch effect is drawn. Formula and spring settings ported from
 * `alexzhirkevich/compose-cupertino` commit `f66875aa6f3848b30c38e42a89fc99c9ac24a585`,
 * `example/shared/src/commonMain/kotlin/CupertinoOverscrollEffect.kt:156-160,223-228,343-419`.
 * That source moved from the older `example/composeApp/...` path; fling deltas are not accumulated,
 * the last unconsumed edge delta seeds return, the resistance coefficient is 0.55, and the
 * fling-from-overscroll spring uses low-bouncy damping with stiffness 400.
 */
class SongListOverScrollState(
    private val scope: CoroutineScope,
    private val density: Float,
) : NestedScrollConnection {
    var rawOffsetPx by mutableStateOf(Offset.Zero)
        private set
    private var viewport = Offset(1f, 1f)
    private var lastFlingUnconsumed = Offset.Zero
    private var settleJob: Job? = null

    val displayOffsetPx: Offset
        get() = Offset(
            rubberBanded(rawOffsetPx.x, viewport.x),
            rubberBanded(rawOffsetPx.y, viewport.y),
        )

    fun setViewport(widthPx: Int, heightPx: Int) {
        if (widthPx > 0 && heightPx > 0) viewport = Offset(widthPx.toFloat(), heightPx.toFloat())
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        settleJob?.cancel()
        val x = unwind(available.x, rawOffsetPx.x)
        val y = unwind(available.y, rawOffsetPx.y)
        rawOffsetPx = Offset(x.second, y.second)
        return Offset(x.first, y.first)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) {
            settleJob?.cancel()
            lastFlingUnconsumed = Offset.Zero
            rawOffsetPx += available
            return available
        }
        if (source == NestedScrollSource.SideEffect) {
            // Keep only the latest edge-impact delta, as Cupertino's FLING path does; do not
            // accumulate per-frame fling deltas into additional stretch.
            lastFlingUnconsumed = available
            return available
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (rawOffsetPx != Offset.Zero) {
            settle(Offset(available.x, available.y), bouncy = true)
            return available
        }
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val flingDelta = lastFlingUnconsumed
        if (flingDelta != Offset.Zero) {
            // A fling edge impact is one equivalent pull delta, not the sum of its whole trajectory.
            // Discard residual fling velocity so it cannot add displacement or extend the spring.
            rawOffsetPx += flingDelta
            lastFlingUnconsumed = Offset.Zero
            settle(Offset.Zero, bouncy = true)
            return available
        }
        if (rawOffsetPx != Offset.Zero) {
            // Keep the existing at-edge pull release path and its velocity response unchanged.
            settle(Offset(available.x, available.y), bouncy = false)
            return available
        }
        return Velocity.Zero
    }

    private fun unwind(delta: Float, overscroll: Float): Pair<Float, Float> {
        if (delta == 0f || overscroll == 0f || sign(delta) == sign(overscroll)) return 0f to overscroll
        val take = minOf(abs(delta), abs(overscroll))
        val consumed = sign(delta) * take
        return consumed to (overscroll + consumed)
    }

    private fun rubberBanded(valuePx: Float, dimensionPx: Float): Float {
        if (dimensionPx <= 0f || density <= 0f) return 0f
        val valueDp = valuePx / density
        val dimensionDp = dimensionPx / density
        return sign(valueDp) * (1f - 1f / (abs(valueDp) * 0.55f / dimensionDp + 1f)) * dimensionDp * density
    }

    private fun settle(initialVelocityPx: Offset, bouncy: Boolean) {
        val start = rawOffsetPx
        if (start == Offset.Zero) return
        settleJob?.cancel()
        settleJob = scope.launch {
            val damping = if (bouncy) Spring.DampingRatioLowBouncy else 1f
            val stiffness = if (bouncy) 400f else 200f
            launch {
                animate(
                    initialValue = start.x / density,
                    targetValue = 0f,
                    initialVelocity = initialVelocityPx.x / density,
                    animationSpec = spring(
                        dampingRatio = damping,
                        stiffness = stiffness,
                        visibilityThreshold = 0.5f / density,
                    ),
                ) { value, _ -> rawOffsetPx = rawOffsetPx.copy(x = value * density) }
            }
            launch {
                animate(
                    initialValue = start.y / density,
                    targetValue = 0f,
                    initialVelocity = initialVelocityPx.y / density,
                    animationSpec = spring(
                        dampingRatio = damping,
                        stiffness = stiffness,
                        visibilityThreshold = 0.5f / density,
                    ),
                ) { value, _ -> rawOffsetPx = rawOffsetPx.copy(y = value * density) }
            }
        }
    }
}
