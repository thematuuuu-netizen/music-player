package com.spike.glass.design

import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.optics.GlassOptics
import com.spike.glass.design.optics.LensOptics
import com.spike.glass.design.physics.GlassPressPhysics
import com.spike.glass.design.physics.SwitchPhysics
import com.spike.glass.design.tokens.AccentPalette
import com.spike.glass.design.tokens.AppColorPalettes
import com.spike.glass.design.tokens.ContrastMath
import com.spike.glass.design.tokens.DesignTokens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlassOpticsAndTokensTest {

    @Test
    fun tokensAndPalettesMeetAccessibilityContrastAndTargetMinimums() {
        assertEquals(62f, DesignTokens.CAPSULE_HEIGHT_DP)
        assertEquals(7f, DesignTokens.CAPSULE_GAP_DP)
        assertEquals(52f, DesignTokens.MINI_COVER_DIAMETER_DP)
        assertTrue(DesignTokens.TOP_ACTION_BUTTON_DP >= DesignTokens.MIN_TOUCH_TARGET_DP)

        for (isDark in listOf(false, true)) {
            for (palette in AccentPalette.entries) {
                val t = AppColorPalettes.tokensFor(isDark, palette)
                val primaryOnBg = ContrastMath.contrastRatio(t.textPrimaryArgb, t.backgroundArgb)
                val secondaryOnSurface = ContrastMath.contrastRatio(t.textSecondaryArgb, t.surfaceArgb)
                assertTrue(
                    primaryOnBg >= DesignTokens.MIN_CONTRAST_RATIO,
                    "Primary text contrast too low for ${palette.id} dark=$isDark: $primaryOnBg",
                )
                assertTrue(
                    secondaryOnSurface >= DesignTokens.MIN_CONTRAST_RATIO,
                    "Secondary text contrast too low for ${palette.id} dark=$isDark: $secondaryOnSurface",
                )
            }
        }
    }

    @Test
    fun glassAppearanceHysteresisAndAccessibilityFlagsBehaveDeterministically() {
        val appearance = GlassAppearance(initialDark = false, heightDp = 62.0)
        assertFalse(appearance.isDark)

        // Hysteresis keeps light above 0.210, turns dark below 0.210
        appearance.sample(0.30, snapImmediately = true)
        assertFalse(appearance.isDark)
        appearance.sample(0.15, snapImmediately = true)
        assertTrue(appearance.isDark)
        // Must cross > 0.492 to return light
        appearance.sample(0.40, snapImmediately = true)
        assertTrue(appearance.isDark)
        appearance.sample(0.60, snapImmediately = true)
        assertFalse(appearance.isDark)

        // Reduce transparency disables refraction and sets 20dp heavy blur sigma
        appearance.reduceTransparency = true
        assertEquals(0.0, appearance.refraction)
        assertEquals(20.0, GlassOptics.forDimensions(62.0, 62.0, reduceTransparency = true).heavySigmaDp)
        assertEquals(2.9, GlassOptics.forDimensions(62.0, 62.0, reduceTransparency = false).heavySigmaDp, 1e-4)
    }

    @Test
    fun switchAndButtonPressPhysicsConvergeAndHonorBounds() {
        val sw = SwitchPhysics(initialChecked = false)
        assertFalse(sw.checked)
        assertEquals(37f, sw.thumbWidthDp, 0.1f)

        sw.pointerDown(0.0)
        sw.tick(0.05)
        assertTrue(sw.liftProgress > 0.2f, "Switch thumb should lift into lens on press")
        assertTrue(sw.thumbWidthDp > 38f, "Lifted thumb should grow toward 58dp")

        val next = sw.pointerUp(0.06)
        assertTrue(next)
        var t = 0.06
        var active = true
        repeat(180) {
            t += 1.0 / 60.0
            active = sw.tick(t)
        }
        assertFalse(active, "Switch springs must settle cleanly")
        assertEquals(1f, sw.positionProgress, 1e-2f)
        assertEquals(0f, sw.liftProgress, 1e-2f)

        val btn = GlassPressPhysics(50.33, 50.33)
        btn.pointerDown(25.0, 25.0)
        repeat(10) { btn.tick(1.0 / 60.0) }
        assertTrue(btn.scaleX > 1.05f, "Large 50.33dp circular glass button should swell cleanly")
        btn.pointerUp()
        repeat(150) { btn.tick(1.0 / 60.0) }
        assertFalse(btn.isActive)
        assertEquals(1f, btn.scaleX, 1e-2f)
        assertEquals(19.165, LensOptics.small(38.33).innerDp, 1e-3)
    }
}
