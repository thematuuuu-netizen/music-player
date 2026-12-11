package com.spike.glass.design

import com.spike.glass.design.motion.GlassSpring
import com.spike.glass.design.player.NowPlayingVisualMath
import com.spike.glass.design.player.NowPlayingVisualTokens
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NowPlayingPhoneVerdictTest {

    private fun repoRoot(): File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").exists() }
        ?: error("Could not locate repository root")

    @Test
    fun coverlessHaloEntry_reusesSharedShaderAndDoesNotRecaptureGlassForTwentyEntries() {
        val root = repoRoot()
        val screen = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt").readText()
        val mainActivity = File(root, "app/src/main/kotlin/com/spike/glass/app/MainActivity.kt").readText()
        val haloHost = File(root, "app/src/main/kotlin/com/spike/glass/app/glass/HardwareShaderHost.kt").readText()
        val backdropLayer = screen.substringAfter("fun NowPlayingBackdropLayer(")
            .substringBefore("fun NowPlayingGlassOverlay(")

        // The screen owns one Halo surface; it never invalidates the shared glass capture per Halo tick.
        assertEquals(1, Regex("AnimatedHaloSurface\\(").findAll(backdropLayer).count())
        assertFalse(backdropLayer.contains("invalidateAllGlassViews"))
        assertFalse(backdropLayer.contains("onTicked ="))
        assertFalse(backdropLayer.contains("beginAnimationMotion"))
        assertTrue(haloHost.contains("private var haloShader: Any? = null"))
        assertTrue(haloHost.contains("RuntimeShader(AgslShaders.HALO_AGSL).also { haloShader = it }"))
        assertTrue(mainActivity.contains("NowPlayingVisualMath.isMiniPlayerHaloActive(npProgress)"))

        val transitionFrames = (0 until 60).map { it / 60f }
        repeat(10) {
            val playingHaloFrames = transitionFrames.count {
                NowPlayingVisualMath.shouldAnimateHalo(
                    hasHaloBackdrop = true,
                    isPlaying = true,
                    reduceMotion = false,
                    isForeground = true,
                    transitionProgress = it,
                )
            }
            val pausedHaloFrames = transitionFrames.count {
                NowPlayingVisualMath.shouldAnimateHalo(
                    hasHaloBackdrop = true,
                    isPlaying = false,
                    reduceMotion = false,
                    isForeground = true,
                    transitionProgress = it,
                )
            }
            assertTrue(
                transitionFrames.none { progress ->
                    NowPlayingVisualMath.isMiniPlayerHaloActive(progress) &&
                        NowPlayingVisualMath.shouldAnimateHalo(true, true, false, true, progress)
                },
                "Mini-player and Now Playing must never start competing Halo tickers",
            )
            assertTrue(playingHaloFrames > 0, "A playing coverless Halo should remain animated")
            assertEquals(0, pausedHaloFrames, "A paused coverless entry must not tick Halo")
        }
    }

    @Test
    fun coverlessCardIsEmptyAndFramingUsesSpacingTokensWithoutResizingArtwork() {
        val root = repoRoot()
        val screen = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt").readText()
        val backdropLayer = screen.substringAfter("fun NowPlayingBackdropLayer(")
            .substringBefore("fun NowPlayingGlassOverlay(")

        assertTrue(backdropLayer.contains(".background(bgBase)"), "Coverless square should mask the Halo with the plain page base")
        assertTrue(screen.contains("TITLE_BLOCK_TOP_PADDING_DP.dp"))
        assertTrue(screen.contains("(-NowPlayingVisualTokens.COVER_CARD_LIFT_DP).dp"))
        assertTrue(screen.contains("CAPSULE_TO_BOTTOM_BUTTONS_GAP_DP.dp"))
        assertTrue(screen.contains(".size(cardSideDp.dp)"), "The cover square's existing size calculation must remain intact")
        assertEquals(8f, NowPlayingVisualTokens.COVER_CARD_LIFT_DP)
        assertEquals(24f, NowPlayingVisualTokens.CAPSULE_TO_BOTTOM_BUTTONS_GAP_DP)
    }

    @Test
    fun pauseDimUsesOneClampedAlphaAndLiquidumSpringSettlesAroundFourHundredMilliseconds() {
        val root = repoRoot()
        val screen = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt").readText()
        val mainActivity = File(root, "app/src/main/kotlin/com/spike/glass/app/MainActivity.kt").readText()
        val dimLayer = screen.substringAfter("fun NowPlayingPauseDimOverlay(")
            .substringBefore("private fun TransportStateDotSlot(")
        val glassChrome = mainActivity.substringAfter("private fun GlassChromeLayer(")
            .substringBefore("private fun ModalOverlayLayer(")
        assertTrue(dimLayer.contains("GlassSpring("))
        assertTrue(dimLayer.contains("PAUSED_PAGE_DIM_ALPHA"))
        assertTrue(dimLayer.contains("pauseDimOverlayAlpha"))
        assertTrue(dimLayer.contains("Color.Black.copy"))
        assertTrue(dimLayer.indexOf("fillMaxSize()") >= 0)
        assertTrue(glassChrome.indexOf("NowPlayingGlassOverlay(") < glassChrome.indexOf("NowPlayingPauseDimOverlay("))

        assertTrue(abs(NowPlayingVisualMath.pauseDimOverlayAlpha(0f, 1f) - 0f) < 1e-6f)
        assertTrue(abs(NowPlayingVisualMath.pauseDimOverlayAlpha(0.75f, 1f) - 0.75f) < 1e-6f)
        assertTrue(abs(NowPlayingVisualMath.pauseDimOverlayAlpha(0.75f, 0.5f) - 0.375f) < 1e-6f)
        assertTrue(abs(NowPlayingVisualMath.pauseDimOverlayAlpha(1f, 2f) - 0.75f) < 1e-6f)

        val spring = GlassSpring(
            response = NowPlayingVisualTokens.PAUSE_DIM_RESPONSE_SECONDS,
            dampingRatio = NowPlayingVisualTokens.PAUSE_DIM_DAMPING_RATIO,
            initialValue = 0.0,
        ).apply { target = NowPlayingVisualTokens.PAUSED_PAGE_DIM_ALPHA.toDouble() }
        var frames = 0
        while (!spring.isSettled && frames < 120) {
            spring.step(1.0 / 60.0)
            assertTrue(spring.value in 0.0..NowPlayingVisualTokens.PAUSED_PAGE_DIM_ALPHA.toDouble())
            frames++
        }
        assertTrue(spring.isSettled)
        assertTrue(frames in 20..32, "Dim spring should settle in roughly 400ms, got ${frames / 60.0}s")
        assertTrue(abs(spring.value - NowPlayingVisualTokens.PAUSED_PAGE_DIM_ALPHA) < 0.001)
    }
}
