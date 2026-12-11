package com.spike.glass.design

import com.spike.glass.design.glass.HardwareShaderPolicy
import com.spike.glass.design.glass.ShaderRenderMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * `KNOWN-BUGS.md` §24 regression guards for the coverless-NOW-playing flicker fix:
 * the Halo draw path may never render a black base rect, may never null a shared layer effect,
 * reuses its uniform holder and memoized effect, and QWEA0 `update` blocks apply/invalidate
 * only on config-key change. These are JVM source-contract + pure state tests; only the phone
 * proves the flicker is gone.
 */
class FlickerFixGuardTest {

    private fun repoRoot(): File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").exists() }
        ?: error("Could not locate repository root")

    private fun source(rel: String): String = File(repoRoot(), rel).readText()

    @Test
    fun haloBaseLayerNeverRecordsABlackRectAndFallbackNeverNullsTheSharedEffect() {
        val halo = source("app/src/main/kotlin/com/spike/glass/app/glass/HaloSurface.kt")
        assertFalse(
            halo.contains("drawRect(Color.Black)"),
            "§24: the reused base layer must carry the matte gradient, never a black rect",
        )
        assertFalse(
            halo.contains("renderEffect = null"),
            "§24: nulling the shared effect exposes the recorded base to other passes' drawLayer references",
        )
        val baseRecord = halo.substringAfter("haloBaseLayer.record").substringBefore("uniforms.widthPx")
        assertTrue(
            baseRecord.contains("brushCache.baseBrush"),
            "§24: base layer content must be the matte gradient brush",
        )
        assertTrue(
            halo.contains("if (!shaderUsed)") && halo.contains("brushCache.fullBrush"),
            "§24: matte fallback must draw its gradient directly without touching layers",
        )
    }

    @Test
    fun haloUniformsAreReusedPerSurfaceAndEffectsMemoizedPerUniformSet() {
        val halo = source("app/src/main/kotlin/com/spike/glass/app/glass/HaloSurface.kt")
        val host = source("app/src/main/kotlin/com/spike/glass/app/glass/HardwareShaderHost.kt")
        assertTrue(halo.contains("val uniforms = remember { HaloUniforms() }"), "§24: zero per-draw uniform allocation")
        assertTrue(halo.contains("val surfaceKey = remember { Any() }"))
        assertTrue(host.contains("fun copyFrom(other: HaloUniforms)"))
        assertTrue(host.contains("haloFxCache"), "§24: RenderEffect must be memoized per surface")
        assertTrue(
            host.contains("if (cached != null && entry.uniforms == uniforms)"),
            "§24: rebuild the effect only when the uniform set changes",
        )
        assertTrue(
            host.contains("fun buildHaloEffect(\n        surfaceKey: Any,"),
            "§24: effect lookup is keyed per surface",
        )
    }

    @Test
    fun qwea0UpdateBlocksApplyAndInvalidateOnlyOnConfigKeyChange() {
        val nowPlaying = source("app/src/main/kotlin/com/spike/glass/app/ui/NowPlayingScreen.kt")
        val button = source("app/src/main/kotlin/com/spike/glass/app/glass/LiquidumGlassButton.kt")
        val dock = source("app/src/main/kotlin/com/spike/glass/app/glass/FloatingGlassDock.kt")
        val host = source("app/src/main/kotlin/com/spike/glass/app/glass/Qwea0GlassHost.kt")

        assertTrue(host.contains("var appliedConfigKey: Int = Int.MIN_VALUE"))
        assertTrue(host.contains("fun configKey("))

        for ((name, src) in listOf("NowPlayingScreen" to nowPlaying, "LiquidumGlassButton" to button)) {
            assertTrue(src.contains("appliedConfigKey != cfg"), "$name: update must gate on config key")
            val gated = src.substringAfter("if (glassView.appliedConfigKey != cfg) {").substringBefore("glassView.scaleX")
            assertTrue(gated.contains("glassView.invalidate()"), "$name: invalidate belongs inside the gate")
            assertEquals(
                1,
                Regex("glassView\\.invalidate\\(\\)").findAll(src).count(),
                "$name: no trailing unconditional glass invalidate may survive",
            )
        }

        val dockMiniGated = dock.substringAfter("if (glassView.appliedConfigKey != cfg) {").substringBefore("glassView.scaleX")
        assertTrue(dockMiniGated.contains("glassView.invalidate()"))
        val dockTabGated = dock.substringAfter("if (rootGlass.appliedConfigKey != cfg) {").substringBefore("rootGlass.scaleX")
        assertTrue(dockTabGated.contains("rootGlass.invalidate()"))
        assertEquals(1, Regex("glassView\\.invalidate\\(\\)").findAll(dock).count())
        assertEquals(1, Regex("rootGlass\\.invalidate\\(\\)").findAll(dock).count())
        // The droplet's drag-driven capture invalidates stay (animation-time work, not rest churn).
        assertTrue(dock.contains("droplet.invalidate()"))
    }

    @Test
    fun flickerInstrumentationIsDebugOnly() {
        val halo = source("app/src/main/kotlin/com/spike/glass/app/glass/HaloSurface.kt")
        val main = source("app/src/main/kotlin/com/spike/glass/app/MainActivity.kt")
        assertTrue(halo.contains("if (!debuggable) return"), "counters must early-return outside debuggable builds")
        assertTrue(main.contains("HaloRenderDebug.debuggable"))
        assertTrue(main.contains("ApplicationInfo.FLAG_DEBUGGABLE"))
    }

    @Test
    fun shaderGateCanNeverFallBackAfterUnlocking() {
        // §24 S2: once mode is RUNTIME_SHADER on a hardware canvas it must stay there —
        // a recovering gate would be a per-frame black/matte alternation source.
        val policy = HardwareShaderPolicy()
        assertEquals(ShaderRenderMode.MATTE_FALLBACK, policy.evaluate(35, true).mode)
        assertEquals(ShaderRenderMode.RUNTIME_SHADER, policy.evaluate(35, true).mode)
        repeat(20) {
            assertEquals(ShaderRenderMode.RUNTIME_SHADER, policy.evaluate(35, true).mode)
        }
    }
}
