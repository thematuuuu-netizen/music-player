package com.spike.glass.design

import com.spike.glass.design.player.BassEnergyTracker
import com.spike.glass.design.player.FiveBandEqProcessor
import com.spike.glass.design.player.HaloPhaseMotion
import com.spike.glass.design.player.PlaybackRateMath
import com.spike.glass.design.player.PlaybackTimeFormat
import com.spike.glass.design.player.PlaylistOperations
import com.spike.glass.design.player.UserPlaylist
import com.spike.glass.design.tokens.AppFontChoice
import com.spike.glass.design.tokens.EqPreset
import com.spike.glass.design.tokens.HaloConfig
import com.spike.glass.design.tokens.MotionStyleChoice
import com.spike.glass.design.tokens.RepeatMode
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackAndLibraryMathTest {

    @Test
    fun durationParsingAndFormattingRoundTrips() {
        assertEquals(204_000L, PlaybackTimeFormat.parseDurationMs("3:24"))
        assertEquals("3:24", PlaybackTimeFormat.formatDurationMs(204_000L))
        assertEquals("0:05", PlaybackTimeFormat.formatDurationMs(5_200L))
    }

    @Test
    fun pitchControlsUseBoundedEqualTemperedSemitoneSteps() {
        for (semitones in -24..24) {
            val ratio = PlaybackRateMath.ratioForSemitones(semitones)
            assertTrue(ratio in 0.25f..4f)
            assertEquals(semitones, PlaybackRateMath.semitonesFromRatio(ratio))
        }
        assertEquals(0.25f, PlaybackRateMath.ratioForSemitones(-24))
        assertEquals(0.5f, PlaybackRateMath.ratioForSemitones(-12))
        assertEquals(1f, PlaybackRateMath.ratioForSemitones(0))
        assertEquals(2f, PlaybackRateMath.ratioForSemitones(12))
        assertEquals(4f, PlaybackRateMath.ratioForSemitones(24))
        assertEquals(PlaybackRateMath.ratioForSemitones(1), PlaybackRateMath.stepPitchBySemitone(1f, 1), 1e-6f)
        assertEquals(PlaybackRateMath.ratioForSemitones(-1), PlaybackRateMath.stepPitchBySemitone(1f, -1), 1e-6f)
        assertEquals(-24, PlaybackRateMath.semitonesFromRatio(0.1f))
        assertEquals(24, PlaybackRateMath.semitonesFromRatio(8f))
        assertEquals(PlaybackRateMath.ratioForSemitones(-24), PlaybackRateMath.stepPitchBySemitone(PlaybackRateMath.ratioForSemitones(-24), -1))
        assertEquals(PlaybackRateMath.ratioForSemitones(24), PlaybackRateMath.stepPitchBySemitone(PlaybackRateMath.ratioForSemitones(24), 1))
        assertEquals(1f, PlaybackRateMath.coerceRatio(Float.NaN))
        assertEquals(0.25f, PlaybackRateMath.coercePitchRatio(0.1f))
        assertEquals(4f, PlaybackRateMath.coercePitchRatio(6f))
        assertEquals(0.25f, PlaybackRateMath.coerceSpeedRatio(0.1f))
        assertEquals(1.75f, PlaybackRateMath.coerceSpeedRatio(3f))
        assertEquals("+24 st", PlaybackRateMath.formatSemitones(4f))
        assertEquals("0 st", PlaybackRateMath.formatSemitones(1f))
    }

    @Test
    fun playbackControlsKeepSpeedAndPitchIndependentAndUseTheSharedBounds() {
        val root = generateSequence(File(".").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").exists() }
            ?: error("repo root not found")
        val controller = File(root, "app/src/main/kotlin/com/spike/glass/app/player/AudioPlaybackController.kt").readText()
        val settings = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/ChromeAndSettingsOverlays.kt").readText()
        val nowPlaying = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt").readText()
        val service = File(root, "app/src/main/kotlin/com/spike/glass/app/player/PlaybackSessionService.kt").readText()
        assertTrue(controller.contains("PlaybackParameters(speed, pitch)"))
        assertTrue(service.contains(".setEnableAudioOutputPlaybackParameters(true)"))
        assertTrue(service.contains(".setAudioProcessors(arrayOf(processor))"))
        assertTrue(controller.contains("speed = PlaybackRateMath.coerceSpeedRatio(newSpeed)"))
        assertTrue(controller.contains("pitch = PlaybackRateMath.coercePitchRatio(newPitch)"))
        assertTrue(settings.contains("PlaybackRateMath.stepPitchBySemitone(settings.playbackPitch, -1)"))
        assertTrue(settings.contains("PlaybackRateMath.stepPitchBySemitone(settings.playbackPitch, 1)"))
        assertTrue(settings.contains("fun PlaybackSpeedRulerCard("))
        assertTrue(settings.contains("SPEED_RULER_VALUE_PER_TICK = 0.01f"))
        assertTrue(settings.contains("String.format(Locale.ROOT, \"%.2fx\", value)"))
        assertTrue(nowPlaying.contains("onValueChange = onSetSpeed"))
        assertTrue(nowPlaying.contains("PlaybackSpeedRulerCard("))
        val drawer = settings.substringAfter("fun DrawerAndSettingsPanel(")
            .substringBefore("fun SettingsGroupCard(")
        val standaloneAudioSheet = nowPlaying.substringAfter("fun NowPlayingAudioSheet(")
        assertFalse(drawer.contains("PlaybackSpeedRulerCard("), "tempo is not a Drawer setting")
        assertFalse(standaloneAudioSheet.contains("PlaybackSpeedRulerCard("), "tempo is only in Now Playing Music Settings")
        assertEquals(1, Regex("PlaybackSpeedRulerCard\\(").findAll(nowPlaying).count())
        assertTrue(nowPlaying.contains("PlaybackRateMath.formatSemitones(settings.playbackPitch)"))
    }

    @Test
    fun tempoValueBubbleUsesQweaClearGlassAndItsOwnCenteredContent() {
        val root = generateSequence(File(".").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").exists() }
            ?: error("repo root not found")
        val settings = File(root, "app/src/main/kotlin/com/spike/glass/app/ui/ChromeAndSettingsOverlays.kt").readText()
        val speedCard = settings.substringAfter("fun PlaybackSpeedRulerCard(")
            .substringBefore("private const val SPEED_RULER_VALUE_PER_TICK")

        assertTrue(speedCard.contains("val bubbleSurfaceColor = Color(tokens.surfaceArgb)"))
        assertTrue(speedCard.contains("FrameLayout(ctx).apply"))
        assertTrue(speedCard.contains("val surfaceView = View(ctx).apply"))
        assertTrue(speedCard.contains("backdropSource = surfaceView"))
        assertTrue(speedCard.indexOf("val surfaceView = View(ctx)") < speedCard.indexOf("val glassView = BatterySafeLiquidGlassView(ctx)"))
        assertTrue(speedCard.contains("72.dp.roundToPx()"))
        assertTrue(speedCard.contains("32.dp.roundToPx()"))
        assertTrue(speedCard.contains("Gravity.TOP or Gravity.CENTER_HORIZONTAL"))
        assertFalse(speedCard.contains("LocalView.current"), "the modal host contains the bubble and must not be sampled")
        assertFalse(speedCard.contains("backdrop?.backdropView"), "the global page backdrop must not be sampled")
        assertTrue(speedCard.contains("Qwea0GlassConfigs.applyClearButton("))
        assertTrue(speedCard.contains("glassView.addView("))
        assertTrue(speedCard.contains("FrameLayout.LayoutParams.MATCH_PARENT"))
        assertTrue(speedCard.contains("Gravity.CENTER"))
        assertTrue(speedCard.contains("textAlignment = View.TEXT_ALIGNMENT_CENTER"))
        assertTrue(speedCard.contains("text = display"))
        assertFalse(speedCard.contains("BasicText(\n                    text = display"))
    }

    @Test
    fun haloPhaseClockEasesVelocityToRestWithoutReseedingOnTrackSelection() {
        var rate = 0f
        repeat(18) { rate = HaloPhaseMotion.approachRate(rate, 1f, 0.05, reduceMotion = false) }
        assertTrue(rate > 0.9f)

        var previous = rate
        repeat(60) {
            rate = HaloPhaseMotion.approachRate(rate, 0f, 0.05, reduceMotion = false)
            assertTrue(rate <= previous, "pause must monotonically ease phase velocity")
            previous = rate
        }
        assertEquals(0f, rate)
        assertEquals(0f, HaloPhaseMotion.phaseDelta(0.05, 0.2f, 0f))
        assertTrue(HaloPhaseMotion.phaseDelta(0.05, 0.2f, 1f) > 0f)
        assertEquals(0f, HaloPhaseMotion.approachRate(rate, 1f, 0.05, reduceMotion = true))

        val root = generateSequence(File(".").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").exists() }
            ?: error("repo root not found")
        val controller = File(root, "app/src/main/kotlin/com/spike/glass/app/player/AudioPlaybackController.kt").readText()
        val selection = controller.substringAfter("private fun selectIndexAndPlay(index: Int)")
            .substringBefore("private fun restoreQueueFromSession(")
        val stepper = File(root, "app/src/main/kotlin/com/spike/glass/app/glass/HaloSurface.kt").readText()
        assertFalse(controller.contains("haloSongSeededId"))
        assertFalse(selection.contains("haloPhase ="), "track changes must not assign a new phase seed")
        assertTrue(controller.contains("HaloPhaseMotion.approachRate("))
        assertTrue(stepper.contains("val shouldRun = active && !reduceMotion"))
    }

    @Test
    fun fiveBandEqMeasurablyBoostsBassAndTreble() {
        val sr = 22050
        val eq = FiveBandEqProcessor(sampleRateHz = sr)
        eq.enabled = true

        fun measureRms(freqHz: Double, gainsDb: List<Float>): Float {
            eq.resetState()
            eq.setGains(gainsDb)
            val n = 2048
            val buf = FloatArray(n) { i ->
                (0.25 * sin(2.0 * PI * freqHz * i / sr)).toFloat()
            }
            eq.processBlock(buf, n)
            var sumSq = 0.0
            for (i in 512 until n) {
                sumSq += buf[i] * buf[i]
            }
            return sqrt(sumSq / (n - 512)).toFloat()
        }

        val flatBass = measureRms(60.0, EqPreset.FLAT.bandsDb)
        val boostedBass = measureRms(60.0, EqPreset.BASS_BOOST.bandsDb)
        assertTrue(boostedBass > flatBass * 1.5f, "Bass boost EQ must significantly raise 60 Hz RMS")

        val flatHigh = measureRms(9000.0, EqPreset.FLAT.bandsDb)
        val warmHigh = measureRms(9000.0, EqPreset.WARM.bandsDb)
        assertTrue(warmHigh < flatHigh * 0.85f, "Warm preset EQ must attenuate high frequencies")
    }

    @Test
    fun bassEnergyTrackerIsolatesLowEndAndHonorsBrightnessCaps() {
        val sr = 22050
        val cfg = HaloConfig()
        val tracker = BassEnergyTracker(sampleRateHz = sr, config = cfg)

        // Feed pure 55 Hz bass signal
        val bassBuf = FloatArray(4096) { i -> (0.7 * sin(2.0 * PI * 55.0 * i / sr)).toFloat() }
        tracker.pushSamples(bassBuf, bassBuf.size)

        var prevBrightness = cfg.brightness
        repeat(20) {
            val next = tracker.stepAnalysisFrame(isPlaying = true, reduceMotion = false)
            val deltaPct = abs(next - prevBrightness) / cfg.brightness * 100f
            assertTrue(
                deltaPct <= cfg.maxFrameBrightnessDeltaPercent + 0.01f,
                "Per-frame brightness delta $deltaPct% exceeded ${cfg.maxFrameBrightnessDeltaPercent}%",
            )
            assertTrue(
                next <= cfg.brightness * (1f + cfg.bassBrightnessCapPercent / 100f) + 1e-4f,
                "Bass brightness $next exceeded +${cfg.bassBrightnessCapPercent}% cap",
            )
            prevBrightness = next
        }
        assertTrue(tracker.smoothedLevel > 0.35f, "55 Hz signal should register clear bass energy")

        // Contrast with 2 kHz signal (outside 20..140 Hz)
        val midTracker = BassEnergyTracker(sampleRateHz = sr, config = cfg)
        val midBuf = FloatArray(4096) { i -> (0.7 * sin(2.0 * PI * 2000.0 * i / sr)).toFloat() }
        midTracker.pushSamples(midBuf, midBuf.size)
        repeat(10) { midTracker.stepAnalysisFrame(isPlaying = true, reduceMotion = false) }
        assertTrue(
            midTracker.smoothedLevel < tracker.smoothedLevel * 0.4f,
            "2 kHz mid tone must not trigger bass energy (${midTracker.smoothedLevel} vs ${tracker.smoothedLevel})",
        )
    }

    @Test
    fun playlistOperationsAndTokenEnumsAreConsistent() {
        val initial = listOf(UserPlaylist("p1", "Focus", listOf(1, 2, 3)))
        val added = PlaylistOperations.addSong(initial, "p1", 4)
        assertEquals(listOf(1, 2, 3, 4), added.first().songIds)
        val deduped = PlaylistOperations.addSong(added, "p1", 2)
        assertEquals(listOf(1, 2, 3, 4), deduped.first().songIds)

        val moved = PlaylistOperations.moveSong(deduped, "p1", 3, 0)
        assertEquals(listOf(4, 1, 2, 3), moved.first().songIds)

        val removed = PlaylistOperations.removeSongAt(moved, "p1", 1)
        assertEquals(listOf(4, 2, 3), removed.first().songIds)

        val renamed = PlaylistOperations.rename(removed, "p1", "Night Drive")
        assertEquals("Night Drive", renamed.first().name)

        assertEquals(RepeatMode.ALL, RepeatMode.OFF.next())
        assertEquals(RepeatMode.ONE, RepeatMode.ALL.next())
        assertEquals(RepeatMode.OFF, RepeatMode.ONE.next())
        assertEquals(AppFontChoice.SERIF, AppFontChoice.fromId("serif"))
        assertEquals(MotionStyleChoice.GENTLE, MotionStyleChoice.fromId("gentle"))
    }
}
