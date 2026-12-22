package com.spike.glass.design

import com.spike.glass.design.player.PaletteColorMath
import com.spike.glass.design.tokens.CoverlessGradient
import com.spike.glass.design.tokens.HaloConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * User rule (2026-12-23): switching between coverless songs must NOT change the
 * gradient at all. The orange coverless gradient is ONE immutable spec; the palette
 * computation never runs for a coverless song. Real-cover behaviour is unchanged.
 */
class CoverlessGradientTest {

    /** Mirrors the app-side canonical-key inputs (CoverLoader.artworkKey). */
    private data class FakeSong(
        val id: Int,
        val title: String,
        val artist: String,
        val uri: String?,
        val hasArt: Boolean,
        val knownMissing: Boolean = false,
        val coverIdentity: String? = null,
    ) {
        fun artworkKey(): String = CoverlessGradient.canonicalKey(
            if (!hasArt || knownMissing) null else coverIdentity,
        )
    }

    private val coverlessSongs = listOf(
        FakeSong(1, "Alpha", "Artist One", null, hasArt = false),
        FakeSong(2, "Beta", "Artist Two", "content://media/2", hasArt = true, knownMissing = true),
        FakeSong(987654, "Gamma", "Artist Three", "content://media/987654", hasArt = false),
        FakeSong(42, "Delta", "Artist Four", null, hasArt = true, knownMissing = true),
        FakeSong(777, "Epsilon", "Artist Five", "file:///placeholder.jpg", hasArt = false),
    )

    @Test
    fun fiveDistinctCoverlessSongsShareOneSpecAndNeverComputePalette() {
        var paletteCalls = 0
        val specs = coverlessSongs.map { song ->
            val key = song.artworkKey()
            assertEquals(CoverlessGradient.COVERLESS_KEY, key, "song ${song.id} must canonicalize to coverless")
            CoverlessGradient.coverlessOrCompute(key) {
                paletteCalls++
                error("palette must never compute for coverless")
            }
        }
        assertEquals(0, paletteCalls)
        val first = specs.first() as CoverlessGradient.Spec
        specs.forEach { assertSame(first, it as Any) }
        assertTrue(specs.all { it == first })
        coverlessSongs.forEach { song ->
            assertEquals(first, CoverlessGradient.specFor(song.artworkKey()))
        }
    }

    @Test
    fun coverlessCoverCoverlessReturnsTheExactSameSpec() {
        val a = CoverlessGradient.specFor(coverlessSongs[0].artworkKey())
        var paletteCalls = 0
        val coverKey = CoverlessGradient.canonicalKey("asset:3")
        val coverResult = CoverlessGradient.coverlessOrCompute(coverKey) {
            paletteCalls++
            "palette-for-asset:3"
        }
        val b = CoverlessGradient.specFor(coverlessSongs[3].artworkKey())
        assertEquals(1, paletteCalls)
        assertEquals("palette-for-asset:3", coverResult)
        assertEquals(a, b)
        assertSame(CoverlessGradient.spec, a)
        assertSame(CoverlessGradient.spec, b)
    }

    @Test
    fun realCoverKeysStayDistinctAndComputePerIdentity() {
        var calls = 0
        val results = listOf("asset:0", "asset:1", "uri:a|b").map { identity ->
            CoverlessGradient.coverlessOrCompute(CoverlessGradient.canonicalKey(identity)) {
                calls++
                identity
            }
        }
        assertEquals(3, calls)
        assertEquals(listOf("asset:0", "asset:1", "uri:a|b"), results)
        assertNull(CoverlessGradient.specFor("asset:0"))
        assertTrue(!CoverlessGradient.isCoverless("asset:0"))
    }

