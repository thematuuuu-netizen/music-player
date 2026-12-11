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
import com.spike.glass.design.physics.rubberBand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/**
 * Songs-list overscroll (task §7a). The official Compose nested-scroll route
 * (`androidx.compose.ui.input.nestedscroll.{NestedScrollConnection, NestedScrollSource}` — the
 * same API shape already used and compiled in-repo at `GlassBackdrop.kt:16-17,56-60` and
 * `MainActivity.kt:40,594`; method signatures read against the official androidx source,
 * `compose/ui/ui/src/commonMain/kotlin/androidx/compose/ui/input/nestedscroll/NestedScrollModifier.kt`).
 *
 * Rules (§7a): the raw pull accumulates ONLY past the edge; the displayed offset is
 * [rubberBand](rawPull, viewport); reverse movement unwinds the raw pull first; on release the
 * raw pull animates to 0 with a spring and stops completely. The list translates as ONE piece
 * via [displayOffsetPx].
 *
 * Release spring: §7a mandates "a spring" but states no numbers (recorded as underspecified);
 * Compose's official `spring` constants at critical damping are used (no bounce → it stops
 * completely). No Apple/invented value.
 */
class SongListOverScrollState(
    private val scope: CoroutineScope,
) : NestedScrollConnection {

    var rawPullPx by mutableFloatStateOf(0f)
        private set

    var viewportHeightPx by mutableFloatStateOf(1f)
        private set

    private var settleJob: Job? = null

    /** Displayed one-piece offset for the whole list. */
    val displayOffsetPx: Float
        get() = rubberBand(rawPullPx, viewportHeightPx)

    fun onViewportHeight(px: Int) {
        if (px > 0) viewportHeightPx = px.toFloat()
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        // Reverse movement unwinds the raw pull first.
        if (rawPullPx != 0f && available.y != 0f && (available.y > 0f) != (rawPullPx > 0f)) {
            settleJob?.cancel()
            val take = min(abs(available.y), abs(rawPullPx))
            val consumed = if (rawPullPx > 0f) -take else take
            rawPullPx += consumed
            return Offset(0f, consumed)
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // Unconsumed vertical scroll = past an edge; only there does the raw pull accumulate.
        if (available.y == 0f) return Offset.Zero
        settleJob?.cancel()
        rawPullPx += available.y
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        settleToZero()
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        settleToZero()
        return Velocity.Zero
    }

    private fun settleToZero() {
        val from = rawPullPx
        if (from == 0f) return
        settleJob?.cancel()
        settleJob = scope.launch {
            animate(
                initialValue = from,
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium),
            ) { value, _ -> rawPullPx = value }
        }
    }
}
