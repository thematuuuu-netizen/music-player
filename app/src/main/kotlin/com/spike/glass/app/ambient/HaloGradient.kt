package com.spike.glass.app.ambient

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.Color

/**
 * The Halo gradient: ruucm/shadergradient's `00 Halo` preset, ported to one
 * AGSL fragment shader.
 *
 * Parameters are `halo.*` in `docs/specs/design-tokens.json` — `uStrength 2.4`,
 * `uDensity 0.5`, `pixelDensity 0.4`, `uSpeed 0.2`, `brightness 1.3`,
 * `distance 1.96`, `azimuth 180`, `polar 90`, `position (-1.4, 0, 0)`,
 * `rotation (0, 10, 50)`, `fov 90`. `pixelDensity` is a **render-scale**
 * parameter here: the shader paints into an offscreen bitmap at 0.4× the view
 * and the bitmap is upscaled, which is exactly what the original does and what
 * keeps the cost down.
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
 * Cost: one compiled program, one offscreen bitmap resized only when the view
 * size changes, uniforms only per frame, and the caller decides the frame rate
 * (the drift is 12 fps and stops when hidden).
 */
internal class HaloRenderer {

    private var shader: RuntimeShader? = null
    private var offscreen: Bitmap? = null
    private var offscreenShader: android.graphics.BitmapShader? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    /** Resolved Halo parameters (tokens), so the shader call site stays readable. */
    data class Params(
        val strength: Float = HaloTokens.U_STRENGTH,
        val density: Float = HaloTokens.U_DENSITY,
        val pixelDensity: Float = HaloTokens.PIXEL_DENSITY,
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

    /**
     * Paints the gradient into [target] at [widthPx]×[heightPx] CSS px, scaled
     * by [pixelDensityCap] (0 = no cap). Returns the bitmap the caller should
     * draw; the caller owns upscaling.
     */
    fun render(
        widthPx: Int,
        heightPx: Int,
        time: Float,
        a: Color,
        b: Color,
        c: Color,
        pixelDensity: Float,
        brightness: Float,
        bass: Float,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        if (widthPx <= 0 || heightPx <= 0) return null
        val program = shader ?: runCatching { RuntimeShader(HALO_AGSL) }.getOrNull()
            ?.also { shader = it } ?: return null

        val scale = pixelDensity.coerceIn(0.2f, 1f)
        val w = (widthPx * scale).toInt().coerceAtLeast(1)
        val h = (heightPx * scale).toInt().coerceAtLeast(1)

        val bmp = offscreen?.takeIf { it.width == w && it.height == h }
            ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                offscreen = it
                offscreenShader = null
            }
        val canvas = android.graphics.Canvas(bmp)
        val p = Params()

        program.setFloatUniform("uResolution", w.toFloat(), h.toFloat())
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

        paint.shader = program
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        return bmp
    }

    fun release() {
        offscreen?.recycle()
        offscreen = null
        offscreenShader = null
    }
}

/** `halo.*` token values; see `docs/specs/design-tokens.json`. */
internal object HaloTokens {
    const val U_STRENGTH = 2.4f
    const val U_DENSITY = 0.5f
    const val PIXEL_DENSITY = 0.4f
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
internal const val HALO_AGSL = """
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
        float zoom = 1.0 / max(uDistance, 0.5);
        float2 p = (uv - 0.5) * zoom * (uFov / 45.0);
        p = p * 3.2;                                  // plane scale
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
        col *= uBrightness * (1.0 + uBass);

        // Static grain: hash of the pixel only, no time term → never shimmers.
        float grain = hash(coord) - 0.5;
        col += grain * 0.012;

        return half4(half3(clamp(col, float3(0.0), float3(1.0))), 1.0);
    }
""".trimIndent()
