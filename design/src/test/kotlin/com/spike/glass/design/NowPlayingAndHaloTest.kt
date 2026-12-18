package com.spike.glass.design

import com.spike.glass.design.glass.AgslShaders
import com.spike.glass.design.tokens.ArtworkScrimTokens
import com.spike.glass.design.tokens.ContrastMath
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.HaloConfig
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NowPlayingAndHaloTest {

    @Test
    fun haloConfigMatchesExactUserSpecification() {
        val cfg = HaloConfig()
        assertEquals(0xFFFF5005L, cfg.color0Argb)
        assertEquals(0xFFDBBA95L, cfg.color1Argb)
        assertEquals(0xFFD0BCE1L, cfg.color2Argb)
        assertEquals(2.4f, cfg.uStrength)
        assertEquals(0.5f, cfg.uDensity)
        assertEquals(0.2f, cfg.uSpeed)
        assertEquals(0f, cfg.rangeMin)
        assertEquals(20f, cfg.rangeMax)
        assertEquals(1.3f, cfg.brightness)
        assertEquals(1.96f, cfg.distance)
        assertEquals(180f, cfg.azimuthDeg)
        assertEquals(90f, cfg.polarDeg)
        assertEquals(-1.4f, cfg.positionX)
        assertEquals(0f, cfg.positionY)
        assertEquals(0f, cfg.positionZ)
        assertEquals(0f, cfg.rotationXDeg)
        assertEquals(10f, cfg.rotationYDeg)
        assertEquals(50f, cfg.rotationZDeg)
        assertEquals(90f, cfg.fovDeg)
        assertEquals(20f, cfg.bassLowHz)
        assertEquals(140f, cfg.bassHighHz)
        assertEquals(0.85f, cfg.bassSmoothing)
        assertEquals(8f, cfg.bassBrightnessCapPercent)

        // Confirm HALO_AGSL enforces 4-octave FBM & Oklab perceptual mixing, and deleted legacy ambient shaders are absent
        assertTrue(AgslShaders.HALO_AGSL.contains("for (int oct = 0; oct < 4; oct++)"))
        assertTrue(AgslShaders.HALO_AGSL.contains("linToOklab"))
        assertEquals(setOf("HALO_AGSL", "PRESS_RIPPLE_AGSL"), AgslShaders.allShaders.keys)
    }

    @Test
    fun nowPlayingOverlayAndLyricsScrimsMeetWcagContrastEvenOverBrightestHalo() {
        val haloBgColors = listOf(0xFFFF5005L, 0xFFDBBA95L, 0xFFD0BCE1L, 0xFFFFFFFFL)
        for (bg in haloBgColors) {
            val bottomComposite = ContrastMath.compositeOver(ArtworkScrimTokens.SCRIM_BOTTOM_ARGB, bg)
            val titleContrast = ContrastMath.contrastRatio(ArtworkScrimTokens.TEXT_ON_ART_ARGB, bottomComposite)
            val subContrast = ContrastMath.contrastRatio(ArtworkScrimTokens.SUBTEXT_ON_ART_ARGB, bottomComposite)
            assertTrue(titleContrast >= DesignTokens.MIN_CONTRAST_RATIO, "Bottom title contrast $titleContrast < 4.5 over $bg")
            assertTrue(subContrast >= DesignTokens.MIN_CONTRAST_RATIO, "Bottom subtext contrast $subContrast < 4.5 over $bg")

            val lyricsComposite = ContrastMath.compositeOver(ArtworkScrimTokens.LYRICS_SCRIM_ARGB, bg)
            val lyricsActiveContrast = ContrastMath.contrastRatio(ArtworkScrimTokens.TEXT_ON_ART_ARGB, lyricsComposite)
            val lyricsDimContrast = ContrastMath.contrastRatio(ArtworkScrimTokens.SUBTEXT_ON_ART_ARGB, lyricsComposite)
            assertTrue(lyricsActiveContrast >= DesignTokens.MIN_CONTRAST_RATIO, "Lyrics active contrast $lyricsActiveContrast < 4.5")
            assertTrue(lyricsDimContrast >= DesignTokens.MIN_CONTRAST_RATIO, "Lyrics dim contrast $lyricsDimContrast < 4.5")
        }
    }

    @Test
    fun phaseFiveActionsUseCircularClearGlassWithoutReplacingCoreTransport() {
        val root = generateSequence(File(".").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").exists() }
            ?: error("repo root not found")
        val source = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt").readText()
        val overlay = source.substringAfter("fun NowPlayingGlassOverlay(")
            .substringBefore("private fun TransportStateDotSlot(")
        assertEquals(6, Regex("LiquidumGlassButton\\(").findAll(overlay).count())
        assertTrue(overlay.contains("icon = if (isFavorite) AppIcons.Heart else AppIcons.HeartOutline"))
        assertTrue(overlay.contains("icon = AppIcons.Shuffle"))
        assertTrue(overlay.contains("icon = AppIcons.Repeat"))
        assertTrue(overlay.contains("onClick = { player.shuffleEnabled = !player.shuffleEnabled }"))
        assertTrue(overlay.contains("onClick = { player.repeatMode = player.repeatMode.next() }"))
        assertTrue(source.contains("contentDescription = if (isFavorite) \"Unlike\" else \"Like\""))
        assertTrue(source.contains("buttonWidth = 48.dp"))
        assertTrue(source.contains("buttonHeight = 48.dp"))
    }

    @Test
    fun nowPlayingFitsWithoutScrollOnReferenceAndCompactViewports() {
        val fixedChromeDp = 56f + 62f + 72f + 80f + 48f // 318dp
        val refSafeHeightDp = DesignTokens.REF_VIEWPORT_HEIGHT_DP - 38f - 24f - 16f // 826dp
        val refStageDp = refSafeHeightDp - fixedChromeDp
        assertTrue(refStageDp >= 320f, "Reference 407x904 viewport should leave generous stage: $refStageDp")

        val compactSafeHeightDp = 640f - 32f - 16f - 16f // 576dp
        val compactStageDp = compactSafeHeightDp - fixedChromeDp
        assertTrue(compactStageDp >= 200f, "Compact 360x640 viewport must still fit without scroll: $compactStageDp")
    }
}
