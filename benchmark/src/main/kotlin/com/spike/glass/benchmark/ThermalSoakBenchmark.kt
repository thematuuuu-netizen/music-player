package com.spike.glass.benchmark

import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.Direction
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class ThermalSoakBenchmark(private val variant: String) {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun soakFlingSongsTenMinutes() {
        Spike.requireApi29()
        Assume.assumeTrue("Soak is disabled. Pass -e soak true to run it.", Spike.soakEnabled)

        val startTemp = Spike.batteryTempTenthsC()
        val readings = mutableListOf<Int?>()

        benchmarkRule.measureRepeated(
            packageName = Spike.TARGET_PACKAGE,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.Full(),
            startupMode = StartupMode.WARM,
            iterations = Spike.SOAK_ITERATIONS,
            setupBlock = {
                pressHome()
                launchSpike(variant, "Songs")
                awaitTag(Spike.TAG_SONGS_LIST)
                device.waitForIdle()
            },
        ) {
            val deadline = SystemClock.elapsedRealtime() + Spike.SOAK_ITERATION_MS
            while (SystemClock.elapsedRealtime() < deadline) {
                repeat(3) { flingSongsOnce(Direction.DOWN) }
                repeat(3) { flingSongsOnce(Direction.UP) }
            }
            readings.add(Spike.batteryTempTenthsC())
        }

        val summary = "variant=$variant tier=${Spike.forcedTier ?: "auto"} " +
            "startC=${Spike.formatTenths(startTemp)} " +
            "endC=${Spike.formatTenths(readings.lastOrNull())} " +
            "perIterationC=${readings.joinToString(",") { Spike.formatTenths(it) }}"
        Log.i("GlassSpikeSoak", summary)
        InstrumentationRegistry.getInstrumentation().sendStatus(
            0,
            Bundle().apply { putString("glass_soak_$variant", summary) },
        )
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun variants(): List<String> = Spike.variants
    }
}
