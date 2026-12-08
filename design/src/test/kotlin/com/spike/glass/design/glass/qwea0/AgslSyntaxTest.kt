package com.spike.glass.design.glass.qwea0

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * P-020 guard: an AGSL program must not use an SkSL **type keyword** as an
 * identifier.
 *
 * This is the Phase-2 launch crash. `QWEA0_CAPSULE_AGSL` declared
 * `float2 half = uSize * 0.5;`. `half` is the 16-bit type in SkSL/AGSL (as in
 * `half4`), so SkSL rejects it as a variable name. `RuntimeShader(...)` compiles
 * in its constructor and throws, and Kyant Backdrop constructs it eagerly inside
 * `runtimeShaderEffect` while the backdrop node draws — i.e. while drawing the
 * first frame, before anything reaches the screen. The process died with no
 * visible frame.
 *
 * Why a unit test can catch this: the AGSL lives in this module as a plain
 * Kotlin `String`, so it can be lexed here. No GPU needed. This is a *lexical*
 * check, not a compiler — see the "does not prove" note below.
 *
 * What it does NOT prove: that the shader compiles. Only a device compiles AGSL.
 * It proves the specific, cheap-to-detect class of error that shipped, so the
 * same mistake cannot reach the phone again.
 */
class AgslSyntaxTest {

    /**
     * Type keywords that SkSL/AGSL reserves. Using any of these as a variable,
     * parameter, field or function name is a compile error. `half` is the one
     * that shipped; the rest are here so the next occurrence is caught too.
     *
     * Deliberately excludes type names used with a numeric suffix (`half4`,
     * `float3`, …) — those are legal when used *as types*, which is the normal
     * case, and the scanner below only looks at bare tokens.
     */
    private val reservedTypeNames = listOf(
        "half", "float", "double", "int", "uint", "bool", "void",
        "short", "long", "uchar", "ushort", "sint", "skeyword",
        "vec2", "vec3", "vec4", "ivec2", "ivec3", "ivec4",
        "bvec2", "bvec3", "bvec4", "mat2", "mat3", "mat4",
    )

    /** Strips `//` line comments and `/* */` blocks so prose is not scanned. */
    private fun stripComments(source: String): String {
        val noBlock = Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL).replace(source, " ")
        return noBlock.lineSequence()
            .joinToString("\n") { it.substringBefore("//") }
    }

    /**
     * Finds a reserved type name used as a **declared name**.
     *
     * The legal use of these words is as a type: `half4 x`, `float2(1.0)`.
     * The illegal use is as the name being declared: `float2 half = ...` or a
     * parameter called `float`. So the scanner only looks at the token that
     * directly follows a type token in a declaration or parameter position —
     * which is exactly the shape of the bug that shipped.
     */
    private fun violations(source: String): List<String> {
        val cleaned = stripComments(source)
        val found = mutableListOf<String>()
        // A type token (any, including suffixed ones) immediately followed by a
        // reserved bare word that is itself followed by `=`, `;`, `,` or `)`.
        val decl = Regex(
            """(?:^|[^A-Za-z0-9_])([A-Za-z_][A-Za-z0-9_]*)\s+(%s)\s*(?=[=;,)\[])"""
                .format(reservedTypeNames.joinToString("|")),
        )
        decl.findAll(cleaned).forEach { m ->
            val line = cleaned.take(m.range.first).count { it == '\n' } + 1
            found += "line $line: `${m.groupValues[2]}` declared as a name"
        }
        return found
    }

    @Test
    fun qwea0CapsuleShaderUsesNoReservedTypeName() {
        val bad = violations(QWEA0_CAPSULE_AGSL)
        assertEquals(
            "QWEA0_CAPSULE_AGSL names an SkSL type keyword. " +
                "RuntimeShader then throws on construction, during the first " +
                "drawn frame — the Phase-2 launch crash (P-020).",
            emptyList<String>(),
            bad,
        )
    }

    /**
     * The Halo shader lives in `:app`, so it cannot be imported here. `:app`'s
     * unit tests now run in CI (a task edge in `design/build.gradle.kts`), and
     * this test reads the shader **source file** and scans its string literal
     * with the identical scanner.
     *
     * It fails rather than skipping when the file cannot be found: a guard that
     * silently does nothing is worse than no guard.
     */
    @Test
    fun haloShaderUsesNoReservedTypeName() {
        val root = System.getProperty("glass.repoRoot") ?: ".."
        val file = File(root, "app/src/main/kotlin/com/spike/glass/app/ambient/HaloGradient.kt")
        if (!file.isFile) {
            fail("Cannot read the Halo shader at ${file.absolutePath}; refusing to pass blind.")
        }
        val source = file.readText()
        val start = source.indexOf("HALO_AGSL = \"\"\"")
        assertTrue("HALO_AGSL string literal not found in ${file.name}", start >= 0)
        val body = source.substring(start + "HALO_AGSL = \"\"\"".length)
        val end = body.indexOf("\"\"\"")
        assertTrue("HALO_AGSL literal is not terminated", end >= 0)
        val shader = body.substring(0, end)
        val bad = violations(shader)
        assertEquals(
            "HALO_AGSL names an SkSL type keyword. RuntimeShader then throws on " +
                "construction during the first drawn frame (P-020 class). Offenders: $bad",
            emptyList<String>(),
            bad,
        )
    }

    /** Sanity: the scanner must actually detect the shipped mistake. */
    @Test
    fun scannerDetectsTheShippedDefect() {
        val bad = """
            half4 main(float2 coord) {
                float2 half = uSize * 0.5;
                return half4(1.0);
            }
        """
        val found = violations(bad)
        assertTrue("scanner must flag a variable named `half`, got $found", found.isNotEmpty())
    }

    /** Sanity: legal type uses must not be flagged. */
    @Test
    fun scannerAcceptsLegalHalfTypes() {
        val good = """
            half4 main(float2 coord) {
                float2 p = coord * 0.5;
                return half4(half3(p, 1.0), 1.0);
            }
        """
        assertEquals(emptyList<String>(), violations(good))
    }

    /** A comment that mentions the word must not trip the scanner. */
    @Test
    fun scannerIgnoresComments() {
        val ok = """
            // do not name a variable half here
            float2 size = uSize * 0.5;
        """
        assertEquals(emptyList<String>(), violations(ok))
    }

    /** The shader must still contain the renamed variable (fix applied). */
    @Test
    fun capsuleShaderUsesTheRenamedVariable() {
        assertTrue(
            "expected the renamed `halfSize` in QWEA0_CAPSULE_AGSL",
            QWEA0_CAPSULE_AGSL.contains("halfSize"),
        )
    }
}
