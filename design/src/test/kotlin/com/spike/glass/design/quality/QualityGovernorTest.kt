package com.spike.glass.design.quality

import org.junit.Assert.assertEquals
import org.junit.Test

class QualityGovernorTest {
    private val cfg = GovernorConfig()
    private val budget = 16_666_667L

    private fun QualityGovernor.window(overFrames: Int = 0) =
        repeat(cfg.windowFrames) { i ->
            onFrame(if (i < overFrames) budget * 2 else budget / 2, budget)
        }

    @Test fun dropsOneStepWhenWindowIsOverBudget() {
        val g = QualityGovernor(GlassTier.High, cfg)
        g.window(cfg.windowFrames)
        assertEquals(GlassTier.Balanced, g.level)
    }

    @Test fun windowAfterChangeIsIgnored() {
        val g = QualityGovernor(GlassTier.High, cfg)
        g.window(cfg.windowFrames)
        g.window(cfg.windowFrames)
        assertEquals(GlassTier.Balanced, g.level)
        g.window(cfg.windowFrames)
        assertEquals(GlassTier.Lite, g.level)
    }

    @Test fun promotesOnlyAfterEnoughStableWindows() {
        val g = QualityGovernor(GlassTier.Balanced, cfg)
        repeat(cfg.upStableWindows - 1) { g.window() }
        assertEquals(GlassTier.Balanced, g.level)
        g.window()
        assertEquals(GlassTier.High, g.level)
    }

    @Test fun thermalCapLimitsEffectiveTierOnly() {
        val g = QualityGovernor(GlassTier.High, cfg)
        g.onThermalStatus(3)
        assertEquals(GlassTier.High, g.level)
        assertEquals(GlassTier.Lite, g.effective)
    }

    @Test fun neverPromotesAboveThermalCap() {
        val g = QualityGovernor(GlassTier.Lite, cfg)
        g.onThermalStatus(3)
        repeat(cfg.upStableWindows * 3) { g.window() }
        assertEquals(GlassTier.Lite, g.level)
    }

    @Test fun failedPromotionDoublesTheWaitingTime() {
        val g = QualityGovernor(GlassTier.Balanced, cfg)
        repeat(cfg.upStableWindows) { g.window() }
        assertEquals(GlassTier.High, g.level)
        g.window()                          // settle
        g.window(cfg.windowFrames)          // ارتقای ناموفق
        assertEquals(GlassTier.Balanced, g.level)
        g.window()                          // settle
        repeat(cfg.upStableWindows * 2 - 1) { g.window() }
        assertEquals(GlassTier.Balanced, g.level)
        g.window()
        assertEquals(GlassTier.High, g.level)
    }
}
