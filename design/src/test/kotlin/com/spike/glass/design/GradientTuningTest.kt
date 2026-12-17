package com.spike.glass.design

import com.spike.glass.design.player.CoverPaletteGradientTuning
import com.spike.glass.design.player.GradientTuningSettings
import com.spike.glass.design.player.HaloGradientTuning
import com.spike.glass.design.player.PlaceholderGradientTuning
import com.spike.glass.design.player.PauseColorMath
import java.io.File
import com.spike.glass.design.player.ScrimGradientTuning
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GradientTuningTest {
    @Test
    fun independentHaloSectionsSurviveRoundTripWithoutCrossEffects() {
        val initial = GradientTuningSettings()
        val changed = initial.copy(nowPlayingBackdrop = initial.nowPlayingBackdrop.copy(strength = 3.25f))
        val restored = GradientTuningSettings.decode(changed.encode())
        assertEquals(3.25f, restored.nowPlayingBackdrop.strength)
        assertEquals(initial.nowPlayingArtwork, restored.nowPlayingArtwork)
        assertEquals(initial.miniPlayer, restored.miniPlayer)
        assertNotEquals(restored.nowPlayingBackdrop, restored.nowPlayingArtwork)
    }

    @Test
    fun eachSettingsSectionRoundTripsAndCanBeResetToLockedDefaults() {
        val changed = GradientTuningSettings(
            nowPlayingBackdrop = HaloGradientTuning(strength = 3.3f, color1Argb = 0xFF012345L, pausedBrightness = 0.5f),
            nowPlayingArtwork = HaloGradientTuning(speed = 0.31f),
            miniPlayer = HaloGradientTuning(positionX = 3f),
            coverPalette = CoverPaletteGradientTuning(topMixDark = 0.9f, middleColorOverride = 0xFFABCDEFL),
            nowPlayingScrim = ScrimGradientTuning(darkTopHaloAlpha = 0.3f, lightBottomColorOverride = 0xFF102030L, middleColorArgb = 0x00112233L),
            songAlbumPlaceholder = PlaceholderGradientTuning(middleAlpha = 0.9f, startColorOverride = 0xFF654321L, endY = 2f),
            artistPlaceholder = PlaceholderGradientTuning(middlePosition = 0.7f, startX = -2f, endX = 4f),
        )
        assertEquals(changed.sanitized(), GradientTuningSettings.decode(changed.encode()))
        assertEquals(GradientTuningSettings(), GradientTuningSettings.decode(null))
        assertEquals(GradientTuningSettings(), GradientTuningSettings.decode(""))
    }

    @Test
    fun mathSensitiveValuesAreSanitizedAndColorsAreUnsignedArgb() {
        val bad = HaloGradientTuning(
            strength = Float.NaN,
            distance = 0f,
            fovDeg = 200f,
            color0Argb = -1L,
        ).sanitized()
        assertEquals(HaloGradientTuning().strength, bad.strength)
        assertEquals(0.01f, bad.distance)
        assertEquals(179f, bad.fovDeg)
        assertEquals(0xFFFFFFFFL, bad.color0Argb)
    }

    @Test
    fun pausedBrightnessOverloadClampsOnlyToValidColorMath() {
        val color = 0xFFFFFFFFL
        assertEquals(color, PauseColorMath.monoDarkenArgb(color, 0f, 2f))
        assertEquals(0xFFFFFFFFL, PauseColorMath.monoDarkenArgb(color, 1f, 2f))
        val fallbackTarget = PauseColorMath.monoDarkenArgb(color, 1f, Float.NaN)
        assertTrue(fallbackTarget in 0L..0xFFFFFFFFL)
        assertNotEquals(color, fallbackTarget)
    }

    @Test
    fun threeAnimatedSurfacesReceiveDifferentPersistedSections() {
        val root = generateSequence(File(".").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").exists() }
            ?: error("repo root not found")
        val nowPlaying = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt").readText()
        val settingsPanel = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/ChromeAndSettingsOverlays.kt").readText()
        val miniPlayer = File(root, "app/src/main/kotlin/com/spike/glass/app/glass/FloatingGlassDock.kt").readText()
        assert(nowPlaying.contains("tuning = settings.gradientTuning.nowPlayingBackdrop"))
        assert(nowPlaying.contains("tuning = settings.gradientTuning.nowPlayingArtwork"))
        assert(miniPlayer.contains("tuning = miniPlayerHaloTuning"))
        assertFalse(nowPlaying.contains("GradientTuningPanel("), "tuning editor must not be inside Now Playing")
        assertTrue(settingsPanel.contains("GradientTuningPanel("), "tuning editor belongs in hamburger Settings")
        assertTrue(settingsPanel.contains("onSetGradientTuning: (GradientTuningSettings) -> Unit"))
    }

    @Test
    fun staticBrushCoordinatesAndStopsRemainMathSafe() {
        val placeholder = PlaceholderGradientTuning(startX = Float.NaN, endY = 45f, startPosition = 0.9f, endPosition = 0.2f).sanitized()
        assertEquals(0f, placeholder.startX)
        assertEquals(20f, placeholder.endY)
        assertEquals(0.2f, placeholder.startPosition)
        assertEquals(0.9f, placeholder.endPosition)
        assertTrue(placeholder.startPosition < placeholder.middlePosition)
        assertTrue(placeholder.middlePosition < placeholder.endPosition)
    }
}
