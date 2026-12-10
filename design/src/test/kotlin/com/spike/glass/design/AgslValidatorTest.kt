package com.spike.glass.design

import com.spike.glass.design.glass.AgslShaders
import com.spike.glass.design.glass.AgslValidator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AgslValidatorTest {
    @Test
    fun allProductionShadersPassValidation() {
        val violations = AgslValidator.validateAll()
        assertTrue(violations.isEmpty(), "Unexpected AGSL violations: $violations")
        assertEquals(1, AgslShaders.allShaders.size)
        assertTrue(AgslShaders.allShaders.containsKey("HALO_AGSL"))
    }

    @Test
    fun selfTestRejectsReservedAgslIdentifier() {
        val badShader = """
            uniform shader uFrosted;
            half4 main(float2 fragCoord) {
                float2 half = fragCoord * 0.5;
                return uFrosted.eval(half);
            }
        """.trimIndent()
        val violations = AgslValidator.validate("BAD_TEST", badShader)
        assertTrue(
            violations.any { it.reason.contains("half", ignoreCase = true) },
            "Validator failed to catch reserved AGSL identifier 'half': $violations",
        )
    }

    @Test
    fun selfTestRejectsGlslSamplerAndUniformArrays() {
        val badGlsl = """
            uniform sampler2D uCapture;
            uniform vec4 uTints[15];
            void main() {
                vec2 uv = gl_FragCoord.xy;
            }
        """.trimIndent()
        val violations = AgslValidator.validate("BAD_GLSL", badGlsl)
        assertTrue(violations.size >= 3, "Expected multiple GLSL/array violations, got: $violations")
    }
}
