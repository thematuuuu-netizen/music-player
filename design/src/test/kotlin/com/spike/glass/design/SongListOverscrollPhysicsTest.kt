package com.spike.glass.design

import com.spike.glass.design.physics.SongListOverscrollPhysics
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SongListOverscrollPhysicsTest {

    private fun repoRoot(): File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").exists() }
        ?: error("Could not locate repository root")

    @Test
    fun topAndBottomPullsAreResistedBoundedAndSpringBackToTheExactBoundary() {
        val top = SongListOverscrollPhysics()
        val firstPull = top.dragBy(20.0)
        assertTrue(firstPull > 0.0 && firstPull < 20.0, "Top pull must have elastic resistance")
        top.dragBy(10_000.0)
        assertEquals(SongListOverscrollPhysics.MAX_DISPLACEMENT_DP, top.offsetDp)
        assertTrue(top.release())
        assertReturnsMonotonicallyToBoundary(top, positive = true)

        val bottom = SongListOverscrollPhysics()
        val firstPush = bottom.dragBy(-20.0)
        assertTrue(firstPush < 0.0 && firstPush > -20.0, "Bottom pull must have elastic resistance")
        bottom.dragBy(-10_000.0)
        assertEquals(-SongListOverscrollPhysics.MAX_DISPLACEMENT_DP, bottom.offsetDp)
        assertTrue(bottom.release())
        assertReturnsMonotonicallyToBoundary(bottom, positive = false)

        val reducedMotion = SongListOverscrollPhysics()
        reducedMotion.dragBy(-48.0)
        assertFalse(reducedMotion.release(reduceMotion = true))
        assertEquals(0.0, reducedMotion.offsetDp)
        assertFalse(reducedMotion.tick(1.0 / 60.0))
    }

    @Test
    fun reversingAnEdgePullReleasesExistingTensionBeforePullingTheOtherEdge() {
        val physics = SongListOverscrollPhysics()
        physics.dragBy(80.0)
        val beforeReverse = physics.offsetDp
        val consumed = physics.consumeTowardRest(-20.0)
        assertEquals(-20.0, consumed, 1e-6)
        assertEquals(beforeReverse - 20.0, physics.offsetDp, 1e-6)
        assertTrue(physics.offsetDp > 0.0)

        val remainingTension = physics.offsetDp
        val released = physics.consumeTowardRest(-100.0)
        assertEquals(-remainingTension, released, 1e-6)
        assertEquals(0.0, physics.offsetDp)
        // If the same gesture crosses the boundary, only its remainder is elastically resisted.
        val crossing = physics.dragBy(-40.0)
        assertTrue(crossing < 0.0, "Excess reverse movement may begin a resisted pull at the opposite edge")
        assertTrue(abs(crossing) < SongListOverscrollPhysics.MAX_DISPLACEMENT_DP)
    }

    @Test
    fun songsListRetainsStableRowKeysAndDisablesThePlatformEdgeEffect() {
        val root = repoRoot()
        val library = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/LibraryScreens.kt").readText()
        val songsView = library.substringAfter("private fun SongsTabView(")
            .substringBefore("\n@Composable\nprivate fun AlbumsTabView")
        val nowPlaying = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt").readText()
        val backdrop = File(root, "app/src/main/kotlin/com/spike/glass/app/glass/GlassBackdrop.kt").readText()

        assertTrue(songsView.contains("items(sorted, key = { it.id })"), "Rows keep song identity and current sort order")
        assertTrue(songsView.contains("\"${'$'}{sorted.size} local tracks\""), "Header count stays tied to the same sorted list")
        val rowBlock = songsView.substringAfter("items(sorted, key = { it.id })")
            .substringBefore("\n        }\n    }\n}")
        assertTrue(rowBlock.contains("OpaqueSongRow("))
        assertFalse(rowBlock.contains(".graphicsLayer"), "Overscroll translates the list, never individual rows")
        assertFalse(rowBlock.contains(".offset("), "Do not draw translated duplicate rows")
        assertTrue(songsView.contains(".nestedScroll(overscrollConnection)"))
        assertTrue(songsView.contains("override fun onPreScroll("))
        assertTrue(songsView.contains("overscrollPhysics.consumeTowardRest("))
        assertTrue(songsView.contains("overscrollEffect = null"), "Avoid stacking Android's edge effect with the elastic translation")
        assertTrue(songsView.contains("translationY = overscrollOffsetDp * density.density"))
        assertTrue(songsView.contains("(available.y / density.density).toDouble()"))
        assertTrue(songsView.contains("overscrollPhysics.release(reduceMotion)"))
        assertTrue(songsView.contains("if (active) backdrop?.notifySceneChanged()"))
        assertTrue(songsView.contains("DisposableEffect(backdrop, overscrollTickerRunning)"))
        assertTrue(backdrop.contains("override fun onPostScroll("), "Existing shared scroll invalidation remains in place")

        val backdropLayer = nowPlaying.substringAfter("fun NowPlayingBackdropLayer(")
            .substringBefore("fun NowPlayingGlassOverlay(")
        assertTrue(backdropLayer.contains("val coverEdgeBrush = remember(isDark, coverBitmap != null)"))
        assertTrue(backdropLayer.contains("if (coverBitmap == null)"))
        assertTrue(backdropLayer.contains("Brush.sweepGradient("))
        assertTrue(backdropLayer.contains("Modifier.border(1.dp, coverEdgeBrush"))
        assertTrue(backdropLayer.contains("if (coverEdgeBrush != null)"), "Gradient draws only for actual cover art")
        assertFalse(backdropLayer.contains("blur("), "Cover edge must not add a blur pass")
        assertFalse(backdropLayer.contains("withFrameNanos"), "Cover edge must not add an animation ticker")
    }

    private fun assertReturnsMonotonicallyToBoundary(physics: SongListOverscrollPhysics, positive: Boolean) {
        var previous = physics.offsetDp
        var active: Boolean
        var frames = 0
        do {
            active = physics.tick(1.0 / 60.0)
            val current = physics.offsetDp
            if (positive) {
                assertTrue(current <= previous + 1e-7, "Top pull spring reversed direction: $previous → $current")
                assertTrue(current >= -1e-7, "Top pull crossed the list boundary")
            } else {
                assertTrue(current >= previous - 1e-7, "Bottom pull spring reversed direction: $previous → $current")
                assertTrue(current <= 1e-7, "Bottom pull crossed the list boundary")
            }
            previous = current
            frames++
        } while (active && frames < 120)

        assertFalse(active, "Overscroll return spring must settle and release its ticker")
        assertTrue(frames / 60.0 < 0.400, "Overscroll spring took ${frames / 60.0}s")
        assertEquals(0.0, physics.offsetDp)
        assertFalse(physics.tick(1.0 / 60.0), "Settled edge must not leave an idle ticker running")
    }
}
