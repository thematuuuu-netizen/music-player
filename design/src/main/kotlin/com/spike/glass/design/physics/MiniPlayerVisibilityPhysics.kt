package com.spike.glass.design.physics

import com.spike.glass.design.motion.GlassSpring
import com.spike.glass.design.tokens.DesignTokens

enum class PlaybackUiState {
    IDLE,
    PLAYING,
    PAUSED,
    STOPPED,
}

/**
 * Addition 2 mini-player visibility & synchronized dock inset spring driver,
 * using Liquidum's `GlassTabBarMinimize` springs (`lib/src/tab_bar/minimize.dart:41,52-55,188-194`)
 * and `_BarMotion.emergeFrom` (`lib/src/bars/transition.dart:54-56`).
 *
 * Notice:
 * - Visible ONLY when a track is loaded and playing or paused.
 * - Hidden before first playback (`IDLE`) and after Stop / Clear Queue (`STOPPED` / no track).
 * - Tab bar capsule never moves or resizes; only this capsule and list bottom inset animate.
 * - Reversing visibility mid-flight preserves current position and velocity on the same springs.
 * - Removed from composition (`isMounted == false`) once exit animation settles (zero idle cost).
 */
class MiniPlayerVisibilityPhysics(
    initialVisible: Boolean = false,
) {
    var targetVisible: Boolean = initialVisible
        private set

    var reduceMotion: Boolean = false

    private val emergeSpring = GlassSpring(
        response = APPEAR_R,
        dampingRatio = APPEAR_Z,
        initialValue = if (initialVisible) 1.0 else 0.0,
        tolerance = 1e-3,
    )
    private val fadeSpring = GlassSpring(
        response = FADE_R,
        dampingRatio = FADE_Z,
        initialValue = if (initialVisible) 1.0 else 0.0,
        tolerance = 1e-3,
    )

    fun setPlaybackState(hasLoadedTrack: Boolean, playbackState: PlaybackUiState) {
        setVisible(shouldShowMiniPlayer(hasLoadedTrack, playbackState))
    }

    fun setVisible(visible: Boolean) {
        if (visible == targetVisible) return
        targetVisible = visible
        if (reduceMotion) {
            emergeSpring.configure(REDUCED_R, 1.0)
            fadeSpring.configure(REDUCED_R, 1.0)
        } else if (visible) {
            emergeSpring.configure(APPEAR_R, APPEAR_Z)
            fadeSpring.configure(FADE_R, FADE_Z)
        } else {
            emergeSpring.configure(DISAPPEAR_R, DISAPPEAR_Z)
            fadeSpring.configure(FADE_R, FADE_Z)
        }
        val target = if (visible) 1.0 else 0.0
        emergeSpring.target = target
        fadeSpring.target = target
    }

    fun snapVisible(visible: Boolean) {
        targetVisible = visible
        val target = if (visible) 1.0 else 0.0
        emergeSpring.snap(target)
        fadeSpring.snap(target)
    }

    fun tick(dtSeconds: Double): Boolean {
        val dt = dtSeconds.coerceIn(0.0, 0.1)
        if (dt > 0.0) {
            emergeSpring.step(dt)
            fadeSpring.step(dt)
        }
        return !isSettled
    }

    val isSettled: Boolean
        get() = emergeSpring.isSettled && fadeSpring.isSettled

    /** False once exit finishes; caller removes mini-player from composition for zero idle cost. */
    val isMounted: Boolean
        get() = targetVisible || !isSettled || fadeSpring.value > 0.002 || emergeSpring.value > 0.002

    val emergeProgress: Float
        get() = emergeSpring.value.toFloat()

    val clampedProgress: Float
        get() = emergeSpring.value.coerceIn(0.0, 1.0).toFloat()

    val scale: Float
        get() = if (reduceMotion) {
            1f
        } else {
            (EMERGE_FROM + (1.0 - EMERGE_FROM) * emergeSpring.value).coerceIn(0.05, 1.15).toFloat()
        }

    val alpha: Float
        get() = fadeSpring.value.coerceIn(0.0, 1.0).toFloat()

    /** Vertical slide offset in dp (positive = closer to stationary tab capsule while emerging). */
    val translationYDp: Float
        get() = if (reduceMotion) {
            0f
        } else {
            ((1.0 - emergeSpring.value) * (DesignTokens.CAPSULE_HEIGHT_DP * 0.45 + DesignTokens.CAPSULE_GAP_DP)).toFloat()
        }

    /** Extra bottom inset above the tab capsule so scrollable content never hides under the mini-player. */
    val extraBottomInsetDp: Float
        get() = ((DesignTokens.CAPSULE_HEIGHT_DP + DesignTokens.CAPSULE_GAP_DP) * emergeSpring.value.coerceIn(0.0, 1.0)).toFloat()

    val emergeVelocity: Double
        get() = emergeSpring.velocity

    companion object {
        // `lib/src/tab_bar/minimize.dart:41,52-55` + `lib/src/bars/transition.dart:54-56`
        const val APPEAR_R: Double = 0.30
        const val APPEAR_Z: Double = 0.72
        const val DISAPPEAR_R: Double = 0.42
        const val DISAPPEAR_Z: Double = 0.76
        const val FADE_R: Double = 0.255
        const val FADE_Z: Double = 0.86
        const val EMERGE_FROM: Double = 0.2
        const val REDUCED_R: Double = 0.16

        fun shouldShowMiniPlayer(hasLoadedTrack: Boolean, playbackState: PlaybackUiState): Boolean =
            hasLoadedTrack && (playbackState == PlaybackUiState.PLAYING || playbackState == PlaybackUiState.PAUSED)
    }
}
