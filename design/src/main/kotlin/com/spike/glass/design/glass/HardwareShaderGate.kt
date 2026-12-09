package com.spike.glass.design.glass

enum class ShaderRenderMode {
    /** Frame 1 before HW confirmation, API < 31, or any non-hardware-accelerated canvas. */
    MATTE_FALLBACK,

    /** Hardware canvas on API 31–32 (`RenderEffect.createBlurEffect` without `RuntimeShader`). */
    BLUR_ONLY_FALLBACK,

    /** Hardware canvas on API 33+ after hardware acceleration was observed in a prior frame. */
    RUNTIME_SHADER,
}

data class GateDecision(
    val mode: ShaderRenderMode,
    val shouldRequestNextFrame: Boolean,
)

/**
 * Runtime gate policy enforcing `KNOWN-BUGS.md` §1 (`hardware-only RuntimeShader`, first frame
 * shader-free until hardware acceleration is observed). Pure Kotlin so JVM unit tests verify
 * every state transition without Android framework stubs.
 */
class HardwareShaderPolicy {
    var hardwareObserved: Boolean = false
        private set

    fun evaluate(sdkInt: Int, isHardwareAccelerated: Boolean): GateDecision {
        if (!isHardwareAccelerated || sdkInt < ANDROID_Q_BLUR_MIN_CHECK) {
            return GateDecision(
                mode = ShaderRenderMode.MATTE_FALLBACK,
                shouldRequestNextFrame = false,
            )
        }
        if (!hardwareObserved) {
            hardwareObserved = true
            return GateDecision(
                mode = ShaderRenderMode.MATTE_FALLBACK,
                shouldRequestNextFrame = sdkInt >= ANDROID_TIRAMISU,
            )
        }
        val mode = when {
            sdkInt >= ANDROID_TIRAMISU -> ShaderRenderMode.RUNTIME_SHADER
            sdkInt >= ANDROID_S_BLUR -> ShaderRenderMode.BLUR_ONLY_FALLBACK
            else -> ShaderRenderMode.MATTE_FALLBACK
        }
        return GateDecision(mode = mode, shouldRequestNextFrame = false)
    }

    fun reset() {
        hardwareObserved = false
    }

    companion object {
        private const val ANDROID_Q_BLUR_MIN_CHECK = 26
        private const val ANDROID_S_BLUR = 31
        private const val ANDROID_TIRAMISU = 33
    }
}

/**
 * Source-level guard verifying that `RuntimeShader` and `createRuntimeShaderEffect` cannot be
 * constructed or attached to a canvas outside the centralized hardware-gated host, and cannot
 * run on an unguarded/software canvas.
 */
object ShaderSourceGuard {
    data class Finding(val filePath: String, val line: Int, val message: String)

    private val rawRuntimeShaderCall = Regex("""\bRuntimeShader\s*\(""")
    private val rawShaderEffectCall = Regex("""\bcreateRuntimeShaderEffect\s*\(""")
    private val allowedHostFiles = setOf(
        "HardwareShaderHost.kt",
        "AndroidHardwareShaderGate.kt",
    )

    fun scanSources(files: Map<String, String>): List<Finding> {
        val findings = mutableListOf<Finding>()
        for ((path, content) in files) {
            val fileName = path.substringAfterLast('/')
            if (fileName == "HardwareShaderGate.kt" || fileName.endsWith("Test.kt")) continue
            val isAllowedHost = fileName in allowedHostFiles
            val lines = content.lines()
            val hasHwCheck = content.contains("isHardwareAccelerated") &&
                content.contains("HardwareShaderPolicy")

            for (i in lines.indices) {
                val stripped = stripComments(lines[i])
                if (stripped.isBlank()) continue
                if (rawRuntimeShaderCall.containsMatchIn(stripped) || rawShaderEffectCall.containsMatchIn(stripped)) {
                    if (!isAllowedHost) {
                        findings += Finding(
                            path,
                            i + 1,
                            "Direct RuntimeShader / createRuntimeShaderEffect call outside HardwareShaderHost",
                        )
                    } else if (!hasHwCheck) {
                        findings += Finding(
                            path,
                            i + 1,
                            "Shader host invokes RuntimeShader without isHardwareAccelerated + HardwareShaderPolicy guard",
                        )
                    }
                }
            }
        }
        return findings
    }

    private fun stripComments(line: String): String = line.substringBefore("//")
}
