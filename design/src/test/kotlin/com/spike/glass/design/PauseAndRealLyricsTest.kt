package com.spike.glass.design

import com.spike.glass.design.player.LrcParser
import com.spike.glass.design.player.PauseColorMath
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * REDO §4 (pause gradient) + §5 (real-only lyrics) regression tests:
 * - [PauseColorMath]: ONE pause factor eases palette colours to dark monochrome (pure math).
 * - [LrcParser]: real `.lrc` parsing + deterministic lookup names (no generated lyrics anywhere).
 * - Source contracts: the fake/generated lyric pipeline is gone; the capsule lyric is compact.
 */
class PauseAndRealLyricsTest {

    private fun repoRoot(): File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").exists() }
        ?: error("repo root not found")

    // ---- §4 pause palette math (pure) ----

    @Test
    fun pauseFactorZeroIsIdentity() {
        val color = 0xFFCC6633L
        assertEquals(color, PauseColorMath.monoDarkenArgb(color, 0f))
        assertEquals(color, PauseColorMath.monoDarkenArgb(color, -0.5f))
    }

    @Test
    fun pauseFactorOneIsDarkMonochrome() {
        val color = 0xFFCC6633L
        val paused = PauseColorMath.monoDarkenArgb(color, 1f)
        val r = (paused shr 16) and 0xFF
        val g = (paused shr 8) and 0xFF
        val b = paused and 0xFF
        // Monochrome: channels equal.
        assertEquals(r, g)
        assertEquals(g, b)
        // Dark: the grey equals luma * PAUSED_BRIGHTNESS (documented chosen constant).
        val expected = (PauseColorMath.luma(color) * PauseColorMath.PAUSED_BRIGHTNESS * 255f + 0.5f).toLong()
        assertEquals(expected, r)
        // Alpha preserved.
        assertEquals(0xFF, (paused shr 24) and 0xFF)
    }

