package com.spike.glass.design.physics

import com.spike.glass.design.motion.GlassSpring

/** Directional completion of a mini-player drag; short drags simply return to rest. */
enum class MiniPlayerDragAction {
    NONE,
    OPEN_NOW_PLAYING,
    DISMISS_MINI_PLAYER,
}

/**
 * Bounded, damped vertical drag plus an overdamped spring back to the dock slot.
 * Positive offsets move down; negative offsets move up. It owns no ticker: the caller ticks it
 * only while a pointer is down or the return spring is unsettled.
 */
class MiniPlayerDragPhysics {
    private val returnSpring = GlassSpring(
        response = SPRING_RESPONSE_SECONDS,
        dampingRatio = SPRING_DAMPING_RATIO,
        tolerance = SETTLE_TOLERANCE_DP,
    )

    var offsetDp: Double = 0.0
        private set
    var isDragging: Boolean = false
        private set
    var reduceMotion: Boolean = false

    val isSettled: Boolean get() = returnSpring.isSettled

    fun begin() {
        if (isDragging) return
        isDragging = true
        returnSpring.snap(offsetDp)
    }

    /** Applies damped pointer movement and hard bounds even for a malformed/extreme delta. */
    fun dragBy(deltaDp: Double): Double {
        if (!isDragging) begin()
        if (!deltaDp.isFinite()) return offsetDp
        offsetDp = (offsetDp + deltaDp * DRAG_FOLLOW).coerceIn(-MAX_DISPLACEMENT_DP, MAX_DISPLACEMENT_DP)
        returnSpring.snap(offsetDp)
        return offsetDp
    }

    fun release(): MiniPlayerDragAction {
        if (!isDragging) return MiniPlayerDragAction.NONE
        isDragging = false
        val action = when {
            offsetDp <= -ACTION_THRESHOLD_DP -> MiniPlayerDragAction.OPEN_NOW_PLAYING
            offsetDp >= ACTION_THRESHOLD_DP -> MiniPlayerDragAction.DISMISS_MINI_PLAYER
            else -> MiniPlayerDragAction.NONE
        }
        if (reduceMotion) {
            snapToRest()
        } else {
            returnSpring.target = 0.0
        }
        return action
    }

    fun cancel() {
        isDragging = false
        if (reduceMotion) snapToRest() else returnSpring.target = 0.0
    }

    private fun snapToRest() {
        offsetDp = 0.0
        returnSpring.snap(0.0)
    }

    /** Returns true while dragging or springing; false means the owner may stop its ticker. */
    fun tick(dtSeconds: Double): Boolean {
        if (!isDragging) {
            if (reduceMotion) {
                snapToRest()
            } else {
                returnSpring.step(dtSeconds.coerceIn(0.0, MAX_STEP_SECONDS))
                offsetDp = returnSpring.value.coerceIn(-MAX_DISPLACEMENT_DP, MAX_DISPLACEMENT_DP)
            }
        }
        return isDragging || !returnSpring.isSettled
    }

    companion object {
        const val MAX_DISPLACEMENT_DP: Double = 48.0
        const val ACTION_THRESHOLD_DP: Double = 24.0
        const val DRAG_FOLLOW: Double = 0.72
        const val SPRING_RESPONSE_SECONDS: Double = 0.12
        const val SPRING_DAMPING_RATIO: Double = 1.15
        const val SETTLE_TOLERANCE_DP: Double = 0.05
        private const val MAX_STEP_SECONDS: Double = 0.1
    }
}
