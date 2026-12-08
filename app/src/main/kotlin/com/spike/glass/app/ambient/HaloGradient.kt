package com.spike.glass.app.ambient

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * The Halo gradient: ruucm/shadergradient's `00 Halo` preset, ported to one
 * AGSL fragment shader.
 *
 * Parameters are `halo.*` in `docs/specs/design-tokens.json` — `uStrength 2.4`,
 * `uDensity 0.5`, `pixelDensity 0.4`, `uSpeed 0.2`, `brightness 1.3`,
 * `distance 1.96`, `azimuth 180`, `polar 90`, `position (-1.4, 0, 0)`,
 * `rotation (0, 10, 50)`, `fov 90`.
 *
 * `pixelDensity` is NOT a render scale any more, and there is no offscreen
 * bitmap: see [HaloRenderer] — the shader is drawn straight onto the hardware
 * canvas by Compose (P-021). The token is kept and the shader still receives a
 * resolution, so the Halo's look is unchanged.
 *
 * Why this is not the old "three blobs": `docs/KNOWN-PITFALLS.md` P-008 requires
 * noise + FBM (≤ 4 octaves) + at least one domain warp, with colours mixed in
 * Oklab. The previous implementation mixed three Gaussian blobs in RGB, which
 * the pitfall calls a failure. This one:
 *
 *  - builds a height field from value noise, 4 octaves, domain-warped once
 *    (warp of the noise coordinate by another noise at low frequency);
 *  - derives a fake normal from the height gradient and lights it, which is how
 *    shadergradient gets its soft flowing look — not by blurring blobs;
 *  - maps height to the three colours and mixes **in Oklab**, so blends stay
 *    chromatic instead of turning grey;
 *  - adds a static grain (hash of pixel position, no time term) so it never
 *    shimmers.
 *
 * The three colours: with a cover they are the cover palette (dominant /
 * vibrant / muted); with no cover they are the fixed Halo oranges
 * `#ff5005 / #dbba95 / #d0bce1` from the tokens.
 *
 * Cost: one compiled program, uniforms only per frame, and the caller decides
 * the frame rate
 * (the drift is 12 fps and stops when hidden).
 */
internal class HaloRenderer {

    private var shader: RuntimeShader? = null

    /**
     * Reusable brush. `ShaderBrush` only forwards its shader to the `Paint` that
     * Compose draws with, so reusing it allocates nothing per frame.
     *
     * `createShader` is only reached when [draw] decided to draw, and that
     * happens only after the shader compiled — so the fallback below is
     * defensive, not a control path. It never throws: with no shader this is a
     * fully transparent gradient (nothing drawn), not an exception on a draw
     * thread. The caller paints a flat palette colour in that case anyway.
     */
    private val brush = object : ShaderBrush() {
        override fun createShader(size: Size) = shader ?: android.graphics.LinearGradient(
            0f, 0f, size.width, size.height,
            0, 0,
            android.graphics.Shader.TileMode.CLAMP,
        )
    }

    /** Resolved Halo parameters (tokens), so the shader call site stays readable. */
    data class Params(
        val strength: Float = HaloTokens.U_STRENGTH,
        val density: Float = HaloTokens.U_DENSITY,
        val speed: Float = HaloTokens.U_SPEED,
        val brightness: Float = HaloTokens.BRIGHTNESS,
        val distance: Float = HaloTokens.DISTANCE,
        val azimuthDeg: Float = HaloTokens.AZIMUTH,
        val polarDeg: Float = HaloTokens.POLAR,
        val positionX: Float = HaloTokens.POSITION_X,
        val rotationY: Float = HaloTokens.ROTATION_Y,
        val rotationZ: Float = HaloTokens.ROTATION_Z,
        val fovDeg: Float = HaloTokens.FOV,
    )

