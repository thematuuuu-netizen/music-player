package com.spike.glass.design.palette

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The palette is automatic and deterministic; these tests pin the contract
 * that matters for the UI: no hand-picked colours, stable output for the same
 * artwork, and a fallback that is repeatable across launches.
 */
class PaletteExtractorTest {

    @Test
    fun fallback_isDeterministic_perSeed() {
        val a = AmbientPalette.fallback(42)
        val b = AmbientPalette.fallback(42)
        assertEquals(a.dominant, b.dominant)
        assertEquals(a.vibrant, b.vibrant)
        assertEquals(a.muted, b.muted)
    }

    @Test
    fun fallback_differsBetweenSongs() {
        assertNotEquals(AmbientPalette.fallback(1).dominant, AmbientPalette.fallback(2).dominant)
    }

    @Test
    fun emptyPixels_fallBackInsteadOfCrashing() {
        val p = PaletteExtractor.extract(IntArray(0))
        assertEquals(AmbientPalette.fallback(0).dominant, p.dominant)
    }

    @Test
    fun redArtwork_producesRedHonestPalette() {
        // A 16×16 artwork of pure red: dominant hue must be red (near 0° or
        // 360°), and the mean luma of pure red is Rec.709 0.2126.
        val pixels = IntArray(16 * 16) { 0xFFFF0000.toInt() }
        val p = PaletteExtractor.extract(pixels)
        val hsl = rgbToHsl(ArgbColor(p.dominant.toArgb()))
        val hueFromRed = minOf(hsl[0], 360f - hsl[0])
        assertTrue("dominant hue should be near red, was ${hsl[0]}", hueFromRed < 25f)
        assertEquals(0.2126f, p.meanLuma, 0.01f)
        assertTrue("red artwork prefers light text", !p.prefersDarkText)
    }

    @Test
    fun whiteArtwork_prefersDarkText() {
        val pixels = IntArray(64) { 0xFFFFFFFF.toInt() }
        val p = PaletteExtractor.extract(pixels)
        assertTrue(p.meanLuma > 0.9f)
        assertTrue(p.prefersDarkText)
    }

    @Test
    fun samePixels_samePalette() {
        val pixels = IntArray(32 * 32) { i ->
            val hue = (i % 32) * 8
            hsl(hue.toFloat(), 0.6f, 0.5f).argb
        }
        assertEquals(PaletteExtractor.extract(pixels), PaletteExtractor.extract(pixels))
    }

    @Test
    fun luma_matchesRec709ForGrey() {
        assertEquals(0.5f, lumaOf(0xFF808080.toInt()), 0.01f)
    }
}
