package com.spike.glass.app.ui.glass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.nativePaint
import androidx.compose.ui.platform.LocalDensity

/**
 * QWEA0 capsule material as a **Compose draw pass**, not a View.
 *
 * QWEA0's own optic chain, ported term by term from
 * `liquidglass/src/main/java/com/example/liquidglass/GlassLensRenderer.kt`
 * (`LENS_AGSL`):
 *
 *   rounded-box SDF → cylindrical thickness profile → screen-space normal →
 *   refraction along the normal → per-channel dispersion → symmetric rim
 *   lobes (`pow 4.5`) + facing-side inner glow → saturation (vibrancy curve)
 *   → tint → inner shadow → specular.
 *
 * What it does *not* do: record a backdrop, or blur one. The caller supplies
 * the **one shared capture** of the page; this pass samples it. That is the
 * performance law (one capture, no per-element capture) and the reason this is
 * a draw pass rather than QWEA0's RenderEffect pipeline.
 *
 * The shader is compiled lazily, once per process per material state; only
 * uniforms change per frame, and the material only changes when the capsule
 * size or the tier changes.
 */
@Immutable
data class CapsuleGlassSpec(
    val material: CapsuleMaterial,
    /** White tint at the panel alpha; the shader mixes it over the refractive colour. */
    val tint: Color = Color.White.copy(alpha = Qwea0Values.TINT_ALPHA),
    /** When false (weak device / API < 33) draw the flat frosted fallback. */
    val lensEnabled: Boolean = true,
)

/**
 * Draws the QWEA0 capsule material. [capture] is sampled as the backdrop; the
 * caller passes the shared capture through [captureShader].
 */
@Composable
fun Qwea0Capsule(
    spec: CapsuleGlassSpec,
    capture: android.graphics.Bitmap?,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val shader = remember { ShaderHolder() }

    Box(
        modifier.drawBehind {
            val m = spec.material.copy(
                // Resolve dp-ish values against this draw's density so the
                // optic band is the same physical width on every screen.
                bevelPx = spec.material.bevelPx * density,
                refractPx = spec.material.refractPx * density,
                halfThicknessPx = size.height / 2f,
                blurPx = spec.material.blurPx * density,
            )
            if (!spec.lensEnabled || capture == null || Build.VERSION.SDK_INT < 33) {
                drawFrostedFallback(spec.tint, size)
                return@drawBehind
            }
            val program = shader.program() ?: run {
                drawFrostedFallback(spec.tint, size)
                return@drawBehind
            }
            program.setFloatUniform("uSize", size.width, size.height)
            program.setFloatUniform("uBevel", m.bevelPx)
            program.setFloatUniform("uRefract", m.refractPx)
            program.setFloatUniform("uHalfThickness", m.halfThicknessPx)
            program.setFloatUniform("uDispersion", m.dispersion)
            program.setFloatUniform("uSpec", m.spec)
            program.setFloatUniform("uInnerShadow", m.innerShadow)
            program.setFloatUniform("uSaturation", m.saturation)
            program.setFloatUniform("uTintAlpha", m.tintAlpha)
            program.setFloatUniform("uLight", -0.7071f, -0.7071f)
            program.setInputShader("uCapture", android.graphics.BitmapShader(
                capture, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP,
            ))
            paint.shader = program
            drawIntoCanvas { canvas -> canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
        },
    )
}

/** Weak-device / pre-33 path: flat frosted fill + hairline rim. No bands, no lens. */
private fun DrawScope.drawFrostedFallback(tint: Color, size: Size) {
    drawRect(tint.copy(alpha = 0.14f))
    drawRoundRect(
        color = Color.White.copy(alpha = 0.22f),
        size = Size(size.width, size.height),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f),
    )
}

/** Lazily compiles the AGSL once and keeps it; uniforms are the only per-frame work. */
private class ShaderHolder {
    private var shader: RuntimeShader? = null
    fun program(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        shader?.let { return it }
        return runCatching { RuntimeShader(QWEA0_CAPSULE_AGSL) }.getOrNull()?.also { shader = it }
    }
}

/**
 * Port of QWEA0's `LENS_AGSL` with the text-prototype's `innerShadow` term and
 * the panel's eight values as uniforms. Sampling uses a BitmapShader of the
 * shared capture in **capsule-local coordinates** (uv), which is the whole
 * difference from QWEA0: it samples a supplied capture instead of recording one.
 */
internal const val QWEA0_CAPSULE_AGSL = """
    uniform float2 uSize;
    uniform float  uBevel;
    uniform float  uRefract;
    uniform float  uHalfThickness;
    uniform float  uDispersion;
    uniform float  uSpec;
    uniform float  uInnerShadow;
    uniform float  uSaturation;
    uniform float  uTintAlpha;
    uniform float2 uLight;
    uniform shader uCapture;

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

        // Cylindrical thickness: distance from the cylinder axis, so the band
        // wraps the whole pill rather than only its long edges.
        float depth = clamp(-d, 0.0, uHalfThickness);
        float t = 1.0 - depth / max(uBevel, 1.0);
        t = clamp(t, 0.0, 1.0);
        float slope = t * t;                       // squared bevel profile

        float2 uv = coord / uSize;
        float2 offset = n * (slope * uRefract) / uSize;

        // Dispersion: three refraction indices.
        float2 cR = uv + offset * (1.0 - uDispersion * slope);
        float2 cG = uv + offset;
        float2 cB = uv + offset * (1.0 + uDispersion * slope);
        float2 lo = float2(0.0);
        float2 hi = float2(1.0);
        float3 col = float3(
            uCapture.eval(clamp(cR, lo, hi) * uSize).r,
            uCapture.eval(clamp(cG, lo, hi) * uSize).g,
            uCapture.eval(clamp(cB, lo, hi) * uSize).b
        );

        // Saturation with QWEA0's vibrancy curve (highlights protected).
        float lum = dot(col, float3(0.2126, 0.7152, 0.0722));
        float satNow = max(col.r, max(col.g, col.b)) - min(col.r, min(col.g, col.b));
        float room = 1.0 - smoothstep(0.2, 0.85, satNow);
        float hl = 1.0 - smoothstep(0.75, 0.98, lum);
        float amount = 1.0 + (uSaturation - 1.0) * mix(0.3, 1.0, room * hl);
        col = clamp(mix(float3(lum), col, amount), float3(0.0), float3(1.0));

        // Tint (panel alpha; the user's 86 % white).
        col = mix(col, float3(1.0), uTintAlpha);

        // Symmetric rim lobes: on-light and inner-wall reflection.
        float facing = dot(n, -uLight);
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
