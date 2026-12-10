package com.spike.glass.design

import com.spike.glass.design.physics.GlassPressPhysics
import com.spike.glass.design.physics.MiniPlayerVisibilityPhysics
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.physics.SwitchPhysics
import com.spike.glass.design.physics.TabBarPhysics
import com.spike.glass.design.player.AtomicQueueSnapshot
import com.spike.glass.design.player.BassEnergyTracker
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class Phase5RegressionTest {

    @Test
    fun switchPhysicsClampsTravelTo22DpWithZeroOvershoot() {
        val sw = SwitchPhysics(initialChecked = false)
        assertEquals(22.0, SwitchPhysics.TRAVEL_DP, 1e-6)

        // Tap-to-ON with Liquidum (452, 44.8) overdamped travel spring
        var t = 0.0
        sw.pointerDown(t)
        t += 0.05
        val next = sw.pointerUp(t)
        assertTrue(next)

        var prevX = sw.thumbCenterXDp
        var settled = false
        repeat(180) {
            t += 1.0 / 60.0
            val active = sw.tick(t)
            val cx = sw.thumbCenterXDp
            assertTrue(
                cx in (SwitchPhysics.MIN_THUMB_CENTER_X_DP.toFloat() - 1e-3f)..(SwitchPhysics.MAX_THUMB_CENTER_X_DP.toFloat() + 1e-3f),
                "Thumb center $cx slipped outside [20.5, 42.5]",
            )
            assertTrue(cx >= prevX - 1e-4f, "Overdamped (452, 44.8) must not overshoot backwards ($cx < $prevX)")
            assertTrue(sw.positionProgress in 0f..1f, "Switch progress must stay clamped in [0..1], got ${sw.positionProgress}")
            prevX = cx
            if (!active) settled = true
        }
        assertTrue(settled, "Switch must settle cleanly to isActive == false at rest")
        assertFalse(sw.isActive)
        assertEquals(SwitchPhysics.MAX_THUMB_CENTER_X_DP.toFloat(), sw.thumbCenterXDp, 0.05f)

        // Extreme negative drag beyond left boundary and extreme positive drag beyond right boundary
        sw.pointerDown(t)
        sw.dragBy(-250.0, t + 0.016)
        assertTrue(sw.thumbCenterXDp >= SwitchPhysics.MIN_THUMB_CENTER_X_DP.toFloat() - 1e-3f)
        sw.dragBy(400.0, t + 0.032)
        assertTrue(sw.thumbCenterXDp <= SwitchPhysics.MAX_THUMB_CENTER_X_DP.toFloat() + 1e-3f)
        sw.pointerCancel(t + 0.048)
    }

    @Test
    fun atomicAlbumPlayGuaranteesImmediateMiniPlayerWithoutNullTransient() {
        val library = (1..10).toList()
        val albumTracks = listOf(101, 102)

        // Simulate playing track #9 from the 10-track library
        var snap = AtomicQueueSnapshot<Int>().playQueue(library, startIndex = 8)
        assertEquals(9, snap.currentItem)
        assertTrue(snap.shouldShowMiniPlayer)

        val mini = MiniPlayerVisibilityPhysics(initialVisible = false)
        mini.setPlaybackState(snap.currentItem != null, snap.playbackState)
        assertTrue(mini.isMounted)
        assertTrue(mini.targetVisible)

        // Play first track from a 2-track AlbumDetailView (smaller than old index 8!)
        snap = snap.playQueue(albumTracks, startIndex = 0)
        assertNotNull(snap.currentItem, "Album switch must never expose a null currentItem")
        assertEquals(101, snap.currentItem)
        assertEquals(PlaybackUiState.PLAYING, snap.playbackState)
        assertTrue(snap.shouldShowMiniPlayer)

        mini.setPlaybackState(snap.currentItem != null, snap.playbackState)
        assertTrue(mini.targetVisible, "Mini-player targetVisible must remain true immediately after album play")
        assertTrue(mini.isMounted, "Mini-player must remain mounted immediately after album play")

        repeat(90) { mini.tick(1.0 / 60.0) }
        assertTrue(mini.isSettled)
        assertEquals(1f, mini.alpha, 1e-2f)
        assertEquals(1f, mini.scale, 1e-2f)

        // Stop & clear transitions cleanly to unmounted zero-at-rest state
        snap = snap.stop()
        assertFalse(snap.shouldShowMiniPlayer)
        mini.setPlaybackState(snap.currentItem != null, snap.playbackState)
        repeat(180) { mini.tick(1.0 / 60.0) }
        assertTrue(mini.isSettled)
        assertFalse(mini.isMounted)
    }

    @Test
    fun allPhysicsAndAudioTrackersReachZeroAtRestWhenIdleOrPaused() {
        val tabBar = TabBarPhysics(count = 6, initialSelectedIndex = 2)
        tabBar.layout(380.0, 62.0, 6)
        assertFalse(tabBar.isActive, "Tab bar must start completely idle")
        tabBar.select(4)
        var t = 0.0
        repeat(240) {
            t += 1.0 / 60.0
            tabBar.tick(t)
        }
        assertFalse(tabBar.isActive, "Tab bar must reach zero-at-rest after selection settles")

        val press = GlassPressPhysics()
        press.pointerDown(24.0, 24.0)
        repeat(10) { press.tick(1.0 / 60.0) }
        press.pointerUp()
        repeat(180) { press.tick(1.0 / 60.0) }
        assertFalse(press.isActive, "GlassPressPhysics must reach zero-at-rest after release")

        val tracker = BassEnergyTracker(22050)
        val idleBrightness = tracker.stepAnalysisFrame(isPlaying = false, reduceMotion = false)
        assertEquals(1.3f, idleBrightness, 1e-4f)
        assertEquals(0f, tracker.smoothedLevel, 1e-4f)
    }
}
