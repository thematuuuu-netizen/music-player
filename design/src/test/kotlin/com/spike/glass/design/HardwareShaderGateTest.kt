package com.spike.glass.design

import com.spike.glass.design.glass.HardwareShaderPolicy
import com.spike.glass.design.glass.ShaderRenderMode
import com.spike.glass.design.glass.ShaderSourceGuard
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HardwareShaderGateTest {

    @Test
    fun firstFrameIsShaderFreeUntilHardwareCanvasObserved() {
        val policy = HardwareShaderPolicy()

        val frame1 = policy.evaluate(sdkInt = 35, isHardwareAccelerated = true)
        assertEquals(ShaderRenderMode.MATTE_FALLBACK, frame1.mode)
        assertTrue(frame1.shouldRequestNextFrame)
        assertTrue(policy.hardwareObserved)

        val frame2 = policy.evaluate(sdkInt = 35, isHardwareAccelerated = true)
        assertEquals(ShaderRenderMode.RUNTIME_SHADER, frame2.mode)
        assertFalse(frame2.shouldRequestNextFrame)
    }

    @Test
    fun softwareCanvasNeverReceivesRuntimeShaderEvenAfterHardwareObserved() {
        val policy = HardwareShaderPolicy()
        policy.evaluate(sdkInt = 35, isHardwareAccelerated = true)
        policy.evaluate(sdkInt = 35, isHardwareAccelerated = true)

        val softwareFrame = policy.evaluate(sdkInt = 35, isHardwareAccelerated = false)
        assertEquals(ShaderRenderMode.MATTE_FALLBACK, softwareFrame.mode)
        assertFalse(softwareFrame.shouldRequestNextFrame)
    }

    @Test
    fun apiBelow33FallsBackCleanlyWithoutRuntimeShader() {
        val policy = HardwareShaderPolicy()
        assertEquals(ShaderRenderMode.MATTE_FALLBACK, policy.evaluate(32, isHardwareAccelerated = true).mode)
        assertEquals(ShaderRenderMode.BLUR_ONLY_FALLBACK, policy.evaluate(32, isHardwareAccelerated = true).mode)

        val legacyPolicy = HardwareShaderPolicy()
        assertEquals(ShaderRenderMode.MATTE_FALLBACK, legacyPolicy.evaluate(30, isHardwareAccelerated = true).mode)
        assertEquals(ShaderRenderMode.MATTE_FALLBACK, legacyPolicy.evaluate(30, isHardwareAccelerated = true).mode)
    }

    @Test
    fun guardSelfTestCatchesUnguardedShaderToSoftwareCanvasPattern() {
        val badSoftwareDrawSnippet = mapOf(
            "app/src/main/kotlin/com/spike/glass/app/BrokenGlass.kt" to """
                package com.spike.glass.app
                import android.graphics.Bitmap
                import android.graphics.Canvas
                import android.graphics.RuntimeShader
                fun renderToSoftwareBitmap() {
                    val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
                    val swCanvas = Canvas(bmp)
                    val shader = RuntimeShader("half4 main(float2 p){ return half4(1.0); }")
                    // Attaches shader directly to software-canvas draw without HardwareShaderPolicy!
                }
            """.trimIndent(),
            "app/src/main/kotlin/com/spike/glass/app/glass/HardwareShaderHost.kt" to """
                package com.spike.glass.app.glass
                import android.graphics.RenderEffect
                fun build() = RenderEffect.createRuntimeShaderEffect(TODO(), "uInput")
            """.trimIndent(),
        )

        val findings = ShaderSourceGuard.scanSources(badSoftwareDrawSnippet)
        assertEquals(2, findings.size, "Guard self-test must catch both unguarded host and direct RuntimeShader: $findings")
    }

    @Test
    fun repositorySourcesContainZeroUnguardedRuntimeShaders() {
        val dirs = listOfNotNull(
            listOf(File("app/src/main/kotlin"), File("../app/src/main/kotlin")).firstOrNull { it.isDirectory },
            listOf(File("design/src/main/kotlin"), File("src/main/kotlin")).firstOrNull { it.isDirectory },
        )
        assertTrue(dirs.isNotEmpty(), "Expected Kotlin source directories")
        val files = linkedMapOf<String, String>()
        for (dir in dirs) {
            dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
                files[f.invariantSeparatorsPath] = f.readText()
            }
        }
        val findings = ShaderSourceGuard.scanSources(files)
        assertTrue(findings.isEmpty(), "Found unguarded RuntimeShader usages: $findings")
    }
}
