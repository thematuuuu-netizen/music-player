package com.spike.glass.benchmark

import android.os.Build
import androidx.benchmark.macro.junit4.BaselineProfileRule
import org.junit.Assume
import org.junit.Rule
import org.junit.Test

class BaselineProfileGenerator {

    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun generate() {
        Assume.assumeTrue(
            "Baseline profile generation is disabled. Pass -e generateProfile true.",
            Spike.generateProfileEnabled,
        )
        Assume.assumeTrue(
            "BaselineProfileRule needs API 33+ on a non-rooted device",
            Build.VERSION.SDK_INT >= 33,
        )

        baselineProfileRule.collect(
            packageName = Spike.TARGET_PACKAGE,
            includeInStartupProfile = true,
        ) {
            for (variant in Spike.allVariants) {
                pressHome()
                launchSpike(variant, "Songs")
                awaitTag(Spike.TAG_SONGS_LIST)
                flingSongs(2)
                tabRound()
            }
            pressHome()
            launchSpike("V1", "Artists")
            awaitTag(Spike.TAG_ARTISTS_GRID)
        }
    }
}
