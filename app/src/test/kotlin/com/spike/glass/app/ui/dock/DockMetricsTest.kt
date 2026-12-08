package com.spike.glass.app.ui.dock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the dock numbers against the token file.
 *
 * `docs/specs/design-tokens.json` is the single source of numbers (AGENTS.md
 * §4). Kotlin cannot read JSON at compile time, so this test re-states the four
 * dock values and fails when the code drifts from the tokens. If a token
 * changes, this test is the thing that forces the code to follow.
 */
class DockMetricsTest {


    // Transcribed from docs/specs/design-tokens.json, and cross-checked there:
    // capsuleHeightDp is liquidum's 62pt bar (tab_bar.dart:76) and
    // capsuleInsetDp its 4pt inset (physics.dart:37).
    private val capsuleWidthFraction = 0.92f
    private val capsuleHeightDp = 62f
    private val capsuleGapDp = 7f
    private val miniCoverDiameterDp = 52f

    @Test
    fun capsuleWidthMatchesToken() {
        assertEquals(capsuleWidthFraction, DockMetrics.CapsuleWidthFraction, 0f)
    }

    @Test
    fun capsuleHeightMatchesToken() {
        assertEquals(capsuleHeightDp, DockMetrics.CapsuleHeight.value, 0f)
        assertEquals(capsuleHeightDp, DockMetrics.TabBarHeight.value, 0f)
        assertEquals(capsuleHeightDp, DockMetrics.MiniPlayerHeight.value, 0f)
    }

    @Test
    fun gapMatchesToken() {
        assertEquals(capsuleGapDp, DockMetrics.CapsuleGap.value, 0f)
    }

    @Test
    fun miniCoverMatchesToken() {
        assertEquals(miniCoverDiameterDp, DockMetrics.MiniCoverDiameter.value, 0f)
    }

    /**
     * liquidum holds its resting pill inside the platter by 4pt on every side
     * (`physics.dart:37` inset, `:41` tabHeight = 62 − 2·4 = 54). Pinned here so
     * the inset cannot drift away from the height it was read with.
     */
    @Test
    fun insetMatchesLiquidum() {
        assertTrue(
            "inset must be liquidum's 4, got ${DockMetrics.CapsuleInset.value}",
            DockMetrics.CapsuleInset.value == 4f,
        )
        // liquidum's tabHeight = bar 62 - 2 x inset 4 = 54 (physics.dart:41).
        val tabHeight = (DockMetrics.CapsuleHeight - DockMetrics.CapsuleInset * 2).value
        assertTrue(
            "liquidum's tabHeight must be 54, got $tabHeight",
            tabHeight == 54f,
        )
    }

    @Test
    fun contentHeightIsTheSum() {
        val expected = capsuleHeightDp * 2 + capsuleGapDp
        assertEquals(expected, DockMetrics.ContentHeight.value, 0f)
    }

    /**
     * The cover must fit inside the capsule with a visible ring of glass around
     * it: at least 4 dp of capsule on every side.
     */
    @Test
    fun miniCoverLeavesGlassAroundIt() {
        // 62 dp capsule, 52 dp cover -> 5 dp of glass above and below. The old
        // expectation of 6 came from the 64 dp height that had no liquidum
        // source; the requirement is "at least 4 dp", so 5 satisfies it.
        val margin = (capsuleHeightDp - miniCoverDiameterDp) / 2f
        assertTrue("cover margin must be at least 4 dp, got $margin", margin >= 4f)
        assertEquals(5f, margin, 0f)
    }
}
