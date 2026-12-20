package com.spike.glass.design.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Bounded HSL components at the boundary to Compose's HSL/HSV color constructors. */
data class HslComponents(
    val hueDegrees: Float,
    val saturation: Float,
    val lightness: Float,
)

data class HsvComponents(
    val hueDegrees: Float,
    val saturation: Float,
    val value: Float,
)

object PaletteColorMath {
    /** The only modulo implementation used for computed and externally derived palette hues. */
    private fun normalizedHue(hueDegrees: Double): Float {
        if (!hueDegrees.isFinite()) return 0f
        val remainder = hueDegrees % 360.0
        val wrapped = if (remainder < 0.0) remainder + 360.0 else remainder
        // A value just below 360 can round up to 360f when converted for Compose.
        val asFloat = wrapped.toFloat()
        return when {
            asFloat >= 360f -> 0f
            asFloat <= 0f -> 0f // Canonicalize IEEE negative zero to Compose's positive zero.
            else -> asFloat
        }
    }

    fun wrapHueDegrees(hueDegrees: Double): Float = normalizedHue(hueDegrees)

    /** Multiplies in Double so MediaStore-derived Int song IDs cannot overflow before wrapping. */
    fun hueFromSeed(seed: Int, multiplier: Int): Float =
        normalizedHue(seed.toDouble() * multiplier.toDouble())

    fun clampHsl(hueDegrees: Float, saturation: Float, lightness: Float): HslComponents =
        HslComponents(
            hueDegrees = normalizedHue(hueDegrees.toDouble()),
            saturation = clampUnit(saturation),
            lightness = clampUnit(lightness),
        )

    fun clampHsv(hueDegrees: Float, saturation: Float, value: Float): HsvComponents =
        HsvComponents(
            hueDegrees = normalizedHue(hueDegrees.toDouble()),
            saturation = clampUnit(saturation),
            value = clampUnit(value),
        )

    private fun clampUnit(value: Float): Float =
        if (value.isFinite()) value.coerceIn(0f, 1f) else 0f

    /** Weighted hue family representative color extracted from cover artwork or Halo palette. */
    data class CapsuleHueFamily(
        val representativeArgb: Long,
        val weight: Float,
    )

    /** Perceptually uniform OKLCH components (L in [0,1], C >= 0, H in [0,360)). */
    data class OklchComponents(
        val lightness: Float,
        val chroma: Float,
        val hueDegrees: Float,
    )

    private const val OKLCH_ACHROMATIC_CHROMA = 0.035f
    // OKLCH blue band (~HSL 190..260) and perceptual blue center for anti-blue-bias rule.
    private const val OKLCH_BLUE_BAND_MIN = 215f
    private const val OKLCH_BLUE_BAND_MAX = 280f
    private const val OKLCH_BLUE_CENTER = 250f
    // OKLCH low-chroma skin/beige zone (high-chroma orange/coral/gold are NOT penalized).
    private const val OKLCH_SKIN_MIN = 35f
    private const val OKLCH_SKIN_MAX = 72f
    private const val OKLCH_SKIN_LOW_CHROMA_MAX = 0.095f
    // OKLCH muddy olive/brown zone (~HSL 52..102).
    private const val OKLCH_MUDDY_MIN = 82f
    private const val OKLCH_MUDDY_MAX = 128f

    /** Shortest unsigned angular distance between two hues in [0, 180]. */
    fun hueDistanceDegrees(a: Float, b: Float): Float {
        val na = normalizedHue(a.toDouble())
        val nb = normalizedHue(b.toDouble())
        val diff = abs(na - nb)
        return if (diff > 180f) 360f - diff else diff
    }

    /** Shortest signed angular delta from `from` to `to` in (-180, 180]. */
    private fun signedHueDelta(from: Float, to: Float): Float {
        val raw = normalizedHue(to.toDouble()) - normalizedHue(from.toDouble())
        return when {
            raw > 180f -> raw - 360f
            raw <= -180f -> raw + 360f
            else -> raw
        }
    }

    /**
     * True neutral silver fallback (saturation <= 0.08, no blue 194 bias) used when all
     * palette families are genuinely monochrome or artwork has not loaded yet.
     */
    fun capsuleAchromaticFallbackHsl(isDark: Boolean): HslComponents =
        clampHsl(
            hueDegrees = 0f,
            saturation = if (isDark) 0.04f else 0.05f,
            lightness = if (isDark) 0.56f else 0.42f,
        )

