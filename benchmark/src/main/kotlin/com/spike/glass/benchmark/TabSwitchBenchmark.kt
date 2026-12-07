package com.spike.glass.benchmark

import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class TabSwitchBenchmark(private val variant: String) {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun switchTabsAndBack() {
        Spike.requireApi29()
        benchmarkRule.measureRepeated(
            packageName = Spike.TARGET_PACKAGE,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = Spike.compilationMode,
            startupMode = StartupMode.WARM,
            iterations = Spike.ITERATIONS,
            setupBlock = {
                pressHome()
                launchSpike(variant, "Songs")
                awaitTag(Spike.TAG_SONGS_LIST)
                device.waitForIdle()
            },
        ) {
            repeat(Spike.TAB_ROUNDS) { tabRound() }
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun variants(): List<String> = Spike.variants
    }
}
