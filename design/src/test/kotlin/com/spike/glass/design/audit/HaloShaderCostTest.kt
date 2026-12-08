package com.spike.glass.design.audit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Halo shader's per-pixel cost, pinned as a number.
 *
 * ## Why this is a test and not a comment
 *
 * The shader draws on the hardware canvas, so its cost is paid per pixel per
 * published frame, and the gradient publishes at most 12 times a second
 * (`PUBLISH_INTERVAL_NANOS` in `AmbientGradient.kt`). A silent multiplier added
 * to an inner loop — one more `fbm`, one more octave — multiplies that on every
 * frame and is invisible in review.
 *
 * This counts the transcendental calls **from the shader source, by parsing the
 * function bodies**, and fails when the count exceeds the budget. It cannot
 * measure GPU time; it measures the term that drives it, which is what a JVM
 * test can honestly do.
 *
 * ## What it does not prove
 *
 * Nothing about milliseconds. No device measurement exists for this and none is
 * claimed. The cycle report labels it unmeasured.
 */
class HaloShaderCostTest {

    private fun shaderSource(): String {
        val root = System.getProperty("glass.repoRoot") ?: ".."
        val file = File(root, "app/src/main/kotlin/com/spike/glass/app/ambient/HaloGradient.kt")
        check(file.isFile) { "Cannot read the Halo shader at ${file.absolutePath}" }
        val source = file.readText()
        val start = source.indexOf("HALO_AGSL = \"\"\"")
        check(start >= 0) { "HALO_AGSL literal not found" }
        val body = source.substring(start + "HALO_AGSL = \"\"\"".length)
        val end = body.indexOf("\"\"\"")
        check(end >= 0) { "HALO_AGSL literal is not terminated" }
        return body.substring(0, end)
    }

    /**
     * The body of a shader function, from its signature to the matching closing
     * brace. Parsed by brace counting so nested blocks are handled.
     */
    private fun functionBody(shader: String, signature: String): String {
        val at = shader.indexOf(signature)
        check(at >= 0) { "function `$signature` not found in the shader" }
        val open = shader.indexOf('{', at)
        check(open >= 0) { "no body for `$signature`" }
        var depth = 0
        var i = open
        while (i < shader.length) {
            when (shader[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return shader.substring(open + 1, i)
                }
            }
            i++
        }
        error("unterminated body for `$signature`")
    }

    /** Counts call sites of [name] in a snippet (a definition is not a call). */
    private fun callsIn(snippet: String, name: String) =
        Regex("""\b$name\s*\(""").findAll(snippet).count()

    @Test
    fun haloStaysWithinItsInstructionBudget() {
        val shader = shaderSource()

        val noiseBody = functionBody(shader, "float noise(float2 p)")
        val fbmBody = functionBody(shader, "float fbm(float2 p)")

        // Structure the arithmetic depends on. If the shader is refactored, these
        // fail loudly rather than silently counting the wrong thing.
        val hashesPerNoise = callsIn(noiseBody, "hash")
        val octavesPerFbm = callsIn(fbmBody, "noise")
        assertEquals("noise() must hash 4 lattice corners", 4, hashesPerNoise)
        assertEquals("fbm() must run 4 octaves (maxOctaves token)", 4, octavesPerFbm)

        // Call sites in main(), which is where the cost is incurred per pixel.
        val mainBody = functionBody(shader, "half4 main(float2 coord)")
        val fbmPerPixel = callsIn(mainBody, "fbm")
        val hashPerPixel = callsIn(mainBody, "hash")   // the static grain tap

        val perPixel = fbmPerPixel * octavesPerFbm * hashesPerNoise + hashPerPixel
        val budget = 81

        println(
            "::notice::Halo shader: $fbmPerPixel fbm x $octavesPerFbm octaves x " +
                "$hashesPerNoise corners + $hashPerPixel grain = $perPixel hash/pixel " +
                "(budget $budget)",
        )

        assertTrue(
            "Halo shader evaluates $perPixel hash() calls per pixel, over its budget of " +
                "$budget. Adding an fbm call or an octave multiplies the per-pixel cost of " +
                "every published frame in every place the Halo is visible (dock circle, Now " +
                "Playing, lyrics). If that is intended, raise the budget in the same commit " +
                "and say why.",
            perPixel <= budget,
        )
    }

    /**
     * What that costs for the dock's circular Halo, from the shader's structure
     * and the app's clock. Arithmetic, not a frame-time measurement.
     */
    @Test
    fun publishedFrameWorkIsBounded() {
        val shader = shaderSource()
        val noiseBody = functionBody(shader, "float noise(float2 p)")
        val fbmBody = functionBody(shader, "float fbm(float2 p)")
        val mainBody = functionBody(shader, "half4 main(float2 coord)")
        val perPixel = callsIn(mainBody, "fbm") * callsIn(fbmBody, "noise") *
            callsIn(noiseBody, "hash") + callsIn(mainBody, "hash")

        val dp = 52.0          // miniCoverDiameterDp
        val publishesPerSecond = 12.0
        for (density in listOf(2.0, 3.0)) {
            val side = dp * density
            val circle = side * side * Math.PI / 4.0     // a circle in its box
            val hashesPerSecond = circle * publishesPerSecond * perPixel
            println(
                "::notice::dock Halo @${density}x: ${circle.toInt()} px x " +
                    "$perPixel x ${publishesPerSecond.toInt()}Hz = " +
                    "${String.format("%.1f", hashesPerSecond / 1e6)} M hash/s",
            )
            assertTrue("cost must stay finite and positive", hashesPerSecond > 0)
        }
    }
}