    /**
     * Legacy 3-colour entry point delegated to OKLCH harmony v2 so no caller retains
     * the old HSL blue-biased scoring or 194-degree tie-break.
     */
    fun computeCapsuleHarmonyHsl(
        dominantArgb: Long,
        vibrantArgb: Long,
        mutedArgb: Long,
        isDark: Boolean,
    ): HslComponents = computeCapsuleHarmonyHslV2(
        families = listOf(
            CapsuleHueFamily(dominantArgb, 0.50f),
            CapsuleHueFamily(vibrantArgb, 0.30f),
            CapsuleHueFamily(mutedArgb, 0.20f),
        ),
        backgroundDominantArgb = dominantArgb,
        isDark = isDark,
    )

    private data class WeightedOklchFamily(
        val oklch: OklchComponents,
        val weight: Float,
    )

    /**
     * OKLCH-based harmony v2 for the inner Now Playing capsule.
     * - Population-weighted hue families (never single-pixel max-HSL or average RGB).
     * - Explicit anti-blue-bias rule: when the top family is blue (OKLCH 215..280, ~HSL 190..260)
     *   and a secondary family has weight >= 55% of top while warmer / farther from blue,
     *   prefer the secondary family.
     * - Warm covers stay warm: skin-tone penalty only applies when skin-like LOW chroma
     *   (OKLCH H 35..72, C < 0.095) AND another non-skin family has weight > 40% of top.
     * - Analogous separation (25..45 deg from background dominant hue; target 34 deg when too close)
     *   moving toward the second family if within 60 deg, else away from muddy/skin bands.
     *   Never breaks ties toward 194 blue.
     * - Tight OKLCH lightness/chroma material clamps with ink contrast guard.
     */
    fun computeCapsuleHarmonyHslV2(
        families: List<CapsuleHueFamily>,
        backgroundDominantArgb: Long?,
        isDark: Boolean,
    ): HslComponents {
        val chromatic = families
            .asSequence()
            .filter { it.weight.isFinite() && it.weight > 0f }
            .map { WeightedOklchFamily(argbToOklch(it.representativeArgb), it.weight) }
            .filter {
                it.oklch.chroma >= OKLCH_ACHROMATIC_CHROMA &&
                    it.oklch.lightness > 0.08f &&
                    it.oklch.lightness < 0.96f
            }
            .sortedByDescending { it.weight }
            .toList()

        if (chromatic.isEmpty()) {
            return capsuleAchromaticFallbackHsl(isDark)
        }

        val top = chromatic[0]
        var chosen = top
        if (isBlueHue(top.oklch.hueDegrees)) {
            val warmerAlt = chromatic.drop(1).firstOrNull {
                it.weight >= top.weight * 0.55f && isFartherFromBlueOrWarmer(it.oklch, top.oklch)
            }
            if (warmerAlt != null) {
                chosen = warmerAlt
            }
        }

        if (isSkinLike(chosen.oklch)) {
            val nonSkinAlt = chromatic.firstOrNull {
                it !== chosen && !isSkinLike(it.oklch) && it.weight > chosen.weight * 0.40f
            }
            if (nonSkinAlt != null) {
                chosen = nonSkinAlt
            }
        }

        val secondary = chromatic.firstOrNull { it !== chosen }
        val bgOklch = backgroundDominantArgb?.let { argbToOklch(it) }
        val hasChromaticBg = bgOklch != null &&
            bgOklch.chroma >= OKLCH_ACHROMATIC_CHROMA &&
            bgOklch.lightness in 0.08f..0.94f

        var targetHue = chosen.oklch.hueDegrees
        if (hasChromaticBg) {
            val bgHue = bgOklch!!.hueDegrees
            val distFromBg = hueDistanceDegrees(targetHue, bgHue)
            if (distFromBg < 25f) {
                val secNear = secondary != null &&
                    hueDistanceDegrees(secondary.oklch.hueDegrees, bgHue) <= 60f
                val dir = if (secNear) {
                    if (signedHueDelta(bgHue, secondary!!.oklch.hueDegrees) >= 0f) 1f else -1f
                } else {
                    val plusH = normalizedHue(bgHue.toDouble() + 34.0)
                    val minusH = normalizedHue(bgHue.toDouble() - 34.0)
                    val plusClear = min(
                        distanceToBand(plusH, OKLCH_MUDDY_MIN, OKLCH_MUDDY_MAX),
                        distanceToBand(plusH, OKLCH_SKIN_MIN, OKLCH_SKIN_MAX),
                    )
                    val minusClear = min(
                        distanceToBand(minusH, OKLCH_MUDDY_MIN, OKLCH_MUDDY_MAX),
                        distanceToBand(minusH, OKLCH_SKIN_MIN, OKLCH_SKIN_MAX),
                    )
                    when {
                        plusClear > minusClear + 2f -> 1f
                        minusClear > plusClear + 2f -> -1f
                        hueDistanceDegrees(plusH, OKLCH_BLUE_CENTER) >=
                            hueDistanceDegrees(minusH, OKLCH_BLUE_CENTER) -> 1f
                        else -> -1f
                    }
                }
                targetHue = normalizedHue(bgHue.toDouble() + (dir * 34f).toDouble())
            }
        }

        val chromaT = ((chosen.oklch.chroma - OKLCH_ACHROMATIC_CHROMA).coerceIn(0f, 0.22f) / 0.22f)
        var targetChroma = if (isDark) {
            0.09f + chromaT * 0.10f
        } else {
            0.08f + chromaT * 0.08f
        }

        // Adaptive muddy olive/brown avoidance: keep vivid greens/yellows, gently shift low-mid chroma mud.
        if (targetHue in OKLCH_MUDDY_MIN..OKLCH_MUDDY_MAX && chosen.oklch.chroma < 0.14f) {
            targetHue = if (targetHue < 104f) 74f else 136f
            targetChroma *= 0.90f
        }

        val minLight = if (isDark) 0.56f else 0.44f
        val maxLight = if (isDark) 0.70f else 0.58f
        var targetLight = chosen.oklch.lightness.coerceIn(minLight, maxLight)

        // Luminance guard so white ink (dark mode) / black ink (light mode) stays readable.
        if (isDark) {
            var guard = 0
            while (relativeLuminance(oklchToRgbGamutMapped(targetLight, targetChroma, targetHue)) > 0.42f &&
                targetLight > 0.36f && guard < 16
            ) {
                targetLight -= 0.02f
                guard++
            }
        } else {
            var guard = 0
            while (relativeLuminance(oklchToRgbGamutMapped(targetLight, targetChroma, targetHue)) < 0.08f &&
                targetLight < 0.72f && guard < 16
            ) {
                targetLight += 0.02f
                guard++
            }
            guard = 0
            while (relativeLuminance(oklchToRgbGamutMapped(targetLight, targetChroma, targetHue)) > 0.45f &&
                targetLight > 0.30f && guard < 16
            ) {
                targetLight -= 0.02f
                guard++
            }
        }

        val finalRgb = oklchToRgbGamutMapped(targetLight, targetChroma, targetHue)
        val hsl = rgbToHsl(finalRgb.first, finalRgb.second, finalRgb.third)
        return clampHsl(hsl.hueDegrees, hsl.saturation, hsl.lightness)
    }

