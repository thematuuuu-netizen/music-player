package com.spike.glass.design

import com.spike.glass.design.physics.MiniPlayerVisibilityPhysics
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.tokens.DesignTokens
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MiniPlayerVisibilityPhysicsTest {

    @Test
    fun addition2PlaybackRulesMatchExactVisibilityStates() {
        assertFalse(MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(false, PlaybackUiState.IDLE))
        assertFalse(MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(true, PlaybackUiState.IDLE))
        assertTrue(MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(true, PlaybackUiState.PLAYING))
        assertTrue(MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(true, PlaybackUiState.PAUSED))
        assertFalse(MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(true, PlaybackUiState.STOPPED))
        assertFalse(MiniPlayerVisibilityPhysics.shouldShowMiniPlayer(false, PlaybackUiState.PLAYING))
    }

    @Test
    fun appearAndDisappearSynchronizeInsetAndUnmountCleanlyOnSettle() {
        val mini = MiniPlayerVisibilityPhysics(initialVisible = false)
        assertFalse(mini.isMounted)
        assertEquals(0f, mini.extraBottomInsetDp, 1e-4f)

        mini.setPlaybackState(hasLoadedTrack = true, playbackState = PlaybackUiState.PLAYING)
        assertTrue(mini.isMounted)

        repeat(120) { mini.tick(1.0 / 60.0) }
        assertTrue(mini.isSettled)
        assertTrue(mini.isMounted)
        assertEquals(1f, mini.alpha, 1e-2f)
        assertEquals(1f, mini.scale, 1e-2f)
        assertEquals(
            DesignTokens.CAPSULE_HEIGHT_DP + DesignTokens.CAPSULE_GAP_DP,
            mini.extraBottomInsetDp,
            0.25f,
        )

        // Pause keeps mini-player visible
        mini.setPlaybackState(hasLoadedTrack = true, playbackState = PlaybackUiState.PAUSED)
        assertTrue(mini.targetVisible)
        assertTrue(mini.isMounted)

        // Stop hides mini-player and unmounts it once settled
        mini.setPlaybackState(hasLoadedTrack = false, playbackState = PlaybackUiState.STOPPED)
        assertFalse(mini.targetVisible)
        var active = true
        repeat(180) { active = mini.tick(1.0 / 60.0) }
        assertFalse(active)
        assertTrue(mini.isSettled)
        assertFalse(mini.isMounted, "Settled hidden mini-player must be removed from composition")
        assertEquals(0f, mini.extraBottomInsetDp, 1e-3f)
    }

    @Test
    fun midFlightReversalPreservesPositionAndVelocityWithoutJump() {
        val mini = MiniPlayerVisibilityPhysics(initialVisible = false)
        mini.setVisible(true)
        repeat(8) { mini.tick(1.0 / 60.0) }

        val pBefore = mini.emergeProgress
        val vBefore = mini.emergeVelocity
        assertTrue(pBefore in 0.1f..0.95f, "Expected mid-flight progress, got $pBefore")
        assertTrue(vBefore > 0.1, "Expected positive upward velocity before reversal")

        // Reverse to hide mid-flight
        mini.setVisible(false)
        assertEquals(pBefore, mini.emergeProgress, 1e-6f, "Reversal must not jump progress")
        assertEquals(vBefore, mini.emergeVelocity, 1e-6, "Reversal must preserve velocity")

        // Step once: velocity decelerates smoothly without snapping sign instantaneously
        mini.tick(1.0 / 120.0)
        assertTrue(abs(mini.emergeProgress - pBefore) < 0.08f)

        // Finish settling hidden
        repeat(180) { mini.tick(1.0 / 60.0) }
        assertFalse(mini.isMounted)
        assertEquals(0f, mini.alpha, 1e-3f)
    }
}
