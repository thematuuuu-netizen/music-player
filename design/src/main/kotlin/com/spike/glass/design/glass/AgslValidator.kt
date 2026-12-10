package com.spike.glass.design.glass

/**
 * Compile-time / unit-test AGSL static validator (`KNOWN-BUGS.md` §2 & `P-020`).
 * Rejects SkSL/AGSL reserved type/keyword identifiers, GLSL-only tokens, uniform arrays
 * (Mali-G615 risk), and missing `half4 main(float2 ...)` entry points.
 */
object AgslValidator {
    data class Violation(val shaderName: String, val line: Int, val reason: String)

    private val declaredReservedPattern = Regex(
        """\b(float[234]?|float2x2|float3x3|float4x4|half[234]?|int[234]?|uint[234]?|vec[234]|mat[234]|bool|void)\s+(half|float|double|int|uint|bool|void|vec[234]|mat[234]|sample|filter|input|output|texture|sampler)\b""",
    )

    private val paramReservedPattern = Regex(
        """[(,]\s*(float[234]?|half[234]?|int[234]?|bool)\s+(half|float|double|int|uint|bool|void|sample|filter|input|output)\s*[,)]""",
    )

    private val glslOnlyPattern = Regex(
        """(#version\b|\bsampler2D\b|\bgl_FragCoord\b|\btexture\s*\(|\bvec[234]\b|\bmat[234]\b|\bout\s+vec4\b)""",
    )

    private val uniformArrayPattern = Regex("""\buniform\s+\w+\s+\w+\s*\[""")
    private val mainEntryPattern = Regex("""\bhalf4\s+main\s*\(\s*float2\s+[A-Za-z_]\w*\s*\)""")

    fun validate(shaderName: String, source: String): List<Violation> {
        val violations = mutableListOf<Violation>()
        val lines = source.lines()

        var hasMain = false
        for (idx in lines.indices) {
            val raw = lines[idx]
            val code = raw.substringBefore("//")
            if (code.isBlank()) continue

            if (mainEntryPattern.containsMatchIn(code)) {
                hasMain = true
            }
            declaredReservedPattern.find(code)?.let { m ->
                violations += Violation(shaderName, idx + 1, "Reserved AGSL keyword used as identifier: '${m.value}'")
            }
            paramReservedPattern.find(code)?.let { m ->
                violations += Violation(shaderName, idx + 1, "Reserved AGSL keyword used as parameter: '${m.value}'")
            }
            glslOnlyPattern.find(code)?.let { m ->
                violations += Violation(shaderName, idx + 1, "GLSL-only construct not valid in AGSL: '${m.value}'")
            }
            uniformArrayPattern.find(code)?.let { m ->
                violations += Violation(shaderName, idx + 1, "Uniform array disallowed for Mali-G615 safety: '${m.value}'")
            }
        }
        if (!hasMain) {
            violations += Violation(shaderName, 1, "Missing valid AGSL entry point 'half4 main(float2 ...)'")
        }
        return violations
    }

    fun validateAll(shaders: Map<String, String> = AgslShaders.allShaders): List<Violation> =
        shaders.flatMap { (name, src) -> validate(name, src) }
}
