package com.spike.glass.design.physics

import com.spike.glass.design.motion.GlassSpring
import kotlin.math.abs

/**
 * Bounded elastic displacement for one LazyColumn. Positive offsets pull the top downward;
 * negative offsets pull the bottom upward. The owner updates it from unconsumed scroll deltas and
 * ticks only the return spring after the gesture ends.
 */
class SongListOverscrollPhysics {
    private val returnSpring = GlassSpring(
        response = SPRING_RESPONSE_SECONDS,
        dampingRatio = SPRING_DAMPING_RATIO,
        tolerance = SETTLE_TOLERANCE_DP,
    )

    var offsetDp: Double = 0.0
        private set

    private var isDragging = false

    /** True only while a released overscroll still needs a spring ticker. */
    val isAnimating: Boolean
        get() = !isDragging && !returnSpring.isSettled

    /** Consumes only motion that unwinds existing edge tension before the list scrolls. */
    fun consumeTowardRest(deltaDp: Double): Double {
        if (!deltaDp.isFinite() || offsetDp == 0.0) return 0.0
        val unwindsOffset = (offsetDp > 0.0 && deltaDp < 0.0) || (offsetDp < 0.0 && deltaDp > 0.0)
        if (!unwindsOffset) return 0.0
        if (!isDragging) {
            isDragging = true
            returnSpring.snap(offsetDp)
        }

        val direction = if (deltaDp > 0.0) 1.0 else -1.0
        val consumed = minOf(abs(offsetDp), abs(deltaDp))
        offsetDp += direction * consumed
        returnSpring.snap(offsetDp)
        return direction * consumed
    }

    fun dragBy(deltaDp: Double): Double {
        if (!deltaDp.isFinite()) return offsetDp
        if (!isDragging) {
            isDragging = true
            returnSpring.snap(offsetDp)
        }

        var remaining = deltaDp
        // Opposing movement releases existing tension at full follow before pulling the other edge.
        if ((offsetDp > 0.0 && remaining < 0.0) || (offsetDp < 0.0 && remaining > 0.0)) {
            val direction = if (remaining > 0.0) 1.0 else -1.0
            val released = minOf(abs(offsetDp), abs(remaining))
            offsetDp += direction * released
            remaining -= direction * released
        }

        if (remaining != 0.0) {
            val progress = (abs(offsetDp) / MAX_DISPLACEMENT_DP).coerceIn(0.0, 1.0)
            val remainingRoom = 1.0 - progress
            val resistance = MIN_RESISTANCE +
                (BASE_RESISTANCE - MIN_RESISTANCE) * remainingRoom * remainingRoom
            offsetDp = (offsetDp + remaining * resistance)
                .coerceIn(-MAX_DISPLACEMENT_DP, MAX_DISPLACEMENT_DP)
        }

        returnSpring.snap(offsetDp)
        return offsetDp
    }

    /** Starts a monotonic spring to the exact list boundary. Returns whether a ticker is needed. */
    fun release(reduceMotion: Boolean = false): Boolean {
        if (!isDragging) return isAnimating
        isDragging = false
        if (reduceMotion || abs(offsetDp) <= SETTLE_TOLERANCE_DP) {
            snapToBoundary()
        } else {
            returnSpring.target = 0.0
        }
        return isAnimating
    }

    fun cancel(reduceMotion: Boolean = false) {
        release(reduceMotion)
    }

    /** Returns true only while the return spring is unsettled; pointer dragging owns no ticker. */
    fun tick(dtSeconds: Double): Boolean {
        if (isDragging) return false
        if (returnSpring.isSettled) {
            snapToBoundary()
            return false
        }

        returnSpring.step(dtSeconds.coerceIn(0.0, MAX_STEP_SECONDS))
        offsetDp = returnSpring.value.coerceIn(-MAX_DISPLACEMENT_DP, MAX_DISPLACEMENT_DP)
        if (returnSpring.isSettled) {
            snapToBoundary()
            return false
        }
        return true
    }

    private fun snapToBoundary() {
        offsetDp = 0.0
        returnSpring.snap(0.0)
    }

    companion object {
        const val MAX_DISPLACEMENT_DP: Double = 72.0
        const val BASE_RESISTANCE: Double = 0.52
        const val MIN_RESISTANCE: Double = 0.08
        const val SPRING_RESPONSE_SECONDS: Double = 0.14
        const val SPRING_DAMPING_RATIO: Double = 1.1
        const val SETTLE_TOLERANCE_DP: Double = 0.05
        private const val MAX_STEP_SECONDS: Double = 0.1
    }
}