    @Test
    fun artworkKeyTreatsLocalFileWithoutEmbeddedArtAsCoverless() {
        // The exact pure classifier CoverLoader.artworkKey delegates to (app side):
        // URI existence alone is NOT artwork.
        // Local file, uri present, no embedded art (terminally missing) -> coverless.
        assertEquals(
            CoverlessGradient.COVERLESS_KEY,
            CoverlessGradient.artworkKey(hasArt = true, knownMissing = true, coverIdentity = "uri:file:///song.mp3|"),
        )
        // No art at all -> coverless regardless of missing state.
        assertEquals(
            CoverlessGradient.COVERLESS_KEY,
            CoverlessGradient.artworkKey(hasArt = false, knownMissing = false, coverIdentity = null),
        )
        // Real covered sources keep their identity byte-for-byte.
        assertEquals(
            "uri:file:///song.mp3|",
            CoverlessGradient.artworkKey(hasArt = true, knownMissing = false, coverIdentity = "uri:file:///song.mp3|"),
        )
        assertEquals(
            "asset:3",
            CoverlessGradient.artworkKey(hasArt = true, knownMissing = false, coverIdentity = "asset:3"),
        )
        // History independence: local-coverless A and B MUST land on the same fixed spec
        // even with a covered song between them (the pre-fix latch kept X's families).
        val a = CoverlessGradient.specFor(
            CoverlessGradient.artworkKey(true, true, "uri:a.mp3|"),
        )
        val x = CoverlessGradient.specFor(CoverlessGradient.artworkKey(true, false, "asset:5"))
        val b = CoverlessGradient.specFor(
            CoverlessGradient.artworkKey(true, true, "uri:b.mp3|"),
        )
        assertNull(x)
        assertEquals(a, b)
        assertSame(CoverlessGradient.spec, a)
        assertSame(CoverlessGradient.spec, b)
    }

    @Test
    fun miniHaloInputsAreFixedForCoverlessAndPassthroughForCovered() {
        // Real input path: MainActivity feeds MiniPlayerDisplayState through
        // CoverlessGradient.miniBrightness/miniBassLift (coverless = miniCoverBitmap == null,
        // the exact condition the dock composes the halo under). Phase is NOT gated here:
        // it stays the continuous clock (motion), excluded from identity by design.
        val liveBrightness = listOf(1.30f, 1.38f, 1.27f, 1.40f, 1.31f)
        val liveBass = listOf(0.00f, 0.62f, 0.18f, 0.91f, 0.05f)
        val coverlessInputs = liveBrightness.indices.map { i ->
            CoverlessGradient.miniBrightness(coverless = true, liveBrightness[i]) to
                CoverlessGradient.miniBassLift(coverless = true, liveBass[i])
        }
        // 5 distinct coverless songs (varying live bass) -> identical inputs.
        assertTrue(coverlessInputs.all { it == (1.3f to 0f) })
        assertEquals(CoverlessGradient.NP_BRIGHTNESS_BASE, coverlessInputs.first().first)
        // Covered songs: live values pass through byte-for-byte.
        val coveredInputs = liveBrightness.indices.map { i ->
            CoverlessGradient.miniBrightness(coverless = false, liveBrightness[i]) to
                CoverlessGradient.miniBassLift(coverless = false, liveBass[i])
        }
        assertEquals(liveBrightness.zip(liveBass), coveredInputs)
    }

    @Test
    fun specValuesAreTheExactCurrentOrangeValues() {
        val halo = HaloConfig()
        val spec = CoverlessGradient.spec
        assertEquals(halo.color0Argb, spec.color0Argb)
        assertEquals(halo.color1Argb, spec.color1Argb)
        assertEquals(halo.color2Argb, spec.color2Argb)
        assertEquals(0xFFFF5005L, spec.color0Argb)
        assertEquals(0xFFDBBA95L, spec.color1Argb)
        assertEquals(0xFFD0BCE1L, spec.color2Argb)
        assertEquals(spec.color1Argb, spec.bgDominantArgb)
        assertEquals(
            listOf(
                PaletteColorMath.CapsuleHueFamily(0xFFFF5005L, 0.45f),
                PaletteColorMath.CapsuleHueFamily(0xFFDBBA95L, 0.30f),
                PaletteColorMath.CapsuleHueFamily(0xFFD0BCE1L, 0.25f),
            ),
            spec.families,
        )
        assertEquals(0f, spec.fixedPhase)
        assertEquals(halo.brightness, spec.npBrightnessBase)
        // Thumb pair: previous seeded base hue 47 (+42), sat/light pairs — now fixed.
        assertEquals(47f, spec.thumbHueA)
        assertEquals(89f, spec.thumbHueB)
        assertEquals(0.42f, spec.thumbSatA)
        assertEquals(0.36f, spec.thumbLightA)
        assertEquals(0.50f, spec.thumbSatB)
        assertEquals(0.24f, spec.thumbLightB)
    }
}