    /** True when this device can run the shader at all (AGSL is API 33+). */
    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /**
     * Draws the Halo **directly onto the caller's canvas**.
     *
     * This is the whole point of the fix (P-021). The previous version painted
     * the `RuntimeShader` into `Canvas(Bitmap)` — a *software* canvas — which
     * Android rejects with `IllegalArgumentException: Software rendering doesn't
     * support RuntimeShader`, killing the process on the first frame. A
     * `RuntimeShader` may only be drawn on a hardware-accelerated canvas.
     *
     * `DrawScope.drawRect(brush = …)` is that hardware canvas: Compose renders
     * the node in the window's hardware layer, and `ShaderBrush` hands the
     * shader to the draw `Paint`. This is the documented way to use an AGSL
     * shader in Compose, and it is what QWEA0 does with `RenderEffect` — draw
     * on the GPU, never rasterise on the CPU.
     *
     * Returns `false` when the shader is unavailable, so the caller can fall
     * back to a flat fill instead of drawing nothing.
     */
    fun draw(
        scope: DrawScope,
        time: Float,
        a: Color,
        b: Color,
        c: Color,
        brightness: Float,
        bass: Float,
    ): Boolean {
        if (!supported) return false
        val program = shader ?: runCatching { RuntimeShader(HALO_AGSL) }.getOrNull()
            ?.also { shader = it } ?: return false

        // `size` is the drawing area in pixels; the shader's uv is normalised by
        // it, so the Halo fills the node exactly, at full device resolution.
        //
        // `halo.pixelDensity` is gone rather than left dangling: it only ever
        // scaled the offscreen bitmap the shader used to be rasterised into.
        // With the software raster removed there is nothing for it to scale, and
        // a token that is carried but applied nowhere is a lie about the render.
        // The AGSL is resolution-independent, so the look is unchanged.
        val w = scope.size.width.coerceAtLeast(1f)
        val h = scope.size.height.coerceAtLeast(1f)
        val p = Params()

        program.setFloatUniform("uResolution", w, h)
        program.setFloatUniform("uTime", time)
        program.setFloatUniform("uStrength", p.strength)
        program.setFloatUniform("uDensity", p.density)
        program.setFloatUniform("uSpeed", p.speed)
        program.setFloatUniform("uBrightness", brightness)
        program.setFloatUniform("uBass", bass)
        program.setFloatUniform("uDistance", p.distance)
        program.setFloatUniform("uAzimuth", Math.toRadians(p.azimuthDeg.toDouble()).toFloat())
        program.setFloatUniform("uPolar", Math.toRadians(p.polarDeg.toDouble()).toFloat())
        program.setFloatUniform("uPosition", p.positionX, 0f, 0f)
        program.setFloatUniform("uRotY", Math.toRadians(p.rotationY.toDouble()).toFloat())
        program.setFloatUniform("uRotZ", Math.toRadians(p.rotationZ.toDouble()).toFloat())
        program.setFloatUniform("uFov", p.fovDeg)
        program.setFloatUniform("uColorA", a.red, a.green, a.blue)
        program.setFloatUniform("uColorB", b.red, b.green, b.blue)
        program.setFloatUniform("uColorC", c.red, c.green, c.blue)

        scope.drawRect(brush = brush)
        return true
    }

    fun release() {
        shader = null
    }
}

/** `halo.*` token values; see `docs/specs/design-tokens.json`. */
internal object HaloTokens {
    const val U_STRENGTH = 2.4f
    const val U_DENSITY = 0.5f
    const val U_SPEED = 0.2f
    const val BRIGHTNESS = 1.3f
    const val DISTANCE = 1.96f
    const val AZIMUTH = 180f
    const val POLAR = 90f
    const val POSITION_X = -1.4f
    const val ROTATION_Y = 10f
    const val ROTATION_Z = 50f
    const val FOV = 90f

    /** Fixed Halo palette, used when there is no cover (tokens `halo.colors`). */
    val COLORS = listOf(Color(0xFFFF5005), Color(0xFFDBBA95), Color(0xFFD0BCE1))
}

/**
 * AGSL: value-noise FBM with one domain warp, a lit height field, Oklab mixing
 * of three colours, and static grain.
 *
 * Octaves are fixed at 4 (token `maxOctaves`), each one a fixed tap count — no
 * loops over arrays, no allocation, no branching on uniforms beyond clamps.
 */
