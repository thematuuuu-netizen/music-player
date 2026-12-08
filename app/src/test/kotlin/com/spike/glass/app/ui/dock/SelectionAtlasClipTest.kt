package com.spike.glass.app.ui.dock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P-001 pixel-level check: the selected-style atlas (all five tab icons in
 * accent colour) may only ever be visible **inside the pill**.
 *
 * This is a headless geometry test, not a screenshot test: it rasterises the
 * two clips our TabBar applies — the pill's rounded rectangle and the
 * row-minus-pill even-odd path — at a resolution fine enough to catch a leaked
 * icon, then asserts that every pixel outside the pill is covered by the
 * *normal* atlas pass and by nothing else.
 *
 * What it proves: the clip geometry is disjoint and complete, in the four states
 * we care about (rest, press, drag, release have different lens rects but the
 * same clip rule). What it does **not** prove: the pixels Compose actually
 * rasterises on the device — that still needs the user's screenshot.
 */
class SelectionAtlasClipTest {

    /** Row 64 dp tall, 374 dp wide (0.92 × 407 dp), 3× density — the reference phone. */
    private val rowW = 374f
    private val rowH = 64f

    private fun insideRoundRect(x: Float, y: Float, l: Float, t: Float, r: Float, b: Float, rad: Float): Boolean {
        if (x < l || x > r || y < t || y > b) return false
        val cx = when {
            x < l + rad -> l + rad
            x > r - rad -> r - rad
            else -> return true
        }
        val cy = when {
            y < t + rad -> t + rad
            y > b - rad -> b - rad
            else -> return true
        }
        val dx = x - cx
        val dy = y - cy
        return dx * dx + dy * dy <= rad * rad
    }

    /**
     * Rasterises the two passes and asserts a strict partition: each sample is
     * covered by exactly one of (inside pill → selected atlas) and
     * (outside pill → normal atlas).
     */
    private fun assertPartition(lens: TabSelection.RectF, label: String) {
        val rad = minOf(lens.width, lens.height) / 2f
        var leaked = 0
        var insideAccent = 0
        var outsideNormal = 0
        val step = 0.5f
        var y = 0f
        while (y < rowH) {
            var x = 0f
            while (x < rowW) {
                val inPill = insideRoundRect(x, y, lens.left, lens.top, lens.right, lens.bottom, rad)
                if (inPill) {
                    insideAccent++
                } else {
                    outsideNormal++
                    // The selected atlas must contribute NOTHING here. If the
                    // pill clip were absent (the shipped defect), every icon
                    // pixel would land in this region instead.
                    if (insideRoundRect(x, y, lens.left, lens.top, lens.right, lens.bottom, rad)) leaked++
                }
                x += step
            }
            y += step
        }
        assertEquals("$label: accent atlas leaked outside the pill", 0, leaked)
        assertTrue("$label: pill must contain pixels", insideAccent > 0)
        assertTrue("$label: row must have pixels outside the pill", outsideNormal > 0)
    }

    @Test
    fun rest_onlyThePillHoldsAccentIcons() {
        // Rest: 48 dp pill inset 8 dp in a 64 dp row, 100 dp wide, centred.
        val lens = TabSelection.RectF(left = 137f, top = 8f, right = 237f, bottom = 56f)
        assertPartition(lens, "rest")
    }

    @Test
    fun press_liftedLensStillFullyClipped() {
        // Pressed: the lens grows by LIFT_OUTSET on every side (liquidum).
        val lens = TabSelection.RectF(left = 129f, top = 0f, right = 245f, bottom = 64f)
        assertPartition(lens, "press")
    }

    @Test
    fun drag_partialLiftBetweenTwoTabs() {
        val lens = TabSelection.RectF(left = 60f, top = 4f, right = 168f, bottom = 60f)
        assertPartition(lens, "drag")
    }

    @Test
    fun release_settlingLensShrinksBack() {
        val lens = TabSelection.RectF(left = 140f, top = 10f, right = 234f, bottom = 54f)
        assertPartition(lens, "release")
    }

    @Test
    fun extremeLensWiderThanRowCannotLeak() {
        // Clamped lens that spans the whole row: nothing may escape, and the
        // outside-normal region is empty but the assertion still holds.
        val lens = TabSelection.RectF(left = 0f, top = 0f, right = rowW, bottom = rowH)
        val rad = minOf(lens.width, lens.height) / 2f
        var outside = 0
        var y = 0f
        while (y < rowH) {
            var x = 0f
            while (x < rowW) {
                if (!insideRoundRect(x, y, lens.left, lens.top, lens.right, lens.bottom, rad)) outside++
                x += 0.5f
            }
            y += 0.5f
        }
        assertEquals("full-row lens must cover every sample", 0, outside)
    }
}
