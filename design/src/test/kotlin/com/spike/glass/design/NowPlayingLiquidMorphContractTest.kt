package com.spike.glass.design

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Source guards for the entry-only Liquid Morph and the removed phone-rejected drag presentation. */
class NowPlayingLiquidMorphContractTest {
    private fun repoRoot(): File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").exists() }
        ?: error("repo root not found")

    private fun source(path: String) = File(repoRoot(), path).readText()

    @Test
    fun entryUsesLiquidumSpringsAndLeavesBaseExitAlone() {
        val activity = source("app/src/main/kotlin/com/spike/glass/app/MainActivity.kt")
        val morph = source("app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingLiquidMorph.kt")
        assertTrue(activity.contains("spring(dampingRatio = 0.75f, stiffness = 327.61f"))
        assertTrue(activity.contains("stiffness = 784f"))
        assertTrue(activity.contains("stiffness = 324f"))
        assertTrue(activity.contains("initialVelocity = state.npMorphVerticalInitialVelocity"))
        assertTrue(activity.contains("Base-build exit remains unchanged"))
        assertTrue(morph.contains("0.25f - 1f"), "source end is one quarter")
        assertTrue(morph.contains("RoundedCornerShape"), "target platter grows from a circle")
        assertTrue(morph.contains("graphicsLayer"), "transition runs as a layer transform")
    }

    @Test
    fun morphDoesNotAddPerFrameQweaMergeOrFullPageBlurAndDragCodeIsGone() {
        val screen = source("app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt")
        val dock = source("app/src/main/kotlin/com/spike/glass/app/glass/FloatingGlassDock.kt")
        assertTrue(screen.contains("morphBlurEffects"), "cached content blur is kept local to controls")
        assertTrue(screen.contains("AndroidRenderEffect.createBlurEffect"))
        assertFalse(screen.contains("Qwea0GlassConfigs.setSecondaryShape"))
        assertFalse(dock.contains("setSecondaryShape"))
        assertFalse(File(repoRoot(), "design/src/main/kotlin/com/spike/glass/design/physics/NowPlayingDragBlur.kt").exists())
        assertFalse(File(repoRoot(), "design/src/test/kotlin/com/spike/glass/design/NowPlayingDragBlurTest.kt").exists())
    }
}
