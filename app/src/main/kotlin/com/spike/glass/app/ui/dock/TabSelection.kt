package com.spike.glass.app.ui.dock

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.spike.glass.design.selection.TabSelectionPhysics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Owns the liquidum selection physics and mirrors its outputs into Compose
 * states. One write per frame while [TabSelectionPhysics.isActive]; the
 * frame loop **stops when the physics settles** (nothing runs at rest or
 * idle — liquidum `tab_bar.dart:_tick`).
 *
 * Clock: [SystemClock.uptimeMillis] for both touch events and ticks, so
 * touches take effect at the moment they happened (liquidum's contract).
 */
@Stable
class TabSelection(
    initialIndex: Int,
    val count: Int,
    private val scope: CoroutineScope,
) {
    val physics = TabSelectionPhysics(count, initialIndex)

    /** Lens rectangle in row dp — read in layout/draw (never composition). */
    var lens by mutableStateOf(phyRect())
        private set

    /**
     * Translation that takes the **row-coordinate** atlas into the pill's
     * local space, in row dp: `(-lens.left, -lens.top)`.
     *
     * Negated EXACTLY ONCE, here. Every draw site must apply it as-is
     * (`translate(o.x * density, o.y * density)`), never negate again —
     * a second negation shifted the selected icon out of the pill (FIX 3).
     * Read in the draw phase only.
     */
    val atlasOffsetState = mutableStateOf(Offset.Zero)
    val atlasOffset: Offset get() = atlasOffsetState.value

    /** Lens lift 0…1 (read inside the backend's effect chain). */
    val lift = mutableFloatStateOf(0f)

    /**
     * The platter's swell, as drawn: liquidum grows the bar by 3.55 % while
     * pressed (`PRESSED_SCALE`), and the capsule additionally gives way as an
     * icon enlarges (`capsuleSwell`). Read in the draw phase (graphicsLayer),
     * so the whole tab capsule transforms without recomposing anything.
     */
    val platterSwell = mutableFloatStateOf(1f)

    /**
     * Per-tab icon enlargement, 0…1. Written once per frame tick from the
     * physics. `TabBar` observes it through `snapshotFlow` and bakes the
     * quantised value into the tab atlas, so this per-frame value never drives
     * recomposition. Only non-zero while a finger is down and the awakened lens
     * is over that icon (P-013).
     */
    val iconSwell = kotlin.collections.List(5) { mutableFloatStateOf(0f) }

    /** Today's enlargement for [tab]; 0 outside the animated states. */
    fun iconEnlargement(tab: Int): Float = iconSwell[tab].floatValue

    /** Whether the lens pass runs: pressed, hanging or settling. */
    var active by mutableStateOf(false)
        private set

    private var ticking = false

    /** Row size in dp — the drawn lens rect is clamped inside it (FIX 4). */
    private var rowW = 0f
    private var rowH = 0f

    private fun now(): Double = SystemClock.uptimeMillis() / 1000.0

    /** Starts the frame loop if it is not already running. */
    fun wake() {
        if (ticking) return
        ticking = true
        scope.launch {
            do {
                androidx.compose.runtime.withFrameNanos { }
            } while (tickFrame())
            ticking = false
        }
    }

    private fun tickFrame(): Boolean {
        val still = physics.tick(now())
        sync()
        return still
    }

    fun layout(widthDp: Double, heightDp: Double) {
        rowW = widthDp.toFloat()
        rowH = heightDp.toFloat()
        physics.layout(widthDp, heightDp)
        sync()
    }

    fun pointerDown(xDp: Double, yDp: Double) {
        physics.pointerDown(xDp, yDp, now())
        sync()
        wake()
    }

    fun pointerMove(xDp: Double, yDp: Double) {
        physics.pointerMove(xDp, yDp, now())
        sync()
        wake()
    }

    /** Ends the touch; returns the chosen tab index. */
    fun pointerUp(): Int {
        val index = physics.pointerUp(now())
        sync()
        wake()
        return index
    }

    /** Selection changed from outside (or a choice was not taken up). */
    fun select(index: Int) {
        physics.select(index)
        sync()
        wake()
    }

    private fun sync() {
        val r = physics.lensRect
        // FIX 4 — the lifted lens is 64 dp tall (48 dp pill + 2×8 dp growth)
        // in a 56 dp row, so its raw rect runs -4..60 and gets cut off at
        // the bottom edge. Clamp the DRAWN rect to the row on all four
        // sides: the resting pill already fits (4..52, 4 dp margins) and
        // the lift now grows only within the row. The physics keeps its
        // liquidum-exact geometry (tests untouched); only display clamps.
        val left = r.left.toFloat().coerceIn(0f, rowW)
        val top = r.top.toFloat().coerceIn(0f, rowH)
        val right = r.right.toFloat().coerceIn(left, rowW)
        val bottom = r.bottom.toFloat().coerceIn(top, rowH)
        lens = RectF(left, top, right, bottom)
        atlasOffsetState.value = Offset(-left, -top)
        lift.floatValue = physics.liftProgress.toFloat()
        platterSwell.floatValue = physics.capsuleSwell.toFloat()
        for (i in iconSwell.indices) {
            val v = if (i < physics.count) physics.iconEnlargement(i).toFloat() else 0f
            if (iconSwell[i].floatValue != v) iconSwell[i].floatValue = v
        }
        active = physics.isActive
        // No press wash: liquidum's fingertip glow is deliberately not painted
        // (Phase-2 rule), so its values are not mirrored into Compose state.
    }

    /** Lens rect in row dp (floats for Compose). */
    data class RectF(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    private fun phyRect(): RectF {
        val r = physics.lensRect
        return RectF(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
    }
}
