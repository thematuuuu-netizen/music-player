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

    /** Press amount 0…1 (wash + glow). */
    val press = mutableFloatStateOf(0f)

    /** Whether the lens pass runs: pressed, hanging or settling. */
    var active by mutableStateOf(false)
        private set

    var glowCenter by mutableStateOf<Offset?>(null)
        private set
    var glowSize by mutableFloatStateOf(0f)
        private set
    var glowSigma by mutableFloatStateOf(0f)
        private set
    var glowAlpha by mutableFloatStateOf(0f)
        private set

    private var ticking = false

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
        lens = RectF(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
        atlasOffsetState.value = Offset(-r.left.toFloat(), -r.top.toFloat())
        lift.floatValue = physics.liftProgress.toFloat()
        press.floatValue = physics.pressAmount.toFloat()
        active = physics.isActive
        val g = physics.glowCenter
        glowCenter = g?.let { Offset(it.first.toFloat(), it.second.toFloat()) }
        glowSize = physics.glowSize.toFloat()
        glowSigma = physics.glowSigma.toFloat()
        glowAlpha = physics.glowAlpha.toFloat()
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
