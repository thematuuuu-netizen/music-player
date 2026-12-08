package com.spike.glass.design.glass.qwea0

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the QWEA0 material to `docs/specs/design-tokens.json`.
 *
 * The token file is the single source of numbers, but Kotlin cannot read JSON at
 * compile time, so these tests restate the eight `qwea0.*` panel values and fail
 * when a constant drifts. They also pin the two adaptive caps against QWEA0's
 * own formulas, because those are the only places the app is allowed to
 * disagree with the panel.
 *
 * Expected values at the reference capsule (64 dp short side, 3× density) come
 * from `docs/specs/qwea0-mapping.md`.
 */
class Qwea0ValuesTest {

    private val m64 = Qwea0Values.atCapsule(64f * 3f)

    @Test
    fun blurMatchesTheToken() {
        // qwea0.blur = 60 (panel px at 3×).
        assertEquals(60f, m64.blurPx, 0f)
    }

    @Test
    fun dispersionSpecularSaturationTintMatchTheTokens() {
        assertEquals(0.23f, m64.dispersion, 0f)      // qwea0.dispersion
        assertEquals(2.49f, m64.spec, 0f)            // qwea0.specular
        assertEquals(2.07f, m64.innerShadow, 0f)     // qwea0.innerShadow
        assertEquals(1.67f, m64.saturation, 0f)      // qwea0.saturationPercent / 100
        assertEquals(0.86f, m64.tintAlpha, 0f)       // qwea0.tintAlphaPercent / 100
    }

    @Test
    fun bevelIsThePanelRatioTimesTheViewport() {
        // qwea0.bevel 0.04 × 192 px = 7.68 px, well under the 0.3·minDim cap.
        assertEquals(0.04f * 192f, m64.bevelPx, 1e-4f)
    }

    @Test
    fun refractionIsClampedByQwea0AdaptiveCap() {
        // 0.66 × 192 = 126.72 raw; cap = 0.7 · 192 · min(1, 192/110) = 134.4.
        // At 64 dp the raw value is under the cap, so the token passes through.
        assertEquals(0.66f * 192f, m64.refractPx, 1e-4f)
    }

    /** A tiny control must get a proportionally tiny band, never the full one. */
    @Test
    fun smallControlsAreCappedAdaptively() {
        val tiny = Qwea0Values.atCapsule(30f)
        val cap = 0.7f * 30f * (30f / 110f)
        assertEquals(cap, tiny.refractPx, 1e-4f)
        assertTrue("bevel never drops below 2 px", tiny.bevelPx >= 2f)
    }

    @Test
    fun halfThicknessIsTheCylinderRadius() {
        assertEquals(96f, m64.halfThicknessPx, 0f)
    }

    /** Resolving the same size twice must give the same material (cacheable). */
    @Test
    fun resolutionIsDeterministic() {
        assertEquals(m64, Qwea0Values.atCapsule(192f))
    }
}
