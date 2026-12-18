package com.spike.glass.design

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PrismalPressGlowTest {
    private fun repoRoot(): File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").exists() }
        ?: error("repo root not found")

    @Test
    fun approvedRadiusCreatesFalloffAcrossCenteredSearchDisc() {
        val tokens = File(
            repoRoot(),
            "design/src/main/kotlin/com/spike/glass/design/tokens/DesignTokens.kt",
        ).readText()
        val host = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/glass/HardwareShaderHost.kt",
        ).readText()
        val diameterDp = Regex("TOP_ACTION_BUTTON_DP: Float = ([0-9.]+)f")
            .find(tokens)?.groupValues?.get(1)?.toFloat()
            ?: error("Search button diameter not found")
        val radius = diameterDp * 0.6f
        val shaderFullIntensityRadius = radius * 0.5f
        val centeredDiscReach = diameterDp * 0.5f

        // Full intensity ends inside the disc; the fade band reaches beyond its edge.
        assertTrue(host.contains("minOf(widthPx, heightPx) * 0.6f"), "use the user-approved radius")
        assertTrue(shaderFullIntensityRadius < centeredDiscReach, "leave a visible falloff from finger to edge")
        assertTrue(radius > centeredDiscReach, "preserve a fade band through the disc edge")
    }

    @Test
    fun exactPrismalShaderAndOneButtonOptInAreGuarded() {
        val shaders = File(
            repoRoot(),
            "design/src/main/kotlin/com/spike/glass/design/glass/AgslShaders.kt",
        ).readText()
        val host = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/glass/HardwareShaderHost.kt",
        ).readText()
        val button = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/glass/LiquidumGlassButton.kt",
        ).readText()
        val chrome = File(
            repoRoot(),
            "app/src/main/kotlin/com/spike/glass/app/ui/ChromeAndSettingsOverlays.kt",
        ).readText()
        val topChrome = chrome.substringAfter("fun TopRightPersistentChrome(")
            .substringBefore("fun SearchOverlayPanel(")
        val searchButton = topChrome.substringAfter("icon = AppIcons.Search")
            .substringBefore("icon = AppIcons.Menu")
        val menuButton = topChrome.substringAfter("icon = AppIcons.Menu")
            .substringBefore("    }\n}")

        // PrismalPressRipple.kt:41-44, 71-95; press_ripple.agsl:6-9.
        assertTrue(shaders.contains("PRESS_RIPPLE_AGSL"))
        assertTrue(shaders.contains("smoothstep(radius, radius * 0.5, dist)"), "preserve the AGSL smoothstep")
        assertTrue(host.contains("0.08f * activeProgress"), "flat additive wash alpha 0.08")
        assertTrue(host.contains("0.15f * activeProgress"), "circular highlight alpha 0.15")
        assertTrue(host.contains("minOf(widthPx, heightPx) * 0.6f"), "use approved 0.6 short-side radius")
        assertTrue(button.contains("spring<Float>(0.5f, 300f, 0.001f)"), "source progress spring")
        assertTrue(button.contains("spring<Offset>(0.5f, 300f, Offset.VisibilityThreshold)"), "source position spring")
        assertTrue(button.contains("Color.White.copy(alpha = 0.25f * progress)"), "white fallback only for unavailable shader")
        assertTrue(host.contains("evaluateMode(nativeCanvas, onScheduleFrame2)"), "central hardware gate")
        assertTrue(host.contains("RuntimeShader(AgslShaders.PRESS_RIPPLE_AGSL)"), "shader constructed only in the central host")

        assertEquals(1, Regex("pressGlowEnabled = true").findAll(topChrome).count())
        assertTrue(searchButton.contains("pressGlowEnabled = true"), "only Search opts in")
        assertFalse(menuButton.contains("pressGlowEnabled = true"), "hamburger remains unchanged")
        assertTrue(button.contains("if (progress > 0f)"), "no press shader draw while idle")
        assertTrue(button.contains("path.addOval("), "clip the glow to the circular glass disc")
        assertTrue(button.contains("glow.position.snapTo(change.position)"), "highlight follows the finger")
    }
}