internal val HALO_AGSL = """
    uniform float2 uResolution;
    uniform float  uTime;
    uniform float  uStrength;
    uniform float  uDensity;
    uniform float  uSpeed;
    uniform float  uBrightness;
    uniform float  uBass;

    uniform float  uDistance;
    uniform float  uAzimuth;
    uniform float  uPolar;
    uniform float3 uPosition;
    uniform float  uRotY;
    uniform float  uRotZ;
    uniform float  uFov;
    uniform float3 uColorA;
    uniform float3 uColorB;
    uniform float3 uColorC;

    // Edge feather curve. 0.35 keeps the softening inside the outer quarter of
    // the surface, so the field still fills the slot and the boundary simply
    // reaches a constant colour instead of a hard line.
    const float EDGE_FEATHER_POWER = 0.35;

    // How much of the plane the surface covers at cDistance 1.0. Set so the
    // tuned density (0.5) yields the same feature size the phone was meant to
    // see; documented rather than tuned against, because a "plane scale" has no
    // counterpart in shadergradient's parameter list.
    const float PLANE_SCALE = 3.2;

    // The fov the plane scale was tuned at; other fovs frame about it.
    const float FOV_REFERENCE = 45.0;

    float hash(float2 p) {
        return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453123);
    }

    // Value noise with smooth interpolation.
    float noise(float2 p) {
        float2 i = floor(p);
        float2 f = fract(p);
        float2 u = f * f * (3.0 - 2.0 * f);
        float a = hash(i);
        float b = hash(i + float2(1.0, 0.0));
        float c = hash(i + float2(0.0, 1.0));
        float d = hash(i + float2(1.0, 1.0));
        return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
    }

    // 4 octaves, fixed taps (maxOctaves token).
    float fbm(float2 p) {
        float v = 0.0;
        float amp = 0.5;
        v += amp * noise(p);            p = p * 2.02 + 11.3; amp *= 0.5;
        v += amp * noise(p);            p = p * 2.03 + 23.7; amp *= 0.5;
        v += amp * noise(p);            p = p * 2.01 + 41.1; amp *= 0.5;
        v += amp * noise(p);
        return v;
    }

    // sRGB-ish to Oklab (linear first), and back.
    float3 toLinear(float3 c) {
        return float3(pow(c.r, 2.2), pow(c.g, 2.2), pow(c.b, 2.2));
    }
    float3 toOklab(float3 c) {
        float l = 0.4122214708 * c.r + 0.5363325363 * c.g + 0.0514459929 * c.b;
        float m = 0.2119034982 * c.r + 0.6806995451 * c.g + 0.1073969566 * c.b;
        float s = 0.0883024619 * c.r + 0.2817188376 * c.g + 0.6299787005 * c.b;
        l = pow(max(l, 0.0), 1.0 / 3.0);
        m = pow(max(m, 0.0), 1.0 / 3.0);
        s = pow(max(s, 0.0), 1.0 / 3.0);
        return float3(
            0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        );
    }
    float3 fromOklab(float3 lab) {
        float l = lab.x + 0.3963377774 * lab.y + 0.2158037573 * lab.z;
        float m = lab.x - 0.1055613458 * lab.y - 0.0638541728 * lab.z;
        float s = lab.x - 0.0894841775 * lab.y - 1.2914855480 * lab.z;
        l = l * l * l; m = m * m * m; s = s * s * s;
        float3 lin = float3(
             4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
        );
        lin = clamp(lin, float3(0.0), float3(1.0));
        return float3(pow(lin.r, 1.0 / 2.2), pow(lin.g, 1.0 / 2.2), pow(lin.b, 1.0 / 2.2));
    }

    half4 main(float2 coord) {
        float2 uv = coord / max(uResolution, float2(1.0));

        // View: close camera (distance 1.96) with a wide fov (90) reads as a
        // gentle tilt + zoom of the surface; the object is offset left
        // (position.x -1.4) and rotated (y 10, z 50).
        //
        // The camera fov is a *view* parameter and must not scale the noise
        // frequency — a wide fov means "see more of the surface", not "make the
        // surface noisier". It used to multiply the field coordinate, so the
        // token value 90 (chosen for framing) silently drove uDensity up by 2×.
        // uDensity is the only control for frequency (skill: 0.5 is the tuned
        // value); distance and fov now only set the framing.
        // A wider fov sees more of the plane, so it zooms OUT (divides); the
        // reference 45° is neutral. Framing only — never frequency.
        float zoom = (1.0 / max(uDistance, 0.5)) * (FOV_REFERENCE / max(uFov, 1.0));
        float2 p = (uv - 0.5) * zoom * PLANE_SCALE;
        float cs = cos(-uRotZ), sn = sin(-uRotZ);
        p = float2(p.x * cs - p.y * sn, p.x * sn + p.y * cs);
        p += float2(uPosition.x, 0.0);
        p *= (1.0 + 0.08 * uRotY / 10.0);

        float t = uTime * uSpeed;

        // One domain warp: the noise coordinate is displaced by another noise.
        // This is what keeps the field from looking like flat blobs.
        float2 warp = float2(
            fbm(p * uDensity + float2(0.0, t * 0.15)),
            fbm(p * uDensity + float2(5.2, 1.3) - float2(t * 0.11, 0.0))
        );
        float2 q = p * uDensity + (warp - 0.5) * 1.6;

        float h = fbm(q + float2(t * 0.06, 0.0)) * uStrength;

        // Fake normal from the height gradient; light from above-left.
        float e = 0.01;
        float hx = fbm(q + float2(e, 0.0) + float2(t * 0.06, 0.0)) * uStrength;
        float hy = fbm(q + float2(0.0, e) + float2(t * 0.06, 0.0)) * uStrength;
        float3 n = normalize(float3((h - hx) / e, (h - hy) / e, 1.0));
        float3 lightDir = normalize(float3(-0.45, 0.55, 0.70));
        float diffuse = clamp(dot(n, lightDir) * 0.5 + 0.5, 0.0, 1.0);

        // Height → three colours, mixed in Oklab.
        float k = clamp(h / max(uStrength, 0.001), 0.0, 1.0);
        k = smoothstep(0.0, 1.0, k);
        float3 labA = toOklab(toLinear(uColorA));
        float3 labB = toOklab(toLinear(uColorB));
        float3 labC = toOklab(toLinear(uColorC));
        float3 lab = k < 0.5
            ? mix(labA, labB, smoothstep(0.0, 0.5, k))
            : mix(labB, labC, smoothstep(0.5, 1.0, k));
        float3 col = fromOklab(lab);

        // Gentle sheen, not a specular highlight.
        col *= 0.86 + 0.28 * diffuse;

        // Brightness (token 1.3) plus the bass lift, capped.
        //
        // The product reached 1.48× the palette colour at its brightest
        // (1.0 × (0.86 + 0.28) × 1.3), so every bright region clipped to pure
        // white — which is what made the field read as a flat plate with a hard
        // boundary rather than soft light. Map through a shoulder instead:
        // `x / (1 + x)` keeps the hue, never clips, and is monotonic, so the
        // brightness token still brightens. `col` is linear here (fromOklab
        // returns linear), so the shoulder runs in the space where "bright"
        // means something.
        col *= uBrightness * (1.0 + uBass);
        col = col / (1.0 + max(col, 0.0));

        // Static grain: hash of the pixel only, no time term → never shimmers.
        float grain = hash(coord) - 0.5;
        col += grain * 0.012;

        // ---------------------------------------------------------- edge feather
        // The gradient is the full-bleed ambient, never a pasted rectangle
        // (prompt §Step 3). The surface is drawn to its own rect, so without
        // this term the rect's boundary is a hard seam between the shader's
        // output and whatever is behind it — which is exactly what the phone
        // showed.
        //
        // This is a *compositing* mask, not a lens: it makes the field reach a
        // fixed colour at every point of the boundary, so there is no seam to
        // see in any direction, including at corners.
        float2 e = smoothstep(float2(0.0), float2(1.0), uv) *
                   smoothstep(float2(0.0), float2(1.0), 1.0 - uv);
        float edge = e.x * e.y;
        edge = pow(edge, EDGE_FEATHER_POWER);

        // Fade to the field's own mean colour rather than to transparent: the
        // slots that host this (the artwork circle, the Now Playing backdrop)
        // sit on different things, and a mean-colour edge reads as the gradient
        // softening out instead of as a vignette on a rectangle.
        float3 rest = (labA + labB + labC) / 3.0;
        col = mix(fromOklab(rest) * 0.86 * uBrightness, col, edge);

        return half4(half3(clamp(col, float3(0.0), float3(1.0))), 1.0);
    }
""".trimIndent()