    fun argbToOklch(argb: Long): OklchComponents {
        val bits = argb.toInt()
        val r = srgbToLinear(((bits shr 16) and 0xFF) / 255f).toDouble()
        val g = srgbToLinear(((bits shr 8) and 0xFF) / 255f).toDouble()
        val b = srgbToLinear((bits and 0xFF) / 255f).toDouble()

        val l = cbrtSigned(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrtSigned(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrtSigned(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)

        val labL = (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s).toFloat()
        val labA = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val labB = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        val chroma = sqrt(labA * labA + labB * labB).toFloat()
        val hue = normalizedHue(atan2(labB, labA) * (180.0 / PI))
        return OklchComponents(clampUnit(labL), if (chroma.isFinite()) chroma.coerceAtLeast(0f) else 0f, hue)
    }

    private fun oklchToLinearRgb(l: Float, c: Float, hDeg: Float): Triple<Float, Float, Float> {
        val hRad = normalizedHue(hDeg.toDouble()).toDouble() * (PI / 180.0)
        val a = c.toDouble() * cos(hRad)
        val b = c.toDouble() * sin(hRad)

        val l_ = l.toDouble() + 0.3963377774 * a + 0.2158037573 * b
        val m_ = l.toDouble() - 0.1055613458 * a - 0.0638541728 * b
        val s_ = l.toDouble() - 0.0894841775 * a - 1.2914855480 * b

        val l3 = l_ * l_ * l_
        val m3 = m_ * m_ * m_
        val s3 = s_ * s_ * s_

        return Triple(
            (4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3).toFloat(),
            (-1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3).toFloat(),
            (-0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3).toFloat(),
        )
    }

    /** Binary-searches chroma downward to stay inside sRGB gamut without shifting OKLCH hue. */
    private fun oklchToRgbGamutMapped(l: Float, c: Float, hDeg: Float): Triple<Float, Float, Float> {
        val safeL = clampUnit(l)
        val safeC = if (c.isFinite()) c.coerceAtLeast(0f) else 0f
        var lin = oklchToLinearRgb(safeL, safeC, hDeg)
        if (!isInSrgbGamut(lin)) {
            var lo = 0f
            var hi = safeC
            repeat(10) {
                val mid = (lo + hi) * 0.5f
                val probe = oklchToLinearRgb(safeL, mid, hDeg)
                if (isInSrgbGamut(probe)) {
                    lo = mid
                    lin = probe
                } else {
                    hi = mid
                }
            }
        }
        return Triple(linearToSrgb(lin.first), linearToSrgb(lin.second), linearToSrgb(lin.third))
    }

    private fun isInSrgbGamut(rgb: Triple<Float, Float, Float>): Boolean =
        rgb.first in 0f..1f && rgb.second in 0f..1f && rgb.third in 0f..1f

    private fun linearToSrgb(channel: Float): Float {
        val v = channel.coerceIn(0f, 1f)
        return if (v <= 0.0031308f) v * 12.92f else (1.055 * v.toDouble().pow(1.0 / 2.4) - 0.055).toFloat()
    }

    private fun cbrtSigned(v: Double): Double =
        if (v >= 0.0) v.pow(1.0 / 3.0) else -(-v).pow(1.0 / 3.0)

    private fun rgbToHsl(r: Float, g: Float, b: Float): HslComponents {
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) * 0.5f
        if (delta <= 1e-5f) return HslComponents(0f, 0f, clampUnit(l))
        val s = if (l > 0.5f) delta / (2f - maxC - minC) else delta / (maxC + minC)
        val rawHue = when (maxC) {
            r -> ((g - b) / delta) + (if (g < b) 6f else 0f)
            g -> ((b - r) / delta) + 2f
            else -> ((r - g) / delta) + 4f
        } * 60f
        return clampHsl(rawHue, s, l)
    }

    private fun isBlueHue(oklchHue: Float): Boolean =
        oklchHue in OKLCH_BLUE_BAND_MIN..OKLCH_BLUE_BAND_MAX

    private fun isWarmHue(oklchHue: Float): Boolean =
        oklchHue <= 95f || oklchHue >= 330f

    private fun isFartherFromBlueOrWarmer(
        candidate: OklchComponents,
        reference: OklchComponents,
    ): Boolean =
        (isWarmHue(candidate.hueDegrees) && isBlueHue(reference.hueDegrees)) ||
            hueDistanceDegrees(candidate.hueDegrees, OKLCH_BLUE_CENTER) >
            hueDistanceDegrees(reference.hueDegrees, OKLCH_BLUE_CENTER) + 5f

    private fun isSkinLike(oklch: OklchComponents): Boolean =
        oklch.hueDegrees in OKLCH_SKIN_MIN..OKLCH_SKIN_MAX && oklch.chroma < OKLCH_SKIN_LOW_CHROMA_MAX

    private fun distanceToBand(hue: Float, minH: Float, maxH: Float): Float {
        val h = normalizedHue(hue.toDouble())
        if (h in minH..maxH) return 0f
        return min(hueDistanceDegrees(h, minH), hueDistanceDegrees(h, maxH))
    }

    private fun argbToHsl(argb: Long): HslComponents {
        val bits = argb.toInt()
        val r = ((bits shr 16) and 0xFF) / 255f
        val g = ((bits shr 8) and 0xFF) / 255f
        val b = (bits and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) * 0.5f
        if (delta <= 1e-5f) {
            return HslComponents(0f, 0f, clampUnit(l))
        }
        val s = if (l > 0.5f) delta / (2f - maxC - minC) else delta / (maxC + minC)
        val rawHue = when (maxC) {
            r -> ((g - b) / delta) + (if (g < b) 6f else 0f)
            g -> ((b - r) / delta) + 2f
            else -> ((r - g) / delta) + 4f
        } * 60f
        return clampHsl(rawHue, s, l)
    }

    private fun hslToRgb(hue: Float, sat: Float, light: Float): Triple<Float, Float, Float> {
        val h = normalizedHue(hue.toDouble())
        val s = clampUnit(sat)
        val l = clampUnit(light)
        if (s <= 1e-5f) return Triple(l, l, l)
        val c = (1f - abs(2f * l - 1f)) * s
        val hPrime = h / 60f
        val x = c * (1f - abs((hPrime % 2f) - 1f))
        val (r1, g1, b1) = when {
            hPrime < 1f -> Triple(c, x, 0f)
            hPrime < 2f -> Triple(x, c, 0f)
            hPrime < 3f -> Triple(0f, c, x)
            hPrime < 4f -> Triple(0f, x, c)
            hPrime < 5f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val m = l - c * 0.5f
        return Triple(r1 + m, g1 + m, b1 + m)
    }

    private fun srgbToLinear(channel: Float): Float {
        val v = channel.coerceIn(0f, 1f)
        return if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
    }

    private fun relativeLuminance(rgb: Triple<Float, Float, Float>): Float =
        0.2126f * srgbToLinear(rgb.first) +
            0.7152f * srgbToLinear(rgb.second) +
            0.0722f * srgbToLinear(rgb.third)
}
