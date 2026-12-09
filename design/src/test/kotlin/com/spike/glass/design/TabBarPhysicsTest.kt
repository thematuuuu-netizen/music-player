package com.spike.glass.design

import com.spike.glass.design.physics.TabBarPhysics
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassTab
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TabBarPhysicsTest {

    @Test
    fun sixTabOrderAndLayoutGeometryMatchSpecAndLiquidum() {
        assertEquals(
            listOf("Artists", "Albums", "Home", "Songs", "Playlists", "Favorites"),
            GlassTab.entries.map { it.label },
        )

        val physics = TabBarPhysics(count = 6, initialSelectedIndex = 2)
        val barWidth = DesignTokens.REF_VIEWPORT_WIDTH_DP * DesignTokens.CAPSULE_WIDTH_FRACTION.toDouble()
        physics.layout(widthDp = barWidth, heightDp = DesignTokens.CAPSULE_HEIGHT_DP.toDouble(), tabCount = 6)

        assertEquals(4.0, TabBarPhysics.INSET_DP)
        assertEquals(54.0, physics.pillHeightDp, 1e-6)
        assertEquals(33.0, TabBarPhysics.overlapForCount(6), 1e-6)

        val expectedPillWidth = (barWidth - 8.0 + 33.0) / 6.0
        assertEquals(expectedPillWidth, physics.pillWidthDp, 1e-4)
        assertEquals(4.0 + expectedPillWidth / 2.0, physics.tabCenterDp(0), 1e-4)
        assertEquals(barWidth - 4.0 - expectedPillWidth / 2.0, physics.tabCenterDp(5), 1e-4)
        assertFalse(physics.isActive, "Initial settled bar must have zero active animation")
    }

    @Test
    fun quickTapSwellsLiftsHangsAndSettlesToRestWithZeroResidualTicker() {
        val physics = TabBarPhysics(count = 6, initialSelectedIndex = 2)
        physics.layout(374.44, 62.0, 6)

        var now = 0.0
        physics.tick(now)

        val targetX = physics.tabCenterDp(4)
        physics.pointerDown(targetX, 31.0, timeSec = 0.005)
        now += 1.0 / 60.0
        physics.tick(now)

        // Advance past 15ms lift delay and 24ms catch-up delay while pressed
        repeat(8) {
            now += 1.0 / 120.0
            physics.tick(now)
        }
        assertTrue(physics.platterScale > 1.01, "Bar should swell toward 1.0355 when pressed")
        assertTrue(physics.liftProgress > 0.2f, "Lens should lift after 15ms")
        assertTrue(physics.lensRectDp.height > physics.pillRectDp.height + 2f, "Lifted lens must outgrow pill (+8dp/side)")

        val chosen = physics.pointerUp(timeSec = now)
        assertEquals(4, chosen)
        assertEquals(4, physics.selectedIndex)

        // Hang time (0.22s): lens stays lifted right after quick tap release
        now += 0.05
        physics.tick(now)
        assertTrue(physics.liftProgress > 0.5f, "Lens should remain lifted during 0.22s quick-tap hang")

        // Advance 2.5 seconds; all springs must converge and stop ticking
        var stillRunning = true
        repeat(180) {
            now += 1.0 / 60.0
            stillRunning = physics.tick(now)
        }
        assertFalse(stillRunning, "TabBarPhysics ticker must stop completely once settled")
        assertEquals(0f, physics.liftProgress, 1e-3f)
        assertEquals(1.0, physics.platterScale, 1e-3)
        assertEquals(physics.tabCenterDp(4), physics.lensCenterXInPlatter, 0.05)
    }

    @Test
    fun dragFlexStaysBoundedAndMovesSmoothlyWithoutReduceMotionLift() {
        val physics = TabBarPhysics(count = 6, initialSelectedIndex = 2)
        physics.layout(374.44, 62.0, 6)
        var now = 0.0
        physics.tick(now)

        physics.pointerDown(physics.tabCenterDp(1), 31.0, timeSec = 0.0)
        for (step in 1..20) {
            now += 1.0 / 60.0
            physics.pointerMove(physics.tabCenterDp(1) + step * 8.0, 31.0, timeSec = now)
            physics.tick(now)
            assertTrue(abs(physics.flexScaleX - 1.0) <= 0.35, "Flex X scale must stay within soft-body bounds")
            assertTrue(abs(physics.flexScaleY - 1.0) <= 0.45, "Flex Y scale must stay within flatten/bulge bounds")
        }
        physics.pointerUp(timeSec = now)

        // Reduce motion disables swell and lift while still smoothly switching selected tab
        val rm = TabBarPhysics(count = 6, initialSelectedIndex = 0).apply {
            reduceMotion = true
            layout(374.44, 62.0, 6)
        }
        rm.tick(0.0)
        rm.pointerDown(rm.tabCenterDp(3), 31.0, timeSec = 0.0)
        var t = 0.0
        repeat(15) {
            t += 1.0 / 60.0
            rm.tick(t)
        }
        assertEquals(1.0, rm.platterScale, 1e-5)
        assertEquals(0f, rm.liftProgress, 1e-5f)
        assertEquals(3, rm.pointerUp(t))
    }
}
