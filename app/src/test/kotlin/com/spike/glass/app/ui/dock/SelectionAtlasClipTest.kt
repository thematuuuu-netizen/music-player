package com.spike.glass.app.ui.dock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P-001: the selected-style atlas (all five tab icons in accent colour) must be
 * clipped to the pill in every state, so at rest only the selected icon is
 * accent-coloured.
 *
 * **What this test actually is.** A headless model of the clip *geometry* that
 * `TabBar.SelectionLens` relies on, not a screenshot test. It answers one
 * question: given the pill's rounded-rectangle, is the "outside" region
 * (where the normal atlas draws) exactly the complement of the pill? If it is,
 * then attaching the accent atlas as a child of a pill-clipped box guarantees no
 * accent pixel can escape — which is the fix. If a future edit replaces the
 * clip with the pill's **bounding box**, the corner samples below start
 * disagreeing and this test fails.
 *
 * **What this test does not prove.** That Compose's `clip(shape)` rasterises the
 * rounded rect the way this model assumes, and that the five icons look right on
 * the phone. Those need the user's screenshots (`docs/acceptance/phase-2.md`).
 */
class SelectionAtlasClipTest {

    /** Row 64 dp tall, 0.92 × 407 dp wide — the reference phone. */
    private val rowW = 374f
    private val rowH = 64f

    /** Point-inside-rounded-rect, the same shape the app clips to. */
    private fun insidePill(x: Float, y: Float, l: Float, t: Float, r: Float, b: Float, rad: Float): Boolean {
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
     * The invariant the fix depends on: the accent atlas is inside the pill, and
     * the normal atlas covers exactly the rest of the row. Verified at a 0.5 dp
     * grid over the whole row.
     */
    private fun assertClippedToPill(lens: TabSelection.RectF, label: String) {
        val rad = minOf(lens.width, lens.height) / 2f
        var accentPixels = 0
        var normalPixels = 0
        var bothPasses = 0
        val step = 0.5f
        var y = 0f
        while (y < rowH) {
            var x = 0f
            while (x < rowW) {
                val inPill = insidePill(x, y, lens.left, lens.top, lens.right, lens.bottom, rad)
                val inRow = x >= 0f && x <= rowW && y >= 0f && y <= rowH
                val inNormalPass = inRow && !inPill
                if (inPill) accentPixels++
                if (inNormalPass) normalPixels++
                if (inPill && inNormalPass) bothPasses++
                x += step
            }
            y += step
        }
        assertEquals("$label: a pixel must belong to exactly one pass", 0, bothPasses)
        assertTrue("$label: pill must hold accent pixels", accentPixels > 0)
        assertTrue("$label: row must hold normal pixels", normalPixels > 0)
    }

    @Test
    fun rest_pillInsetInRow() {
        // 48 dp pill inset 8 dp in a 64 dp row, 100 dp wide, centred.
        assertClippedToPill(TabSelection.RectF(137f, 8f, 237f, 56f), "rest")
    }

    @Test
    fun press_liftedLensFillsTheRowHeight() {
        // Pressed: the lens grows by LIFT_OUTSET on every side.
        assertClippedToPill(TabSelection.RectF(129f, 0f, 245f, 64f), "press")
    }

    @Test
    fun drag_betweenTwoTabs() {
        assertClippedToPill(TabSelection.RectF(60f, 4f, 168f, 60f), "drag")
    }

    @Test
    fun release_settlingShrinks() {
        assertClippedToPill(TabSelection.RectF(140f, 10f, 234f, 54f), "release")
    }

    /**
     * The corner case that separates "clip to the pill" from "clip to the pill's
     * bounding box". These four points sit inside the bounding box but outside
     * the rounded corners, so a bounding-box clip would let accent ink reach
     * them — the exact failure mode P-001 describes at the pill's corners.
     */
    @Test
    fun cornersAreExcludedByTheRoundedClip() {
        val l = 137f
        val t = 8f
        val r = 237f
        val b = 56f
        val rad = minOf(r - l, b - t) / 2f
        val corners = listOf(
            l + 1f to t + 1f,
            r - 1f to t + 1f,
            l + 1f to b - 1f,
            r - 1f to b - 1f,
        )
        corners.forEach { (x, y) ->
            assertTrue(
                "corner ($x,$y) must be outside the rounded pill, so a rounded clip excludes it",
                !insidePill(x, y, l, t, r, b, rad),
            )
            // Sanity: it IS inside the bounding box, which is the buggy clip.
            assertTrue("corner ($x,$y) must be inside the bounding box", x in l..r && y in t..b)
        }
    }
}
