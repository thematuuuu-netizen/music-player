package com.spike.glass.app.ui.glass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.runtimeShaderEffect

/**
 * QWEA0 capsule material as a Compose effect pass over the **one shared
 * backdrop** (`LayerBackdrop`), which this repo already uses for the dock.
 *
 * The optic chain is QWEA0's, ported term by term from
 * `liquidglass/src/main/java/com/example/liquidglass/GlassLensRenderer.kt`
 * (`LENS_AGSL`):
 *
 *   rounded-box SDF → cylindrical thickness profile → screen-space normal →
 *   refraction along the normal → per-channel dispersion → symmetric rim lobes
 *   (`pow 4.5`) + facing-side inner glow → saturation (vibrancy curve) →
 *   tint → inner shadow → specular.
 *
 * It samples the shared capture and never records one: that is the performance
 * law in code (one capture, no per-element capture). The shader compiles once;
 * only uniforms change, and the material is a value the caller caches.
 */
@Immutable
data class CapsuleGlassSpec(
    val material: CapsuleMaterial,
    val tint: Color = Color.White,
    /** Blur applied to the backdrop before the optic pass, in dp. */
    val blur: androidx.compose.ui.unit.Dp = 24.dp,
    /** When false (weak device / API < 33) the pass degrades to a frosted fill. */
    val lensEnabled: Boolean = true,
)

/**
 * The capsule surface. [capture] is the shared page capture; both capsules pass
 * the same one.
 */
@Composable
fun Modifier.qwea0Capsule(spec: CapsuleGlassSpec, capture: LayerBackdrop): Modifier {
    val material = spec.material
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(percent = 50)
    return this.drawBackdrop(
        backdrop = capture,
        shape = { shape },
        effects = {
            if (spec.lensEnabled) {
                runtimeShaderEffect(
                    key = "qwea0Capsule",
                    shaderString = QWEA0_CAPSULE_AGSL,
                    uniformShaderName = "uCapture",
                ) {
                    setFloatUniform("uSize", size.width, size.height)
                    setFloatUniform("uBevel", material.bevelPx * density)
                    setFloatUniform("uRefract", material.refractPx * density)
                    setFloatUniform("uHalfThickness", size.height / 2f)
                    setFloatUniform("uDispersion", material.dispersion)
                    setFloatUniform("uSpec", material.spec)
                    setFloatUniform("uInnerShadow", material.innerShadow)
                    setFloatUniform("uSaturation", material.saturation)
                    setFloatUniform("uTintAlpha", material.tintAlpha)
                    setFloatUniform("uLightX", -0.7071f)
                    setFloatUniform("uLightY", -0.7071f)
                }
            }
        },
        onDrawSurface = {
            if (!spec.lensEnabled) {
                // Weak device: a real frosted fill, not a clear hole.
                drawRect(Color.White.copy(alpha = 0.14f))
            }
        },
    )
}

/**
 * Port of QWEA0's `LENS_AGSL` with the text-prototype's `innerShadow` term and
 * the panel's eight values as uniforms. `uCapture` is Backdrop's injected
 * backdrop sampler (the shared capture).
 */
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
        float2 half = uSize * 0.5;
        float radius = min(half.x, half.y);
        float2 p = coord - half;

        float d = sdRoundBox(p, half, radius);
        float cov = clamp(0.5 - d / 1.5, 0.0, 1.0);
        if (cov <= 0.004) { return half4(0.0); }

        // Screen-space outward normal from the SDF.
        float2 n = float2(
            sdRoundBox(p + float2(1.0, 0.0), half, radius) - sdRoundBox(p - float2(1.0, 0.0), half, radius),
            sdRoundBox(p + float2(0.0, 1.0), half, radius) - sdRoundBox(p - float2(0.0, 1.0), half, radius)
        );
        float nl = length(n);
        n = nl > 0.0001 ? n / nl : float2(0.0, -1.0);

        // Cylindrical thickness: depth from the outline, capped at the
        // cylinder radius so the band wraps the pill's whole edge.
        float depth = clamp(-d, 0.0, uHalfThickness);
        float t = clamp(1.0 - depth / max(uBevel, 1.0), 0.0, 1.0);
        float slope = t * t;

        // Refraction: sample along the normal, offset outward by the profile.
        float2 offset = n * (slope * uRefract);

        // Dispersion: three refraction indices.
        float2 cR = coord + offset * (1.0 - uDispersion * slope);
        float2 cG = coord + offset;
        float2 cB = coord + offset * (1.0 + uDispersion * slope);
        float3 col = float3(uCapture.eval(cR).r, uCapture.eval(cG).g, uCapture.eval(cB).b);

        // Saturation with QWEA0's vibrancy curve (highlights protected).
        float lum = dot(col, float3(0.2126, 0.7152, 0.0722));
        float satNow = max(col.r, max(col.g, col.b)) - min(col.r, min(col.g, col.b));
        float room = 1.0 - smoothstep(0.2, 0.85, satNow);
        float hl = 1.0 - smoothstep(0.75, 0.98, lum);
        float amount = 1.0 + (uSaturation - 1.0) * mix(0.3, 1.0, room * hl);
        col = clamp(mix(float3(lum), col, amount), float3(0.0), float3(1.0));

        // Tint at the panel alpha (the user's 86 % white).
        col = mix(col, float3(1.0), uTintAlpha);

        // Symmetric rim lobes: lit side and inner-wall reflection.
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

        // Inner shadow on the shadow side (text-prototype term, by name).
        float shadowW = clamp(uBevel, 4.0, 28.0);
        float shadowBand = pow(clamp(1.0 + d / shadowW, 0.0, 1.0), 1.5);
        col = col * (1.0 - 0.45 * shadowBand * max(-facing, 0.0) * uInnerShadow);

        col = clamp(col, float3(0.0), float3(1.0));
        return half4(half3(col * cov), half(cov));
    }
""".trimIndent()
