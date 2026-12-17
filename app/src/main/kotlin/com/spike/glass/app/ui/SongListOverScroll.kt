package com.spike.glass.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
 * `slanos/compose-cupertino` commit `a99ee52ec0a5f7827bdf2a6fa5fa1a2b1a2fb667`,
 * `example/composeApp/src/commonMain/kotlin/CupertinoOverscrollEffect.kt:167-199,323-430`.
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
            rawOffsetPx += available
            return available
        }
        if (source == NestedScrollSource.SideEffect) {
            // Retain the edge's unconsumed fling delta; it seeds the release bounce below.
            lastFlingUnconsumed = available
            rawOffsetPx += available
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
        if (rawOffsetPx != Offset.Zero || lastFlingUnconsumed != Offset.Zero) {
            val initial = Offset(available.x, available.y)
            settle(initial, bouncy = lastFlingUnconsumed != Offset.Zero)
            lastFlingUnconsumed = Offset.Zero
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
