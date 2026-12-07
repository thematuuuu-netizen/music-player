package com.spike.glass.benchmark

import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class ArtistsFirstFrameBenchmark(private val variant: String) {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun coldStartOnArtists() {
        Spike.requireApi29()
        benchmarkRule.measureRepeated(
            packageName = Spike.TARGET_PACKAGE,
            metrics = listOf(StartupTimingMetric(), FrameTimingMetric()),
            compilationMode = Spike.compilationMode,
            startupMode = StartupMode.COLD,
            iterations = Spike.COLD_ITERATIONS,
            setupBlock = {
                pressHome()
            },
        ) {
            launchSpike(variant, "Artists")
            awaitTag(Spike.TAG_ARTISTS_GRID)
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun variants(): List<String> = Spike.variants
    }
}
