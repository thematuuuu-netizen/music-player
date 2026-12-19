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
 * That source moved from the older `example/composeApp/...` path. This nested-scroll adapter
 * maps first edge contact to the approved 12% viewport cap and starts the same zero-velocity,
 * critically-damped 200 spring as an at-edge pull immediately; later fling deltas are consumed,
 * not held for fling completion. Resistance is 0.55 (source lines 396-419); the settle spring is
 * stiffness 200 (lines 351-356). The separate fling-from-existing-overscroll path retains its
 * low-bouncy 400 spring (lines 343-349).
 */
class SongListOverScrollState(
    private val scope: CoroutineScope,
    private val density: Float,
) : NestedScrollConnection {
    var rawOffsetPx by mutableStateOf(Offset.Zero)
        private set
    private var viewport = Offset(1f, 1f)
    private var flingStretchPx = Offset.Zero
    private var flingEdgeReleaseStarted = false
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
            flingStretchPx = Offset.Zero
            flingEdgeReleaseStarted = false
            rawOffsetPx += available
            return available
        }
        if (source == NestedScrollSource.SideEffect) {
            // Edge contact starts the approved release immediately. Use the same 12% cap, then
            // ignore the remaining fling deltas while its excess velocity is consumed here.
            if (!flingEdgeReleaseStarted && available != Offset.Zero) {
                flingStretchPx = Offset(
                    edgeImpactStretch(available.x, viewport.x),
                    edgeImpactStretch(available.y, viewport.y),
                )
                if (flingStretchPx != Offset.Zero) {
                    rawOffsetPx = flingStretchPx
                    flingEdgeReleaseStarted = true
                    settle(Offset.Zero, bouncy = false)
                }
            }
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
        if (flingEdgeReleaseStarted) {
            // The release spring already began at edge contact; this only clears fling bookkeeping.
            flingEdgeReleaseStarted = false
            flingStretchPx = Offset.Zero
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

    private fun edgeImpactStretch(deltaPx: Float, dimensionPx: Float): Float {
        if (deltaPx == 0f || dimensionPx <= 0f) return 0f
        return sign(deltaPx) * dimensionPx * FLING_STRETCH_VIEWPORT_FRACTION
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

    private companion object {
        const val FLING_STRETCH_VIEWPORT_FRACTION = 0.12f
    }
}
