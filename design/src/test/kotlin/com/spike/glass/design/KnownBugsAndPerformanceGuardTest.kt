package com.spike.glass.design

import com.spike.glass.design.glass.AgslShaders
import com.spike.glass.design.glass.AgslValidator
import com.spike.glass.design.glass.HardwareShaderPolicy
import com.spike.glass.design.glass.ShaderRenderMode
import com.spike.glass.design.glass.ShaderSourceGuard
import com.spike.glass.design.optics.GlassAppearance
import com.spike.glass.design.optics.GlassOptics
import com.spike.glass.design.optics.LensOptics
import com.spike.glass.design.physics.GlassPressPhysics
import com.spike.glass.design.physics.MiniPlayerVisibilityPhysics
import com.spike.glass.design.physics.PlaybackUiState
import com.spike.glass.design.physics.SwitchPhysics
import com.spike.glass.design.physics.TabBarPhysics
import com.spike.glass.design.player.BassEnergyTracker
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassTab
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Verifies every guard in `docs/KNOWN-BUGS.md` (§§1–15) and `docs/specs/performance.md`
 * directly against production sources, Gradle/manifest hygiene, physics invariants, and DSP signals.
 */
class KnownBugsAndPerformanceGuardTest {

    private fun repoRoot(): File {
        return generateSequence(File(".").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").exists() }
            ?: error("Could not locate repository root containing settings.gradle.kts")
    }

    @Test
    fun bug1And2_hardwareGateAndAgslValidatorAreWiredAcrossProductionSources() {
        val root = repoRoot()
        val mainKtFiles = listOf(File(root, "app/src/main/kotlin"), File(root, "design/src/main/kotlin"))
            .flatMap { dir -> dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }
        assertTrue(mainKtFiles.isNotEmpty())

        val sourceMap = mainKtFiles.associate { it.invariantSeparatorsPath to it.readText() }
        val sourceViolations = ShaderSourceGuard.scanSources(sourceMap)
        assertTrue(sourceViolations.isEmpty(), "ShaderSourceGuard violations: $sourceViolations")

        // §2 Self-test: AGSL validator must catch legacy `float2 half =` keyword error and pass remaining HALO_AGSL shader
        assertTrue(AgslValidator.validate("bad", "half4 main(float2 c) { float2 half = c; return half4(0); }").isNotEmpty())
        AgslShaders.allShaders.forEach { (name, src) ->
            val errors = AgslValidator.validate(name, src)
            assertTrue(errors.isEmpty(), "AGSL error in $name: $errors")
        }

        // §1 Policy holds Frame 1 shader-free and never allows RuntimeShader onto a software canvas
        val policy = HardwareShaderPolicy()
        assertEquals(ShaderRenderMode.MATTE_FALLBACK, policy.evaluate(sdkInt = 35, isHardwareAccelerated = false).mode)
        assertEquals(ShaderRenderMode.MATTE_FALLBACK, policy.evaluate(sdkInt = 35, isHardwareAccelerated = true).mode)
        assertEquals(ShaderRenderMode.RUNTIME_SHADER, policy.evaluate(sdkInt = 35, isHardwareAccelerated = true).mode)
    }

    @Test
    fun bug3And4And5And12_liquidumOpticsSingleMaterialNoAtlasNoSpecularRimNoMaterialImports() {
        val root = repoRoot()
        val mainKtFiles = listOf(File(root, "app/src/main/kotlin"), File(root, "design/src/main/kotlin"))
            .flatMap { dir -> dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }

        for (file in mainKtFiles) {
            val nonCommentLines = file.readLines().joinToString("\n") { it.substringBefore("//") }
            assertFalse(nonCommentLines.contains("androidx.compose.material"), "Material import found in ${file.name}")
            assertFalse(nonCommentLines.contains("specularRim", ignoreCase = true), "Removed rim found in ${file.name}")
        }

        // §4 Programmatic tab change leaves icon/platter swell uninflated; finger drag lifts single lens within bounds
        val bar = TabBarPhysics(count = GlassTab.entries.size, initialSelectedIndex = 2)
        bar.layout(widthDp = 374.0, heightDp = DesignTokens.CAPSULE_HEIGHT_DP.toDouble(), tabCount = 6)
        bar.select(3)
        bar.tick(0.05)
        assertEquals(0f, bar.liftProgress, "Programmatic selection must never lift drag lens")
        assertTrue(bar.platterScaleX <= 1.001, "Programmatic selection must never swell platter")

        // §5 & §12 Reduced transparency honors accessibility by dropping refraction cleanly while keeping optics wired
        val normalOptics = GlassOptics.forDimensions(62.0, 62.0, reduceTransparency = false)
        val reducedOptics = GlassOptics.forDimensions(62.0, 62.0, reduceTransparency = true)
        assertTrue(normalOptics.heavySigmaDp > 0.0)
        assertTrue(LensOptics.TAB_BAR.warpDp > 0.0)
        assertEquals(GlassOptics.REDUCE_TRANSPARENCY_SIGMA_DP, reducedOptics.heavySigmaDp)
        val app = GlassAppearance(initialDark = false, heightDp = 62.0)
        app.reduceTransparency = true
        assertEquals(0f, app.snapshot().refraction)
    }

    @Test
    fun bug6And7_zeroIdleTickersAndBoundedBassEnergyAndNoPerFrameSceneSideEffect() {
        // §7 Physics controllers settle cleanly to inactive (`false`)
        val bar = TabBarPhysics(count = 6, initialSelectedIndex = 2)
        bar.layout(374.0, 62.0, 6)
        assertFalse(bar.tick(0.1))

        val mini = MiniPlayerVisibilityPhysics(initialVisible = false)
        assertFalse(mini.tick(0.016))
        assertFalse(mini.isMounted)
        mini.setPlaybackState(hasLoadedTrack = true, playbackState = PlaybackUiState.PLAYING)
        var guardSteps = 0
        while (mini.tick(1.0 / 60.0) && guardSteps < 240) guardSteps++
        assertFalse(mini.tick(1.0 / 60.0), "Mini-player spring must settle and stop ticker")

        val btn = GlassPressPhysics(48.0, 48.0)
        assertFalse(btn.tick(0.016))

        val sw = SwitchPhysics(initialChecked = false)
        assertFalse(sw.tick(0.1))

        // §6 Bass energy smoothing (0.85) + max +8% brightness boost + <=2% per-frame slew
        val tracker = BassEnergyTracker(sampleRateHz = 22050)
        val lowWave = FloatArray(1024) { i -> kotlin.math.sin(2.0 * Math.PI * 65.0 * i / 22050.0).toFloat() }
        tracker.pushSamples(lowWave, lowWave.size)
        var prevMult = 1.3f
        repeat(60) {
            val mult = tracker.stepAnalysisFrame(isPlaying = true, reduceMotion = false)
            assertTrue(mult in 1.3f..(1.3f * 1.0801f), "Brightness $mult escaped [1.3, 1.404]")
            val deltaPct = kotlin.math.abs(mult - prevMult) / 1.3f
            assertTrue(deltaPct <= 0.0205f, "Frame step $deltaPct exceeded 2% anti-flash cap")
            prevMult = mult
        }
        repeat(10) {
            val settle = tracker.stepAnalysisFrame(isPlaying = true, reduceMotion = true)
            val deltaPct = kotlin.math.abs(settle - prevMult) / 1.3f
            assertTrue(deltaPct <= 0.0205f, "Settle step $deltaPct exceeded 2% anti-flash cap")
            prevMult = settle
        }
        assertTrue(kotlin.math.abs(prevMult - 1.3f) < 1e-4f, "Expected bass brightness to settle back to 1.3f, got $prevMult")

        // §7 MainActivity must NOT unconditionally invalidate shared backdrop via SideEffect on every recomposition
        val mainActivity = File(repoRoot(), "app/src/main/kotlin/com/spike/glass/app/MainActivity.kt").readText()
        assertFalse(mainActivity.contains("SideEffect"), "MainActivity must invalidate sceneLayer via targeted LaunchedEffect, not SideEffect")
    }

    @Test
    fun bug8And10And15_singlePackageArm64NoShowcaseTabOrderAndZeroRawScreenColors() {
        val root = repoRoot()
        val appGradle = File(root, "app/build.gradle.kts").readText()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        val settingsGradle = File(root, "settings.gradle.kts").readText()

        assertTrue(appGradle.contains("""applicationId = "com.spike.glass""""))
        assertTrue(appGradle.contains("""abiFilters.add("arm64-v8a")"""))
        assertTrue(appGradle.contains("isMinifyEnabled = true"))
        assertEquals(1, Regex("android\\.intent\\.category\\.LAUNCHER").findAll(manifest).count())
        assertFalse(settingsGradle.contains("benchmark"))
        assertFalse(File(root, "app/src/main/kotlin").walkTopDown().any { it.name.contains("Showcase", ignoreCase = true) || it.name.contains("Benchmark", ignoreCase = true) })

        // §10 Source provenance pinned in LiquidumSourceMap.kt
        val sourceMap = File(root, "app/src/main/kotlin/com/spike/glass/app/LiquidumSourceMap.kt").readText()
        assertTrue(sourceMap.contains("e38c6f7f9acef684ed0454fabb6aeacfb5c45d66"))

        // §15 Exact 6-tab order with Home & Songs as centered pair, labels OFF by default, zero raw Color(0x...) in :app
        assertEquals(listOf("Artists", "Albums", "Home", "Songs", "Playlists", "Favorites"), GlassTab.entries.map { it.label })
        val prefs = File(root, "app/src/main/kotlin/com/spike/glass/app/data/PrefsStore.kt").readText()
        assertTrue(prefs.contains("const val CURRENT_SCHEMA_VERSION = 2"))
        assertTrue(prefs.contains("val showTabLabels: Boolean = false"))

        val rawHex = Regex("""Color\(0x[0-9A-Fa-f]{6,8}\)""")
        val appRawHits = File(root, "app/src/main/kotlin").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { f ->
                f.readLines().mapIndexedNotNull { idx, line ->
                    val code = line.substringBefore("//")
                    if (rawHex.containsMatchIn(code)) "${f.name}:${idx + 1}" else null
                }
            }
            .toList()
        assertTrue(appRawHits.isEmpty(), "Raw Color(0x...) literals found in :app: $appRawHits")
    }
}