    @Test
    fun pauseFactorMonotonicAndClamped() {
        val color = 0xFF33AADDL
        assertEquals(color, PauseColorMath.monoDarkenArgb(color, Float.NaN))
        assertEquals(color, PauseColorMath.monoDarkenArgb(color, Float.POSITIVE_INFINITY))
        var prev = Int.MAX_VALUE.toLong()
        for (f in listOf(0f, 0.1f, 0.25f, 0.5f, 0.75f, 1f)) {
            val c = PauseColorMath.monoDarkenArgb(color, f)
            val sum = ((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF)
            assertTrue(sum <= prev + 1, "must not brighten as factor rises (f=$f)")
            prev = sum
        }
        // factor > 1 clamps to the paused colour; luma stays in 0..1.
        assertEquals(PauseColorMath.monoDarkenArgb(color, 1f), PauseColorMath.monoDarkenArgb(color, 3f))
        assertTrue(PauseColorMath.luma(0xFFFFFFFFL) <= 1f)
        assertTrue(PauseColorMath.luma(0xFF000000L) >= 0f)
    }

    @Test
    fun pauseAndResumePaletteMappingHasNoEndpointDiscontinuity() {
        val color = 0xFF2E79B8L
        val pauseForward = (0..100).map { step ->
            PauseColorMath.monoDarkenArgb(color, step / 100f)
        }
        assertEquals(color, pauseForward.first())
        assertEquals(PauseColorMath.monoDarkenArgb(color, 1f), pauseForward.last())
        for ((before, after) in pauseForward.zipWithNext()) {
            val largestChannelStep = listOf(16, 8, 0).maxOf { shift ->
                kotlin.math.abs(((after shr shift) and 0xFF) - ((before shr shift) and 0xFF))
            }
            assertTrue(largestChannelStep <= 4, "palette transition jumped $largestChannelStep channel levels")
        }
        assertEquals(pauseForward, (100 downTo 0).map { step ->
            PauseColorMath.monoDarkenArgb(color, step / 100f)
        }.reversed())
    }

    // ---- §5 real-lyrics parsing (pure) ----

    @Test
    fun lrcParsesTimedLinesAndSorts() {
        val lrc = """
            [ar:Real Artist]
            [ti:Real Song]
            [00:12.50]Second stamp first in file
            [00:03]Opening line
            [00:12.50][00:45.250]Two stamps one line
            Plain untimed text is ignored
        """.trimIndent()
        val lines = LrcParser.parseLrc(lrc)
        assertEquals(
            listOf(
                LrcParser.TimedLine(3_000L, "Opening line"),
                LrcParser.TimedLine(12_500L, "Second stamp first in file"),
                LrcParser.TimedLine(12_500L, "Two stamps one line"),
                LrcParser.TimedLine(45_250L, "Two stamps one line"),
            ),
            lines,
        )
    }

    @Test
    fun lrcMetadataAndEmptyTextAreNotLyrics() {
        assertTrue(LrcParser.parseLrc("").isEmpty())
        assertTrue(LrcParser.parseLrc("[ar:X]\n[ti:Y]\nno timestamps at all").isEmpty())
        assertTrue(LrcParser.parseLrc("[00:10.00]").isEmpty())
    }

    @Test
    fun candidateNamesAreDeterministic() {
        assertEquals(
            listOf("7.lrc", "Hello.lrc", "Hello - Adele.lrc"),
            LrcParser.candidateLrcNames(7, "  Hello ", " Adele "),
        )
        assertEquals(listOf("3.lrc"), LrcParser.candidateLrcNames(3, "  ", ""))
    }

    // ---- §5 source contracts ----

    @Test
    fun generatedLyricsPipelineIsGone() {
        val root = repoRoot()
        val catalog = File(root, "app/src/main/kotlin/com/spike/glass/app/data/LyricsCatalog.kt").readText()
        // The generator and its fabricated stanzas are deleted; real LRC is the only source.
        assertTrue(!catalog.contains("generatedStanzas"), "generator must stay deleted")
        assertTrue(!catalog.contains("City lines soften"), "fabricated stanzas must stay deleted")
        assertTrue(!catalog.contains("Past the skyline"), "fabricated stanzas must stay deleted")
        assertTrue(catalog.contains("LrcParser"), "catalog must use the real LRC mechanism")
    }

    @Test
    fun capsuleLyricIsCompactCurrentLineOnly() {
        val nowPlaying = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt",
        ).readText()
        val block = nowPlaying
            .substringAfter("if (activeLyricLine != null) {")
            .substringBefore("Box(modifier = Modifier.align(Alignment.TopEnd))")
        assertTrue(block.contains("maxLines = 1"), "capsule lyric must be one compact line")
        assertTrue(block.contains("fontSize = 12.sp"), "capsule lyric must be small")
    }

    @Test
    fun pauseFactorIsTheOnlyPauseChange() {
        val nowPlaying = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt",
        ).readText()
        // ONE animated factor; the ease applies only to the gradient palette colours.
        val factorDefs = Regex("animateFloatAsState\\(\\s*targetValue = if \\(isPlaying\\)").findAll(nowPlaying).count()
        assertEquals(1, factorDefs, "exactly one pause factor (npPauseFade)")
        assertTrue(nowPlaying.contains("label = \"npPauseFade\""))
        assertEquals(3, Regex("\\.pauseAdjusted\\(pauseFactor, paletteTuning\\.pausedBrightness\\)").findAll(nowPlaying).count())
        assertTrue(nowPlaying.contains("TunedLinearBrush("))
        assertTrue(nowPlaying.contains("stops = listOf(paletteTuning.topPosition, paletteTuning.middlePosition, paletteTuning.bottomPosition)"))
        // No black overlay may be introduced on pause.
        val overlayLine = nowPlaying.lineSequence().count { it.contains("Color.Black") && it.contains("background") && it.contains("pause") }
        assertEquals(0, overlayLine, "no pause overlay")
    }
}
