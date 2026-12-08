package com.spike.glass.design.glass.qwea0

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.runtimeShaderEffect

/**
 * QWEA0 capsule material, exposed as a plain [Modifier] so no backdrop type
 * leaves this module (the :design contract: no third-party type in the public
 * surface).
 *
 * It samples the **one shared capture** the caller passes; it never records
 * one. The optic chain is QWEA0's, ported term by term from
 * `liquidglass/src/main/java/com/example/liquidglass/GlassLensRenderer.kt`
 * (`LENS_AGSL`): rounded-box SDF → cylindrical thickness → screen-space normal
 * → refraction → per-channel dispersion → symmetric rim lobes (`pow 4.5`) +
 * facing-side glow → saturation vibrancy → tint → inner shadow → specular.
 *
 * The shader compiles once; only uniforms change. When [CapsuleGlassSpec.lens]
 * is false the same pass draws a frosted fill instead (weak device / API < 33) —
 * the geometry never changes, so the selection can never lose its material.
 */
@Immutable
data class CapsuleGlassSpec(
    val material: CapsuleMaterial,
    val tint: Color = Color.White,
    val blur: Dp = 24.dp,
    val lens: Boolean = true,
)

fun Modifier.qwea0Capsule(spec: CapsuleGlassSpec, capture: LayerBackdrop): Modifier {
    val m = spec.material
    return drawBackdrop(
        backdrop = capture,
        shape = { RoundedCornerShape(percent = 50) },
        effects = {
            // The `qwea0.blur` token, in px. QWEA0 blurs the backdrop before
            // the lens runs, so refraction bends already-frosted content; with
            // no blur the capsule is a clear window and text stays readable
            // through it (P-003).
            blur(radius = m.blurPx * density)
            if (spec.lens) {
                runtimeShaderEffect(
                    key = "qwea0Capsule",
                    shaderString = QWEA0_CAPSULE_AGSL,
                    uniformShaderName = "uCapture",
                ) {
                    setFloatUniform("uSize", size.width, size.height)
                    setFloatUniform("uBevel", m.bevelPx * density)
                    setFloatUniform("uRefract", m.refractPx * density)
                    setFloatUniform("uHalfThickness", size.height / 2f)
                    setFloatUniform("uDispersion", m.dispersion)
                    setFloatUniform("uSpec", m.spec)
                    setFloatUniform("uInnerShadow", m.innerShadow)
                    setFloatUniform("uSaturation", m.saturation)
                    setFloatUniform("uTintAlpha", m.tintAlpha)
                    setFloatUniform("uLightX", -0.7071f)
                    setFloatUniform("uLightY", -0.7071f)
                }
            }
        },
        onDrawSurface = {
            if (!spec.lens) drawRect(spec.tint.copy(alpha = m.tintAlpha))
        },
    )
}

/**
 * Fallback for callers with no capture (Flat/Frosted backends).
 *
 * Same tint alpha as the real material ([Qwea0Values.TINT_ALPHA] =
 * `tintAlphaPercent` / 100), so a device that cannot run the shader still gets
 * the token's opacity rather than an unrelated magic number.
 */
fun frostedCapsuleFill(tint: Color = Color.White): Modifier =
    Modifier.background(
        tint.copy(alpha = Qwea0Values.atCapsule(Qwea0Values.REFERENCE_SHORT_SIDE_DP * 3f).tintAlpha),
        RoundedCornerShape(percent = 50),
    )

internal val QWEA0_CAPSULE_AGSL = """
    uniform shader uCapture;
    uniform float2 uSize;
    uniform float  uBevel;
    uniform float  uRefract;
    uniform float  uHalfThickness;
    uniform float  uDispersion;
    uniform float  uSpec;
    uniform float  uInnerShadow;
    uniform float  uSaturation;
    uniform float  uTintAlpha;
    uniform float  uLightX;
    uniform float  uLightY;

    float sdRoundBox(float2 p, float2 b, float r) {
        float2 q = abs(p) - b + r;
        return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
    }

    half4 main(float2 coord) {
        // Not named h-a-l-f: that is an SkSL type keyword, and using it as a
        // name makes the program fail to compile. See P-020.
        float2 halfSize = uSize * 0.5;
        float radius = min(halfSize.x, halfSize.y);
        float2 p = coord - halfSize;

        float d = sdRoundBox(p, halfSize, radius);
        float cov = clamp(0.5 - d / 1.5, 0.0, 1.0);
        if (cov <= 0.004) { return half4(0.0); }

        float2 n = float2(
            sdRoundBox(p + float2(1.0, 0.0), halfSize, radius) - sdRoundBox(p - float2(1.0, 0.0), halfSize, radius),
            sdRoundBox(p + float2(0.0, 1.0), halfSize, radius) - sdRoundBox(p - float2(0.0, 1.0), halfSize, radius)
        );
        float nl = length(n);
        n = nl > 0.0001 ? n / nl : float2(0.0, -1.0);

        float depth = clamp(-d, 0.0, uHalfThickness);
        float t = clamp(1.0 - depth / max(uBevel, 1.0), 0.0, 1.0);
        float slope = t * t;

        float2 offset = n * (slope * uRefract);

        float2 cR = coord + offset * (1.0 - uDispersion * slope);
        float2 cG = coord + offset;
        float2 cB = coord + offset * (1.0 + uDispersion * slope);
        float3 col = float3(uCapture.eval(cR).r, uCapture.eval(cG).g, uCapture.eval(cB).b);

        float lum = dot(col, float3(0.2126, 0.7152, 0.0722));
        float satNow = max(col.r, max(col.g, col.b)) - min(col.r, min(col.g, col.b));
        float room = 1.0 - smoothstep(0.2, 0.85, satNow);
        float hl = 1.0 - smoothstep(0.75, 0.98, lum);
        float amount = 1.0 + (uSaturation - 1.0) * mix(0.3, 1.0, room * hl);
        col = clamp(mix(float3(lum), col, amount), float3(0.0), float3(1.0));

        col = mix(col, float3(1.0), uTintAlpha);

        float2 lightDir = normalize(float2(uLightX, uLightY));
        float facing = dot(n, -lightDir);
        float lobeF = pow(max(facing, 0.0), 4.5);
        float lobeB = pow(max(-facing, 0.0), 4.5);
        float bandW = clamp(uBevel * 0.3, 2.0, 9.0);
        float hair = clamp(1.0 - abs(d + 1.0) / 1.5, 0.0, 1.0);
        float glow = clamp((-d - 1.0) / 2.0, 0.0, 1.0)
                   * pow(clamp(1.0 - (-d - 3.0) / bandW, 0.0, 1.0), 1.5);
        float spec = (hair * 0.70 * (lobeF + lobeB) + glow * 0.10 * lobeF) * uSpec;
        col += float3(spec);

        float shadowW = clamp(uBevel, 4.0, 28.0);
        float shadowBand = pow(clamp(1.0 + d / shadowW, 0.0, 1.0), 1.5);
        col = col * (1.0 - 0.45 * shadowBand * max(-facing, 0.0) * uInnerShadow);

        col = clamp(col, float3(0.0), float3(1.0));
        return half4(half3(col * cov), half(cov));
    }
""".trimIndent()
